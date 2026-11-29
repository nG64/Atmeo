package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate

/** Geplante Einheit auf die Uhr schicken (push_workout_to_watch) – die Plan-Blöcke haben schon das passende Format. */
object WatchPush {
    private val sports = mapOf("ride" to "Ride", "virtualride" to "VirtualRide", "run" to "Run", "swim" to "Swim", "strength" to "Strength",
        "weighttraining" to "Strength", "yoga" to "Yoga", "pilates" to "Pilates", "mobility" to "Mobility")

    fun key(s: JSONObject) = "${s.optString("date")}|${s.optString("title")}"

    /** Argumente für push_workout_to_watch; null, wenn die Einheit nicht geschickt werden kann (Ruhetag, vorbei, ohne Ablauf). */
    fun args(s: JSONObject, today: LocalDate = LocalDate.now()): JSONObject? {
        val date = runCatching { LocalDate.parse(s.optString("date")) }.getOrNull() ?: return null
        if (date.isBefore(today) || s.optString("status") == "completed") return null
        val sport = sports[s.optString("sport").lowercase()] ?: return null
        val blocks = s.optJSONObject("workoutBlocks")?.takeIf { (it.optJSONArray("blocks")?.length() ?: 0) > 0 } ?: return null
        return JSONObject().put("date", date.toString()).put("sport", sport).put("title", s.optString("title").take(60))
            .put("workout_blocks", blocks)
            .apply {
                s.optString("description").takeIf { it.isNotBlank() && it != "null" }?.let { put("description", it.take(500)) }
                s.optDouble("targetLoad").takeIf { !it.isNaN() }?.let { put("target_load", it) }
                if (s.optString("title").contains("indoor", true) || s.optString("title").contains("rolle", true)) put("indoor", true)
            }
    }

    /** Meldet die Uhr bzw. Garmin, dass kein Platz mehr ist? */
    fun isFull(msg: String?) = msg != null && listOf("maximum number", "limit exceeded", "workout limit", "full", "voll").any { msg.contains(it, true) }

    /** IDs der Workouts, deren Tag vorbei ist (aus list_workouts_on_watch mit only_past). */
    fun staleIds(list: JSONObject?): List<Pair<String, String>> {
        val arr = list?.optJSONArray("workouts") ?: list?.optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optBoolean("stale", true) }
            .mapNotNull { o -> o.optString("workout_id").takeIf { it.isNotBlank() }?.let { it to o.optString("date") } }
    }
}
