package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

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

    /** Die Trainingsübersicht enthält oft nur die neuesten Wochen („_volume_coverage“): die älteren dazuholen. Fehlt danach noch etwas, bleibt der Hinweis stehen. */
    private suspend fun weeks(args: JSONObject, first: JSONObject, call: suspend (JSONObject) -> JSONObject): JSONObject {
        if (!first.has("_volume_coverage")) return first
        val total = first.optJSONObject("range_totals") ?: JSONObject(); val from = day(args, "start") ?: day(total, "from") ?: return first
        val have = YearRecap.weeks(first); val served = have.firstOrNull()?.let { day(it, "week") } ?: return first
        val older = YearRecap.collect(from, served.minusDays(1)) { a, b -> gate.withPermit { call(JSONObject().put("start", a.toString()).put("end", b.toString()).put("include", JSONArray().put("volume")).apply { args.optString("sport").takeIf { it.isNotBlank() }?.let { put("sport", it) } }) } } ?: return first
        return JSONObject(first.toString()).apply { remove("_volume_coverage") }.put("weekly_volume", JSONArray(YearRecap.weeks(first, older)))
    }

    /** Lange Garmin-Listen kommen in einer Kurzform („distance“: „30.3km“, „min“) ohne Startzeit und mit gerundeten Werten. */
    internal fun isShort(o: JSONObject) = o.optJSONArray("activities").objects().any(GarminRow::isShort)

    private const val DAYS = 21L
    private val gate = Semaphore(4)
    /** Dieselbe Liste in Stücken von drei Wochen, die noch ausführlich kommen. Klappt ein Stück nicht, zählt dafür die Kurzform. */
    private suspend fun long(tool: String, args: JSONObject, first: JSONObject, r: Rule, call: suspend (JSONObject) -> JSONObject): JSONObject = coroutineScope {
        val to = day(args, r.end) ?: LocalDate.now(); val from = day(args, r.start) ?: first.optJSONArray(r.list).objects().mapNotNull { day(it, r.day) }.minOrNull() ?: to
        val span = ChronoUnit.DAYS.between(from, to) + 1; val step = if (span > DAYS) DAYS else (span + 1) / 2
        val rows = if (span <= 1) first.optJSONArray(r.list).objects().map(GarminRow::full) else generateSequence(to) { it.minusDays(step) }.takeWhile { it >= from }.toList().map { b -> async {
            val a = maxOf(from, b.minusDays(step - 1)); val q = JSONObject(args.toString()).put(r.start, a.toString()).put(r.end, b.toString())
            try { complete(tool, q, gate.withPermit { call(q) }, call).optJSONArray(r.list).objects() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (isCut(first, r) || first.has("truncated")) throw e
                first.optJSONArray(r.list).objects().filter { o -> day(o, r.day)?.let { it in a..b } == true }.map(GarminRow::full) }
        } }.awaitAll().flatten()
        JSONObject(first.toString()).apply { listOf("result_truncated", "list_note", "truncated", "shape", "compact_note").forEach(::remove) }.put(r.list, JSONArray(rows))
    }

    /** [first] ist die Antwort auf [args]; [call] stellt dieselbe Frage mit einem kleineren Zeitraum. Fehler beim Nachladen gehen an den Aufrufer: lieber gar keine als eine halbe Liste. */
    suspend fun complete(tool: String, args: JSONObject, first: JSONObject, call: suspend (JSONObject) -> JSONObject): JSONObject {
        if (tool == "get_analytics_summary") return weeks(args, first, call)
        val r = rules[tool] ?: return first
        if (tool == "garmin_get_activities" && isShort(first)) return long(tool, args, first, r, call)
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
