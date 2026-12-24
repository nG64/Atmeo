package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Kilometer-Zeiten, Pace-Achse, Schwimmserien und der Vergleich zweier Einheiten – mit erfundenen Daten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionCompareTest {
    @Before fun setup() { I18n.lang = "de" }

    /** Gleichmäßiger Lauf: [kmh] über [sec] Sekunden, alle 5 s ein Punkt. */
    private fun even(kmh: Double, sec: Int, hr: Int = 140) = RideStream.parse(JSONObject().put("stream", JSONObject().put("samples",
        JSONArray((0..sec / 5).map { "t=${it * 5} hr$hr cad165 ${kmh}km/h ${"%.4f".format(java.util.Locale.ROOT, kmh * it * 5 / 3600)}km alt${50 + it * 0.1}m" }))))!!

    @Test fun splitsOfEvenRun() {
        val s = RideStream.splits(even(12.0, 1620)) // 5,4 km
        assertEquals(6, s.size)
        s.forEach { assertEquals(300.0, it.pace, 1.0) }
        assertEquals(0.4, s.last().km, 0.01); assertTrue(!s.last().full)
        assertEquals(140.0, s[0].hr!!, 0.1)
        assertEquals(6.0, s[0].climb!!, 0.3)
    }

    @Test fun paceAxisIgnoresStops() {
        val v = List(100) { 12.0 } + List(8) { 0.0 } + List(100) { 10.0 }
        val ax = RideStream.paceAxis(v)!!
        assertTrue("schnell liegt oben", ax.hi > 12.0 && ax.lo < 10.0 && ax.lo > 6)
        assertTrue(ax.ticks.size in 2..6)
        assertEquals("5:00", RideStream.pace(12.0)); assertEquals("2:00", RideStream.pace(3.0, 0.1)); assertEquals("–", RideStream.pace(0.0))
        assertNull(RideStream.paceAxis(List(50) { 0.0 }))
    }

    @Test fun hrZones() {
        val b = listOf(120.0, 140.0, 150.0, 160.0)
        assertEquals(listOf(1, 2, 3, 4, 5), listOf(110.0, 140.0, 145.0, 151.0, 170.0).map { RideStream.hrZone(it, b) })
    }

    @Test fun axisStep() {
        assertEquals(2.0, RideStream.axisStep(10.0), 1e-9); assertEquals(5.0, RideStream.axisStep(21.1), 1e-9)
        assertEquals(10.0, RideStream.axisStep(42.2), 1e-9); assertEquals(500.0, RideStream.axisStep(1400.0), 1e-9)
    }

    @Test fun swimSets() {
        val lines = JSONArray(listOf("#1 freestyle 50.0s 1:40/100m 22str swolf72 cad27", "#2 freestyle 52.0s 1:44/100m 22str swolf74 cad27", "#3 rest 20.0s",
            "#4 freestyle 51.0s 1:42/100m 22str swolf73 cad27", "#5 freestyle 9.0s 0:18/100m 5str swolf14 cad30", "#6 no distance 130.0s", "#7 no distance 15.0s",
            "#8 backstroke 60.0s 2:00/100m 25str swolf85 cad25", "#9 backstroke 62.0s 2:04/100m 25str swolf87 cad25"))
        val s = SwimWave.session(JSONObject().put("poolLengthMeters", 50).put("poolLengths", lines))!!
        assertEquals(listOf(100, 100, 100), s.reps.map { it.meters })
        assertEquals(102.0, s.reps[0].per100!!, 0.1); assertEquals(20.0, s.reps[0].restAfter!!, 0.1)
        assertNull("Fehlmessung → keine Pace für die Serie", s.reps[1].per100)
        assertEquals(145.0, s.reps[1].restAfter!!, 0.1)
        assertEquals("backstroke", s.reps[2].stroke); assertNull(s.reps[2].restAfter)
        assertNull(SwimWave.session(JSONObject()))
    }

    @Test fun lead() {
        val fast = even(12.0, 3000); val slow = even(10.0, 3600) // je 10 km
        val l = SessionCompare.lead(fast, slow, 10.0, 10)
        assertEquals(60.0, l[0]!!, 1.0); assertEquals(600.0, l.last()!!, 6.0)
        assertEquals(-600.0, SessionCompare.lead(slow, fast, 10.0, 10).last()!!, 6.0)
        val short = even(12.0, 900)
        assertNull("hinter dem Ende der kürzeren Einheit gibt es keinen Abstand", SessionCompare.lead(fast, short, 10.0, 10).last())
        val km = SessionCompare.byKm(short, short.speed, 10.0, 20)
        assertEquals(12.0, km[0]!!, 0.01); assertNull(km[10])
    }

    @Test fun picks() {
        fun s(d: String, n: String, km: Double?, sp: String = "run") = Progress.Session(d, n, km, 50.0, sp)
        val list = listOf(s("2026-11-26", "Runde", 10.0), s("2026-11-20", "Anders", 10.2), s("2026-11-10", "Runde", 11.0), s("2026-11-01", "Lang", 20.0), s("2026-11-26", "Rad", 10.0, "ride"))
        val p = SessionCompare.picks(list, "run", "2026-11-26", "Runde", 10.0)
        assertEquals(listOf("2026-11-10", "2026-11-20"), p.similar.map { it.date })
        assertEquals(listOf("Lang"), p.others.map { it.name })
    }

    @Test fun verdicts() {
        assertTrue(SessionCompare.verdict(6.0, -4.0, true)!!.contains("gutes Zeichen"))
        assertTrue(SessionCompare.verdict(-6.0, -8.0, false)!!.contains("ruhiger"))
        assertTrue(SessionCompare.verdict(0.2, 0.5, false)!!.contains("dicht beieinander"))
        assertNull(SessionCompare.verdict(null, 3.0, true))
    }
}
