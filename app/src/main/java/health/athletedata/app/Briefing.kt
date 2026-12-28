package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/** Der Morgen in rund 30 Sekunden zum Anhören: Bereitschaft, Schlaf, Training, Termin und Wetter in gesprochenen Sätzen. */
object Briefing {
    fun lines(name: String?, readiness: JSONObject?, plan: JSONObject?, calendar: JSONObject?, forecast: JSONObject?, pool: Map<Int, Pool.Day>, today: LocalDate, now: LocalTime): List<String> {
        val out = mutableListOf<String>(); val min = now.hour * 60 + now.minute
        out += Greeting.salutation(now.hour) + (name?.let { ", $it" } ?: "") + "."
        val fresh = readiness?.takeIf { it.optString("as_of") == today.toString() }; val score = fresh?.optDouble("readiness_score")?.takeIf { !it.isNaN() }?.roundToInt()
        if (score == null) out += t("Für heute gibt es noch keine Bereitschaft.", "There is no readiness for today yet.")
        else out += t("Deine Bereitschaft liegt bei $score Prozent. ", "Your readiness is $score percent. ") + when (fresh.optJSONObject("readiness_call")?.optString("call")) {
            "rest" -> t("Heute ist Pause besser.", "Rest is the better choice today."); "reduce" -> t("Nimm heute etwas Tempo raus.", "Take it a bit easier today."); else -> t("Du kannst wie geplant trainieren.", "You can train as planned.") }
        fresh?.optJSONObject("context")?.optDouble("sleep_debt_min")?.takeIf { !it.isNaN() && it >= 60 }?.let { out += t("Dir fehlen aus den letzten Tagen ${long(it.roundToInt())} Schlaf.", "You are ${long(it.roundToInt())} short on sleep from the last few days.") }
        val all = plan?.optJSONArray("sessions").objects().filter { it.optString("date").take(10) == today.toString() }; val training = all.filter { it.optString("sport") != "Rest" }
        val open = DayRing.open(plan, calendar, pool, today, min, Weather.wet(forecast, today)); val done = training.count { it.optString("status") == "completed" }
        when {
            open.isNotEmpty() -> { val first = open.first(); out += (if (done > 0) t("Noch offen: ", "Still open: ") else t("Heute steht an: ", "Today's plan: ")) + open.joinToString(t(" und ", " and ")) { spoken(it.title) + ", " + long(it.minutes) } + "."
                first.start?.let { out += t("Am besten passt es um ${clock(it)}.", "The best time is ${clock(it)}.") } }
            done > 0 -> out += t("Dein Training für heute ist erledigt.", "Your training for today is done.")
            else -> out += t("Heute ist kein Training geplant.", "No training is planned today.")
        }
        DayCheck.events(calendar, today).firstOrNull { !it.plan && it.start.isAfter(now) }?.let { out += t("Dein nächster Termin: ${spoken(it.title)} um ${clock(it.start.hour * 60 + it.start.minute)}.", "Your next appointment: ${spoken(it.title)} at ${clock(it.start.hour * 60 + it.start.minute)}.") }
        Greeting.now(forecast)?.let { w -> val g = w.temp.roundToInt(); val deg = if (g < 0) t("minus ${-g} Grad", "minus ${-g} degrees") else t("$g Grad", "$g degrees")
            val wet = Weather.wet(forecast, today); val from = wet?.takeIf { it.any }?.let { x -> (min / 60..23).firstOrNull { h -> x.minutes(h * 60, h * 60 + 60) > 0 } }
            out += t("Draußen sind es $deg, ${Greeting.sky(w.code)}.", "It is $deg outside, ${Greeting.sky(w.code)}.") + when { from == null -> ""; from == min / 60 -> t(" Rechne mit nassem Wetter.", " Expect wet weather."); else -> t(" Ab ${clock(from * 60)} wird es nass.", " It turns wet from ${clock(from * 60)}.") } }
        return out
    }

    /** „17 Uhr 30“ bzw. „5:30 pm“. */
    fun clock(m: Int): String { val h = m / 60 % 24; val r = m % 60; return if (I18n.en) "${if (h % 12 == 0) 12 else h % 12}${if (r == 0) "" else ":%02d".format(r)} ${if (h < 12) "am" else "pm"}" else "$h Uhr" + if (r == 0) "" else " $r" }
    /** „1 Stunde 20 Minuten“. */
    fun long(min: Int): String { val h = min / 60; val r = min % 60
        return listOfNotNull(if (h == 0) null else if (h == 1) t("1 Stunde", "1 hour") else t("$h Stunden", "$h hours"), if (r == 0 && h > 0) null else if (r == 1) t("1 Minute", "1 minute") else t("$r Minuten", "$r minutes")).joinToString(" ") }

    /** Abkürzungen und Zeichen ausschreiben, damit die Stimme sie richtig liest. */
    fun spoken(s: String): String {
        var x = s.replace(Regex("[\\p{So}\\p{Cn}\\uFE0F\\u200D]"), " ").replace(Regex("\\(([^)]*)\\)"), ", $1")
        fun unit(short: String, de: String, en: String) { x = x.replace(Regex("(?<=\\d)[\\s\\u00A0\\u202F]*$short(?![\\p{L}\\d])")) { " " + t(de, en) } }
        x = x.replace(Regex("(?<=\\d)\\s*[–-]\\s*(?=\\d)"), t(" bis ", " to ")).replace(Regex("(?<=\\d)\\s*[×x*]\\s*(?=\\d)"), t(" mal ", " times ")).replace(Regex("(?<=\\d)\\.(?=\\d{3}(?!\\d))"), "")
        unit("km/h", "Kilometer pro Stunde", "kilometres per hour"); unit("/km", "pro Kilometer", "per kilometre"); unit("km", "Kilometer", "kilometres"); unit("min", "Minuten", "minutes"); unit("m", "Meter", "metres"); unit("h", "Stunden", "hours"); unit("W", "Watt", "watts"); unit("s", "Sekunden", "seconds"); unit("%", "Prozent", "percent")
        return x.replace(Regex("\\s+[–—-]\\s+"), ", ").replace(Regex("\\b(Z|GA|Zone )(\\d)\\b")) { m -> if (m.groupValues[1].startsWith("Z")) "Zone ${m.groupValues[2]}" else "GA ${m.groupValues[2]}" }.replace(Regex("\\s+,"), ",").replace(Regex(",(\\s*,)+"), ",").replace(Regex("\\s+"), " ").trim(' ', ',')
    }
}
