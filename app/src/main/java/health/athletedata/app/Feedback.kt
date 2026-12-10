package health.athletedata.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/** Rückmeldung per Mail: Gerätedaten sind schon eingetragen, damit Fehler nachvollziehbar sind. Keine Gesundheitsdaten. */
object Feedback {
    const val EMAIL = "atmeosupport@gmail.com"

    enum class Kind { BUG, IDEA }

    fun subject(kind: Kind, version: String) = when (kind) {
        Kind.BUG -> t("atmeo $version – Problem", "atmeo $version – Problem")
        Kind.IDEA -> t("atmeo $version – Idee", "atmeo $version – Idea")
    }

    fun body(kind: Kind, version: String, android: String, device: String, store: String) = buildString {
        append(when (kind) {
            Kind.BUG -> t("Was ist passiert?\n\n\nWas hast du davor gemacht?\n\n\n", "What happened?\n\n\nWhat did you do before?\n\n\n")
            Kind.IDEA -> t("Deine Idee:\n\n\n", "Your idea:\n\n\n")
        })
        append("—\n")
        append("atmeo $version ($store)\n")
        append("Android $android\n")
        append(device)
    }

    fun intent(ctx: Context, kind: Kind): Intent {
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
        val store = if (Flavor.GITHUB) "GitHub" else "Google Play"
        val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val s = subject(kind, version)
        val b = body(kind, version, Build.VERSION.RELEASE ?: "?", device, store)
        return Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, s)
            putExtra(Intent.EXTRA_TEXT, b)
        }
    }

    /** Öffnet die Mail-App; ohne Mail-App false. */
    fun send(ctx: Context, kind: Kind): Boolean = runCatching {
        ctx.startActivity(Intent.createChooser(intent(ctx, kind), t("Feedback senden", "Send feedback")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)
}
