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

    private val indoor = listOf("INDOOR", "VIRTUAL", "TREADMILL", "SPIN")
    /** Im Archiv steht bei Rolle und Laufband nur „Ride“ oder „Run“; der Name verrät es. */
    private val apps = Regex("\\b(rouvy|zwift|mywhoosh|trainerroad|bkool|fulgaz|tacx|laufband\\w*|treadmill|indoor)\\b", RegexOption.IGNORE_CASE)
    /** „ride“ oder „run“ für Einheiten, die draußen stattgefunden haben können; sonst null. */
    fun outdoor(o: JSONObject): String? {
        val s = type(o)
        if (indoor.any { it in s } || apps.containsMatchIn(name(o))) return null
        return when { "RID" in s || "CYCL" in s || "BIK" in s -> "ride"; "RUN" in s -> "run"; else -> null }
    }
}
