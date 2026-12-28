package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/** Pendel-Wetter und Frühwarnung – reine Auswertung, damit testbar. */
object Weather {

    /** Wohnort aus dem Coach-Gedächtnis ("City: …" bzw. "Coordinates: lat, lon"). */
    data class Place(val city: String?, val lat: Double?, val lon: Double?)

    fun place(context: JSONObject?): Place? {
        val files = context?.optJSONObject("memory")?.optJSONArray("files") ?: return null
        val text = files.objects()
            .firstOrNull { it.optString("slug") == "location" }?.optString("content") ?: return null
        val city = Regex("City:\\s*([^\\n]+)").find(text)?.groupValues?.get(1)?.trim()
        val c = Regex("Coordinates:\\s*(-?[\\d.]+)\\s*,\\s*(-?[\\d.]+)").find(text)
        if (city == null && c == null) return null
        return Place(city, c?.groupValues?.get(1)?.toDoubleOrNull(), c?.groupValues?.get(2)?.toDoubleOrNull())
    }

    /** Temperaturspanne: „11–12 °C“, gleiche Werte nur einmal, unter null mit „bis“ statt Strich. */
    fun temps(min: Double, max: Double): String {
        val a = Math.round(min); val b = Math.round(max)
        return if (a == b) "$a °C" else if (a < 0 || b < 0) t("$a bis $b °C", "$a to $b °C") else "$a–$b °C"
    }

    val rainHint get() = t("Regenjacke einpacken", "Pack a rain jacket")

    data class Window(
        val label: String, val tempMin: Double, val tempMax: Double, val feelsMin: Double,
        val rainProb: Int, val rainMm: Double, val windMax: Double, val gustMax: Double,
    )

    data class Commute(
        val date: String, val windows: List<Window>, val hints: List<String>, val location: String?,
        val sunrise: String? = null, val sunset: String? = null,
    ) {
        /** Kleidungstipp je Fenster (t("Morgens", "Morning") → "Winterjacke, …"). */
        val clothing: List<Pair<String, String>> get() = windows.map { it.label to clothing(it) }
        /** Kleidungstipp ohne Wiederholung: erst was den ganzen Tag gilt, dann was je Fenster dazukommt. */
        val wear: List<String> get() {
            val sets = clothing.map { (l, c) -> l to c.split(", ") }
            val same = sets.firstOrNull()?.second.orEmpty().filter { x -> sets.all { x in it.second } }
            if (same.isEmpty()) return clothing.map { (l, c) -> "$l: $c" }
            return listOf(same.joinToString(", ")) + sets.mapNotNull { (l, c) -> (c - same.toSet()).takeIf { it.isNotEmpty() }?.let { t("$l dazu: ", "$l also: ") + it.joinToString(", ") } }
        }
        /** Hinweis aufs Licht, wenn ein Pendelfenster im Dunkeln liegt. */
        val lightHint: String? get() {
            val rise = sunrise?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
            val set = sunset?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
            val parts = mutableListOf<String>()
            if (rise != null && rise.isAfter(java.time.LocalTime.of(6, 30)) && windows.any { it.label == t("Morgens", "Morning") }) parts += t("morgens bis ${Pool.fmt(rise)}", "in the morning until ${Pool.fmt(rise)}")
            if (set != null && set.isBefore(java.time.LocalTime.of(19, 0)) && windows.any { it.label == t("Nachmittags", "Afternoon") }) parts += t("ab ${Pool.fmt(set)}", "from ${Pool.fmt(set)}")
            return if (parts.isEmpty()) null else t("🔦 Licht nicht vergessen – dunkel ", "🔦 Don't forget your lights – dark ") + parts.joinToString(t(" und ", " and "))
        }
    }

    /** Was man bei diesem Wetter auf dem Rad anzieht (nach gefühlter Temperatur, Regen und Wind). */
    fun clothing(w: Window): String {
        val f = w.feelsMin
        val base = when {
            f <= -3 -> t("Winterjacke, Thermohose, dicke Handschuhe, Überschuhe, Mütze & Buff", "Winter jacket, thermal tights, thick gloves, overshoes, cap & buff")
            f <= 2 -> t("Winterjacke, lange Hose, dicke Handschuhe, Überschuhe, Mütze", "Winter jacket, long tights, thick gloves, overshoes, cap")
            f <= 7 -> t("Thermojacke, lange Hose, Handschuhe, Überschuhe", "Thermal jacket, long tights, gloves, overshoes")
            f <= 12 -> t("Langarm + Weste, Knielinge, dünne Handschuhe", "Long sleeves + gilet, knee warmers, thin gloves")
            f <= 17 -> t("Kurzarm + Armlinge, Weste dabei", "Short sleeves + arm warmers, gilet in the pocket")
            else -> t("Kurz-kurz", "Shorts and short sleeves")
        }
        val extra = listOfNotNull(
            if (w.rainProb >= 50 || w.rainMm >= 0.5) t("Regenjacke", "Rain jacket") else null,
            if (w.gustMax >= 40 && f > 7) t("Windweste", "Wind gilet") else null,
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
        val ws = listOfNotNull(window(t("Morgens", "Morning"), 5, 9), window(t("Nachmittags", "Afternoon"), 15, 19))
        if (ws.isEmpty()) return null
        val hints = mutableListOf<String>()
        if (ws.any { it.tempMin <= 1 }) hints += t("Glätte möglich – vorsichtig in Kurven", "Possible ice – careful in corners")
        if (ws.any { it.rainProb >= 50 }) hints += rainHint
        if (ws.any { it.gustMax >= 40 }) hints += t("Kräftige Böen", "Strong gusts")
        val daily = forecast.optJSONObject("daily")
        val di = daily?.optJSONArray("time")?.let { t -> (0 until t.length()).firstOrNull { t.optString(it) == date } }
        fun dailyTime(k: String) = di?.let { daily.optJSONArray(k)?.optString(it) }?.takeIf { it.length >= 16 }?.substring(11, 16)
        return Commute(date, ws, hints, forecast.optString("location").takeIf { it.isNotBlank() }?.substringBefore(","),
            dailyTime("sunrise"), dailyTime("sunset"))
    }

    // ---------- Trocken bleiben ----------

    /** Stunden eines Tages, in denen es wahrscheinlich nass oder sehr windig ist; für den Vorschlag, wann eine Einheit draußen passt. */
    class Wet(private val bad: Set<Int>, private val known: Set<Int>) {
        /** Minuten mit schlechtem Wetter zwischen Minute [from] und [to] des Tages. */
        fun minutes(from: Int, to: Int): Int = (from / 60..(to - 1) / 60).filter { it in bad }.sumOf { h -> minOf(to, h * 60 + 60) - maxOf(from, h * 60) }
        val any get() = bad.isNotEmpty()
        fun knows(from: Int, to: Int) = (from / 60..(to - 1) / 60).all { it in known }
    }
    fun wet(forecast: JSONObject?, date: java.time.LocalDate): Wet? {
        val h = forecast?.optJSONObject("hourly") ?: return null; val times = h.optJSONArray("time") ?: return null; val prob = arr(h, "precipitation_probability"); val mm = arr(h, "precipitation"); val gust = arr(h, "wind_gusts_10m")
        val bad = mutableSetOf<Int>(); val known = mutableSetOf<Int>()
        for (i in 0 until times.length()) { val s = times.optString(i); if (!s.startsWith(date.toString())) continue; val hr = s.substringAfter('T').take(2).toIntOrNull() ?: continue; known += hr
            val p = prob.getOrNull(i)?.takeIf { !it.isNaN() }; val r = mm.getOrNull(i)?.takeIf { !it.isNaN() } ?: 0.0
            if (if (p != null) p >= 50 && r >= 0.1 || r >= 0.5 else r >= 0.3) bad += hr; if ((gust.getOrNull(i) ?: 0.0) >= 60) bad += hr }
        return if (known.isEmpty()) null else Wet(bad, known)
    }

    // ---------- Frühwarnung ----------

    data class Warning(val title: String, val text: String, val dates: List<String>)

    /** Schlüssel für „heute weggeklickt“: gleicher Tag und gleiche Warnung. */
    fun dismissKey(w: Warning, today: String) = "$today|${w.title}|${w.dates.joinToString(",")}"

    private val metricDe get() = mapOf("hrv" to "HRV", "rhr" to t("Ruhepuls", "Resting HR"), "sleep_score" to t("Schlaf-Score", "Sleep score"), "sleepScore" to t("Schlaf-Score", "Sleep score"))

    /** Ungünstige Ausreißer der letzten [days] Tage: HRV runter, Ruhepuls rauf, Schlaf-Score runter. */
    fun warning(anomalies: JSONObject?, today: String, days: Int = 2): Warning? {
        val arr = anomalies?.optJSONArray("anomalies") ?: return null
        val cutoff = runCatching { java.time.LocalDate.parse(today).minusDays(days.toLong() - 1).toString() }.getOrNull() ?: return null
        val bad = arr.objects().filter { a ->
            val m = a.optString("metric"); val dir = a.optString("direction")
            a.optString("date") >= cutoff && Math.abs(a.optDouble("zScore", 0.0)) >= 2.0 &&
                ((m == "rhr" && dir == "up") || (m != "rhr" && dir == "down"))
        }
        if (bad.isEmpty()) return null
        val names = bad.map { metricDe[it.optString("metric")] ?: it.optString("metric") }.distinct()
        val strong = names.size >= 2
        val title = if (strong) t("Achtung: mehrere Werte auffällig", "Heads up: several values unusual") else t("${names[0]} auffällig", "${names[0]} unusual")
        val text = buildString {
            append(names.joinToString(t(" und ", " and ")))
            append(if (names.size > 1) t(" liegen", " are") else t(" liegt", " is"))
            append(t(" deutlich außerhalb deines Normalbereichs. ", " clearly outside your normal range. "))
            append(if (strong) t("Das kann auf einen Infekt oder zu viel Belastung hindeuten – heute lieber Erholung.", "This can point to an infection or too much load – better recover today.")
                   else t("Achte auf Anzeichen wie Halskratzen oder Müdigkeit und trainiere heute eher locker.", "Watch for signs like a scratchy throat or tiredness and keep training easy today."))
        }
        return Warning(title, text, bad.map { it.optString("date") }.distinct())
    }
}
