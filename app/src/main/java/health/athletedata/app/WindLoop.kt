package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos

/** Wind auf der eigenen Runde: wo er von vorn, hinten oder der Seite kommt. */
object WindLoop {
    enum class Kind { HEAD, TAIL, SIDE }
    /** [from]: woher der Wind weht (Grad), [kmh] in 10 m Höhe. */
    data class Wind(val from: Double, val kmh: Double, val gust: Double?)
    private class Edge(val m: Double, /** 1 = genau von vorn, −1 = genau von hinten. */ val head: Double)

    const val CALM = 10.0

    fun current(forecast: JSONObject?): Wind? {
        val c = forecast?.optJSONObject("current") ?: return null
        val from = c.optDouble("wind_direction_10m"); val v = c.optDouble("wind_speed_10m")
        if (from.isNaN() || v.isNaN() || v < 0) return null
        return Wind((from % 360 + 360) % 360, v, c.optDouble("wind_gusts_10m").takeIf { !it.isNaN() })
    }

    /** Kompassrichtung in Grad von a nach b. */
    fun bearing(a: RouteShape.Point, b: RouteShape.Point): Double {
        val x = (b.lng - a.lng) * cos(a.lat * PI / 180); val y = b.lat - a.lat
        return (atan2(x, y) * 180 / PI + 360) % 360
    }

    private fun edges(p: List<RouteShape.Point>, from: Double) = (1 until p.size).map {
        Edge(RouteShape.meters(p[it - 1], p[it]), cos((bearing(p[it - 1], p[it]) - from) * PI / 180))
    }

    private fun kind(head: Double) = if (head > 0.5) Kind.HEAD else if (head < -0.5) Kind.TAIL else Kind.SIDE

    /** Je Teilstück in Punktfolge; für die Gegenrichtung die Liste der Punkte umdrehen. */
    fun kinds(p: List<RouteShape.Point>, from: Double) = edges(p, from).map { kind(it.head) }

    fun closed(p: List<RouteShape.Point>): Boolean {
        if (p.size < 4) return false
        val len = Segments.cum(p).last()
        return RouteShape.meters(p.first(), p.last()) <= maxOf(300.0, len * 0.05)
    }

    /** Anteil (nach Strecke) einer Windart im Abschnitt [a]..[b] der Runde (0..1). */
    fun share(p: List<RouteShape.Point>, from: Double, k: Kind, a: Double = 0.0, b: Double = 1.0): Double {
        val e = edges(p, from); val total = e.sumOf { it.m }; if (total <= 0) return 0.0
        var done = 0.0; var hit = 0.0; var all = 0.0
        for (x in e) {
            val part = (minOf(done + x.m, b * total) - maxOf(done, a * total)).coerceAtLeast(0.0); done += x.m
            all += part; if (kind(x.head) == k) hit += part
        }
        return if (all <= 0) 0.0 else hit / all
    }

    /** Rückenwind abzüglich Gegenwind im letzten Drittel. */
    fun homeTail(p: List<RouteShape.Point>, from: Double) = share(p, from, Kind.TAIL, 2.0 / 3) - share(p, from, Kind.HEAD, 2.0 / 3)

    /** 1 = wie aufgezeichnet, -1 = andersherum, 0 = macht kaum einen Unterschied. */
    fun better(p: List<RouteShape.Point>, from: Double): Int {
        val d = homeTail(p, from) - homeTail(p.reversed(), from)
        return if (abs(d) < 0.1) 0 else if (d > 0) 1 else -1
    }

    /** Gegen den Uhrzeigersinn (auf der Karte „links herum“); null, wenn die Form das nicht hergibt (Acht, hin und zurück). */
    fun leftward(p: List<RouteShape.Point>): Boolean? {
        if (p.size < 4) return null
        val k = cos(p[0].lat * PI / 180)
        val xy = p.map { (it.lng - p[0].lng) * k * 111_195 to (it.lat - p[0].lat) * 111_195 }
        var area = 0.0; for (i in xy.indices) { val a = xy[i]; val b = xy[(i + 1) % xy.size]; area += a.first * b.second - b.first * a.second }
        val len = Segments.cum(p).last()
        // Fläche im Verhältnis zum Kreis gleichen Umfangs
        return if (len <= 0 || abs(area / 2) < len * len / (4 * PI) * 0.15) null else area > 0
    }

    /** Geschätzte Fahrzeit in Sekunden auf flacher Strecke; am Rad kommen rund 60 % des Windes in 10 m Höhe an. */
    fun seconds(p: List<RouteShape.Point>, watts: Double, massKg: Double, windKmh: Double, from: Double): Double =
        edges(p, from).sumOf { it.m / TriEstimate.ride(watts, massKg, wind = windKmh / 3.6 * 0.6 * it.head) }

    /** Ruhigste zwei Stunden (6–21 Uhr) innerhalb der nächsten 12: Beginn und mittlere Windstärke. */
    fun calmest(forecast: JSONObject?, now: LocalDateTime): Pair<LocalDateTime, Double>? {
        val h = forecast?.optJSONObject("hourly") ?: return null
        val times = h.optJSONArray("time") ?: return null; val wind = h.optJSONArray("wind_speed_10m") ?: return null
        val rows = (0 until times.length()).mapNotNull { i ->
            val t = runCatching { LocalDateTime.parse(times.optString(i)) }.getOrNull() ?: return@mapNotNull null
            val v = wind.optDouble(i).takeIf { !it.isNaN() } ?: return@mapNotNull null
            if (t.isBefore(now) || t.isAfter(now.plusHours(12))) null else t to v
        }
        return rows.zipWithNext().filter { (a, b) -> b.first == a.first.plusHours(1) && a.first.hour in 6..19 }
            .map { (a, b) -> a.first to (a.second + b.second) / 2 }.minByOrNull { it.second }
    }

    fun compass(deg: Double): String {
        val de = listOf("Norden", "Nordosten", "Osten", "Südosten", "Süden", "Südwesten", "Westen", "Nordwesten")
        val en = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")
        val i = (((deg % 360 + 360) % 360 + 22.5) / 45).toInt() % 8
        return t(de[i], en[i])
    }
}
