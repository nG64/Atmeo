package health.athletedata.app

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** Findet zu einer GPX- oder TCX-Datei die Einheit, zu der sie gehört. */
object GpxMatch {
    enum class State { /** Eingetragen. */ ADDED, /** Die Einheit hat schon eine aufgezeichnete Strecke. */ HAS, /** Mehrere passen, man wählt selbst. */ CHOOSE, /** Keine passt. */ NONE, /** Wieder entfernt. */ UNDONE, /** Keine Strecke in der Datei. */ BAD, /** Kein Platz mehr. */ FULL }
    class File(val fallback: String, val route: OwnRoute.File?) {
        val title get() = route?.name ?: fallback
        val day: LocalDate? get() = route?.start?.let { Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault()).toLocalDate() }
    }
    data class Row(val file: File, val state: State, val item: RouteBook.Item? = null, val options: List<RouteBook.Item> = emptyList())
    data class Import(val running: Boolean, val rows: List<Row> = emptyList(), val error: String? = null)
    class Hit(/** Zweifelsfrei diese Einheit. */ val sure: RouteBook.Item?, /** Sonst: die naheliegenden, höchstens [MANY]. */ val maybe: List<RouteBook.Item> = emptyList())

    const val MANY = 6
    private val noise = setOf("rouvy", "zwift", "gpx", "tcx", "km", "the", "der", "die", "das", "und", "and", "of", "route", "strecke")
    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 && it !in noise }.toSet()
    /** Alle Wörter des kürzeren Namens stehen auch im anderen. */
    internal fun alike(a: String, b: String): Boolean { val x = words(a); val y = words(b); val s = if (x.size <= y.size) x else y; val l = if (s === x) y else x
        return (s.size >= 2 || s.singleOrNull()?.let { it.length >= 6 } == true) && l.containsAll(s) }

    fun find(title: String, r: OwnRoute.File, items: List<RouteBook.Item>, zone: ZoneId = ZoneId.systemDefault(), /** Hat schon eine zugeordnete Strecke. */ taken: (RouteBook.Item) -> Boolean = { false }): Hit {
        val km = OwnRoute.length(r.points) / 1000
        fun off(i: RouteBook.Item) = abs(i.km - km) / maxOf(i.km, 0.1)
        // Aufzeichnung derselben Einheit: gleicher Beginn
        val at = r.start
        if (at != null) {
            items.filter { i -> i.start?.let { abs(it - at) <= 600 } == true && off(i) < 0.25 }.minByOrNull { abs(it.start!! - at) }?.let { return Hit(it) }
            // Manche Dateien nennen die Ortszeit als Weltzeit: Dann zählen Tag und Länge
            val day = Instant.ofEpochSecond(at).atZone(zone).toLocalDate(); val same = items.filter { it.date == day && off(it) < 0.05 }
            if (same.size == 1) return Hit(same[0]); if (same.size > 1) return Hit(null, same.sortedBy(::off).take(MANY))
        }
        // Strecke ohne passende Zeit, etwa aus einem Streckenportal: Die Einheit darf kürzer sein als die Datei
        val open = items.filter { !taken(it) && OwnRoute.fit(r.points, it.km) != null }
        val named = open.filter { alike(title, it.name) }
        if (named.size == 1) return Hit(named[0]); if (named.size > 1) return Hit(null, named.sortedByDescending { it.date }.take(MANY))
        return Hit(null, (open.filter { off(it) < 0.03 }.sortedWith(compareBy({ !it.indoor }, ::off)) + open.filter { it.indoor }.sortedByDescending { it.date }).distinctBy { it.id }.take(MANY))
    }
}
