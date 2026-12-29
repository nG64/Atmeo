package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs

/** Planänderungen: den offenen Plan ab heute mit dem zuletzt gesehenen Stand vergleichen. */
object PlanDiff {
    data class Item(val id: String, val date: LocalDate, val sport: String, val title: String, val minutes: Int, val status: String = "planned") {
        val closed get() = status == "completed" || status == "skipped"
    }
    data class Snapshot(val until: LocalDate, val items: List<Item>)
    enum class Kind { NEW, REMOVED, MOVED, CHANGED }
    data class Change(val kind: Kind, val before: Item?, val after: Item?) { val date get() = (after ?: before)!!.date }

    fun items(sessions: List<JSONObject>) = sessions.mapNotNull { s ->
        val d = runCatching { LocalDate.parse(s.optString("date").take(10)) }.getOrNull() ?: return@mapNotNull null
        val sport = s.optString("sport")
        if (sport.equals("Rest", true) || s.optString("status") == "moved") return@mapNotNull null
        Item(s.optString("session_id"), d, sport, s.optString("title"), s.optDouble("targetDurationMin").takeIf { !it.isNaN() }?.toInt() ?: 0, s.optString("status"))
    }

    /** Bis wohin die Antwort reicht (höchstens [today]+13, so weit fragt die App). */
    fun until(sessions: List<JSONObject>, today: LocalDate): LocalDate? = sessions
        .mapNotNull { runCatching { LocalDate.parse(it.optString("date").take(10)) }.getOrNull() }.maxOrNull()
        ?.let { minOf(it, today.plusDays(13)) }?.takeIf { !it.isBefore(today) }

    fun snapshot(sessions: List<JSONObject>, today: LocalDate): Snapshot? = until(sessions, today)?.let { u ->
        Snapshot(u, items(sessions).filter { it.date in today..u && !it.closed })
    }

    fun format(s: Snapshot): String = JSONObject().put("until", s.until.toString()).put("s", JSONArray(s.items.map {
        JSONArray(listOf(it.id, it.date.toString(), it.sport, it.title, it.minutes))
    })).toString()

    fun parse(text: String?): Snapshot? = runCatching {
        val o = JSONObject(text!!); val a = o.getJSONArray("s")
        Snapshot(LocalDate.parse(o.getString("until")), (0 until a.length()).map { i ->
            a.getJSONArray(i).let { Item(it.getString(0), LocalDate.parse(it.getString(1)), it.getString(2), it.getString(3), it.getInt(4)) }
        })
    }.getOrNull()

    /** Verglichen wird nur, was beide Stände abdecken: ab heute bis zum früheren Ende. */
    fun diff(old: Snapshot, sessions: List<JSONObject>, today: LocalDate): List<Change> {
        val end = minOf(old.until, until(sessions, today) ?: return emptyList())
        val before = old.items.filter { it.date in today..end }
        val now = items(sessions)
        val free = now.toMutableList()
        val pairs = mutableMapOf<Item, Item>()
        fun pass(match: (Item, Item) -> Boolean) = before.forEach { a ->
            if (a in pairs) return@forEach
            free.filter { match(a, it) }.minByOrNull { abs(it.date.toEpochDay() - a.date.toEpochDay()) }?.let { pairs[a] = it; free.remove(it) }
        }
        pass { a, b -> a.date == b.date && a.sport == b.sport && a.title == b.title }
        pass { a, b -> a.id.isNotBlank() && a.id == b.id && a.sport == b.sport }
        pass { a, b -> a.sport == b.sport && a.title == b.title && !b.closed && !b.date.isBefore(today) }
        pass { a, b -> a.date == b.date && a.sport == b.sport }
        val out = mutableListOf<Change>()
        before.forEach { a ->
            val b = pairs[a]
            when {
                b == null -> out += Change(Kind.REMOVED, a, null)
                b.closed -> {}
                b.date != a.date -> out += Change(Kind.MOVED, a, b)
                b.title != a.title || abs(b.minutes - a.minutes) >= 10 -> out += Change(Kind.CHANGED, a, b)
            }
        }
        // Neu ist nur, was in dem Zeitraum liegt, den der alte Stand schon kannte
        free.filter { it.date in today..end && !it.closed && old.items.none { o -> o.date == it.date && o.sport == it.sport && o.title == it.title } }
            .forEach { out += Change(Kind.NEW, null, it) }
        return out.sortedBy { it.date }
    }

    /** Geplante Minuten der Woche ab [monday], vorher und jetzt (nur Tage ab heute, die beide Stände kennen). */
    fun weekMinutes(old: Snapshot, sessions: List<JSONObject>, today: LocalDate, monday: LocalDate): Pair<Int, Int> {
        val from = maxOf(today, monday); val to = minOf(monday.plusDays(6), old.until)
        return old.items.filter { it.date in from..to }.sumOf { it.minutes } to items(sessions).filter { it.date in from..to }.sumOf { it.minutes }
    }
}
