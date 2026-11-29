package health.athletedata.app

import org.json.JSONObject
import kotlin.math.abs

/**
 * Eigene Schätzung der Zielzeit einer Triathlon-Langdistanz aus Schwimm-Schwelle, FTP und Lauf-Prognose.
 * Bewusst als Spanne mit festen, nachvollziehbaren Annahmen – keine Prognose von athletedata.
 */
object TriEstimate {

    /** Spanne in Sekunden. */
    data class Range(val low: Double, val high: Double) {
        val mid get() = (low + high) / 2
        operator fun plus(o: Range) = Range(low + o.low, high + o.high)
    }

    data class Leg(val key: String, val label: String, val time: Range, val detail: String)

    data class Result(val legs: List<Leg>, val total: Range, val assumptions: List<String>)

    data class Inputs(
        val swimCssSecPer100: Double?,
        val ftpWatts: Double?,
        val weightKg: Double?,
        val runLowSec: Double?, val runHighSec: Double?,   // Lauf-Prognose (frisch) für die Laufdistanz
        val swimKm: Double, val bikeKm: Double, val runKm: Double,
        val climbM: Double,
    )

    /** Werte aus get_performance_estimates. */
    fun swimCss(perf: JSONObject?) = perf?.optJSONObject("running")?.optDouble("storedSwimThresholdPaceSecPer100m")?.takeIf { !it.isNaN() && it > 0 }
    fun ftp(perf: JSONObject?) = perf?.optDouble("stored_ftp_watts")?.takeIf { !it.isNaN() && it > 0 }
        ?: perf?.optDouble("ftp_watts")?.takeIf { !it.isNaN() && it > 0 }

    /** Geschwindigkeit (m/s) bei Leistung [p] auf ebener Strecke: P·η = ½ρ·CdA·v³ + Crr·m·g·v. */
    fun speed(p: Double, massKg: Double, cda: Double = 0.32, crr: Double = 0.005, rho: Double = 1.2, eff: Double = 0.97): Double {
        var lo = 0.5; var hi = 25.0
        repeat(60) {
            val v = (lo + hi) / 2
            val need = 0.5 * rho * cda * v * v * v + crr * massKg * 9.81 * v
            if (need > p * eff) hi = v else lo = v
        }
        return (lo + hi) / 2
    }

    private fun bikeTime(p: Double, mass: Double, km: Double, climbM: Double): Double {
        val flat = km * 1000 / speed(p, mass)
        // Höhenmeter: Hubarbeit bei gleicher Leistung; Abfahrten holen den Großteil zurück (Erfahrungswert ~20 % Verlust)
        val climb = mass * 9.81 * climbM / (p * 0.97) * 0.2
        return flat + climb
    }

    fun estimate(i: Inputs): Result? {
        val css = i.swimCssSecPer100 ?: return null
        val ftp = i.ftpWatts ?: return null
        val runLo = i.runLowSec ?: return null
        val runHi = i.runHighSec ?: return null
        val mass = (i.weightKg ?: 75.0) + 10.0   // Fahrer + Rad
        val swimPace = Range(css + 5, css + 15)   // lange Strecke, Neo und Freiwasser gleichen sich grob aus
        val swim = Range(i.swimKm * 10 * swimPace.low, i.swimKm * 10 * swimPace.high)
        val pLow = ftp * 0.62; val pHigh = ftp * 0.70  // erste Langdistanz: eher vorsichtig fahren
        val bike = Range(bikeTime(pHigh, mass, i.bikeKm, i.climbM), bikeTime(pLow, mass, i.bikeKm, i.climbM))
        // Marathon nach 180 km Rad: deutlich langsamer als frisch, inkl. Gehen an Verpflegungsstellen
        val run = Range(runLo * 1.12, runHi * 1.25)
        val t1 = Range(5 * 60.0, 9 * 60.0); val t2 = Range(3 * 60.0, 6 * 60.0)
        fun pace(sec: Double) = "${(sec / 60).toInt()}:${"%02d".format((sec % 60).toInt())}"
        val legs = listOf(
            Leg("swim", "Schwimmen ${fmtKm(i.swimKm)}", swim, "${pace(swimPace.low)}–${pace(swimPace.high)} /100 m"),
            Leg("t1", "Wechsel 1", t1, "Zelt, Neo aus, Radschuhe"),
            Leg("ride", "Rad ${fmtKm(i.bikeKm)}", bike,
                "${Math.round(pLow)}–${Math.round(pHigh)} W · ${f1(i.bikeKm / (bike.high / 3600))}–${f1(i.bikeKm / (bike.low / 3600))} km/h"),
            Leg("t2", "Wechsel 2", t2, "Rad abgeben, Laufschuhe"),
            Leg("run", "Laufen ${fmtKm(i.runKm)}", run, "${pace(run.low / i.runKm)}–${pace(run.high / i.runKm)} /km"),
        )
        val total = legs.map { it.time }.reduce { a, b -> a + b }
        val assumptions = listOf(
            "Schwimmen: Schwellen-Pace ${pace(css)} /100 m plus 5–15 s für die lange Strecke",
            "Rad: 62–70 % der FTP (${Math.round(ftp)} W → ${Math.round(pLow)}–${Math.round(pHigh)} W), " +
                (if (i.weightKg == null) "75 kg angenommen" else "${Math.round(mass - 10)} kg") + " + 10 kg Rad, ${Math.round(i.climbM)} Höhenmeter",
            "Laufen: athletedata-Prognose (frisch) plus 12–25 % für die Ermüdung nach dem Rad",
            "Wechsel: 8–15 Minuten zusammen",
        )
        return Result(legs, total, assumptions)
    }

    private fun f1(v: Double) = String.format(java.util.Locale.GERMANY, "%.1f", v)
    private fun fmtKm(km: Double) = (if (abs(km - Math.round(km)) < 0.05) Math.round(km).toString() else f1(km)) + " km"

    fun hm(sec: Double): String {
        val m = Math.round(sec / 60).toInt()
        return "${m / 60}:${"%02d".format(m % 60)}"
    }

    /** Höhenmeter der Radstrecke bekannter Rennen (sonst flach angenommen). */
    fun climbFor(raceName: String?, bikeKm: Double) = when {
        raceName?.contains("roth", true) == true -> 1500.0
        else -> bikeKm * 5   // ca. 5 hm pro km als Mittelwert
    }

    /** Sekunden aus "3h36m12s". */
    fun parseHms(s: String?): Double? = s?.let { Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?").matchEntire(it) }?.let { m ->
        val (h, mi, se) = m.destructured
        (h.toIntOrNull() ?: 0) * 3600.0 + (mi.toIntOrNull() ?: 0) * 60 + (se.toIntOrNull() ?: 0)
    }?.takeIf { it > 0 }
}
