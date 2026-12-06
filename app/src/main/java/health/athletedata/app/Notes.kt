package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Notizen und Wehwehchen: lokal gespeichert (für den Verlauf) und auf Wunsch als Coaching-Notiz bei athletedata,
 * damit der Coach-Plan sie berücksichtigen kann.
 */
object Notes {
    enum class Kind(val emoji: String, val de: String, val en: String) {
        PAIN("🩹", "Schmerz", "Pain"), ILL("🤒", "Krank", "Ill"), TIRED("🥱", "Müde / schlapp", "Tired / flat"), OTHER("📝", "Notiz", "Note");
        val title get() = if (I18n.en) en else de
    }

    /** Körperstellen (deutsch gespeichert, damit der Verlauf beim Sprachwechsel zusammenbleibt). */
    val areas = listOf("Achillessehne" to "Achilles", "Wade" to "Calf", "Knie" to "Knee", "Schienbein" to "Shin", "Fuß" to "Foot",
        "Hüfte" to "Hip", "Oberschenkel" to "Thigh", "Rücken" to "Back", "Nacken" to "Neck", "Schulter" to "Shoulder", "Sonstiges" to "Other")
    fun areaName(a: String) = if (I18n.en) areas.firstOrNull { it.first == a }?.second ?: a else a

    /** [severity] 0 = wieder gut … 5 = stark. */
    data class Note(val id: String, val date: String, val kind: Kind, val area: String?, val severity: Int, val text: String, val synced: Boolean = false) {
        fun toJson(): JSONObject = JSONObject().put("id", id).put("date", date).put("kind", kind.name).put("area", area ?: JSONObject.NULL)
            .put("sev", severity).put("text", text).put("synced", synced)

        /** Thema für den Verlauf: Schmerz je Körperstelle, sonst die Art. */
        val topic get() = if (kind == Kind.PAIN && area != null) "PAIN:$area" else kind.name
        val label get() = if (kind == Kind.PAIN && area != null) areaName(area) else kind.title

        companion object {
            fun fromJson(o: JSONObject) = Note(o.optString("id"), o.optString("date"), runCatching { Kind.valueOf(o.optString("kind")) }.getOrDefault(Kind.OTHER),
                o.optString("area").takeIf { o.has("area") && !o.isNull("area") && it.isNotBlank() }, o.optInt("sev"), o.optString("text"), o.optBoolean("synced"))
        }
    }

    fun load(p: android.content.SharedPreferences): List<Note> = runCatching {
        JSONArray(p.getString("notes", "[]")).let { a -> (0 until a.length()).map { Note.fromJson(a.getJSONObject(it)) } }
    }.getOrDefault(emptyList()).sortedByDescending { it.date + it.id }

    fun save(p: android.content.SharedPreferences, notes: List<Note>) =
        p.edit().putString("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } }.toString()).apply()

    /** Ein Thema mit seinem Verlauf (neueste Notiz zuerst). */
    data class Issue(val topic: String, val notes: List<Note>) {
        val latest get() = notes.first()
        val since get() = notes.last().date
        /** −1 besser, 0 gleich, +1 schlechter (gegenüber der vorigen Notiz). */
        val trend get() = notes.getOrNull(1)?.let { prev -> Integer.signum(latest.severity - prev.severity) } ?: 0
        val resolved get() = latest.severity == 0
    }

    /** Offene Themen: letzte Notiz der letzten [days] Tage und noch nicht „wieder gut“ (oder erst heute gut geworden). */
    fun issues(notes: List<Note>, today: LocalDate, days: Long = 21): List<Issue> =
        notes.groupBy { it.topic }.map { (k, v) -> Issue(k, v.sortedByDescending { it.date + it.id }) }
            .filter { i -> i.latest.date >= today.minusDays(days).toString() && (!i.resolved || i.latest.date == today.toString()) }
            .filter { it.latest.kind != Kind.OTHER || it.latest.date >= today.minusDays(3).toString() }
            .sortedByDescending { it.latest.date }

    /** Text für coaching_note_create – sachlich, mit Datum, Stärke und Verlauf. */
    fun coachingArgs(n: Note, previous: Note?): JSONObject {
        val what = when (n.kind) {
            Kind.PAIN -> "Beschwerden ${n.area ?: ""}".trim()
            Kind.ILL -> "Krank"
            Kind.TIRED -> "Müde / schlapp"
            Kind.OTHER -> "Notiz"
        }
        val sev = if (n.kind == Kind.OTHER) "" else if (n.severity == 0) " – wieder gut" else " – Stärke ${n.severity}/5"
        val trend = previous?.let { p -> " (vorher ${p.severity}/5 am ${p.date})" } ?: ""
        val content = "Athlet meldet in der App atmeo am ${n.date}: $what$sev$trend." + (n.text.takeIf { it.isNotBlank() }?.let { " Eigene Worte: „$it“" } ?: "")
        return JSONObject().put("category", if (n.kind == Kind.OTHER) "trend_insight" else "concern").put("content", content)
            .put("evidence_type", "athlete_report").put("evidence_reference", n.text.ifBlank { "$what$sev" }.take(2000)).put("data_range", n.date)
    }
}
