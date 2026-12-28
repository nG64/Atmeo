package health.athletedata.app.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import health.athletedata.app.DiskCache
import health.athletedata.app.McpClient
import health.athletedata.app.PrefsSessionStore
import health.athletedata.app.appPrefs
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * Läuft etwa alle 30 Minuten im Hintergrund, fragt athletedata ab und zeigt
 * Morgen-Briefing, neue Einheiten und abendliche Erinnerungen an.
 */
class NotifyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    companion object {
        /** Periodischer Job und Wecker-Job sollen nie gleichzeitig laufen (sonst doppelte Nachrichten). */
        private val lock = kotlinx.coroutines.sync.Mutex()
    }

    override suspend fun doWork(): Result = lock.withLock { check() }

    private suspend fun check(): Result {
        val prefs = appPrefs(applicationContext)
        prefs.edit().putLong("n_last_run", System.currentTimeMillis()).apply()
        health.athletedata.app.I18n.load(prefs); health.athletedata.app.MyLook.load(prefs)
        val key = health.athletedata.app.ApiKey.load(prefs)
        if (key.isBlank()) return Result.success()
        val s = NotifySettings.load(prefs)
        val now = LocalTime.now()
        if (now.hour < 5 || now.hour >= 23) return Result.success() // nachts Ruhe
        if (s.inQuiet(now.hour)) return Result.success()            // eigene Ruhezeit: später nachholen
        val vacation = s.vacationEnd() != null                       // Urlaub: Erinnerungen, Warnungen, Wetter und Schlafenszeit pausieren

        val today = LocalDate.now().toString()
        val client = McpClient({ key }, sessionStore = PrefsSessionStore(prefs))
        val cache = DiskCache(applicationContext)
        suspend fun call(cacheKey: String, tool: String, args: JSONObject = JSONObject()): JSONObject? =
            runCatching { client.callTool(tool, args) }.getOrNull()?.also { cache.put(cacheKey, it.toString()) }

        var plan: JSONObject? = null
        suspend fun plan(): JSONObject? {
            if (plan == null) {
                plan = call("plan", "get_planned_workouts",
                    JSONObject().put("start_date", today).put("end_date", LocalDate.now().plusDays(7).toString()))
            }
            return plan
        }

        // 1. Morgen-Briefing
        if (s.morning && now.hour >= s.morningHour && prefs.getString("n_last_morning", null) != today) {
            val readiness = call("readiness", "get_readiness_today")
            val z = java.time.ZoneId.systemDefault()
            val cal = call("calendar", "google_calendar_get_events", JSONObject()
                .put("time_min", LocalDate.now().atStartOfDay(z).toOffsetDateTime().toString())
                .put("time_max", LocalDate.now().plusDays(2).atStartOfDay(z).toOffsetDateTime().toString()).put("max_results", 50))
            val products = health.athletedata.app.Fueling.load(prefs).products
            val extras = runCatching {
                NotificationPlanner.morningExtras(plan(), LocalDate.now(), cal, health.athletedata.app.Pool.load(prefs), products)
            }.getOrDefault(emptyList())
            val wake = maxOf(health.athletedata.app.Bedtime.loadWake(prefs), java.time.LocalTime.of(s.morningHour.coerceIn(0, 23), 0))
            val sinceWake = java.time.Duration.between(wake, now).toMinutes()
            val d = NotificationPlanner.morningDecision(readiness, plan(), today, extras, sinceWake, prefs.getString("n_morning_hint", null) == today)
            d.message?.let {
                Notifier.show(applicationContext, it)
                prefs.edit().putString(if (d.hint) "n_morning_hint" else "n_last_morning", today).apply()
            }
        }

        // 2. Neue Einheiten
        if (s.activities) {
            val detail = call("activities", "get_activity_detail", JSONObject().put("date", today))
            if (detail != null) {
                val acts = NotificationPlanner.activities(detail, today)
                val knownDay = prefs.getString("n_known_day", null)
                val known = if (knownDay == today) prefs.getStringSet("n_known_ids", emptySet()).orEmpty() else emptySet()
                val seeded = prefs.getBoolean("n_seeded", false)
                // Beim allerersten Lauf nur merken, damit nicht alle heutigen Einheiten auf einmal gemeldet werden.
                val fresh = acts.filter { it.id !in known }
                if (seeded) fresh.forEach { Notifier.show(applicationContext, NotificationPlanner.newActivity(it)) }
                if (seeded && fresh.isNotEmpty()) Alarms.rememberFound(prefs, now.hour)   // lernt typische Trainingszeiten
                prefs.edit()
                    .putString("n_known_day", today)
                    .putStringSet("n_known_ids", known + acts.map { it.id })
                    .putBoolean("n_seeded", true)
                    .apply()
            }
        }

        // 3. Frühwarnung (höchstens einmal pro Tag)
        if (!vacation && s.warning && prefs.getString("n_last_warning", null) != today) {
            val w = call("anomalies", "get_anomalies", JSONObject().put("days", 7))
                ?.let { health.athletedata.app.Weather.warning(it, today) }
            if (w != null) {
                Notifier.show(applicationContext, NotificationPlanner.warning(w))
                prefs.edit().putString("n_last_warning", today).apply()
            }
        }

        // 3b. Infekt-Anzeichen (einmal am Tag, morgens ab 6 Uhr)
        if (s.warning && now.hour >= 6 && prefs.getString("n_last_infection", null) != today) {
            call("daily30", "get_daily_metrics", JSONObject().put("days", 30))?.let { health.athletedata.app.Infection.check(it) }?.let {
                Notifier.show(applicationContext, NotificationPlanner.infection(it))
                prefs.edit().putString("n_last_infection", today).apply()
            }
        }

        // 4. Pendel-Wetter für morgen
        if (!vacation && s.weather && now.hour >= s.weatherHour && prefs.getString("n_last_weather", null) != today) {
            val tomorrow = LocalDate.now().plusDays(1).toString()
            val ctxJson = cache.get("location")?.first?.let { JSONObject(it) }
                ?: call("location", "get_athlete_context",
                    JSONObject().put("include_metrics", false).put("topics", org.json.JSONArray().put("location")))
            val place = health.athletedata.app.Weather.place(ctxJson)
            if (place != null) {
                val args = JSONObject().put("units", "metric").put("forecast_days", 2).put("include_hourly", true)
                if (place.lat != null && place.lon != null) args.put("latitude", place.lat).put("longitude", place.lon)
                else args.put("location", place.city)
                health.athletedata.app.Weather.commute(call("weather", "get_weather_forecast", args), tomorrow)?.let {
                    Notifier.show(applicationContext, NotificationPlanner.weather(it))
                    prefs.edit().putString("n_last_weather", today).apply()
                }
            }
        }

        // 5. Erinnerung am Abend
        if (!vacation && s.reminder && now.hour >= s.reminderHour && prefs.getString("n_last_reminder", null) != today) {
            val p = plan()
            if (p != null) {
                NotificationPlanner.reminder(p, today)?.let { Notifier.show(applicationContext, it) }
                prefs.edit().putString("n_last_reminder", today).apply()
            }
        }
        // 5b. Schlafenszeit: etwa 45 min vor der empfohlenen Bettzeit, frühestens um 19 Uhr
        if (!vacation && s.bedtime && now.hour >= 19 && prefs.getString("n_last_bedtime", null) != today) {
            runCatching {
                val z = java.time.ZoneId.systemDefault()
                val cal = call("calendar", "google_calendar_get_events", JSONObject()
                    .put("time_min", LocalDate.now().atStartOfDay(z).toOffsetDateTime().toString())
                    .put("time_max", LocalDate.now().plusDays(2).atStartOfDay(z).toOffsetDateTime().toString()).put("max_results", 50))
                val (need, debt) = health.athletedata.app.Bedtime.needAndDebt(call("daily7", "get_daily_metrics", JSONObject().put("days", 7)))
                val tip = health.athletedata.app.Bedtime.tip(LocalDate.now().plusDays(1), plan(), cal, health.athletedata.app.Pool.load(prefs),
                    need, debt, health.athletedata.app.Bedtime.loadWake(prefs))
                if (!now.isBefore(tip.bed.minusMinutes(45)) || now.hour >= 22) {
                    Notifier.show(applicationContext, NotificationPlanner.bedtime(tip))
                    prefs.edit().putString("n_last_bedtime", today).apply()
                }
            }
        }
        // 5c. Eiweiß-Erinnerung (einmal am Abend, nur mit Einträgen heute)
        if (!vacation && s.protein && now.hour >= s.proteinHour && prefs.getString("n_last_protein", null) != today) {
            runCatching {
                val day = LocalDate.now()
                val zone = java.time.ZoneId.systemDefault()
                val log = call("food", "food_log_get", JSONObject().put("start_date", day.minusDays(14).toString()).put("end_date", today)
                    .put("timezone", zone.id).put("limit", 250))
                val targets = call("food_targets", "nutrition_targets_get")
                val daily = call("daily30", "get_daily_metrics", JSONObject().put("days", 30))
                val acts = call("activities", "get_activity_detail", JSONObject().put("date", today))
                val n = health.athletedata.app.Nutrition.build(log, targets, daily, health.athletedata.app.Nutrition.sessions(acts, day), plan(), day, zone = zone)
                NotificationPlanner.protein(n, health.athletedata.app.Nutrition.loadFavorites(prefs))?.let { Notifier.show(applicationContext, it) }
                prefs.edit().putString("n_last_protein", today).apply()
            }
        }
        // 5e. Befinden-Erinnerung (einmal am Abend, nur bei offenen Themen)
        if (!vacation && s.notes && now.hour >= 20 && prefs.getString("n_last_notes", null) != today) runCatching {
            NotificationPlanner.notes(health.athletedata.app.Notes.reminder(health.athletedata.app.Notes.load(prefs), LocalDate.now()))?.let { Notifier.show(applicationContext, it) }
            prefs.edit().putString("n_last_notes", today).apply()
        }
        // 5d. Verlauf von Zielzeit und Lauf-Prognose einmal am Tag speichern – auch ohne die Saison zu öffnen
        if (prefs.getString("n_last_hist", null) != today) runCatching {
            val race = health.athletedata.app.SeasonHistory.mainRace(prefs)
            if (race != null && !race.date.isBefore(LocalDate.now())) {
                val perf = call("perf", "get_performance_estimates")
                val dist = health.athletedata.app.SeasonHistory.predictionDistance(race.name, race.notes)
                val pred = dist?.let { d -> call("pred_$d", "get_race_prediction", JSONObject().put("distance", d).put("race", race.name)) }
                val band = pred?.optJSONObject("band")
                fun hms(s: String?) = health.athletedata.app.TriEstimate.parseHms(s)
                if (dist != null) hms(pred?.optString("centre"))?.let { health.athletedata.app.SeasonHistory.rememberPrediction(prefs, dist, it) }
                val d = health.athletedata.app.RaceDistances.load(prefs, race) ?: health.athletedata.app.RaceDistances.detect(race.name, race.notes)
                val kg = health.athletedata.app.Nutrition.weight(cache.get("daily30")?.first?.let { JSONObject(it) })
                health.athletedata.app.SeasonHistory.estimate(race, d, perf, kg, band?.optString("low"), band?.optString("high"), dist)
                    ?.let { health.athletedata.app.SeasonHistory.rememberEstimate(prefs, race.date.toString(), it.total.mid) }
                prefs.edit().putString("n_last_hist", today).apply()
            }
        }
        // 6. Wochen-Check und Wochenrückblick am Sonntag
        val date = LocalDate.now()
        if (!vacation && s.weekCheck && date.dayOfWeek == java.time.DayOfWeek.SUNDAY && now.hour >= 17 && prefs.getString("n_last_week_check", null) != today) runCatching {
            val z = java.time.ZoneId.systemDefault(); val (a, b) = health.athletedata.app.WeekCheck.range(date); val sessions = plan()?.optJSONArray("sessions")
            if (sessions != null) {
                health.athletedata.app.CalendarPlan.load(prefs)
                val cal = call("calendar_14", "google_calendar_get_events", JSONObject().put("time_min", date.atStartOfDay(z).toOffsetDateTime().toString()).put("time_max", date.plusDays(14).atStartOfDay(z).toOffsetDateTime().toString()).put("max_results", 250))
                val r = health.athletedata.app.WeekCheck.check((0 until sessions.length()).mapNotNull { sessions.optJSONObject(it) }, cal, health.athletedata.app.Pool.load(prefs), a, b, date, now.hour * 60 + now.minute)
                NotificationPlanner.weekCheck(r)?.let { Notifier.show(applicationContext, it) }; prefs.edit().putString("n_last_week_check", today).apply()
            }
        }
        if (s.recap && date.monthValue == 12 && date.dayOfMonth >= 28 && now.hour >= 18 && prefs.getString("n_last_year", null) != date.year.toString()) {
            runCatching {
                val summary = call("year_${date.year}", "get_analytics_summary", JSONObject().put("start", "${date.year}-01-01").put("end", today))
                NotificationPlanner.yearRecap(health.athletedata.app.YearRecap.pages(summary, null, date.year), date.year)?.let { Notifier.show(applicationContext, it) }
                prefs.edit().putString("n_last_year", date.year.toString()).apply()
            }
        }
        if (s.recap && date.dayOfWeek == java.time.DayOfWeek.SUNDAY && now.hour >= 19 && prefs.getString("n_last_recap", null) != today) {
            val start = health.athletedata.app.WeekRecap.weekStart(date)
            val summary = call("recap_week", "get_analytics_summary",
                JSONObject().put("start", start.toString()).put("end", start.plusDays(6).toString()))
            if (summary != null) {
                val end = start.plusDays(6)
                val sleep = call("sleep_8", "get_sleep", JSONObject().put("days", 8))
                val pmc = call("pmc", "get_pmc_status")
                val ctx = call("recap_ctx_$start", "get_analytics_summary", JSONObject().put("start", start.minusWeeks(11).toString())
                    .put("end", end.toString()).put("include", org.json.JSONArray().put("volume").put("zones")))
                val sessions = call("recap_sessions", "analyze_pattern", JSONObject().put("view", "sessions").put("start", start.toString()).put("end", end.toString()))
                val pages = health.athletedata.app.WeekRecap.pages(summary, sleep, pmc, start, ctx, sessions)
                val image = runCatching {
                    health.athletedata.app.WeekShareBuilder.build(summary, sessions, sleep, pmc, start, ctx = ctx)
                        ?.let { health.athletedata.app.Share.weekBanner(applicationContext, it) }
                }.getOrNull()
                NotificationPlanner.recap(pages, image)?.let { Notifier.show(applicationContext, it) }
                prefs.edit().putString("n_last_recap", today).apply()
            }
        }

        // 7. Meilensteine (einmal am Tag ab 17 Uhr, jeder nur einmal)
        if (s.milestones && now.hour >= 17 && prefs.getString("n_last_milestones", null) != today) {
            val summary = call("training_28", "get_analytics_summary", JSONObject().put("days", 28))
            val curves = runCatching {
                JSONObject().put("power90", client.callTool("get_power_curve", JSONObject().put("window_days", 90)))
                    .put("power365", client.callTool("get_power_curve", JSONObject().put("window_days", 365)))
            }.getOrNull()?.also { c -> cache.get("curves")?.first?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?.let { old -> old.keys().forEach { k -> if (!c.has(k)) c.put(k, old.get(k)) } }; cache.put("curves", c.toString()) }
            val cd = runCatching { health.athletedata.app.widget.CountdownDataSource.read(applicationContext, date) }.getOrNull()
            val list = health.athletedata.app.Milestones.all(cd?.name, cd?.date, curves, summary, date)
            val seen = prefs.getStringSet("n_seen_milestones", emptySet()).orEmpty()
            val seeded = prefs.getBoolean("n_milestones_seeded", false)
            // Beim ersten Mal nur merken – sonst kämen alle bestehenden Bestwerte auf einmal.
            if (seeded) list.filter { it.id !in seen }.take(2).forEach { Notifier.show(applicationContext, NotificationPlanner.milestone(it)) }
            prefs.edit().putStringSet("n_seen_milestones", (seen + list.map { it.id }).toList().takeLast(200).toSet())
                .putBoolean("n_milestones_seeded", true).putString("n_last_milestones", today).apply()
        }

        health.athletedata.app.widget.TodayWidget.refresh(applicationContext)
        // Nächsten Wecker neu planen (z. B. Morgen-Takt beenden, sobald das Briefing raus ist)
        Alarms.schedule(applicationContext, s.anyEnabled)
        return Result.success()
    }
}
