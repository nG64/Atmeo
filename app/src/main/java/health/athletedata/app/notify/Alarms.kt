package health.athletedata.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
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

    /** Nächster Zeitpunkt: zur vollen Stunde + 2 Minuten, zwischen 5:02 und 22:02. */
    fun next(now: LocalDateTime): LocalDateTime {
        var t = now.withMinute(2).withSecond(0).withNano(0)
        if (!t.isAfter(now)) t = t.plusHours(1)
        if (t.hour < 5) t = t.withHour(5)
        if (t.hour > 22) t = t.plusDays(1).withHour(5)
        return t
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(ctx, 4711, Intent(ctx, AlarmReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    const val ACTION = "health.athletedata.app.NOTIFY_ALARM"

    fun schedule(ctx: Context, enabled: Boolean) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx)
        if (!enabled) { am.cancel(pi); return }
        val at = next(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Inexakt, braucht keine Sonderberechtigung, löst aber auch im Doze aus (höchstens alle 9 min).
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Startet den Hintergrund-Check sofort (ab Android 12 als „expedited“, damit er nicht wartet). */
    fun runNow(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<NotifyWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .apply { if (Build.VERSION.SDK_INT >= 31) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST) }
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, req)
    }
}

/** Wecker, Neustart und App-Update: Check anstoßen und den nächsten Wecker stellen. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val s = NotifySettings.load(health.athletedata.app.appPrefs(ctx))
        if (intent.action == Alarms.ACTION && s.anyEnabled) Alarms.runNow(ctx)
        if (intent.action != Alarms.ACTION) Notifier.schedule(ctx, s)   // nach Neustart/Update alles neu planen
        else Alarms.schedule(ctx, s.anyEnabled)
    }
}
