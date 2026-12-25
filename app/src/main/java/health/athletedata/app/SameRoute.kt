package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Gleiche Runde vor einem Jahr: sucht in den Garmin-Einheiten rund um „heute vor 365 Tagen“ (±30 Tage)
 * eine Einheit derselben Sportart mit ähnlicher Länge (±15 %) und Startpunkt in der Nähe (≤ 1,5 km).
 * Ältere Archiv-Einträge haben oft keine Koordinaten – dann muss stattdessen der Name passen.
 */
object SameRoute {
    data class Ride(
        val date: LocalDate, val name: String, val km: Double, val minutes: Double,
        val avgHr: Double?, val avgWatts: Double?, val lat: Double?, val lng: Double?,
    ) {
        val speedKmh get() = km / (minutes / 60)
        val paceMinKm get() = minutes / km
    }

    data class Compare(val now: Ride, val then: Ride, val run: Boolean) {
        val minutesDelta get() = now.minutes - then.minutes
        val speedDelta get() = now.speedKmh - then.speedKmh
        val hrDelta get() = if (now.avgHr != null && then.avgHr != null) now.avgHr - then.avgHr else null
        val wattsDelta get() = if (now.avgWatts != null && then.avgWatts != null) now.avgWatts - then.avgWatts else null
    }

    const val WINDOW_DAYS = 30L
    private const val MAX_KM = 1.5
    private const val DIST_TOL = 0.15

    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() && !it.isInfinite() }

    private fun family(type: String?): String? {
        val s = type?.uppercase() ?: return null
        return when {
            "RID" in s || "CYCL" in s || "BIK" in s -> "bike"
            "RUN" in s -> "run"
            else -> null
        }
    }

    /** Die aktuelle Einheit aus get_activity_detail („activity“-Objekt). */
    fun current(a: JSONObject?): Ride? {
        a ?: return null
        val date = runCatching { LocalDate.parse(a.optString("date").take(10)) }.getOrNull() ?: return null
        val km = (a.d("distanceMeters") ?: return null) / 1000
        val min = (Units.seconds(a) ?: return null) / 60
        if (km < 3 || min < 5) return null
        return Ride(date, a.optString("name"), km, min, a.d("avgHr"), a.d("avgPower"), a.d("startLat"), a.d("startLon") ?: a.d("startLng"))
    }

    /** Kandidat für „beim letzten Mal“: Kennung und Tag einer früheren Einheit auf wahrscheinlich derselben Runde. */
    data class Before(val id: String, val date: LocalDate, val seconds: Double)

    /** Frühere Einheiten derselben Sportart, Länge und (falls bekannt) mit demselben Startpunkt, neueste zuerst. [seconds] = Beginn der aktuellen Einheit. */
    fun before(activity: JSONObject?, list: JSONObject?, ownId: String?): List<Before> {
        val now = current(activity) ?: return emptyList(); val fam = family(activity?.optString("sportType")) ?: return emptyList()
        val start = activity.d("startTimeSec")
        return list?.optJSONArray("activities").objects().mapNotNull { o ->
            if (family(GarminRow.type(o)) != fam || GarminRow.outdoor(o) == null) return@mapNotNull null
            val id = GarminRow.id(o)?.takeIf { it != ownId } ?: return@mapNotNull null
            val d = runCatching { LocalDate.parse(o.optString("local_date").take(10)) }.getOrNull()?.takeIf { it <= now.date } ?: return@mapNotNull null
            val at = o.d("startTimeInSeconds") ?: 0.0; if (d == now.date && (start == null || at <= 0 || at >= start - 60)) return@mapNotNull null
            val km = (o.d("distanceInMeters") ?: return@mapNotNull null) / 1000; if (abs(km - now.km) / now.km > 0.10) return@mapNotNull null
            // Nach 30 Tagen fehlt in Garmins Archiv der Startpunkt; dann entscheidet erst die Strecke selbst
            val lat = o.d("startingLatitudeInDegree"); val lng = o.d("startingLongitudeInDegree")
            if (now.lat != null && now.lng != null && lat != null && lng != null && distanceKm(now.lat, now.lng, lat, lng) > MAX_KM) return@mapNotNull null
            Before(id, d, o.d("durationInSeconds") ?: 3600.0) to at
        }.sortedWith(compareByDescending<Pair<Before, Double>> { it.first.date }.thenByDescending { it.second }).map { it.first }
    }

    /** Führen beide Aufzeichnungen über dieselben Straßen? Mindestens 85 % jeder Strecke liegen höchstens 150 m neben der anderen. */
    fun sameWay(a: List<RouteShape.Point>, b: List<RouteShape.Point>): Boolean {
        if (a.size < 10 || b.size < 10) return false
        fun near(x: List<RouteShape.Point>, y: List<RouteShape.Point>): Double { val some = x.filterIndexed { i, _ -> i % maxOf(1, x.size / 120) == 0 }
            return some.count { p -> val k = 111_200 * cos(Math.toRadians(p.lat))
                (1 until y.size).any { i -> val ax = (y[i - 1].lng - p.lng) * k; val ay = (y[i - 1].lat - p.lat) * 111_200; val bx = (y[i].lng - p.lng) * k; val by = (y[i].lat - p.lat) * 111_200
                    val dx = bx - ax; val dy = by - ay; val l = dx * dx + dy * dy; val t = if (l > 0) (-(ax * dx + ay * dy) / l).coerceIn(0.0, 1.0) else 0.0; val ex = ax + t * dx; val ey = ay + t * dy; ex * ex + ey * ey < 150.0 * 150 } } / some.size.toDouble() }
        return near(a, b) >= 0.85 && near(b, a) >= 0.85
    }

    /** Dieselbe Runde in derselben Richtung: Der Rückweg zählt nicht als „letztes Mal“ des Hinwegs. */
    fun sameLap(a: List<RouteShape.Point>, b: List<RouteShape.Point>): Boolean {
        if (a.size < 10 || b.size < 10 || RouteShape.meters(a.first(), b.first()) > MAX_KM * 1000 || !sameWay(a, b)) return false
        fun at(x: List<RouteShape.Point>, f: Double): RouteShape.Point { val cum = DoubleArray(x.size); for (i in 1 until x.size) cum[i] = cum[i - 1] + RouteShape.meters(x[i - 1], x[i]); return x[cum.indexOfFirst { it >= cum.last() * f }.coerceAtLeast(0)] }
        val a1 = at(a, 0.25); val a3 = at(a, 0.75); val b1 = at(b, 0.25); val b3 = at(b, 0.75)
        return RouteShape.meters(a1, b1) + RouteShape.meters(a3, b3) <= RouteShape.meters(a1, b3) + RouteShape.meters(a3, b1) + 400
    }

    fun searchWindow(date: LocalDate): Pair<LocalDate, LocalDate> =
        date.minusDays(365 + WINDOW_DAYS) to date.minusDays(365 - WINDOW_DAYS)

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = (lat2 - lat1) * 111.2
        val dLng = (lng2 - lng1) * 111.2 * cos(Math.toRadians((lat1 + lat2) / 2))
        return sqrt(dLat * dLat + dLng * dLng)
    }

    /** [list] ist die Antwort von garmin_get_activities (Objekt mit „activities“ oder nacktes Array). */
    fun find(activity: JSONObject?, list: Any?): Compare? {
        val now = current(activity) ?: return null
        val fam = family(activity?.optString("sportType")) ?: return null
        val arr = when (list) {
            is JSONObject -> list.optJSONArray("activities") ?: list.optJSONArray("items")
            is org.json.JSONArray -> list
            else -> null
        } ?: return null
        val target = now.date.minusDays(365)
        val candidates = arr.objects().mapNotNull { o ->
            if (family(GarminRow.type(o)) != fam) return@mapNotNull null
            val d = runCatching { LocalDate.parse(o.optString("local_date").take(10)) }.getOrNull() ?: return@mapNotNull null
            if (abs(java.time.temporal.ChronoUnit.DAYS.between(target, d)) > WINDOW_DAYS) return@mapNotNull null
            val km = (o.d("distanceInMeters") ?: return@mapNotNull null) / 1000
            val min = (o.d("durationInSeconds") ?: return@mapNotNull null) / 60
            if (km <= 0 || min <= 0 || abs(km - now.km) / now.km > DIST_TOL) return@mapNotNull null
            val r = Ride(d, GarminRow.name(o), km, min, o.d("averageHeartRateInBeatsPerMinute"),
                o.optJSONObject("power").d("avg_watts"), o.d("startingLatitudeInDegree"), o.d("startingLongitudeInDegree"))
            val near = if (now.lat != null && now.lng != null && r.lat != null && r.lng != null)
                distanceKm(now.lat, now.lng, r.lat, r.lng).takeIf { it <= MAX_KM } ?: return@mapNotNull null
            else if (r.name.isNotBlank() && r.name.equals(now.name, ignoreCase = true)) 0.0 else return@mapNotNull null
            // Bewertung: Startpunkt-Abstand + Längenabweichung + Abstand zum Jahrestag
            r to (near + abs(km - now.km) / now.km * 5 + abs(java.time.temporal.ChronoUnit.DAYS.between(target, d)) / 30.0)
        }
        val best = candidates.minByOrNull { it.second }?.first ?: return null
        return Compare(now, best, fam == "run")
    }
}
