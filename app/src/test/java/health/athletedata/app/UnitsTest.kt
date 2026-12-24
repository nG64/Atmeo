package health.athletedata.app

import health.athletedata.app.notify.NotificationPlanner
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Schwimmen in Metern und Sprungziele der Benachrichtigungen. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class UnitsTest {
    @After fun reset() { I18n.lang = "de" }

    @Test fun swimInMeters() {
        I18n.lang = "de"
        assertEquals("1.850 m", Units.display("1.85km", "lap_swimming"))
        assertEquals("1.850 m", Units.display("1850m", "Swim"))
        assertEquals("800 m", Units.display("0.8km", "open_water_swimming"))
        assertEquals("3.800 m", Units.dist(3.8, "swim"))
        assertEquals("1.850" to "m", Units.bigUnit(1.85, "swim"))
        I18n.lang = "en"
        assertEquals("1,850 m", Units.display("1.85km", "lap_swimming"))
    }

    @Test fun otherSportsStayInKm() {
        I18n.lang = "de"
        assertEquals("6,2 km", Units.display("6.2km", "running"))
        assertEquals("42,2 km", Units.dist(42.2, "run", 1))
        I18n.lang = "en"
        assertEquals("6.2 km", Units.display("6.2km", "running"))
        assertEquals("1.5 km", I18n.decimal("1.5 km"))
        I18n.lang = "de"
        assertEquals("1,5 km", I18n.decimal("1.5 km"))
        assertEquals(1.85, Units.km("1850 m")!!, 1e-9)
        assertEquals(6.2, Units.km("6,2 km")!!, 1e-9)
    }

    @Test fun newSessionOpensItsDetails() {
        I18n.lang = "de"
        val m = NotificationPlanner.newActivity(NotificationPlanner.Activity("a1", "garmin", "lap_swimming", "Schwimmen Hallenbad", "48m", "1.85km", 42.0))
        assertEquals("activity:a1|garmin", m.open)
        assertTrue(m.text, m.text.contains("1.850 m"))
    }

    @Test fun reminderOpensThePlannedSession() {
        val day = "2026-12-03"
        fun s(id: String) = JSONObject().put("session_id", id).put("date", day).put("status", "planned").put("sport", "Run").put("title", "Lauf $id")
        assertEquals("plansession:p1", NotificationPlanner.reminder(JSONObject().put("sessions", JSONArray().put(s("p1"))), day)!!.open)
        assertEquals("plan", NotificationPlanner.reminder(JSONObject().put("sessions", JSONArray().put(s("p1")).put(s("p2"))), day)!!.open)
    }
}
