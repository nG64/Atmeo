package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** Kalender-Check: Termine des Tages, freie Zeitfenster und Kollisionen mit geplanten Einheiten. */
object DayCheck {
    data class Event(val title: String, val start: LocalTime, val end: LocalTime, /** Einheit aus dem Plan: von athletedata gespiegelt oder von atmeo eingetragen. */ val plan: Boolean, val id: String? = null)
    data class Window(val from: LocalTime, val to: LocalTime) {
        val minutes get() = java.time.Duration.between(from, to).toMinutes()
        val text get() = "${Pool.fmt(from)}–${Pool.fmt(to)}"
    }

    /**
     * Termine mit Uhrzeit an [date] (Plan-Spiegelungen von athletedata werden markiert). Versteht beide Formate von
     * google_calendar_get_events: Termine als Objekte (start/end/summary) und die kompakte Textform
     * („2026-12-07 08:00+01:00-08:10+01:00 Titel (10 min) calendar[0] id:… flags[0]“). Unlesbare Einträge werden übersprungen.
     */
    fun events(json: JSONObject?, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Event> {
        // Mehrere Google-Konten: jedes hat seine eigene Antwort
        json?.optJSONArray("accounts")?.let { a -> return a.objects().flatMap { events(it.optJSONObject("result"), date, zone) }.sortedBy { it.start } }
        val arr = json?.optJSONArray("items") ?: json?.optJSONArray("events") ?: return emptyList()
        val flags = json?.optJSONArray("flags")
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                when (val e = arr.opt(i)) {
                    is JSONObject -> fromObject(e, date, zone)
                    is String -> fromLine(e, flags, date, zone)
                    else -> null
                }
            }.getOrNull()
        }.sortedBy { it.start }
    }

    private fun fromObject(e: JSONObject, date: LocalDate, zone: ZoneId): Event? {
        if (e.optString("status") == "cancelled") return null
        val s = e.optJSONObject("start")?.optString("dateTime")?.takeIf { it.isNotBlank() } ?: return null
        val en = e.optJSONObject("end")?.optString("dateTime")?.takeIf { it.isNotBlank() } ?: return null
        return make(e.optString("summary"), OffsetDateTime.parse(s), OffsetDateTime.parse(en), e.optBoolean("planMirror"), date, zone, e.optString("id"))
    }

    private val line = Regex("""^(\d{4}-\d{2}-\d{2}) (\d{2}:\d{2})([+-]\d{2}:\d{2}|Z)-(?:(\d{4}-\d{2}-\d{2}) )?(\d{2}:\d{2})([+-]\d{2}:\d{2}|Z) (.*)$""")
    private val tail = Regex("""(?:\s+(?:calendar\[\d+]|id:\S+|flags\[\d+]))+\s*$""")
    private val duration = Regex("""\s+\(\d+\s*(?:min|h)[^)]*\)\s*$""")

    private fun fromLine(text: String, flags: org.json.JSONArray?, date: LocalDate, zone: ZoneId): Event? {
        val m = line.find(text.trim()) ?: return null   // ganztägige Termine haben keine Uhrzeit
        val (d1, t1, o1, d2, t2, o2, rest) = m.destructured
        val a = OffsetDateTime.parse("${d1}T$t1:00${o1}")
        val b = OffsetDateTime.parse("${d2.ifBlank { d1 }}T$t2:00${o2}")
        if (Regex("""(?i)\bstatus=cancelled\b""").containsMatchIn(rest)) return null
        val plan = Regex("""flags\[(\d+)]""").findAll(rest).any { f -> flags?.optString(f.groupValues[1].toInt()).orEmpty().contains("planMirror=true") }
        val title = rest.replace(tail, "").replace(duration, "").trim()
        return make(title, a, b, plan, date, zone, Regex("""\sid:(\S+)""").findAll(rest).lastOrNull()?.groupValues?.get(1))
    }

    private fun make(title: String, s: OffsetDateTime, e: OffsetDateTime, plan: Boolean, date: LocalDate, zone: ZoneId, id: String? = null): Event? {
        val a = s.atZoneSameInstant(zone); val b = e.atZoneSameInstant(zone)
        if (a.toLocalDate() != date) return null
        return Event(title.ifBlank { t("Termin", "Appointment") }, a.toLocalTime(), if (b.toLocalDate() == date) b.toLocalTime() else LocalTime.of(23, 59), plan || CalendarPlan.mine(id, title, a.toLocalDateTime()), id?.takeIf { it.isNotBlank() })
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
