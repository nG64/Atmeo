package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class RaceLogicTest {
    private fun s(date: String, sport: String, km: Double?, min: Double?) = Progress.Session(date, "x", km, min, sport)

    @Test fun zettelZeilenUndEssen() {
        val r = CheatSheet.slip("ride", "Langdistanz Musterstadt", 180.0, 5 * 3600.0, 185, null, 75, null)
        assertEquals(listOf(0, 20, 40, 60, 80, 100, 120, 140, 160), r.rows.map { it.km })
        assertTrue(r.rows.all { it.value == "185" })
        // 75 g/h × 5 h = 375 g
        assertEquals(375, r.rows.sumOf { it.food.removeSuffix(" g").toIntOrNull() ?: 0 })
        assertEquals(9, CheatSheet.slip("run", "m", 42.2, 4 * 3600.0, null, 341.0, 60, null).rows.size)
        assertTrue(CheatSheet.slip("ride", "m", 400.0, 16 * 3600.0, 150, null, 0, null).rows.let { it.size <= CheatSheet.MAX && it.all { x -> x.food == "–" } })
        assertTrue(CheatSheet.starts("ride", 0.0, emptyList()).isEmpty())
    }

    @Test fun zettelMitStrecke() {
        val parts = listOf(CheatSheet.Part(0.0, 30.0, 180, null, 3600.0), CheatSheet.Part(30.0, 45.0, 210, null, 2400.0))
        val r = CheatSheet.slip("ride", "m", 90.0, 12000.0, 185, null, 60, CheatSheet.Food("Gel", 30.0), parts, 2)
        assertTrue(r.rows.size <= CheatSheet.MAX)
        assertTrue(30 in r.rows.map { it.km } && 45 in r.rows.map { it.km })
        assertEquals("210", r.rows.first { it.km == 30 }.value)
        assertTrue(r.rows.any { it.food.endsWith("Gel") })
    }

    @Test fun fanPunkte() {
        val p = FanCard.points(listOf("swim" to 4200.0, "t1" to 400.0, "ride" to 20000.0, "t2" to 300.0, "run" to 15000.0), 180.0, 42.2)
        assertEquals(listOf("swim", "ride1", "ride2", "ride3", "t2", "run1", "run2", "run3", "finish"), p.map { it.key })
        assertEquals(10, p.first().plusMinus); assertEquals(25, p.last().plusMinus)
        assertTrue(p.zipWithNext().all { it.first.sec < it.second.sec })
        assertEquals(listOf("run1", "run2", "run3", "finish"), FanCard.points(listOf("run" to 2700.0), 0.0, 10.0).map { it.key })
        assertTrue(FanCard.points(emptyList(), 0.0, 0.0).isEmpty())
        val setup = FanCard.Setup(mapOf("finish" to "Stadion"), false, "12")
        assertEquals(setup, FanCard.Setup.parse(setup.format()))
        assertEquals(FanCard.Setup(), FanCard.Setup.parse("kaputt"))
    }

    @Test fun vergleich() {
        val today = LocalDate.of(2027, 1, 1); val goal = LocalDate.of(2027, 7, 1); val past = LocalDate.of(2026, 7, 2)
        assertNull(PrepCompare.suggest("A", emptyList(), today))
        assertEquals(past, PrepCompare.suggest("Langdistanz", listOf(Race("Lauf", past.minusDays(9), "B", null), Race("langdistanz", past, "A", null)), today))
        assertEquals(PrepCompare.week(today, goal), PrepCompare.week(PrepCompare.same(today, goal, past), past))
        val empty = PrepCompare.stats(emptyList(), emptyList(), today)
        assertEquals(PrepCompare.Stats(null, null, null, null, null), empty)
        assertNull(PrepCompare.sentence(empty, empty, null))
        val st = PrepCompare.stats(listOf(DayPoint(today, 50.0, null)), listOf(s("2026-12-30", "swim", 4.0, 240.0), s("2026-12-01", "run", 30.0, 180.0)), today)
        assertEquals(1.0, st.hours!!, 0.01); assertEquals(1.0, st.swimKm!!, 0.01); assertEquals(30.0, st.runKm!!, 0.01); assertNull(st.rideKm)
        val then = (-40..0).map { it to 40.0 + (it + 40) }
        assertEquals(3, PrepCompare.ahead(then, 59.0, -24))
        assertNull(PrepCompare.ahead(then, 200.0, -24))
        assertTrue(PrepCompare.weeklyHours(emptyList(), past).isEmpty())
    }

    @Test fun jahreskurve() {
        val days = YearCurve.daily(listOf(s("2027-02-28", "ride", 10.0, 60.0), s("2028-02-29", "ride", 30.0, 60.0), s("kaputt", "ride", 5.0, 5.0), s("2028-01-01", "run", null, null)), YearCurve.What.RIDE)
        val leap = LocalDate.of(2028, 2, 29)
        assertEquals(30.0, YearCurve.sumTo(days, leap), 0.0)
        assertEquals(10.0, YearCurve.sumTo(days, YearCurve.sameDay(leap, 1)), 0.0)
        assertEquals(60, YearCurve.curve(days, leap).size)
        assertEquals(30.0 + 30.0 / 28 * 306, YearCurve.projection(days, leap), 0.01)
        assertNull(YearCurve.needPerWeek(10.0, 5.0, leap))
        assertNull(YearCurve.needPerWeek(1.0, 5.0, LocalDate.of(2027, 12, 31)))
        assertEquals(7.0, YearCurve.needPerWeek(0.0, 30.0, LocalDate.of(2027, 12, 1))!!, 0.01)
    }

    @Test fun trainingszeiten() {
        val zone = ZoneId.of("Europe/Berlin")
        // Samstag, 12. Dezember 2026, 09:30 in Berlin
        val t = LocalDate.of(2026, 12, 12).atTime(9, 30).atZone(zone).toEpochSecond()
        val rows = JSONArray((1..3).map { JSONObject().put("activityId", "a$it").put("startTimeInSeconds", t + it) }).put(JSONObject().put("activityId", "ohne"))
        val d = WhenTrain.read(listOf(JSONObject().put("activities", rows), JSONObject()), zone)
        assertEquals(3, d.times.size); assertEquals(4, d.rows)
        val g = WhenTrain.grid(d.times)
        assertEquals(5 to 9, g.top)
        assertEquals("Am liebsten samstags zwischen 9 und 11\u00a0Uhr", WhenTrain.title(g))
        assertEquals(23, WhenTrain.block(0)); assertEquals(5, WhenTrain.block(6))
        assertNull(WhenTrain.grid(emptyList()).top)
    }
}
