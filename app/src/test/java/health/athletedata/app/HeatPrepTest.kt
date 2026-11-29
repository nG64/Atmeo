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
class HeatPrepTest {
    @Before fun de() { I18n.lang = "de" }

    @Test fun countsHotAndIndoorSessions() {
        val race = LocalDate.parse("2027-07-04")
        val (from, to) = HeatPrep.window(race)
        assertEquals(LocalDate.parse("2027-05-30"), from)
        val sessions = JSONObject("""{"sessions":[
            {"date":"2027-06-01","sport":"ride","name":"Morgenrunde","duration":"1:30:00"},
            {"date":"2027-06-02","sport":"run","name":"Lauf","duration":"0:45:00"},
            {"date":"2027-06-03","sport":"ride","name":"Rouvy indoor","duration":"1:00:00"},
            {"date":"2027-06-03","sport":"swim","name":"Schwimmbad","duration":"1:00:00"},
            {"date":"2027-06-04","sport":"run","name":"Kurz","duration":"0:20:00"},
            {"date":"2027-05-01","sport":"ride","name":"Zu früh","duration":"2:00:00"}]}""")
        val weather = HeatPrep.dailyMax(JSONObject("""{"daily":{"time":["2027-06-01","2027-06-02","2027-06-04"],"temperature_2m_max":[27.5,19.0,30.0]}}"""))
        val manual = listOf(HeatPrep.Session("2027-06-05", "Sauna", "eingetragen"))
        val a = HeatPrep.sessions(sessions, weather, manual, from, to, indoorCounts = false)
        assertEquals(listOf("2027-06-05", "2027-06-01"), a.map { it.date })
        val b = HeatPrep.sessions(sessions, weather, manual, from, to, indoorCounts = true)
        assertEquals(3, b.size)
    }

    @Test fun relevance() {
        assertTrue(HeatPrep.relevant(LocalDate.parse("2027-07-04")))
        assertFalse(HeatPrep.relevant(LocalDate.parse("2027-11-04")))
        assertTrue(HeatPrep.relevant(LocalDate.parse("2027-11-04"), 28.0))
    }
}
