package health.athletedata.app

import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Absturzberichte – nur auf Wunsch (Einstellungen) und nur lokal: Bei einem Absturz wird der Fehler in eine Datei
 * auf dem Handy geschrieben. Verschickt wird nichts automatisch; du kannst den Bericht selbst teilen.
 */
object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "crash.txt")
    /** Standard: an (der Bericht bleibt auf dem Handy, verschickt wird nur auf Wunsch). */
    fun enabled(ctx: Context) = appPrefs(ctx).getBoolean("crash_reports", true)
    fun setEnabled(ctx: Context, on: Boolean) { appPrefs(ctx).edit().putBoolean("crash_reports", on).apply(); if (!on) clear(ctx) }
    fun last(ctx: Context): String? = file(ctx).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    fun clear(ctx: Context) { file(ctx).delete() }

    /** Ohne persönliche Daten: Zeit, App-Version, Android-Version, Gerät und der Fehler selbst. */
    fun report(t: Throwable, version: String): String = buildString {
        appendLine("atmeo $version · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine(java.time.ZonedDateTime.now().toString())
        appendLine()
        append(t.stackTraceToString().lines().take(60).joinToString("\n"))
    }

    /** Liegt ein Bericht vor, der noch nicht angeboten wurde? (Für den Hinweis beim nächsten Start.) */
    fun pending(ctx: Context): String? {
        val f = file(ctx)
        if (!f.exists()) return null
        return last(ctx)?.takeIf { appPrefs(ctx).getLong("crash_seen", 0L) < f.lastModified() }
    }
    fun markSeen(ctx: Context) { appPrefs(ctx).edit().putLong("crash_seen", file(ctx).lastModified()).apply() }

    // ---------- Absturz-Schleife ----------
    // Stürzt die App kurz nach dem Start ab, wird mitgezählt. Ab dem zweiten Mal in Folge leert der nächste Start den
    // Zwischenspeicher – sonst würde ein gespeicherter, unlesbarer Stand jeden Start wieder abstürzen lassen.

    const val EARLY_MS = 20_000L
    const val STREAK = "crash_streak"
    const val RECOVERED = "crash_recovered"

    /** Beim Absturz: früh nach dem Start? Dann Zähler hoch (synchron, der Prozess endet gleich). */
    fun countCrash(p: android.content.SharedPreferences, uptimeMs: Long) {
        if (uptimeMs <= EARLY_MS) p.edit().putInt(STREAK, p.getInt(STREAK, 0) + 1).commit()
    }

    /** Beim Start: nach zwei frühen Abstürzen in Folge Zwischenspeicher leeren. Gibt true zurück, wenn geleert wurde. */
    fun recoverIfLooping(p: android.content.SharedPreferences, clearCache: () -> Unit): Boolean {
        if (p.getInt(STREAK, 0) < 2) return false
        runCatching(clearCache)
        p.edit().putInt(STREAK, 0).putBoolean(RECOVERED, true).commit()
        return true
    }

    /** App läuft stabil: Zähler zurücksetzen. */
    fun stable(p: android.content.SharedPreferences) { if (p.getInt(STREAK, 0) != 0) p.edit().putInt(STREAK, 0).apply() }

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val started = android.os.SystemClock.elapsedRealtime()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { countCrash(appPrefs(app), android.os.SystemClock.elapsedRealtime() - started) }
            runCatching {
                if (enabled(app)) {
                    val v = app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
                    file(app).writeText(report(e, v))
                }
            }
            previous?.uncaughtException(thread, e)
        }
        recoverIfLooping(appPrefs(app)) { File(app.filesDir, "cache").listFiles()?.forEach { it.delete() } }
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { stable(appPrefs(app)) } }, EARLY_MS)
    }

    fun share(ctx: Context, text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "atmeo – Absturzbericht / crash report").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(i, t("Bericht teilen", "Share report")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Application: installiert den Absturz-Logger (abschaltbar) und den Schutz vor Absturz-Schleifen für App, Widgets und Hintergrund-Aufgaben. */
class AtmeoApp : android.app.Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
