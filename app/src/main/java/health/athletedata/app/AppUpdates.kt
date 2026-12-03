package health.athletedata.app

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** Zustand des Update-Hinweises. */
sealed interface UpdateState {
    data object None : UpdateState
    data object Checking : UpdateState
    /** Nur nach „Nach Updates suchen“: es gibt nichts Neues. */
    data object UpToDate : UpdateState
    /** Nur nach „Nach Updates suchen“: Play nicht erreichbar (z. B. App nicht aus dem Play Store installiert). */
    data object Unavailable : UpdateState
    data class Available(val versionCode: Int) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data object Ready : UpdateState
}

/** Regeln, wann geprüft und wann der Hinweis gezeigt wird – ohne Android, damit testbar. */
object UpdatePolicy {
    const val SNOOZE_DAYS = 3L

    /** Automatisch höchstens einmal am Tag; „Nach Updates suchen“ immer. */
    fun shouldCheck(lastCheckDay: String?, today: LocalDate, manual: Boolean) = manual || lastCheckDay != today.toString()

    /** „Später“ gilt für genau diese Version und [SNOOZE_DAYS] Tage. */
    fun snoozed(versionCode: Int, snoozedCode: Int, snoozedUntil: String?, today: LocalDate): Boolean {
        if (versionCode != snoozedCode) return false
        val until = snoozedUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return today.isBefore(until)
    }

    fun percent(downloaded: Long, total: Long) = if (total <= 0) 0 else ((downloaded * 100) / total).toInt().coerceIn(0, 100)
}

/** Google Play In-App Updates („flexibel“): Hinweis, Laden im Hintergrund, Neustart zum Installieren. */
class AppUpdates private constructor(ctx: Context) {
    private val prefs = appPrefs(ctx)
    private val manager: AppUpdateManager? = runCatching { AppUpdateManagerFactory.create(ctx.applicationContext) }.getOrNull()
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state
    private var info: AppUpdateInfo? = null

    private val listener = InstallStateUpdatedListener { s ->
        _state.value = when (s.installStatus()) {
            InstallStatus.PENDING, InstallStatus.DOWNLOADING -> UpdateState.Downloading(UpdatePolicy.percent(s.bytesDownloaded(), s.totalBytesToDownload()))
            InstallStatus.DOWNLOADED -> UpdateState.Ready
            InstallStatus.INSTALLED -> UpdateState.None
            InstallStatus.FAILED, InstallStatus.CANCELED -> info?.let { UpdateState.Available(it.availableVersionCode()) } ?: UpdateState.None
            else -> _state.value
        }
    }

    init { runCatching { manager?.registerListener(listener) } }

    /** Beim Öffnen der App (höchstens einmal am Tag) oder auf Wunsch aus den Einstellungen. */
    fun check(manual: Boolean = false, today: LocalDate = LocalDate.now()) {
        val m = manager ?: run { if (manual) _state.value = UpdateState.Unavailable; return }
        val auto = UpdatePolicy.shouldCheck(prefs.getString("update_check_day", null), today, manual)
        if (manual) _state.value = UpdateState.Checking
        runCatching {
            m.appUpdateInfo.addOnSuccessListener { i ->
                info = i
                if (auto) prefs.edit().putString("update_check_day", today.toString()).apply()
                val code = i.availableVersionCode()
                _state.value = when {
                    // Fertig geladen (auch aus einer früheren Sitzung): immer anbieten
                    i.installStatus() == InstallStatus.DOWNLOADED -> UpdateState.Ready
                    i.installStatus() == InstallStatus.DOWNLOADING -> UpdateState.Downloading(UpdatePolicy.percent(i.bytesDownloaded(), i.totalBytesToDownload()))
                    i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && i.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) &&
                        (manual || (auto && !UpdatePolicy.snoozed(code, prefs.getInt("update_snooze_code", -1), prefs.getString("update_snooze_until", null), today))) ->
                        UpdateState.Available(code)
                    manual -> UpdateState.UpToDate
                    _state.value is UpdateState.Available -> _state.value
                    else -> UpdateState.None
                }
            }.addOnFailureListener { if (manual) _state.value = UpdateState.Unavailable }
        }.onFailure { if (manual) _state.value = UpdateState.Unavailable }
    }

    /** „Aktualisieren“: Play-Dialog zum Laden im Hintergrund. */
    fun start(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        val i = info ?: return
        val m = manager ?: return
        runCatching { m.startUpdateFlowForResult(i, launcher, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()) }
    }

    /** „Später“: diese Version für [UpdatePolicy.SNOOZE_DAYS] Tage nicht mehr zeigen. */
    fun later(today: LocalDate = LocalDate.now()) {
        (_state.value as? UpdateState.Available)?.let {
            prefs.edit().putInt("update_snooze_code", it.versionCode).putString("update_snooze_until", today.plusDays(UpdatePolicy.SNOOZE_DAYS).toString()).apply()
        }
        _state.value = UpdateState.None
    }

    /** Ergebnis des Play-Dialogs: abgebrochen zählt wie „Später“. */
    fun onFlowResult(ok: Boolean) { if (!ok) later() }

    /** „Neu starten“: installiert das geladene Update, die App startet neu. */
    fun restart() { runCatching { manager?.completeUpdate() } }

    /** Hinweis aus den Einstellungen wieder ausblenden (z. B. „Aktuell“). */
    fun clearResult() { if (_state.value == UpdateState.UpToDate || _state.value == UpdateState.Unavailable) _state.value = UpdateState.None }

    companion object {
        @Volatile private var instance: AppUpdates? = null
        fun get(ctx: Context): AppUpdates = instance ?: synchronized(this) { instance ?: AppUpdates(ctx.applicationContext).also { instance = it } }
    }
}
