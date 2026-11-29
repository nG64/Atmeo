package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RaceReportTest {
    @Before fun de() { I18n.lang = "de" }
    private val race = Race("Langdistanz Musterstadt", LocalDate.parse("2027-07-04"), "A", "Langdistanz-Triathlon")

    fun sessions() = JSONObject("""{"sessions":[
        {"date":"2027-07-04","sport":"swim","name":"Schwimmen","distance":"3.80 km","duration":"1:14:10"},
        {"date":"2027-07-04","sport":"ride","name":"Rad","distance":"180.2 km","duration":"6:31:05"},
        {"date":"2027-07-04","sport":"run","name":"Laufen","distance":"42.2 km","duration":"4:38:00"},
        {"date":"2027-07-04","sport":"run","name":"Einlaufen","distance":"1.0 km","duration":"0:08:00"},
        {"date":"2027-07-04","sport":"triathlon","name":"Triathlon","duration":"12:34:20"}]}""")

    @Test fun report() {
        val est = TriEstimate.estimate(TriEstimate.Inputs(107.0, 215.0, 72.0, 12972.0, 15343.0, 3.8, 180.0, 42.2, 1500.0))
        val r = RaceReport.build(race, sessions(), est, 12.0 to 14.0)!!
        assertEquals(listOf("swim", "ride", "run"), r.legs.map { it.key })
        assertEquals("12:34", RaceReport.hm(r.totalSec))
        assertEquals("0:11", RaceReport.hm(r.transitionsSec!!))
        assertTrue(r.inGoal!!)
        assertEquals("1:57 /100 m", RaceReport.pace(r.legs[0]))
        val p = RaceReport.page(r)
        assertEquals("12:34", p.big); assertEquals(4, p.lines.size)
        assertNull(RaceReport.build(race, JSONObject("""{"sessions":[]}""")))
    }

    @Test fun recovery() {
        val rows = JSONArray()
        val hrv = listOf(52, 51, 50, 38, 42, 46, 48, 50)   // Rennen am 4. Juli
        hrv.forEachIndexed { i, h -> rows.put(JSONObject().put("date", LocalDate.parse("2027-07-01").plusDays(i.toLong()).toString())
            .put("hrv", h).put("hrvBaseline60d", 50).put("restingHr", if (i in 3..5) 52 else 46).put("rhrBaseline60d", 46).put("sleepDurationMin", 500)) }
        val daily = JSONObject().put("rows", rows)
        val rc = RaceReport.recovery(listOf(race), daily, LocalDate.parse("2027-07-08"))!!
        assertEquals(4, rc.day); assertEquals(14, rc.expectedDays)
        assertTrue(rc.recovered)                         // 7.+8. Juli: HRV 48/50, Ruhepuls 46
        val firstSix = JSONArray().apply { for (i in 0 until 6) put(rows.getJSONObject(i)) }
        val early = RaceReport.recovery(listOf(race), JSONObject().put("rows", firstSix), LocalDate.parse("2027-07-06"))!!
        assertFalse(early.recovered)
        assertNull(RaceReport.recovery(listOf(race), daily, LocalDate.parse("2027-08-01")))
    }
}
