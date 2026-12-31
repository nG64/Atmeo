package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YearRecapTest {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    @Before fun de() { I18n.lang = "de" }

    @Test fun pagesForTheYear() {
        val today = LocalDate.parse("2026-11-29")
        val p = YearRecap.pages(json("year.json"), json("year_older.json"), 2026, json("curves.json"), null, "Langdistanz Musterstadt", LocalDate.parse("2027-08-01"), today)
        p.forEach { println("${it.key}: ${it.kicker} | ${it.big} ${it.unit} | ${it.text} | ${it.lines}") }
        assertEquals(listOf("year", "km", "longest", "bestweek", "fitness", "bests", "sleep", "plan", "ahead"), p.map { it.key })
        assertEquals("338", p[0].big)
        assertEquals("6.304", p.first { it.key == "km" }.big)            // Rad + Laufen + Schwimmen
        assertEquals("161,3", p.first { it.key == "longest" }.big)
        assertEquals("15:36", p.first { it.key == "bestweek" }.big)      // aus den älteren Wochen
        assertEquals("+37", p.first { it.key == "fitness" }.big)
        assertEquals("245", p.first { it.key == "ahead" }.big)
    }

    @Test fun shareFigures() {
        val y = YearRecap.share(json("year.json"), json("year_older.json"), 2026, json("curves.json"))!!
        assertEquals(338.4, y.hours, 0.01)
        assertEquals(296, y.sessions)
        assertEquals("ride", y.sports.first().first)
        assertEquals(6303.5, y.totalKm, 1.0)
        assertEquals(12, y.months.size)
        assertTrue(y.months[10].values.sum() > 0)       // November hat Wochen
        assertEquals(15.6, y.bestWeekHours!!, 0.01)
        assertEquals(161.3, y.longestKm!!, 0.01)
    }

    @Test fun whenToShow() {
        assertEquals(2026, YearRecap.year(LocalDate.parse("2026-12-30")))
        assertEquals(2026, YearRecap.year(LocalDate.parse("2027-01-10")))
        assertTrue(YearRecap.visible(LocalDate.parse("2026-11-29")))
        assertFalse(YearRecap.visible(LocalDate.parse("2026-11-10")))
        assertFalse(YearRecap.visible(LocalDate.parse("2027-02-01")))
    }
}
