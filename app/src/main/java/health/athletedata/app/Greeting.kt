package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate

/** Begrüßung oben auf „Heute“: Tageszeit, Name, aktuelles Wetter und ein Satz zum Tag. */
object Greeting {

    data class Now(val temp: Double, val code: Int)

    /** Vorname aus dem Coach-Gedächtnis ("- Name: Alex"). */
    fun name(context: JSONObject?): String? {
        val files = context?.optJSONObject("memory")?.optJSONArray("files") ?: return null
        val text = files.objects()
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

    fun weather(now: Now?) = now?.let { "${kotlin.math.round(it.temp).toInt()}\u00A0°C, ${sky(it.code)}" }

    /** Kurzer Titel einer Einheit ("Lockerer Lauf – 40 min" → "Lockerer Lauf"). */
    private fun short(title: String) = title.substringBefore(" – ").substringBefore(" - ").trim()

    private fun done(s: JSONObject) = s.optString("status") == "completed" || s.optString("execution") == "DONE"

    private fun isRest(s: JSONObject) = s.optString("sport").equals("Rest", true) || s.optString("title").contains("Ruhetag", true)

    /** Satz zum Tag aus dem Plan für [today] (und morgen, falls heute schon alles erledigt ist). */
    fun sentence(plan: JSONObject?, today: LocalDate, now: Now?, hour: Int): String {
        val arr = plan?.optJSONArray("sessions")
        val all = arr.objects()
        val todays = all.filter { it.optString("date") == today.toString() && !isRest(it) }
        val open = todays.filterNot { done(it) }
        val tomorrow = all.filter { it.optString("date") == today.plusDays(1).toString() && !isRest(it) }
        val day = when {
            open.size == 1 -> t("${short(open[0].optString("title"))} steht an", "${short(open[0].optString("title"))} is up next")
            open.size > 1 -> t("${open.size} Einheiten stehen an", "${open.size} sessions planned")
            todays.isNotEmpty() && hour >= 12 && tomorrow.isNotEmpty() -> t("Heute alles erledigt. Morgen: ${short(tomorrow[0].optString("title"))}", "All done today. Tomorrow: ${short(tomorrow[0].optString("title"))}")
            todays.isNotEmpty() -> t("Heute alles erledigt", "All done today")
            else -> t("Ruhetag – gönn dir Erholung", "Rest day – enjoy the recovery")
        }
        // Training und Wetter je in einer eigenen Zeile
        return listOfNotNull(day, weather(now)).joinToString("\n")
    }

    /** Die eine Antwort für heute aus Erholung und Plan. [tone]: 0 = los, 1 = ruhiger, 2 = Pause. */
    data class Answer(val title: String, val text: String, val tone: Int)

    fun answer(r: JSONObject?, plan: JSONObject?, today: LocalDate): Answer? {
        val verdict = r?.optString("verdict")?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val call = r.optJSONObject("readiness_call")?.optString("call")
        val tone = when {
            verdict == "rest" || call == "rest" -> 2
            verdict == "easy" || call == "reduce" -> 1
            else -> 0
        }
        val todays = plan?.optJSONArray("sessions").objects().filter { it.optString("date") == today.toString() && !isRest(it) }
        val next = todays.firstOrNull { !done(it) }
        val title = when (tone) {
            0 -> if (verdict == "go_hard") t("Volle Energie heute", "Full energy today") else t("Gut erholt", "Well recovered")
            1 -> t("Heute etwas ruhiger", "Ease off a little today")
            else -> t("Heute ist Erholung dran", "Recovery comes first today")
        }
        val text = when {
            next != null -> {
                val name = short(next.optString("title")) + (minutes(next)?.let { " ($it)" } ?: "")
                when (tone) {
                    0 -> t("$name kann wie geplant laufen.", "$name can go ahead as planned.")
                    1 -> t("$name lieber kürzer oder lockerer angehen.", "Take $name shorter or easier.")
                    else -> t("$name heute besser verschieben.", "Better move $name to another day.")
                }
            }
            todays.isNotEmpty() -> t("Training erledigt – jetzt zählt die Erholung: essen, trinken, früh ins Bett.",
                "Training done – now recovery counts: eat, drink, early night.")
            tone == 0 -> t("Kein Training geplant – ein guter Tag zum Auftanken.", "No training planned – a good day to recharge.")
            else -> t("Kein Training geplant – genau richtig heute.", "No training planned – just right today.")
        }
        return Answer(title, text, tone)
    }

    private fun minutes(s: JSONObject) = s.optDouble("targetDurationMin").takeIf { !it.isNaN() && it > 0 }?.let { m ->
        if (m >= 60) "${(m / 60).toInt()}:${"%02d".format((m % 60).toInt())} h" else "${m.toInt()} min"
    }
}
