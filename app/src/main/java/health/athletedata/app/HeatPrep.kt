package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Hitze-Vorbereitung vor einem warmen Rennen: in den Wochen davor Einheiten bei Wärme sammeln.
 * Gezählt werden Einheiten ab 30 min an Tagen ab 24 °C (Wetter am Wohnort), warme Indoor-Einheiten (optional)
 * und selbst eingetragene Sauna- oder Hitze-Einheiten.
 */
object HeatPrep {
    const val TARGET = 10
    const val HOT_C = 24.0

    /** Zeitfenster: 5 Wochen bis 5 Tage vor dem Rennen. */
    fun window(race: LocalDate) = race.minusDays(35) to race.minusDays(5)

    /** Lohnt sich die Vorbereitung? Rennen von Mai bis September oder erwartet warm. */
    fun relevant(race: LocalDate, expectedTempC: Double? = null) = race.monthValue in 5..9 || (expectedTempC ?: 0.0) >= 22

    data class Session(val date: String, val label: String, val reason: String)

    private val indoorWords = listOf("indoor", "rolle", "rouvy", "zwift", "trainer", "laufband", "treadmill", "mywhoosh")

    private fun minutes(d: String?): Double? {
        val p = d?.split(":")?.mapNotNull { it.toIntOrNull() } ?: return null
        return when (p.size) { 3 -> p[0] * 60 + p[1] + p[2] / 60.0; 2 -> p[0] + p[1] / 60.0; else -> null }
    }

    /** Tageshöchstwerte aus get_historical_weather (Datum → °C). */
    fun dailyMax(weather: JSONObject?): Map<String, Double> {
        val d = weather?.optJSONObject("daily") ?: return emptyMap()
        val time = d.optJSONArray("time") ?: return emptyMap()
        val mx = d.optJSONArray("temperature_2m_max") ?: return emptyMap()
        return (0 until time.length()).mapNotNull { i -> mx.optDouble(i).takeIf { !it.isNaN() }?.let { time.optString(i) to it } }.toMap()
    }

    /** Hitze-Einheiten aus analyze_pattern-Sessions, Wetter und eigenen Einträgen im Fenster [from]..[to]. */
    fun sessions(sessions: JSONObject?, maxTemp: Map<String, Double>, manual: List<Session>, from: LocalDate, to: LocalDate, indoorCounts: Boolean): List<Session> {
        val arr = sessions?.optJSONArray("sessions")
        val auto = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }.mapNotNull { s ->
            val date = s.optString("date")
            if (date < from.toString() || date > to.toString()) return@mapNotNull null
            val sport = s.optString("sport").lowercase()
            if (sport in setOf("swim", "strength", "yoga", "walk")) return@mapNotNull null
            if ((minutes(s.optString("duration")) ?: 0.0) < 30) return@mapNotNull null
            val name = s.optString("name")
            val indoor = sport == "virtualride" || indoorWords.any { name.contains(it, true) }
            when {
                indoor && indoorCounts -> Session(date, name, t("Indoor", "Indoor"))
                !indoor && (maxTemp[date] ?: 0.0) >= HOT_C -> Session(date, name, "${Math.round(maxTemp[date]!!)} °C")
                else -> null
            }
        }
        return (auto + manual.filter { it.date >= from.toString() && it.date <= to.toString() })
            .distinctBy { it.date + it.label }.sortedByDescending { it.date }
    }

    fun loadManual(p: android.content.SharedPreferences): List<Session> = runCatching {
        JSONArray(p.getString("heat_manual", "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it) }
            .map { Session(it.optString("date"), it.optString("label"), it.optString("reason")) } }
    }.getOrDefault(emptyList())

    fun saveManual(p: android.content.SharedPreferences, l: List<Session>) = p.edit().putString("heat_manual",
        JSONArray().apply { l.forEach { put(JSONObject().put("date", it.date).put("label", it.label).put("reason", it.reason)) } }.toString()).apply()
}
