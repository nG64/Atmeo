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

    @Before fun de() { I18n.lang = "de" }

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

    @Test fun cancelLeavesNoFile() {
        val file = out
        try { VideoMaker.make(film("Poster", ShareFormat.FEED), file) { i, _ -> i < 20 }; fail("hätte abbrechen müssen") } catch (_: VideoMaker.Stopped) {}
        assertFalse(file.exists())
        // Danach geht es ganz normal weiter
        assertTrue(VideoMaker.make(film("Poster", ShareFormat.FEED), file, frames = 30).length() > 10_000)
    }

    private companion object { const val TAG = "atmeo-video"; const val ID = "10000000001" }
}
