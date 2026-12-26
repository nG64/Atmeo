package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONObject
import java.time.LocalDate

/**
 * Tagesverlauf von geschätzter Zielzeit und Lauf-Prognose. Wird von der Saison-Ansicht und einmal täglich
 * vom Hintergrund-Check geschrieben, damit die Kurve keine Lücken hat, wenn die Saison nicht geöffnet wird.
 */
object SeasonHistory {
    /** Laufdistanz der Prognose passend zur Laufstrecke des Zielrennens. */
    fun predictionDistance(raceName: String, raceType: String?): String? {
        val runKm = Progress.raceTargets(raceName, raceType)["run"]?.raceKm ?: return null
        return when { runKm >= 40 -> "marathon"; runKm >= 20 -> "half"; runKm >= 9 -> "10k"; else -> "5k" }
    }

    fun runKmOf(distance: String?) = when (distance) { "marathon" -> 42.2; "half" -> 21.1; "10k" -> 10.0; "5k" -> 5.0; else -> null }

    /** Zielzeit-Schätzung; für die Laufstrecke die athletedata-Prognose, wenn sie zur Distanz passt. */
    fun estimate(r: Race, d: Distances?, perf: JSONObject?, weightKg: Double?, predLow: String?, predHigh: String?, predDistance: String?): TriEstimate.Result? {
        d ?: return null
        val band = TriEstimate.parseHms(predLow)?.let { lo -> TriEstimate.parseHms(predHigh)?.let { hi -> lo to hi } }
            ?.takeIf { kotlin.math.abs(d.runKm - (runKmOf(predDistance) ?: 0.0)) < 1.0 }
        val run = band ?: RaceDistances.runFromPerf(perf, d.runKm)
        return TriEstimate.estimate(TriEstimate.Inputs(
            swimCssSecPer100 = TriEstimate.swimCss(perf), ftpWatts = TriEstimate.ftp(perf), weightKg = weightKg,
            runLowSec = run?.first, runHighSec = run?.second, swimKm = d.swimKm, bikeKm = d.bikeKm, runKm = d.runKm,
            climbM = d.climbM ?: TriEstimate.climbFor(r.name, d.bikeKm),
        ))
    }

    private fun put(p: SharedPreferences, key: String, sec: Double, day: LocalDate): List<Pair<String, Double>> {
        val hist = runCatching { JSONObject(p.getString(key, "{}")!!) }.getOrDefault(JSONObject())
        hist.put(day.toString(), sec)
        p.edit().putString(key, hist.toString()).apply()
        return hist.keys().asSequence().map { it to hist.optDouble(it) }.sortedBy { it.first }.toList()
    }

    fun rememberEstimate(p: SharedPreferences, raceDate: String, sec: Double, day: LocalDate = LocalDate.now()) = put(p, "tri_est_$raceDate", sec, day)
    fun rememberPrediction(p: SharedPreferences, distance: String, sec: Double, day: LocalDate = LocalDate.now()) = put(p, "pred_hist_$distance", sec, day)

    private const val RACES = "race_names"
    /** Rennnamen nach Tag. Vergangene bleiben, auch wenn sie später nicht mehr unter den Zielen stehen; kommende gelten nur, solange sie dort stehen. */
    fun races(p: SharedPreferences): Map<LocalDate, String> = runCatching { JSONObject(p.getString(RACES, "{}")!!) }.getOrDefault(JSONObject()).let { o ->
        o.keys().asSequence().mapNotNull { k -> runCatching { LocalDate.parse(k) }.getOrNull()?.let { d -> o.optString(k).ifBlank { null }?.let { d to it } } }.toMap() }
    fun rememberRaces(p: SharedPreferences, now: List<Race>, today: LocalDate = LocalDate.now()): Map<LocalDate, String> {
        val all = races(p).filterKeys { it < today && it >= today.minusYears(3) } + now.filter { it.name.isNotBlank() && it.name != "null" }.sortedByDescending { it.priority }.associate { it.date to it.name.trim() }
        p.edit().putString(RACES, JSONObject(all.mapKeys { it.key.toString() }).toString()).apply(); return all
    }
    fun forgetRaces(p: SharedPreferences) { p.edit().remove(RACES).apply() }

    /** Zielrennen für den Hintergrund merken (Name|Datum|Art). */
    fun saveMainRace(p: SharedPreferences, s: Season) {
        p.edit().putString("season_main", listOf(s.raceName, s.raceDate.toString(), s.raceType.orEmpty()).joinToString("|")).apply()
    }
    fun mainRace(p: SharedPreferences): Race? = p.getString("season_main", null)?.split("|")?.takeIf { it.size >= 2 }?.let {
        runCatching { Race(it[0], LocalDate.parse(it[1]), "A", it.getOrNull(2)?.ifBlank { null }) }.getOrNull()
    }
}
