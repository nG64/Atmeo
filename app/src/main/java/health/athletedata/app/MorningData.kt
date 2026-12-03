package health.athletedata.app

import org.json.JSONObject

/** Ob die letzte Nacht schon da ist: fehlt sie, ist sie noch vorläufig oder fertig berechnet? */
object MorningData {
    enum class State { READY, PROVISIONAL, MISSING }

    private fun JSONObject?.s(k: String): String? = this?.optString(k)?.takeIf { it.isNotEmpty() && it != "null" }

    fun state(readiness: JSONObject?, sleep: JSONObject?, today: String): State {
        val computed = readiness != null && readiness.s("as_of") == today && !readiness.isNull("readiness_score") && readiness.has("readiness_score")
        if (!computed) return State.MISSING
        val syncing = sleep?.optBoolean("still_syncing", false) == true
        val unscored = readiness.optJSONObject("adjusted_zones").s("signal_status") == "unscored"
        val sleepLate = sleep != null && sleep.s("date") != null && sleep.s("date") != today
        return if (syncing || unscored || sleepLate) State.PROVISIONAL else State.READY
    }

    /** Werte vom letzten berechneten Tag (athletedata liefert ihn, solange heute fehlt). */
    data class Previous(val date: String?, val readiness: Double?, val hrv: Double?, val restingHr: Double?)

    fun previous(readiness: JSONObject?): Previous? {
        if (readiness == null) return null
        val c = readiness.optJSONObject("context")
        fun n(o: JSONObject?, k: String) = o?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
        val p = Previous(readiness.s("as_of"), n(readiness, "readiness_score"), n(c, "hrv"), n(c, "resting_hr"))
        return p.takeIf { it.readiness != null || it.hrv != null || it.restingHr != null }
    }

    /** Nach wie vielen Minuten atmeo leise nachlädt. */
    fun retryMinutes(s: State): Long? = when (s) { State.MISSING -> 15; State.PROVISIONAL -> 20; State.READY -> null }
}
