package health.athletedata.app

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min

/** Mahlzeiten, die du oft isst: passend zur Uhrzeit, zum Eintragen mit einem Tipp. */
object Frequent {
    class Meal(val food: Nutrition.Favorite, /** So oft in den letzten Wochen. */ val times: Int)

    private fun key(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{Nd}]+"), " ").trim()

    /**
     * Aus dem Ernährungsprotokoll [log]: mindestens zweimal gegessen, am ehesten um diese Uhrzeit.
     * Was heute schon eingetragen ist, fehlt; Favoriten füllen auf.
     */
    fun of(log: JSONObject?, today: LocalDate, hour: Int, favorites: List<Nutrition.Favorite> = emptyList(), max: Int = 4, zone: ZoneId = ZoneId.systemDefault()): List<Meal> {
        val rows = log?.optJSONArray("entries").objects().filter { !it.optBoolean("whole_day_total") && it.optString("description").isNotBlank() }
        val eaten = rows.filter { it.optString("date") == today.toString() }.map { key(it.optString("description")) }.toSet()
        fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
        val groups = rows.filter { r -> r.d("calories")?.let { it > 0 } == true && r.optString("date").let { it < today.toString() && it >= today.minusDays(28).toString() } }
            .groupBy { key(it.optString("description")) }.filter { (k, l) -> k.isNotBlank() && k !in eaten && l.map { it.optString("date") }.distinct().size >= 2 }
        val often = groups.values.map { l ->
            val now = l.maxBy { it.optString("loggedAt").ifBlank { it.optString("date") } }
            // Einträge zur selben Tageszeit zählen voll, andere kaum
            val fit = l.sumOf { r -> val h = runCatching { Instant.parse(r.optString("loggedAt")).atZone(zone).hour }.getOrNull(); if (h == null) 0.5 else { val gap = abs(h - hour).let { min(it, 24 - it) }; if (gap <= 2) 1.0 else if (gap <= 4) 0.4 else 0.1 } }
            Triple(Meal(Nutrition.Favorite(now.optString("description").trim().replaceFirstChar { it.uppercase() }, now.d("calories")!!, now.d("proteinGrams") ?: 0.0, now.d("carbsGrams") ?: 0.0, now.d("fatGrams") ?: 0.0), l.map { it.optString("date") }.distinct().size), fit, now.optString("date"))
        }.sortedWith(compareByDescending<Triple<Meal, Double, String>> { it.second }.thenByDescending { it.third }).map { it.first }
        val known = often.map { key(it.food.name) }.toSet() + eaten
        return (often + favorites.filter { key(it.name) !in known }.map { Meal(it, 0) }).take(max)
    }

    /** Der gerade eingetragene Eintrag von heute, zum Zurücknehmen; null = (noch) nicht da. */
    fun entry(day: Nutrition.Day?, name: String): String? = day?.meals?.filter { it.id != null && it.description.equals(name, true) }?.maxByOrNull { it.time ?: java.time.LocalTime.MIDNIGHT }?.id
}
