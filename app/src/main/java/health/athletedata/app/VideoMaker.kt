package health.athletedata.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** Eine Karte, die sich als Film zeichnen lässt: [draw] liefert das Bild zum aktuellen Stand von [play]. */
class ShareFilm(val play: Play, /** Länge in Sekunden. */ val seconds: Double = play.length,
    /** true: Nach dem Ablauf steht das Bild still und wird nicht noch einmal gezeichnet. */ val steady: Boolean = true,
    /** Lädt vorher, was der Film braucht; bekommt eine Meldung für den Fortschritt (0..1), die mit false abbricht. null = nichts zu laden. */
    val prepare: ((step: (Float) -> Boolean) -> Unit)? = null,
    /** Gibt frei, was [prepare] geholt hat. */ val close: () -> Unit = {},
    /** Tonspur, die unverändert mitläuft; null = stumm. */ val sound: (() -> android.media.MediaExtractor?)? = null, val draw: (Play) -> Bitmap) {
    val frames get() = (seconds * VideoMaker.FPS).toInt()
}

/** Baut aus den Einzelbildern einer Karte eine MP4-Datei, mit dem Video-Baustein des Handys und ohne Zusatz-Bibliothek. */
object VideoMaker {
    const val FPS = 30
    val FRAMES = (Play.LENGTH * FPS).toInt()
    private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    /** So lange darf der Video-Baustein ohne Fortschritt brauchen, bevor es als Fehler gilt. */
    private const val STALL_MS = 10_000L

    class Stopped : Exception()

    /** Erst in voller Größe, dann kleiner: 720 Bildpunkte Breite und eine durch 16 teilbare Höhe kann jedes Handy. */
    fun sizes(w: Int, h: Int): List<Pair<Int, Int>> = listOf(w / 2 * 2 to h / 2 * 2, 720 to (h * 720.0 / w / 16).let { Math.round(it).toInt() } * 16)

    /** Dateigröße gegen Schärfe: rund 10 MB für eine Story in voller Größe. */
    fun bitrate(w: Int, h: Int): Int = (w.toLong() * h * FPS * 0.16).toInt().coerceIn(2_000_000, 12_000_000)

    /** Ein Bild als Helligkeit (volle Auflösung) und zwei Farbflächen (halbe Auflösung), wie es Video-Bausteine erwarten. */
    class Yuv(val w: Int, val h: Int) {
        val y = ByteArray(w * h)
        val u = ByteArray((w / 2) * (h / 2))
        val v = ByteArray(u.size)
        val argb = IntArray(w * h)

        /** Rechnet die Zeilen [from] bis [to] (gerade Zahlen) nach BT.709 mit eingeschränktem Wertebereich um. Streifen können gleichzeitig laufen. */
        fun convert(from: Int = 0, to: Int = h) {
            var row = from
            while (row < to) {
                var i = row * w; var j = i + w; var c = row / 2 * (w / 2); val end = i + w
                while (i < end) {
                    val p0 = argb[i]; val p1 = argb[i + 1]; val p2 = argb[j]; val p3 = argb[j + 1]
                    y[i] = luma(p0); y[i + 1] = luma(p1); y[j] = luma(p2); y[j + 1] = luma(p3)
                    // Farbe: Mittel aus vier Punkten, deshalb 2 Bit mehr beim Schieben
                    val r = (p0 shr 16 and 255) + (p1 shr 16 and 255) + (p2 shr 16 and 255) + (p3 shr 16 and 255)
                    val g = (p0 shr 8 and 255) + (p1 shr 8 and 255) + (p2 shr 8 and 255) + (p3 shr 8 and 255)
                    val b = (p0 and 255) + (p1 and 255) + (p2 and 255) + (p3 and 255)
                    u[c] = (((-6596 * r - 22189 * g + 28784 * b + 131072) shr 18) + 128).toByte()
                    v[c] = (((28784 * r - 26145 * g - 2639 * b + 131072) shr 18) + 128).toByte()
                    c++; i += 2; j += 2
                }
                row += 2
            }
        }
        private fun luma(p: Int): Byte = (((11966 * (p shr 16 and 255) + 40254 * (p shr 8 and 255) + 4064 * (p and 255) + 32768) shr 16) + 16).toByte()
    }

    /** Kopiert eine Farbfläche in den Speicher des Video-Bausteins, der Zeilen und Punkte mit Abstand ablegen kann. */
    fun plane(src: ByteArray, w: Int, h: Int, dst: java.nio.ByteBuffer, rowStride: Int, pixelStride: Int) {
        val at = dst.position()
        if (pixelStride == 1) for (r in 0 until h) { dst.position(at + r * rowStride); dst.put(src, r * w, w) }
        else for (r in 0 until h) { var o = at + r * rowStride; var i = r * w; for (x in 0 until w) { dst.put(o, src[i++]); o += pixelStride } }
        dst.position(at)
    }

    private fun fill(img: Image, f: Yuv) {
        val p = img.planes
        plane(f.y, f.w, f.h, p[0].buffer, p[0].rowStride, p[0].pixelStride)
        plane(f.u, f.w / 2, f.h / 2, p[1].buffer, p[1].rowStride, p[1].pixelStride)
        plane(f.v, f.w / 2, f.h / 2, p[2].buffer, p[2].rowStride, p[2].pixelStride)
    }

    /**
     * Zeichnet und verpackt den Film nach [out]. [onFrame] bekommt jedes fertige Einzelbild (nur während des Aufrufs gültig) und bricht
     * mit false ab. Kann das Handy die volle Größe nicht, folgt ein zweiter Versuch in 720er-Breite.
     */
    fun make(film: ShareFilm, out: File, sizes: List<Pair<Int, Int>>? = null, frames: Int = film.frames, onLoad: (Float) -> Boolean = { true }, onFrame: (Int, Bitmap) -> Boolean = { _, _ -> true }): File =
        try { film.prepare?.invoke(onLoad); build(film, out, sizes, frames, onFrame) } finally { film.close() }

    private fun build(film: ShareFilm, out: File, sizes: List<Pair<Int, Int>>?, frames: Int, onFrame: (Int, Bitmap) -> Boolean): File {
        film.play.seek(0.0); val first = film.draw(film.play)
        var last: Throwable? = null
        for ((w, h) in sizes ?: sizes(first.width, first.height)) {
            try { encode(film, out, w, h, frames, onFrame); return out }
            catch (e: Stopped) { out.delete(); throw e }
            catch (e: Exception) { out.delete(); last = e }
            // Zu wenig Speicher für diese Größe: die kleinere braucht nicht einmal halb so viel
            catch (e: OutOfMemoryError) { out.delete(); last = IllegalStateException("out of memory at $w x $h", e) }
        }
        throw last ?: IllegalStateException("no size")
    }

    private fun format(w: Int, h: Int) = MediaFormat.createVideoFormat(MIME, w, h).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        setInteger(MediaFormat.KEY_BIT_RATE, bitrate(w, h)); setInteger(MediaFormat.KEY_FRAME_RATE, FPS); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709); setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
        setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
    }

    /** Zeichnet Bild für Bild in der Größe [f] und rechnet es um, auf mehrere Kerne verteilt. */
    private class Painter(val film: ShareFilm, val f: Yuv) : java.io.Closeable {
        private val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        private val pool = Executors.newFixedThreadPool(threads)
        private val scaled = if (f.w == Share.W) null else Bitmap.createBitmap(f.w, f.h, Bitmap.Config.ARGB_8888)
        private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        private var last: Bitmap? = null
        private var held = false

        fun next(i: Int): Bitmap {
            val p = film.play; p.seek(i / FPS.toDouble())
            // Das Standbild am Ende bleibt stehen und wird nur einmal gezeichnet
            val end = film.steady && p.at >= 1f && p.rest >= 1f && p.whole >= 0.9f
            last?.let { if (end && held) return it }
            val bmp = film.draw(p); val src = scaled?.also { Canvas(it).drawBitmap(bmp, null, Rect(0, 0, f.w, f.h), smooth) } ?: bmp
            src.getPixels(f.argb, 0, f.w, 0, 0, f.w, f.h)
            val band = (f.h / 2 + threads - 1) / threads * 2
            pool.invokeAll((0 until threads).filter { it * band < f.h }.map { k -> Callable { f.convert(k * band, minOf(f.h, (k + 1) * band)) } }).forEach { it.get() }
            last = bmp; held = end
            return bmp
        }
        override fun close() { pool.shutdownNow() }
    }

    /** Kopiert die Tonspur bis zur Länge des Videos, immer passend zum gerade geschriebenen Bild. */
    private class Voice(val x: android.media.MediaExtractor, val end: Long) {
        private val f = x.getTrackFormat(x.sampleTrackIndex); private var track = -1; private val from = x.sampleTime.coerceAtLeast(0); private val info = MediaCodec.BufferInfo()
        private val buf = java.nio.ByteBuffer.allocateDirect(if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024) else 256 * 1024)
        fun join(mux: MediaMuxer) { track = mux.addTrack(f) }
        fun upTo(us: Long, mux: MediaMuxer) {
            while (x.sampleTime.let { it >= 0 && it - from <= us && it - from < end }) {
                val at = x.sampleTime - from; val n = x.readSampleData(buf, 0); if (n < 0) return
                info.set(0, n, at, MediaCodec.BUFFER_FLAG_KEY_FRAME); mux.writeSampleData(track, buf, info); x.advance()
            }
        }
    }

    private fun encode(film: ShareFilm, out: File, w: Int, h: Int, frames: Int, onFrame: (Int, Bitmap) -> Boolean) {
        val fmt = format(w, h); val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(fmt)
        val codec = if (name != null) MediaCodec.createByCodecName(name) else MediaCodec.createEncoderByType(MIME)
        var muxer: MediaMuxer? = null; var muxing = false; var running = false
        var painter: Painter? = null; var audio: android.media.MediaExtractor? = null
        try {
            // Erst fragen, ob der Baustein die Größe kann, dann den Speicher dafür holen
            codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); codec.start(); running = true
            val f = Yuv(w, h); val paint = Painter(film, f).also { painter = it }
            val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            val tone = runCatching { film.sound?.invoke() }.getOrNull().also { audio = it }; val voice = tone?.let { Voice(it, frames * 1_000_000L / FPS) }
            val info = MediaCodec.BufferInfo(); var track = -1; var written = 0
            var drawn = -1; var fed = 0; var done = false; var moved = System.nanoTime()
            while (!done) {
                if (fed < frames && drawn < fed) { val bmp = paint.next(fed); drawn = fed; if (!onFrame(fed, bmp)) throw Stopped(); moved = System.nanoTime() }
                // Einspeisen: ein Bild oder, nach dem letzten, das Zeichen für das Ende
                if (fed <= frames) {
                    val i = codec.dequeueInputBuffer(2_000)
                    if (i >= 0) {
                        val at = fed * 1_000_000L / FPS
                        if (fed < frames) {
                            // Größe zuerst lesen: Nach getInputImage darf der Puffer nicht mehr angefasst werden
                            val size = codec.getInputBuffer(i)?.capacity() ?: (w * h * 3 / 2)
                            fill(codec.getInputImage(i) ?: error("no input image"), f)
                            codec.queueInputBuffer(i, 0, size, at, 0)
                        } else codec.queueInputBuffer(i, 0, 0, at, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        fed++; moved = System.nanoTime()
                    }
                }
                // Abholen, was schon fertig ist
                while (!done) {
                    val o = codec.dequeueOutputBuffer(info, if (fed > frames) 10_000 else 0)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(codec.outputFormat); voice?.join(mux); mux.start(); muxing = true; continue }
                    if (o < 0) break
                    val buf = codec.getOutputBuffer(o)
                    // Die Kopfdaten stehen schon im Format, sie gehören nicht in die Bildspur
                    if (buf != null && info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        check(muxing) { "frame before format" }
                        buf.position(info.offset); buf.limit(info.offset + info.size); voice?.upTo(info.presentationTimeUs, mux); mux.writeSampleData(track, buf, info); written++
                    }
                    codec.releaseOutputBuffer(o, false); moved = System.nanoTime()
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true
                }
                check(System.nanoTime() - moved < STALL_MS * 1_000_000) { "encoder stalled at $fed" }
            }
            check(written > 0) { "nothing written" }
            voice?.upTo(Long.MAX_VALUE, mux)
            muxing = false; mux.stop()
        } finally {
            painter?.close(); runCatching { audio?.release() }
            if (running) runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxing) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }
}
