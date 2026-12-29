package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/** Gemerkte Einheiten: Stern, Schlagworte und eigene Notiz – bleibt nur auf dem Handy. */
object Starred {
    const val MAX_TAGS = 20
    const val TAG_LEN = 24
    const val NOTE_LEN = 500

    data class Mark(val date: String, val name: String, val star: Boolean = false, val tags: List<String> = emptyList(), val note: String = "",
                    val sport: String = "", val km: Double? = null, val minutes: Double? = null) {
        val key get() = "$date|$name"
        /** Ohne Stern, Schlagwort und Notiz gibt es nichts zu merken. */
        val blank get() = !star && tags.isEmpty() && note.isBlank()
    }

    fun load(json: String?): Map<String, Mark> = runCatching {
        val o = JSONObject(json ?: "{}")
        o.keys().asSequence().mapNotNull { key ->
            val v = o.optJSONObject(key) ?: return@mapNotNull null
            fun num(k: String) = v.optDouble(k).takeIf { !it.isNaN() }
            key to Mark(key.substringBefore("|"), key.substringAfter("|", ""), v.optBoolean("star"), v.optJSONArray("tags").strings(), v.optString("note"),
                v.optString("sport"), num("km"), num("min"))
        }.filter { !it.second.blank }.toMap()
    }.getOrDefault(emptyMap())

    fun save(marks: Map<String, Mark>): String = JSONObject().apply {
        marks.values.forEach { m ->
            put(m.key, JSONObject().put("star", m.star).put("tags", JSONArray(m.tags)).put("note", m.note).put("sport", m.sport)
                .apply { m.km?.let { put("km", it) }; m.minutes?.let { put("min", it) } })
        }
    }.toString()

    fun put(marks: Map<String, Mark>, m: Mark): Map<String, Mark> = if (m.blank) marks - m.key else marks + (m.key to m)

    fun addTag(m: Mark, tag: String): Mark {
        val v = tag.trim().take(TAG_LEN).trim()
        return if (v.isEmpty() || m.tags.size >= MAX_TAGS || m.tags.any { it.equals(v, true) }) m else m.copy(tags = m.tags + v)
    }

    fun note(m: Mark, text: String) = m.copy(note = text.trim().take(NOTE_LEN))

    /** Alle benutzten Schlagworte, häufigste zuerst. */
    fun tags(marks: Collection<Mark>): List<String> = marks.flatMap { it.tags }.groupingBy { it }.eachCount()
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }

    /** Vorschläge: die drei festen und schon benutzte, ohne die bereits gesetzten. */
    fun suggestions(m: Mark, marks: Collection<Mark>): List<String> =
        (listOf(t("Lieblingsrunde", "Favourite loop"), t("Mit Freunden", "With friends"), t("Rennen", "Race")) + tags(marks))
            .distinct().filter { s -> m.tags.none { it.equals(s, true) } }.take(8)

    /** Filter der Seite: "" = alle, "★" = mit Stern, sonst Schlagwort; neueste zuerst. */
    fun filter(marks: Collection<Mark>, filter: String): List<Mark> =
        marks.filter { filter.isEmpty() || if (filter == "★") it.star else filter in it.tags }.sortedByDescending { it.date }
}
