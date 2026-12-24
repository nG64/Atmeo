package health.athletedata.app

import java.time.LocalDate
import java.time.YearMonth

/** Trainingstagebuch: jeder Monat als Kalender, jeder Tag ein Punkt – größer = mehr Training, Farbe = Sportart. */
object Diary {
    /** [parts] = Anteile der Sportarten (nach Minuten), höchstens drei, der größte zuerst. */
    data class Day(val date: LocalDate, val sessions: List<Progress.Session>, val minutes: Double, val parts: List<Pair<String, Float>>)
    data class Month(val ym: YearMonth, val days: Map<Int, Day>) {
        val count get() = days.values.sumOf { it.sessions.size }
        val minutes get() = days.values.sumOf { it.minutes }
        /** Leere Felder vor dem Ersten (Woche beginnt am Montag). */
        val lead get() = ym.atDay(1).dayOfWeek.value - 1
        val weeks get() = (lead + ym.lengthOfMonth() + 6) / 7
    }

    /** Ohne Dauer (kommt bei einzelnen Quellen vor) zählt eine Einheit als halbe Stunde, damit der Tag sichtbar bleibt. */
    private fun min(s: Progress.Session) = s.minutes?.takeIf { it > 0 } ?: 30.0

    fun day(date: LocalDate, list: List<Progress.Session>): Day {
        val total = list.sumOf { min(it) }
        val by = list.groupBy { AllSessions.group(it) }.mapValues { (_, l) -> l.sumOf { min(it) } }.entries.sortedByDescending { it.value }.take(3)
        val sum = by.sumOf { it.value }.coerceAtLeast(1.0)
        return Day(date, list, list.sumOf { it.minutes ?: 0.0 }.takeIf { it > 0 } ?: total, by.map { it.key to (it.value / sum).toFloat() })
    }

    /** Alle Monate von [oldest] bis [today], neuester zuerst; auch Monate ohne Training. */
    fun months(list: List<Progress.Session>, oldest: LocalDate?, today: LocalDate): List<Month> {
        val byDay = list.groupBy { runCatching { LocalDate.parse(it.date.take(10)) }.getOrNull() }.filterKeys { it != null && !it.isAfter(today) }
        val first = YearMonth.from(listOfNotNull(oldest, byDay.keys.filterNotNull().minOrNull()).minOrNull() ?: today)
        return generateSequence(YearMonth.from(today)) { it.minusMonths(1) }.takeWhile { !it.isBefore(first) }.map { ym ->
            Month(ym, byDay.filterKeys { YearMonth.from(it) == ym }.map { (d, l) -> d!!.dayOfMonth to day(d, l) }.toMap())
        }.toList()
    }

    /** Durchmesser 0..1 nach Minuten: die Fläche wächst mit der Dauer, gemessen an einem langen Tag ([long]). */
    fun size(minutes: Double, long: Double): Float = kotlin.math.sqrt((minutes / long.coerceAtLeast(30.0)).coerceIn(0.0, 1.0)).toFloat().coerceAtLeast(0.30f)

    /** Ein langer Trainingstag dieses Menschen: 92. Perzentil aller Trainingstage, mindestens eine Stunde. */
    fun longDay(months: List<Month>): Double {
        val v = months.flatMap { it.days.values }.map { it.minutes }.sorted()
        return if (v.isEmpty()) 60.0 else v[((v.size - 1) * 0.92).toInt()].coerceAtLeast(60.0)
    }
}
