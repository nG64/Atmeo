package health.athletedata.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Base64
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Zeichnet den Überflug mit der echten Grafikschnittstelle und macht ein Video daraus. Gelände aus assets/flug, nichts aus dem Netz. */
@RunWith(AndroidJUnit4::class)
class FlightDeviceTest {
    private val ins get() = InstrumentationRegistry.getInstrumentation(); private val ctx get() = ins.targetContext

    private inner class Land : FlightTiles.Source {
        private fun <T> asset(n: String, f: (java.io.InputStream) -> T) = ins.context.assets.open("flug/$n").use(f)
        val info = JSONObject(asset("gelaende.json") { it.bufferedReader().readText() })
        private fun box(n: String) = info.getJSONArray(n).let { a -> DoubleArray(4) { a.getDouble(it) } }
        private val far = box("fern"); private val near = box("nah")
        private val farImg = asset("fern.jpg") { BitmapFactory.decodeStream(it)!! }; private val nearImg = asset("nah.jpg") { BitmapFactory.decodeStream(it)!! }
        private val alt = asset("hoehen.png") { BitmapFactory.decodeStream(it)!! }.let { b -> IntArray(b.width * b.height).also { p -> b.getPixels(p, 0, b.width, 0, 0, b.width, b.height) } to b.width }
        val route = info.getJSONArray("route").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { p -> RouteShape.Point(p.getDouble(0), p.getDouble(1)) } } }
        /* Lange Quellenzeile, wie sie an einer Landesgrenze vorkommt */ override val used = listOf("LINZ, CC BY 4.0", AirState.HH.credit, AirState.SH.credit)
        override fun photo(t: MapTiles.Tile): FlightTiles.Photo { val b = Merc.box(t); val k = 512 / (b[2] - b[0]); val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(-1)
            for ((r, i) in listOf(far to farImg, near to nearImg)) c.drawBitmap(i, null, RectF(((r[0] - b[0]) * k).toFloat(), ((b[3] - r[3]) * k).toFloat(), ((r[2] - b[0]) * k).toFloat(), ((b[3] - r[1]) * k).toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            return FlightTiles.Photo(out, FlightTiles.cover(out)) }
        override fun height(t: MapTiles.Tile): FloatArray { val b = Merc.box(t); val (p, n) = alt
            fun at(x: Int, y: Int): Float { val c = p[y.coerceIn(0, n - 1) * n + x.coerceIn(0, n - 1)]; return ((c shr 16 and 255) * 256 + (c shr 8 and 255)) * 2f }
            return FloatArray(65536) { q -> val x = ((b[0] + (b[2] - b[0]) * (q % 256 + 0.5) / 256 - far[0]) / (far[2] - far[0]) * (n - 1)).toFloat(); val y = ((far[3] - (b[3] - (b[3] - b[1]) * (q / 256 + 0.5) / 256)) / (far[3] - far[1]) * (n - 1)).toFloat()
                val i = Math.floor(x.toDouble()).toInt(); val j = Math.floor(y.toDouble()).toInt(); val f = x - i; val g = y - j
                (at(i, j) * (1 - f) + at(i + 1, j) * f) * (1 - g) + (at(i, j + 1) * (1 - f) + at(i + 1, j + 1) * f) * g } }
    }
    private var opts = FilmOpts()
    /** Erfundenes Foto: gezeichnete Berge. */
    private fun scene(hue: Float, w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b -> val c = Canvas(b); val p = Paint(1); fun hsv(x: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf(x, s, v))
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h * .6f, hsv(hue, .5f, .75f), hsv((hue + 180) % 360, .2f, .95f), android.graphics.Shader.TileMode.CLAMP); c.drawPaint(p); p.shader = null
        for (k in 0..3) { p.color = hsv((hue + 320) % 360, .35f, .6f - k * .13f); val y = h * (.45f + k * .13f); c.drawPath(android.graphics.Path().apply { moveTo(0f, h.toFloat()); for (x in 0..w step 10) lineTo(x.toFloat(), y - h * .07f * Math.sin(x * 6.0 / w + k * 1.7).toFloat()); lineTo(w.toFloat(), h.toFloat()); close() }, p) } }
    private val land by lazy { Land() }
    /** Erfundener Verlauf: wellig, zum Ende hin härter. */
    private fun session(sport: String = "ride"): ActivityShare {
        val n = 550; val km = Flight(land.route, 1080, 1920, 610f).length / 1000; val none = List<Double?>(n) { null }; fun hard(i: Int) = 0.5 + 0.28 * Math.sin(i / 23.0) + 0.2 * Math.sin(i / 61.0) + 0.15 * (i.toDouble() / n - 0.5)
        val d = RideStream.Data(t = List(n) { it * 5 }, watts = if (sport == "ride") List(n) { 90 + 230 * hard(it) } else none, hr = List(n) { 115 + 55 * hard(it) }, cad = none, speed = if (sport == "run") List(n) { 9 + 6 * hard(it) } else none, km = List(n) { it * km / (n - 1) }, alt = List(n) { 380 + 260.0 * it / n + 45 * Math.sin(it / 37.0) })
        return ActivityShare(sport, "", "Passfahrt am Morgen", "14,4", "km", listOf("Zeit" to "46 min", "Schnitt" to "18,9"), emptyList(), emptyList(), null, "", route = land.route, trace = d, ftp = 250.0, startSec = 1_000_000, film = opts)
    }

    @Before fun prepare() { I18n.save(appPrefs(ctx), "de"); FlightTiles.test = land }
    @After fun done() { FlightTiles.test = null }

    private fun photo(name: String, b: Bitmap) { val o = java.io.ByteArrayOutputStream(); Bitmap.createScaledBitmap(b, 540, 540 * b.height / b.width, true).compress(Bitmap.CompressFormat.JPEG, 72, o)
        Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP).chunked(3000).forEachIndexed { i, s -> Log.i(TAG, "BILD $name $i $s"); Thread.sleep(8) } }
    /** Zahl deutlich verschiedener Farben in einem Raster: Ein leeres oder einfarbiges Bild fällt auf. */
    private fun colours(b: Bitmap) = (0 until 40).flatMap { x -> (24 until 40).map { y -> b.getPixel(x * b.width / 40, y * b.height / 40).let { (it shr 19 and 31) * 1024 + (it shr 11 and 31) * 32 + (it shr 3 and 31) } } }.toSet().size

    @Test fun wholeFlightBecomesAVideo() {
        val file = File(ctx.cacheDir, "share/flug.mp4").apply { parentFile!!.mkdirs(); delete() }; val film = FlightCard.film(ctx, session(), 1920)
        val shots = listOf(0, 90, 170, 230, 300, 350, 385, film.frames - 1); var seen = 0; var load = 0f; val t0 = System.nanoTime(); var t1 = 0L; val poor = mutableListOf<Int>()
        VideoMaker.make(film, file, onLoad = { load = it; true }) { i, b -> if (i == 0) t1 = System.nanoTime(); assertEquals(seen++, i); if (i in shots) { photo("flug_$i", b); if (colours(b) < 60) poor += i }; true }
        val x = MediaExtractor(); x.setDataSource(file.path); val f = x.getTrackFormat(0); x.release()
        Log.i(TAG, "Überflug: ${film.frames} Bilder, laden ${(t1 - t0) / 1_000_000} ms, erstellen ${(System.nanoTime() - t1) / 1_000_000} ms, ${file.length() / 1024} KB")
        assertEquals(1f, load, 0.001f); assertEquals(film.frames, seen); assertEquals("Bilder ohne Gelände", emptyList<Int>(), poor)
        assertEquals(1080 to 1920, f.getInteger(MediaFormat.KEY_WIDTH) to f.getInteger(MediaFormat.KEY_HEIGHT)); assertTrue(Math.abs(f.getLong(MediaFormat.KEY_DURATION) / 1e6 - film.seconds) < 0.15); assertTrue(file.length() in 2_000_000..60_000_000)
    }

    /** Kurz und lang, mit Fotos und Schildern unterwegs und am Ende. */
    @Test fun lengthsPhotosAndSigns() {
        opts = FilmOpts(FilmLength.SHORT, photos = listOf(WayPhoto(scene(205f, 900, 675), 1_000_000L + 700), WayPhoto(scene(25f, 675, 900), 1_000_000L + 1900)))
        val file = File(ctx.cacheDir, "share/flug.mp4").apply { parentFile!!.mkdirs(); delete() }; val film = FlightCard.film(ctx, session(), 1920); val n = film.frames; var seen = 0
        val shots = listOf(n * 27 / 100, n * 40 / 100, n * 58 / 100, n - 1)
        VideoMaker.make(film, file) { i, b -> assertEquals(seen++, i); if (i in shots) photo("tour_$i", b); true }
        opts = opts.copy(length = FilmLength.LONG); val long = FlightCard.film(ctx, session(), 1920).frames; Log.i(TAG, "Schnell $n Bilder, langsam $long"); assertEquals(n, seen); assertTrue("$n $long", long > n * 1.6 && long < n * 1.75)
        ShareFormat.entries.forEach { photo("tour_ende_${it.name.lowercase()}", FlightCard.still(ctx, session(), it.h, true)) }
    }

    @Test fun picturesInAllFormats() {
        ShareFormat.entries.forEach { s -> val b = FlightCard.still(ctx, session(), s.h, true); assertEquals(s.h, b.height); photo("bild_${s.name.lowercase()}", b); assertTrue("${s.name}: ${colours(b)}", colours(b) >= 60); assertFalse(FlightTiles.failed.value) }
        for (s in listOf("run", "swim")) photo("bild_$s", FlightCard.still(ctx, session(s), 1350, true))
        // Oben Himmel oder Ferne, unten Land: Das Bild steht nicht auf dem Kopf
        val f = Flight(land.route, 1080, 1920, 610f); val b = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); FlightGl(f, emptyList()) { null }.use { it.draw(f.cam(4.0), b) }
        fun light(y: Int) = b.getPixel(540, y).let { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) }
        assertTrue("${light(5)} ${light(1900)}", light(1900) > light(5))
    }

    /** Erfundene Tour von 150 km mit einer Lücke: Das Land reicht bis zum Ziel. */
    @Test fun longTourReachesItsEnd() {
        var x = 0.0; var y = 0.0; val way = (0..480).map { i -> val a = 5.2 + 0.9 * Math.sin(i / 31.0) + 0.5 * Math.sin(i / 7.0); val d = if (i == 456) 12.0 else 150.0 / 480; x += d * Math.sin(a); y += d * Math.cos(a); RouteShape.Point(50.2 + y / 111.2, 9.5 + x / 111.2 / Math.cos(50.2 * Math.PI / 180)) }
        // Felder in wechselnden Grüntönen, sanfte Hügel
        FlightTiles.test = object : FlightTiles.Source {
            override fun photo(t: MapTiles.Tile): FlightTiles.Photo { val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(); val r = java.util.Random(t.x * 31L + t.y)
                for (i in 0 until 16) for (j in 0 until 16) { p.color = android.graphics.Color.HSVToColor(floatArrayOf(70f + r.nextInt(60), 0.35f + r.nextFloat() * 0.2f, 0.28f + r.nextFloat() * 0.25f)); c.drawRect(i * 32f, j * 32f, i * 32f + 32, j * 32f + 32, p) }; return FlightTiles.Photo(b, 0f) }
            override fun height(t: MapTiles.Tile) = FloatArray(65536) { q -> val b = Merc.box(t); val u = b[0] + (b[2] - b[0]) * (q % 256) / 256; val v = b[3] - (b[3] - b[1]) * (q / 256) / 256; (250 + 120 * Math.sin(u / 9000) + 90 * Math.sin(v / 7000)).toFloat() } }
        val km = 150.0; val n = 600; val none = List<Double?>(n) { null }; val d = RideStream.Data(t = List(n) { it * 40 }, watts = List(n) { 150 + 60 * Math.sin(it / 20.0) }, hr = none, cad = none, speed = none, km = List(n) { it * km / (n - 1) }, alt = List(n) { 250 + 100 * Math.sin(it / 50.0) })
        val a = ActivityShare("ride", "", "Von Tal zu Tal", "150", "km", listOf("Zeit" to "6:40 h", "Schnitt" to "22,5"), emptyList(), emptyList(), null, "", route = way, trace = d, ftp = 250.0, film = FilmOpts())
        for (h in listOf(1920, 1080)) photo("weit_$h", FlightCard.still(ctx, a, h, true))
        // Neben dem Ziel liegt Land, kein Dunst
        val f = Flight(way, 1080, 1920, 610f); val b = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); val c = f.cam(f.seconds); f.ground(null, null); val src = FlightTiles.test!!
        FlightGl(f, f.tiles(listOf(c), 90)) { src.photo(it)?.bmp }.use { it.draw(c, b) }
        for (i in listOf(0, 600, 1199)) { val s = c.at(f.px[i], f.py[i], f.pz[i]); val v = b.getPixel(s[0].toInt(), s[1].toInt()); assertTrue("Punkt $i im Dunst: ${Integer.toHexString(v)}", (v and 255) < (v shr 8 and 255)) }
    }

    @Test fun cancelAndOutage() {
        val file = File(ctx.cacheDir, "share/flug.mp4")
        try { VideoMaker.make(FlightCard.film(ctx, session(), 1350), file) { i, _ -> i < 5 }; fail() } catch (_: VideoMaker.Stopped) {}
        assertFalse(file.exists())
        FlightTiles.test = object : FlightTiles.Source { override fun photo(t: MapTiles.Tile): FlightTiles.Photo? = null; override fun height(t: MapTiles.Tile): FloatArray? = null }
        try { VideoMaker.make(FlightCard.film(ctx, session(), 1350), file); fail() } catch (e: FlightTiles.Unavailable) { assertFalse(e.away) }
        FlightTiles.test = object : FlightTiles.Source { override fun photo(t: MapTiles.Tile) = FlightTiles.Photo(Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888), 1f); override fun height(t: MapTiles.Tile): FloatArray? = null }
        try { VideoMaker.make(FlightCard.film(ctx, session(), 1350), file); fail() } catch (e: FlightTiles.Unavailable) { assertTrue(e.away) }
    }

    private companion object { const val TAG = "atmeo-flug" }
}
