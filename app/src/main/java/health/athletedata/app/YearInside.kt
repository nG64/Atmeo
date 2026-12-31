package health.athletedata.app

import java.time.LocalDate

/** Das Jahr drinnen und draußen: Radkilometer je Monat und die Orte, an denen man auf der Rolle unterwegs war. */
class YearInside(/** Radkilometer draußen, Januar bis Dezember. */ val out: List<Double>, /** Dasselbe für drinnen. */ val inside: List<Double>, /** In der Reihenfolge des ersten Besuchs. */ val places: List<Place> = emptyList()) {
    class Place(val name: String, /** Länderkürzel. */ val code: String?, val km: Double, val lat: Double, val lng: Double, /** Umriss der längsten Fahrt. */ val way: List<RouteShape.Point>)
    /** Gleich benannte Orte zusammen. */
    class Group(val name: String, val km: Double, val way: List<RouteShape.Point>)

    val outKm get() = out.sum(); val inKm get() = inside.sum()
    /** Anteil drinnen in Prozent; null, wenn es nichts gegenüberzustellen gibt. */
    val percent: Int? get() = if (inKm < 20 || outKm < 20) null else Math.round(inKm / (inKm + outKm) * 100).toInt().coerceIn(1, 99)
    val top get() = inside.indices.maxByOrNull { inside[it] } ?: 0
    val countries get() = places.mapNotNull { it.code }.distinct().size
    val groups get() = places.groupBy { it.name }.map { (n, l) -> Group(n, l.sumOf { it.km }, l.maxBy { it.way.size }.way) }.sortedByDescending { it.km }

    companion object {
        /** Fahrten in so vielen Kilometern Umkreis gelten als derselbe Ort. */
        private const val NEAR = 60.0
        fun of(s: RouteBook.State, year: Int, world: List<World.Country>, hidden: (RouteBook.Item) -> Boolean = { false }): YearInside {
            val list = s.items.filter { it.date.year == year && !hidden(it) }; val rides = list.filter { it.sport == "ride" }
            fun months(indoor: Boolean) = (1..12).map { m -> rides.filter { it.indoor == indoor && it.date.monthValue == m }.sumOf { it.km } }
            class Spot(val x: RouteBook.Item, val way: List<RouteShape.Point>) { val lat = way.map { it.lat }.average(); val lng = way.map { it.lng }.average() }
            val groups = mutableListOf<MutableList<Spot>>()
            list.filter { it.indoor }.sortedWith(compareBy<RouteBook.Item> { it.date }.thenBy { it.start ?: 0 }).forEach { x ->
                val way = s.ways[x.id]?.maxByOrNull { it.size }?.takeIf { it.size > 2 } ?: return@forEach; val p = Spot(x, way)
                (groups.firstOrNull { SameRoute.distanceKm(it[0].lat, it[0].lng, p.lat, p.lng) <= NEAR } ?: mutableListOf<Spot>().also { groups += it }) += p }
            return YearInside(months(false), months(true), groups.mapNotNull { g -> val far = g.maxBy { it.x.km }; val at = far.way[far.way.size / 2]
                World.spot(at.lat, at.lng, world)?.let { Place(it.name, it.code, g.sumOf { p -> p.x.km }, g[0].lat, g[0].lng, far.way) } })
        }
        fun month(i: Int): String = LocalDate.of(2024, i + 1, 1).format(java.time.format.DateTimeFormatter.ofPattern("LLLL", I18n.locale))
    }
}
