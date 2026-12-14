package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** Wochenrückblick: Vergleich, Abzeichen, neue Seiten, Ausblick, Monat (Antworten im Aufbau wie live). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecapTest {
    @Before fun setUp() { I18n.lang = "de" }

    companion object {
        val START: LocalDate = LocalDate.parse("2026-12-07")

        /** get_analytics_summary über 12 Wochen mit include volume+zones (gekürzt, Werte erfunden). */
        fun ctx(hours: List<Double> = listOf(3.8, 8.7, 5.8, 16.0, 6.1, 11.5, 9.7, 14.2, 13.4, 4.9, 3.8, 17.1), rideBest: String = "2026-11-21"): JSONObject {
            val w = JSONArray()
            hours.forEachIndexed { i, h ->
                w.put(JSONObject().put("week", START.minusWeeks((hours.size - 1 - i).toLong()).toString()).put("hours", h).put("load", (h * 50).toInt())
                    .put("sessions", 4).put("by_sport", JSONObject().put("Ride", h)).put("days_covered", 7).put("is_partial_week", false))
            }
            return JSONObject().put("period", "2026-09-21 to 2026-12-13").put("weekly_volume", w)
                .put("hr_zones", JSONObject().put("total_hours", 25.1).put("zones", JSONObject()
                    .put("z1", JSONObject().put("hours", 7.1).put("pct", 28)).put("z2", JSONObject().put("hours", 11).put("pct", 44))
                    .put("z3", JSONObject().put("hours", 5.5).put("pct", 22)).put("z4", JSONObject().put("hours", 1.4).put("pct", 6))
                    .put("z5", JSONObject().put("hours", 0).put("pct", 0))))
                .put("daily_records", JSONObject().put("by_sport", JSONObject()
                    .put("ride", JSONObject().put("best_day", JSONObject().put("date", rideBest).put("distance_display", "152.7km").put("sessions", 1)))
                    .put("run", JSONObject().put("best_day", JSONObject().put("date", "2026-10-18").put("distance_display", "20.5km").put("sessions", 1)))))
        }

        /** Wochen-Zusammenfassung (get_analytics_summary einer Woche). */
        fun week(hours: Double = 17.1, pct: Int = 100): JSONObject = JSONObject().put("period", "2026-12-07 to 2026-12-13")
            .put("range_totals", JSONObject().put("hours", hours).put("load", 812).put("sessions", 12)
                .put("by_sport", JSONObject().put("Ride", 10.8).put("Run", 2.3).put("Swim", 2.6).put("Strength", 0.6))
                .put("by_sport_distance_display", JSONObject().put("Ride", "280.7km").put("Run", "23.2km").put("Swim", "6.3km")))
            .put("plan_adherence", JSONObject().put("planned_graded", 10).put("completed", pct / 10).put("missed", 10 - pct / 10).put("completion_pct", pct)
                .put("key_sessions", JSONObject().put("completed", 3).put("missed", 0)))
            .put("hr_zones", JSONObject().put("total_hours", 9.0).put("zones", JSONObject()
                .put("z1", JSONObject().put("hours", 2.0)).put("z2", JSONObject().put("hours", 5.0)).put("z3", JSONObject().put("hours", 1.0))
                .put("z4", JSONObject().put("hours", 0.8)).put("z5", JSONObject().put("hours", 0.2))))
            .put("daily_records", JSONObject().put("by_sport", JSONObject()
                .put("ride", JSONObject().put("best_day", JSONObject().put("date", "2026-12-12").put("distance_display", "160.2km")))))
            .put("pmc", JSONObject().put("window", JSONObject().put("start", JSONObject().put("ctl", 52.1)).put("end", JSONObject().put("ctl", 55.3).put("tsb", -8.2)).put("ctl_change", 3.2)))

        fun sessions(): JSONObject = JSONObject().put("sessions", JSONArray()
            .put(JSONObject().put("date", "2026-12-07").put("sport", "ride").put("duration", "1:12:00"))
            .put(JSONObject().put("date", "2026-12-08").put("sport", "run").put("duration", "58:10"))
            .put(JSONObject().put("date", "2026-12-09").put("sport", "swim").put("duration", "1:05:00"))
            .put(JSONObject().put("date", "2026-12-09").put("sport", "strength").put("duration", "36:00"))
            .put(JSONObject().put("date", "2026-12-10").put("sport", "ride").put("duration", "1:30:00"))
            .put(JSONObject().put("date", "2026-12-11").put("sport", "run").put("duration", "45:00"))
            .put(JSONObject().put("date", "2026-12-12").put("sport", "ride").put("duration", "5:20:00"))
            .put(JSONObject().put("date", "2026-12-13").put("sport", "swim").put("duration", "1:00:00")))

        /** get_daily_metrics der Woche (Felder wie live). */
        fun daily(): JSONObject {
            val hrv = listOf(48.0, 51.0, null, 55.0, 53.0, 47.0, 56.0)
            val rows = JSONArray()
            hrv.forEachIndexed { i, h ->
                rows.put(JSONObject().put("date", START.plusDays(i.toLong()).toString()).put("hrv", h ?: JSONObject.NULL).put("restingHr", 48 + i % 3)
                    .put("sleepDurationMin", 440 + i * 5).put("ctl", 52.0 + i * 0.5).put("hrvBaseline60d", 49.0).put("rhrBaseline60d", 50.0))
            }
            return JSONObject().put("rows", rows)
        }

        /** get_planned_workouts der Folgewoche (Felder wie live, Titel neutral). */
        fun next(): JSONObject = JSONObject().put("sessions", JSONArray()
            .put(JSONObject().put("date", "2026-12-14").put("sport", "Mobility").put("title", "Mobilität").put("targetDurationMin", 10).put("targetLoad", 5).put("status", "planned"))
            .put(JSONObject().put("date", "2026-12-15").put("sport", "Ride").put("title", "Radqualität – 3×12 min Sweet Spot").put("targetDurationMin", 64).put("targetLoad", 72).put("status", "planned"))
            .put(JSONObject().put("date", "2026-12-17").put("sport", "Swim").put("title", "Technikschwimmen – 2.400 m").put("targetDurationMin", 65).put("targetLoad", 65).put("status", "planned"))
            .put(JSONObject().put("date", "2026-12-19").put("sport", "Ride").put("title", "Lange Radgrundlage – 3:45 Std").put("targetDurationMin", 225).put("targetLoad", 159).put("status", "planned"))
            .put(JSONObject().put("date", "2026-12-20").put("sport", "Rest").put("title", "Ruhetag").put("targetDurationMin", 0).put("status", "planned")))

        val PMC: JSONObject = JSONObject().put("ctl", 55.3).put("atl", 63.0).put("tsb", -8.2).put("ramp_rate", 2.1)

        fun allPages() = WeekRecap.pages(week(), null, PMC, START, ctx(), sessions(), daily(), next(), "Langdistanz Musterstadt", LocalDate.parse("2027-06-27"), LocalDate.parse("2026-12-14"))
    }

    @Test fun compareWithLastWeek() {
        assertEquals(3.8, WeekStory.prevHours(ctx(), START)!!, 0.01)
        assertEquals("+13:18 h zur Vorwoche", WeekStory.deltaText(ctx(), START, 17.1))
        assertEquals("−1:00 h", WeekStory.signedH(-1.0))
        assertEquals((13.4 + 4.9 + 3.8 + 14.2) / 4, WeekStory.avg4(ctx(), START)!!, 0.01)
        assertNull(WeekStory.deltaText(null, START, 5.0))
    }

    @Test fun badges() {
        val b = WeekStory.badges(week(), ctx(rideBest = "2026-12-12"), sessions(), START)
        assertEquals("Meiste Stunden seit 11 Wochen", b[0])
        assertTrue(b.toString(), "Plan 100 %" in b)
        assertTrue(b.toString(), "Längste Radfahrt seit 12 Wochen" in b)
        assertTrue(b.toString(), "Jeden Tag aktiv" in b)
        assertTrue(b.toString(), "Swim · Bike · Run" in b)
        // Weniger Stunden als in der Vorwoche: kein Stunden-Abzeichen; Plan unter 100 %: dafür Schlüsseleinheiten
        val few = WeekStory.badges(week(3.0, 80), ctx(), null, START)
        assertTrue(few.toString(), few.none { it.startsWith("Meiste") || it.startsWith("Plan") || it.startsWith("Längste") })
        assertTrue(few.toString(), "Alle Schlüsseleinheiten" in few)
    }

    @Test fun pageOrderAndContent() {
        val p = allPages()
        assertEquals(listOf("week", "days", "sports", "intensity", "highlight", "plan", "sleep", "fitness", "badges", "outlook"), p.map { it.key })
        val wk = p[0]
        assertEquals("17:06", wk.big)
        assertEquals(true, wk.deltaGood)
        val bars = wk.chart as RecapChart.Bars
        assertEquals(8, bars.values.size)
        assertEquals(17.1, bars.values.last(), 0.01)
        assertEquals("7", p.first { it.key == "days" }.big)
        assertEquals("78", p.first { it.key == "intensity" }.big) // (2+5)/9
        val sleep = p.first { it.key == "sleep" }
        assertTrue(sleep.delta!!, sleep.delta!!.startsWith("HRV +3 ms"))
        assertEquals(6, (sleep.chart as RecapChart.Line).values.count { it != null })
        assertTrue(p.first { it.key == "plan" }.lines.any { it.first == "Schlüsseleinheiten" && it.second == "3 von 3" })
    }

    @Test fun heroRankAndStairs() {
        val h = allPages().first { it.key == "week" }.hero!!
        assertEquals("Beste von 12", h.rank)                     // 17,1 h ist die meiste der 12 Wochen
        assertEquals(0, h.stairs!!.you)
        assertEquals("Platz 1 von 12 Wochen", h.stairs!!.caption)
        // mittlere Woche landet auf der dritten Stufe
        val mid = WeekStory.rank(ctx(), START, 8.0)!!
        assertEquals(7, mid.first)
        assertEquals(3, WeekStory.stairs(mid.first, mid.second.size).you)
        assertEquals(2, WeekStory.stairs(5, 12).you)
        // zu wenig Wochen: keine Platzierung
        assertNull(WeekStory.rank(ctx(listOf(3.0, 4.0, 5.0)), START, 5.0))
        // Jahres-Treppe zählt Wochen über ¾, ½, ¼ der besten
        val y = YearRecap.yearStairs(listOf(10.0, 8.0, 6.0, 4.0, 3.0, 2.0, 1.0))!!
        assertEquals(listOf("10,0 h", "2 Wo.", "3 Wo.", "5 Wo."), y.steps)
    }

    @Test fun outlook() {
        val o = WeekStory.outlookPage(next(), "Langdistanz Musterstadt", LocalDate.parse("2027-06-27"), START.plusWeeks(1), LocalDate.parse("2026-12-14"))!!
        assertEquals("6:04", o.big) // 10+64+65+225 Minuten, ohne Ruhetag
        assertEquals(listOf("Di · Radqualität", "Do · Technikschwimmen", "Sa · Lange Radgrundlage"), o.lines.take(3).map { it.first })
        assertEquals("🏁 Langdistanz Musterstadt" to "in 195 Tagen", o.lines.last())
        assertNull(WeekStory.outlookPage(JSONObject(), null, null, START, START))
    }

    @Test fun pastWeekWithoutExtras() {
        // Archiv: keine Schlaf-/PMC-Abfrage, kein Plan – trotzdem Woche, Vergleich und Abzeichen
        val p = WeekRecap.pages(week(), null, null, START, ctx(), null, null, null)
        assertEquals("week", p[0].key)
        assertTrue(p.none { it.key == "outlook" || it.key == "days" })
    }

    @Test fun monthStory() {
        val m = JSONObject(week().toString()).put("weekly_volume", ctx().getJSONArray("weekly_volume"))
            .put("wellness", JSONObject().put("hrv_avg", 52.0).put("rhr_avg", 49.0).put("sleep_avg_hours", 7.4))
        val prev = JSONObject().put("range_totals", JSONObject().put("hours", 20.0)).put("wellness", JSONObject().put("hrv_avg", 49.0))
        val p = WeekStory.monthPages(m, prev, YearMonth.of(2026, 12))
        assertEquals("month", p[0].key)
        assertEquals("−2:54 h zum Vormonat", p[0].delta)
        assertEquals(false, p[0].deltaGood)
        assertTrue(p.map { it.key }.containsAll(listOf("sports", "highlight", "plan", "sleep", "fitness")))
        assertEquals("HRV +3 ms zum Vormonat", p.first { it.key == "sleep" }.delta)
        assertEquals("+3 im Monat", p.first { it.key == "fitness" }.delta)
        assertTrue(WeekStory.monthPages(JSONObject(), null, YearMonth.of(2026, 12)).isEmpty())
        assertEquals(YearMonth.of(2026, 11), WeekStory.defaultMonth(LocalDate.parse("2026-12-03")))
        assertEquals(YearMonth.of(2026, 12), WeekStory.defaultMonth(LocalDate.parse("2026-12-14")))
    }

    @Test fun weekShareCarriesBadgesAndDelta() {
        val w = WeekShareBuilder.build(week(), sessions(), null, PMC, START, ctx = ctx(rideBest = "2026-12-12"))!!
        assertEquals("+13:18 h zur Vorwoche", w.delta)
        assertTrue(w.badges.size >= 3)
        assertTrue(ShareStudio.captionWeek(w).contains("★ Meiste Stunden seit 11 Wochen"))
    }

    @Test fun notificationHasShareAction() {
        val m = health.athletedata.app.notify.NotificationPlanner.recap(allPages())!!
        assertEquals("recap", m.open)
        assertEquals("recap_share", m.shareOpen)
        assertTrue(m.text, m.text.contains("+13:18 h zur Vorwoche"))
    }

    @Test fun englishTexts() {
        I18n.lang = "en"
        try {
            val p = allPages()
            assertEquals("+13:18 h vs last week", p[0].delta)
            assertEquals("Up next · next week", p.last().kicker)
            assertNotNull(p.first { it.key == "badges" }.lines.firstOrNull { it.second == "Most hours in 11 weeks" })
        } finally { I18n.lang = "de" }
    }
}
