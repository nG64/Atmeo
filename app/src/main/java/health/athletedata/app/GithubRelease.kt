package health.athletedata.app

import org.json.JSONObject

/** Neueste Version auf GitHub: Versionsnummer, APK-Adresse und der kurze Changelog in der App-Sprache. */
data class GithubRelease(val version: String, val apkUrl: String, val size: Long, val title: String?, val notes: List<String>) {
    /** Für „Später“ (gilt pro Version) – 3.25.0 → 32500. */
    val code get() = GithubRelease.code(version)

    companion object {
        const val REPO = "nG64/Atmeo"
        const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"

        /** Updates nur per HTTPS direkt aus diesem Repo auf github.com (Weiterleitungen zum GitHub-Speicher sind ok). */
        fun trustedUrl(url: String): Boolean = url.startsWith("https://github.com/$REPO/releases/download/") ||
            url.startsWith("https://api.github.com/repos/$REPO/releases/assets/")

        /** „v3.25.0“ → [3, 25, 0]; unlesbare Teile zählen als 0. */
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').take(3).map { it.toIntOrNull() ?: 0 }.let { it + List(3 - it.size) { 0 } }
        fun code(v: String) = parts(v).let { (a, b, c) -> a * 10_000 + b * 100 + c }
        /** Ist [remote] neuer als [installed]? */
        fun newer(remote: String, installed: String) = parts(remote).zip(parts(installed)).firstOrNull { (r, i) -> r != i }?.let { (r, i) -> r > i } ?: false

        /**
         * Liest die Antwort von releases/latest. Der Text hat einen deutschen Teil und nach „---“ einen englischen („## 🇬🇧 …“);
         * genommen wird der Teil in der App-Sprache, davon Überschrift und Aufzählungspunkte.
         */
        fun parse(json: JSONObject, lang: String = I18n.lang): GithubRelease? {
            val tag = json.optString("tag_name").takeIf { it.isNotBlank() } ?: return null
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
            val apk = json.optJSONArray("assets").objects().firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
            val url = apk.optString("browser_download_url").takeIf { it.startsWith("https://") } ?: return null
            val parts = json.optString("body").replace("\r", "").split(Regex("\n-{3,}\n"))
            val en = parts.firstOrNull { it.contains("🇬🇧") }
            val section = (if (lang == "en") en else null) ?: parts.firstOrNull() ?: ""
            val lines = section.lines().map { it.trim() }
            val title = lines.firstOrNull { it.startsWith("## ") }?.removePrefix("## ")?.removePrefix("🇬🇧")?.trim()
            val notes = lines.filter { it.startsWith("- ") }.map { it.removePrefix("- ").trim() }.filter { it.isNotEmpty() }
            return GithubRelease(tag.removePrefix("v"), url, apk.optLong("size"), title, notes)
        }
    }
}

/** Die geladene Datei ist kein passendes Update: [notNewer] = nicht neuer als die installierte App, sonst falsches Paket/Signatur. */
class UpdateRejected(val notNewer: Boolean) : Exception(if (notNewer) "APK nicht neuer als die installierte Version" else "APK passt nicht zu atmeo")

/** Laden und Installieren einer APK von GitHub – nur in der GitHub-Variante vorhanden (siehe src/github). */
interface GithubInstaller {
    /** Lädt die APK in den Zwischenspeicher und prüft Paket, Version und Signatur. [progress] in Prozent. */
    fun download(r: GithubRelease, progress: (Int) -> Unit): java.io.File
    /** Öffnet die Installation von Android. false = erst „Unbekannte Apps installieren“ erlauben (Einstellungen werden geöffnet). */
    fun install(apk: java.io.File): Boolean
}
