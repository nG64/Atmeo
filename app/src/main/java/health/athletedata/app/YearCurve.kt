package health.athletedata.app

import java.time.LocalDate

/** Aufsummierte Kilometer bzw. Stunden je Tag, Jahr gegen Jahr. */
object YearCurve {
    enum class What { ALL, RIDE, RUN, SWIM;
        val title get() = when (this) { ALL -> t("Alles", "All"); RIDE -> t("Rad", "Bike"); RUN -> t("Laufen", "Run"); SWIM -> t("Schwimmen", "Swim") }
        val unit get() = if (this == ALL) "h" else "km"
        val goal get() = when (this) { ALL -> OwnGoals.What.HOURS; RIDE -> OwnGoals.What.RIDE; RUN -> OwnGoals.What.RUN; SWIM -> OwnGoals.What.SWIM }
    }

    /** Erster Tag, der geladen sein muss. */
    fun from(today: LocalDate): LocalDate = LocalDate.of(today.year - 2, 1, 1)

    fun daily(list: List<Progress.Session>, what: What): Map<LocalDate, Double> {
        val out = HashMap<LocalDate, Double>()
        list.forEach { s ->
            val d = runCatching { LocalDate.parse(s.date.take(10)) }.getOrNull() ?: return@forEach
            val v = if (what == What.ALL) (s.minutes ?: 0.0) / 60 else if (AllSessions.group(s) == what.name.lowercase()) s.km ?: 0.0 else 0.0
            if (v > 0) out.merge(d, v, Double::plus)
        }
        return out
    }

    /** Summe vom 1. Januar des Jahres von [date] bis einschließlich [date]. */
    fun sumTo(days: Map<LocalDate, Double>, date: LocalDate) = days.entries.sumOf { (d, v) -> if (d.year == date.year && d <= date) v else 0.0 }

    /** Aufsummiert: Index 0 = 1. Januar, bis [until]. */
    fun curve(days: Map<LocalDate, Double>, until: LocalDate): DoubleArray {
        var sum = 0.0
        return DoubleArray(until.dayOfYear) { i -> sum += days[until.withDayOfYear(i + 1)] ?: 0.0; sum }
    }

    /** Derselbe Kalendertag [back] Jahre früher; aus dem 29. Februar wird der 28. */
    fun sameDay(today: LocalDate, back: Int): LocalDate = today.minusYears(back.toLong())

    fun recentPerWeek(days: Map<LocalDate, Double>, today: LocalDate) = days.entries.sumOf { (d, v) -> if (d > today.minusDays(28) && d <= today) v else 0.0 } / 4

    /** Jahresende, wenn es weitergeht wie in den letzten 28 Tagen. */
    fun projection(days: Map<LocalDate, Double>, today: LocalDate) =
        sumTo(days, today) + recentPerWeek(days, today) / 7 * (today.lengthOfYear() - today.dayOfYear)

    /** Nötig pro Woche ab morgen; null = geschafft oder kein Tag mehr übrig. */
    fun needPerWeek(total: Double, target: Double, today: LocalDate): Double? {
        val left = today.lengthOfYear() - today.dayOfYear
        return if (total >= target || left <= 0) null else (target - total) / left * 7
    }
}
