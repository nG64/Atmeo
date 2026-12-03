package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Kleine Erfolge, die auf „Heute“ und als Benachrichtigung auftauchen. */
data class Milestone(val id: String, val emoji: String, val title: String, val text: String)

object Milestones {
    val countdownMarks = listOf(365, 300, 200, 150, 100, 75, 50, 30, 21, 14, 7, 3, 1)

    private fun fmt(d: Double) = String.format(I18n.locale, "%.1f", d)

    private fun dur(sec: Int) = when {
        sec < 60 -> "$sec s"; sec < 3600 -> "${sec / 60} min"; sec % 3600 == 0 -> "${sec / 3600} h"
        else -> "${sec / 3600}:${"%02d".format(sec % 3600 / 60)} h"
    }

    /** Countdown-Marke, die in den letzten [withinDays] Tagen erreicht wurde (z. B. „Noch 100 Tage“). */
    fun countdown(race: String, raceDate: LocalDate, today: LocalDate, withinDays: Int = 3): Milestone? {
        val left = ChronoUnit.DAYS.between(today, raceDate).toInt()
        if (left < 0) return null
        val mark = countdownMarks.filter { it >= left && it - left < withinDays }.minOrNull() ?: return null
        val text = when {
            mark == 1 -> t("Morgen ist es so weit – viel Erfolg!", "Tomorrow's the day – good luck!")
            mark <= 7 -> t("Die letzte Woche – jetzt zählt Frische, nicht Umfang.", "The final week – freshness counts now, not volume.")
            mark <= 30 -> t("Der Endspurt beginnt.", "The final push begins.")
            else -> t("Jede Einheit bringt dich näher ran.", "Every session brings you closer.")
        }
        val title = if (mark == 1) t("Morgen: $race", "Tomorrow: $race") else t("Noch $mark Tage bis $race", "$mark days to $race")
        return Milestone("countdown:${raceDate}:$mark", "⏳", title, text)
    }

    /** Leistungs-Bestwerte: Werte der letzten 90 Tage, die so gut sind wie das ganze Jahr. */
    fun powerBests(curves: JSONObject?): List<Milestone> {
        fun pts(k: String) = curves?.optJSONObject(k)?.optJSONArray("points")?.let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.associate { it.optInt("durationSec") to it.optDouble("bestValue") }
        }.orEmpty()
        val p90 = pts("power90"); val p365 = pts("power365")
        val keys = listOf(300, 1200, 3600, 5400)
        return keys.mapNotNull { s ->
            val v = p90[s]?.takeIf { !it.isNaN() && it > 0 } ?: return@mapNotNull null
            val y = p365[s] ?: return@mapNotNull null
            if (v + 0.5 < y) return@mapNotNull null
            Milestone("power:$s:${Math.round(v)}", "⚡", t("Jahresbestwert ${dur(s)}: ${Math.round(v)} W", "Year's best ${dur(s)}: ${Math.round(v)} W"),
                t("Deine beste Leistung über ${dur(s)} in den letzten 12 Monaten.", "Your best power over ${dur(s)} in the last 12 months."))
        }
    }

    private val sportNames get() = mapOf("ride" to t("Radfahrt", "ride"), "run" to t("Lauf", "run"), "swim" to t("Schwimmeinheit", "swim"))

    /** Längste Tagesdistanz je Sportart im Zeitraum der Übersicht, wenn sie in den letzten 7 Tagen war. */
    fun longest(summary: JSONObject?, today: LocalDate): List<Milestone> {
        val by = summary?.optJSONObject("daily_records")?.optJSONObject("by_sport") ?: return emptyList()
        val weeks = summary.optJSONObject("range_totals")?.optJSONObject("rate_span")?.optDouble("weeks")?.takeIf { !it.isNaN() }?.toInt() ?: 4
        return sportNames.mapNotNull { (k, label) ->
            val best = by.optJSONObject(k)?.optJSONObject("best_day") ?: return@mapNotNull null
            val d = runCatching { LocalDate.parse(best.optString("date")) }.getOrNull() ?: return@mapNotNull null
            if (ChronoUnit.DAYS.between(d, today) !in 0..6) return@mapNotNull null
            val km = Units.km(best.optString("distance_display")) ?: return@mapNotNull null
            val dist = if (k == "swim") Units.meters(km) else "${fmt(km)} km"
            Milestone("longest:$k:$d", "🏅", t("Längste $label seit $weeks Wochen: $dist", "Longest $label in $weeks weeks: $dist"),
                t("Am ${d.dayOfMonth}.${d.monthValue}. – stark!", "On ${d.dayOfMonth}/${d.monthValue} – strong!"))
        }
    }

    /** Plan-Treue ≥ 90 % über den Zeitraum der Übersicht (mindestens 8 bewertete Einheiten). */
    fun planStreak(summary: JSONObject?, today: LocalDate): Milestone? {
        val a = summary?.optJSONObject("plan_adherence") ?: return null
        val pct = a.optInt("completion_pct", -1)
        if (pct < 90 || a.optInt("planned_graded") < 8) return null
        val week = today.with(java.time.DayOfWeek.MONDAY)
        return Milestone("plan:$week", "🎯", t("Plan zu $pct % erfüllt", "Plan $pct % completed"),
            t("${a.optInt("completed")} von ${a.optInt("planned_graded")} Einheiten in den letzten 4 Wochen – richtig konsequent.", "${a.optInt("completed")} of ${a.optInt("planned_graded")} sessions in the last 4 weeks – really consistent."))
    }

    fun all(race: String?, raceDate: LocalDate?, curves: JSONObject?, summary28: JSONObject?, today: LocalDate): List<Milestone> =
        listOfNotNull(if (race != null && raceDate != null) countdown(race, raceDate, today) else null) +
            longest(summary28, today) + listOfNotNull(planStreak(summary28, today)) + powerBests(curves).take(1)
}
