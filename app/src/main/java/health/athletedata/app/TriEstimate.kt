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

    data class Result(
        val legs: List<Leg>, val total: Range, val assumptions: List<String>,
        /** Für die Verpflegung: Radleistung, FTP, Gewicht (null = angenommen) und Distanzen. */
        val bikeWatts: Range? = null, val ftp: Double? = null, val weightKg: Double? = null,
        val swimKm: Double = 0.0, val bikeKm: Double = 0.0, val runKm: Double = 0.0,
    ) {
        fun leg(key: String) = legs.firstOrNull { it.key == key }
    }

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

    /**
     * Wie [speed], dazu Steigung [grade] (0,05 = 5 %) und Gegenwind [wind] in m/s (negativ = Rückenwind).
     * Bergab rollt es ohne Tritt, schneller als [max] m/s fährt niemand.
     */
    fun ride(p: Double, massKg: Double, grade: Double = 0.0, wind: Double = 0.0, cda: Double = 0.32, crr: Double = 0.005, rho: Double = 1.2, eff: Double = 0.97, max: Double = 17.0): Double {
        var lo = 0.5; var hi = 30.0; val g = massKg * 9.81
        repeat(60) {
            val v = (lo + hi) / 2; val air = v + wind
            val need = 0.5 * rho * cda * air * kotlin.math.abs(air) * v + (crr * kotlin.math.cos(kotlin.math.atan(grade)) + kotlin.math.sin(kotlin.math.atan(grade))) * g * v
            if (need > p * eff) hi = v else lo = v
        }
        return ((lo + hi) / 2).coerceAtMost(max)
    }

    private fun bikeTime(p: Double, mass: Double, km: Double, climbM: Double): Double {
        val flat = km * 1000 / speed(p, mass)
        // Höhenmeter: Hubarbeit bei gleicher Leistung; Abfahrten holen den Großteil zurück (Erfahrungswert ~20 % Verlust)
        val climb = mass * 9.81 * climbM / (p * 0.97) * 0.2
        return flat + climb
    }

    /** Schätzung für Triathlon oder eine einzelne Sportart (Distanzen 0 = nicht dabei). */
    fun estimate(i: Inputs): Result? {
        val hasSwim = i.swimKm > 0; val hasBike = i.bikeKm > 0; val hasRun = i.runKm > 0
        if (!hasSwim && !hasBike && !hasRun) return null
        val multi = listOf(hasSwim, hasBike, hasRun).count { it } >= 2
        val css = i.swimCssSecPer100 ?: if (hasSwim) return null else 0.0
        val ftp = i.ftpWatts ?: if (hasBike) return null else 0.0
        val runLo = i.runLowSec ?: if (hasRun) return null else 0.0
        val runHi = i.runHighSec ?: if (hasRun) return null else 0.0
        val mass = (i.weightKg ?: 75.0) + 10.0   // Fahrer + Rad
        fun pace(sec: Double) = "${(sec / 60).toInt()}:${"%02d".format((sec % 60).toInt())}"
        fun pct(v: Double) = Math.round(v * 100)
        val legs = mutableListOf<Leg>()
        val assumptions = mutableListOf<String>()
        // Schwimmen: je länger, desto mehr Abstand zur Schwellen-Pace
        val (sa, sb) = when { i.swimKm <= 1.0 -> 2.0 to 10.0; i.swimKm <= 2.0 -> 4.0 to 12.0; else -> 5.0 to 15.0 }
        if (hasSwim) {
            val swimPace = Range(css + sa, css + sb)
            legs += Leg("swim", t("Schwimmen ${fmtKm(i.swimKm)}", "Swim ${fmtKm(i.swimKm)}"), Range(i.swimKm * 10 * swimPace.low, i.swimKm * 10 * swimPace.high),
                "${pace(swimPace.low)}–${pace(swimPace.high)} /100 m")
            assumptions += t("Schwimmen: Schwellen-Pace ${pace(css)} /100 m plus ${sa.toInt()}–${sb.toInt()} s", "Swim: threshold pace ${pace(css)} /100 m plus ${sa.toInt()}–${sb.toInt()} s")
        }
        val long = i.swimKm > 2.0
        val t1 = if (long) Range(5 * 60.0, 9 * 60.0) else Range(2 * 60.0, 4 * 60.0)
        val t2 = if (long) Range(3 * 60.0, 6 * 60.0) else Range(1 * 60.0, 3 * 60.0)
        if (hasSwim && hasBike) legs += Leg("t1", t("Wechsel 1", "Transition 1"), t1, if (long) t("Zelt, Neo aus, Radschuhe", "Tent, wetsuit off, bike shoes") else t("Neo aus, Helm auf", "Wetsuit off, helmet on"))
        var watts: Range? = null
        if (hasBike) {
            // Rad: Intensität nach erwarteter Fahrzeit (kurze Rennen deutlich härter)
            val rough = bikeTime(ftp * 0.75, mass, i.bikeKm, i.climbM) / 3600
            val (fa, fb) = when { rough <= 1.5 -> 0.80 to 0.88; rough <= 3.0 -> 0.72 to 0.80; rough <= 5.0 -> 0.66 to 0.74; else -> 0.62 to 0.70 }
            val pLow = ftp * fa; val pHigh = ftp * fb
            val bike = Range(bikeTime(pHigh, mass, i.bikeKm, i.climbM), bikeTime(pLow, mass, i.bikeKm, i.climbM))
            watts = Range(pLow, pHigh)
            legs += Leg("ride", t("Rad ${fmtKm(i.bikeKm)}", "Bike ${fmtKm(i.bikeKm)}"), bike,
                "${Math.round(pLow)}–${Math.round(pHigh)} W · ${f1(i.bikeKm / (bike.high / 3600))}–${f1(i.bikeKm / (bike.low / 3600))} km/h")
            assumptions += t("Rad: ${pct(fa)}–${pct(fb)} % der FTP (${Math.round(ftp)} W → ${Math.round(pLow)}–${Math.round(pHigh)} W), ", "Bike: ${pct(fa)}–${pct(fb)} % of FTP (${Math.round(ftp)} W → ${Math.round(pLow)}–${Math.round(pHigh)} W), ") +
                (if (i.weightKg == null) t("75 kg angenommen", "75 kg assumed") else "${Math.round(mass - 10)} kg") + t(" + 10 kg Rad, ${Math.round(i.climbM)} Höhenmeter", " + 10 kg bike, ${Math.round(i.climbM)} m elevation")
        }
        if (hasBike && hasRun) legs += Leg("t2", t("Wechsel 2", "Transition 2"), t2, t("Rad abstellen, Laufschuhe", "Rack the bike, running shoes"))
        if (hasRun) {
            // Laufen nach dem Rad: Ermüdungszuschlag wächst mit der Distanz; reiner Lauf ohne Zuschlag
            val (ra, rb) = if (!hasBike) 1.0 to 1.0 else when { i.runKm <= 10.5 -> 1.03 to 1.10; i.runKm <= 21.5 -> 1.06 to 1.15; else -> 1.12 to 1.25 }
            val run = Range(runLo * ra, runHi * rb)
            legs += Leg("run", t("Laufen ${fmtKm(i.runKm)}", "Run ${fmtKm(i.runKm)}"), run, "${pace(run.low / i.runKm)}–${pace(run.high / i.runKm)} /km")
            assumptions += if (hasBike) t("Laufen: Prognose für einen frischen Lauf plus ${pct(ra - 1)}–${pct(rb - 1)} % für die Ermüdung nach dem Rad", "Run: prediction for a fresh run plus ${pct(ra - 1)}–${pct(rb - 1)} % for fatigue after the bike")
            else t("Laufen: Prognose für einen frischen Lauf aus deinen Daten", "Run: prediction for a fresh run from your data")
        }
        if (multi) {
            val tl = legs.filter { it.key.startsWith("t") }
            if (tl.isNotEmpty()) assumptions += t("Wechsel: ${hm(tl.sumOf { it.time.low }).removePrefix("0:")}–${hm(tl.sumOf { it.time.high }).removePrefix("0:")} Minuten zusammen",
                "Transitions: ${hm(tl.sumOf { it.time.low }).removePrefix("0:")}–${hm(tl.sumOf { it.time.high }).removePrefix("0:")} minutes in total")
        }
        val total = legs.map { it.time }.reduce { a, b -> a + b }
        return Result(legs, total, assumptions, watts, i.ftpWatts, i.weightKg, i.swimKm, i.bikeKm, i.runKm)
    }

    private fun f1(v: Double) = String.format(I18n.locale, "%.1f", v)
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

    /** Sekunden aus "3h31m20s". */
    fun parseHms(s: String?): Double? = s?.let { Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?").matchEntire(it) }?.let { m ->
        val (h, mi, se) = m.destructured
        (h.toIntOrNull() ?: 0) * 3600.0 + (mi.toIntOrNull() ?: 0) * 60 + (se.toIntOrNull() ?: 0)
    }?.takeIf { it > 0 }
}
