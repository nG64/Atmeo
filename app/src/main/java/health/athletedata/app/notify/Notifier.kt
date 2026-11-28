package health.athletedata.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import health.athletedata.app.MainActivity
import health.athletedata.app.R
import java.util.concurrent.TimeUnit

object Notifier {
    private const val WORK = "athletedata-notify"

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(Channels.MORNING, "Morgen-Briefing", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Deine Bereitschaft, sobald sie für heute berechnet ist"
        })
        nm.createNotificationChannel(NotificationChannel(Channels.ACTIVITIES, "Neue Einheiten", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Wenn eine neue Einheit synchronisiert wurde"
        })
        nm.createNotificationChannel(NotificationChannel(Channels.REMINDERS, "Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Geplante Einheiten, die heute noch offen sind"
        })
        nm.createNotificationChannel(NotificationChannel(Channels.HINTS, "Hinweise", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Frühwarnung bei auffälligen Werten und Pendel-Wetter"
        })
        nm.createNotificationChannel(NotificationChannel(Channels.HIGHLIGHTS, "Erfolge & Rückblick", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Meilensteine, neue Bestwerte und der Wochenrückblick am Sonntagabend"
        })
    }

    fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, m: Message) {
        if (!canPost(ctx)) return
        val intent = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        m.open?.let { intent.putExtra(MainActivity.EXTRA_OPEN, it) }
        val pi = PendingIntent.getActivity(ctx, m.id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, m.channel)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setColor(0xFF1ED67A.toInt())
            .setContentTitle(m.title)
            .setContentText(m.text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(m.text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(m.id, n)
        } catch (_: SecurityException) {
        }
    }

    /** Plant den Hintergrund-Check (alle 30 Minuten bei Internetverbindung) oder beendet ihn. */
    fun schedule(ctx: Context, settings: NotifySettings) {
        val wm = WorkManager.getInstance(ctx)
        if (!settings.anyEnabled) {
            wm.cancelUniqueWork(WORK); return
        }
        val req = PeriodicWorkRequestBuilder<NotifyWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
