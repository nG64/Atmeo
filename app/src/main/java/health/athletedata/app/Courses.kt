package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Kurse auf der Rolle, die man schon einmal mit einer Strecke versehen hat: Kommt derselbe Kurs wieder, ist die Strecke schon da. */
object Courses {
    /** Von selbst eingetragen und noch nicht bestätigt. [twin] = zweite Kennung derselben Einheit bei athletedata. */
    data class Fresh(val id: String, val twin: String?, val date: LocalDate, val name: String, val course: String, val km: Double, /** Die Strecke ist länger als die Fahrt. */ val cut: Boolean)

    private const val FRESH = "course_fresh"; private const val NO = "course_no"
    /** Gehört die Einheit zu genau einer bekannten Strecke? [names] = Namen früherer Einheiten auf dieser Strecke. */
    fun match(x: RouteBook.Item, entries: List<OwnRoute.Entry>, names: (OwnRoute.Entry) -> List<String> = { emptyList() }): OwnRoute.Entry? =
        entries.filter { e -> (listOf(e.name) + e.titles + names(e)).any { GpxMatch.course(it, x.name) } && OwnRoute.fit(e.points, x.km) != null }.singleOrNull()

    fun fresh(p: SharedPreferences): List<Fresh> = runCatching { JSONArray(p.getString(FRESH, "[]")).objects().map { o ->
        Fresh(o.getString("id"), o.optString("twin").ifBlank { null }, LocalDate.parse(o.getString("date")), o.getString("name"), o.getString("course"), o.getDouble("km"), o.optBoolean("cut")) } }.getOrDefault(emptyList())
    fun save(p: SharedPreferences, l: List<Fresh>) = p.edit().putString(FRESH, JSONArray(l.map { JSONObject().put("id", it.id).put("twin", it.twin ?: "").put("date", it.date.toString()).put("name", it.name).put("course", it.course).put("km", it.km).put("cut", it.cut) }).toString()).apply()
    /** Einheiten, bei denen die Strecke nicht gepasst hat; sie werden nicht noch einmal eingetragen. */
    fun refused(p: SharedPreferences): Set<String> = p.getStringSet(NO, null).orEmpty().toSet()
    fun refuse(p: SharedPreferences, id: String) = p.edit().putStringSet(NO, (refused(p) + id).toList().takeLast(400).toSet()).apply()
}

/** Zwei Fahrten auf demselben Kurs, verglichen bis zu dem Kilometer, den beide erreicht haben. */
class CourseCompare(val course: String, val then: LocalDate, val thenName: String, /** So weit wird verglichen. */ val km: Double, /** Beide sind etwa gleich weit gefahren. */ val whole: Boolean,
    val seconds: Pair<Double, Double>, val watts: Pair<Double, Double>?, val hr: Pair<Double, Double>?, /** Leistung über die Strecke, früher und heute. */ val lines: Pair<List<Double?>, List<Double?>>?) {
    /** Positiv = heute schneller. */
    val gain get() = seconds.first - seconds.second
    companion object {
        private fun mean(d: RideStream.Data, ch: List<Double?>, km: Double): Double? = d.t.indices.mapNotNull { i -> val k = d.km[i]; if (k != null && k <= km) ch[i] else null }.takeIf { it.size >= 10 }?.average()?.takeIf { it > 0 }
        fun of(course: String, date: LocalDate, name: String, then: RideStream.Data, now: RideStream.Data): CourseCompare? {
            val a = SessionCompare.totalKm(then); val b = SessionCompare.totalKm(now); val km = minOf(a, b); if (km < 2) return null
            val at = km * 0.999; val ta = SessionCompare.timeAt(then, at) ?: return null; val tb = SessionCompare.timeAt(now, at) ?: return null; if (ta < 60 || tb < 60) return null
            fun pair(x: Double?, y: Double?) = if (x != null && y != null) x to y else null
            val w = pair(mean(then, then.watts, km), mean(now, now.watts, km)); val n = 60
            return CourseCompare(course, date, name, km, minOf(a, b) > maxOf(a, b) * 0.97, ta to tb, w, pair(mean(then, then.hr, km), mean(now, now.hr, km)),
                if (w == null) null else SessionCompare.byKm(part(then, km), part(then, km).watts, km, n) to SessionCompare.byKm(part(now, km), part(now, km).watts, km, n))
        }
        /** Nur das Stück bis [km]: Der Rest darf nicht in den letzten Abschnitt rutschen. */
        private fun part(d: RideStream.Data, km: Double) = d.copy(watts = d.watts.mapIndexed { i, v -> v?.takeIf { (d.km[i] ?: 0.0) <= km } })
    }
}
