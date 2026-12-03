package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** Streckenlängen eines Rennens: Triathlon (alle drei) oder eine einzelne Sportart (die anderen 0). */
data class Distances(val swimKm: Double, val bikeKm: Double, val runKm: Double, val climbM: Double? = null) {
    /** "tri", "run", "ride" oder "swim". */
    val sport: String get() = when {
        listOf(swimKm, bikeKm, runKm).count { it > 0 } >= 2 -> "tri"
        runKm > 0 -> "run"
        bikeKm > 0 -> "ride"
        else -> "swim"
    }
    val text: String get() = when (sport) {
        "tri" -> listOf(swimKm, bikeKm, runKm).joinToString(" / ") { fmt(it) } + " km"
        "run" -> t("Laufen ${fmt(runKm)} km", "Run ${fmt(runKm)} km")
        "ride" -> t("Rad ${fmt(bikeKm)} km", "Bike ${fmt(bikeKm)} km")
        else -> t("Schwimmen ${fmt(swimKm)} km", "Swim ${fmt(swimKm)} km")
    }

    companion object {
        fun fmt(v: Double) = if (abs(v - Math.round(v)) < 0.01) Math.round(v).toString()
        else String.format(I18n.locale, "%.2f", v).trimEnd('0').trimEnd(',').trimEnd('.')
    }
}

/** Distanzen der Rennen: erkannt aus Name/Notiz oder vom Nutzer gewählt (nur lokal gespeichert). */
object RaceDistances {
    /** Schnellauswahl je Sportart: Bezeichnung, Distanzen und grobe Ziel-Fitness (CTL), falls athletedata keine liefert. */
    data class Preset(val label: String, val d: Distances, val targetCtl: Int)

    val sports get() = listOf(
        "tri" to t("Triathlon", "Triathlon"), "run" to t("Laufen", "Running"),
        "ride" to t("Rad", "Cycling"), "swim" to t("Schwimmen", "Swimming"),
    )

    fun presetsFor(sport: String): List<Preset> = when (sport) {
        "run" -> listOf(
            Preset("5 km", Distances(0.0, 0.0, 5.0), 45), Preset("10 km", Distances(0.0, 0.0, 10.0), 50),
            Preset(t("Halbmarathon", "Half marathon"), Distances(0.0, 0.0, 21.1), 60), Preset("Marathon", Distances(0.0, 0.0, 42.2), 75),
        )
        "ride" -> listOf(
            Preset("60 km", Distances(0.0, 60.0, 0.0), 50), Preset("100 km", Distances(0.0, 100.0, 0.0), 60),
            Preset("160 km", Distances(0.0, 160.0, 0.0), 75), Preset("200 km", Distances(0.0, 200.0, 0.0), 85),
        )
        "swim" -> listOf(
            Preset("1,5 km".let { t(it, "1.5 km") }, Distances(1.5, 0.0, 0.0), 40), Preset("2,5 km".let { t(it, "2.5 km") }, Distances(2.5, 0.0, 0.0), 45),
            Preset("3,8 km".let { t(it, "3.8 km") }, Distances(3.8, 0.0, 0.0), 50), Preset("5 km", Distances(5.0, 0.0, 0.0), 55),
        )
        else -> listOf(
            Preset("Sprint", Distances(0.75, 20.0, 5.0), 60), Preset(t("Kurzdistanz", "Olympic"), Distances(1.5, 40.0, 10.0), 75),
            Preset(t("Mitteldistanz", "Middle distance"), Distances(1.9, 90.0, 21.1), 90), Preset(t("Langdistanz", "Long distance"), Distances(3.8, 180.0, 42.2), 105),
        )
    }

    /** Alle Triathlon-Distanzen (wie bisher). */
    val presets get() = presetsFor("tri").map { it.label to it.d }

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
        if (sw != null && bi != null && ru != null) return Distances(sw, bi, ru)
        // Einzelne Sportart (z. B. Halbmarathon)
        if (t.size == 1) t["run"]?.let { return Distances(0.0, 0.0, it.raceKm) }
        Regex("""(\d+(?:[.,]\d+)?)\s*km""").findAll(text).toList().singleOrNull()?.let { m ->
            val km = num(m.groupValues[1]) ?: return null
            val low = text.lowercase()
            return when {
                listOf("schwimm", "swim", "freiwasser", "open water", "seequerung").any { it in low } && km <= 25 -> Distances(km, 0.0, 0.0)
                listOf("radrennen", "radmarathon", "rad ", "bike", "cycl", "rtf", "gran fondo", "jedermann").any { it in low } -> Distances(0.0, km, 0.0)
                Regex("""lauf|\brun|marathon|trail""").containsMatchIn(low) && km <= 100 -> Distances(0.0, 0.0, km)
                else -> null
            }
        }
        return null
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
        if (km <= 0) return null
        val eq = perf?.optJSONObject("running")?.optJSONObject("raceEquivalents") ?: return null
        val known = listOf("5k" to 5.0, "10k" to 10.0, "half_marathon" to 21.0975, "marathon" to 42.195)
            .mapNotNull { (k, d) -> TriEstimate.parseHms(eq.optString(k).takeIf { it.isNotBlank() })?.let { d to it } }
        val (d, t) = known.minByOrNull { abs(ln(it.first / km)) } ?: return null
        val sec = t * (km / d).pow(1.06)
        return sec * 0.96 to sec * 1.04
    }
}
