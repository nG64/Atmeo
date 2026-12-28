package health.athletedata.app

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** Wetter während einer Einheit und was es ungefähr ausgemacht hat. */
object SessionWeather {
    data class At(val temp: Double, val feels: Double, /** km/h in 10 m Höhe. */ val wind: Double, val rain: Double, val humidity: Double?, val code: Int?)

    /** Stunden, die die Einheit berührt, aus get_historical_weather (mit Stundenwerten). */
    fun of(json: JSONObject?, startSec: Long, durSec: Double): At? {
        val h = json?.optJSONObject("hourly") ?: return null; val times = h.optJSONArray("time") ?: return null
        val zone = runCatching { ZoneId.of(json.optString("timezone")) }.getOrDefault(ZoneId.systemDefault())
        val a = Instant.ofEpochSecond(startSec).atZone(zone).toLocalDateTime(); val b = a.plusSeconds(durSec.toLong())
        val idx = (0 until times.length()).filter { i -> val t = runCatching { java.time.LocalDateTime.parse(times.optString(i)) }.getOrNull(); t != null && t.isAfter(a.minusMinutes(60)) && t.isBefore(b.plusMinutes(1)) }.ifEmpty { return null }
        fun v(k: String) = h.optJSONArray(k)?.let { x -> idx.mapNotNull { i -> x.optDouble(i).takeIf { !it.isNaN() && !x.isNull(i) } } }.orEmpty()
        val temp = v("temperature_2m").ifEmpty { return null }.average()
        return At(temp, v("apparent_temperature").ifEmpty { listOf(temp) }.average(), v("wind_speed_10m").ifEmpty { listOf(0.0) }.average(), v("precipitation").sum(), v("relative_humidity_2m").takeIf { it.isNotEmpty() }?.average(), v("weather_code").maxOrNull()?.roundToInt())
    }

    /** Luftdichte in kg/m³ auf Meereshöhe. */
    private fun rho(temp: Double) = 1.225 * 288.15 / (273.15 + temp)

    /** Zeit in Minuten, die Wind und kalte Luft auf dem Rad gekostet haben (negativ = geschenkt), gegenüber windstill bei 20 °C. */
    fun bikeCost(w: At, watts: Double, mass: Double, km: Double, head: Double?, tail: Double?): Double {
        // Am Boden weht es schwächer als in 10 m Höhe, und Hecken und Häuser schirmen ab
        val v = w.wind / 3.6 * 0.5; val h = head ?: 0.35; val t = tail ?: 0.35; val c = (1 - h - t).coerceAtLeast(0.0)
        fun speed(wind: Double, r: Double) = TriEstimate.ride(watts, mass, 0.0, wind, rho = r)
        val r = rho(w.temp); val pace = h / speed(v * 0.8, r) + t / speed(-v * 0.8, r) + c / speed(v * 0.15, r)
        return (pace - 1 / speed(0.0, rho(20.0))) * km * 1000 / 60
    }

    /** Laufen: über 15 °C gefühlt wird es bei gleicher Anstrengung langsamer; Sekunden je km. */
    fun runCost(w: At, pace: Double): Double = pace * 0.004 * (w.feels - 15).coerceIn(0.0, 20.0)

    /** Ein Satz zur Einheit; null = dazu lässt sich nichts sagen (z. B. Schwimmen). */
    fun line(w: At, sport: String, km: Double?, sec: Double?, watts: Double?, mass: Double, head: Double?, tail: Double?): String? {
        if (km == null || sec == null || km < 1 || sec < 300) return null
        val wet = if (w.rain >= 1) t(" Dazu war es nass.", " It was wet as well.") else ""
        if (sport == "run") { val s = runCost(w, sec / km).roundToInt()
            return if (s >= 4) t("Bei gefühlten ${w.feels.roundToInt()} °C sind etwa $s Sekunden pro Kilometer mehr normal.", "At ${w.feels.roundToInt()} °C feels-like, about $s seconds per kilometre slower is normal.") + wet
                else if (w.wind >= 28) t("Viel Wind: Gegen ihn kostet dasselbe Tempo spürbar mehr Kraft.", "Very windy: running into it, the same pace takes noticeably more effort.") + wet
                else t("Das Wetter hat dich kaum gebremst.", "The weather hardly slowed you down.") + wet }
        if (sport != "ride" || watts == null || watts < 60) return null
        val m = bikeCost(w, watts, mass, km, head, tail); val cold = w.temp < 8; val windy = w.wind >= 12
        val why = when { windy && cold -> t("Wind und kalte Luft", "Wind and cold air"); windy -> t("Der Wind", "The wind"); cold -> t("Die kalte Luft", "The cold air"); else -> t("Das Wetter", "The weather") }; val both = windy && cold
        return if (abs(m) < maxOf(1.0, sec / 60 * 0.015)) t("Das Wetter hat dich kaum gebremst.", "The weather hardly slowed you down.") + wet
            else if (m > 0) t("$why ${if (both) "haben" else "hat"} dich etwa ${m.roundToInt()} min gekostet, bei gleicher Leistung.", "$why cost you about ${m.roundToInt()} min at the same power.") + wet
            else t("$why ${if (both) "haben" else "hat"} dir etwa ${(-m).roundToInt()} min geschenkt.", "$why saved you about ${(-m).roundToInt()} min.") + wet
    }

    /** Wetterlage in einem Wort (WMO-Schlüssel). */
    fun sky(code: Int?): String? = when (code) { null -> null; 0, 1 -> t("sonnig", "sunny"); 2 -> t("wolkig", "partly cloudy"); 3 -> t("bedeckt", "overcast"); 45, 48 -> t("neblig", "foggy"); in 51..67, in 80..82 -> t("Regen", "rain"); in 71..77, 85, 86 -> t("Schnee", "snow"); in 95..99 -> t("Gewitter", "thunderstorm"); else -> null }
}
