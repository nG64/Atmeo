package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Schwimmzeiten im Bad: pro Wochentag an/aus und frei eingetragene Zeitfenster. */
object Pool {
    data class Slot(val from: LocalTime, val to: LocalTime) {
        val text get() = "${fmt(from)}–${fmt(to)}"
        val minutes get() = java.time.Duration.between(from, to).toMinutes()
    }

    /** Eintrag pro Wochentag (1 = Montag … 7 = Sonntag). */
    data class Day(val on: Boolean, val times: String) {
        val slots get() = if (on) parse(times) else emptyList()
    }

    val dayNames get() = if (I18n.en) listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        else listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
    private val shortDays = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    fun fmt(t: LocalTime) = "${t.hour}:${"%02d".format(t.minute)}"

    private val range = Regex("(\\d{1,2})(?:[:.](\\d{2}))?\\s*(?:-|–|bis)\\s*(\\d{1,2})(?:[:.](\\d{2}))?")

    /** „6:00-7:00, 18:30–20:00“ → Zeitfenster. Ungültiges wird ignoriert. */
    fun parse(text: String): List<Slot> = range.findAll(text).mapNotNull { m ->
        runCatching {
            val (h1, m1, h2, m2) = m.destructured
            val a = LocalTime.of(h1.toInt(), m1.ifEmpty { "0" }.toInt())
            val b = LocalTime.of(h2.toInt(), m2.ifEmpty { "0" }.toInt())
            if (b.isAfter(a)) Slot(a, b) else null
        }.getOrNull()
    }.sortedBy { it.from }.toList()

    /** Übernimmt die Zeiten aus dem athletedata-Profil (Thema „swim-pool-schedule“). */
    fun fromMemory(context: JSONObject?): Map<Int, Day> {
        val files = context?.optJSONObject("memory")?.optJSONArray("files") ?: return emptyMap()
        val text = (0 until files.length()).map { files.getJSONObject(it) }
            .firstOrNull { it.optString("slug").contains("pool") || it.optString("slug").contains("swim") }?.optString("content") ?: return emptyMap()
        val out = mutableMapOf<Int, Day>()
        text.lines().forEach { line ->
            val m = Regex("^\\s*-?\\s*(Mo|Di|Mi|Do|Fr|Sa|So)\\b[^:]*:\\s*(.*)$").find(line) ?: return@forEach
            val day = shortDays.indexOf(m.groupValues[1]) + 1
            // Klammern wie „(Bahnen 1-2)“ nicht als Uhrzeit lesen
            val slots = parse(m.groupValues[2].replace(Regex("\\([^)]*\\)"), ""))
            if (slots.isNotEmpty()) out[day] = Day(true, slots.joinToString(", ") { it.text })
        }
        return out
    }

    fun load(p: SharedPreferences): Map<Int, Day> {
        val o = runCatching { JSONObject(p.getString("pool_days", null) ?: return emptyMap()) }.getOrNull() ?: return emptyMap()
        return (1..7).associateWith { d -> o.optJSONObject("$d")?.let { Day(it.optBoolean("on"), it.optString("times")) } ?: Day(false, "") }
    }

    fun save(p: SharedPreferences, days: Map<Int, Day>) {
        val o = JSONObject()
        days.forEach { (d, v) -> o.put("$d", JSONObject().put("on", v.on).put("times", v.times)) }
        p.edit().putString("pool_days", o.toString()).apply()
    }

    fun slotsOn(days: Map<Int, Day>, date: LocalDate) = days[date.dayOfWeek.value]?.slots.orEmpty()

    /** Kurzer Hinweis für eine geplante Schwimmeinheit an [date]; null, wenn keine Zeiten eingetragen sind. */
    fun hint(days: Map<Int, Day>, date: LocalDate, durationMin: Double?): String? {
        if (days.values.none { it.on }) return null
        val slots = slotsOn(days, date)
        if (slots.isEmpty()) return t("Laut deinen Schwimmzeiten ist das Bad an diesem Tag zu", "According to your swim times the pool is closed that day")
        val need = (durationMin ?: 0.0) + 10 // plus Umziehen
        val fitting = slots.filter { it.minutes >= need }
        return t("Bad offen: ", "Pool open: ") + slots.joinToString(" · ") { it.text } +
            if (durationMin != null && fitting.isEmpty()) t(" – knapp für ${Math.round(durationMin)} min", " – tight for ${Math.round(durationMin)} min") else ""
    }
}
