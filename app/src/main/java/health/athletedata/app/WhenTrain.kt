package health.athletedata.app

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Wann trainiert wird: Wochentag × 2-Stunden-Block. */
object WhenTrain {
    /** [times] = Startzeiten in der Zeitzone des Handys, [rows] = alle Einheiten der Antwort. */
    class Data(val times: List<ZonedDateTime>, val rows: Int)
    /** [cells][Wochentag 0 = Montag][Spalte]; [hours] = Beginn jeder Spalte. */
    class Grid(val cells: List<IntArray>, val hours: List<Int>) {
        val max = cells.maxOfOrNull { r -> r.maxOrNull() ?: 0 } ?: 0
        /** (Wochentag, Stunde) des stärksten Felds. */
        val top: Pair<Int, Int>? get() = if (max < 3) null else cells.indices.flatMap { d -> hours.indices.map { d to it } }.first { cells[it.first][it.second] == max }.let { it.first to hours[it.second] }
    }

    fun read(answers: List<JSONObject>, zone: ZoneId): Data {
        val rows = answers.flatMap { it.optJSONArray("activities").objects() }.distinctBy { GarminRow.id(it) ?: it.toString() }
        val times = rows.mapNotNull { o -> o.optLong("startTimeInSeconds").takeIf { it > 0 }?.let { Instant.ofEpochSecond(it).atZone(zone) } }
        return Data(times, rows.size)
    }

    /** Blöcke beginnen zu ungeraden Stunden (5–7, 7–9 …); 0 Uhr zählt zum Block ab 23 Uhr. */
    fun block(hour: Int) = (hour + 23) % 24 / 2 * 2 + 1

    fun grid(times: List<ZonedDateTime>): Grid {
        val used = times.map { block(it.hour) }
        val first = minOf(used.minOrNull() ?: 5, 5); val last = maxOf(used.maxOrNull() ?: 21, 21)
        val hours = (first..last step 2).toList()
        val cells = List(7) { IntArray(hours.size) }
        times.forEach { cells[it.dayOfWeek.value - 1][(block(it.hour) - first) / 2]++ }
        return Grid(cells, hours)
    }

    fun title(g: Grid): String {
        val (d, h) = g.top ?: return t("Deine Trainingszeiten", "Your training times")
        val day = java.time.DayOfWeek.of(d + 1).getDisplayName(java.time.format.TextStyle.FULL, I18n.locale)
        return t("Am liebsten ${day.lowercase()}s zwischen $h und ${(h + 2) % 24}\u00a0Uhr", "Mostly ${day}s between $h:00 and ${(h + 2) % 24}:00")
    }
}
