package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Monatsplan: Wochenraster, Wochenstunden, Entlastungswochen und der Monat in einem Satz. */
object MonthPlan {
    const val BACK = 30L
    const val AHEAD = 120L
    data class Item(val date: LocalDate, val sport: String, val title: String, val minutes: Int?, val status: String)
    data class Day(val date: LocalDate, val inMonth: Boolean, val items: List<Item>)
    /** [minutes] null = außerhalb dessen, was der Plan abdeckt. */
    data class Week(val days: List<Day>, val minutes: Int?, val relief: Boolean)
    data class Grid(val month: YearMonth, val weeks: List<Week>) {
        val items get() = weeks.flatMap { w -> w.days.filter { it.inMonth }.flatMap { it.items } }
        val minutes get() = items.sumOf { it.minutes ?: 0 }
    }

    fun months(today: LocalDate): ClosedRange<YearMonth> = YearMonth.from(today.minusDays(BACK))..YearMonth.from(today.plusDays(AHEAD))

    /** Abfragezeitraum: ganze Wochen des Monats plus zwei davor (für den Vergleich), begrenzt auf das Fenster des Servers. */
    fun range(month: YearMonth, today: LocalDate): Pair<LocalDate, LocalDate> {
        val from = Season.monday(month.atDay(1)).minusWeeks(2); val to = Season.monday(month.atEndOfMonth()).plusDays(6)
        return maxOf(from, today.minusDays(BACK)) to minOf(to, today.plusDays(AHEAD))
    }

    fun items(sessions: List<JSONObject>) = sessions.mapNotNull { s ->
        val d = runCatching { LocalDate.parse(s.optString("date").take(10)) }.getOrNull() ?: return@mapNotNull null
        val sport = s.optString("sport")
        if (sport.equals("Rest", true) || s.optString("status") == "moved") return@mapNotNull null
        Item(d, sport.lowercase(), s.optString("title"), s.optDouble("targetDurationMin").takeIf { !it.isNaN() && it > 0 }?.toInt(), s.optString("status"))
    }

    fun grid(month: YearMonth, sessions: List<JSONObject>, today: LocalDate): Grid {
        val items = items(sessions); val byDay = items.groupBy { it.date }
        val (from, to) = range(month, today)
        val last = items.maxOfOrNull { it.date }; val first = items.minOfOrNull { it.date }
        /** Minuten einer ganz abgedeckten Woche, sonst null. */
        fun total(mo: LocalDate): Int? {
            if (first == null || mo.isBefore(from) || mo.plusDays(6).isAfter(to) || mo.isAfter(last) || mo.plusDays(6).isBefore(first)) return null
            return (0L..6).sumOf { d -> byDay[mo.plusDays(d)].orEmpty().sumOf { it.minutes ?: 0 } }
        }
        val start = Season.monday(month.atDay(1))
        val weeks = generateSequence(start) { it.plusWeeks(1) }.takeWhile { !it.isAfter(month.atEndOfMonth()) }.map { mo ->
            val days = (0L..6).map { mo.plusDays(it).let { d -> Day(d, YearMonth.from(d) == month, byDay[d].orEmpty()) } }
            // Unvollständige Wochen zeigen, was da ist, werden aber nicht beurteilt
            val full = total(mo)
            val some = days.flatMap { it.items }.takeIf { it.isNotEmpty() }?.sumOf { it.minutes ?: 0 }
            val a = total(mo.minusWeeks(1)); val b = total(mo.minusWeeks(2))
            val relief = full != null && a != null && b != null && a > 0 && b > 0 && full <= (a + b) / 2.0 * 0.75 &&
                // die letzte Woche des Plans kann noch unfertig sein
                last != null && !mo.plusDays(6).isAfter(last)
            Week(days, full ?: some, relief)
        }.toList()
        return Grid(month, weeks)
    }

    fun hours(min: Int): String {
        val h = Math.round(min / 30.0) / 2.0
        return "${I18n.decimal(h.toString().removeSuffix(".0"))} h"
    }

    /** Ein bis drei Sätze, nur aus dem, was im Raster steht. */
    fun sentence(g: Grid): String? {
        val items = g.items.filter { it.status != "skipped" }
        if (items.isEmpty()) return null
        val long = items.filter { it.minutes != null }.maxByOrNull { it.minutes!! }
        val relief = g.weeks.filter { it.relief }.map { it.days.first().date }
        return buildList {
            add(t("${items.size} Einheiten in diesem Monat.", "${items.size} sessions this month."))
            relief.firstOrNull()?.let { add(t("Ab dem ${it.dayOfMonth}.${it.monthValue}. folgt eine Entlastungswoche.", "A recovery week starts on ${it.dayOfMonth}/${it.monthValue}.")) }
            long?.let { add(t("Die längste Einheit ist „${it.title}“ am ${it.date.dayOfMonth}. mit ${minutesToHmText(it.minutes!!)}.", "The longest session is “${it.title}” on day ${it.date.dayOfMonth} at ${minutesToHmText(it.minutes!!)}.")) }
        }.joinToString(" ")
    }

    private fun minutesToHmText(m: Int) = if (m < 60) "$m min" else "%d:%02d h".format(m / 60, m % 60)
}
