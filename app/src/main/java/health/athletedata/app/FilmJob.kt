package health.athletedata.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import health.athletedata.app.ui.FilmState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Erstellt ein Video unabhängig von der offenen Seite. Verlässt man die App, hält [FilmService] die Arbeit am Leben;
 * ist das Video fertig und niemand schaut zu, kommt eine Nachricht.
 */
object FilmJob {
    internal data class Now(val film: ShareFilm, val format: ShareFormat, val caption: String?, val state: FilmState, val img: ImageBitmap? = null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val flow = MutableStateFlow<Now?>(null)
    internal val now: StateFlow<Now?> = flow
    private var job: Job? = null
    /** Ist das Fenster mit dem Fortschritt gerade zu sehen? */
    @Volatile private var watched = false

    /** Beginnt [film]; derselbe Film läuft einfach weiter, ein anderer ersetzt ihn. */
    @Synchronized fun start(context: Context, film: ShareFilm, format: ShareFormat, caption: String?) {
        if (flow.value?.film === film) return
        val ctx = context.applicationContext; val before = job; before?.cancel()
        flow.value = Now(film, format, caption, FilmState.Working(0f))
        fun put(s: FilmState, img: ImageBitmap? = null) { val cur = flow.value; if (cur?.film === film) flow.value = cur.copy(state = s, img = img ?: cur.img) }
        job = scope.launch {
            // Der vorige Film räumt erst auf, dann gehört die Datei diesem
            runCatching { before?.join() }
            val me = this
            val end = try {
                FilmState.Ready(VideoMaker.make(film, Share.videoFile(ctx), onLoad = { put(FilmState.Working(it, true)); me.isActive }) { i, b ->
                    if (i % 4 == 0 || i == film.frames - 1) put(FilmState.Working((i + 1f) / film.frames), Bitmap.createScaledBitmap(b, 432, 432 * b.height / b.width, true).asImageBitmap())
                    me.isActive
                })
            } catch (e: CancellationException) { throw e } catch (e: VideoMaker.Stopped) { FilmState.Failed() } catch (e: Throwable) {
                android.util.Log.w("atmeo", "video", e)
                FilmState.Failed((e as? FlightTiles.Unavailable)?.let { if (it.away) t("Für diese Gegend gibt es noch keine Luftbilder", "There are no aerial images for this area yet") else t("Der Luftbild-Dienst ist gerade nicht erreichbar", "The aerial image service can't be reached right now") })
            }
            if (!me.isActive) return@launch
            put(end)
            if (!watched) FilmService.done(ctx, end)
        }
        // Darf der Dienst gerade nicht starten, entsteht der Film trotzdem, solange die App offen ist
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, FilmService::class.java)) }.onFailure { android.util.Log.w("atmeo", "film service", it) }
    }

    /** Bricht ab oder räumt das fertige Video weg. */
    @Synchronized fun stop() { job?.cancel(); job = null; flow.value = null }
    /** Fertig geteilt: Der Stand wird vergessen, die Datei bleibt für die Ziel-App liegen. */
    fun keepFile() { if (!working) stop() }
    fun watch(ctx: Context, on: Boolean) { watched = on; if (on) NotificationManagerCompat.from(ctx).cancel(FilmService.DONE) }
    val working get() = flow.value?.state is FilmState.Working
}

/** Hält die Video-Erstellung am Leben, wenn die App nicht mehr zu sehen ist, und zeigt den Fortschritt als Benachrichtigung. */
class FilmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var on = false
    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == STOP) { FilmJob.stop(); leave(); return START_NOT_STICKY }
        val type = if (Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        runCatching { ServiceCompat.startForeground(this, WORK, note(this, 0, true), type) }.onFailure { android.util.Log.w("atmeo", "film foreground", it); stopSelf(); return START_NOT_STICKY }
        if (on) return START_NOT_STICKY
        on = true
        scope.launch {
            var shown = -1
            FilmJob.now.collect { n ->
                val s = n?.state as? FilmState.Working; if (s == null) { leave(); return@collect }
                val pct = (s.part * 100).toInt() + if (s.loading) 1000 else 0
                if (pct / 5 != shown / 5) { shown = pct; if (canPost()) try { NotificationManagerCompat.from(this@FilmService).notify(WORK, note(this@FilmService, pct % 1000, s.loading)) } catch (_: SecurityException) { } }
            }
        }
        return START_NOT_STICKY
    }
    private fun canPost() = health.athletedata.app.notify.Notifier.canPost(this)
    private fun leave() { on = false; ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
    /** Android begrenzt solche Dienste auf einige Stunden am Tag. */
    override fun onTimeout(startId: Int, fgsType: Int) { FilmJob.stop(); leave() }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        private const val CHANNEL = "film"; private const val WORK = 7301; const val DONE = 7302; private const val STOP = "stop"
        private fun open(ctx: Context) = PendingIntent.getActivity(ctx, DONE, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.EXTRA_OPEN, "film"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        private fun base(ctx: Context): NotificationCompat.Builder {
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Videos", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = t("Fortschritt und fertige Videos zum Teilen", "Progress and finished videos to share") })
            return NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat_pulse).setColor(0xFF1ED67A.toInt()).setContentIntent(open(ctx))
        }
        private fun note(ctx: Context, pct: Int, loading: Boolean) = base(ctx).setContentTitle(if (loading) t("Bilder werden geladen", "Loading images") else t("Video wird erstellt", "Creating video"))
            .setContentText("$pct %").setProgress(100, pct, loading && pct == 0).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .addAction(0, t("Abbrechen", "Cancel"), PendingIntent.getService(ctx, 1, Intent(ctx, FilmService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)).build()
        internal fun done(ctx: Context, s: FilmState) {
            if (!health.athletedata.app.notify.Notifier.canPost(ctx)) return
            val ok = s is FilmState.Ready
            val n = base(ctx).setContentTitle(if (ok) t("Dein Video ist fertig", "Your video is ready") else t("Das Video hat nicht geklappt", "The video didn't work"))
                .setContentText(if (ok) t("Antippen zum Ansehen, Speichern und Teilen", "Tap to view, save and share") else (s as? FilmState.Failed)?.why ?: t("Tippe hier und versuch es noch einmal", "Tap here and try again")).setAutoCancel(true).build()
            try { NotificationManagerCompat.from(ctx).notify(DONE, n) } catch (_: SecurityException) { }
        }
    }
}
