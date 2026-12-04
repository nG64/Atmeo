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

    fun clear() { dir.listFiles()?.forEach { it.delete() } }
}

/** Speichert die MCP-Sitzung in den SharedPreferences (geteilt von App und Hintergrund-Worker). */
class PrefsSessionStore(private val prefs: SharedPreferences) : McpClient.SessionStore {
    override fun load(): Pair<String, String>? {
        val id = prefs.getString("mcp_session", null) ?: return null
        val key = prefs.getString("mcp_session_key", null) ?: return null
        return id to key
    }

    override fun save(sessionId: String?, apiKey: String?) {
        prefs.edit().putString("mcp_session", sessionId).putString("mcp_session_key", apiKey).apply()
    }
}

fun appPrefs(context: Context): SharedPreferences = context.getSharedPreferences("athletedata", Context.MODE_PRIVATE)
