package health.athletedata.app

import health.athletedata.app.notify.NotificationPlanner
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class NotificationPlannerTest {
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()
    private val today = "2026-11-28"
    private val readiness = JSONObject(res("readiness.json")).put("as_of", today).put("readiness_score", 84).put("verdict", "steady")
        .put("context", JSONObject().put("hrv", 66).put("hrv_baseline_60d", 61.8).put("resting_hr", 51).put("sleep_debt_min", 95))
    private val plan = JSONObject(res("plan.json").replace("TODAY", today).replace("TOMORROW", "2026-11-29"))
    private val acts = JSONObject(res("activities.json").replace("TODAY", today))

    @Test fun morningBriefing() {
        val m = NotificationPlanner.morning(readiness, plan, today)!!
        println("${m.title}\n${m.text}")
        assertEquals("Bereitschaft 84 % · Normales Training", m.title)
        assertTrue(m.text.contains("HRV 66 ms (▲4)"))
        assertTrue(m.text.contains("Geplant: Grundlage auf der Rolle"))
    }

    @Test fun noBriefingBeforeTodayIsComputed() {
        assertNull(NotificationPlanner.morning(JSONObject(readiness.toString()).put("as_of", "2026-11-27"), plan, today))
    }

    @Test fun newActivities() {
        val list = NotificationPlanner.activities(acts, today)
        assertEquals(4, list.size)
        val m = NotificationPlanner.newActivity(list[0])
        println("${m.title}\n${m.text}")
        assertEquals("Neue Einheit: Morgenrunde", m.title)
        assertEquals("Radfahren · 1:12 h · 28,41 km · Last 73 · Garmin", m.text)
        println(NotificationPlanner.newActivity(list[3]).let { "${it.title}\n${it.text}" })
    }

    @Test fun reminderOnlyForOpenSessions() {
        assertNull(NotificationPlanner.reminder(plan, today)) // heutige Einheit ist erledigt
        val open = JSONObject(res("plan.json").replace("TODAY", "x").replace("TOMORROW", today))
        val m = NotificationPlanner.reminder(open, today)!!
        println("${m.title}\n${m.text}")
        assertEquals("Heute noch offen", m.title)
        assertEquals("Dauerlauf – 30 min · Ziel 30 min", m.text)
    }
}
