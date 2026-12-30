package health.athletedata.app

import health.athletedata.app.TodayLayout.Card
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Ein Satz pro Einheit, „Heute“ nach Tageszeit, Suche, Streckenbuch, Material und Formkurve. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class OverviewLogicTest {
    private val day = LocalDate.of(2026, 12, 20)
    @Before fun german() { I18n.lang = "de" }

    // ---------- Ein Satz ----------
    private fun ride(km: Double, min: Int, hr: Int?, watts: Int?, load: Double? = 0.7) = JSONObject().put("activity", JSONObject().put("sportType", "cycling").put("date", "$day").put("distanceMeters", km * 1000).put("elapsedSec", min * 60).apply { hr?.let { put("avgHr", it) }; watts?.let { put("avgPower", it) } })
        .apply { load?.let { put("derived_metrics", JSONObject().put("intensity_factor", it)) } }
    private fun before(n: Int, km: Double = 40.0, hr: Double? = 140.0, watts: Double? = 180.0) = (1..n).map { OneLine.Past(day.minusDays(it * 3L), "ride", km, km * 2, hr, watts) }

    @Test fun lineComparesPulseAtSamePower() {
        assertEquals("Ruhige Fahrt, Puls 5 Schläge niedriger als sonst bei gleicher Leistung", OneLine.of(ride(40.0, 80, 135, 182), before(4)))
        assertEquals("Harte Fahrt, Puls 8 Schläge höher als sonst bei gleicher Leistung", OneLine.of(ride(40.0, 80, 148, 182, 0.95), before(4)))
        // Andere Leistung: kein Pulsvergleich, dafür die Länge
        assertEquals("Ruhige Fahrt, deine längste seit 8 Wochen", OneLine.of(ride(90.0, 180, 135, 240), before(5)))
        assertEquals("Ruhige Fahrt, kürzer als deine meisten Fahrten", OneLine.of(ride(20.0, 40, 141, 240), before(5)))
        assertEquals("Ruhige Fahrt, wie meistens auf ähnlicher Länge", OneLine.of(ride(40.0, 80, 141, 181), before(5)))
    }
    /** Arbeitswege zwischen langen Ausfahrten messen sich an Arbeitswegen. */
    @Test fun lineComparesSimilarLengths() {
        val past = before(5) + (1..4).map { OneLine.Past(day.minusDays(it * 2L), "ride", 11.0 + it * 0.1, 30.0 + it * 0.2, 130.0, 170.0) }
        assertEquals("Ruhige Fahrt, 3 min schneller als sonst auf ähnlicher Länge", OneLine.of(ride(11.2, 27, null, null), past))
        assertEquals("Ruhige Fahrt, 5 min länger unterwegs als sonst auf ähnlicher Länge", OneLine.of(ride(11.2, 35, null, null), past))
        assertEquals("Ruhige Fahrt, wie meistens auf ähnlicher Länge", OneLine.of(ride(11.2, 31, null, null), past))
    }
    @Test fun lineStaysSilentWithoutEvidence() {
        assertNull(OneLine.of(ride(40.0, 80, 135, 182), emptyList())); assertNull(OneLine.of(ride(40.0, 80, 135, 182), before(2)))
        // Zu alt oder nach der Einheit zählt nicht
        assertNull(OneLine.of(ride(40.0, 80, 135, 182), (1..5).map { OneLine.Past(day.minusDays(70L + it), "ride", 40.0, 80.0, 140.0, 180.0) } + OneLine.Past(day.plusDays(1), "ride", 40.0, 80.0, 140.0, 180.0)))
        assertNull(OneLine.of(JSONObject().put("activity", JSONObject().put("sportType", "strength").put("date", "$day")), before(5)))
    }
    @Test fun runUsesPace() {
        val run = JSONObject().put("activity", JSONObject().put("sportType", "running").put("date", "$day").put("distanceMeters", 10000).put("elapsedSec", 3300).put("avgHr", 150)
            .put("hrZones", JSONObject().put("sums", JSONObject().put("z1+z2", JSONObject().put("pct", 80)).put("z4+z5", JSONObject().put("pct", 2)))))
        assertEquals("Lockerer Lauf, Puls 4 Schläge niedriger als sonst bei gleichem Tempo", OneLine.of(run, (1..4).map { OneLine.Past(day.minusDays(it * 2L), "run", 8.0, 44.0, 154.0, null) }))
    }

    // ---------- Heute nach Tageszeit ----------
    @Test fun orderFollowsTheDay() {
        fun top(h: Int, trained: Boolean) = TodayLayout.arrange(TodayLayout.DEFAULT, h, trained).also { assertEquals(Card.WEEK, it[0].card) }.drop(1).take(3).map { it.card }
        assertEquals(listOf(Card.ORBS, Card.RECOVERY, Card.SESSIONS), top(7, false)); assertEquals(Card.SESSIONS, top(9, true)[0]); assertEquals(Card.SESSIONS, top(14, false)[0]); assertEquals(listOf(Card.TOMORROW, Card.NUTRITION), top(20, true).take(2)); assertEquals(Card.SESSIONS, top(20, false)[0])
        for (h in 0..23) for (tr in listOf(true, false)) TodayLayout.arrange(TodayLayout.DEFAULT, h, tr).let { l -> assertEquals(TodayLayout.DEFAULT.map { it.card }.toSet(), l.map { it.card }.toSet()); val f = TodayLayout.first(h, tr)
            assertEquals("Rest in eigener Reihenfolge", TodayLayout.DEFAULT.filter { it.card !in f }, l.filter { it.card !in f }) }
        val hidden = TodayLayout.toggle(TodayLayout.DEFAULT, Card.NUTRITION); assertFalse(TodayLayout.arrange(hidden, 20, true).first { it.card == Card.NUTRITION }.visible)
    }

    // ---------- Suche ----------
    @Test fun searchRanksTitlesFirst() {
        val e = listOf(Finder.Entry(1, "Schlafdauer", value = "a"), Finder.Entry(1, "Tiefschlaf", value = "b"), Finder.Entry(1, "Ruhepuls", "", "Steigt nach schlechtem Schlaf.", "c"), Finder.Entry(0, "Übersicht", "home", value = "d"), Finder.Entry(2, "Große Runde", value = "e"))
        assertEquals(listOf("a", "b", "c"), look("schlaf", e)); assertEquals(listOf("d"), look("ubersicht", e)); assertEquals(listOf("d"), look(" HOME ", e)); assertEquals(listOf("e"), look("grosse runde", e))
        assertTrue(look("", e).isEmpty()); assertTrue(look("runde schlaf", e).isEmpty())
    }
    private fun look(q: String, e: List<Finder.Entry<String>>) = Finder.find(q, e).map { it.value }

    // ---------- Streckenbuch ----------
    private fun lap(d: String, min: Double, km: Double = 30.0) = Progress.Ride(LocalDate.parse(d), "Hausrunde", km, min, km / min * 60, 140.0, 180.0, null)
    @Test fun routeBookFindsBestAndMonths() {
        val r = Progress.Route("Hausrunde", 30.0, listOf(lap("2026-08-02", 66.0), lap("2026-08-20", 65.0), lap("2026-10-04", 60.0), lap("2026-12-01", 62.0, 31.5)))
        // Schneller im Schnitt, obwohl die Runde etwas länger war
        assertEquals(LocalDate.parse("2026-12-01"), RouteLog.best(r).date)
        val m = RouteLog.months(r, day); assertEquals(listOf(2, 0, 1, 0, 1), m.map { it.rides }); assertNull(m[1].speed); assertEquals(30.0, m[2].speed!!, 0.01); assertTrue(RouteLog.trend(r)!! > 2)
        assertTrue(RouteLog.isFavorite(r, setOf("31.00|Hausrunde"))); assertFalse(RouteLog.isFavorite(r, setOf("50.00|Hausrunde"))); assertFalse(RouteLog.isFavorite(r, setOf("30.00|Andere")))
        assertEquals("Hausrunde", RouteLog.sort(listOf(Progress.Route("Weg", 8.0, r.rides), r), setOf("30.00|Hausrunde"))[0].name)
    }

    // ---------- Material ----------
    @Test fun gearCountsSharesAndWarns() {
        fun shoe(id: String, start: Double, from: String, until: String? = null) = Gear.Item(id, Gear.Kind.SHOE, id, start, 700, LocalDate.parse(from), until?.let(LocalDate::parse))
        val trips = listOf(Gear.Trip(LocalDate.parse("2026-11-01"), "run", 10.0), Gear.Trip(LocalDate.parse("2026-12-10"), "run", 12.0), Gear.Trip(LocalDate.parse("2026-12-12"), "ride", 60.0), Gear.Trip(LocalDate.parse("2026-12-15"), "run", 8.0))
        val (a, b, c) = Gear.use(listOf(shoe("a", 630.0, "2026-10-01"), shoe("b", 0.0, "2026-12-12"), Gear.Item("c", Gear.Kind.CHAIN, "c", 0.0, 3000, LocalDate.parse("2026-01-01"))), trips, day)
        assertEquals(630 + 10 + 12 + 4.0, a.km, 0.01); assertEquals(4.0, b.km, 0.01); assertEquals(60.0, c.km, 0.01); assertTrue(a.due); assertFalse(a.over); assertFalse(b.due); assertEquals(4.0, a.perWeek, 0.01); assertEquals(11, a.weeks)
        assertEquals("a: noch 44\u00a0km", Gear.hint(a)); assertEquals(500.0, Gear.use(listOf(Gear.corrected(c, 500.0)), trips, day)[0].km, 0.01)
        val old = shoe("d", 10.0, "2026-10-01", "2026-12-01"); assertEquals(20.0, Gear.use(listOf(old), trips, day)[0].km, 0.01); assertFalse(Gear.use(listOf(old.copy(start = 900.0)), trips, day)[0].due)
        assertEquals(listOf(a.item, old), Gear.parse(Gear.format(listOf(a.item, old)))); assertTrue(Gear.parse("quatsch").isEmpty()); assertTrue(Gear.parse("""[{"id":"x"}]""").isEmpty())
        assertEquals(1, Gear.trips(listOf(Progress.Session("2026-12-01", "Lauf", 9.0, 50.0, "running"), Progress.Session("2026-12-01", "Kraft", null, 50.0, "strength"))).size)
    }

    // ---------- Formkurve ----------
    private fun season(race: LocalDate, target: Double, plan: Map<LocalDate, Double> = emptyMap(), ctl: Double = 60.0) =
        Season("Langdistanz Musterstadt", null, race, target, day.minusDays(30), ctl, (90 downTo 0).map { DayPoint(day.minusDays(it.toLong()), ctl, ctl) }, emptyMap(), plannedDaily = plan)
    @Test fun formRisesIntoTheRace() {
        val c = FormCurve.of(season(day.plusDays(150), 90.0), day)!!
        assertTrue("Fitness am Renntag ${c.race.fitness}", c.race.fitness in 76.0..86.0); assertTrue("Form ${c.race.form}", c.race.form in 5.0..25.0); assertEquals("frisch und bereit", c.verdict); assertEquals(day.plusDays(150), c.points.last().date)
        // Unerreichbares Ziel: höchstens fünf Punkte pro Woche
        val far = FormCurve.of(season(day.plusDays(42), 150.0), day)!!; assertTrue(far.points.maxOf { it.fitness } <= 60 + 5 * 4.1)
    }
    @Test fun planDecidesWhileItLasts() {
        val rest = FormCurve.of(season(day.plusDays(60), 80.0, (1L..14L).associate { day.plusDays(it) to 0.0 } + (day.plusDays(14) to 1.0)), day)!!; val at = rest.points.first { it.date == day.plusDays(14) }
        assertTrue(at.fitness < 45); assertEquals(day.plusDays(14), rest.planned)
        assertNull(FormCurve.of(season(day, 80.0), day)); assertNull(FormCurve.of(season(day.plusDays(50), 80.0).copy(history = emptyList()), day)); assertNull("veraltete Werte", FormCurve.of(season(day.plusDays(50), 80.0), day.plusDays(20)))
    }
    @Test fun plannedLoadsAddUp() {
        val plan = JSONObject().put("sessions", JSONArray().put(JSONObject().put("date", "2026-12-21").put("sport", "Bike").put("targetLoad", 60)).put(JSONObject().put("date", "2026-12-21").put("sport", "Run").put("targetLoad", 30)).put(JSONObject().put("date", "2026-12-23").put("sport", "Rest").put("targetLoad", 5)))
        assertEquals(mapOf(LocalDate.parse("2026-12-21") to 90.0), Season.plannedDaily(plan)); assertEquals(mapOf(LocalDate.parse("2026-12-21") to 90.0), Season.plannedWeekly(plan))
    }
}
