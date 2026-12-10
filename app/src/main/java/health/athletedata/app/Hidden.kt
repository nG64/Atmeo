package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Einheiten, die nur in atmeo ausgeblendet sind (z. B. falsch erkannte Aktivitäten).
 * athletedata bietet kein Löschen an – die Einheit bleibt dort und zählt weiter in Belastung und Statistik.
 * Erkannt wird über die Aktivitäts-ID oder, wo es keine gibt, über Datum + Name.
 */
object Hidden {
    data class Entry(val id: String?, val date: String?, val name: String) {
        fun matches(id: String?, date: String?, name: String?): Boolean =
            (this.id != null && this.id == id) || (this.date != null && this.date == date && this.name == name)
    }

    private const val KEY = "hidden_activities"
    private val state = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = state

    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)) }

    fun isHidden(id: String?, date: String?, name: String?, list: List<Entry> = state.value) =
        list.any { it.matches(id, date, name) }

    fun hide(p: SharedPreferences, e: Entry) {
        if (state.value.any { it == e }) return
        save(p, state.value + e)
    }

    fun show(p: SharedPreferences, e: Entry) = save(p, state.value - e)

    private fun save(p: SharedPreferences, list: List<Entry>) {
        state.value = list
        p.edit().putString(KEY, JSONArray(list.map { JSONObject().put("id", it.id).put("date", it.date).put("name", it.name) }).toString()).apply()
    }

    internal fun parse(s: String?): List<Entry> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Entry(o.optString("id").ifBlank { null }, o.optString("date").ifBlank { null }, o.optString("name"))
        }
    }.getOrDefault(emptyList())
}
