package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToInt

/** Schlüsseleinheiten: gleiche Intervalle über Monate nebeneinander, damit man sieht, ob bei gleichem Puls mehr herauskommt. */
object KeySessions {
    /** Eine Intervall-Einheit; [watts] beim Rad, [kmh] sonst. [len] = Länge einer Wiederholung in s oder m. */
    data class Entry(val date: LocalDate, val name: String, val sport: String, val reps: Int, val len: Int, val byDistance: Boolean, val watts: Double?, val kmh: Double?, val hr: Double?) {
        /** Leistung bzw. Tempo in Watt oder km/h. */
        val value get() = if (sport == "ride") watts ?: 0.0 else kmh ?: 0.0
    }
    class Group(val sport: String, val len: Int, val byDistance: Boolean, /** Älteste zuerst. */ val entries: List<Entry>) {
        val key get() = "$sport|$len|$byDistance"
        val title get() = (if (byDistance) (if (len % 1000 == 0) "${len / 1000} km" else "$len m") else if (len % 60 == 0) "${len / 60} min" else if (len > 90) "%d:%02d min".format(len / 60, len % 60) else "$len s")
        /** Puls, auf den alles umgerechnet wird: der mittlere aller Einheiten. */
        val pulse: Double? = entries.mapNotNull { it.hr }.sorted().let { if (it.size < entries.size || it.isEmpty()) null else it[it.size / 2] }
        /** Wert bei gleichem Puls; ohne Puls der gemessene. */
        fun fair(e: Entry) = if (pulse != null && e.hr != null) e.value * pulse / e.hr else e.value
        /** Veränderung von der ersten zur letzten Einheit in %; bei vier und mehr zählen je zwei. */
        val change: Double get() { val n = if (entries.size >= 4) 2 else 1; val a = entries.take(n).map(::fair).average(); val b = entries.takeLast(n).map(::fair).average(); return (b / a - 1) * 100 }
    }
    /** [seen] von [total] durchgesehen. */
    data class State(val entries: List<Entry> = emptyList(), val seen: Int = 0, val total: Int = 0, val loading: Boolean = false, val started: Boolean = false, val error: String? = null)

    const val MAX = 80

    /** Kandidaten: Rad und Laufen ab 25 min der letzten sechs Monate, Einheiten mit „4 x 8“ im Namen zuerst. */
    fun candidates(list: List<Progress.Session>, today: LocalDate): List<Progress.Session> =
        list.filter { AllSessions.group(it).let { g -> g == "ride" || g == "run" } && (it.minutes ?: 0.0) >= 25 && it.date.take(10) >= today.minusMonths(6).toString() }
            .distinctBy { it.date.take(10) to it.name }.sortedByDescending { named(it.name) }.take(MAX)
    private val REPS = Regex("\\d{1,2}\\s*[x×*]\\s*\\d")
    fun named(name: String) = REPS.containsMatchIn(name)

    /** Aus den Einzelheiten einer Einheit; null = keine Intervalle in den Runden. */
    fun of(detail: JSONObject): Entry? {
        val a = detail.optJSONObject("activity") ?: return null; val sport = WeekShareBuilder.sportKey(a.optString("sportType")); if (sport != "ride" && sport != "run") return null
        val r = LapReps.find(detail) ?: return null; val date = runCatching { LocalDate.parse(a.optString("date").take(10)) }.getOrNull() ?: return null
        fun mean(f: (LapReps.Rep) -> Double?) = r.reps.mapNotNull(f).takeIf { it.size == r.reps.size }?.average()
        val watts = mean { it.watts }; val kmh = mean { it.kmh }; if (sport == "ride" && watts == null || sport == "run" && kmh == null) return null
        val len = if (r.byDistance) (r.reps.mapNotNull { it.meters }.average() / 50).roundToInt() * 50 else r.reps.map { it.sec }.average().let { s -> val q = if (s >= 120) 30 else 5; (s / q).roundToInt() * q }
        return Entry(date, a.optString("name"), sport, r.reps.size, len, r.byDistance, watts, kmh, mean { it.hr })
    }

    /** Gruppen mit mindestens zwei Einheiten; die mit den meisten zuerst. */
    fun groups(l: List<Entry>): List<Group> = l.groupBy { Triple(it.sport, it.len, it.byDistance) }.filter { it.value.size >= 2 }
        .map { (k, v) -> Group(k.first, k.second, k.third, v.sortedBy { it.date }) }.sortedWith(compareByDescending<Group> { it.entries.size }.thenByDescending { it.entries.last().date })

    fun pace(kmh: Double) = Intervals.pace(3600 / kmh)
    fun show(g: Group, v: Double) = if (g.sport == "ride") "${v.roundToInt()} W" else "${pace(v)} /km"
    /** Das Ergebnis in einem Satz. */
    fun line(g: Group): String { val c = g.change; val same = if (g.pulse != null) t("bei gleichem Puls", "at the same heart rate") else t("ohne Pulsvergleich", "without heart rate"); val n = if (g.entries.size >= 4) 2 else 1
        val a = g.entries.take(n).map(g::fair).average(); val b = g.entries.takeLast(n).map(g::fair).average()
        val d = if (g.sport == "ride") "${Math.abs(b - a).roundToInt()} W" else "${Math.abs(3600 / b - 3600 / a).roundToInt()} s/km"
        return when { Math.abs(c) < 1 -> t("Gleich stark, $same", "Same level, $same"); g.sport == "ride" -> if (c > 0) t("$d mehr $same", "$d more $same") else t("$d weniger $same", "$d less $same"); else -> if (c > 0) t("$d schneller $same", "$d faster $same") else t("$d langsamer $same", "$d slower $same") } }

    // Alte Einheiten ändern sich nicht: Ergebnis merken, auch „keine Intervalle“
    fun save(m: Map<String, Entry?>): String = JSONObject().put("v", 1).put("rows", JSONArray(m.map { (k, e) -> JSONObject().put("k", k).apply { if (e != null) put("d", e.date.toString()).put("n", e.name).put("s", e.sport).put("r", e.reps).put("l", e.len).put("m", e.byDistance).put("w", e.watts ?: JSONObject.NULL).put("v", e.kmh ?: JSONObject.NULL).put("h", e.hr ?: JSONObject.NULL) } })).toString()
    fun read(o: JSONObject?): Map<String, Entry?> = o?.optJSONArray("rows").objects().associate { r -> fun n(k: String) = r.optDouble(k).takeIf { !it.isNaN() && !r.isNull(k) }
        r.optString("k") to runCatching { LocalDate.parse(r.optString("d")) }.getOrNull()?.let { Entry(it, r.optString("n"), r.optString("s"), r.optInt("r"), r.optInt("l"), r.optBoolean("m"), n("w"), n("v"), n("h")) } }
}
