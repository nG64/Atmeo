package health.athletedata.app

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/** Einfacher Datei-Cache: letzte Antworten werden beim Start sofort angezeigt. */
class DiskCache(context: Context) {
    private val dir = File(context.filesDir, "cache").apply { mkdirs() }
    private val prefs = appPrefs(context)
    /** Im Demo-Modus wird nichts zwischengespeichert (und nichts Altes gezeigt). */
    private val demo get() = prefs.getBoolean(Demo.PREF, false)
    private fun file(key: String) = File(dir, key.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".json")

    fun get(key: String): Pair<String, Long>? = if (demo) null else runCatching {
        val f = file(key)
        if (f.exists()) f.readText() to f.lastModified() else null
    }.getOrNull()

    fun put(key: String, value: String) { if (!demo) runCatching { file(key).writeText(value) } }

    /** Löscht Einträge, deren Name mit [prefix] beginnt und deren Inhalt [stale] ist. */
    fun drop(prefix: String, stale: (String) -> Boolean) { dir.listFiles()?.forEach { f -> if (f.name.startsWith(prefix) && runCatching { stale(f.readText()) }.getOrDefault(false)) f.delete() } }

    fun clear() { dir.listFiles()?.forEach { it.delete() } }
}

/** Speichert die MCP-Sitzung in den SharedPreferences (geteilt von App und Hintergrund-Worker). */
class PrefsSessionStore(private val prefs: SharedPreferences) : McpClient.SessionStore {
    override fun load(): Pair<String, String>? {
        val id = prefs.getString("mcp_session", null) ?: return null
        if (prefs.contains("mcp_session_key")) prefs.edit().remove("mcp_session_key").apply()
        val fp = prefs.getString("mcp_session_fp", null) ?: return null
        return id to fp
    }

    override fun save(sessionId: String?, apiKey: String?) {
        // Nur ein Fingerabdruck des Keys, nie der Key selbst (früher stand er hier im Klartext).
        prefs.edit().putString("mcp_session", sessionId).remove("mcp_session_key")
            .putString("mcp_session_fp", apiKey?.let { ApiKey.fingerprint(it) }).apply()
    }
}

fun appPrefs(context: Context): SharedPreferences = context.getSharedPreferences("athletedata", Context.MODE_PRIVATE)
