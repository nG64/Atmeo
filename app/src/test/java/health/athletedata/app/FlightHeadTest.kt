package health.athletedata.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Werte über dem Überflug; Strecke und Verlauf sind erfunden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FlightHeadTest {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private val way = (0..600).map { val a = it * 2 * Math.PI / 600; val q = 18 * (1 + 0.25 * Math.sin(3 * a) + 0.12 * Math.sin(5 * a)); RouteShape.Point(51.80 + q * Math.sin(a) / 111.2, 10.90 + q * Math.cos(a) / 68.8) }
    private fun trace(n: Int = 800, watts: (Int) -> Double?) = List<Double?>(n) { null }.let { none -> RideStream.Data(List(n) { it * 17 }, List(n) { watts(it) }, List(n) { 128.0 + 14 * Math.sin(it / 40.0) }, none, none, List(n) { it * 121.4 / (n - 1) }, List(n) { 230 + 90 * Math.sin(it / 70.0) }) }
    private val every = listOf("Zeit" to "3:46", "Ø Watt" to "182", "NP" to "197", "Ø Puls" to "131", "Schnitt" to "32,2")
    private fun ride(d: RideStream.Data?, chosen: List<Pair<String, String>>, sport: String = "ride") = ActivityShare(sport, "", "Große Harzrunde", "121,4", "km", chosen, emptyList(), emptyList(), null, "", route = way, trace = d, ftp = 250.0, ownOrder = true, every = every)
    private fun head(a: ActivityShare) = FlightHead(a, FlightCard.flightOf(a, 1920))
    private fun wave(i: Int) = 185 + 90 * Math.sin(i / 25.0)

    @Test fun powerOnTheWayTimeAndNpAtTheEnd() {
        val h = head(ride(trace { wave(it) }, listOf("NP" to "197", "Ø Puls" to "131"))); assertEquals(listOf("Distanz", "Leistung", "Puls"), h.fly.map { it.label }); assertEquals(listOf("Distanz", "Zeit", "NP", "Ø Puls"), h.end.map { it.label }); assertEquals("3:46", h.end[1].value)
        // Voreinstellung ohne NP und Puls unter den ersten Werten
        assertEquals(listOf("Distanz", "Leistung", "Ø Tempo"), head(ride(trace { wave(it) }, listOf("Zeit" to "3:46", "Schnitt" to "32,2", "Ø Watt" to "182"))).fly.map { it.label })
        // Ohne Leistungsmesser und beim Laufen bleiben die Werte, nur der Puls ist unterwegs der aktuelle; ohne Pulsgurt ändert sich nichts
        head(ride(trace { wave(it) }.let { it.copy(hr = it.hr.map { null }) }, listOf("Ø Puls" to "131"), "run")).let { assertEquals(it.fly, it.end) }
        for (a in listOf(ride(trace { null }, listOf("Ø Puls" to "131", "Zeit" to "3:46")), ride(null, listOf("Ø Puls" to "131", "Zeit" to "3:46")), ride(trace { wave(it) }, listOf("Ø Puls" to "131", "Zeit" to "3:46"), "run"))) { val x = head(a); assertFalse(x.live); assertEquals(listOf("Distanz", "Ø Puls", "Zeit"), x.end.map { it.label }); assertEquals(listOf("Distanz", if (a.trace == null) "Ø Puls" else "Puls", "Zeit"), x.fly.map { it.label }) }
    }

    @Test fun powerFollowsTheDotAndIsReadable() {
        val d = trace { wave(it) }; val a = ride(d, listOf("NP" to "197")); val f = FlightCard.flightOf(a, 1920); val h = FlightHead(a, f); val p = Play(d); var last: Int? = null; var changes = 0; val n = ((f.seconds - Flight.OUT - Flight.HOLD) * 30).toInt()
        for (i in 0..n) { val t = i / 30.0; val w = h.watts(p, t)!!; val k = (p.moment(f.real(f.way(t))) * 799).toInt(); val near = d.watts.subList((k - 30).coerceAtLeast(0), k + 1).map { it!! }; assertTrue("$t: $w", w >= near.min() - 1 && w <= near.max() + 1); if (w != last) changes++; last = w }
        assertTrue("$changes Wechsel in $n Bildern", changes <= n / 6 + 2 && changes > 30)
        // Aussetzer: der letzte bekannte Wert bleibt stehen, Rollen zählt als 0
        val gap = trace { if (it in 300..500) null else if (it > 500) 0.0 else 200.0 }; val x = FlightHead(a.copy(trace = gap), f); val q = Play(gap); val all = (0..n).map { x.watts(q, it / 30.0) }; assertEquals(setOf(200, 0), all.filter { it == 200 || it == 0 }.toSet()); assertTrue(all.all { it != null && it in 0..200 })
    }

    /** Die Strecke auf der Karte ist länger als die gemessene: Zahl und Farbe am Punkt gehören trotzdem zur selben Stelle. */
    @Test fun colourAndPowerAgree() {
        val d = trace { if (it < 400) 110.0 else 290.0 }; val p = Play(d)
        for (from in listOf(0.0, 500.0)) { val a = ride(d, listOf("NP" to "197")).copy(routeFromM = from); val f = FlightCard.flightOf(a, 1920); assertTrue(Math.abs(f.ridden / 121_400 - 1) > 0.02); val line = FlightCard.Tint(a, f).line; val h = FlightHead(a, f); val n = Flight.N - 1
            fun first(ok: (Double) -> Boolean) = generateSequence(0.0) { it + 0.02 }.first(ok)
            val power = f.way(first { h.watts(p, it)!! > 200 }); val colour = line.indices.first { line[it] == line[n * 9 / 10] } / n.toFloat(); assertEquals(colour, power, 0.03f) }
    }

    @Test fun pulseIsTheCurrentOne() {
        val d = trace { wave(it) }.let { x -> x.copy(hr = x.hr.mapIndexed { i, v -> if (i in 200..230) 0.0 else v }) }; val a = ride(d, listOf("Ø Puls" to "131")); val f = FlightCard.flightOf(a, 1920); val h = FlightHead(a, f); val p = Play(d); val all = (0..(f.seconds * 30).toInt()).map { h.pulse(p, it / 30.0)!! }
        assertTrue("${all.min()} ${all.max()}", all.min() in 113..118 && all.max() in 138..143)
    }

    @Test fun pictures() {
        val dir = File("build/screenshots").apply { mkdirs() }; val a = ride(trace { wave(it) }, listOf("NP" to "197", "Ø Puls" to "131"))
        for (z in listOf(1920, 1080)) { val f = FlightCard.flightOf(a, z); val m = FlightCard.Extras(ctx, a, f, z); val o = f.seconds - Flight.OUT - Flight.HOLD - 0.5
            listOf(o * 0.5, o + 0.7, o + 1.2, o + 1.7, f.seconds).forEachIndexed { i, s -> File(dir, "166_werte_${z}_$i.png").outputStream().use { x -> FlightCard.sketch(ctx, a, z, f, m, s).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, x) } } }
    }
}
