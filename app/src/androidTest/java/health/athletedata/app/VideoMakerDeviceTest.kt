package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import health.athletedata.app.ui.ShareSel
import health.athletedata.app.ui.activityShareContent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import kotlin.math.abs

/**
 * Erstellt die Videos mit dem echten Video-Baustein von Android und liest sie wieder ein. Läuft nur auf einem Gerät oder im Emulator,
 * weil es den Baustein in den normalen Tests nicht gibt. Daten aus der Demo (erfunden).
 */
@RunWith(AndroidJUnit4::class)
class VideoMakerDeviceTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.cacheDir, "share/test.mp4").apply { parentFile!!.mkdirs(); delete() }

    /** Gespeichert, weil Hintergrundaufgaben der App die Sprache mitten im Test neu laden. */
    @Before fun de() = I18n.save(appPrefs(ctx), "de")

    private fun film(title: String, f: ShareFormat): ShareFilm {
        val demo = Demo({ n -> ctx.assets.open("demo/$n").bufferedReader().use { it.readText() } }, { LocalDate.now() }, {})
        fun call(n: String, channels: String? = null) = JSONObject(demo.respond(n, JSONObject().put("source_activity_id", ID).apply { channels?.let { put("channels", it) } }))
        val c = activityShareContent(call("get_activity_detail"), RouteShape.parse(call("get_activity_stream", "lat,lng")), trace = RideStream.parse(call("get_activity_stream", "power,hr")))
        return c.cards.first { it.title == title }.film!!(ctx, ShareSel(c.title, c.stats.take(c.cardStats), emptyList()), f)
    }

    private class Info(val w: Int, val h: Int, val ms: Long, val frames: Int, val gap: Long)
    private fun info(file: File): Info {
        val x = MediaExtractor(); x.setDataSource(file.path); assertEquals("nur eine Bildspur", 1, x.trackCount)
        val f = x.getTrackFormat(0); assertEquals("video/avc", f.getString(MediaFormat.KEY_MIME)); x.selectTrack(0)
        var n = 0; var last = -1L; var gap = 0L; while (x.sampleTime >= 0) { if (last >= 0) gap = maxOf(gap, x.sampleTime - last); last = x.sampleTime; n++; if (!x.advance()) break }
        return Info(f.getInteger(MediaFormat.KEY_WIDTH), f.getInteger(MediaFormat.KEY_HEIGHT), f.getLong(MediaFormat.KEY_DURATION) / 1000, n, gap).also { x.release() }
    }

    /** Mittlere Abweichung je Farbkanal (0..255) und Anteil deutlich falscher Punkte. */
    private fun diff(a: Bitmap, b: Bitmap): Pair<Double, Double> {
        val w = 270; val h = 270 * a.height / a.width; val p = IntArray(w * h); val q = IntArray(w * h)
        Bitmap.createScaledBitmap(a, w, h, true).getPixels(p, 0, w, 0, 0, w, h); Bitmap.createScaledBitmap(b, w, h, true).getPixels(q, 0, w, 0, 0, w, h)
        var sum = 0L; var bad = 0
        for (i in p.indices) { val d = intArrayOf(0, 8, 16).map { s -> abs((p[i] shr s and 255) - (q[i] shr s and 255)) }; sum += d.sum(); if (d.max() > 48) bad++ }
        return sum / 3.0 / p.size to bad.toDouble() / p.size
    }

    private fun check(title: String, f: ShareFormat, sizes: List<Pair<Int, Int>>? = null) {
        val file = out; val t0 = System.nanoTime(); var seen = 0
        VideoMaker.make(film(title, f), file, sizes) { i, _ -> assertEquals(seen, i); seen++; true }
        val took = (System.nanoTime() - t0) / 1_000_000
        val x = info(file); val want = sizes?.last() ?: (f.w to f.h)
        Log.i(TAG, "$title ${f.name}: ${x.w}x${x.h}, ${x.ms} ms, ${x.frames} Bilder, ${file.length() / 1024} KB, erstellt in $took ms")
        assertEquals("Größe", want, x.w to x.h); assertEquals(VideoMaker.FRAMES, seen); assertEquals("Bilder", VideoMaker.FRAMES, x.frames)
        assertTrue("Länge ${x.ms} ms", x.ms in 7_900..8_100); assertTrue("Lücke ${x.gap} µs", x.gap < 40_000); assertTrue("Dateigröße", file.length() in 100_000..16_000_000)
        val r = MediaMetadataRetriever(); r.setDataSource(file.path); val source = film(title, f)
        listOf(0.0, 2.5, 4.5, 7.5).forEach { s ->
            val got = r.getFrameAtTime((s * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST)!!
            source.play.seek(s); val (mean, bad) = diff(source.draw(source.play), got)
            Log.i(TAG, "  bei $s s: Abweichung ${"%.2f".format(java.util.Locale.ROOT, mean)}, falsch ${"%.4f".format(java.util.Locale.ROOT, bad)}")
            assertTrue("$title bei $s s: Abweichung $mean", mean < 8); assertTrue("$title bei $s s: $bad falsche Punkte", bad < 0.02)
        }
        r.release()
    }

    @Test fun storyInFullSize() = check("Komplett", ShareFormat.STORY)
    @Test fun feedOnPaper() = check("Papier", ShareFormat.FEED)
    @Test fun turningReliefAsSquare() = check("3D", ShareFormat.SQUARE)
    /** Kleinere Größe für Handys, die 1080 nicht schaffen; ein Fehlversuch vorher darf nichts kaputt machen. */
    @Test fun smallerSizeAfterAFailure() = check("Komplett", ShareFormat.STORY, listOf(30_000 to 30_000, 720 to 1280))

    /** Der Jahresfilm ist mit Abstand der längste: ganz erstellen und die Zeit festhalten. */
    @Test fun yearFilmFromAllRoutes() {
        val demo = Demo({ n -> ctx.assets.open("demo/$n").bufferedReader().use { it.readText() } }, { LocalDate.now() }, {}); val today = LocalDate.now(); val (a, b) = RouteBook.range(RouteBook.Span.YEAR, today)
        val items = RouteBook.chunks(a, b).flatMap { (x, y) -> RouteBook.items(JSONObject(demo.respond("garmin_get_activities", JSONObject().put("start_date", x.toString()).put("end_date", y.toString()).put("limit", 500)))) }
        val s = RouteBook.State(RouteBook.Span.YEAR, items, items.associate { it.id to RouteBook.cut(RouteShape.parse(JSONObject(demo.respond("get_activity_stream", JSONObject().put("source_activity_id", it.id).put("channels", "lat,lng")))), it.id) })
        val set = RouteBook.set(s, null, today)!!; val c = health.athletedata.app.ui.routesShareContent(set); val sel = ShareSel(set.title, emptyList(), emptyList(), FilmOpts(length = FilmLength.SHORT))
        val film = c.cards.first { it.key == "yearfilm" }.film!!(ctx, sel, ShareFormat.FEED); val file = out; val t0 = System.nanoTime(); VideoMaker.make(film, file); val took = (System.nanoTime() - t0) / 1_000_000; val x = info(file)
        Log.i(TAG, "Jahresfilm: ${set.year!!.legs.size} Strecken, ${set.year!!.marks.size} Höhepunkte, ${x.w}x${x.h}, ${x.ms} ms, ${x.frames} Bilder, ${file.length() / 1024} KB, erstellt in $took ms (${took / x.frames} ms je Bild)")
        assertEquals(1080 to 1350, x.w to x.h); assertEquals(film.frames, x.frames); assertTrue("Länge ${x.ms}", kotlin.math.abs(x.ms - film.seconds * 1000) < 150); assertTrue("Lücke ${x.gap} µs", x.gap < 40_000)
        val r = MediaMetadataRetriever(); r.setDataSource(file.path); val got = r.getFrameAtTime(((film.seconds - 0.5) * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST)!!; r.release()
        val (mean, bad) = diff(YearFilm.picture(ctx, set.year!!, 1350), got); assertTrue("Schlussbild: $mean, $bad", mean < 8 && bad < 0.02)
    }

    /** Jahresrückblick als Reel, in jedem Stil: Der Video-Baustein nimmt ihn an, und das Bild kurz vor Schluss stimmt (das Knäuel dreht sich bis zuletzt). */
    @Test fun yearReelInEveryStyle() {
        val weeks = List(50) { mapOf("ride" to 3.0 + it % 5, "run" to 1.0 + it % 3) }
        val share = YearShare(2026, 312.0, 240, 6.2, listOf("ride" to 230.0, "run" to 82.0), listOf("ride" to 5100.0, "run" to 640.0), List(12) { emptyMap() }, "ride", 142.0, 11.0, null, null, null, null, null, weeks)
        val way = List(80) { RouteShape.Point(50 + Math.sin(it / 80.0 * 6.283) * 0.1, 10 + Math.cos(it / 80.0 * 6.283) * 0.2) }
        val legs = List(20) { YearFilm.Leg(java.time.LocalDate.of(2026, 1, 1).plusDays(it * 9L), if (it % 3 == 0) "run" else "ride", 20.0 + it * 6, 90.0, 300.0, way) }
        val d = YearReel.Data(2026, share, listOf(RecapPage("Dein Jahr 2026", "312", "h", "240 Einheiten", color = 0, key = "year"), RecapPage("Kilometer", "5.740", "km", "Das sind 14,3 %", color = 0, key = "km")), legs)
        val photo = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF557799.toInt()) }; val all = YearReel.scenes(d, listOf(photo)); val scenes = listOf(all.first(), all.first { it.photo != null }, all.last())
        YearReel.Style.entries.forEach { st -> val film = YearReel.film(ctx, d, st, scenes); val file = out; val t0 = System.nanoTime(); VideoMaker.make(film, file); val x = info(file)
            Log.i(TAG, "Reel ${st.key}: ${x.w}x${x.h}, ${x.ms} ms, ${x.frames} Bilder, ${file.length() / 1024} KB, ${(System.nanoTime() - t0) / 1_000_000 / film.frames} ms je Bild")
            assertEquals(1080 to 1920, x.w to x.h); assertEquals(film.frames, x.frames)
            val r = MediaMetadataRetriever(); r.setDataSource(file.path); val got = r.getFrameAtTime(((film.seconds - 0.3) * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST)!!; r.release()
            val (mean, bad) = diff(YearReel.Reel(ctx, d, st, scenes).frame(film.seconds - 0.3, Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)), got); assertTrue("$st: $mean, $bad", mean < 8 && bad < 0.02) }
    }

    @Test fun cancelLeavesNoFile() {
        val file = out
        try { VideoMaker.make(film("Poster", ShareFormat.FEED), file) { i, _ -> i < 20 }; fail("hätte abbrechen müssen") } catch (_: VideoMaker.Stopped) {}
        assertFalse(file.exists())
        // Danach geht es ganz normal weiter
        assertTrue(VideoMaker.make(film("Poster", ShareFormat.FEED), file, frames = 30).length() > 10_000)
    }

    // ---------- Eigenes Video als Hintergrund ----------

    /** Testvideo mit vier Farbfeldern und Ton; [turn] = Drehung, die nur in der Datei vermerkt ist, wie bei Handyaufnahmen. */
    private fun clip(turn: Int, wide: Boolean = false): File {
        val w = if (wide) 1280 else 720; val h = if (wide) 720 else 1280; val f = File(ctx.cacheDir, "clip_$turn.mp4").apply { delete() }; val raw = File(ctx.cacheDir, "roh.mp4").apply { delete() }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = android.graphics.Paint()
        val film = ShareFilm(Play(null), 3.0, steady = false) { q -> FIELDS.forEachIndexed { i, col -> p.color = col; c.drawRect((i % 2) * w / 2f, (i / 2) * h / 2f, (i % 2 + 1) * w / 2f, (i / 2 + 1) * h / 2f, p) }
            p.color = -1; c.drawRect(0f, h / 2f - 20, (w * q.now / 3).toFloat(), h / 2f + 20, p); b }
        VideoMaker.make(film, raw, listOf(w to h))
        val mux = android.media.MediaMuxer(f.path, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); mux.setOrientationHint(turn)
        val x = MediaExtractor(); x.setDataSource(raw.path); x.selectTrack(0); val v = mux.addTrack(x.getTrackFormat(0)); val (af, tone) = tone(3.0); val a = mux.addTrack(af); mux.start()
        val buf = java.nio.ByteBuffer.allocate(2_000_000); val info = android.media.MediaCodec.BufferInfo()
        while (true) { val n = x.readSampleData(buf, 0); if (n < 0) break; info.set(0, n, x.sampleTime, x.sampleFlags); mux.writeSampleData(v, buf, info); x.advance() }
        tone.forEach { (t, d) -> info.set(0, d.size, t, android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME); mux.writeSampleData(a, java.nio.ByteBuffer.wrap(d), info) }
        mux.stop(); mux.release(); x.release(); return f
    }
    /** Sinuston als AAC. */
    private fun tone(sec: Double): Pair<MediaFormat, List<Pair<Long, ByteArray>>> {
        val rate = 44100; val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply { setInteger(MediaFormat.KEY_BIT_RATE, 64000); setInteger(MediaFormat.KEY_AAC_PROFILE, 2) }
        val c = android.media.MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC); c.configure(f, null, null, android.media.MediaCodec.CONFIGURE_FLAG_ENCODE); c.start()
        val out = mutableListOf<Pair<Long, ByteArray>>(); var at = 0; val all = (rate * sec).toInt(); val info = android.media.MediaCodec.BufferInfo(); var format: MediaFormat? = null; var fed = false
        while (true) {
            if (!fed) { val i = c.dequeueInputBuffer(2000); if (i >= 0) { val b = c.getInputBuffer(i)!!.order(java.nio.ByteOrder.nativeOrder()); val n = minOf(b.capacity() / 2, 1024, all - at)
                repeat(n) { b.putShort((8000 * Math.sin((at + it) * 2 * Math.PI * 440 / rate)).toInt().toShort()) }; fed = at + n >= all; c.queueInputBuffer(i, 0, n * 2, at * 1_000_000L / rate, if (fed) android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0); at += n } }
            val o = c.dequeueOutputBuffer(info, 2000); if (o == android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = c.outputFormat
            if (o >= 0) { if (info.size > 0 && info.flags and android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) { val d = ByteArray(info.size); c.getOutputBuffer(o)!!.apply { position(info.offset) }.get(d); out += info.presentationTimeUs to d }
                c.releaseOutputBuffer(o, false); if (info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break }
        }
        c.stop(); c.release(); return format!! to out
    }

    /** Farbfeld an der Stelle x, y (0..1): Nummer der ähnlichsten Farbe. */
    private fun field(b: Bitmap, x: Double, y: Double): Int { val c = b.getPixel((x * b.width).toInt(), (y * b.height).toInt()); return FIELDS.indices.minBy { i -> listOf(0, 8, 16).sumOf { s -> abs((c shr s and 255) - (FIELDS[i] shr s and 255)) } } }

    @Test fun ownClipKeepsItsOrientation() {
        // Reihenfolge: oben links, oben rechts, unten links, unten rechts
        for ((turn, want) in listOf(0 to listOf(0, 1, 2, 3), 90 to listOf(2, 0, 3, 1), 180 to listOf(3, 2, 1, 0), 270 to listOf(1, 3, 0, 2))) {
            val f = clip(turn, wide = turn % 180 != 0); val c = Clip.open(ctx, android.net.Uri.fromFile(f))!!; assertTrue("$turn: Ton", c.sound); assertTrue("$turn: ${c.seconds}", c.seconds in 2.8..3.3); assertEquals("$turn: Standbild", true, c.still.height > c.still.width)
            ClipReader(ctx, c.uri, 1080, 1920).use { r -> for (t in listOf(0.0, 1.0, 2.5, 9.0)) { val b = r.seek(t); val got = listOf(.2 to .2, .8 to .2, .2 to .8, .8 to .8).map { (x, y) -> field(b, x, y) }; Log.i(TAG, "Clip $turn bei $t: $got"); assertEquals("Drehung $turn bei $t s", want, got) } }
            val got = listOf(.2 to .2, .8 to .2, .2 to .8, .8 to .8).map { (x, y) -> field(c.still, x, y) }; assertEquals("Standbild $turn", want, got)
        }
    }

    @Test fun ownClipWithValuesAndSound() {
        val c = Clip.open(ctx, android.net.Uri.fromFile(clip(0)))!!; val d = OverlayData("RADFAHREN", "Runde", "28,4", "km", "Distanz", listOf("Zeit" to "1:13", "Ø Watt" to "187"), 0xFF1ED67A.toInt())
        for (keep in listOf(true, false)) {
            val film = OverlayFilm.of(ctx, d, OverlayStyle.BAR, false, null, ShareFormat.FEED, Placement.default(OverlayStyle.BAR, ShareFormat.FEED), null, c, FilmLength.SHORT, keep); val file = out; val t0 = System.nanoTime()
            VideoMaker.make(film, file); Log.i(TAG, "Eigenes Video: ${film.frames} Bilder in ${(System.nanoTime() - t0) / 1_000_000} ms, ${file.length() / 1024} KB")
            val x = MediaExtractor(); x.setDataSource(file.path); assertEquals(if (keep) 2 else 1, x.trackCount)
            val by = (0 until x.trackCount).associate { x.getTrackFormat(it).let { f -> f.getString(MediaFormat.KEY_MIME)!!.substringBefore('/') to f.getLong(MediaFormat.KEY_DURATION) / 1e6 } }; x.release()
            assertTrue("$by", abs(by.getValue("video") - film.seconds) < 0.15); if (keep) assertTrue("$by", abs(by.getValue("audio") - film.seconds) < 0.25)
            val r = MediaMetadataRetriever(); r.setDataSource(file.path); val b = r.getFrameAtTime(2_500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!; r.release()
            assertEquals(0, field(b, .1, .05)); assertEquals(1, field(b, .9, .05))
            // Die Leiste liegt darüber: helle Schrift im unteren Teil
            assertTrue((0 until b.width step 3).any { px -> (b.height * 6 / 10 until b.height step 3).any { py -> b.getPixel(px, py).let { q -> (q and 255) > 235 && (q shr 8 and 255) > 235 && (q shr 16 and 255) > 235 } } })
        }
    }

    private companion object { const val TAG = "atmeo-video"; const val ID = "10000000001"; val FIELDS = intArrayOf(0xFFB03030.toInt(), 0xFF30A040.toInt(), 0xFF3050B0.toInt(), 0xFFB0A030.toInt()) }
}
