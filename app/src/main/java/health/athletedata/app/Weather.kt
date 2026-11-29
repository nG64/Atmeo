package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/** Pendel-Wetter und Frühwarnung – reine Auswertung, damit testbar. */
object Weather {

    /** Wohnort aus dem Coach-Gedächtnis ("City: …" bzw. "Coordinates: lat, lon"). */
    data class Place(val city: String?, val lat: Double?, val lon: Double?)

    fun place(context: JSONObject?): Place? {
        val files = context?.optJSONObject("memory")?.optJSONArray("files") ?: return null
        val text = (0 until files.length()).map { files.getJSONObject(it) }
            .firstOrNull { it.optString("slug") == "location" }?.optString("content") ?: return null
        val city = Regex("City:\\s*([^\\n]+)").find(text)?.groupValues?.get(1)?.trim()
        val c = Regex("Coordinates:\\s*(-?[\\d.]+)\\s*,\\s*(-?[\\d.]+)").find(text)
        if (city == null && c == null) return null
        return Place(city, c?.groupValues?.get(1)?.toDoubleOrNull(), c?.groupValues?.get(2)?.toDoubleOrNull())
    }

    data class Window(
        val label: String, val tempMin: Double, val tempMax: Double, val feelsMin: Double,
        val rainProb: Int, val rainMm: Double, val windMax: Double, val gustMax: Double,
    )

    data class Commute(
        val date: String, val windows: List<Window>, val hints: List<String>, val location: String?,
        val sunrise: String? = null, val sunset: String? = null,
    ) {
        /** Kleidungstipp je Fenster ("Morgens" → "Winterjacke, …"). */
        val clothing: List<Pair<String, String>> get() = windows.map { it.label to clothing(it) }
        /** Hinweis aufs Licht, wenn ein Pendelfenster im Dunkeln liegt. */
        val lightHint: String? get() {
            val rise = sunrise?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
            val set = sunset?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
            val parts = mutableListOf<String>()
            if (rise != null && rise.isAfter(java.time.LocalTime.of(6, 30)) && windows.any { it.label == "Morgens" }) parts += "morgens bis ${Pool.fmt(rise)}"
            if (set != null && set.isBefore(java.time.LocalTime.of(19, 0)) && windows.any { it.label == "Nachmittags" }) parts += "ab ${Pool.fmt(set)}"
            return if (parts.isEmpty()) null else "🔦 Licht nicht vergessen – dunkel " + parts.joinToString(" und ")
        }
    }

    /** Was man bei diesem Wetter auf dem Rad anzieht (nach gefühlter Temperatur, Regen und Wind). */
    fun clothing(w: Window): String {
        val f = w.feelsMin
        val base = when {
            f <= -3 -> "Winterjacke, Thermohose, dicke Handschuhe, Überschuhe, Mütze & Buff"
            f <= 2 -> "Winterjacke, lange Hose, dicke Handschuhe, Überschuhe, Mütze"
            f <= 7 -> "Thermojacke, lange Hose, Handschuhe, Überschuhe"
            f <= 12 -> "Langarm + Weste, Knielinge, dünne Handschuhe"
            f <= 17 -> "Kurzarm + Armlinge, Weste dabei"
            else -> "Kurz-kurz"
        }
        val extra = listOfNotNull(
            if (w.rainProb >= 50 || w.rainMm >= 0.5) "Regenjacke" else null,
            if (w.gustMax >= 40 && f > 7) "Windweste" else null,
        )
        return (listOf(base) + extra).joinToString(", ")
    }

    private fun arr(o: JSONObject?, k: String): List<Double> {
        val a = o?.optJSONArray(k) ?: JSONArray()
        return (0 until a.length()).map { a.optDouble(it) }
    }

    /** Fasst die Vorhersage für [date] in Morgen- und Nachmittags-Fenster zusammen. */
    fun commute(forecast: JSONObject?, date: String): Commute? {
        val h = forecast?.optJSONObject("hourly") ?: return null
        val times = h.optJSONArray("time") ?: return null
        val temp = arr(h, "temperature_2m"); val feels = arr(h, "apparent_temperature")
        val prob = arr(h, "precipitation_probability"); val mm = arr(h, "precipitation")
        val wind = arr(h, "wind_speed_10m"); val gust = arr(h, "wind_gusts_10m")
        fun window(label: String, from: Int, to: Int): Window? {
            val idx = (0 until times.length()).filter {
                val t = times.optString(it)
                t.startsWith(date) && t.substring(11, 13).toIntOrNull()?.let { hr -> hr in from until to } == true
            }
            if (idx.isEmpty()) return null
            fun List<Double>.at() = idx.mapNotNull { getOrNull(it)?.takeIf { v -> !v.isNaN() } }
            val t = temp.at(); if (t.isEmpty()) return null
            return Window(label, t.min(), t.max(), feels.at().minOrNull() ?: t.min(),
                (prob.at().maxOrNull() ?: 0.0).toInt(), mm.at().sum(), wind.at().maxOrNull() ?: 0.0, gust.at().maxOrNull() ?: 0.0)
        }
        val ws = listOfNotNull(window("Morgens", 5, 9), window("Nachmittags", 15, 19))
        if (ws.isEmpty()) return null
        val hints = mutableListOf<String>()
        if (ws.any { it.tempMin <= 1 }) hints += "Glätte möglich – vorsichtig in Kurven"
        if (ws.any { it.rainProb >= 50 }) hints += "Regenjacke einpacken"
        if (ws.any { it.gustMax >= 40 }) hints += "Kräftige Böen"
        val daily = forecast.optJSONObject("daily")
        val di = daily?.optJSONArray("time")?.let { t -> (0 until t.length()).firstOrNull { t.optString(it) == date } }
        fun dailyTime(k: String) = di?.let { daily.optJSONArray(k)?.optString(it) }?.takeIf { it.length >= 16 }?.substring(11, 16)
        return Commute(date, ws, hints, forecast.optString("location").takeIf { it.isNotBlank() }?.substringBefore(","),
            dailyTime("sunrise"), dailyTime("sunset"))
    }

    // ---------- Frühwarnung ----------

    data class Warning(val title: String, val text: String, val dates: List<String>)

    private val metricDe = mapOf("hrv" to "HRV", "rhr" to "Ruhepuls", "sleep_score" to "Schlaf-Score", "sleepScore" to "Schlaf-Score")

    /** Ungünstige Ausreißer der letzten [days] Tage: HRV runter, Ruhepuls rauf, Schlaf-Score runter. */
    fun warning(anomalies: JSONObject?, today: String, days: Int = 2): Warning? {
        val arr = anomalies?.optJSONArray("anomalies") ?: return null
        val cutoff = runCatching { java.time.LocalDate.parse(today).minusDays(days.toLong() - 1).toString() }.getOrNull() ?: return null
        val bad = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { a ->
            val m = a.optString("metric"); val dir = a.optString("direction")
            a.optString("date") >= cutoff && Math.abs(a.optDouble("zScore", 0.0)) >= 2.0 &&
                ((m == "rhr" && dir == "up") || (m != "rhr" && dir == "down"))
        }
        if (bad.isEmpty()) return null
        val names = bad.map { metricDe[it.optString("metric")] ?: it.optString("metric") }.distinct()
        val strong = names.size >= 2
        val title = if (strong) "Achtung: mehrere Werte auffällig" else "${names[0]} auffällig"
        val text = buildString {
            append(names.joinToString(" und "))
            append(if (names.size > 1) " liegen" else " liegt")
            append(" deutlich außerhalb deines Normalbereichs. ")
            append(if (strong) "Das kann auf einen Infekt oder zu viel Belastung hindeuten – heute lieber Erholung."
                   else "Achte auf Anzeichen wie Halskratzen oder Müdigkeit und trainiere heute eher locker.")
        }
        return Warning(title, text, bad.map { it.optString("date") }.distinct())
    }
}
