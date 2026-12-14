package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Demo-Modus: beantwortet die Tool-Aufrufe der App mit eingebauten, erfundenen Beispieldaten
 * (Beispiel-Athletin „Alex“, Rennen „Langdistanz Musterstadt“). Es geht keine Anfrage ins Netz.
 *
 * Die Beispieldaten sind um einen festen Tag ([ANCHOR]) herum aufgenommen und werden beim Lesen
 * so verschoben, dass [ANCHOR] immer „heute“ ist.
 */
class Demo(
    private val read: (String) -> String,
    private val today: () -> LocalDate = { LocalDate.now() },
    /** Wird bei jeder „gespeicherten“ Aktion gerufen (Hinweis: nichts gesendet). */
    private val onWrite: () -> Unit = {},
) {
    companion object {
        /** „Heute“ der Beispieldaten. */
        val ANCHOR: LocalDate = LocalDate.parse("2026-11-28")
        private val DATE = Regex("(?<!\\d)(20\\d\\d-\\d\\d-\\d\\d)(?!\\d)")
        private val EPOCH = Regex("(\"(?:startTimeSec|startTimeInSeconds|endTimeInSeconds|[A-Za-z]*TimeSec)\"\\s*:\\s*)(1[78]\\d{8})")

        /** Verschiebt alle Daten (JJJJ-MM-TT) und Zeitstempel im Text um [days] Tage. */
        fun shift(text: String, days: Long): String {
            if (days == 0L) return text
            val d = DATE.replace(text) { m -> runCatching { LocalDate.parse(m.value).plusDays(days).toString() }.getOrDefault(m.value) }
            return EPOCH.replace(d) { m -> m.groupValues[1] + (m.groupValues[2].toLong() + days * 86_400) }
        }

        /** Antwort auf Schreib-Aufrufe im Demo-Modus. */
        val OK: String = JSONObject().put("status", "ok").put("demo", true).toString()

        private val WRITES = setOf(
            "push_workout_to_watch", "delete_workout_from_watch", "update_workout_on_watch", "food_log_entry", "food_log_update",
            "food_log_delete", "coaching_note_create", "coaching_note_delete", "set_activity_feedback", "athlete_preference_update",
            "nutrition_targets_set", "body_measurement_log",
        )

        const val PREF = "demo_mode"
        private const val BACKUP = "demo_backup"

        /** Merkt sich alle Einstellungen von vorher und schaltet die Demo ein. */
        fun begin(p: android.content.SharedPreferences) {
            if (p.getBoolean(PREF, false)) return
            val snap = snapshot(p)
            p.edit().putString(BACKUP, snap).putBoolean(PREF, true).putBoolean("onboarded", true).putBoolean("tour_pending", true).apply()
        }

        /** Stellt die Einstellungen von vor der Demo wieder her – von der Demo bleibt nichts zurück. */
        fun end(p: android.content.SharedPreferences) {
            val snap = p.getString(BACKUP, null)
            p.edit().clear().apply { snap?.let { restore(this, it) } }.commit()
        }

        fun snapshot(p: android.content.SharedPreferences): String {
            val o = JSONObject()
            p.all.forEach { (k, v) ->
                when (v) {
                    is String -> o.put(k, JSONArray().put("s").put(v))
                    is Boolean -> o.put(k, JSONArray().put("b").put(v))
                    is Int -> o.put(k, JSONArray().put("i").put(v))
                    is Long -> o.put(k, JSONArray().put("l").put(v))
                    is Float -> o.put(k, JSONArray().put("f").put(v.toDouble()))
                    is Set<*> -> o.put(k, JSONArray().put("set").put(JSONArray(v.map { it.toString() })))
                }
            }
            return o.toString()
        }

        fun restore(e: android.content.SharedPreferences.Editor, snap: String) {
            val o = runCatching { JSONObject(snap) }.getOrNull() ?: return
            o.keys().forEach { k ->
                val a = o.getJSONArray(k)
                when (a.getString(0)) {
                    "s" -> e.putString(k, a.getString(1))
                    "b" -> e.putBoolean(k, a.getBoolean(1))
                    "i" -> e.putInt(k, a.getInt(1))
                    "l" -> e.putLong(k, a.getLong(1))
                    "f" -> e.putFloat(k, a.getDouble(1).toFloat())
                    "set" -> e.putStringSet(k, a.getJSONArray(1).let { s -> (0 until s.length()).map { s.getString(it) }.toSet() })
                }
            }
        }

        fun fromAssets(ctx: android.content.Context): Demo {
            val app = ctx.applicationContext
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            return Demo({ name -> app.assets.open("demo/$name").bufferedReader().use { it.readText() } }, onWrite = {
                main.post { android.widget.Toast.makeText(app, t("✓ Gespeichert (Demo – nichts gesendet)", "✓ Saved (demo – nothing sent)"), android.widget.Toast.LENGTH_SHORT).show() }
            })
        }
    }

    /** Lokal gemerkte Aktionen der Demo (gehen beim Beenden verloren). */
    private val foodAdded = mutableListOf<JSONObject>()
    private val watchAdded = mutableListOf<JSONObject>()

    private val offset get() = ChronoUnit.DAYS.between(ANCHOR, today())
    private fun file(name: String, anchor: LocalDate = ANCHOR) = shift(read(name), ChronoUnit.DAYS.between(anchor, today()))
    private fun obj(name: String, anchor: LocalDate = ANCHOR) = JSONObject(file(name, anchor))
    private fun JSONObject.date(key: String) = optString(key).takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    fun toolNames(): List<String> = read("tools.txt").trim().split(Regex("\\s+"))

    /** Antwort (JSON-Text) auf einen Tool-Aufruf. */
    fun respond(name: String, args: JSONObject): String {
        if (name in WRITES) { remember(name, args); onWrite(); return OK }
        val today = today()
        return when (name) {
            "athletedata_subscription_status" ->
                "Apps connected to this athletedata account right now: garmin, withings, hevy, google_calendar. Your plan is ACTIVE (demo)."
            "get_readiness_today" -> obj("readiness.json", LocalDate.parse("2026-11-27")).apply {
                put("as_of", today.toString()).put("readiness_score", 82).put("recovery_score", 78).put("verdict", "steady")
                put("night_of", "${today.minusDays(1)} (asleep 22:48)")
                put("readiness_call", JSONObject().put("call", "train").put("why", "HRV and resting heart rate are in your normal range"))
                optJSONObject("context")?.put("sleep_debt_min", 40)?.put("hrv", 54)?.put("hrv_z", 0.6)
            }.toString()
            "get_pmc_status" -> obj("pmc.json", LocalDate.parse("2026-11-27")).toString()
            "get_sleep" -> obj("sleep.json", LocalDate.parse("2026-11-27")).apply {
                val days = args.optInt("days", 0)
                val n = optJSONArray("nights")
                if (days > 0 && n != null && n.length() > days) put("nights", JSONArray(n.objects().take(days)))
            }.toString()
            "garmin_get_sleep" -> {
                val d = args.optString("start_date").ifBlank { today.toString() }
                val shiftDays = ChronoUnit.DAYS.between(LocalDate.parse("2026-11-28"), LocalDate.parse(d))
                val rec = JSONObject(shift(read("night_timeline.json"), shiftDays))
                JSONObject().put("records", JSONArray().put(rec)).toString()
            }
            "get_planned_workouts" -> plan(args).toString()
            "get_activity_detail" -> activity(args).toString()
            "get_athlete_context" -> context().toString()
            "get_weather_forecast" -> obj("weather.json", LocalDate.parse("2026-11-29")).apply {
                // gleiche Stunden auch für morgen, damit das Pendel-Wetter immer etwas zeigt
                val h = getJSONObject("hourly")
                val n = h.getJSONArray("time").length()
                for (k in h.keys().asSequence().toList()) {
                    val a = h.getJSONArray(k)
                    for (i in 0 until n) a.put(if (k == "time") LocalDate.parse(a.getString(i).take(10)).plusDays(1).toString() + a.getString(i).drop(10) else a.get(i))
                }
                put("current", JSONObject().put("temperature_2m", 7.0).put("weather_code", 3))
            }.toString()
            "get_anomalies" -> file("anomalies.json")
            "list_workouts_on_watch" -> watch(args).toString()
            "analyze_pattern" -> when (args.optString("view")) {
                "compare" -> if (args.optJSONObject("group")?.optString("kind") == "late_bedtime")
                    """{"status":"ok","view":"compare","in_group":{"n":48,"mean":49.2},"others":{"n":309,"mean":53.6},"diff":-4.4,"diff_pct_of_others":-8.2,"enough":true,"cutoff":{"median":"22:40","threshold":"23:40","nights":357}}"""
                else """{"status":"ok","view":"compare","in_group":{"n":41,"mean":50.1},"others":{"n":316,"mean":53.2},"diff":-3.1,"diff_pct_of_others":-5.8,"enough":true}"""
                "weekday" -> """{"status":"ok","view":"weekday","by_weekday":[{"label":"Mon","n":25,"value":7.3},{"label":"Tue","n":25,"value":7.1},{"label":"Wed","n":26,"value":7.4},{"label":"Thu","n":26,"value":7.2},{"label":"Fri","n":26,"value":6.9},{"label":"Sat","n":26,"value":8.1},{"label":"Sun","n":23,"value":7.6}],"lowest":{"day":"Fri","mean":6.9,"others_mean":7.45,"sd_units":0.6,"stands_apart":false},"highest":{"day":"Sat","mean":8.1,"others_mean":7.25,"sd_units":1.2,"stands_apart":true}}"""
                "scatter" -> """{"status":"ok","view":"scatter","n":341,"r":0.31,"slope_y_per_x":2.4,"enough":true}"""
                else -> sessions(args).toString()
            }
            "analyze_dose_response" -> if (args.optString("stimulus_type") == "strength")
                """{"status":"ok","bins":{"low":{"n":9,"dose_range":[20,38],"median_delta":0.5},"med":{"n":9,"dose_range":[38,55],"median_delta":-1},"high":{"n":8,"dose_range":[55,90],"median_delta":-2.5}}}"""
            else """{"status":"ok","bins":{"low":{"n":17,"dose_range":[60,95],"median_delta":-1.5},"med":{"n":17,"dose_range":[95,140],"median_delta":-4},"high":{"n":16,"dose_range":[140,320],"median_delta":-7.5}}}"""
            "get_connection_status" -> JSONObject().put("connections", JSONArray()
                .put(JSONObject().put("provider", "garmin").put("label", "Garmin").put("state", "live").put("stores_records", true).put("newest_record_date", today.toString()))
                .put(JSONObject().put("provider", "hevy").put("label", "Hevy").put("state", "live").put("stores_records", true).put("newest_record_date", today.minusDays(2).toString()))
                .put(JSONObject().put("provider", "withings").put("label", "Withings").put("state", "live").put("stores_records", true).put("newest_record_date", today.minusDays(1).toString()))
                .put(JSONObject().put("provider", "google-calendar").put("label", "Google Calendar").put("state", "live").put("stores_records", false))).toString()
            "get_data_coverage" -> JSONObject().put("period", JSONObject().put("end", today.toString()).put("days", 28))
                .put("metrics", JSONObject()
                    .put("activities", JSONObject().put("days_present", 18).put("sources", JSONObject().put("garmin", 15).put("hevy", 6)))
                    .put("sleep", JSONObject().put("days_present", 28).put("sources", JSONObject().put("garmin", 28)))
                    .put("hrv", JSONObject().put("days_present", 28).put("sources", JSONObject().put("garmin", 28)))
                    .put("weight", JSONObject().put("days_present", 20).put("sources", JSONObject().put("withings", 20))))
                .put("no_activity_ranges", JSONArray()).toString()
            "garmin_get_activities" -> file("routes.json")
            "get_activity_stream" -> stream().toString()
            "get_historical_weather" -> """{"daily":{"time":[],"temperature_2m_max":[]}}"""
            "get_daily_metrics" -> daily(args).toString()
            "get_analytics_summary" -> summary(args)
            "google_calendar_get_events" -> file("calendar.json")
            "withings_get_measurements" -> weights().toString()
            "get_performance_estimates" -> file("perf.json")
            "get_race_prediction" -> JSONObject()
                .put("band", JSONObject().put("low", "1h44m00s").put("high", "1h53m00s"))
                .put("centre", "1h48m30s").toString()
            "food_log_get" -> food(args).toString()
            "nutrition_targets_get" -> """{"targets":null,"today":{"targets":null}}"""
            "get_power_curve" -> curve(if (args.optInt("window_days", 90) > 90) "power365" else "power90")
            "get_pace_curve" -> curve(if (args.optInt("window_days", 90) > 90) "pace365" else "pace90")
            "hevy_get_workouts" ->
                if (args.optInt("page", 1) > 1) """{"workouts":[],"page_count":1}""" else obj("hevy.json").put("page_count", 1).toString()
            "get_intensity_distribution" -> file("analysis_intensity.json")
            "get_load_balance" -> file("analysis_balance.json")
            "get_efficiency_trend" -> file("analysis_efficiency.json")
            "reality_check_goal" -> JSONObject()
                .put("current_value_check", JSONObject()
                    .put("ride", JSONObject().put("ftp_watts", 215).put("best_20min_power_watts", 227))
                    .put("run", JSONObject().put("our_race_estimates", JSONObject().put("5k", "24m03s").put("10k", "49m28s").put("half_marathon", "1h48m44s").put("marathon", "3h52m28s"))
                        .put("proven_no_slower_than", JSONObject().put("5k", "24m40s").put("10k", "51m10s"))
                        .put("not_covered_in_stored_history", JSONArray().put("marathon"))))
                .put("pmc_status", JSONObject().put("ctl", 58.2).put("fitness_trend", "rising"))
                .put("training_trends_28d", JSONObject().put("training", JSONObject().put("total_duration_minutes", 1920))).toString()
            "race_results_lookup" -> {
                val who = args.optString("athlete_name").ifBlank { "Alex" }
                "$who — IRONMAN (ironman)\nFinish: 11:42:10\nPlacement: overall 412, gender 350, M35 58\nSplits:\n" +
                    "  Swim: 1:12:40 (pos 690)\n  T1: 0:06:12\n  Bike: 5:48:20 (pos 455)\n  T2: 0:04:30\n  Run: 4:30:28 (pos 380)\n"
            }
            else -> throw McpException(t("Im Demo-Modus nicht verfügbar", "Not available in demo mode"))
        }
    }

    /** Erfundene Rundstrecke (kein echter Ort), damit Teilen mit Strecke auch in der Demo geht. */
    private fun stream(): JSONObject {
        val samples = JSONArray()
        for (i in 0..240) {
            val a = i / 240.0 * 2 * Math.PI
            val r = 0.03 * (1 + 0.28 * Math.sin(3 * a) + 0.12 * Math.cos(5 * a + 1))
            samples.put("t=${i * 20} pos${"%.5f".format(java.util.Locale.US, 50.0 + r * Math.sin(a) * 0.7)},${"%.5f".format(java.util.Locale.US, 8.0 + r * Math.cos(a) * 1.3)}")
        }
        return JSONObject().put("stream", JSONObject().put("samples", samples))
    }

    private fun remember(name: String, args: JSONObject) {
        when (name) {
            "food_log_entry" -> {
                val at = args.optString("logged_at").takeIf { it.isNotBlank() }
                    ?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull() } ?: java.time.Instant.now()
                foodAdded += JSONObject().put("mealType", args.optString("meal_type", "snack")).put("description", args.optString("description"))
                    .put("date", at.atZone(ZoneId.systemDefault()).toLocalDate().toString()).put("loggedAt", at.toString())
                    .put("calories", args.optDouble("calories", 0.0)).put("proteinGrams", args.optDouble("protein_grams", 0.0))
                    .put("carbsGrams", args.optDouble("carbs_grams", 0.0)).put("fatGrams", args.optDouble("fat_grams", 0.0))
            }
            "push_workout_to_watch" -> watchAdded += JSONObject()
                .put("date", args.optString("date").ifBlank { today().toString() })
                .put("title", args.optString("title"))
                .put("workout_id", "demo-${watchAdded.size + 1}").put("stale", false)
        }
    }

    private fun curve(key: String): String = obj("curves.json").optJSONObject(key)?.toString() ?: "{}"

    private fun inRange(d: LocalDate?, args: JSONObject, from: String, to: String): Boolean {
        d ?: return false
        val a = args.optString(from).takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.take(10)) }
        val b = args.optString(to).takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.take(10)) }
        return (a == null || !d.isBefore(a)) && (b == null || !d.isAfter(b))
    }

    private fun plan(args: JSONObject): JSONObject {
        val near = obj("plan_weeks.json").getJSONArray("sessions").objects()
        val lastNear = near.mapNotNull { it.date("date") }.maxOrNull()
        val far = obj("plan120.json").optJSONArray("sessions")?.objects().orEmpty().filter { s -> s.date("date")?.let { lastNear == null || it.isAfter(lastNear) } == true }
        val today = today()
        val all = (near + far).map { s ->
            val d = s.date("date")
            // In der Demo ist (fast) alles erledigt, was schon vorbei ist.
            if (d != null && d.isBefore(today) && s.optString("status") == "skipped" && s.optString("sport") != "Run") s.put("status", "completed")
            s
        }
        return JSONObject().put("sessions", JSONArray(all.filter { inRange(it.date("date"), args, "start_date", "end_date") }))
    }

    private fun watch(args: JSONObject): JSONObject {
        val today = today()
        val base = plan(JSONObject().put("start_date", today.toString()).put("end_date", today.plusDays(7).toString()))
            .getJSONArray("sessions").objects().filter { it.optString("sport") !in setOf("Rest", "Strength") }.take(5)
            .mapIndexed { i, s -> JSONObject().put("date", s.optString("date")).put("title", s.optString("title")).put("workout_id", "demo-w$i").put("stale", false) }
        val all = base + watchAdded
        val list = if (args.optBoolean("only_past")) all.filter { it.date("date")?.isBefore(today) == true } else all
        return JSONObject().put("workouts", JSONArray(list))
    }

    private fun activity(args: JSONObject): JSONObject {
        val id = args.optString("source_activity_id")
        if (id.isNotBlank()) {
            val base = when {
                id.startsWith("a1b2c3d4") -> obj("strength_detail.json")
                id.contains("swim") -> obj("swim_detail.json")
                else -> obj("ride_detail.json")
            }
            val a = base.getJSONObject("activity")
            // Draußen-Fahrten mit GPS (erfundene Runde aus stream()), damit „Strecke zeigen“ beim Teilen etwas hat
            if (a.optString("sportType").contains("Ride", true) && id != "demo-ride-0001" && !a.has("startLat")) a.put("startLat", 50.0).put("startLng", 8.0)
            when (id) {
                "10000000002" -> a.put("name", "Feierabendrunde").put("sourceActivityId", id).put("distanceMeters", 30350).put("elapsedSec", 4262).put("trainingLoad", 82)
                "demo-ride-0001" -> a.put("name", "Indoor-Intervalle").put("source", "rouvy").put("sourceActivityId", id).put("distanceMeters", 33300).put("elapsedSec", 3600).put("trainingLoad", 74)
            }
            return base
        }
        val date = args.optString("date").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.take(10)) } ?: today()
        val ride = obj("ride_detail.json")
        if (ride.getJSONObject("activity").date("date") == date) {
            ride.getJSONObject("activity").let { if (!it.has("startLat")) it.put("startLat", 50.0).put("startLng", 8.0) }
            val others = JSONObject(read("activities.json")).optJSONArray("other_activities_on_date")
            return ride.put("other_activities_on_date", others ?: JSONArray())
        }
        val swim = obj("swim_detail.json")
        if (swim.getJSONObject("activity").date("date") == date) return swim
        val strength = obj("strength_detail.json")
        if (date == today().minusDays(3)) return strength.apply { getJSONObject("activity").put("date", date.toString()) }
        return JSONObject().put("status", "no_activity").put("message", "No activity on $date")
    }

    private fun context(): JSONObject {
        val files = JSONArray()
        JSONObject(read("profile_mem.json")).getJSONObject("memory").getJSONArray("files").objects().forEach { files.put(it) }
        // Zielrennen: um ganze Wochen verschieben, damit der Renntag ein Sonntag bleibt
        val weeks = Math.floorDiv(offset, 7L)
        val goals = JSONObject(shift(read("goals.json"), weeks * 7)).getJSONObject("memory").getJSONArray("files")
        goals.objects().forEach { files.put(it) }
        files.put(JSONObject().put("slug", "location").put("content", "City: Musterstadt\nCoordinates: 51.16, 10.45"))
        return JSONObject().put("memory", JSONObject().put("files", files))
    }

    private fun sessions(args: JSONObject): JSONObject {
        val src = if (args.optString("sport").contains("swim", true)) "swim_sessions.json" else "recap_sessions.json"
        val all = obj(src).getJSONArray("sessions").objects()
        return JSONObject().put("sessions", JSONArray(all.filter { inRange(it.date("date"), args, "start", "end") }))
    }

    private fun daily(args: JSONObject): JSONObject {
        val today = today()
        val hist = obj("history.json").getJSONArray("rows").objects().associateBy { it.optString("date") }
        val recent = obj("daily.json").getJSONArray("rows").objects().associateBy { it.optString("date") }
        var w = 70.3
        val rows = hist.keys.sorted().map { d ->
            val r = JSONObject(hist.getValue(d).toString())
            recent[d]?.let { x -> x.keys().forEach { k -> r.put(k, x.get(k)) } }
            if (r.has("weight")) w = r.optDouble("weight", w)
            val load = r.optDouble("dailyLoad", 0.0).let { if (it.isNaN()) 0.0 else it }
            r.put("bmrKcal", 1820).put("activeKcal", (650 + load * 6).toInt()).put("burnKcal", (1820 + 650 + load * 6).toInt())
            if (!r.has("weight")) r.put("weight", JSONObject.NULL)
            if (d == today.toString()) r.put("burnPartial", true)
            r
        }
        val days = args.optInt("days", 0)
        val list = if (days > 0) rows.filter { inRange(it.date("date"), JSONObject().put("s", today.minusDays(days - 1L).toString()).put("e", today.toString()), "s", "e") }
        else rows.filter { inRange(it.date("date"), args, "start", "end") }
        return JSONObject().put("rows", JSONArray(list))
    }

    private fun summary(args: JSONObject): String {
        val start = args.optString("start")
        val s = runCatching { LocalDate.parse(start) }.getOrNull()
        val e = runCatching { LocalDate.parse(args.optString("end")) }.getOrNull()
        if (s != null && e != null && args.has("include") && ChronoUnit.DAYS.between(s, e) in 60..120) return recapContext(s, e).toString()
        return when {
            start.endsWith("-01-01") && args.optString("end").endsWith("-06-30") -> file("year_older.json")
            start.endsWith("-01-01") -> file("year.json")
            else -> file("training.json")
        }
    }

    /** 12 Wochen Umfang für Vergleiche und Archiv im Wochenrückblick (Wochen beginnen am Montag). */
    private fun recapContext(start: LocalDate, end: LocalDate): JSONObject {
        val base = obj("training.json")
        val hours = listOf(9.4, 11.1, 8.2, 12.6, 6.3, 13.2, 10.8, 14.1, 12.0, 8.9, 15.5, base.getJSONObject("range_totals").optDouble("hours", 12.0))
        val first = start.with(java.time.DayOfWeek.MONDAY)
        val n = (ChronoUnit.WEEKS.between(first, end) + 1).toInt().coerceIn(1, hours.size)
        val weeks = JSONArray()
        hours.takeLast(n).forEachIndexed { i, h ->
            weeks.put(JSONObject().put("week", first.plusWeeks(i.toLong()).toString()).put("hours", h).put("load", (h * 52).toInt())
                .put("sessions", (h / 1.4).toInt()).put("days_covered", 7).put("is_partial_week", false))
        }
        val last = first.plusWeeks(n - 1L)
        // Längste Radfahrt fällt in die letzte Woche – zeigt das Abzeichen „Längste Radfahrt seit 12 Wochen“.
        val rec = JSONObject().put("by_sport", JSONObject()
            .put("ride", JSONObject().put("best_day", JSONObject().put("date", last.plusDays(5).toString()).put("distance_display", "152.7km")))
            .put("run", JSONObject().put("best_day", JSONObject().put("date", first.plusWeeks(3).plusDays(6).toString()).put("distance_display", "21.1km"))))
        return JSONObject().put("period", "$first to $end").put("range_totals", JSONObject().put("hours", hours.takeLast(n).sum()))
            .put("weekly_volume", weeks).put("daily_records", rec)
            .put("hr_zones", JSONObject().put("total_hours", 60).put("zones", JSONObject()
                .put("z1", JSONObject().put("hours", 9.0)).put("z2", JSONObject().put("hours", 36.0)).put("z3", JSONObject().put("hours", 11.0))
                .put("z4", JSONObject().put("hours", 3.4)).put("z5", JSONObject().put("hours", 0.6))))
    }

    private fun weights(): JSONObject {
        val zone = ZoneId.systemDefault()
        val m = obj("history.json").getJSONArray("rows").objects().filter { it.has("weight") }.map { r ->
            JSONObject().put("date", LocalDate.parse(r.optString("date")).atTime(6, 45).atZone(zone).toInstant().toString()).put("weight_kg", r.optDouble("weight"))
        }
        return JSONObject().put("measurements", JSONArray(m))
    }

    private val meals = listOf(
        listOf("breakfast", "Haferflocken mit Banane und Joghurt", 620, 24, 98, 14, 7, 30),
        listOf("lunch", "Nudeln mit Hähnchen und Gemüse", 880, 42, 110, 24, 12, 45),
        listOf("snack", "Proteinshake und Apfel", 230, 25, 24, 3, 15, 30),
        listOf("dinner", "Reis mit Lachs und Brokkoli", 760, 44, 82, 26, 19, 0),
        listOf("snack", "Magerquark mit Beeren", 260, 32, 20, 1, 21, 15),
    )

    private fun food(args: JSONObject): JSONObject {
        val today = today()
        val zone = ZoneId.systemDefault()
        val from = args.optString("start_date").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) } ?: today.minusDays(14)
        val to = args.optString("end_date").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) } ?: today
        if (args.optString("aggregate") == "weekly") {
            val weeks = JSONArray()
            var w = from
            var i = 0
            while (!w.isAfter(to)) {
                weeks.put(JSONObject().put("week_start", w.toString()).put("days_logged", if (i % 4 == 2) 3 else 6)
                    .put("avg_kcal_per_logged_day", 2650 + (i * 137) % 400).put("avg_protein_g", 125 + (i * 7) % 20).put("avg_carbs_g", 300 + (i * 23) % 60))
                w = w.plusWeeks(1); i++
            }
            return JSONObject().put("weekly_summaries", weeks)
        }
        val entries = JSONArray()
        val totals = JSONArray()
        var d = from
        while (!d.isAfter(to)) {
            // Heute erst die Mahlzeiten bis jetzt, an zwei Tagen der Woche nichts eingetragen
            val count = when {
                d == today -> meals.count { (it[6] as Int) <= java.time.LocalTime.now().hour }.coerceAtLeast(1)
                d.dayOfWeek.value == 3 || d.dayOfWeek.value == 7 -> 0
                else -> meals.size
            }
            var kcal = 0; var p = 0; var c = 0; var f = 0
            meals.take(count).forEach { m ->
                val at = d.atTime(m[6] as Int, m[7] as Int).atZone(zone).toInstant().toString()
                entries.put(JSONObject().put("mealType", m[0]).put("description", m[1]).put("date", d.toString()).put("loggedAt", at)
                    .put("calories", m[2]).put("proteinGrams", m[3]).put("carbsGrams", m[4]).put("fatGrams", m[5]))
                kcal += m[2] as Int; p += m[3] as Int; c += m[4] as Int; f += m[5] as Int
            }
            foodAdded.filter { it.optString("date") == d.toString() }.forEach { e ->
                entries.put(e)
                kcal += e.optDouble("calories", 0.0).toInt(); p += e.optDouble("proteinGrams", 0.0).toInt()
                c += e.optDouble("carbsGrams", 0.0).toInt(); f += e.optDouble("fatGrams", 0.0).toInt()
            }
            if (kcal > 0) totals.put(JSONObject().put("date", d.toString()).put("calories", kcal).put("protein", p).put("carbs", c).put("fat", f))
            d = d.plusDays(1)
        }
        return JSONObject().put("daily_totals", totals).put("entries", entries)
    }
}
