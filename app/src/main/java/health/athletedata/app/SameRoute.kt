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
        val min = (a.d("elapsedSec") ?: return null) / 60
        if (km < 3 || min < 5) return null
        return Ride(date, a.optString("name"), km, min, a.d("avgHr"), a.d("avgPower"), a.d("startLat"), a.d("startLng"))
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
            if (family(o.optString("activityType")) != fam) return@mapNotNull null
            val d = runCatching { LocalDate.parse(o.optString("local_date").take(10)) }.getOrNull() ?: return@mapNotNull null
            if (abs(java.time.temporal.ChronoUnit.DAYS.between(target, d)) > WINDOW_DAYS) return@mapNotNull null
            val km = (o.d("distanceInMeters") ?: return@mapNotNull null) / 1000
            val min = (o.d("durationInSeconds") ?: return@mapNotNull null) / 60
            if (km <= 0 || min <= 0 || abs(km - now.km) / now.km > DIST_TOL) return@mapNotNull null
            val r = Ride(d, o.optString("activityName"), km, min, o.d("averageHeartRateInBeatsPerMinute"),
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
