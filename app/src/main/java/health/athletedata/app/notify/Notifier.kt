package health.athletedata.app.notify

import health.athletedata.app.t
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
        nm.createNotificationChannel(NotificationChannel(Channels.MORNING, t("Morgen-Briefing", "Morning briefing"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t("Deine Bereitschaft, sobald sie für heute berechnet ist", "Your readiness as soon as it has been calculated for today")
        })
        nm.createNotificationChannel(NotificationChannel(Channels.ACTIVITIES, t("Neue Einheiten", "New sessions"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t("Wenn eine neue Einheit synchronisiert wurde", "When a new session has synced")
        })
        nm.createNotificationChannel(NotificationChannel(Channels.REMINDERS, t("Erinnerungen", "Reminders"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t("Geplante Einheiten, die heute noch offen sind", "Planned sessions still open today")
        })
        nm.createNotificationChannel(NotificationChannel(Channels.HINTS, t("Hinweise", "Hints"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t("Frühwarnung bei auffälligen Werten und Pendel-Wetter", "Early warning for unusual values and commute weather")
        })
        nm.createNotificationChannel(NotificationChannel(Channels.HIGHLIGHTS, t("Erfolge & Rückblick", "Achievements & recap"), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t("Meilensteine, neue Bestwerte und der Wochenrückblick am Sonntagabend", "Milestones, new bests and the weekly recap on Sunday evening")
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
            .setStyle(m.image?.let { NotificationCompat.BigPictureStyle().bigPicture(it).setSummaryText(m.text.lineSequence().first()) }
                ?: NotificationCompat.BigTextStyle().bigText(m.text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .apply {
                m.shareOpen?.let { target ->
                    val si = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra(MainActivity.EXTRA_OPEN, target)
                    addAction(0, t("Teilen", "Share"), PendingIntent.getActivity(ctx, m.id + 1, si, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
                if (m.listen) addAction(0, t("Anhören", "Listen"), PendingIntent.getActivity(ctx, m.id + 2, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(MainActivity.EXTRA_OPEN, "listen"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                // Mit App-Sperre: auf dem Sperrbildschirm nur „atmeo – neue Nachricht“, keine Gesundheitswerte.
                if (health.athletedata.app.AppLock.enabled(ctx)) {
                    setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    setPublicVersion(NotificationCompat.Builder(ctx, m.channel).setSmallIcon(R.drawable.ic_stat_pulse)
                        .setColor(0xFF1ED67A.toInt()).setContentTitle("atmeo")
                        .setContentText(t("Neue Nachricht – entsperren zum Anzeigen", "New message – unlock to view")).build())
                }
            }
            .apply {
                m.food?.let { f ->
                    val i = Intent(ctx, FoodReceiver::class.java).putExtra("fav", f.json().toString()).putExtra("notif", m.id)
                    addAction(0, t("${f.name} eintragen", "Log ${f.name}"), PendingIntent.getBroadcast(ctx, m.id * 10, i,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
                if (m.open == "food") addAction(0, t("Anderes eintragen", "Log something else"), pi)
                m.rate?.let { (src, id) ->
                    listOf(3 to t("😌 Locker", "😌 Easy"), 6 to t("💪 Mittel", "💪 Medium"), 8 to t("🥵 Hart", "🥵 Hard")).forEachIndexed { i, (rpe, label) ->
                        val intent = Intent(ctx, RateReceiver::class.java)
                            .putExtra("source", src).putExtra("id", id).putExtra("rpe", rpe).putExtra("notif", m.id).putExtra("label", label)
                        addAction(0, label, PendingIntent.getBroadcast(ctx, m.id * 10 + i, intent,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                    }
                }
            }
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(m.id, n)
            // Zum Nachlesen unter der Glocke auf „Heute“
            health.athletedata.app.Inbox.add(health.athletedata.app.appPrefs(ctx), m.channel, m.title, m.text, m.open)
        } catch (_: SecurityException) {
        }
    }

    /** Plant den Hintergrund-Check (alle 30 Minuten bei Internetverbindung) oder beendet ihn. */
    fun schedule(ctx: Context, settings: NotifySettings) {
        val wm = WorkManager.getInstance(ctx)
        Alarms.schedule(ctx, settings.anyEnabled)
        if (!settings.anyEnabled) {
            wm.cancelUniqueWork(WORK); return
        }
        val req = PeriodicWorkRequestBuilder<NotifyWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Ersetzt eine Benachrichtigung durch eine kurze Bestätigung. */
    fun confirm(ctx: Context, id: Int, title: String, text: String) {
        if (!canPost(ctx)) return
        val n = NotificationCompat.Builder(ctx, Channels.ACTIVITIES)
            .setSmallIcon(R.drawable.ic_stat_pulse).setColor(0xFF1ED67A.toInt())
            .setContentTitle(title).setContentText(text).setAutoCancel(true).setTimeoutAfter(15_000).build()
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) { }
    }
}

/** Nimmt „Locker / Mittel / Hart“ aus der Benachrichtigung entgegen und speichert es im Hintergrund. */
class RateReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val data = androidx.work.Data.Builder()
            .putString("source", intent.getStringExtra("source"))
            .putString("id", intent.getStringExtra("id"))
            .putInt("rpe", intent.getIntExtra("rpe", 0))
            .putInt("notif", intent.getIntExtra("notif", 0))
            .putString("label", intent.getStringExtra("label"))
            .build()
        Notifier.confirm(ctx, intent.getIntExtra("notif", 0), t("Wird gespeichert …", "Saving …"), intent.getStringExtra("label") ?: "")
        WorkManager.getInstance(ctx).enqueue(
            androidx.work.OneTimeWorkRequestBuilder<RateWorker>().setInputData(data)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
        )
    }
}

class RateWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = health.athletedata.app.appPrefs(applicationContext)
        val key = health.athletedata.app.ApiKey.load(prefs)
        val id = inputData.getString("id") ?: return Result.failure()
        val rpe = inputData.getInt("rpe", 0)
        val notif = inputData.getInt("notif", 0)
        val client = health.athletedata.app.McpClient({ key }, sessionStore = health.athletedata.app.PrefsSessionStore(prefs))
        val args = org.json.JSONObject().put("source_activity_id", id).put("rpe", rpe)
        inputData.getString("source")?.let { args.put("source", it) }
        return runCatching { client.callTool("set_activity_feedback", args) }.fold(
            onSuccess = {
                health.athletedata.app.Rated.mark(prefs, id)
                Notifier.confirm(applicationContext, notif, t("✓ Bewertung gespeichert", "✓ Rating saved"), t("${inputData.getString("label")} (Anstrengung $rpe von 10)", "${inputData.getString("label")} (effort $rpe of 10)"))
                Result.success()
            },
            onFailure = {
                if (runAttemptCount < 2) Result.retry() else {
                    Notifier.confirm(applicationContext, notif, t("Bewertung nicht gespeichert", "Rating not saved"), t("Bitte in der App bei der Einheit nachtragen.", "Please add it to the session in the app."))
                    Result.failure()
                }
            },
        )
    }
}

/** „Favorit eintragen“ aus der Eiweiß-Erinnerung: trägt im Hintergrund ein, ohne die App zu öffnen. */
class FoodReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val data = androidx.work.Data.Builder().putString("fav", intent.getStringExtra("fav")).putInt("notif", intent.getIntExtra("notif", 0)).build()
        Notifier.confirm(ctx, intent.getIntExtra("notif", 0), t("Wird eingetragen …", "Logging …"), "")
        WorkManager.getInstance(ctx).enqueue(
            androidx.work.OneTimeWorkRequestBuilder<FoodWorker>().setInputData(data)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
        )
    }
}

class FoodWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = health.athletedata.app.appPrefs(applicationContext)
        health.athletedata.app.I18n.load(prefs); health.athletedata.app.MyLook.load(prefs)
        val key = health.athletedata.app.ApiKey.load(prefs)
        val f = runCatching { health.athletedata.app.Nutrition.Favorite.from(org.json.JSONObject(inputData.getString("fav") ?: "")) }.getOrNull() ?: return Result.failure()
        val notif = inputData.getInt("notif", 0)
        val client = health.athletedata.app.McpClient({ key }, sessionStore = health.athletedata.app.PrefsSessionStore(prefs))
        val meal = health.athletedata.app.Nutrition.mealFor(java.time.LocalTime.now())
        return runCatching { client.callTool("food_log_entry", health.athletedata.app.Nutrition.entryArgs(f, meal)) }.fold(
            onSuccess = {
                Notifier.confirm(applicationContext, notif, t("✓ Eingetragen", "✓ Logged"),
                    t("${f.name} · ${Math.round(f.protein)} g Eiweiß", "${f.name} · ${Math.round(f.protein)} g protein"))
                Result.success()
            },
            onFailure = {
                if (runAttemptCount < 2) Result.retry() else {
                    Notifier.confirm(applicationContext, notif, t("Nicht eingetragen", "Not logged"), t("Bitte in der App eintragen.", "Please log it in the app."))
                    Result.failure()
                }
            },
        )
    }
}
