package health.athletedata.app

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** athletedata kürzt lange Antworten auf die neuesten Wochen; im Rückblick darf deshalb keine fehlen. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class YearWeeksTest {
    private val from = LocalDate.of(2026, 1, 1); private val to = LocalDate.of(2026, 12, 30)
    private val idle = setOf("2026-03-02", "2026-08-10")

    /** Antwortet wie der Server: höchstens [cap] neueste Wochen, Wochen ohne Training haben keine Zeile. */
    private fun server(a: LocalDate, b: LocalDate, cap: Int): JSONObject {
        val all = generateSequence(a.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) { it.plusWeeks(1) }.takeWhile { it <= b }.map { it.toString() }.filter { it !in idle }.toList()
        val rows = JSONArray(); all.takeLast(cap).forEach { rows.put(JSONObject().put("week", it).put("hours", 5.0).put("by_sport", JSONObject().put("Ride", 5.0))) }
        return JSONObject().put("weekly_volume", rows).put("range_totals", JSONObject().put("hours", all.size * 5.0)).apply { if (all.size > cap) put("_volume_coverage", "PARTIAL") }
    }

    @Test fun keineWocheFehlt() = runBlocking {
        for (cap in listOf(1, 3, 5, 13)) {
            val got = YearRecap.weeks(YearRecap.collect(from, to) { a, b -> server(a, b, cap) }).map { it.getString("week") }
            assertEquals("$cap", 51, got.size); assertEquals("2025-12-29", got.first()); assertEquals("2026-12-28", got.last()); assertTrue(got.none { it in idle })
            val sum = server(from, to, 5); val share = YearRecap.share(sum, YearRecap.collect(from, to) { a, b -> server(a, b, cap) }, 2026)!!
            assertEquals(255.0, share.weeks.sumOf { it.values.sum() }, 0.01); assertTrue(share.months.all { it.isNotEmpty() })
        }
    }

    @Test fun kurzerAussetzerWirdWiederholt() = runBlocking {
        val seen = java.util.Collections.synchronizedSet(mutableSetOf<LocalDate>())
        assertEquals(51, YearRecap.weeks(YearRecap.collect(from, to) { a, b -> if (seen.add(a)) error("Netz"); server(a, b, 13) }).size)
    }

    /** Lücken sähen aus wie Wochen ohne Training: dann lieber keine Wochen zeigen. */
    @Test fun unvollstaendigZeigtKeineWochen() = runBlocking {
        assertNull(YearRecap.collect(from, to) { a, b -> if (a.monthValue == 6 || b.monthValue == 6) error("Netz"); server(a, b, 13) })
        val sum = server(from, to, 5); val share = YearRecap.share(sum, null, 2026)!!
        assertTrue(share.weeks.isEmpty()); assertNull(share.bestWeekHours); assertTrue(YearRecap.pages(sum, null, 2026).none { it.key == "bestweek" })
        assertEquals(255.0, share.hours, 0.01)
    }

    /** Auch 12 Wochen passen nicht immer in eine Antwort: Der Rest wird für jede Übersicht nachgeladen. */
    @Test fun jedeUebersichtBekommtAlleWochen() = runBlocking {
        val a = JSONObject().put("days", 84); val first = server(LocalDate.of(2026, 10, 8), to, 7).apply { getJSONObject("range_totals").put("from", "2026-10-08") }
        val o = Whole.complete("get_analytics_summary", a, first) { q -> assertEquals("volume", q.getJSONArray("include").getString(0)); server(LocalDate.parse(q.getString("start")), LocalDate.parse(q.getString("end")), 7) }
        assertEquals(13, YearRecap.weeks(o).size); assertFalse(o.has("_volume_coverage")); assertEquals("2026-10-05", YearRecap.weeks(o).first().getString("week"))
        assertSame("Rest nicht zu bekommen", first, Whole.complete("get_analytics_summary", a, first) { error("Netz") })
        val full = server(LocalDate.of(2026, 12, 1), to, 7); assertSame(full, Whole.complete("get_analytics_summary", a, full) { error("nicht nötig") })
    }

    @Test fun demoHatEinGanzesJahr() = runBlocking {
        val day = LocalDate.of(2026, 12, 20); val demo = Demo({ n -> java.io.File("src/main/assets/demo/$n").readText() }, { day }, {})
        fun ask(a: LocalDate, b: LocalDate, only: Boolean) = JSONObject(demo.respond("get_analytics_summary", JSONObject().put("start", a.toString()).put("end", b.toString()).apply { if (only) put("include", JSONArray().put("volume")) }))
        val sum = ask(from, day, false); assertTrue(sum.has("_volume_coverage"))
        val share = YearRecap.share(sum, YearRecap.collect(from, day) { a, b -> ask(a, b, true) }, 2026)!!
        assertEquals(51, share.weeks.count { it.isNotEmpty() }); assertEquals(share.hours, share.weeks.sumOf { it.values.sum() }, share.hours * 0.04)
    }
}
