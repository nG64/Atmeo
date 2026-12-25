package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Eigenes Video als Hintergrund. [still] ist ein Bild daraus, damit sich die Werte wie auf einem Foto anordnen lassen. */
class Clip(val uri: Uri, val seconds: Double, val still: Bitmap, val sound: Boolean) {
    companion object {
        /** null, wenn das Handy die Datei nicht lesen kann. */
        fun open(ctx: Context, uri: Uri): Clip? = runCatching {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, uri)
                val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
                if (ms < 1000) return null
                val b = (r.getFrameAtTime(minOf(ms / 4, 1500) * 1000) ?: return null).let { f -> val big = maxOf(f.width, f.height)
                    if (big > 1920) Bitmap.createScaledBitmap(f, f.width * 1920 / big, f.height * 1920 / big, true) else f }
                Clip(uri, ms / 1000.0, b.copy(Bitmap.Config.ARGB_8888, false) ?: b, audio(ctx, uri)?.also { it.release() } != null)
            } finally { r.release() }
        }.onFailure { android.util.Log.w("atmeo", "clip", it) }.getOrNull()

        /** Tonspur zum Kopieren ins neue Video; null ohne Ton oder in einem Format, das nicht hineinpasst. */
        fun audio(ctx: Context, uri: Uri): MediaExtractor? {
            val x = MediaExtractor()
            val i = runCatching { x.setDataSource(ctx, uri, null); (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC } }.getOrNull()
            return if (i == null) { x.release(); null } else x.apply { selectTrack(i) }
        }
    }
}

/**
 * Liest ein Video Bild für Bild und liefert jedes in der Größe [w] × [h], mittig beschnitten und aufrecht. Der Video-Baustein gibt seine
 * Bilder an die Grafikschnittstelle, damit Drehung und Farben bei jedem Handy stimmen. Alles läuft im Thread, der die Klasse anlegt.
 */
class ClipReader(ctx: Context, uri: Uri, private val w: Int, private val h: Int) : java.io.Closeable {
    private val source = MediaExtractor(); private var codec: MediaCodec? = null; private var running = false
    private val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); private var egl = EGL14.EGL_NO_CONTEXT; private var srf = EGL14.EGL_NO_SURFACE
    private var texture: SurfaceTexture? = null; private var surface: Surface? = null; private val waiter = HandlerThread("atmeo-clip"); private val lock = Object(); private var fresh = false
    private val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder()); private var program = 0; private val matrix = FloatArray(16)
    private var wide = 1; private var tall = 1; private var fed = false; private var ended = false; private var at = -1L; private var first = -1L; private val info = MediaCodec.BufferInfo()
    /** Das zuletzt gelesene Bild. */
    val frame: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

    init { try { open(ctx, uri) } catch (e: Throwable) { close(); throw e } }

    private fun open(ctx: Context, uri: Uri) {
        source.setDataSource(ctx, uri, null)
        val track = (0 until source.trackCount).first { source.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }
        source.selectTrack(track); val f = source.getTrackFormat(track)
        val turn = if (f.containsKey(MediaFormat.KEY_ROTATION)) f.getInteger(MediaFormat.KEY_ROTATION) else 0
        val a = f.getInteger(MediaFormat.KEY_WIDTH); val b = f.getInteger(MediaFormat.KEY_HEIGHT); if (turn % 180 == 0) { wide = a; tall = b } else { wide = b; tall = a }
        // Aufnahmen mit erweitertem Farbumfang (HDR) rechnet das Handy selbst um, wenn es das kann
        if (android.os.Build.VERSION.SDK_INT >= 31) f.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        graphics(); waiter.start()
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        for (p in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GLES20.GL_LINEAR)
        for (p in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, p, GLES20.GL_CLAMP_TO_EDGE)
        val t = SurfaceTexture(ids[0]).also { texture = it }; t.setOnFrameAvailableListener({ synchronized(lock) { fresh = true; lock.notifyAll() } }, Handler(waiter.looper))
        val s = Surface(t).also { surface = it }
        codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!).also { it.configure(f, s, null, 0); it.start(); running = true }
    }

    private fun graphics() {
        check(EGL14.eglInitialize(dpy, IntArray(2), 0, IntArray(2), 1)) { "eglInitialize" }
        val cfg = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        EGL14.eglChooseConfig(dpy, intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE), 0, cfg, 0, 1, n, 0)
        val c = checkNotNull(cfg[0]) { "no egl config" }
        egl = EGL14.eglCreateContext(dpy, c, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        srf = EGL14.eglCreatePbufferSurface(dpy, c, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
        check(egl != EGL14.EGL_NO_CONTEXT && srf != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(dpy, srf, srf, egl)) { "egl ${EGL14.eglGetError()}" }
        val p = GLES20.glCreateProgram()
        for ((type, src) in listOf(GLES20.GL_VERTEX_SHADER to VERTEX, GLES20.GL_FRAGMENT_SHADER to FRAGMENT)) { val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }; GLES20.glAttachShader(p, s) }
        GLES20.glBindAttribLocation(p, 0, "p"); GLES20.glBindAttribLocation(p, 1, "t"); GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "link" }; program = p
    }

    /** Bild zur Sekunde [t], von vorn nach hinten; hinter dem Ende bleibt das letzte stehen. */
    fun seek(t: Double): Bitmap {
        val want = (t * 1_000_000).toLong(); val c = codec!!; var idle = System.nanoTime(); var seen = false
        while (!ended && (first < 0 || at - first < want)) {
            if (!fed) { val i = c.dequeueInputBuffer(2_000)
                if (i >= 0) { val n = source.readSampleData(c.getInputBuffer(i)!!, 0)
                    if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { c.queueInputBuffer(i, 0, n, source.sampleTime, 0); source.advance() } } }
            val o = c.dequeueOutputBuffer(info, 5_000)
            if (o >= 0) { idle = System.nanoTime(); val show = info.size > 0; if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) ended = true
                synchronized(lock) { fresh = false }
                c.releaseOutputBuffer(o, show)
                if (show) { await(); at = info.presentationTimeUs; if (first < 0) first = at; seen = true } }
            check(System.nanoTime() - idle < 10_000_000_000L) { "decoder stalled" }
        }
        check(first >= 0) { "no picture" }
        if (seen) paint()
        return frame
    }

    private fun await() {
        synchronized(lock) { val end = System.nanoTime() + 5_000_000_000L
            while (!fresh) { val ms = (end - System.nanoTime()) / 1_000_000; check(ms > 0) { "no frame" }; lock.wait(ms) }; fresh = false }
        texture!!.updateTexImage()
    }

    private fun paint() {
        texture!!.getTransformMatrix(matrix); GLES20.glViewport(0, 0, w, h); GLES20.glUseProgram(program)
        // Mittig beschneiden, bis das Seitenverhältnis stimmt. Unten zuerst gelesen: Das Bild steht im Puffer auf dem Kopf und kommt so richtig heraus
        val want = w.toFloat() / h; val has = wide.toFloat() / tall; val x = if (has > want) (1 - want / has) / 2 else 0f; val y = if (has < want) (1 - has / want) / 2 else 0f
        val q = floats(-1f, -1f, x, 1 - y, 1f, -1f, 1 - x, 1 - y, -1f, 1f, x, y, 1f, 1f, 1 - x, y)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "m"), 1, false, matrix, 0); GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "s"), 0); GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glEnableVertexAttribArray(0); GLES20.glEnableVertexAttribArray(1)
        q.position(0); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 16, q); q.position(2); GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 16, q)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        pixels.position(0); GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels); val e = GLES20.glGetError(); check(e == 0) { "gl $e" }
        pixels.position(0); frame.copyPixelsFromBuffer(pixels)
    }
    private fun floats(vararg a: Float) = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

    override fun close() {
        if (running) runCatching { codec?.stop() }; runCatching { codec?.release() }; running = false; codec = null
        runCatching { source.release() }; surface?.release(); texture?.release(); surface = null; texture = null; waiter.quitSafely()
        if (dpy != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (srf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, srf); if (egl != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, egl)
            srf = EGL14.EGL_NO_SURFACE; egl = EGL14.EGL_NO_CONTEXT; EGL14.eglReleaseThread()
        }
    }

    private companion object {
        const val VERTEX = "uniform mat4 m;attribute vec2 p;attribute vec2 t;varying vec2 v;void main(){v=(m*vec4(t,0.,1.)).xy;gl_Position=vec4(p,0.,1.);}"
        const val FRAGMENT = "#extension GL_OES_EGL_image_external : require\nprecision mediump float;uniform samplerExternalOES s;varying vec2 v;void main(){gl_FragColor=vec4(texture2D(s,v).rgb,1.);}"
    }
}

/** Overlay, Leiste oder Sticker als Film: Die Zahlen zählen hoch und die Strecke wächst, dahinter läuft das eigene Video oder steht das Foto. */
object OverlayFilm {
    fun seconds(clip: Clip?, length: FilmLength): Double {
        val want = when (length) { FilmLength.SHORT -> 6.0; FilmLength.NORMAL -> 10.0; FilmLength.LONG -> 20.0 }
        return if (clip == null) Play.LENGTH * length.f else minOf(want, clip.seconds)
    }

    /** Stand der Werte zum Zeitpunkt von [p]; Einheiten hinter der Zahl bleiben stehen. */
    internal fun at(d: OverlayData, p: Play): OverlayData {
        if (p.at >= 1f) return d
        fun v(label: String, s: String): String { val m = Regex("^([\\d.,:]+)(\\D.*)?$").find(s) ?: return s; return p.value(ShareReport.stat(label, s).label, m.groupValues[1]) + m.groupValues[2] }
        return d.copy(big = v(d.bigLabel, d.big), stats = d.stats.map { (l, s) -> l to v(l, s) }, way = p.way)
    }

    fun of(ctx: Context, d: OverlayData, style: OverlayStyle, dark: Boolean, trace: RideStream.Data?, format: ShareFormat, place: Placement, photo: Bitmap?, clip: Clip?, length: FilmLength, sound: Boolean): ShareFilm {
        val sec = seconds(clip, length); var reader: ClipReader? = null
        // Nach zwei Dritteln stehen die fertigen Werte, damit man sie lesen kann
        val play = Play(trace, minOf(sec / Play.LENGTH, 1.3))
        // Lage und Ausschnitt einmal am fertigen Overlay gemessen: Beim Zählen rückt nichts
        val last = Share.overlay(ctx, d.copy(steady = true), style, dark); val src = ShareStudio.opaqueBounds(last); val fit = ShareStudio.fit(place, src.width().toFloat() / src.height(), format)
        val pw = format.w * fit.width; val ph = pw * src.height() / src.width(); val x = format.w * fit.cx - pw / 2; val y = format.h * fit.cy - ph / 2; val dst = RectF(x, y, x + pw, y + ph)
        val back = if (clip != null) null else photo?.let { ShareStudio.fill(it, format) }; val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        return ShareFilm(play, sec, steady = clip == null, prepare = if (clip == null) null else { _ -> if (reader == null) reader = ClipReader(ctx, clip.uri, format.w, format.h) },
            close = { reader?.close(); reader = null }, sound = if (clip != null && sound && clip.sound) ({ Clip.audio(ctx, clip.uri) }) else null) { p ->
            val out = p.sheet ?: Bitmap.createBitmap(format.w, format.h, Bitmap.Config.ARGB_8888).also { p.sheet = it }; val c = Canvas(out)
            if (clip != null) c.drawBitmap(checkNotNull(reader) { "not prepared" }.seek(p.now), 0f, 0f, null) else back?.let { c.drawBitmap(it, 0f, 0f, null) } ?: c.drawColor(0xFF0B0F14.toInt())
            smooth.alpha = (Play.ease((p.now / 0.4).toFloat()) * 255).toInt()
            c.drawBitmap(if (p.at >= 1f) last else Share.overlay(ctx, at(d, p).copy(steady = true), style, dark), src, dst, smooth); out
        }
    }
}
