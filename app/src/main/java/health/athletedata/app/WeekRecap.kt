package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

/** Wochenrückblick als Folge von Story-Karten. */
data class RecapPage(val kicker: String, val big: String, val unit: String, val text: String, val lines: List<Pair<String, String>> = emptyList(), val color: Long)

object WeekRecap {
    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
    private fun f1(d: Double) = String.format(Locale.GERMANY, "%.1f", d)
    private fun hm(h: Double): String { val m = Math.round(h * 60).toInt(); return "${m / 60}:${"%02d".format(m % 60)}" }

    private val sportDe = mapOf("Ride" to "Rad", "Run" to "Laufen", "Swim" to "Schwimmen", "Strength" to "Kraft", "Walk" to "Gehen", "Hike" to "Wandern")

    /** Montag der Woche, auf die zurückgeblickt wird (ab Sonntag die laufende, sonst die vergangene). */
    fun weekStart(today: LocalDate): LocalDate {
        val monday = today.with(java.time.DayOfWeek.MONDAY)
        return if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY) monday else monday.minusWeeks(1)
    }

    fun pages(summary: JSONObject?, sleep: JSONObject?, pmc: JSONObject?, start: LocalDate): List<RecapPage> {
        val t = summary?.optJSONObject("range_totals") ?: return emptyList()
        val end = start.plusDays(6)
        val range = "${start.dayOfMonth}.${start.monthValue}. – ${end.dayOfMonth}.${end.monthValue}."
        val pages = mutableListOf<RecapPage>()
        val hours = t.d("hours") ?: 0.0
        pages += RecapPage("Deine Woche · $range", hm(hours), "h",
            "${t.optInt("sessions")} Einheiten · Belastung ${t.optInt("load")}", color = 0xFF1ED67A)

        val by = t.optJSONObject("by_sport")
        val dist = t.optJSONObject("by_sport_distance_display")
        if (by != null && by.length() > 0) {
            val lines = by.keys().asSequence().map { it to (by.d(it) ?: 0.0) }.sortedByDescending { it.second }.map { (s, h) ->
                (sportDe[s] ?: s) to (hm(h) + " h" + (dist?.optString(s)?.takeIf { it.isNotBlank() }?.let { " · " + it.replace("km", " km").replace('.', ',') } ?: ""))
            }.toList()
            pages += RecapPage("Sportarten", lines.size.toString(), if (lines.size == 1) "Sportart" else "Sportarten", "So hast du deine Zeit verteilt.", lines, 0xFF3D8BFF)
        }

        val best = summary.optJSONObject("daily_records")?.optJSONObject("by_sport")
        val highlight = listOf("ride" to "Längste Radfahrt", "run" to "Längster Lauf", "swim" to "Längstes Schwimmen").mapNotNull { (k, l) ->
            val b = best?.optJSONObject(k)?.optJSONObject("best_day") ?: return@mapNotNull null
            val km = Regex("([\\d.]+)\\s*km").find(b.optString("distance_display"))?.groupValues?.get(1)?.toDoubleOrNull() ?: return@mapNotNull null
            Triple(l, km, b.optString("date"))
        }.maxByOrNull { (l, km, _) -> if (l.contains("Rad")) km / 4 else if (l.contains("Schwimm")) km * 4 else km }
        if (highlight != null) {
            val d = runCatching { LocalDate.parse(highlight.third) }.getOrNull()
            pages += RecapPage("Highlight", f1(highlight.second).removeSuffix(",0"), "km",
                highlight.first + (d?.let { " am ${weekday(it)}" } ?: ""), color = 0xFFFFC53D)
        }

        summary.optJSONObject("plan_adherence")?.takeIf { it.optInt("planned_graded") > 0 }?.let { a ->
            val pct = a.optInt("completion_pct")
            pages += RecapPage("Plan", "$pct", "%", when {
                pct >= 90 -> "Fast alles umgesetzt – top!"
                pct >= 70 -> "Solide Woche, ein paar Einheiten sind ausgefallen."
                else -> "Diese Woche lief anders als geplant – passiert."
            }, listOf("Erledigt" to "${a.optInt("completed")} von ${a.optInt("planned_graded")}"), 0xFFFF8A3D)
        }

        val nights = sleep?.optJSONArray("nights")?.let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }.orEmpty()
            .filter { n -> runCatching { LocalDate.parse(n.optString("date")) }.getOrNull()?.let { !it.isBefore(start) && !it.isAfter(end) } == true }
        if (nights.isNotEmpty()) {
            fun avg(k: String) = nights.mapNotNull { it.d(k) }.takeIf { it.isNotEmpty() }?.average()
            val asleep = avg("asleep_min")
            pages += RecapPage("Schlaf", asleep?.let { hm(it / 60) } ?: "–", "h pro Nacht", "Durchschnitt aus ${nights.size} Nächten",
                listOfNotNull(avg("score")?.let { "Schlaf-Score" to "${Math.round(it)} %" }, avg("hrv_ms")?.let { "HRV" to "${Math.round(it)} ms" },
                    avg("resting_hr")?.let { "Ruhepuls" to "${Math.round(it)}" }), 0xFF9D92FF)
        }

        pmc?.d("ctl")?.let { ctl ->
            val ramp = pmc.d("ramp_rate")
            pages += RecapPage("Fitness", Math.round(ctl).toString(), "CTL", when {
                ramp == null -> "Deine aktuelle Fitness."
                ramp > 0.3 -> "Steigend (+${f1(ramp)} pro Woche) – du wirst fitter."
                ramp < -0.3 -> "Leicht fallend (${f1(ramp)} pro Woche) – Erholung zahlt sich aus."
                else -> "Stabil – gute Basis für die nächste Woche."
            }, listOfNotNull(pmc.d("tsb")?.let { "Form" to (if (it > 0) "+" else "") + Math.round(it) }), 0xFF3FC1E8)
        }
        return pages
    }

    private fun weekday(d: LocalDate) = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")[d.dayOfWeek.value - 1]
}
