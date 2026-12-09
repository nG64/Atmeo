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
import kotlinx.coroutines.launch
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
    /** Neue Version. Von GitHub zusätzlich mit Versionsnummer, Titel und kurzem Changelog. */
    data class Available(val versionCode: Int, val versionName: String? = null, val title: String? = null, val notes: List<String> = emptyList()) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data object Ready : UpdateState
    /** GitHub-Version: APK geladen und geprüft – „Installieren“ öffnet die Installation von Android. */
    data class Install(val versionName: String) : UpdateState
    /** GitHub-Version: Laden fehlgeschlagen (z. B. keine Verbindung). */
    data object Failed : UpdateState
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
    private val appCtx = ctx.applicationContext
    /** GitHub-Variante und nicht über Google Play installiert: Updates von GitHub statt von Play. */
    private val github: GithubInstaller? = Flavor.githubInstaller(appCtx)?.takeIf { !fromPlay(appCtx) }
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private var release: GithubRelease? = null
    private var apk: java.io.File? = null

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
        if (github != null) return checkGithub(manual, today)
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
        if (github != null) return downloadGithub()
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
    fun restart() {
        val gh = github
        if (gh != null) { apk?.let { f -> runCatching { gh.install(f) } }; return }
        runCatching { manager?.completeUpdate() }
    }

    private fun installedVersion() = runCatching { appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun checkGithub(manual: Boolean, today: LocalDate) {
        val auto = UpdatePolicy.shouldCheck(prefs.getString("update_check_day", null), today, manual)
        if (!auto) return
        if (manual) _state.value = UpdateState.Checking
        scope.launch {
            val r = runCatching { fetchLatest() }.getOrNull()
            if (r == null) { if (manual) _state.value = UpdateState.Unavailable; return@launch }
            prefs.edit().putString("update_check_day", today.toString()).apply()
            release = r
            val cur = _state.value
            _state.value = when {
                cur is UpdateState.Downloading || cur is UpdateState.Install -> cur
                GithubRelease.newer(r.version, installedVersion()) &&
                    (manual || !UpdatePolicy.snoozed(r.code, prefs.getInt("update_snooze_code", -1), prefs.getString("update_snooze_until", null), today)) ->
                    UpdateState.Available(r.code, r.version, r.title, r.notes)
                manual -> UpdateState.UpToDate
                else -> UpdateState.None
            }
        }
    }

    private fun fetchLatest(): GithubRelease? {
        val c = (java.net.URL(GithubRelease.LATEST).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json"); setRequestProperty("User-Agent", "atmeo-app")
        }
        return try {
            if (c.responseCode != 200) null else GithubRelease.parse(org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() }))
        } finally { c.disconnect() }
    }

    private fun downloadGithub() {
        val gh = github ?: return
        val r = release ?: return
        _state.value = UpdateState.Downloading(0)
        scope.launch {
            runCatching { gh.download(r) { p -> _state.value = UpdateState.Downloading(p) } }
                .onSuccess { f -> apk = f; _state.value = UpdateState.Install(r.version); runCatching { gh.install(f) } }
                .onFailure { _state.value = UpdateState.Failed }
        }
    }

    /** Hinweis aus den Einstellungen wieder ausblenden (z. B. „Aktuell“). */
    fun clearResult() { if (_state.value == UpdateState.UpToDate || _state.value == UpdateState.Unavailable) _state.value = UpdateState.None }

    /** Fehlermeldung schließen; die Version bleibt angeboten. */
    fun retry() { release?.let { _state.value = UpdateState.Available(it.code, it.version, it.title, it.notes) } ?: run { _state.value = UpdateState.None } }

    companion object {
        /** Wurde die App über Google Play installiert? Dann kommen Updates immer von dort. */
        fun fromPlay(ctx: Context): Boolean = runCatching {
            val installer = if (android.os.Build.VERSION.SDK_INT >= 30) ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
                else @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(ctx.packageName)
            installer == "com.android.vending"
        }.getOrDefault(false)

        @Volatile private var instance: AppUpdates? = null
        fun get(ctx: Context): AppUpdates = instance ?: synchronized(this) { instance ?: AppUpdates(ctx.applicationContext).also { instance = it } }
    }
}
