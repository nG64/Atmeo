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
        val s = Demo.shift("""{"date":"2026-11-28","startTimeSec":1795850400,"other":1795850400}""", 3)
        assertTrue(s.contains("2026-12-01"))
        assertTrue(s.contains("\"startTimeSec\":1796109600"))
        assertTrue(s.contains("\"other\":1795850400"))
    }

    @Test fun yearAgoIsSmallerThanNow() {
        fun week(from: LocalDate) = call("get_analytics_summary", JSONObject().put("start", from.toString()).put("end", from.plusDays(2).toString()))
        val y = Compare.yearAgo(week(today.minusDays(2)), week(today.minusDays(366)))!!
        assertEquals(21.2, y.hoursNow, 0.01); assertEquals(11.7, y.hoursThen, 0.01)       // 21,2 × 0,55
        assertEquals(384.8, y.kmNow!!, 0.01); assertEquals(211.6, y.kmThen!!, 0.11)
    }

    @Test fun todayHasReadinessSleepAndActivity() {
        assertEquals(today.toString(), call("get_readiness_today").getString("as_of"))
        assertEquals(today.toString(), call("get_pmc_status").getString("date"))
        assertEquals(today.toString(), call("get_sleep", JSONObject().put("days", 1)).getJSONArray("nights").getJSONObject(0).getString("date"))
        val act = call("get_activity_detail", JSONObject().put("date", today.toString()))
        assertEquals(today.toString(), act.getJSONObject("activity").getString("date"))
        assertTrue(act.getJSONArray("other_activities_on_date").length() > 0)
        assertEquals("no_activity", call("get_activity_detail", JSONObject().put("date", today.plusDays(1).toString())).getString("status"))
    }

    /** Jede Einheit aus „Alle Einheiten“ lässt sich öffnen und hat einen Verlauf (sonst wäre der Vergleich in der Demo leer). */
    @Test fun sessionsFromTheListCanBeOpened() {
        val list = Progress.sessions(call("analyze_pattern", JSONObject().put("view", "sessions").put("start", today.minusDays(80).toString()).put("end", today.minusDays(5).toString())))
            .filter { it.sport in setOf("ride", "run", "swim", "strength") }
        assertTrue(list.size > 20)
        list.take(25).forEach { s ->
            val day = call("get_activity_detail", JSONObject().put("date", s.date.take(10)))
            val names = listOf(day.getJSONObject("activity").getString("name")) + day.optJSONArray("other_activities_on_date").objects().map { it.optString("name") }
            assertTrue("${s.date} ${s.name} in $names", s.name in names)
        }
        val ride = list.first { it.sport == "ride" }
        val id = "demo-ride@${ride.date.take(10)}@${ride.name}"
        assertEquals(ride.name, call("get_activity_detail", JSONObject().put("source_activity_id", id)).getJSONObject("activity").getString("name"))
        val d = RideStream.parse(call("get_activity_stream", JSONObject().put("source_activity_id", id)))!!
        assertTrue(d.has(d.watts)); assertTrue(SessionCompare.totalKm(d) > 1)
    }

    /** Übersicht → Rad, Laufen …: nur diese Sportart, und zwar dieselben Einheiten wie in „Alle Einheiten“; jede lässt sich öffnen. */
    @Test fun sportListsShowOnlyTheirSport() {
        fun list(days: Long, sport: String?) = Progress.sessions(call("analyze_pattern", JSONObject().put("view", "sessions").put("start", today.minusDays(days - 1).toString()).put("end", today.toString())
            .apply { sport?.let { put("group", JSONObject().put("sport", it)) } }))
        for (days in listOf(14L, 28L, 90L, 365L)) { val all = list(days, null)
            for (sport in listOf("ride", "run", "swim", "strength")) { val some = list(days, sport)
                assertEquals("$sport $days", all.filter { it.sport == sport }.map { it.date to it.name }, some.map { it.date to it.name }); assertTrue("$sport $days leer", some.isNotEmpty()) } }
        list(28, "swim").forEach { s -> val day = call("get_activity_detail", JSONObject().put("date", s.date.take(10)))
            assertTrue(s.name in listOf(day.getJSONObject("activity").getString("name")) + day.optJSONArray("other_activities_on_date").objects().map { it.optString("name") }) }
    }

    /** Auf Englisch bleibt kein deutscher Name in der Demo stehen (Rennen und Ort heißen in beiden Sprachen gleich). */
    @Test fun englishDemoHasNoGermanNames() {
        I18n.lang = "en"
        try {
            val range = JSONObject().put("start_date", today.minusDays(60).toString()).put("end_date", today.plusDays(20).toString()).put("start", today.minusDays(300).toString()).put("end", today.toString())
            val answers = listOf("get_planned_workouts", "food_log_get", "google_calendar_get_events", "list_workouts_on_watch", "hevy_get_workouts", "garmin_get_activities")
                .map { it to demo.respond(it, range) } + listOf("sessions", "summary").map { it to demo.respond("analyze_pattern", JSONObject(range.toString()).put("view", it)) } +
                (0L..14L).map { "Einheit vor $it Tagen" to demo.respond("get_activity_detail", JSONObject().put("date", today.minusDays(it).toString())) }
            val german = Regex("[äöüßÄÖÜ]|\\b(Lauf|Lange[rs]?|Lockere[rs]?|Kraft|Rad\\w*|Arbeitsweg\\w*|Schwimm\\w*|Schwelle|und|mit|Kurzhantel\\w*|Ruhetag|Steigerung\\w*)\\b")
            fun texts(x: Any?): List<String> = when (x) {
                is JSONObject -> x.keys().asSequence().toList().flatMap { k -> val v = x.opt(k); if (v is String) (if (k in setOf("title", "name", "description", "summary", "label", "activityName")) listOf(v) else emptyList()) else texts(v) }
                is org.json.JSONArray -> (0 until x.length()).flatMap { texts(x.opt(it)) }
                else -> emptyList()
            }
            answers.forEach { (what, json) ->
                val bad = texts(if (json.startsWith("[")) org.json.JSONArray(json) else JSONObject(json)).filter { german.containsMatchIn(it) }.toSet()
                assertTrue("$what: $bad", bad.isEmpty())
            }
        } finally { I18n.lang = "de" }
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
