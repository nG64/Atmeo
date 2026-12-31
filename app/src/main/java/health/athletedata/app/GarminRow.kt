package health.athletedata.app

import org.json.JSONObject

/**
 * Eine Zeile aus garmin_get_activities. Einheiten der letzten 30 Tage kommen im Garmin-Format („activityType“, „activityName“),
 * ältere aus dem Archiv von athletedata mit anderen Namen („sport“, „activity_name“) und ohne Startpunkt.
 */
object GarminRow {
    fun name(o: JSONObject): String = o.optString("activityName").ifBlank { o.optString("activity_name") }
    fun type(o: JSONObject): String = o.optString("activityType").ifBlank { o.optString("sport") }.uppercase()
    fun id(o: JSONObject): String? = listOf("activityId", "source_activity_id", "summaryId").firstNotNullOfOrNull { k -> o.optString(k).takeIf { it.isNotBlank() && it != "null" } }

    fun isShort(o: JSONObject) = !o.has("distanceInMeters") && !o.has("durationInSeconds") && (o.has("distance") || o.has("min"))
    /** Kurzform mit den gewohnten Feldnamen. Die Startzeit steht dort nicht und bleibt leer. */
    fun full(o: JSONObject): JSONObject {
        if (!isShort(o)) return o
        fun n(k: String) = o.optDouble(k).takeIf { !it.isNaN() }
        val far = o.optString("distance"); val meters = Regex("([\\d.]+)\\s*mi").find(far)?.let { it.groupValues[1].toDoubleOrNull()?.times(1609.344) } ?: Units.km(far)?.times(1000)
        return JSONObject(o.toString()).apply {
            if (!has("activityName")) put("activityName", o.optString("name"))
            meters?.let { put("distanceInMeters", it) }; n("min")?.let { put("durationInSeconds", it * 60) }; n("ascent_m")?.let { put("totalElevationGainInMeters", it) }
            n("avg_hr")?.let { put("averageHeartRateInBeatsPerMinute", it) }; n("max_hr")?.let { put("maxHeartRateInBeatsPerMinute", it) }
            if (!has("power")) n("watts")?.let { put("power", JSONObject().put("avg_watts", it)) }
        }
    }

    private val indoor = listOf("INDOOR", "VIRTUAL", "TREADMILL", "SPIN")
    /** Im Archiv steht bei Rolle und Laufband nur „Ride“ oder „Run“; der Name verrät es. */
    private val apps = Regex("\\b(rouvy|zwift|mywhoosh|trainerroad|bkool|fulgaz|tacx|laufband\\w*|treadmill|indoor)\\b", RegexOption.IGNORE_CASE)
    /** „ride“ oder „run“ für Einheiten, die draußen stattgefunden haben können; sonst null. */
    fun outdoor(o: JSONObject): String? = if (inside(o)) null else sport(o)
    /** Rolle oder Laufband. */
    fun inside(o: JSONObject) = type(o).let { s -> indoor.any { it in s } } || apps.containsMatchIn(name(o))
    /** „ride“ oder „run“, drinnen wie draußen; sonst null. */
    fun sport(o: JSONObject): String? {
        val s = type(o)
        return when { "RID" in s || "CYCL" in s || "BIK" in s -> "ride"; "RUN" in s -> "run"; else -> null }
    }
}
