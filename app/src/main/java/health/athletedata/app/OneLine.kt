package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs

/** Das Wichtigste einer Einheit in einem Satz: wie hart sie war und was sie von den letzten Wochen unterscheidet. */
object OneLine {
    /** Eine frühere Einheit derselben Sportart. */
    class Past(val date: LocalDate, val sport: String, val km: Double, val minutes: Double, val hr: Double?, val watts: Double?) { val speed get() = km / minutes }

    const val WEEKS = 8L
    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0 }

    /** Einheiten aus garmin_get_activities; Rolle und Laufband bleiben draußen. */
    fun past(list: JSONObject?): List<Past> = list?.optJSONArray("activities").objects().mapNotNull { o ->
        val sport = GarminRow.outdoor(o) ?: return@mapNotNull null
        val d = runCatching { LocalDate.parse(o.optString("local_date").take(10)) }.getOrNull() ?: return@mapNotNull null
        Past(d, sport, (o.d("distanceInMeters") ?: return@mapNotNull null) / 1000, (o.d("durationInSeconds") ?: return@mapNotNull null) / 60, o.d("averageHeartRateInBeatsPerMinute"), o.optJSONObject("power").d("avg_watts"))
    }

    private enum class Feel { EASY, STEADY, BRISK, HARD }

    /** Aus der relativen Leistung, sonst aus der Zeit in den Pulszonen. */
    private fun feel(json: JSONObject, a: JSONObject): Feel? {
        json.optJSONObject("derived_metrics").d("intensity_factor")?.let { return if (it < 0.65) Feel.EASY else if (it < 0.78) Feel.STEADY else if (it < 0.88) Feel.BRISK else Feel.HARD }
        val sums = a.optJSONObject("hrZones")?.optJSONObject("sums") ?: return null
        val low = sums.optJSONObject("z1+z2")?.optDouble("pct") ?: return null; val high = sums.optJSONObject("z4+z5")?.optDouble("pct") ?: 0.0
        return if (high >= 40) Feel.HARD else if (high >= 18) Feel.BRISK else if (low >= 65) Feel.EASY else Feel.STEADY
    }

    private fun name(sport: String, f: Feel) = if (sport == "ride") when (f) { Feel.EASY -> t("Lockere Fahrt", "Easy ride"); Feel.STEADY -> t("Ruhige Fahrt", "Steady ride"); Feel.BRISK -> t("Zügige Fahrt", "Brisk ride"); Feel.HARD -> t("Harte Fahrt", "Hard ride") }
        else when (f) { Feel.EASY -> t("Lockerer Lauf", "Easy run"); Feel.STEADY -> t("Ruhiger Lauf", "Steady run"); Feel.BRISK -> t("Zügiger Lauf", "Brisk run"); Feel.HARD -> t("Harter Lauf", "Hard run") }

    private fun List<Double>.median() = sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }

    /** null = es gibt nichts Belegbares zu sagen (z. B. Kraft oder zu wenige frühere Einheiten). */
    fun of(json: JSONObject, past: List<Past>): String? {
        val a = json.optJSONObject("activity") ?: return null; val sport = WeekShareBuilder.sportKey(a.optString("sportType")).takeIf { it == "ride" || it == "run" } ?: return null
        val day = runCatching { LocalDate.parse(a.optString("date").take(10)) }.getOrNull() ?: return null
        val km = a.d("distanceMeters")?.div(1000) ?: return null; val min = Units.seconds(a)?.div(60) ?: return null
        val before = past.filter { it.sport == sport && it.date < day && it.date >= day.minusWeeks(WEEKS) && it.minutes >= 10 }
        val feel = feel(json, a)?.let { name(sport, it) }; val fact = pulse(sport, a.d("avgHr"), a.d("avgPower"), km / min, before) ?: length(sport, km, min, before)
        if (fact == null && before.size < 3) return null
        val rest = fact ?: t("im üblichen Rahmen der letzten Wochen", "in line with your recent weeks")
        return if (feel != null) "$feel, $rest" else rest.replaceFirstChar { it.uppercase() }
    }

    /** Puls gegen Einheiten mit gleicher Leistung (±7 %), ohne Leistungsmesser mit gleichem Tempo (±4 %). */
    private fun pulse(sport: String, hr: Double?, watts: Double?, speed: Double, before: List<Past>): String? {
        hr ?: return null; val byPower = sport == "ride" && watts != null && before.count { it.watts != null } >= 3
        val like = before.filter { p -> p.hr != null && if (byPower) p.watts != null && abs(p.watts - watts!!) <= watts * 0.07 else abs(p.speed - speed) <= speed * 0.04 }
        // Auf dem Rad sagt Tempo allein wenig: Wind und Höhenmeter zählen mehr
        if (like.size < 3 || sport == "ride" && !byPower) return null
        val d = Math.round(hr - like.mapNotNull { it.hr }.median()).toInt(); if (abs(d) < 3) return null
        val same = if (byPower) t("bei gleicher Leistung", "at the same power") else t("bei gleichem Tempo", "at the same pace")
        return if (d < 0) t("Puls ${-d} Schläge niedriger als sonst $same", "heart rate ${-d} beats lower than usual $same") else t("Puls $d Schläge höher als sonst $same", "heart rate $d beats higher than usual $same")
    }

    /** Gegen Einheiten ähnlicher Länge (±20 %): Ein Arbeitsweg misst sich am Arbeitsweg, nicht an der langen Ausfahrt. */
    private fun length(sport: String, km: Double, min: Double, before: List<Past>): String? {
        if (before.size < 4) return null
        val what = if (sport == "ride") t("deine längste seit $WEEKS Wochen", "your longest in $WEEKS weeks") else t("dein längster seit $WEEKS Wochen", "your longest in $WEEKS weeks")
        if (km > before.maxOf { it.km } * 1.01) return what
        val like = before.filter { abs(it.km - km) <= km * 0.2 }
        if (like.size >= 3) {
            val d = min - km / like.map { it.speed }.median(); val n = Math.round(abs(d)).toInt()
            return if (n < 1 || abs(d) < min * 0.04) t("wie meistens auf ähnlicher Länge", "as usual for this distance")
                else if (d < 0) t("$n min schneller als sonst auf ähnlicher Länge", "$n min faster than usual for this distance") else t("$n min länger unterwegs als sonst auf ähnlicher Länge", "$n min longer than usual for this distance")
        }
        val x = km / before.map { it.km }.median(); val pct = Math.round(abs(x - 1) * 20).toInt() * 5
        return if (x >= 1.25) t("$pct % länger als üblich", "$pct% longer than usual") else if (x <= 0.7)
            if (sport == "ride") t("kürzer als deine meisten Fahrten", "shorter than most of your rides") else t("kürzer als deine meisten Läufe", "shorter than most of your runs") else null
    }
}
