package health.athletedata.app

import android.graphics.Bitmap
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Jahresrückblick als Reel; das Jahr ist erfunden. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = [34])
class YearReelTest {
    @Before fun de() { I18n.lang = System.getenv("ATMEO_LANG") ?: "de" }
    @After fun reset() { I18n.lang = "de" }

    companion object {
        private fun json(n: String) = JSONObject(YearReelTest::class.java.classLoader!!.getResource(n)!!.readText())
        /** 52 Wochen, stärkste mit 15,6 h; gleiche Summen wie in year.json. */
        fun weeks(): JSONArray { val r = java.util.Random(4); return JSONArray().apply { for (i in 0 until 50) { val h = if (i == 26) 15.6 else 3.0 + 5.5 * kotlin.math.sin(Math.PI * (i + 3) / 56) * (if (i % 4 == 3) 0.6 else 1.0) + r.nextDouble() * 2.2
            put(JSONObject().put("week", LocalDate.parse("2025-12-29").plusWeeks(i.toLong()).toString()).put("hours", h).put("sessions", 6).put("by_sport", JSONObject().put("Ride", h * 0.63).put("Run", h * 0.18).put("Swim", h * 0.11).put("Strength", h * 0.08))) } } }
        fun loop(seed: Int, km: Double): List<RouteShape.Point> { val r = java.util.Random(seed.toLong()); val w = listOf(2, 3, 4, 5, 7, 11).map { Triple(it, (r.nextDouble() - 0.5) * 1.25 / it, r.nextDouble() * 6.28) }; val size = km / 6.6 / 111.0; val flat = 0.6 + r.nextDouble() * 0.4
            return (0..220).map { i -> val a = i / 220.0 * 2 * Math.PI; val q = 1 + w.sumOf { (k, m, p) -> m * kotlin.math.sin(k * a + p) }; RouteShape.Point(50 + kotlin.math.sin(a) * q * size * flat, 10 + kotlin.math.cos(a) * q * size / 0.643) } }
        fun legs() = List(130) { i -> val run = i % 3 == 1 && i != 70; val km = when { i == 70 -> 161.0; run -> 6.0 + i % 11; else -> 28.0 + (i * 37) % 80 }; YearFilm.Leg(LocalDate.of(2026, 1, 3).plusDays(i * 2L), if (run) "run" else "ride", km, if (run) km * 5.5 else km / 28.2 * 60, km * 9.2, loop(i + 5, km)) }
        fun data(legs: List<YearFilm.Leg> = legs()): YearReel.Data { val older = json("year_older.json").put("weekly_volume", weeks()); val sum = json("year.json").apply { remove("weekly_volume") }
            return YearReel.Data(2026, YearRecap.share(sum, older, 2026, json("curves.json"))!!, YearRecap.pages(sum, older, 2026, json("curves.json"), null, "Langdistanz Musterstadt", LocalDate.parse("2027-07-04"), LocalDate.parse("2026-12-14")), legs) }
        /** Gemaltes „Foto“: Abendhimmel über Hügeln. */
        fun photo(): Bitmap = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).also { b -> val c = android.graphics.Canvas(b); val p = android.graphics.Paint(); p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 1200f, intArrayOf(0xFF35506E.toInt(), 0xFFE39A6B.toInt(), 0xFF2B3A33.toInt()), floatArrayOf(0f, 0.6f, 0.62f), android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 900f, 1200f, p); p.shader = null; p.color = 0xFFFFE2B0.toInt(); c.drawCircle(600f, 610f, 90f, p); p.color = 0xFF22302B.toInt(); c.drawOval(-300f, 650f, 700f, 1500f, p); p.color = 0xFF1A2521.toInt(); c.drawOval(250f, 720f, 1300f, 1600f, p) }
    }
    private val ctx get() = RuntimeEnvironment.getApplication()
    private fun save(n: String, b: Bitmap) = java.io.File("build/screenshots/$n.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun jedeSzeneInJedemStil() { val d = data()
        YearReel.Style.entries.forEach { st -> val s = YearReel.scenes(d, listOf(photo())); assertEquals(listOf("open", "hours", "bestweek", "km", "sports", "longest", "photo0", "fitness", "bests", "sleep", "plan", "ahead", "end"), s.map { it.key })
            s.forEachIndexed { i, x -> val b = YearReel.picture(ctx, d, st, x); assertEquals(1080 to 1920, b.width to b.height); save("reel_${st.key}_%02d_${x.key}".format(i), b); b.recycle() } } }

    @Test fun ohneStreckenUndMitWenigDaten() { val d = data(emptyList())
        YearReel.Style.entries.forEach { st -> YearReel.scenes(d).filter { it.key in setOf("open", "km", "longest", "end") }.forEach { save("reel_ohne_${st.key}_${it.key}", YearReel.picture(ctx, d, st, it)) } }
        val bare = YearShare(2026, 3.0, 2, null, listOf("run" to 3.0), emptyList(), List(12) { emptyMap() }, null, null, null, null, null, null, null, null)
        val few = YearReel.Data(2026, bare, listOf(RecapPage("Dein Jahr 2026", "3", "h", "2 Einheiten", color = 0, key = "year")))
        YearReel.Style.entries.forEach { st -> YearReel.scenes(few).forEach { YearReel.picture(ctx, few, st, it).recycle() } } }

    @Test fun filmLaeuftDurchUndBleibtKurz() { val d = data(); val scenes = YearReel.scenes(d, off = YearReel.QUIET)
        YearReel.Style.entries.forEach { st -> val f = YearReel.film(ctx, d, st, scenes); assertTrue("${f.seconds}", f.seconds in 18.0..26.0); var before = 0
            for (i in 0..12) { f.play.seek(f.seconds * i / 12.0); val b = f.draw(f.play); val now = b.getPixel(540, 900) xor b.getPixel(200, 1300); assertEquals(255, Color.alpha(b.getPixel(5, 5))); before = before xor now } } }

    @Test fun auswahlUndStreckeStimmen() { val d = data(); val off = YearReel.scenes(d, off = setOf("km", "longest")).map { it.key }; assertFalse("km" in off || "longest" in off)
        assertEquals(161.0, d.longest!!.km, 0.01); assertNull(data(legs().filter { it.km != 161.0 }).longest)
        assertEquals(26, d.best); assertEquals(52, d.share.weeks.size); assertEquals(YearReel.Style.CLOCK, YearReel.Style.of("clock")); assertEquals(YearReel.Style.GLOW, YearReel.Style.of(null))
        assertEquals(3, YearReel.scenes(d, List(5) { photo() }).count { it.photo != null }) }

    /** Alle Einzelbilder für ein Vorschauvideo nach $ATMEO_FRAMES/<Stil>. */
    @Test fun einzelbilder() { val out = System.getenv("ATMEO_FRAMES") ?: return; val d = data(); val s = YearReel.scenes(d, off = YearReel.QUIET); val want = System.getenv("ATMEO_STYLE")
        YearReel.Style.entries.filter { want == null || it.key == want }.map { st -> kotlin.concurrent.thread { val f = YearReel.film(ctx, d, st, s); val dir = java.io.File(out, st.key).apply { mkdirs() }; val a = System.nanoTime()
            for (i in 0 until f.frames) { f.play.seek(i / 30.0); java.io.File(dir, "f%04d.jpg".format(i)).outputStream().use { f.draw(f.play).compress(Bitmap.CompressFormat.JPEG, 94, it) } }; println("REEL ${st.key} ${f.frames} ${(System.nanoTime() - a) / 1_000_000 / f.frames} ms") } }.forEach { it.join() } }
}
