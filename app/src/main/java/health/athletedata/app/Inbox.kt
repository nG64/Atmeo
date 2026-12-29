package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Die gezeigten Benachrichtigungen zum Nachlesen: höchstens 60, höchstens 30 Tage. */
object Inbox {
    /** Das Präfix n_last_ ist absichtlich nicht in der Sicherung. */
    const val KEY = "n_last_inbox"
    private const val MAX = 60
    private const val DAY = 24 * 3600_000L

    data class Entry(val title: String, val text: String, val channel: String, val at: Long, val open: String? = null, val read: Boolean = false) {
        /** Körper (Erholung, Schlaf, Essen) oder Training. */
        val body get() = channel == "morning" || channel == "hints" || open == "sleep" || open == "food" || open == "nutrition"
    }

    fun load(json: String?): List<Entry> = runCatching {
        JSONArray(json ?: "[]").objects().map {
            Entry(it.optString("title"), it.optString("text"), it.optString("channel"), it.optLong("at"),
                it.optString("open").takeIf { o -> o.isNotBlank() }, it.optBoolean("read"))
        }
    }.getOrDefault(emptyList())

    fun json(list: List<Entry>): String = JSONArray().apply {
        list.forEach { e -> put(JSONObject().put("title", e.title).put("text", e.text).put("channel", e.channel).put("at", e.at).put("open", e.open ?: "").put("read", e.read)) }
    }.toString()

    /** Fügt [e] vorn ein; dieselbe Meldung innerhalb einer Stunde zählt nur einmal, Altes fällt weg. */
    fun add(list: List<Entry>, e: Entry, now: Long = e.at): List<Entry> {
        val keep = list.filter { now - it.at <= 30 * DAY }
        if (keep.any { it.title == e.title && it.text == e.text && kotlin.math.abs(e.at - it.at) < 3600_000L }) return keep.take(MAX)
        return (listOf(e) + keep).sortedByDescending { it.at }.take(MAX)
    }

    fun add(p: SharedPreferences, channel: String, title: String, text: String, open: String?, now: Long = System.currentTimeMillis()) {
        p.edit().putString(KEY, json(add(load(p.getString(KEY, null)), Entry(title, text, channel, now, open)))).apply()
    }

    /** 0 = heute, 1 = gestern, 2 = diese Woche, 3 = älter. */
    fun group(at: Long, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int {
        val d = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        return when { d >= today -> 0; d == today.minusDays(1) -> 1; d >= Season.monday(today) -> 2; else -> 3 }
    }

    /** Fünf erfundene Beispiele für den Demo-Modus. */
    fun demo(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Entry> {
        fun at(days: Long, h: Int, m: Int) = today.minusDays(days).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        return listOf(
            Entry(t("Dein Plan für heute", "Your plan for today"), t("Eine Einheit steht an, zum Ansehen tippen", "One session planned, tap to view"), "reminders", at(0, 7, 0), "plan"),
            Entry(t("Guten Morgen, Alex", "Good morning, Alex"), t("Deine Bereitschaft für heute ist da", "Your readiness for today is in"), "morning", at(0, 6, 15), "sleep"),
            Entry(t("Neue Bestleistung", "New personal best"), t("Beispiel: 5 Minuten mit mehr Leistung als je zuvor", "Example: more power over 5 minutes than ever"), "highlights", at(1, 18, 40), "progress", true),
            Entry(t("Eiweiß fehlt noch", "Protein still missing"), t("Ein Quark am Abend hilft", "Some quark in the evening helps"), "reminders", at(1, 19, 30), "nutrition", true),
            Entry(t("Dein Wochenrückblick ist da", "Your weekly recap is in"), t("Stunden, Einheiten und was auffiel", "Hours, sessions and what stood out"), "highlights", at(8, 18, 0), "recap", true),
        )
    }
}
