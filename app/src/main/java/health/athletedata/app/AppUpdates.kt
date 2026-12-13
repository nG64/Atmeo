package health.athletedata.app

import android.content.Context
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
    /** Nur nach „Nach Updates suchen“: GitHub nicht erreichbar (keine Verbindung). */
    data object Unavailable : UpdateState
    /** Nur nach „Nach Updates suchen“ (GitHub-Version): GitHub erreichbar, aber dort liegt keine passende Version. */
    data object NoRelease : UpdateState
    /** Neue Version. Von GitHub zusätzlich mit Versionsnummer, Titel und kurzem Changelog. */
    data class Available(val versionCode: Int, val versionName: String? = null, val title: String? = null, val notes: List<String> = emptyList()) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data object Ready : UpdateState
    /** GitHub-Version: APK geladen und geprüft – „Installieren“ öffnet die Installation von Android. */
    data class Install(val versionName: String) : UpdateState
    /** GitHub-Version: Laden fehlgeschlagen (z. B. keine Verbindung). */
    data object Failed : UpdateState
    /** GitHub-Version: geladen, aber kein passendes Update (nicht neuer oder falsch signiert) – nicht installiert. */
    data class Rejected(val versionName: String, val notNewer: Boolean) : UpdateState
}

/** Regeln, wann geprüft und wann der Hinweis gezeigt wird – ohne Android, damit testbar. */
object UpdatePolicy {
    const val SNOOZE_DAYS = 3L


    /** „Später“ gilt für genau diese Version und [SNOOZE_DAYS] Tage. */
    fun snoozed(versionCode: Int, snoozedCode: Int, snoozedUntil: String?, today: LocalDate): Boolean {
        if (versionCode != snoozedCode) return false
        val until = snoozedUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return today.isBefore(until)
    }

    fun percent(downloaded: Long, total: Long) = if (total <= 0) 0 else ((downloaded * 100) / total).toInt().coerceIn(0, 100)
}

/** Updates von GitHub: Hinweis mit Changelog, Laden, Prüfen, Installation durch Android. */
class AppUpdates private constructor(ctx: Context) {
    private val prefs = appPrefs(ctx)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state
    private val appCtx = ctx.applicationContext
    private val github: GithubInstaller = Flavor.githubInstaller(appCtx)
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private var release: GithubRelease? = null
    private var apk: java.io.File? = null

    /** Bei jedem Öffnen der App oder auf Wunsch aus den Einstellungen. */
    fun check(manual: Boolean = false, today: LocalDate = LocalDate.now()) = checkGithub(manual, today)

    /** „Aktualisieren“: neue Version laden. */
    fun start() = downloadGithub()

    /** „Später“: diese Version für [UpdatePolicy.SNOOZE_DAYS] Tage nicht mehr zeigen. */
    fun later(today: LocalDate = LocalDate.now()) {
        val code = when (val st = _state.value) {
            is UpdateState.Available -> st.versionCode
            is UpdateState.Rejected -> GithubRelease.code(st.versionName)   // kaputtes Release nicht bei jedem Start erneut laden
            else -> null
        }
        code?.let { prefs.edit().putInt("update_snooze_code", it).putString("update_snooze_until", today.plusDays(UpdatePolicy.SNOOZE_DAYS).toString()).apply() }
        _state.value = UpdateState.None
    }

    /** „Installieren“: das geladene Update an Android übergeben. */
    fun restart() { apk?.let { f -> runCatching { github.install(f) } } }

    private fun installedVersion() = runCatching { appCtx.packageManager.getPackageInfo(appCtx.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun checkGithub(manual: Boolean, today: LocalDate) {
        if (manual) _state.value = UpdateState.Checking
        scope.launch {
            val res = runCatching { fetchLatest() }
            val r = res.getOrNull()
            if (r == null) {
                // Netzfehler → „keine Verbindung“; GitHub hat geantwortet, aber nichts Passendes → „keine Version“
                if (manual) _state.value = if (res.isFailure) UpdateState.Unavailable else UpdateState.NoRelease
                return@launch
            }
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
            val code = c.responseCode
            if (code == 404) null
            else if (code != 200) throw java.io.IOException("HTTP $code")
            else GithubRelease.parse(org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() }))
        } finally { c.disconnect() }
    }

    private fun downloadGithub() {
        val gh = github
        val r = release ?: return
        _state.value = UpdateState.Downloading(0)
        scope.launch {
            runCatching { gh.download(r) { p -> _state.value = UpdateState.Downloading(p) } }
                .onSuccess { f -> apk = f; _state.value = UpdateState.Install(r.version); runCatching { gh.install(f) } }
                .onFailure { e -> _state.value = if (e is UpdateRejected) UpdateState.Rejected(r.version, e.notNewer) else UpdateState.Failed }
        }
    }

    /** Hinweis aus den Einstellungen wieder ausblenden (z. B. „Aktuell“). */
    fun clearResult() { if (_state.value is UpdateState.Rejected || _state.value == UpdateState.UpToDate || _state.value == UpdateState.Unavailable || _state.value == UpdateState.NoRelease) _state.value = UpdateState.None }

    /** Fehlermeldung schließen; die Version bleibt angeboten. */
    fun retry() { release?.let { _state.value = UpdateState.Available(it.code, it.version, it.title, it.notes) } ?: run { _state.value = UpdateState.None } }

    companion object {
        @Volatile private var instance: AppUpdates? = null
        fun get(ctx: Context): AppUpdates = instance ?: synchronized(this) { instance ?: AppUpdates(ctx.applicationContext).also { instance = it } }
    }
}
