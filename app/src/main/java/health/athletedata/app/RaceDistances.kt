package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** Streckenlängen eines Triathlons. */
data class Distances(val swimKm: Double, val bikeKm: Double, val runKm: Double, val climbM: Double? = null) {
    val text: String get() = listOf(swimKm, bikeKm, runKm).joinToString(" / ") { fmt(it) } + " km"

    companion object {
        fun fmt(v: Double) = if (abs(v - Math.round(v)) < 0.01) Math.round(v).toString()
        else String.format(I18n.locale, "%.2f", v).trimEnd('0').trimEnd(',').trimEnd('.')
    }
}

/** Distanzen der Rennen: erkannt aus Name/Notiz oder vom Nutzer gewählt (nur lokal gespeichert). */
object RaceDistances {
    val presets get() = listOf(
        "Sprint" to Distances(0.75, 20.0, 5.0),
        t("Kurzdistanz", "Olympic") to Distances(1.5, 40.0, 10.0),
        t("Mitteldistanz", "Middle distance") to Distances(1.9, 90.0, 21.1),
        t("Langdistanz", "Long distance") to Distances(3.8, 180.0, 42.2),
    )

    private fun num(s: String) = s.replace(',', '.').toDoubleOrNull()
    private val triple = Regex("""(\d+(?:[.,]\d+)?)\s*(?:km)?\s*/\s*(\d+(?:[.,]\d+)?)\s*(?:km)?\s*/\s*(\d+(?:[.,]\d+)?)""")

    /** Aus Name und Notiz: „0,8/40/10“ oder Begriffe wie „Olympisch“, „Mitteldistanz“, „Ironman“. */
    fun detect(name: String?, notes: String?): Distances? {
        val text = "${name.orEmpty()} ${notes.orEmpty()}"
        triple.find(text)?.let { m ->
            val (a, b, c) = m.destructured
            val s = num(a); val r = num(b); val l = num(c)
            if (s != null && r != null && l != null && s < 10 && r > s && r <= 200) return Distances(s, r, l)
        }
        val t = Progress.raceTargets(name, notes)
        val sw = t["swim"]?.raceKm; val bi = t["ride"]?.raceKm; val ru = t["run"]?.raceKm
        return if (sw != null && bi != null && ru != null) Distances(sw, bi, ru) else null
    }

    fun key(r: Race) = "race_dist_${r.name}_${r.date}"

    fun load(p: SharedPreferences, r: Race): Distances? = p.getString(key(r), null)?.split(";")?.let { v ->
        val n = v.map { it.toDoubleOrNull() }
        if (n.size >= 3 && n[0] != null && n[1] != null && n[2] != null) Distances(n[0]!!, n[1]!!, n[2]!!, n.getOrNull(3)) else null
    }

    fun save(p: SharedPreferences, r: Race, d: Distances?) {
        if (d == null) p.edit().remove(key(r)).apply()
        else p.edit().putString(key(r), listOf(d.swimKm, d.bikeKm, d.runKm, d.climbM ?: "").joinToString(";")).apply()
    }

    /**
     * Lauf-Zeit (frisch) für [km] aus den Renn-Äquivalenten von get_performance_estimates,
     * über die Riegel-Formel von der nächstgelegenen Distanz hochgerechnet. Spanne ±4 %.
     */
    fun runFromPerf(perf: JSONObject?, km: Double): Pair<Double, Double>? {
        val eq = perf?.optJSONObject("running")?.optJSONObject("raceEquivalents") ?: return null
        val known = listOf("5k" to 5.0, "10k" to 10.0, "half_marathon" to 21.0975, "marathon" to 42.195)
            .mapNotNull { (k, d) -> TriEstimate.parseHms(eq.optString(k).takeIf { it.isNotBlank() })?.let { d to it } }
        val (d, t) = known.minByOrNull { abs(ln(it.first / km)) } ?: return null
        val sec = t * (km / d).pow(1.06)
        return sec * 0.96 to sec * 1.04
    }
}
