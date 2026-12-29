package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Einheit nachtragen: Eingaben prüfen, Anfrage bauen, Antwort lesen. */
object LogSession {
    val SPORTS = listOf("Run", "Ride", "Swim", "Strength", "Walk", "Hike", "Rowing", "Yoga", "Other")
    fun sportName(s: String) = when (s) {
        "Run" -> t("Laufen", "Run"); "Ride" -> t("Rad", "Ride"); "Swim" -> t("Schwimmen", "Swim"); "Strength" -> t("Kraft", "Strength")
        "Walk" -> t("Gehen", "Walk"); "Hike" -> t("Wandern", "Hike"); "Rowing" -> t("Rudern", "Rowing"); "Yoga" -> "Yoga"; else -> t("Anderes", "Other")
    }
    fun hasDistance(sport: String) = sport in setOf("Run", "Ride", "Swim", "Walk", "Hike", "Rowing")
    /** Schwimmen und Rudern in Metern, sonst Kilometer. */
    fun meters(sport: String) = sport == "Swim" || sport == "Rowing"

    /** Eine Übung: [sets] Sätze zu [reps] Wiederholungen (mit [kg]) oder [seconds] Sekunden. */
    data class Exercise(val name: String, val sets: Int, val reps: Int?, val kg: Double?, val seconds: Int?) {
        fun label() = "$sets × " + (reps?.toString() ?: "$seconds s") + (kg?.let { " · ${I18n.decimal(it.toString().removeSuffix(".0"))} kg" } ?: "")
    }

    data class Form(
        val sport: String = "Run", val date: LocalDate, val time: String = "", val minutes: String = "", val distance: String = "",
        val title: String = "", val notes: String = "", val rpe: Int? = null, val feel: Int? = null, val exercises: List<Exercise> = emptyList(),
    )

    private fun num(s: String) = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    private val TIME = Regex("([01]?\\d|2[0-3])[:.]([0-5]\\d)")
    fun time(s: String) = TIME.matchEntire(s.trim())?.let { "%02d:%02d".format(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }

    /** Übung aus den Eingabefeldern; null, solange Name oder Wiederholungen bzw. Dauer fehlen. */
    fun exercise(name: String, sets: String, reps: String, kg: String, seconds: String): Exercise? {
        val n = name.trim(); val s = sets.trim().toIntOrNull()?.takeIf { it in 1..30 } ?: return null
        val r = reps.trim().toIntOrNull()?.takeIf { it in 1..500 }; val sec = seconds.trim().toIntOrNull()?.takeIf { it in 1..7200 }
        if (n.isEmpty() || (r == null && sec == null)) return null
        return Exercise(n, s, r, if (r != null) num(kg)?.takeIf { it > 0 && it < 1000 } else null, if (r == null) sec else null)
    }

    /** Was fehlt oder nicht passt; null = bereit zum Eintragen. */
    fun problem(f: Form, today: LocalDate): String? = when {
        f.date.isAfter(today) -> t("Das Datum liegt in der Zukunft.", "The date is in the future.")
        num(f.minutes)?.let { it >= 1 && it <= 1440 } != true -> t("Trag ein, wie viele Minuten es waren.", "Enter how many minutes it took.")
        f.time.isNotBlank() && time(f.time) == null -> t("Uhrzeit bitte wie 18:30.", "Time like 18:30, please.")
        hasDistance(f.sport) && f.distance.isNotBlank() && num(f.distance)?.let { it > 0 } != true -> t("Die Strecke ist keine Zahl.", "The distance is not a number.")
        else -> null
    }

    fun args(f: Form, separate: Boolean = false) = JSONObject().put("date", f.date.toString()).put("sport", f.sport).put("duration_min", Math.round(num(f.minutes) ?: 0.0)).apply {
        time(f.time)?.let { put("start_time", it) }
        if (hasDistance(f.sport)) num(f.distance)?.let { put("distance_meters", Math.round(if (meters(f.sport)) it else it * 1000)) }
        f.rpe?.let { put("rpe", it) }; f.feel?.let { put("feel", it) }
        f.title.trim().takeIf { it.isNotEmpty() }?.let { put("title", it) }
        f.notes.trim().takeIf { it.isNotEmpty() }?.let { put("notes", it) }
        if (f.sport == "Strength" && f.exercises.isNotEmpty()) put("strength_exercises", JSONArray(f.exercises.map { e ->
            JSONObject().put("name", e.name).put("sets", JSONArray(List(e.sets) {
                if (e.reps != null) JSONObject().put("reps", e.reps).apply { e.kg?.let { put("weight_kg", it) } } else JSONObject().put("duration_sec", e.seconds)
            }))
        }))
        if (separate) put("separate_session", true)
    }

    data class Reply(val ok: Boolean, val text: String, val offerSeparate: Boolean)

    /** Antwort ist Text, evtl. als {"result": …} oder {"text": …} verpackt. Nur „Logged“/„Already logged“ heißt gespeichert. */
    fun reply(text: String): Reply {
        val raw = runCatching { JSONObject(text).let { o -> o.optString("result").ifBlank { o.optString("text") } } }.getOrNull()?.ifBlank { null } ?: text
        val s = raw.trim()
        val ok = s.startsWith("Logged") || s.startsWith("Already logged")
        val other = !ok && Regex("separate_session|activity_id|already (a|an|has)|overlap", RegexOption.IGNORE_CASE).containsMatchIn(s)
        return Reply(ok, s.removePrefix("Error:").trim(), other)
    }

    /** Offene geplante Einheit am selben Tag mit derselben Sportart. */
    fun matching(sessions: List<JSONObject>, f: Form): JSONObject? = sessions.firstOrNull {
        it.optString("date").take(10) == f.date.toString() && it.optString("sport").equals(f.sport, true) && it.optString("status") !in setOf("completed", "skipped", "moved")
    }

    /** Zuletzt benutzte Übungsnamen aus den Hevy-Workouts (neueste zuerst). */
    fun recentExercises(hevy: JSONObject?, n: Int = 8): List<String> = hevy?.optJSONArray("workouts").objects()
        .sortedByDescending { it.optString("start_time") }
        .flatMap { w -> w.optJSONArray("exercises").objects().map { e -> e.optString("title").ifBlank { e.optString("name") } } }
        .filter { it.isNotBlank() }.distinct().take(n)
}
