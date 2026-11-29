package health.athletedata.app

import org.json.JSONObject

/** Verteilung von Schwimmen, Rad und Laufen (Stunden) im Vergleich zu üblichen Richtwerten für die Renndistanz. */
object SportSplit {
    data class Share(val key: String, val hours: Double, val pct: Double, val low: Int, val high: Int) {
        val status get() = when { pct < low - 2 -> -1; pct > high + 5 -> 1; else -> 0 }
    }

    data class Result(val shares: List<Share>, val totalHours: Double, val profile: String, val hint: String?)

    /** Richtwerte (Anteil der Trainingszeit in %) je nach Distanz des Hauptrennens. */
    private fun bands(longRace: Boolean) = if (longRace) mapOf("swim" to (15 to 20), "ride" to (50 to 58), "run" to (25 to 30))
        else mapOf("swim" to (20 to 25), "ride" to (40 to 50), "run" to (30 to 35))

    private val keys = mapOf("Swim" to "swim", "Ride" to "ride", "VirtualRide" to "ride", "Run" to "run")

    fun of(summary: JSONObject?, raceName: String? = null, raceType: String? = null): Result? {
        val by = summary?.optJSONObject("range_totals")?.optJSONObject("by_sport") ?: return null
        val hours = mutableMapOf("swim" to 0.0, "ride" to 0.0, "run" to 0.0)
        by.keys().forEach { k -> keys[k]?.let { hours[it] = hours[it]!! + by.optDouble(k, 0.0) } }
        val total = hours.values.sum().takeIf { it >= 1.0 } ?: return null
        val bike = Progress.raceTargets(raceName, raceType)["ride"]?.raceKm
        val long = bike == null || bike >= 85        // ohne Zielrennen: Langdistanz-Richtwerte
        val b = bands(long)
        val shares = listOf("swim", "ride", "run").map { k -> Share(k, hours[k]!!, hours[k]!! / total * 100, b[k]!!.first, b[k]!!.second) }
        val name = mapOf("swim" to t("Schwimmen", "Swimming"), "ride" to t("Rad", "Cycling"), "run" to t("Laufen", "Running"))
        val low = shares.filter { it.status < 0 }.minByOrNull { it.pct - it.low }
        val hint = low?.let { s ->
            t("${name[s.key]} kommt zu kurz: ${Math.round(s.pct)} % statt ${s.low}–${s.high} %.", "${name[s.key]} is falling short: ${Math.round(s.pct)} % instead of ${s.low}–${s.high} %.")
        }
        return Result(shares, total, if (long) t("Mittel-/Langdistanz", "Middle/long distance") else t("Sprint/Kurzdistanz", "Sprint/Olympic"), hint)
    }
}
