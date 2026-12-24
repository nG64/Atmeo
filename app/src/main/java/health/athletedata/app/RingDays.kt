package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** Vergangene Tage im Tagesring: Die Startzeiten jeder Einheit werden je Tag einmal geholt und behalten. */
object RingDays {
    /** Eine Einheit mit Beginn; [id] und [name] braucht es, um ausgeblendete Einheiten wegzulassen. */
    data class Item(val id: String, val name: String, val sport: String, val from: Int, val minutes: Int)

    fun key(date: LocalDate) = "ring_$date"

    /** [day] = get_activity_detail des Tages, [details] = Einzelheiten der weiteren Einheiten nach Kennung. */
    fun items(day: JSONObject?, details: Map<String, JSONObject>, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Item> {
        val main = day?.optJSONObject("activity"); val names = HashMap<Pair<Int, String>, String>()
        (listOfNotNull(main) + details.values.mapNotNull { it.optJSONObject("activity") }).forEach { a ->
            val sec = a.optDouble("startTimeSec"); if (!sec.isNaN()) { val at = java.time.Instant.ofEpochSecond(sec.toLong()).atZone(zone); names[at.hour * 60 + at.minute to a.optString("name")] = a.optString("sourceActivityId") } }
        return DayRing.done(day, details, date, zone = zone).map { Item(names[it.from to it.title].orEmpty(), it.title, it.sport.orEmpty(), it.from, it.minutes) }
    }

    fun toJson(items: List<Item>): JSONObject = JSONObject().put("items", JSONArray(items.map {
        JSONObject().put("id", it.id).put("name", it.name).put("sport", it.sport).put("from", it.from).put("min", it.minutes) }))

    fun parse(o: JSONObject?): List<Item>? = o?.optJSONArray("items")?.objects()?.mapNotNull { x ->
        val from = x.optInt("from", -1); val min = x.optInt("min", 0)
        if (from !in 0 until DayRing.DAY || min !in 1..DayRing.DAY) null else Item(x.optString("id"), x.optString("name"), x.optString("sport"), from, min)
    }

    /** Ein gemerkter Tag gilt für immer, wenn er lange genug vorbei war; vorher kann noch eine Einheit nachkommen (alle 3 Stunden neu). */
    fun fresh(date: LocalDate, savedAt: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        savedAt >= date.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli() || now - savedAt < 3 * 3_600_000L

    fun day(date: LocalDate, items: List<Item>, night: JSONObject?, hidden: (Item) -> Boolean = { false }): DayRing.Day =
        DayRing.Day(date, DayRing.sleep(night), items.filterNot(hidden).map { DayRing.Arc(it.from, it.minutes, DayRing.Kind.DONE, it.sport, it.name) },
            asleep = night?.optDouble("asleep_min")?.takeIf { !it.isNaN() && it > 0 })
}
