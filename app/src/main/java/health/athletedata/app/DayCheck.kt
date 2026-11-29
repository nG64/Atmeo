package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** Kalender-Check: Termine des Tages, freie Zeitfenster und Kollisionen mit geplanten Einheiten. */
object DayCheck {
    data class Event(val title: String, val start: LocalTime, val end: LocalTime, val plan: Boolean)
    data class Window(val from: LocalTime, val to: LocalTime) {
        val minutes get() = java.time.Duration.between(from, to).toMinutes()
        val text get() = "${Pool.fmt(from)}–${Pool.fmt(to)}"
    }

    /** Termine mit Uhrzeit an [date] (Plan-Spiegelungen von athletedata werden markiert). */
    fun events(json: JSONObject?, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Event> {
        val arr = json?.optJSONArray("items") ?: json?.optJSONArray("events") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }.mapNotNull { e ->
            if (e.optString("status") == "cancelled") return@mapNotNull null
            val s = e.optJSONObject("start")?.optString("dateTime")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val en = e.optJSONObject("end")?.optString("dateTime")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val a = runCatching { OffsetDateTime.parse(s).atZoneSameInstant(zone) }.getOrNull() ?: return@mapNotNull null
            val b = runCatching { OffsetDateTime.parse(en).atZoneSameInstant(zone) }.getOrNull() ?: return@mapNotNull null
            if (a.toLocalDate() != date) return@mapNotNull null
            Event(e.optString("summary").ifBlank { t("Termin", "Appointment") }, a.toLocalTime(),
                if (b.toLocalDate() == date) b.toLocalTime() else LocalTime.of(23, 59), e.optBoolean("planMirror"))
        }.sortedBy { it.start }
    }

    /** Freie Fenster zwischen [dayStart] und [dayEnd] ohne eigene Termine, mindestens [minMinutes] lang. */
    fun free(events: List<Event>, minMinutes: Long = 30, dayStart: LocalTime = LocalTime.of(6, 0),
             dayEnd: LocalTime = LocalTime.of(21, 30), after: LocalTime? = null): List<Window> {
        var cur = maxOf(dayStart, after ?: dayStart)
        val out = mutableListOf<Window>()
        events.filterNot { it.plan }.sortedBy { it.start }.forEach { e ->
            if (e.start.isAfter(cur)) out += Window(cur, minOf(e.start, dayEnd))
            if (e.end.isAfter(cur)) cur = e.end
        }
        if (dayEnd.isAfter(cur)) out += Window(cur, dayEnd)
        return out.filter { it.minutes >= minMinutes }
    }

    /** Schnittmenge aus freien Fenstern und Bad-Zeiten. */
    fun intersect(free: List<Window>, slots: List<Pool.Slot>, minMinutes: Long): List<Window> =
        free.flatMap { w -> slots.mapNotNull { s ->
            val a = maxOf(w.from, s.from); val b = minOf(w.to, s.to)
            if (b.isAfter(a)) Window(a, b) else null
        } }.filter { it.minutes >= minMinutes }

    /** Eigene Termine, die sich mit zeitlich eingeplanten Einheiten (Plan-Spiegelung im Kalender) überschneiden. */
    fun conflicts(events: List<Event>): List<Pair<Event, Event>> {
        val plan = events.filter { it.plan }; val own = events.filterNot { it.plan }
        return plan.flatMap { p -> own.filter { o -> o.start.isBefore(p.end) && p.start.isBefore(o.end) }.map { p to it } }
    }
}
