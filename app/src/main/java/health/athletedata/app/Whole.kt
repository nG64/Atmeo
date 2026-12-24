package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Der Server kürzt lange Antworten: Listen enden nach rund 24.000 Zeichen („result_truncated“), die Einheiten-Liste nach 60 Zeilen
 * („count“ ist dann größer als die Liste). Ohne Nachladen fehlten still die ältesten Einheiten, etwa die langen Touren im Herbst.
 * [complete] fragt den fehlenden Rest des Zeitraums ab, bis die Liste vollständig ist.
 */
object Whole {
    internal class Rule(val list: String, val day: String, val start: String, val end: String, val newestFirst: Boolean = true)
    private val rules = mapOf(
        "garmin_get_activities" to Rule("activities", "local_date", "start_date", "end_date"),
        "analyze_pattern" to Rule("sessions", "date", "start", "end"),
        "get_sleep" to Rule("nights", "date", "start", "end"),
        "get_planned_workouts" to Rule("sessions", "date", "start_date", "end_date", newestFirst = false),
    )
    /** Schutz vor endlosem Nachladen; reicht für mehrere Jahre am Stück. */
    private const val MAX_PAGES = 60

    private fun day(o: JSONObject, key: String) = runCatching { LocalDate.parse(o.optString(key).take(10)) }.getOrNull()

    internal fun isCut(o: JSONObject, r: Rule): Boolean {
        val n = o.optJSONArray(r.list)?.length() ?: return false
        return n > 0 && ("`${r.list}`" in o.optString("result_truncated") || o.optInt("count", 0) > n)
    }

    /** [first] ist die Antwort auf [args]; [call] stellt dieselbe Frage mit einem kleineren Zeitraum. Fehler beim Nachladen gehen an den Aufrufer: lieber gar keine als eine halbe Liste. */
    suspend fun complete(tool: String, args: JSONObject, first: JSONObject, call: suspend (JSONObject) -> JSONObject): JSONObject {
        val r = rules[tool] ?: return first
        if (!isCut(first, r)) return first
        var to = day(args, r.end) ?: LocalDate.now()
        var from = day(args, r.start) ?: args.optInt("days", 0).takeIf { it > 0 }?.let { to.minusDays(it - 1L) } ?: return first
        val rows = mutableListOf<JSONObject>(); var page = first
        for (i in 0 until MAX_PAGES) {
            val got = page.optJSONArray(r.list).objects()
            // Der letzte gelieferte Tag kann mittendrin abgeschnitten sein: ihn ganz neu holen. Besteht die Seite nur aus einem Tag, geht es danach weiter.
            val edge = if (isCut(page, r)) got.mapNotNull { day(it, r.day) }.let { if (r.newestFirst) it.minOrNull() else it.maxOrNull() } else null
            if (edge == null) { rows += got; break }
            val only = edge == (if (r.newestFirst) to else from)
            rows += if (only) got else got.filter { day(it, r.day) != edge }
            if (r.newestFirst) to = if (only) edge.minusDays(1) else edge else from = if (only) edge.plusDays(1) else edge
            if (from > to) break
            page = call(JSONObject(args.toString()).apply { remove("days") }.put(r.start, from.toString()).put(r.end, to.toString()))
        }
        return JSONObject(first.toString()).apply { remove("result_truncated"); remove("list_note") }.put(r.list, JSONArray(rows))
    }
}
