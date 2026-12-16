package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Pulszonen fürs Laufen (Obergrenzen Z1–Z4 in bpm) für den Pace-Graphen beim Teilen.
 * Quelle: get_readiness_today → adjusted_zones.hr_run, die festen Zonen („static“) vor den heute angepassten.
 * Das Ergebnis wird gemerkt, damit es auch an Tagen ohne Bereitschaftswert (Uhr nachts nicht getragen) da ist.
 */
object RunZones {
    private const val KEY = "hr_run_bounds"

    fun parse(readiness: JSONObject?): List<Double>? {
        val z = readiness?.optJSONObject("adjusted_zones")?.optJSONObject("hr_run") ?: return null
        val b = (z.optJSONObject("static") ?: z.optJSONObject("adjusted")) ?: return null
        val list = (1..4).map { b.num("z${it}Max") ?: return null }
        return list.takeIf { it.zipWithNext().all { (a, c) -> c > a } && it.first() > 60 && it.last() < 230 }
    }

    /** Aus der heutigen Bereitschaft (und dann gemerkt), sonst der zuletzt gemerkte Stand. */
    fun bounds(readiness: JSONObject?, p: SharedPreferences): List<Double>? {
        parse(readiness)?.let { b -> p.edit().putString(KEY, b.joinToString(",")).apply(); return b }
        return p.getString(KEY, null)?.split(',')?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 4 }
    }

    private fun JSONObject.num(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
}
