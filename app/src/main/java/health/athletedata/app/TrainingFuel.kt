package health.athletedata.app

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Verpflegung während einer langen Einheit: was eingetragen wurde gegen die Empfehlung
 * (Gramm Kohlenhydrate und Flüssigkeit pro Stunde) und ein Ziel fürs nächste Mal.
 */
object TrainingFuel {
    data class Eval(
        val minutes: Double, val carbs: Double, val waterMl: Double?,
        val items: List<String>, val targetLo: Int, val targetHi: Int,
    ) {
        val carbsPerHour get() = carbs / (minutes / 60)
        val waterPerHour get() = waterMl?.let { it / 1000 / (minutes / 60) }
        /** Nächstes Mal 10 g pro Stunde mehr, höchstens bis zur Obergrenze. */
        val next get() = min(targetHi, max(targetLo, ((carbsPerHour + 10) / 2).roundToInt() * 2))
        val onTarget get() = carbsPerHour >= targetLo
    }

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null

    /** Zielbereich wie im Verpflegungstipp des Plans. */
    fun target(sport: String, minutes: Double): Pair<Int, Int> = when {
        minutes < 120 -> 30 to 60
        sport.lowercase().contains("run") -> 50 to 70
        else -> 60 to 90
    }

    /**
     * [activity] = „activity“ aus get_activity_detail, [log] = food_log_get des Tages.
     * Zählt Einträge zwischen 15 min vor dem Start und 15 min nach dem Ende sowie Einträge mit „während“/„during“ am selben Tag.
     */
    fun eval(activity: JSONObject?, log: JSONObject?, zone: ZoneId = ZoneId.systemDefault()): Eval? {
        val a = activity ?: return null
        val sport = a.optString("sportType")
        if (sport.lowercase().let { it.contains("strength") || it.contains("swim") }) return null
        val sec = a.d("elapsedSec") ?: return null
        val minutes = sec / 60
        if (minutes < 90) return null
        val start = a.d("startTimeSec")?.toLong()
        val date = a.optString("date")
        val arr = log?.optJSONArray("entries")
        val hits = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }.filter { e ->
            if (e.optString("date") != date) return@filter false
            val during = e.optString("description").lowercase().let { "während" in it || "during" in it || "unterwegs" in it }
            val at = runCatching { Instant.parse(e.optString("loggedAt")).epochSecond }.getOrNull()
            during || (start != null && at != null && at in (start - 900)..(start + sec.toLong() + 900))
        }
        val (lo, hi) = target(sport, minutes)
        return Eval(minutes, hits.sumOf { it.d("carbsGrams") ?: 0.0 },
            hits.mapNotNull { it.d("waterMl") }.takeIf { it.isNotEmpty() }?.sum(),
            hits.map { it.optString("description") }, lo, hi)
    }

    fun dateOf(activity: JSONObject?): LocalDate? = runCatching { LocalDate.parse(activity?.optString("date")) }.getOrNull()
}
