package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WatchPushTest {
    private val sessions = JSONObject(javaClass.classLoader!!.getResource("plan_weeks.json")!!.readText()).getJSONArray("sessions")
        .let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    @Test fun argsFromPlanBlocks() {
        val swim = sessions.first { it.optString("sport") == "Swim" && it.has("workoutBlocks") && it.optString("status") == "planned" }
        val a = WatchPush.args(swim, LocalDate.parse(swim.optString("date")))!!
        assertEquals("Swim", a.getString("sport"))
        assertEquals(swim.getJSONObject("workoutBlocks").toString(), a.getJSONObject("workout_blocks").toString())
        // vorbei oder erledigt → nicht schicken
        assertNull(WatchPush.args(swim, LocalDate.parse(swim.optString("date")).plusDays(1)))
        assertNull(WatchPush.args(JSONObject(swim.toString()).put("status", "completed"), LocalDate.parse(swim.optString("date"))))
        assertNull(WatchPush.args(JSONObject().put("date", "2026-12-01").put("sport", "Rest"), LocalDate.parse("2026-11-29")))
        val strength = sessions.first { it.optString("sport") == "Strength" && it.has("workoutBlocks") && it.optString("status") == "planned" }
        assertNotNull(WatchPush.args(strength, LocalDate.parse(strength.optString("date"))))
    }

    @Test fun fullWatch() {
        assertTrue(WatchPush.isFull("Garmin: maximum number of workouts reached"))
        assertFalse(WatchPush.isFull("Not authorised"))
        val list = JSONObject("""{"workouts":[{"date":"2026-11-15","workout_id":"garmin:1:2","stale":true},{"date":"2026-12-01","workout_id":"garmin:3:4","stale":false}]}""")
        assertEquals(listOf("garmin:1:2" to "2026-11-15"), WatchPush.staleIds(list))
    }
}
