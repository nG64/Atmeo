package health.athletedata.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Ortsnamen im Überflug, an erfundenen Runden durch den Harz. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PlacesTest {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun loop(r: Double) = (0..600).map { val a = it * 2 * Math.PI / 600; val q = r * (1 + 0.25 * Math.sin(3 * a) + 0.12 * Math.sin(5 * a)); RouteShape.Point(51.80 + q * Math.sin(a) / 111.2, 10.90 + q * Math.cos(a) / 68.8) }
    private fun ride(r: Double) = ActivityShare("ride", "", "Große Harzrunde", ShareReport.int(r * 6.5), "km", listOf("Zeit" to "3:40 h", "Schnitt" to "26,5"), emptyList(), emptyList(), null, "", route = loop(r))

    @Test fun listIsCleanAndGerman() {
        val all = Places.all(ctx); assertTrue("${all.size}", all.size in 7000..12000); val names = all.map { it.name }.toSet()
        assertTrue(names.containsAll(listOf("Berlin", "München", "Nürnberg", "Köln", "Frankfurt", "Goslar", "Wernigerode", "Halle"))); assertTrue(setOf("Munich", "Nuremberg", "Cologne", "Wandsbek", "Neukölln", "Eimsbüttel").none { it in names })
        assertTrue(all.zipWithNext().all { (a, b) -> a.people >= b.people } && all.all { it.lat in 47.0..55.3 && it.lng in 5.5..15.4 && it.name.isNotBlank() && it.people >= 1000 })
        assertTrue(Places.parse(sequenceOf("", "x\t1", "a\tb\tc\td", "Ort\t51000\t10000\t25")).single().let { it.name == "Ort" && it.people == 2500 && it.lat == 51.0 })
    }

    /** Über den ganzen Flug: nichts überdeckt sich, nichts springt, und am Ende stehen die größten Orte da. */
    @Test fun namesStayCalm() {
        for (r in listOf(4.0, 18.0, 30.0)) for (h in listOf(1920, 1350, 1080)) { val a = ride(r); val f = FlightCard.flightOf(a, h); val spots = Places.around(Places.all(ctx), f); val board = Places.Board(spots, f, 1080f, 620f, h - 300f, 1f); var last = emptyMap<Places.Spot, Places.Label>(); var most = 0; var jump = 0f; var end = emptyList<Places.Label>()
            val p = android.graphics.Paint(); val n = (f.seconds * 30).toInt()
            for (i in 0..n) { val now = board.at(f.seconds * i / n, f.cam(f.seconds * i / n), emptyList()) { s, z -> p.textSize = z; p.measureText(s) }
                val strong = now.filter { it.alpha > 0.6f }; for (x in strong) for (y in strong) if (x !== y) assertFalse("${x.spot.name} auf ${y.spot.name}", x.box[0] < y.box[2] && y.box[0] < x.box[2] && x.box[1] < y.box[3] && y.box[1] < x.box[3])
                val m = now.associateBy { it.spot }; if (i > 0) for (k in m.keys + last.keys) { val d = Math.abs((m[k]?.alpha ?: 0f) - (last[k]?.alpha ?: 0f)); if (d > jump) jump = d }
                last = m; most = maxOf(most, strong.size); end = now }
            println("ORTE r=$r h=$h ${spots.size} in Sicht, höchstens $most zugleich, größter Sprung $jump, Ende: ${end.filter { it.alpha > 0.5f }.joinToString { it.spot.name }}")
            assertTrue("Sprung $jump", jump < 0.15f); assertTrue(most <= 14); assertTrue("Ende", h < 1920 || end.any { it.alpha > 0.5f }) }
    }

    /** Wo auch immer ein Schild steht: Im Schlussbild ist jeder Name ganz da oder weg. */
    @Test fun nothingHalfFadedAtTheEnd() {
        val a = ride(18.0); val f = FlightCard.flightOf(a, 1920); val board = Places.Board(Places.around(Places.all(ctx), f), f, 1080f, 620f, 1600f, 1f); val p = android.graphics.Paint(); var half = 0; var all = 0; var hidden = 0; var full = 0
        for (x in 0..900 step 12) for (y in 640..1500 step 12) { val l = board.at(f.seconds, f.cam(f.seconds), listOf(floatArrayOf(x.toFloat(), y.toFloat(), x + 230f, y + 92f, 1f))) { s, z -> p.textSize = z; p.measureText(s) }
            full = maxOf(full, l.size); all += l.size; half += l.count { it.alpha < 0.9f }; if (l.size < full) hidden++
            assertTrue(l.none { it.alpha > 0.5f && it.box[0] < x + 230f && x < it.box[2] && it.box[1] < y + 92f && y < it.box[3] }) }
        assertTrue("$half von $all halb", half < all * 0.01); assertTrue("$full $hidden", full >= 5 && hidden > 100)
    }

    @Test fun switchTurnsThemOff() {
        val a = ride(18.0); val f = FlightCard.flightOf(a, 1920); assertNotNull(FlightCard.Extras(ctx, a, f, 1920).places); assertNull(FlightCard.Extras(ctx, a.copy(film = FilmOpts(places = false)), f, 1920).places)
        val p = appPrefs(ctx); p.edit().clear().commit(); assertTrue(ShareStudio.places(p)); ShareStudio.setPlaces(p, false); assertFalse(ShareStudio.places(p))
    }

    @Test fun pictures() {
        val dir = File("build/screenshots").apply { mkdirs() }
        for (r in listOf(4.0, 18.0)) { val a = ride(r); val f = FlightCard.flightOf(a, 1920); val m = FlightCard.Extras(ctx, a, f, 1920)
            listOf(0.15, 0.4, 0.65, 1.0).forEachIndexed { i, x -> File(dir, "164_orte_${r.toInt()}_$i.png").outputStream().use { o -> FlightCard.sketch(ctx, a, 1920, f, m, f.seconds * x).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) } } }
    }
}
