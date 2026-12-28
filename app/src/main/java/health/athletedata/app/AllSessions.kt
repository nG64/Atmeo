package health.athletedata.app

import java.time.LocalDate
import java.time.YearMonth

/** „Alle Einheiten“: jede Sportart in einer Liste, nach Monaten, mit Filter, Suche und Nachladen in die Vergangenheit. */
object AllSessions {
    /** Geladene Einheiten; [oldest] = erster Tag des ältesten geladenen Abschnitts. */
    data class State(
        val list: List<Progress.Session> = emptyList(),
        val oldest: LocalDate? = null,
        val loading: Boolean = false,
        val error: String? = null,
        /** Wie viele Abschnitte (je 3 Monate) hintereinander leer waren – ab 2 ist Schluss. */
        val emptyRuns: Int = 0,
        val loadedAt: Long = 0,
    ) {
        val done get() = emptyRuns >= 2
    }

    data class Month(val ym: YearMonth, val sessions: List<Progress.Session>) {
        val minutes get() = sessions.mapNotNull { it.minutes }.sum()
    }

    val MAIN = listOf("ride", "run", "swim", "strength")

    /** Abschnitt, der an [end] endet: der Monat von [end] und die zwei davor. */
    fun chunk(end: LocalDate): Pair<LocalDate, LocalDate> = end.withDayOfMonth(1).minusMonths(2) to end

    /** Neue Einheiten eines Zeitraums einsortieren; was vorher in diesem Zeitraum lag, wird ersetzt. */
    fun merge(old: List<Progress.Session>, got: List<Progress.Session>, start: LocalDate, end: LocalDate): List<Progress.Session> {
        val s = start.toString(); val e = end.toString()
        return (old.filterNot { it.date.take(10) in s..e } + got).sortedByDescending { it.date }
    }

    fun group(s: Progress.Session) = s.sport?.lowercase()?.takeIf { it in MAIN } ?: "other"

    /** Sportarten, die vorkommen, in fester Reihenfolge. */
    fun sports(list: List<Progress.Session>): List<String> {
        val present = list.map { group(it) }.toSet()
        return (MAIN + "other").filter { it in present }
    }

    /** [sport] = "all", eine Sportart oder "other"; [query] sucht im Namen und im Namen der Sportart. */
    fun filter(list: List<Progress.Session>, sport: String, query: String, sportName: (String) -> String = { it }): List<Progress.Session> {
        val q = query.trim().lowercase()
        return list.filter { s ->
            (sport == "all" || group(s) == sport) &&
                (q.isEmpty() || s.name.lowercase().contains(q) || sportName(s.sport ?: "").lowercase().contains(q))
        }
    }

    fun months(list: List<Progress.Session>): List<Month> =
        list.groupBy { runCatching { YearMonth.from(LocalDate.parse(it.date.take(10))) }.getOrNull() }
            .filterKeys { it != null }
            .map { (ym, s) -> Month(ym!!, s.sortedByDescending { it.date }) }
            .sortedByDescending { it.ym }

    /** Die Einheiten davor und danach: (neuer, älter). Gleicher Tag und gleicher Name zählen als eine, [sport] bleibt in der Sportart. */
    fun neighbours(list: List<Progress.Session>, date: String, name: String, sport: String? = null): Pair<Progress.Session?, Progress.Session?> {
        val l = list.filter { sport == null || group(it) == sport }.distinctBy { it.date.take(10) to it.name }
        val i = l.indexOfFirst { it.date.take(10) == date.take(10) && it.name == name }
        return if (i < 0) null to null else l.getOrNull(i - 1) to l.getOrNull(i + 1)
    }

    private val monthsDe = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")
    private val monthsEn = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    fun monthLabel(ym: YearMonth, withYear: Boolean = true): String =
        (if (I18n.en) monthsEn else monthsDe)[ym.monthValue - 1] + if (withYear) " ${ym.year}" else ""

    /** "Duathlon leg 1 of 2" → "Duathlon 1/2". */
    fun legLabel(leg: String?): String? {
        if (leg.isNullOrBlank()) return null
        val m = Regex("(.+?)\\s+leg\\s+(\\d+)\\s+of\\s+(\\d+)", RegexOption.IGNORE_CASE).find(leg) ?: return leg
        return "${m.groupValues[1].trim()} ${m.groupValues[2]}/${m.groupValues[3]}"
    }
}
