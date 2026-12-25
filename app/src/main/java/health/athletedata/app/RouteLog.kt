package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.YearMonth

/** Streckenbuch: Bestzeit und Verlauf über die Monate je Runde, dazu die Lieblingsrunden. */
object RouteLog {
    class Month(val month: YearMonth, val rides: Int, /** Schnittgeschwindigkeit; null in Monaten ohne Fahrt. */ val speed: Double?)

    /** Schnellste Einheit. Verglichen wird das Tempo, weil die Längen um bis zu zehn Prozent abweichen dürfen. */
    fun best(r: Progress.Route) = r.rides.maxBy { it.speedKmh }

    /** Vom ersten Monat (höchstens zwölf) bis heute, Lücken bleiben sichtbar. */
    fun months(r: Progress.Route, today: LocalDate): List<Month> {
        val end = YearMonth.from(today); val by = r.rides.groupBy { YearMonth.from(it.date) }; val start = maxOf(by.keys.min(), end.minusMonths(11))
        return generateSequence(start) { it.plusMonths(1) }.takeWhile { it <= end }.map { m -> by[m].orEmpty().let { l -> Month(m, l.size, if (l.isEmpty()) null else l.sumOf { it.km } / l.sumOf { it.minutes / 60 }) } }.toList()
    }

    /** Erste gegen letzte Fahrten (je bis zu drei), in km/h; null bei zu wenigen. */
    fun trend(r: Progress.Route): Double? { val n = minOf(3, r.rides.size / 2); return if (n < 2) null else r.rides.takeLast(n).map { it.speedKmh }.average() - r.rides.take(n).map { it.speedKmh }.average() }

    private const val KEY = "route_favorites"
    private val state = MutableStateFlow<Set<String>>(emptySet())
    /** Lieblingsrunden als „Länge|Name“. */
    val favorites: StateFlow<Set<String>> = state
    fun load(p: SharedPreferences) { state.value = p.getStringSet(KEY, null)?.toSet().orEmpty() }
    private fun match(k: String, r: Progress.Route) = k.substringAfter("|") == r.name && k.substringBefore("|").toDoubleOrNull()?.let { Math.abs(it - r.km) <= r.km * 0.10 } == true
    fun isFavorite(r: Progress.Route, set: Set<String> = state.value) = set.any { match(it, r) }
    fun toggle(p: SharedPreferences, r: Progress.Route) {
        state.value = if (isFavorite(r)) state.value.filterNot { match(it, r) }.toSet() else state.value + "${"%.2f".format(java.util.Locale.ROOT, r.km)}|${r.name}"
        p.edit().putStringSet(KEY, state.value).apply()
    }
    /** Lieblingsrunden zuerst, sonst nach Anzahl. */
    fun sort(l: List<Progress.Route>, set: Set<String> = state.value) = l.sortedByDescending { isFavorite(it, set) }
}
