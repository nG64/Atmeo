package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs

/** Kurze Blicke auf den Plan: Titel ohne doppelte Dauer, der Stand der Woche und was morgen ansteht. */
object PlanGlance {
    fun minutes(s: JSONObject): Double? = s.optDouble("targetDurationMin").takeIf { !it.isNaN() && it > 0 }
    fun isRest(s: JSONObject) = s.optString("sport").equals("Rest", true)
    private fun done(s: JSONObject) = s.optString("status") == "completed"

    private val clock = Regex("(\\d{1,2}):(\\d{2}) ?h")
    private val hours = Regex("(\\d{1,2}(?:[.,]\\d)?) ?(?:h|Std\\.?)")
    private val mins = Regex("(\\d{1,3}) ?(?:min|Min\\.?|Minuten|minutes)")
    private val far = Regex("\\d[\\d.,]* ?(?:m|km)")

    /**
     * Titel und was daneben gehört: „Grundlage – 1:15 h“ → „Grundlage“ (die Dauer steht ohnehin rechts),
     * „Schwimmen – 1.400 m“ → „Schwimmen“ und „1.400 m“. Alles andere („Tempofahrt – 4×8 min“) bleibt, wie es ist.
     */
    fun title(s: JSONObject): Pair<String, String?> {
        val full = s.optString("title").trim(); val cut = maxOf(full.lastIndexOf(" – "), full.lastIndexOf(" - "))
        if (cut <= 0) return full to null
        val head = full.substring(0, cut).trim(); val tail = full.substring(cut + 3).trim()
        if (far.matches(tail)) return head to tail.replace(' ', '\u00A0')
        val said = clock.matchEntire(tail)?.let { it.groupValues[1].toInt() * 60.0 + it.groupValues[2].toInt() }
            ?: hours.matchEntire(tail)?.let { it.groupValues[1].replace(',', '.').toDouble() * 60 } ?: mins.matchEntire(tail)?.groupValues?.get(1)?.toDouble()
        // Nur weglassen, wenn rechts wirklich dasselbe steht
        return if (said != null && minutes(s)?.let { abs(it - said) < 1 } == true) head to null else full to null
    }

    /** Eine Woche ab [monday]: Minuten geplant und erledigt, offene Einheiten ab heute; Ausgelassenes ist nicht mehr offen. */
    class Week(val days: List<Pair<LocalDate, List<JSONObject>>>, today: LocalDate) {
        private val all = days.flatMap { it.second }
        val planned = all.sumOf { minutes(it) ?: 0.0 }
        val done = all.filter(::done).sumOf { minutes(it) ?: 0.0 }
        val left = days.filter { !it.first.isBefore(today) }.sumOf { (_, l) -> l.count { it.optString("status").let { s -> s != "completed" && s != "skipped" && s != "moved" } } }
        val isEmpty get() = all.isEmpty()
    }
    fun week(sessions: List<JSONObject>, today: LocalDate): Week {
        val by = sessions.filterNot(::isRest).groupBy { it.optString("date").take(10) }; val monday = Season.monday(today)
        return Week((0L..6L).map { monday.plusDays(it).let { d -> d to by["$d"].orEmpty() } }, today)
    }

    /** Was für [day] zählt: Einheiten, Bedarf an Kohlenhydraten (Stufe, g pro kg, wegen des Tages danach). */
    class Next(val day: LocalDate, val sessions: List<JSONObject>, val carbs: Triple<Nutrition.CarbLevel, Int, Boolean>)
    fun next(sessions: List<JSONObject>, day: LocalDate): Next {
        fun on(d: LocalDate) = sessions.filter { it.optString("date").take(10) == "$d" && !isRest(it) && it.optString("status").let { s -> s != "skipped" && s != "moved" } }
        fun sum(l: List<JSONObject>) = l.sumOf { minutes(it) ?: 0.0 }
        val after = on(day.plusDays(1)); val hard = after.any { s -> Workout.segments(s).filter { it.intensity >= 4 }.sumOf { it.seconds } >= 600 }
        return Next(day, on(day), Nutrition.carbLevel(sum(on(day)), sum(after), hard))
    }

    /** Plan von heute gegen die aufgezeichneten Einheiten: [titles] je Einheit, [open] steht noch unter „Plan für heute“. */
    class Matched(val titles: Map<String, String>, val open: List<JSONObject>)
    /** [sessions] sind Id und Sportart. Ist nichts verknüpft, gilt die erste freie Einheit derselben Sportart. */
    fun match(plan: List<JSONObject>, today: LocalDate, sessions: List<Pair<String, String>>): Matched {
        val titles = LinkedHashMap<String, String>()
        plan.forEach { p -> p.optString("linkedActivityId").takeIf { id -> !p.isNull("linkedActivityId") && sessions.any { it.first == id } }?.let { titles[it] = p.optString("title") } }
        val open = plan.filter { it.optString("date").take(10) == "$today" }.filterNot { p ->
            if (!done(p) || isRest(p)) return@filterNot false
            if (!p.isNull("linkedActivityId") && p.optString("linkedActivityId") in titles) return@filterNot true
            val free = sessions.firstOrNull { (id, sp) -> id !in titles && WeekShareBuilder.sportKey(sp) == WeekShareBuilder.sportKey(p.optString("sport")) }
            free?.let { titles[it.first] = p.optString("title") } != null
        }
        return Matched(titles, open)
    }
}
