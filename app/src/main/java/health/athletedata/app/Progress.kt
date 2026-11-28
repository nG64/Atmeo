package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Auswertungen für den Fortschritt-Tab. */
object Progress {

    private fun JSONObject?.d(k: String) =
        this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }

    private fun km(display: String?): Double? =
        display?.let { Regex("([\\d.,]+)\\s*km").find(it)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() }

    // ---------- Roth-Check ----------

    data class Discipline(
        val key: String,
        val name: String,
        val raceKm: Double,
        /** Allgemeiner Richtwert für die längste Einheit vor einer Langdistanz. */
        val longestTargetKm: Double,
        val longestKm: Double?,
        val longestDate: String?,
        val totalKm: Double?,
        val kmPerWeek: Double?,
        val hoursPerWeek: Double?,
    )

    fun roth(summary: JSONObject?): List<Discipline> {
        val totals = summary?.optJSONObject("range_totals")
        val weeks = totals?.optJSONObject("rate_span").d("weeks")?.coerceAtLeast(1.0) ?: 8.0
        val dist = totals?.optJSONObject("by_sport_distance_display")
        val hpw = totals?.optJSONObject("by_sport_hours_per_week")
        val records = summary?.optJSONObject("daily_records")?.optJSONObject("by_sport")
        fun one(key: String, sport: String, name: String, race: Double, target: Double): Discipline {
            val best = records?.optJSONObject(key)?.optJSONObject("best_day")
            val total = km(dist?.optString(sport))
            return Discipline(key, name, race, target, km(best?.optString("distance_display")), best?.optString("date"),
                total, total?.div(weeks), hpw.d(sport))
        }
        return listOf(
            one("swim", "Swim", "Schwimmen", 3.8, 3.8),
            one("ride", "Ride", "Radfahren", 180.0, 180.0),
            one("run", "Run", "Laufen", 42.2, 30.0),
        )
    }

    // ---------- Kraft (Hevy) ----------

    data class StrengthPoint(val date: LocalDate, val bestWeight: Double?, val bestReps: Int, val e1rm: Double?, val volume: Double)
    data class Exercise(val name: String, val points: List<StrengthPoint>) {
        val weighted get() = points.any { it.bestWeight != null && it.bestWeight > 0 }
        /** Kennzahl für den Verlauf: geschätztes 1RM, bei Übungen ohne Gewicht die meisten Wiederholungen. */
        fun metric(p: StrengthPoint) = if (weighted) p.e1rm else p.bestReps.toDouble()
    }

    /** Epley-Formel: geschätztes Maximalgewicht für eine Wiederholung. */
    fun e1rm(weight: Double, reps: Int) = if (reps <= 1) weight else weight * (1 + reps / 30.0)

    fun strength(workouts: JSONArray?): List<Exercise> {
        val by = mutableMapOf<String, MutableList<StrengthPoint>>()
        for (i in 0 until (workouts?.length() ?: 0)) {
            val w = workouts!!.getJSONObject(i)
            val date = runCatching { LocalDate.parse(w.optString("start_time").take(10)) }.getOrNull() ?: continue
            val ex = w.optJSONArray("exercises") ?: continue
            for (j in 0 until ex.length()) {
                val e = ex.getJSONObject(j)
                val sets = e.optJSONArray("sets") ?: continue
                val work = (0 until sets.length()).map { sets.getJSONObject(it) }.filter { it.optString("type") != "warmup" }
                if (work.isEmpty()) continue
                val weights = work.mapNotNull { it.d("weight_kg") }
                val best = work.maxByOrNull { s -> s.d("weight_kg")?.let { e1rm(it, s.optInt("reps")) } ?: s.optInt("reps").toDouble() }!!
                val bw = best.d("weight_kg")
                val point = StrengthPoint(
                    date, bw, best.optInt("reps"),
                    bw?.takeIf { it > 0 }?.let { e1rm(it, best.optInt("reps")) },
                    work.sumOf { (it.d("weight_kg") ?: 0.0) * it.optInt("reps") },
                )
                if (weights.isEmpty() && point.bestReps == 0) continue
                by.getOrPut(e.optString("title")) { mutableListOf() } += point
            }
        }
        return by.map { (n, p) -> Exercise(n, p.sortedBy { it.date }) }
            .sortedWith(compareByDescending<Exercise> { it.points.size }.thenBy { it.name })
    }

    // ---------- Strecken ----------

    data class Ride(
        val date: LocalDate, val name: String, val km: Double, val minutes: Double,
        val speedKmh: Double, val avgHr: Double?, val avgWatts: Double?, val np: Double?,
    ) {
        /** Effizienz: Watt pro Herzschlag – steigt, wenn du fitter wirst. */
        val wattsPerBeat get() = if (avgWatts != null && avgHr != null && avgHr > 0) avgWatts / avgHr else null
    }

    data class Route(val name: String, val km: Double, val rides: List<Ride>)

    private val routeTypes = setOf("CYCLING", "ROAD_BIKING", "GRAVEL_CYCLING", "MOUNTAIN_BIKING", "RUNNING", "TRAIL_RUNNING")

    /** Gruppiert Fahrten/Läufe gleichen Namens und ähnlicher Länge (±10 %) zu Strecken; nur Strecken mit ≥ 3 Einheiten. */
    fun routes(activities: JSONObject?): List<Route> {
        val arr = activities?.optJSONArray("activities") ?: JSONArray()
        val rides = (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optString("activityType") in routeTypes }
            .mapNotNull { a ->
                val d = runCatching { LocalDate.parse(a.optString("local_date")) }.getOrNull() ?: return@mapNotNull null
                val km = (a.d("distanceInMeters") ?: return@mapNotNull null) / 1000
                val min = (a.d("durationInSeconds") ?: return@mapNotNull null) / 60
                if (km < 3 || min < 5) return@mapNotNull null
                val p = a.optJSONObject("power")
                Ride(d, a.optString("activityName"), km, min, km / (min / 60), a.d("averageHeartRateInBeatsPerMinute"),
                    p.d("avg_watts"), p.d("normalized_watts"))
            }
        val groups = mutableListOf<MutableList<Ride>>()
        rides.sortedBy { it.date }.forEach { r ->
            val g = groups.firstOrNull { g -> g[0].name == r.name && Math.abs(g[0].km - r.km) / g[0].km <= 0.10 }
            if (g != null) g += r else groups += mutableListOf(r)
        }
        return groups.filter { it.size >= 3 }
            .map { g -> Route(g[0].name, g.map { it.km }.sorted()[g.size / 2], g.sortedBy { it.date }) }
            .sortedByDescending { it.rides.size }
    }
}
