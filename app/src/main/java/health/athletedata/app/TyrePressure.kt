package health.athletedata.app

import org.json.JSONObject
import kotlin.math.pow
import kotlin.math.roundToInt

/** Reifendruck als Startwert: gängige Näherung nach Radlast und Reifenbreite. */
object TyrePressure {
    enum class Surface { SMOOTH, NORMAL, ROUGH }
    data class Setup(val riderKg: Double? = null, val bikeKg: Double = 8.0, val widthMm: Int = 28, val tubeless: Boolean = true, val surface: Surface = Surface.NORMAL, val wet: Boolean = false)
    data class Result(val front: Double, val rear: Double)

    private fun wheel(loadKg: Double, s: Setup): Double {
        var p = 50.5 * loadKg.pow(0.7) / s.widthMm.coerceIn(23, 50).toDouble().pow(1.5)
        if (!s.tubeless) p *= 1.06
        p *= when (s.surface) { Surface.SMOOTH -> 1.04; Surface.NORMAL -> 1.0; Surface.ROUGH -> 0.92 }
        if (s.wet) p *= 0.93
        return (p.coerceIn(1.5, 8.0) * 10).roundToInt() / 10.0
    }

    /** null ohne Fahrergewicht. */
    fun of(s: Setup): Result? {
        val system = (s.riderKg ?: return null) + s.bikeKg
        return Result(front = wheel(system * 0.45, s), rear = wheel(system * 0.55, s))
    }

    fun toJson(s: Setup): String = JSONObject().put("rider", s.riderKg ?: JSONObject.NULL).put("bike", s.bikeKg).put("width", s.widthMm)
        .put("tubeless", s.tubeless).put("surface", s.surface.name).put("wet", s.wet).toString()

    fun parse(text: String?): Setup {
        val o = runCatching { JSONObject(text ?: "{}") }.getOrDefault(JSONObject()); val d = Setup()
        return Setup(o.optDouble("rider").takeIf { !it.isNaN() && it in 30.0..200.0 }, o.optDouble("bike", d.bikeKg).coerceIn(5.0, 30.0),
            o.optInt("width", d.widthMm).coerceIn(23, 50), o.optBoolean("tubeless", d.tubeless),
            Surface.entries.firstOrNull { it.name == o.optString("surface") } ?: d.surface, o.optBoolean("wet", false))
    }

    /** Regnet es in den nächsten 24 Stunden wahrscheinlich (≥ 50 %)? [now] als „2026-05-01T09:00“. */
    fun rainSoon(forecast: JSONObject?, now: java.time.LocalDateTime): Boolean {
        val h = forecast?.optJSONObject("hourly") ?: return false
        val times = h.optJSONArray("time") ?: return false; val prob = h.optJSONArray("precipitation_probability") ?: return false
        return (0 until times.length()).any { i ->
            val t = runCatching { java.time.LocalDateTime.parse(times.optString(i)) }.getOrNull()
            t != null && !t.isBefore(now.withMinute(0).withSecond(0).withNano(0)) && t.isBefore(now.plusHours(24)) && prob.optDouble(i, 0.0) >= 50
        }
    }
}
