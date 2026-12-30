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
            "nutrition_targets_set", "body_measurement_log", "google_calendar_delete_event",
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
    private val events = java.util.concurrent.CopyOnWriteArrayList<JSONObject>()
    private var eventCount = 0
    private val rouvyAdded = java.util.concurrent.CopyOnWriteArrayList<JSONObject>()
    private val foodAdded = mutableListOf<JSONObject>()
    private val watchAdded = mutableListOf<JSONObject>()

    private val offset get() = ChronoUnit.DAYS.between(ANCHOR, today())
    private fun file(name: String, anchor: LocalDate = ANCHOR) = shift(read(name), ChronoUnit.DAYS.between(anchor, today()))
    private fun obj(name: String, anchor: LocalDate = ANCHOR) = JSONObject(file(name, anchor))
    private fun JSONObject.date(key: String) = optString(key).takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    fun toolNames(): List<String> = read("tools.txt").trim().split(Regex("\\s+"))

    /** Antwort (JSON-Text) auf einen Tool-Aufruf, in der Sprache der App. */
    fun respond(name: String, args: JSONObject): String = answer(name, args).let { if (I18n.en) DemoEnglish.translate(it) else it }

    private fun answer(name: String, args: JSONObject): String {
        if (name in WRITES) { remember(name, args); onWrite(); return OK }
        val today = today()
        return when (name) {
            "athletedata_subscription_status" ->
                "Apps connected to this athletedata account right now: garmin, withings, hevy, google_calendar. Your plan is ACTIVE (demo)."
            "get_readiness_today" -> obj("readiness.json", LocalDate.parse("2026-11-27")).apply {
                put("as_of", today.toString()).put("readiness_score", 84).put("recovery_score", 81).put("verdict", "steady")
                put("night_of", "${today.minusDays(1)} (asleep 22:52)")
                put("readiness_call", JSONObject().put("call", "train").put("why", "HRV and resting heart rate are in your normal range"))
                put("recovery_components", JSONObject().put("hrv", 1.8).put("rhr", 1.1).put("sleepContribution", 4.2).put("sleepDebt", -3.1))
                optJSONObject("context")?.put("sleep_debt_min", 95)?.put("hrv", 66)?.put("hrv_z", 0.8)?.put("resting_hr", 51)?.put("rhr_z", -0.4)?.put("respiratory_rate", 13.6)
            }.toString()
            "get_pmc_status" -> obj("pmc.json", LocalDate.parse("2026-11-27")).toString()
            "get_sleep" -> obj("sleep.json").apply {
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
                put("current", JSONObject().put("temperature_2m", 7.0).put("weather_code", 3).put("wind_direction_10m", 315).put("wind_speed_10m", 22.0).put("wind_gusts_10m", 38.0))
            }.toString()
            "get_anomalies" -> file("anomalies.json")
            "list_workouts_on_watch" -> watch(args).toString()
            "analyze_pattern" -> when (args.optString("view")) {
                "compare" -> if (args.optJSONObject("group")?.optString("kind") == "late_bedtime")
                    """{"status":"ok","view":"compare","in_group":{"n":44,"mean":57.9},"others":{"n":274,"mean":63.1},"diff":-5.2,"diff_pct_of_others":-8.2,"enough":true,"cutoff":{"median":"22:55","threshold":"23:55","nights":318}}"""
                else """{"status":"ok","view":"compare","in_group":{"n":36,"mean":59.4},"others":{"n":282,"mean":62.8},"diff":-3.4,"diff_pct_of_others":-5.4,"enough":true}"""
                "weekday" -> """{"status":"ok","view":"weekday","by_weekday":[{"label":"Mon","n":25,"value":7.3},{"label":"Tue","n":25,"value":7.1},{"label":"Wed","n":26,"value":7.4},{"label":"Thu","n":26,"value":7.2},{"label":"Fri","n":26,"value":6.9},{"label":"Sat","n":26,"value":8.1},{"label":"Sun","n":23,"value":7.6}],"lowest":{"day":"Fri","mean":6.9,"others_mean":7.45,"sd_units":0.6,"stands_apart":false},"highest":{"day":"Sat","mean":8.1,"others_mean":7.25,"sd_units":1.2,"stands_apart":true}}"""
                "scatter" -> """{"status":"ok","view":"scatter","n":306,"r":0.34,"slope_y_per_x":2.9,"enough":true}"""
                else -> sessions(args).toString()
            }
            "analyze_dose_response" -> if (args.optString("stimulus_type") == "strength")
                """{"status":"ok","bins":{"low":{"n":12,"dose_range":[18,32],"median_delta":0.5},"med":{"n":12,"dose_range":[32,44],"median_delta":-1.5},"high":{"n":11,"dose_range":[44,70],"median_delta":-3}}}"""
            else """{"status":"ok","bins":{"low":{"n":21,"dose_range":[55,88],"median_delta":-1},"med":{"n":21,"dose_range":[88,130],"median_delta":-3.5},"high":{"n":20,"dose_range":[130,270],"median_delta":-8}}}"""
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
            "garmin_get_activities" -> if (args.optInt("limit") == 500) garminList(args).toString() else file("routes.json")
            "get_activity_stream" -> args.optString("source_activity_id").let { id ->
                val ch = args.optString("channels")
                (if (!ch.contains("lat")) trace(id) else if (ch.contains("hr")) tracedRoute(id) else stream(id)).toString()
            }
            "get_historical_weather" -> if (!args.optBoolean("include_hourly")) """{"daily":{"time":[],"temperature_2m_max":[]}}""" else {
                // Erfundenes Wetter, jeden Tag ein wenig anders
                val day = LocalDate.parse(args.optString("start_date")); val k = day.toEpochDay().toInt(); val base = 11 - 9 * kotlin.math.cos((day.dayOfYear - 15) / 365.0 * 2 * Math.PI) + (k * 7 % 5) - 2
                val h = (0..23).toList(); JSONObject().put("timezone", java.time.ZoneId.systemDefault().id).put("hourly", JSONObject().put("time", JSONArray(h.map { "%sT%02d:00".format(day, it) }))
                    .put("temperature_2m", JSONArray(h.map { base + 4 * kotlin.math.sin((it - 9) / 24.0 * 2 * Math.PI) })).put("apparent_temperature", JSONArray(h.map { base - 2 + 4 * kotlin.math.sin((it - 9) / 24.0 * 2 * Math.PI) }))
                    .put("wind_speed_10m", JSONArray(h.map { 9 + k * 3 % 14 })).put("precipitation", JSONArray(h.map { 0 })).put("weather_code", JSONArray(h.map { k % 4 }))).toString()
            }
            "get_daily_metrics" -> daily(args).toString()
            "get_analytics_summary" -> summary(args)
            "log_completed_workout" -> JSONObject().put("result", "Logged ${args.optString("title")} on ${args.optString("date")} (activity_id demo-logged-1)").toString()
            "intervals_get_events" -> JSONObject().put("events", JSONArray(rouvyAdded.toList())).toString()
            "intervals_upsert_workout" -> {
                val id = args.optString("session_id").ifBlank { "demo-ride-${rouvyAdded.size + 1}" }
                rouvyAdded.removeAll { it.optString("id") == id }
                rouvyAdded += JSONObject().put("id", id).put("start_date_local", args.optString("date") + "T00:00:00").put("type", args.optString("sport")).put("name", args.optString("title")).put("category", "WORKOUT")
                "Created intervals.icu workout (id=$id)"
            }
            "intervals_delete_workout" -> { rouvyAdded.removeAll { it.optString("id") == args.optString("session_id") }; "Deleted intervals.icu workout (id=${args.optString("session_id")})" }
            "set_ftp", "set_thresholds" -> """{"ok":true}"""
            "google_calendar_get_events" -> calendar(args).toString()
            "google_calendar_create_event" -> JSONObject().put("id", "demo-event-${++eventCount}").also { e -> events += JSONObject().put("id", e.getString("id")).put("summary", args.optString("summary")).put("start", JSONObject().put("dateTime", args.optString("start_time"))).put("end", JSONObject().put("dateTime", args.optString("end_time"))); onWrite() }.toString()
            "withings_get_measurements" -> weights().toString()
            "get_performance_estimates" -> file("perf.json")
            "get_race_prediction" -> JSONObject()
                .put("band", JSONObject().put("low", "1h36m30s").put("high", "1h43m20s"))
                .put("centre", "1h39m50s").toString()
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
                    .put("ride", JSONObject().put("ftp_watts", 248).put("best_20min_power_watts", 261))
                    .put("run", JSONObject().put("our_race_estimates", JSONObject().put("5k", "21m36s").put("10k", "45m02s").put("half_marathon", "1h39m50s").put("marathon", "3h31m20s"))
                        .put("proven_no_slower_than", JSONObject().put("5k", "22m05s").put("10k", "46m20s"))
                        .put("not_covered_in_stored_history", JSONArray().put("marathon"))))
                .put("pmc_status", JSONObject().put("ctl", 61.2).put("fitness_trend", "rising"))
                .put("training_trends_28d", JSONObject().put("training", JSONObject().put("total_duration_minutes", 2180))).toString()
            "race_results_lookup" -> {
                val who = args.optString("athlete_name").ifBlank { "Alex" }
                "$who — IRONMAN (ironman)\nFinish: 12:08:45\nPlacement: overall 731, gender 604, M45 97\nSplits:\n" +
                    "  Swim: 1:09:30 (pos 540)\n  T1: 0:05:40\n  Bike: 6:02:15 (pos 812)\n  T2: 0:04:20\n  Run: 4:47:00 (pos 703)\n"
            }
            else -> throw McpException(t("Im Demo-Modus nicht verfügbar", "Not available in demo mode"))
        }
    }

    /** Erfundene Rundstrecke (kein echter Ort), damit Teilen mit Strecke auch in der Demo geht. */
    /** Erfundene Runde; jede Einheit bekommt ihre eigene Form. */
    private fun point(id: String, f: Double): String {
        val r0 = java.util.Random(id.hashCode().toLong()); val k = if (id.contains("@")) List(5) { r0.nextDouble() } else listOf(0.5, 0.5, 0.5, 0.5, 0.5)
        val a = f * 2 * Math.PI
        fun at(w: Double): Pair<Double, Double> {
            val r = 0.03 * (1 + (0.10 + 0.36 * k[0]) * Math.sin(3 * w + 6 * (k[1] - 0.5)) + 0.24 * k[2] * Math.cos(5 * w + 1) + 0.5 * (k[3] - 0.5) * Math.sin(2 * w))
            return r * Math.sin(w) * (0.4 + 0.6 * k[4]) to r * Math.cos(w) * 1.3
        }
        val (y, x) = at(a); val m = madeSession(id)?.second
        fun pos(lat: Double, lng: Double) = "pos${"%.5f".format(java.util.Locale.US, lat)},${"%.5f".format(java.util.Locale.US, lng)}"
        if (m == null) return pos(50.0 + y, 8.0 + x)
        // Erfundene Einheiten beginnen alle am selben Ort, führen in verschiedene Richtungen und sind so groß wie ihre Strecke lang
        val (y0, x0) = at(0.0); val s = (Units.km(m.optString("distance")) ?: 25.0) / 25; val turn = r0.nextDouble() * 2 * Math.PI
        val dy = (y - y0) * s; val dx = (x - x0) * s * 0.64
        return pos(50.0 + dy * Math.cos(turn) + dx * Math.sin(turn), 8.0 + (dx * Math.cos(turn) - dy * Math.sin(turn)) / 0.64)
    }

    private fun stream(id: String): JSONObject =
        JSONObject().put("stream", JSONObject().put("samples", JSONArray((0..240).map { "t=${it * 20} ${point(id, it / 240.0)}" })))

    /** Verlauf mit Position in jeder Zeile, wie athletedata ihn liefert; drinnen und im Bad ohne Position. */
    private fun tracedRoute(id: String): JSONObject {
        val j = trace(id)
        val name = madeSession(id)?.second?.optString("name").orEmpty()
        if (listOf("swim", "strength", "a1b2c3d4", "demo-ride-0001").any { id.contains(it) } || listOf("Rolle", "Schwelle", "Indoor", "Intervall").any { name.contains(it) }) return j
        val s = j.getJSONObject("stream").getJSONArray("samples"); val n = (s.length() - 1).coerceAtLeast(1)
        return JSONObject().put("stream", JSONObject().put("samples", JSONArray((0 until s.length()).map { s.optString(it) + " " + point(id, it / n.toDouble()) })))
    }

    private fun remember(name: String, args: JSONObject) {
        when (name) {
            "food_log_entry" -> {
                val at = args.optString("logged_at").takeIf { it.isNotBlank() }
                    ?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull() } ?: java.time.Instant.now()
                foodAdded += JSONObject().put("id", "demo-food-${foodAdded.size + 1}").put("mealType", args.optString("meal_type", "snack")).put("description", args.optString("description"))
                    .put("date", at.atZone(ZoneId.systemDefault()).toLocalDate().toString()).put("loggedAt", at.toString())
                    .put("calories", args.optDouble("calories", 0.0)).put("proteinGrams", args.optDouble("protein_grams", 0.0))
                    .put("carbsGrams", args.optDouble("carbs_grams", 0.0)).put("fatGrams", args.optDouble("fat_grams", 0.0))
            }
            "food_log_update" -> foodAdded.firstOrNull { it.optString("id") == args.optString("id") }?.let { e ->
                if (args.has("description")) e.put("description", args.optString("description"))
                listOf("calories" to "calories", "protein_grams" to "proteinGrams", "carbs_grams" to "carbsGrams", "fat_grams" to "fatGrams")
                    .forEach { (a, k) -> if (args.has(a)) e.put(k, args.optDouble(a, 0.0)) }
            }
            "google_calendar_delete_event" -> events.removeAll { it.optString("id") == args.optString("event_id") }
            "food_log_delete" -> foodAdded.removeAll { it.optString("id") == args.optString("id") }
            "push_workout_to_watch" -> watchAdded += JSONObject()
                .put("date", args.optString("date").ifBlank { today().toString() })
                .put("title", args.optString("title"))
                .put("workout_id", "demo-${watchAdded.size + 1}").put("stale", false)
        }
    }

    /** Termine von heute; fragt die App weiter voraus, dazu die Arbeit unter der Woche und eine Dienstreise. */
    private fun calendar(args: JSONObject): JSONObject {
        val today = today(); val zone = ZoneId.systemDefault(); val o = JSONObject(file("calendar.json")); val items = o.getJSONArray("items")
        val until = runCatching { java.time.OffsetDateTime.parse(args.optString("time_max")).toLocalDate() }.getOrDefault(today.plusDays(2))
        fun put(name: String, d: LocalDate, a: Int, b: Int) = items.put(JSONObject().put("summary", name).put("status", "confirmed").put("start", JSONObject().put("dateTime", d.atTime(a / 60, a % 60).atZone(zone).toOffsetDateTime().toString())).put("end", JSONObject().put("dateTime", d.atTime(b / 60, b % 60).atZone(zone).toOffsetDateTime().toString())))
        var d = today.plusDays(2); while (d < until) { if (d.dayOfWeek.value == 4) put("Dienstreise", d, 6 * 60, 21 * 60 + 15) else if (d.dayOfWeek.value <= 5) put("Arbeit", d, 8 * 60, 16 * 60 + 30); d = d.plusDays(1) }
        events.forEach { items.put(it) }; return o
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
        made(id)?.let { return it }
        if (id.isNotBlank()) {
            val base = when {
                id.startsWith("a1b2c3d4") -> obj("strength_detail.json")
                id.contains("swim") -> obj("swim_detail.json")
                id.contains("run") -> obj("run_detail.json")
                else -> obj("ride_detail.json")
            }
            val a = base.getJSONObject("activity")
            // Draußen-Fahrten mit GPS (erfundene Runde aus stream()), damit „Strecke zeigen“ beim Teilen etwas hat
            if (a.optString("sportType").contains("Ride", true) && id != "demo-ride-0001" && !a.has("startLat")) a.put("startLat", 50.0).put("startLon", 8.0)
            when (id) {
                "10000000002" -> a.put("name", "Feierabendrunde").put("sourceActivityId", id).put("distanceMeters", 26930).put("elapsedSec", 4160).put("trainingLoad", 64)
                "demo-ride-0001" -> a.put("name", "Indoor-Intervalle").put("source", "rouvy").put("sourceActivityId", id).put("distanceMeters", 38600).put("elapsedSec", 4500).put("trainingLoad", 81)
            }
            return base
        }
        val date = args.optString("date").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it.take(10)) } ?: today()
        val ride = obj("ride_detail.json")
        if (ride.getJSONObject("activity").date("date") == date) {
            ride.getJSONObject("activity").let { if (!it.has("startLat")) it.put("startLat", 50.0).put("startLon", 8.0) }
            val others = JSONObject(read("activities.json")).optJSONArray("other_activities_on_date")
            return ride.put("other_activities_on_date", others ?: JSONArray())
        }
        val swim = obj("swim_detail.json")
        // Erfundene Einheiten aus „Alle Einheiten“ lassen sich genauso öffnen und vergleichen
        val day = daySessions(date)
        fun others(l: List<JSONObject>) = JSONArray(l.map {
            JSONObject().put("name", it.optString("name")).put("sport_type", it.optString("sport")).put("source", "garmin").put("source_activity_id", madeId(it, date))
        })
        if (swim.getJSONObject("activity").date("date") == date) {
            // Das Schwimmen steht auch in der Tagesliste: nur einmal zeigen, mit derselben Uhrzeit
            val (same, rest) = day.partition { it.optString("sport") == "swim" }
            same.firstOrNull()?.let { swim.getJSONObject("activity").put("startTimeSec", startOf(date, it)) }
            return swim.put("other_activities_on_date", others(rest))
        }
        val strength = obj("strength_detail.json")
        if (date == today().minusDays(3)) return strength.apply { getJSONObject("activity").put("date", date.toString()).put("startTimeSec", date.atTime(19, 10).atZone(java.time.ZoneId.systemDefault()).toEpochSecond()) }.put("other_activities_on_date", others(day))
        if (day.isNotEmpty()) return made(madeId(day[0], date))!!.put("other_activities_on_date", others(day.drop(1)))
        return JSONObject().put("status", "no_activity").put("message", "No activity on $date")
    }

    private fun daySessions(date: LocalDate): List<JSONObject> {
        val a = JSONObject().put("start", date.toString()).put("end", date.toString())
        val file = obj("recap_sessions.json").getJSONArray("sessions").objects().filter { inRange(it.date("date"), a, "start", "end") }
        return (file.ifEmpty { history(date, date) }).filter { it.optString("sport") in setOf("ride", "run", "swim", "strength") }
    }

    /** Einheiten draußen mit Kennung, wie sie „Alle Strecken“ abfragt. */
    private fun garminList(args: JSONObject): JSONObject {
        val from = args.date("start_date") ?: today().minusDays(90); val to = minOf(args.date("end_date") ?: today(), today())
        val file = obj("recap_sessions.json").getJSONArray("sessions").objects(); val fileDays = file.mapNotNull { it.date("date") }.toSet()
        val all = file.filter { it.date("date")!! in from..to } + history(from, to).filter { it.date("date") !in fileDays }
        return JSONObject().put("activities", JSONArray(all.filter { it.optString("sport") in setOf("ride", "run") && !it.optString("name").contains(Regex("Schwelle|Sweet|VO2")) }.map { s ->
            val km = Units.km(s.optString("distance")) ?: 0.0
            val id = madeId(s, LocalDate.parse(s.optString("date")))
            JSONObject().put("activityId", id).put("activityName", s.optString("name")).put("activityType", if (s.optString("sport") == "ride") "ROAD_BIKING" else "RUNNING")
                .put("local_date", s.optString("date")).put("startTimeInSeconds", startOf(LocalDate.parse(s.optString("date")), s)).put("distanceInMeters", km * 1000).put("durationInSeconds", seconds(s.optString("duration"))).put("totalElevationGainInMeters", Math.round(km * 5.8)).put("startingLatitudeInDegree", 50.0).put("startingLongitudeInDegree", 8.0).apply {
                    // Puls und Leistung nur für kurze Zeiträume ausrechnen, ein ganzes Jahr dauert zu lange
                    if (java.time.temporal.ChronoUnit.DAYS.between(from, to) <= 95) RideStream.parse(trace(id))?.let { d -> d.hr.filterNotNull().takeIf { it.isNotEmpty() }?.let { put("averageHeartRateInBeatsPerMinute", Math.round(it.average())) }
                        if (s.optString("sport") == "ride") d.watts.filterNotNull().takeIf { it.isNotEmpty() }?.let { put("power", JSONObject().put("avg_watts", Math.round(it.average()))) } } }
        }))
    }

    /** Beginn einer erfundenen Einheit: am Wochenende vormittags, sonst nach Feierabend; Laufen nach dem Radfahren schließt direkt an. */
    private fun startOf(date: LocalDate, s: JSONObject): Long {
        val weekend = date.dayOfWeek.value >= 6; var min = if (weekend) 9 * 60 + 20 else 17 * 60 + 5
        for (x in daySessions(date)) {
            if (x.optString("name") == s.optString("name")) break
            min = if (weekend) min + seconds(x.optString("duration")) / 60 + 9 else 7 * 60 + 5
        }
        return date.atTime(min / 60 % 24, min % 60).atZone(java.time.ZoneId.systemDefault()).toEpochSecond()
    }

    private fun madeId(s: JSONObject, date: LocalDate) = "demo-${s.optString("sport")}@$date@${s.optString("name")}"

    /** Dauer „1:07:13“ in Sekunden. */
    private fun seconds(d: String) = d.split(":").fold(0) { acc, p -> acc * 60 + (p.toIntOrNull() ?: 0) }

    private fun madeSession(id: String): Pair<LocalDate, JSONObject>? {
        val p = id.split("@", limit = 3).takeIf { it.size == 3 } ?: return null
        val date = runCatching { LocalDate.parse(p[1]) }.getOrNull() ?: return null
        return daySessions(date).firstOrNull { it.optString("name") == p[2] }?.let { date to it }
    }

    /** Detail einer erfundenen Einheit: Vorlage der Sportart mit Datum, Name, Strecke und Dauer aus der Liste. */
    private fun made(id: String): JSONObject? {
        val (date, s) = madeSession(id) ?: return null
        val sport = s.optString("sport")
        val base = obj("${sport}_detail.json")
        val a = base.getJSONObject("activity")
        val sec = seconds(s.optString("duration")).takeIf { it > 0 } ?: a.optInt("elapsedSec")
        val km = Units.km(s.optString("distance"))
        a.put("date", date.toString()).put("name", s.optString("name")).put("sourceActivityId", id).put("elapsedSec", sec)
            .put("durationDisplay", if (sec >= 3600) "${sec / 3600}h${"%02d".format(sec / 60 % 60)}m${"%02d".format(sec % 60)}s" else "${sec / 60}m${"%02d".format(sec % 60)}s")
        a.put("startTimeSec", startOf(date, s)); a.remove("avgPaceDisplay")
        if (sport == "ride" || sport == "run") {
            // Startpunkt der erfundenen Runde: Ohne ihn gilt eine Einheit als drinnen und zeigt keine Strecke
            if (listOf("Schwelle", "Sweet", "VO2", "Rolle", "Indoor").none { it in s.optString("name") }) a.put("startLat", 50.0).put("startLon", 8.0) else { a.remove("startLat"); a.remove("startLon") }
            km?.let { a.put("distanceMeters", Math.round(it * 1000)).put("distanceDisplay", "%.2fkm".format(java.util.Locale.ROOT, it)) }
            val d = RideStream.parse(trace(id)) ?: return base
            d.hr.filterNotNull().let { a.put("avgHr", Math.round(it.average())).put("maxHr", Math.round(it.max())) }
            if (sport == "ride") d.watts.filterNotNull().let { w ->
                a.put("avgPower", Math.round(w.average())).put("maxPower", Math.round(w.max()))
                a.put("normalizedPower", Math.round(Math.pow(w.windowed(6).map { Math.pow(it.average(), 4.0) }.average(), 0.25)))
            }
            a.put("trainingLoad", Math.round(sec / 3600.0 * (if (sport == "ride") 62 else 70)))
            if (sport == "run") base.remove("distance_bests")
            intervals(s.optString("name"), sec, date)?.let { a.put("laps", it) }
        }
        return base
    }

    /** Runden für Einheiten wie „Schwelle 3 × 10 min“; über die Monate werden sie langsam stärker. */
    private fun intervals(name: String, sec: Int, date: LocalDate): JSONArray? {
        val (n, m) = Regex("(\\d+) × (\\d+) min").find(name)?.destructured ?: return null; val reps = n.toInt(); val work = m.toInt() * 60; val easy = if (work >= 1200) 300 else 180
        val edge = (sec - reps * work - (reps - 1) * easy) / 2; if (edge < 120) return null
        val r = java.util.Random(date.toEpochDay()); val ago = ChronoUnit.DAYS.between(date, today()).coerceIn(0, 400); val watts = (if (work <= 300) 286 else if (work >= 1200) 222 else 247) * (1 - ago * 0.0004) + r.nextInt(5) - 2; val hr = (if (work <= 300) 171 else if (work >= 1200) 157 else 164) + r.nextInt(5) - 2
        val out = JSONArray(); var at = 0
        fun lap(s: Int, w: Double, h: Int) { val v = Math.cbrt(w / 200) * 8.9; out.put(JSONObject().put("startSec", at).put("durationSec", s).put("distanceMeters", Math.round(s * v)).put("avgWatts", Math.round(w)).put("avgHr", h)); at += s }
        lap(edge, 142.0, 124); repeat(reps) { i -> lap(work, watts + reps / 2 - i, hr + i); if (i < reps - 1) lap(easy, 118.0, 133) }; lap(edge, 126.0, 128)
        return out
    }

    /** Verlauf zur Einheit; dieselbe Einheit liefert immer denselben Verlauf. */
    private fun trace(id: String): JSONObject {
        val m = madeSession(id)
        val sec = m?.second?.optString("duration")?.let(::seconds)?.takeIf { it > 600 }
        val km = m?.second?.optString("distance")?.let { Units.km(it) }
        val seed = m?.first?.toEpochDay() ?: 0
        // Nur die Sportart vorn zählt: In „Morgenrunde“ steckt auch „run“
        val kind = id.substringBefore("@")
        return when {
            kind.contains("swim") || kind.contains("strength") || id.startsWith("a1b2c3d4") -> RideStream.demoHr(sec ?: 1860)
            kind.contains("run") -> if (sec != null && km != null) RideStream.demoRun(sec, km, seed = seed) else RideStream.demoRun()
            else -> if (sec != null && km != null) RideStream.demo(sec, km, seed = seed) else RideStream.demo()
        }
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
        // Eine Sportart (Übersicht → Rad, Schwimmen …) zeigt dieselben Einheiten wie „Alle Einheiten“, nur eben die eine
        val sport = args.optJSONObject("group")?.optString("sport").orEmpty().ifBlank { args.optString("sport") }.lowercase()
        fun List<JSONObject>.ofSport() = if (sport.isBlank()) this else filter { it.optString("sport") == sport }
        val all = obj("recap_sessions.json").getJSONArray("sessions").objects()
        val inFile = all.filter { inRange(it.date("date"), args, "start", "end") }
        // Mehr als zwei Wochen: erfundene Trainingswochen um die Datei herum ergänzen
        val s = args.date("start"); val e = args.date("end")
        val wide = s != null && e != null && java.time.temporal.ChronoUnit.DAYS.between(s, e) > 14
        if (!wide) return JSONObject().put("sessions", JSONArray(inFile.ofSport()))
        val fileDays = all.mapNotNull { it.date("date") }.toSet()
        val made = history(maxOf(s!!, today().minusDays(540)), e!!).filter { it.date("date") !in fileDays }
        return JSONObject().put("sessions", JSONArray((inFile + made).ofSport().sortedByDescending { it.optString("date") }))
    }

    /** Erfundene, gleichbleibende Trainingswochen (Rad, Laufen, Schwimmen, Kraft) für die Demo-Liste aller Einheiten. */
    private fun history(from: LocalDate, to: LocalDate): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        var d = minOf(to, today())
        while (!d.isBefore(from)) {
            val r = java.util.Random(d.toEpochDay() * 31 + 7)
            val day = d
            fun add(sport: String, name: String, km: Double?, min: Int) {
                val sec = min * 60 + r.nextInt(60)
                out += JSONObject().put("date", day.toString()).put("sport", sport).put("name", name).apply {
                    km?.let { put("distance", "%.2f km".format(java.util.Locale.ROOT, it)) }
                    put("duration", if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60))
                }
            }
            // Heute steht dieselbe Runde in der Liste wie auf „Heute“
            if (d == today()) add("ride", "Morgenrunde", 28.41, 72) else when (d.dayOfWeek.value) {
                2 -> add("ride", listOf("Schwelle 3 × 10 min", "Sweet Spot 2 × 20 min", "VO2max 5 × 4 min")[r.nextInt(3)], 32.0 + r.nextDouble() * 8, 65 + r.nextInt(20))
                3 -> add("run", "Lockerer Lauf", 8.0 + r.nextDouble() * 3, 45 + r.nextInt(15))
                4 -> { add("swim", "Schwimmbad", 2.0 + r.nextDouble() * 1.2, 50 + r.nextInt(15)); if (r.nextBoolean()) add("strength", "Kraft – Ganzkörper", null, 30 + r.nextInt(15)) }
                5 -> if (r.nextInt(3) > 0) add("ride", "Arbeitsweg", 24.2 + r.nextDouble(), 58 + r.nextInt(8))
                6 -> { add("ride", "Lange Ausfahrt", 70.0 + r.nextDouble() * 40, 160 + r.nextInt(80)); if (d.toEpochDay() / 7 % 2 == 0L) add("run", "Koppellauf", 5.0 + r.nextDouble() * 2, 27 + r.nextInt(6)) }
                7 -> add("run", "Langer Lauf", 14.0 + r.nextDouble() * 8, 80 + r.nextInt(40))
            }
            d = d.minusDays(1)
        }
        return out
    }

    private fun daily(args: JSONObject): JSONObject {
        val today = today()
        val hist = obj("history.json").getJSONArray("rows").objects().associateBy { it.optString("date") }
        val recent = obj("daily.json").getJSONArray("rows").objects().associateBy { it.optString("date") }
        var w = 77.3
        val rows = hist.keys.sorted().map { d ->
            val r = JSONObject(hist.getValue(d).toString())
            recent[d]?.let { x -> x.keys().forEach { k -> r.put(k, x.get(k)) } }
            if (r.has("weight")) w = r.optDouble("weight", w)
            val load = r.optDouble("dailyLoad", 0.0).let { if (it.isNaN()) 0.0 else it }
            r.put("bmrKcal", 1745).put("activeKcal", (650 + load * 6).toInt()).put("burnKcal", (1745 + 650 + load * 6).toInt())
            if (!r.has("weight")) r.put("weight", JSONObject.NULL)
            if (!r.has("sleepDurationMin")) r.put("sleepDurationMin", 415 + (d.hashCode() and 0x7fffffff) % 60)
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
        val only = args.optJSONArray("include")?.let { it.length() == 1 && it.optString(0) == "volume" } == true
        if (s != null && e != null && only) return yearWeeks(s, e, 6).toString()
        return when {
            start.endsWith("-01-01") -> { val y = obj("year.json"); if (s != null && e != null) yearWeeks(s, e, 5).let { w -> y.put("weekly_volume", w.getJSONArray("weekly_volume")); if (!w.has("_volume_coverage")) y.remove("_volume_coverage") }; y.toString() }
            s != null && s.isBefore(today().minusDays(300)) -> yearAgo()
            else -> file("training.json")
        }
    }

    /** Dieselbe Woche im Vorjahr: gut halb so viel Training. */
    /** Erfundene Wochen eines Jahres, zusammen so viel wie in year.json. Wie athletedata: höchstens die [cap] neuesten, sonst mit Hinweis. */
    private fun yearWeeks(from: LocalDate, to: LocalDate, cap: Int): JSONObject {
        val first = LocalDate.of(from.year, 1, 1).with(java.time.DayOfWeek.MONDAY); val last = minOf(today(), LocalDate.of(from.year, 12, 31))
        val n = (ChronoUnit.WEEKS.between(first, last) + 1).toInt().coerceIn(1, 53)
        val raw = List(n) { i -> val rnd = (i * 37 % 11) / 11.0; if (i == n / 2) 15.0 else (3.4 + 4.6 * kotlin.math.sin(Math.PI * (i + 4) / 60) + 2.0 * rnd) * (if (i % 4 == 3) 0.6 else 1.0) }
        val total = JSONObject(read("year.json")).getJSONObject("range_totals"); val scale = if (n < 40) 1.0 else total.getDouble("hours") / raw.sum()
        fun r1(v: Double) = Math.round(v * 10) / 10.0
        val rows = raw.mapIndexed { i, h -> first.plusWeeks(i.toLong()) to r1(h * scale) }.filter { (d, _) -> d <= to && d.plusDays(6) >= from }
        val out = JSONArray(); rows.takeLast(cap).forEach { (d, h) -> out.put(JSONObject().put("week", d.toString()).put("hours", h).put("sessions", (h / 1.15).toInt().coerceAtLeast(1))
            .put("by_sport", JSONObject().put("Ride", r1(h * 0.63)).put("Run", r1(h * 0.18)).put("Swim", r1(h * 0.1)).put("Strength", r1(h * 0.07)))) }
        return JSONObject().put("weekly_volume", out).apply { if (rows.size > cap) put("_volume_coverage", "PARTIAL") }
    }

    private fun yearAgo(): String {
        val d = obj("training.json"); val r = d.getJSONObject("range_totals")
        fun less(v: Double) = Math.round(v * 5.5) / 10.0
        r.put("hours", less(r.getDouble("hours")))
        val km = r.getJSONObject("by_sport_distance_display")
        km.keys().asSequence().toList().forEach { k -> km.put(k, "${less(km.getString(k).removeSuffix("km").toDouble())}km") }
        return d.toString()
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
            .put("ride", JSONObject().put("best_day", JSONObject().put("date", last.plusDays(5).toString()).put("distance_display", "118.4km")))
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
