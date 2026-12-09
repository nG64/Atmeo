package health.athletedata.app.notify

import health.athletedata.app.objects

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Stündlicher Wecker (5–22 Uhr), der auch im Energiesparmodus (Doze) auslöst.
 * Der periodische WorkManager-Job allein wird bei ruhendem Handy oft stundenlang verschoben –
 * dann kämen Morgen-Briefing oder Erinnerungen erst beim Öffnen der App.
 */
object Alarms {
    private const val NOW = "athletedata-notify-now"

    /** Grundtakt: zur vollen Stunde + 2 Minuten, zwischen 5:02 und 22:02. */
    fun next(now: LocalDateTime): LocalDateTime {
        var t = now.withMinute(2).withSecond(0).withNano(0)
        if (!t.isAfter(now)) t = t.plusHours(1)
        if (t.hour < 5) t = t.withHour(5)
        if (t.hour > 22) t = t.plusDays(1).withHour(5)
        return t
    }

    /** Was für den nächsten Wecker zählt. */
    data class Context(
        val morning: Boolean, val wake: java.time.LocalTime, val morningDone: Boolean,
        /** Frühestens ab dieser Stunde kommt das Briefing. */
        val morningHour: Int = 0,
        /** Stunden, in denen meistens neue Einheiten ankommen (gelernt). */
        val busyHours: Set<Int>,
        /** Heute stehen noch offene Einheiten im Plan. */
        val openPlanToday: Boolean,
    )

    private fun step(now: LocalDateTime, minutes: Int): LocalDateTime {
        val m = now.hour * 60 + now.minute
        val n = (m / minutes + 1) * minutes
        return now.toLocalDate().atStartOfDay().plusMinutes(n.toLong())
    }

    /**
     * Zeitnah, wo etwas zu erwarten ist:
     * morgens ab der Weckzeit alle 10 min bis das Briefing raus ist (höchstens 2 h),
     * in den typischen Trainings-Stunden alle 15 min, bei offenen Plan-Einheiten alle 30 min, sonst stündlich.
     */
    fun next(now: LocalDateTime, c: Context): LocalDateTime {
        val cands = mutableListOf(next(now))
        if (c.morning && !c.morningDone) {
            val wake = now.toLocalDate().atTime(maxOf(c.wake, java.time.LocalTime.of(c.morningHour.coerceIn(0, 23), 0)))
            if (now.isBefore(wake)) cands += wake.plusMinutes(1)
            else if (now.isBefore(wake.plusHours(2))) cands += step(now, 10)
        }
        val h = now.hour
        if (h in 5..21) {
            if (h in c.busyHours || (h + 1) in c.busyHours) cands += step(now, 15)
            if (c.openPlanToday) cands += step(now, 30)
        }
        return cands.filter { it.isAfter(now) }.min()
    }

    /** Typische Stunden aus den letzten Funden neuer Einheiten: mindestens zweimal, plus die Stunde davor. */
    fun busyHours(found: List<Int>): Set<Int> = found.groupingBy { it }.eachCount().filter { it.value >= 2 }.keys
        .flatMap { listOf(it - 1, it) }.filter { it in 5..22 }.toSet()

    fun foundHours(p: android.content.SharedPreferences): List<Int> =
        p.getString("n_new_hours", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }

    fun rememberFound(p: android.content.SharedPreferences, hour: Int) {
        p.edit().putString("n_new_hours", (foundHours(p) + hour).takeLast(40).joinToString(",")).apply()
    }

    private fun context(ctx: android.content.Context): Context {
        val p = health.athletedata.app.appPrefs(ctx)
        val s = NotifySettings.load(p)
        val today = java.time.LocalDate.now().toString()
        val plan = health.athletedata.app.DiskCache(ctx).get("plan")?.first?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        val open = plan?.optJSONArray("sessions")?.let { a -> a.objects() }.orEmpty()
            .any { it.optString("date") == today && it.optString("status") == "planned" && it.optString("sport") != "Rest" }
        return Context(s.morning, health.athletedata.app.Bedtime.loadWake(p), p.getString("n_last_morning", null) == today,
            s.morningHour, busyHours(foundHours(p)), open)
    }

    /** Genaue Wecker erlaubt? (ab Android 12 vom Nutzer erteilbar) */
    fun exactAllowed(ctx: android.content.Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    private fun pending(ctx: android.content.Context) = PendingIntent.getBroadcast(ctx, 4711, Intent(ctx, AlarmTickReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Wecker älterer Versionen zeigte auf den öffentlichen Empfänger – einmal abräumen. */
    private fun legacy(ctx: android.content.Context) = PendingIntent.getBroadcast(ctx, 4711, Intent(ctx, AlarmReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)

    const val ACTION = "health.athletedata.app.NOTIFY_ALARM"

    fun schedule(ctx: android.content.Context, enabled: Boolean) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx)
        legacy(ctx)?.let { am.cancel(it); it.cancel() }
        if (!enabled) { am.cancel(pi); return }
        val now = LocalDateTime.now()
        val nextAt = runCatching { next(now, context(ctx)) }.getOrElse { next(now) }
        val at = nextAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Mit Erlaubnis minutengenau, sonst inexakt – beides löst auch im Ruhezustand (Doze) aus.
        if (exactAllowed(ctx)) runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
            .onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Startet den Hintergrund-Check sofort (ab Android 12 als „expedited“, damit er nicht wartet). */
    fun runNow(ctx: android.content.Context) {
        val req = OneTimeWorkRequestBuilder<NotifyWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .apply { if (Build.VERSION.SDK_INT >= 31) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) }
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, req)
    }
}

/** Neustart, App-Update, Wecker-Erlaubnis: alles neu planen. Öffentlich, reagiert aber nur auf diese System-Meldungen. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: android.content.Context, intent: Intent) {
        if (intent.action !in SYSTEM) return
        Notifier.schedule(ctx, NotifySettings.load(health.athletedata.app.appPrefs(ctx)))
    }
    companion object {
        val SYSTEM = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
    }
}

/** Der eigene Wecker: Check anstoßen und den nächsten stellen. Nicht öffentlich – andere Apps können ihn nicht auslösen. */
class AlarmTickReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: android.content.Context, intent: Intent) {
        val s = NotifySettings.load(health.athletedata.app.appPrefs(ctx))
        if (intent.action == Alarms.ACTION && s.anyEnabled) Alarms.runNow(ctx)
        Alarms.schedule(ctx, s.anyEnabled)
    }
}
