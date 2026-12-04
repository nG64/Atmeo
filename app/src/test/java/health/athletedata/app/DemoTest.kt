package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DemoTest {
    @Before fun de() { I18n.lang = "de" }

    private val today = LocalDate.parse("2027-03-10")
    private var writes = 0
    private val demo = Demo({ File("src/main/assets/demo/$it").readText() }, { today }, { writes++ })
    private fun call(name: String, args: JSONObject = JSONObject()) = JSONObject(demo.respond(name, args))

    @Test fun shiftsDatesAndTimestamps() {
        val s = Demo.shift("""{"date":"2026-11-28","startTimeSec":1795857161,"other":1795857161}""", 3)
        assertTrue(s.contains("2026-12-01"))
        assertTrue(s.contains("\"startTimeSec\":1796116361"))
        assertTrue(s.contains("\"other\":1795857161"))
    }

    @Test fun todayHasReadinessSleepAndActivity() {
        assertEquals(today.toString(), call("get_readiness_today").getString("as_of"))
        assertEquals(today.toString(), call("get_pmc_status").getString("date"))
        assertEquals(today.toString(), call("get_sleep", JSONObject().put("days", 1)).getJSONArray("nights").getJSONObject(0).getString("date"))
        val act = call("get_activity_detail", JSONObject().put("date", today.toString()))
        assertEquals(today.toString(), act.getJSONObject("activity").getString("date"))
        assertTrue(act.getJSONArray("other_activities_on_date").length() > 0)
        assertEquals("no_activity", call("get_activity_detail", JSONObject().put("date", today.minusDays(40).toString())).getString("status"))
    }

    @Test fun planCoversTwoWeeksAhead() {
        val p = call("get_planned_workouts", JSONObject().put("start_date", today.minusDays(2).toString()).put("end_date", today.plusDays(13).toString()))
        val dates = (0 until p.getJSONArray("sessions").length()).map { LocalDate.parse(p.getJSONArray("sessions").getJSONObject(it).getString("date")) }
        assertTrue(dates.contains(today))
        assertTrue(dates.any { it.isAfter(today.plusDays(9)) })
        assertTrue(dates.all { !it.isBefore(today.minusDays(2)) && !it.isAfter(today.plusDays(13)) })
    }

    @Test fun profileGoalAndPlace() {
        val ctx = call("get_athlete_context")
        assertEquals("Alex", Greeting.name(ctx))
        assertEquals("Musterstadt", Weather.place(ctx)!!.city)
        val goal = Season.parseGoal(ctx)
        assertTrue(goal.toString(), goal.date!!.isAfter(today))
        assertEquals(java.time.DayOfWeek.SUNDAY, goal.date!!.dayOfWeek)
    }

    @Test fun nutritionHasMealsAndWrites() {
        val zone = java.time.ZoneId.systemDefault()
        val args = JSONObject().put("start_date", today.minusDays(14).toString()).put("end_date", today.minusDays(1).toString())
        val before = call("food_log_get", args).getJSONArray("entries").length()
        assertTrue(before > 20)
        val f = Nutrition.Favorite("Banane", 105.0, 1.0, 27.0, 0.0)
        val at = today.minusDays(1).atTime(16, 0).atZone(zone)
        assertTrue(demo.respond("food_log_entry", Nutrition.entryArgs(f, "snack", at)).contains("ok"))
        assertEquals(1, writes)
        val log = call("food_log_get", args)
        assertEquals(before + 1, log.getJSONArray("entries").length())
        val daily = call("get_daily_metrics", JSONObject().put("days", 30))
        assertNotNull(Nutrition.build(log, call("nutrition_targets_get"), daily, emptyList(), null, today.minusDays(1), zone = zone))
        assertTrue(call("food_log_get", JSONObject().put("start_date", today.minusWeeks(8).toString()).put("end_date", today.toString()).put("aggregate", "weekly"))
            .getJSONArray("weekly_summaries").length() >= 8)
    }

    @Test fun progressAndMore() {
        assertTrue(Progress.disciplines(call("get_analytics_summary", JSONObject().put("days", 28))).isNotEmpty())
        assertTrue(call("get_power_curve", JSONObject().put("window_days", 90)).getJSONArray("points").length() > 0)
        assertTrue(call("hevy_get_workouts", JSONObject().put("page", 1)).getJSONArray("workouts").length() > 0)
        assertTrue(call("garmin_get_sleep", JSONObject().put("start_date", today.toString())).getJSONArray("records").getJSONObject(0).getString("calendarDate") == today.toString())
        assertNotNull(Weather.commute(call("get_weather_forecast"), today.plusDays(1).toString()))
        assertTrue(Onboarding.connectedApps(demo.respond("athletedata_subscription_status", JSONObject())).contains("garmin"))
        assertTrue(demo.toolNames().size > 50)
        val hist = call("get_daily_metrics", JSONObject().put("start", today.minusDays(91).toString()).put("end", today.toString()))
        assertTrue(hist.getJSONArray("rows").length() > 60)
    }

    @Test fun unknownToolFailsGently() {
        assertTrue(runCatching { demo.respond("classpass_book_class", JSONObject()) }.exceptionOrNull() is McpException)
    }

    @Test fun beginAndEndRestoresPrefs() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("demo_test", 0)
        p.edit().clear().putString("lang", "en").putInt("tour_v", 3).putStringSet("s", setOf("a", "b")).commit()
        Demo.begin(p)
        assertTrue(p.getBoolean(Demo.PREF, false))
        assertTrue(p.getBoolean("onboarded", false))
        p.edit().putString("first_name", "Alex").putInt("tour_v", 9).commit()
        Demo.end(p)
        assertFalse(p.getBoolean(Demo.PREF, false))
        assertFalse(p.contains("first_name"))
        assertFalse(p.contains("onboarded"))
        assertEquals(3, p.getInt("tour_v", 0))
        assertEquals("en", p.getString("lang", null))
        assertEquals(setOf("a", "b"), p.getStringSet("s", null))
    }
}
