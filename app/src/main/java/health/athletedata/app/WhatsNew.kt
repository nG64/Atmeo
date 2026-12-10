package health.athletedata.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** „Was ist neu“: einmal nach einem Update die Neuerungen aus releases.json (als Asset mitgeliefert). */
object WhatsNew {
    data class Entry(val version: String, val title: String, val changes: List<String>)

    private const val SEEN = "whatsnew_seen"
    const val ASSET = "releases.json"

    /** Eintrag zur Version in der aktuellen Sprache; null, wenn es keinen gibt. */
    fun parse(json: JSONObject, version: String, en: Boolean = I18n.en): Entry? {
        val arr = json.optJSONArray("releases") ?: return null
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            if (r.optString("version") != version) continue
            val title = r.optString(if (en) "title_en" else "title").ifBlank { r.optString("title") }
            val list = r.optJSONArray(if (en) "changes_en" else "changes") ?: r.optJSONArray("changes")
            val changes = (0 until (list?.length() ?: 0)).mapNotNull { list?.optString(it)?.takeIf { s -> s.isNotBlank() } }
            if (title.isBlank() && changes.isEmpty()) return null
            return Entry(version, title, changes.take(6))
        }
        return null
    }

    /**
     * Zeigen? Nur nach einem Update (nicht bei Neuinstallation) und nur einmal je Version.
     * Bei Neuinstallation wird die Version still als gesehen gemerkt.
     */
    fun shouldShow(p: SharedPreferences, version: String, freshInstall: Boolean): Boolean {
        val seen = p.getString(SEEN, null)
        if (seen == version) return false
        if (freshInstall || seen == null && !p.getBoolean("onboarded", false)) { markSeen(p, version); return false }
        return true
    }

    fun markSeen(p: SharedPreferences, version: String) = p.edit().putString(SEEN, version).apply()

    fun pending(ctx: Context): Entry? = runCatching {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val version = info.versionName ?: return null
        val p = appPrefs(ctx)
        if (!shouldShow(p, version, info.firstInstallTime == info.lastUpdateTime)) return null
        val json = JSONObject(ctx.assets.open(ASSET).bufferedReader().use { it.readText() })
        parse(json, version) ?: run { markSeen(p, version); null }
    }.getOrNull()
}
