package health.athletedata.app

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Vorbereitung im Vergleich: heute gegen denselben Abstand vor einem früheren Rennen. */
object PrepCompare {
    const val WEEKS = 40

    data class Stats(val ctl: Double?, val hours: Double?, val rideKm: Double?, val runKm: Double?, val swimKm: Double?)

    /** Vorschlag: dasselbe Rennen früher, sonst das früheste große Rennen; nur Rennen, die wirklich in den Zielen stehen. */
    fun suggest(goalName: String, others: List<Race>, today: LocalDate): LocalDate? {
        val past = others.filter { it.date < today.minusWeeks(6) }
        fun plain(s: String) = s.lowercase().filter { it.isLetter() }
        return (past.filter { plain(it.name) == plain(goalName) }.maxByOrNull { it.date } ?: past.filter { it.priority == "A" }.minByOrNull { it.date })?.date
    }

    /** Wochen bis zum Rennen (negativ) zum Tag [day]. */
    fun week(day: LocalDate, race: LocalDate) = -(ChronoUnit.DAYS.between(day, race) / 7.0).roundToInt()

    /** Der Tag damals mit gleichem Abstand zum Rennen wie [today] heute. */
    fun same(today: LocalDate, goal: LocalDate, past: LocalDate): LocalDate = past.minusDays(ChronoUnit.DAYS.between(today, goal))

    /** Fitness je Woche bis zum Rennen (höchstens bis [until]). */
    fun fitness(days: List<DayPoint>, race: LocalDate, until: LocalDate = race): List<Pair<Int, Double>> {
        val byDay = days.mapNotNull { d -> d.ctl?.let { d.date to it } }.toMap()
        return (-WEEKS..0).mapNotNull { w ->
            val d = minOf(race.plusWeeks(w.toLong()), until)
            if (race.plusWeeks(w.toLong()) > until.plusDays(3)) return@mapNotNull null
            (0L..6).firstNotNullOfOrNull { byDay[d.minusDays(it)] }?.let { w to it }
        }
    }

    private fun day(s: Progress.Session) = runCatching { LocalDate.parse(s.date.take(10)) }.getOrNull()
    private fun within(list: List<Progress.Session>, end: LocalDate, days: Long) = list.filter { val d = day(it); d != null && d > end.minusDays(days) && d <= end }

    /** Stunden je Woche, als Ersatz, wenn Fitnesswerte fehlen. Wochen vor der ersten Einheit bleiben leer. */
    fun weeklyHours(sessions: List<Progress.Session>, race: LocalDate, until: LocalDate = race): List<Pair<Int, Double>> {
        val first = sessions.mapNotNull(::day).minOrNull() ?: return emptyList()
        return (-WEEKS..0).mapNotNull { w ->
            val d = race.plusWeeks(w.toLong())
            if (d > until.plusDays(3) || d < first) null else w to within(sessions, minOf(d, until), 7).sumOf { it.minutes ?: 0.0 } / 60
        }
    }

    fun stats(days: List<DayPoint>, sessions: List<Progress.Session>, at: LocalDate): Stats {
        val ctl = days.filter { it.ctl != null && it.date <= at && it.date > at.minusDays(10) }.maxByOrNull { it.date }?.ctl
        val four = within(sessions, at, 28); val six = within(sessions, at, 42)
        fun longest(sport: String) = six.filter { AllSessions.group(it) == sport }.mapNotNull { it.km }.maxOrNull()
        return Stats(ctl, four.takeIf { it.isNotEmpty() }?.sumOf { it.minutes ?: 0.0 }?.div(240), longest("ride"), longest("run"),
            four.filter { AllSessions.group(it) == "swim" }.takeIf { it.isNotEmpty() }?.sumOf { it.km ?: 0.0 }?.div(4))
    }

    /** Wochen Vorsprung (+) oder Rückstand (−): Wann war die Fitness damals auf dem heutigen Stand? */
    fun ahead(then: List<Pair<Int, Double>>, ctl: Double, todayWeek: Int): Int? {
        if (then.size < 8 || ctl < then.first().second) return null
        return then.firstOrNull { it.second >= ctl }?.let { it.first - todayWeek }
    }

    /** Ein Satz, nur aus den Zahlen. */
    fun sentence(now: Stats, old: Stats, ahead: Int?): String? {
        val parts = mutableListOf<String>()
        val n = ahead?.let { abs(it) }
        if (ahead != null) parts += when {
            ahead > 0 -> t("Bei der Fitness bist du etwa $n ${if (n == 1) "Woche" else "Wochen"} vor deinem letzten Stand.", "Your fitness is about $n ${if (n == 1) "week" else "weeks"} ahead of last time.")
            ahead < 0 -> t("Bei der Fitness bist du etwa $n ${if (n == 1) "Woche" else "Wochen"} hinter deinem letzten Stand.", "Your fitness is about $n ${if (n == 1) "week" else "weeks"} behind last time.")
            else -> t("Bei der Fitness liegst du gleichauf mit damals.", "Your fitness is level with last time.")
        }
        fun low(a: Double?, b: Double?) = a != null && b != null && a < b * 0.9
        val gaps = listOfNotNull(
            t("Stunden", "weekly hours").takeIf { low(now.hours, old.hours) },
            t("längster Radfahrt", "longest ride").takeIf { low(now.rideKm, old.rideKm) },
            t("längstem Lauf", "longest run").takeIf { low(now.runKm, old.runKm) },
            t("Schwimmumfang", "swim volume").takeIf { low(now.swimKm, old.swimKm) })
        if (gaps.isNotEmpty()) parts += t("Weniger als damals bei: ${gaps.joinToString(", ")}.", "Less than back then: ${gaps.joinToString(", ")}.")
        return parts.joinToString(" ").ifBlank { null }
    }
}
