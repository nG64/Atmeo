package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import kotlin.math.ceil

/** Geplante Radeinheiten für Rouvy: als Workout-Datei (.zwo) und über den Kalender von Intervals.icu. */
object Rouvy {
    /** [power] = Anteil der FTP; null = ohne Vorgabe (freies Fahren). */
    class Step(val seconds: Int, val power: Double?, val cadence: Int? = null)

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONObject.band(k: String) = optJSONArray(k).range() ?: d(k)?.let { it to it }

    /** Die Einheit als Folge gleichmäßiger Schritte. Rampen werden zu Stufen von höchstens einer Minute, das versteht jedes Programm. */
    fun steps(session: JSONObject, ftp: Double?): List<Step> {
        val out = mutableListOf<Step>()
        fun add(b: JSONObject) {
            val sec = Math.round(Workout.seconds(b, "ride")).toInt()
            if (sec <= 0) return
            val band = (b.band("targetFtpPct")?.let { (x, y) -> x / 100 to y / 100 }
                ?: b.band("targetPowerWatts")?.let { (x, y) -> ftp?.takeIf { it > 0 }?.let { f -> x / f to y / f } })?.takeIf { it.first > 0 && it.second > 0 }
            val cadence = b.d("targetCadence")?.toInt()?.takeIf { it in 30..200 }
            if (band != null && b.optString("kind") == "ramp" && band.first != band.second) {
                val n = ceil(sec / 60.0).toInt()
                for (i in 0 until n) out += Step(sec * (i + 1) / n - sec * i / n, band.first + (band.second - band.first) * (i + 0.5) / n, cadence)
            } else out += Step(sec, band?.let { (it.first + it.second) / 2 }, cadence)
        }
        session.optJSONObject("workoutBlocks")?.optJSONArray("blocks").objects().forEach { b ->
            if (b.optString("kind") == "interval") repeat(b.optInt("repeats", 1).coerceIn(0, 100)) {
                b.optJSONObject("work")?.let(::add); b.optJSONObject("rest")?.let(::add)
            } else add(b)
        }
        return out
    }

    fun isRide(sport: String) = sport.lowercase() in setOf("ride", "virtualride")

    /** Offene Radeinheiten ab heute, in denen mindestens ein Schritt ein Watt-Ziel hat. */
    fun offers(s: JSONObject, today: LocalDate, ftp: Double?): Boolean = isRide(s.optString("sport")) && s.optString("date").take(10) >= today.toString() &&
        s.optString("status") !in setOf("completed", "skipped", "moved") && steps(s, ftp).any { it.power != null }

    fun key(s: JSONObject) = s.optString("session_id").ifBlank { CalendarPlan.key(s) }

    // ---------- Datei ----------

    private fun xml(s: String) = s.filter { it >= ' ' || it == '\n' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun JSONObject.text(k: String) = optString(k).takeIf { it.isNotBlank() && it != "null" }

    fun zwo(session: JSONObject, ftp: Double?): String = buildString {
        append("<workout_file>\n    <author>atmeo</author>\n    <name>${xml(session.text("title") ?: t("Radeinheit", "Ride"))}</name>\n")
        append("    <description>${xml(session.text("description").orEmpty())}</description>\n    <sportType>bike</sportType>\n    <tags/>\n    <workout>\n")
        steps(session, ftp).forEach { s ->
            val cadence = s.cadence?.let { " Cadence=\"$it\"" }.orEmpty()
            append(if (s.power != null) "        <SteadyState Duration=\"${s.seconds}\" Power=\"${String.format(Locale.US, "%.3f", s.power)}\"$cadence/>\n"
                else "        <FreeRide Duration=\"${s.seconds}\" FlatRoad=\"0\"$cadence/>\n")
        }
        append("    </workout>\n</workout_file>\n")
    }

    fun fileName(session: JSONObject): String {
        val plain = session.optString("title").lowercase().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
        val slug = plain.replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).trim('-')
        return listOf("atmeo", session.optString("date").take(10), slug).filter { it.isNotEmpty() }.joinToString("-") + ".zwo"
    }

    // ---------- Kalender von Intervals.icu ----------

    /** Eintrag im Kalender; [ids] = alle Kennungen, unter denen er zu finden ist. */
    class Event(val ids: Set<String>, val date: String, val ride: Boolean)
    /** Was atmeo selbst eingetragen hat. */
    data class Own(val id: String, val date: String, val hash: Int)
    /** [there] = Schlüssel der Einheiten, die schon im Kalender stehen. */
    class Todo(val create: List<JSONObject>, val update: List<Pair<JSONObject, String>>, val delete: List<String>, val there: Set<String>)

    /** Kalender lesen; null, wenn die Antwort nicht zu verstehen ist. Dann wird nichts eingetragen, sonst stünde es doppelt da. */
    fun events(answer: JSONObject): List<Event>? {
        val rows = listOf("events", "items", "workouts", "sessions").firstNotNullOfOrNull { answer.optJSONArray(it) }
            ?: return if (Regex("\\bno (events|workouts|planned|calendar)", RegexOption.IGNORE_CASE).containsMatchIn(answer.optString("text") + answer.optString("result"))) emptyList() else null
        return rows.objects().mapNotNull { o ->
            val date = listOf("start_date_local", "date", "start_date").firstNotNullOfOrNull { k -> o.text(k) }?.take(10) ?: return@mapNotNull null
            if (o.text("category")?.equals("WORKOUT", true) == false) return@mapNotNull null
            val sport = (o.text("type") ?: o.text("sport")).orEmpty()
            Event(listOf("id", "external_id", "session_id", "uid").mapNotNull { k -> o.text(k) }.toSet(), date, sport.isEmpty() || sport.contains("ride", true) || sport.contains("cycl", true))
        }
    }

    fun args(s: JSONObject): JSONObject = JSONObject().put("date", s.optString("date").take(10)).put("sport", "Ride").put("title", s.optString("title"))
        .put("workout_blocks", s.optJSONObject("workoutBlocks")).apply {
            s.text("description")?.let { put("description", it) }
            s.d("targetDurationMin")?.let { put("duration_min", it) }; s.d("targetLoad")?.let { put("target_load", it) }
        }
    fun hash(s: JSONObject) = args(s).toString().hashCode()

    /**
     * [plan] = alle Einheiten des Plans, [rides] = die passenden Radeinheiten darin, [own] = eigene Einträge je Schlüssel, [until] = letzter Tag des Plans.
     * Steht an dem Tag schon eine fremde Radeinheit (athletedata spiegelt den Plan manchmal selbst), kommt keine zweite dazu.
     * Was von Hand aus dem Kalender gelöscht wurde, bleibt weg, bis sich die Einheit ändert.
     */
    fun todo(plan: List<JSONObject>, rides: List<JSONObject>, events: List<Event>, own: Map<String, Own>, today: LocalDate, until: LocalDate): Todo {
        val create = mutableListOf<JSONObject>(); val update = mutableListOf<Pair<JSONObject, String>>(); val there = mutableSetOf<String>()
        val mine = own.values.map { it.id }.toSet()
        for (s in rides) {
            val k = key(s); val o = own[k]; val date = s.optString("date").take(10)
            val found = o != null && events.any { o.id in it.ids }
            when {
                found && o!!.hash != hash(s) -> update += s to o.id
                found -> there += k
                events.any { it.date == date && it.ride && it.ids.none { id -> id in mine } } -> there += k
                o == null || o.hash != hash(s) -> create += s
            }
        }
        val known = plan.map(::key).toSet()
        val delete = own.filter { (k, o) -> k !in known && o.date >= today.toString() && o.date <= until.toString() && events.any { o.id in it.ids } }.keys.toList()
        return Todo(create, update, delete, there)
    }

    /** Kennung aus „Created intervals.icu workout (id=…)“; null = nicht gespeichert. */
    fun savedId(answer: String): String? = Regex("(?:Created|Updated)[^(]*\\(id=([^)\\s]+)\\)").find(answer)?.groupValues?.get(1)

    fun ownJson(m: Map<String, Own>): String = JSONObject().apply { m.forEach { (k, o) -> put(k, JSONArray(listOf(o.id, o.date, o.hash))) } }.toString()
    fun parseOwn(text: String?): Map<String, Own> = runCatching {
        val o = JSONObject(text ?: "{}"); o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { Own(it.getString(0), it.getString(1), it.getInt(2)) } }
    }.getOrDefault(emptyMap())
}
