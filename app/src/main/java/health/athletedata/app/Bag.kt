package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Die Tasche für morgen: was zu Sport und Wetter passt, dazu eigene Sachen. Alles bleibt auf dem Handy. */
object Bag {
    /** [own] = selbst hinzugefügt; [id] steht in den Einstellungen und darf sich nicht ändern. */
    data class Item(val id: String, val text: String, val own: Boolean = false)
    /** [checked] gilt für den Tag [day], ab dem nächsten ist die Tasche wieder leer. */
    data class State(val own: List<String> = emptyList(), val day: String = "", val checked: Set<String> = emptySet())

    private const val OWN = "bag_own"; private const val DONE = "bag_done"
    private val state = MutableStateFlow(State())
    val entries: StateFlow<State> = state
    private val inside = Regex("rolle|indoor|zwift|rouvy|laufband|treadmill|trainer", RegexOption.IGNORE_CASE)

    /** Liste für die Einheiten eines Tages; leer am Ruhetag. [commute] nur, wenn das Wetter zu diesem Tag gehört. */
    fun items(sessions: List<JSONObject>, commute: Weather.Commute?, own: List<String> = emptyList()): List<Item> {
        if (sessions.isEmpty()) return emptyList()
        val out = LinkedHashMap<String, Item>(); fun add(id: String, text: String) { out.getOrPut(id) { Item(id, text) } }
        var outside = false
        sessions.forEach { s ->
            val indoor = inside.containsMatchIn(s.optString("title"))
            when (WeekShareBuilder.sportKey(s.optString("sport"))) {
                "swim" -> { add("goggles", t("Schwimmbrille", "Goggles")); add("swimwear", t("Badesachen", "Swimwear")); add("cap", t("Badekappe", "Swim cap")); add("towel", t("Handtuch", "Towel")) }
                "ride" -> { add("bottle", t("Trinkflasche", "Water bottle")); add("bikeshoes", t("Radschuhe", "Bike shoes"))
                    if (indoor) add("towel", t("Handtuch", "Towel")) else { outside = true; add("helmet", t("Helm", "Helmet")); add("tube", t("Schlauch und Pumpe", "Tube and pump")) } }
                "run" -> { add("runshoes", t("Laufschuhe", "Running shoes")); if (indoor) { add("towel", t("Handtuch", "Towel")); add("bottle", t("Trinkflasche", "Water bottle")) } else outside = true }
                "strength" -> { add("gymshoes", t("Hallenschuhe", "Gym shoes")); add("towel", t("Handtuch", "Towel")); add("bottle", t("Trinkflasche", "Water bottle")) }
            }
        }
        // Der Weg zur Arbeit zählt mit: Das Pendelwetter gibt es nur, wenn man auch draußen unterwegs ist
        commute?.windows?.takeIf { it.isNotEmpty() }?.let { w ->
            if (w.any { it.rainProb >= 50 }) add("rain", t("Regenjacke", "Rain jacket"))
            if (outside && w.minOf { it.tempMin } < 5) add("gloves", t("Handschuhe", "Gloves"))
        }
        own.forEach { add(ownId(it), it) }
        return out.values.map { if (it.id.startsWith("own:")) it.copy(own = true) else it }
    }
    private fun ownId(text: String) = "own:" + text.lowercase()

    fun checked(s: State, day: LocalDate) = if (s.day == "$day") s.checked else emptySet()

    fun load(p: SharedPreferences) {
        val own = runCatching { JSONArray(p.getString(OWN, "[]")).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
        val done = runCatching { JSONObject(p.getString(DONE, "{}")!!) }.getOrDefault(JSONObject()); val ids = done.optJSONArray("ids") ?: JSONArray()
        state.value = State(own, done.optString("day"), (0 until ids.length()).map { ids.optString(it) }.toSet())
    }
    private fun save(p: SharedPreferences, s: State) {
        state.value = s
        p.edit().putString(OWN, JSONArray(s.own).toString()).putString(DONE, JSONObject().put("day", s.day).put("ids", JSONArray(s.checked.toList())).toString()).apply()
    }
    fun toggle(p: SharedPreferences, day: LocalDate, id: String) { val on = checked(state.value, day); save(p, state.value.copy(day = "$day", checked = if (id in on) on - id else on + id)) }
    fun addOwn(p: SharedPreferences, text: String) {
        val x = text.trim().take(40); val s = state.value
        if (x.isNotEmpty() && s.own.none { it.equals(x, true) }) save(p, s.copy(own = s.own + x))
    }
    fun removeOwn(p: SharedPreferences, id: String) { val s = state.value; save(p, s.copy(own = s.own.filterNot { ownId(it) == id }, checked = s.checked - id)) }
}
