package health.athletedata.app

import org.json.JSONObject

/** Ob die letzte Nacht schon da ist: fehlt sie, ist sie noch vorläufig oder fertig berechnet? */
object MorningData {
    /** MISSING = kommt wohl noch (Uhr nicht synchronisiert); NO_NIGHT = kommt nicht mehr (Uhr nachts nicht getragen). */
    enum class State { READY, PROVISIONAL, MISSING, NO_NIGHT }

    /** Ab dieser Stunde rechnet atmeo nicht mehr mit der Nacht. */
    const val GIVE_UP_HOUR = 14

    /**
     * athletedata sagt ausdrücklich, dass die Nacht nicht mehr kommt: Die Uhr hat heute schon Daten geschickt
     * (z. B. einen Ruhepuls, der mangels Schlaf zurückgehalten wird), aber keinen Schlaf.
     */
    fun noNight(readiness: JSONObject?): Boolean {
        if (readiness == null) return false
        if (readiness.has("withheld_resting_hr") && !readiness.isNull("withheld_resting_hr")) return true
        return readiness.s("message")?.contains("will not compute", ignoreCase = true) == true
    }

    private fun JSONObject?.s(k: String): String? = this?.optString(k)?.takeIf { it.isNotEmpty() && it != "null" }

    fun state(readiness: JSONObject?, sleep: JSONObject?, today: String, hour: Int = java.time.LocalTime.now().hour): State {
        val computed = readiness != null && readiness.s("as_of") == today && !readiness.isNull("readiness_score") && readiness.has("readiness_score")
        if (!computed) return if (noNight(readiness) || hour >= GIVE_UP_HOUR) State.NO_NIGHT else State.MISSING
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
    fun retryMinutes(s: State): Long? = when (s) { State.MISSING -> 15; State.PROVISIONAL -> 20; State.READY, State.NO_NIGHT -> null }

    /** Der Schlaf-Wert gehört nur zu heute, wenn die Nacht mit heutigem Aufwachdatum ist – sonst wäre es eine alte Nacht. */
    fun sleepOfToday(sleep: JSONObject?, today: String): JSONObject? = sleep?.takeIf { it.s("date") == null || it.s("date") == today }
}
