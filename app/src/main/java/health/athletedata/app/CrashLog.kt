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
    fun enabled(ctx: Context) = appPrefs(ctx).getBoolean("crash_reports", false)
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

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                if (enabled(app)) {
                    val v = app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
                    file(app).writeText(report(e, v))
                }
            }
            previous?.uncaughtException(thread, e)
        }
    }

    fun share(ctx: Context, text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "atmeo – Absturzbericht / crash report").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(i, t("Bericht teilen", "Share report")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Application: installiert den (optionalen) Absturz-Logger für App, Widgets und Hintergrund-Aufgaben. */
class AtmeoApp : android.app.Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
