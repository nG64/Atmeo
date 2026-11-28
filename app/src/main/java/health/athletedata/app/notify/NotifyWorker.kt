package health.athletedata.app.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import health.athletedata.app.DiskCache
import health.athletedata.app.McpClient
import health.athletedata.app.PrefsSessionStore
import health.athletedata.app.appPrefs
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * Läuft etwa alle 30 Minuten im Hintergrund, fragt athletedata ab und zeigt
 * Morgen-Briefing, neue Einheiten und abendliche Erinnerungen an.
 */
class NotifyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val prefs = appPrefs(applicationContext)
        val key = prefs.getString("api_key", "").orEmpty()
        if (key.isBlank()) return Result.success()
        val s = NotifySettings.load(prefs)
        val now = LocalTime.now()
        if (now.hour < 5 || now.hour >= 23) return Result.success() // nachts Ruhe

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
            NotificationPlanner.morning(readiness, plan(), today)?.let {
                Notifier.show(applicationContext, it)
                prefs.edit().putString("n_last_morning", today).apply()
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
                if (seeded) acts.filter { it.id !in known }.forEach { Notifier.show(applicationContext, NotificationPlanner.newActivity(it)) }
                prefs.edit()
                    .putString("n_known_day", today)
                    .putStringSet("n_known_ids", known + acts.map { it.id })
                    .putBoolean("n_seeded", true)
                    .apply()
            }
        }

        // 3. Erinnerung am Abend
        if (s.reminder && now.hour >= s.reminderHour && prefs.getString("n_last_reminder", null) != today) {
            val p = plan()
            if (p != null) {
                NotificationPlanner.reminder(p, today)?.let { Notifier.show(applicationContext, it) }
                prefs.edit().putString("n_last_reminder", today).apply()
            }
        }
        return Result.success()
    }
}
