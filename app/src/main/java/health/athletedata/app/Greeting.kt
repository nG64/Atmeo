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
        in 5..10 -> "Guten Morgen"
        in 11..17 -> "Hallo"
        in 18..22 -> "Guten Abend"
        else -> "Gute Nacht"
    }

    /** WMO-Wettercode in Worten. */
    fun sky(code: Int) = when (code) {
        0 -> "klar"
        1, 2 -> "leicht bewölkt"
        3 -> "bewölkt, trocken"
        45, 48 -> "Nebel"
        51, 53, 55, 56, 57 -> "Nieselregen"
        61, 63, 66, 80, 81 -> "Regen"
        65, 67, 82 -> "starker Regen"
        71, 73, 75, 77, 85, 86 -> "Schnee"
        95, 96, 99 -> "Gewitter"
        else -> "trocken"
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
            open.size == 1 -> "${short(open[0].optString("title"))} steht an"
            open.size > 1 -> "${open.size} Einheiten stehen an"
            todays.isNotEmpty() && hour >= 12 && tomorrow.isNotEmpty() -> "Heute alles erledigt 💪 Morgen: ${short(tomorrow[0].optString("title"))}"
            todays.isNotEmpty() -> "Heute alles erledigt 💪"
            else -> "Ruhetag – gönn dir Erholung"
        }
        return listOfNotNull(day, weather(now)).joinToString(" · ")
    }
}
