package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate

/** Begrüßung oben auf „Heute“: Tageszeit, Name, aktuelles Wetter und ein Satz zum Tag. */
object Greeting {

    data class Now(val temp: Double, val code: Int)

    /** Vorname aus dem Coach-Gedächtnis ("- Name: Stefan"). */
    fun name(context: JSONObject?): String? {
        val files = context?.optJSONObject("memory")?.optJSONArray("files") ?: return null
        val text = (0 until files.length()).map { files.getJSONObject(it) }
            .firstOrNull { it.optString("slug") == "personal" }?.optString("content") ?: return null
        return Regex("Name:\\s*([^\\n,]+)").find(text)?.groupValues?.get(1)?.trim()?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    fun now(forecast: JSONObject?): Now? {
        val c = forecast?.optJSONObject("current") ?: return null
        val t = c.optDouble("temperature_2m").takeIf { !it.isNaN() } ?: return null
        return Now(t, c.optInt("weather_code", -1))
    }

    fun salutation(hour: Int) = when (hour) {
        in 5..10 -> t("Guten Morgen", "Good morning")
        in 11..17 -> t("Hallo", "Hello")
        in 18..22 -> t("Guten Abend", "Good evening")
        else -> t("Gute Nacht", "Good night")
    }

    /** WMO-Wettercode in Worten. */
    fun sky(code: Int) = when (code) {
        0 -> t("klar", "clear")
        1, 2 -> t("leicht bewölkt", "partly cloudy")
        3 -> t("bewölkt, trocken", "cloudy, dry")
        45, 48 -> t("Nebel", "fog")
        51, 53, 55, 56, 57 -> t("Nieselregen", "drizzle")
        61, 63, 66, 80, 81 -> t("Regen", "rain")
        65, 67, 82 -> t("starker Regen", "heavy rain")
        71, 73, 75, 77, 85, 86 -> t("Schnee", "snow")
        95, 96, 99 -> t("Gewitter", "thunderstorm")
        else -> t("trocken", "dry")
    }

    fun weather(now: Now?) = now?.let { "${kotlin.math.round(it.temp).toInt()} °C, ${sky(it.code)}" }

    /** Kurzer Titel einer Einheit ("Lockerer Lauf – 40 min" → "Lockerer Lauf"). */
    private fun short(title: String) = title.substringBefore(" – ").substringBefore(" - ").trim()

    private fun done(s: JSONObject) = s.optString("status") == "completed" || s.optString("execution") == "DONE"

    private fun isRest(s: JSONObject) = s.optString("sport").equals("Rest", true) || s.optString("title").contains("Ruhetag", true)

    /** Satz zum Tag aus dem Plan für [today] (und morgen, falls heute schon alles erledigt ist). */
    fun sentence(plan: JSONObject?, today: LocalDate, now: Now?, hour: Int): String {
        val arr = plan?.optJSONArray("sessions")
        val all = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }
        val todays = all.filter { it.optString("date") == today.toString() && !isRest(it) }
        val open = todays.filterNot { done(it) }
        val tomorrow = all.filter { it.optString("date") == today.plusDays(1).toString() && !isRest(it) }
        val day = when {
            open.size == 1 -> t("${short(open[0].optString("title"))} steht an", "${short(open[0].optString("title"))} is up next")
            open.size > 1 -> t("${open.size} Einheiten stehen an", "${open.size} sessions planned")
            todays.isNotEmpty() && hour >= 12 && tomorrow.isNotEmpty() -> t("Heute alles erledigt 💪 Morgen: ${short(tomorrow[0].optString("title"))}", "All done today 💪 Tomorrow: ${short(tomorrow[0].optString("title"))}")
            todays.isNotEmpty() -> t("Heute alles erledigt 💪", "All done today 💪")
            else -> t("Ruhetag – gönn dir Erholung", "Rest day – enjoy the recovery")
        }
        return listOfNotNull(day, weather(now)).joinToString(" · ")
    }
}
