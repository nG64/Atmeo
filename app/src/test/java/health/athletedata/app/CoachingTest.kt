package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoachingTest {
    @Before fun de() { I18n.lang = "de" }

    companion object {
        val today: LocalDate = LocalDate.parse("2027-07-28")
        val race = Race("Langdistanz Musterstadt", LocalDate.parse("2027-08-01"), "A", "Langdistanz-Triathlon")

        /** 28 Tage: drei normale Wochen mit 100 Last/Tag, dann eine ruhige Woche mit 50. */
        fun daily(): JSONObject {
            val rows = JSONArray()
            for (i in 28 downTo 1) {
                val d = today.minusDays(i.toLong())
                rows.put(JSONObject().put("date", d.toString()).put("dailyLoad", if (i <= 7) 50 else 100).put("ctl", 80).put("atl", if (i == 1) 60 else 90))
            }
            return JSONObject().put("rows", rows)
        }

        fun plan(): JSONObject = JSONObject().put("sessions", JSONArray()
            .put(JSONObject().put("date", "2027-07-29").put("sport", "Swim").put("targetDurationMin", 30).put("status", "planned"))
            .put(JSONObject().put("date", "2027-07-30").put("sport", "Ride").put("targetDurationMin", 45).put("status", "planned")))

        /** Intervall-Einheit: 10 min ein, 4 × 5 min @ 240–255 W mit 3 min Pause, 10 min aus. */
        fun intervalSession(): JSONObject = JSONObject().put("sport", "Ride").put("date", "2027-07-27").put("workoutBlocks", JSONObject().put("blocks", JSONArray()
            .put(JSONObject().put("kind", "warmup").put("durationSec", 600))
            .put(JSONObject().put("kind", "interval").put("repeats", 4)
                .put("work", JSONObject().put("durationSec", 300).put("targetPowerWatts", JSONArray().put(240).put(255)))
                .put("rest", JSONObject().put("durationSec", 180)))
            .put(JSONObject().put("kind", "cooldown").put("durationSec", 600))))

        fun intervalStream(): JSONObject {
            val watts = listOf(250, 252, 245, 228)
            val lines = JSONArray()
            var t = 0
            while (t <= 600 + 4 * 480 + 600) {
                val inWork = t >= 600 && t < 600 + 4 * 480 && (t - 600) % 480 < 300
                val w = if (inWork) watts[(t - 600) / 480] else 140
                lines.put("t=$t ${w}W hr140 30.0km/h"); t += 5
            }
            return JSONObject().put("stream", JSONObject().put("samples", lines))
        }
    }

    @Test fun raceWeek() {
        assertTrue(RaceWeek.active(race.date, today))
        assertFalse(RaceWeek.active(race.date, today.minusDays(10)))
        val tp = RaceWeek.taper(daily(), plan(), race.date, today)
        assertEquals(-50.0, tp.loadChangePct!!, 0.5)
        assertTrue(tp.loadOk == true)
        assertTrue("TSB ${tp.tsbRaceDay}", tp.tsbRaceDay!! > 15)
        assertEquals(listOf(760, 760), RaceWeek.carbLoading(race.date, 76.0).map { it.second })
        assertEquals(RaceWeek.Kind.TRI, RaceWeek.kind(race))
        assertEquals(RaceWeek.Kind.RUN, RaceWeek.kind(Race("Stadtmarathon", race.date, "A", null)))
        val tl = RaceWeek.timeline(LocalTime.of(6, 30), race, 76.0)
        assertEquals(LocalTime.of(3, 15), tl.first().first)
        assertTrue(tl[1].second.contains("150 g"))
        assertTrue(RaceWeek.defaultItems(race).any { it.id == "wetsuit" })
    }

    @Test fun trainingFuel() {
        val start = java.time.ZonedDateTime.of(2027, 7, 24, 8, 0, 0, 0, ZoneId.of("Europe/Berlin")).toEpochSecond()
        val act = JSONObject().put("date", "2027-07-24").put("sportType", "Ride").put("elapsedSec", 3 * 3600 + 600).put("startTimeSec", start)
        val log = JSONObject().put("entries", JSONArray()
            .put(JSONObject().put("date", "2027-07-24").put("description", "2 Gels").put("loggedAt", "2027-07-24T07:30:00Z").put("carbsGrams", 50))
            .put(JSONObject().put("date", "2027-07-24").put("description", "Riegel während der Ausfahrt").put("loggedAt", "2027-07-24T17:00:00Z").put("carbsGrams", 40).put("waterMl", 1500))
            .put(JSONObject().put("date", "2027-07-24").put("description", "Abendessen").put("loggedAt", "2027-07-24T17:30:00Z").put("carbsGrams", 120)))
        val e = TrainingFuel.eval(act, log)!!
        // Rouvy liefert die Dauer nur als Text
        val sec = act.getInt("elapsedSec")
        val text = JSONObject(act.toString()).put("elapsedSec", JSONObject.NULL).put("durationDisplay", "${sec / 3600}h${"%02d".format(sec / 60 % 60)}m${"%02d".format(sec % 60)}s")
        assertEquals(e, TrainingFuel.eval(text, log))
        assertEquals(90.0, e.carbs, 0.01)
        assertEquals(28.0, e.carbsPerHour, 1.0)
        assertEquals(60 to 90, e.targetLo to e.targetHi)
        assertFalse(e.onTarget)
        assertEquals(60, e.next)                          // nicht unter die Untergrenze
        assertNull(TrainingFuel.eval(act.put("elapsedSec", 3000), log))
    }

    @Test fun carbLevel() {
        assertEquals(Nutrition.CarbLevel.LOW, Nutrition.carbLevel(0.0, 45.0).first)
        val (lv, g, why) = Nutrition.carbLevel(45.0, 240.0)
        assertEquals(Nutrition.CarbLevel.HIGH, lv); assertEquals(8, g); assertTrue(why)
        assertEquals(5, Nutrition.carbLevel(90.0, 0.0).second)
        assertEquals(6, Nutrition.carbLevel(45.0, 60.0, nextDayHard = true).second)
    }

    @Test fun intervals() {
        val r = Intervals.compare(intervalSession(), intervalStream(), 250.0, (600 + 4 * 480 + 600).toDouble())!!
        assertEquals(4, r.reps.size)
        assertEquals(3, r.hits)                            // die letzte mit 228 W liegt darunter
        assertTrue(r.fade!! < -5)
        assertTrue(r.label.startsWith("4 × 5 min @ 240–255 W"))
        // Dauer passt nicht zum Plan → kein Vergleich
        assertNull(Intervals.compare(intervalSession(), intervalStream(), 250.0, 7200.0))
    }

    @Test fun yearAgoAndMonth() {
        val now = JSONObject().put("range_totals", JSONObject().put("hours", 11.3).put("sessions", 9)
            .put("by_sport", JSONObject().put("Ride", 8.0).put("Run", 2.3).put("Swim", 1.0))
            .put("by_sport_distance_display", JSONObject().put("Ride", "240.0km").put("Run", "22.0km")))
            .put("pmc", JSONObject().put("window", JSONObject().put("start", JSONObject().put("ctl", 63)).put("end", JSONObject().put("ctl", 71))))
            .put("plan_adherence", JSONObject().put("planned_graded", 10).put("completion_pct", 84))
            .put("wellness", JSONObject().put("sleep_avg_hours", 7.0))
            .put("weekly_volume", JSONArray().put(JSONObject().put("hours", 10.0)).put(JSONObject().put("hours", 12.0)))
        val then = JSONObject().put("range_totals", JSONObject().put("hours", 9.2).put("by_sport_distance_display", JSONObject().put("Ride", "200.0km")))
            .put("pmc", JSONObject().put("window", JSONObject().put("end", JSONObject().put("ctl", 58))))
        val y = Compare.yearAgo(now, then)!!
        assertEquals(262.0, y.kmNow!!, 0.1)
        assertEquals("+23", Compare.page(y, 48).big)
        assertNull(Compare.yearAgo(now, JSONObject()))
        val food = JSONObject().put("weekly_summaries", JSONArray()
            .put(JSONObject().put("week_start", "2026-11-02").put("days_logged", 5).put("avg_kcal_per_logged_day", 3000).put("avg_protein_g", 130).put("avg_carbs_g", 320))
            .put(JSONObject().put("week_start", "2026-11-09").put("days_logged", 1).put("avg_kcal_per_logged_day", 1800).put("avg_protein_g", 70).put("avg_carbs_g", 200)))
        val d = MonthReport.data(java.time.YearMonth.of(2026, 11), now, food, 76.0)!!
        assertEquals(2800.0, d.kcal!!, 0.1)                 // nach Tagen gewichtet
        assertEquals(84, d.planPct)
        assertTrue(MonthReport.summaryText(d).contains("Fitness +8"))
        assertEquals(java.time.YearMonth.of(2026, 10), MonthReport.defaultMonth(LocalDate.parse("2026-11-03")))
    }

    @Test fun nutritionTrend() {
        val food = JSONObject().put("weekly_summaries", JSONArray()
            .put(JSONObject().put("week_start", "2026-11-23").put("days_logged", 4).put("avg_kcal_per_logged_day", 2800).put("avg_protein_g", 130).put("avg_carbs_g", 330)))
        val rows = (0 until 7).map { JSONObject().put("date", LocalDate.parse("2026-11-23").plusDays(it.toLong()).toString()).put("burnKcal", 3000).put("weight", 76.0) }
        val tr = Nutrition.trend(food, rows, 8, LocalDate.parse("2026-11-30"))
        assertEquals(8, tr.size)
        val w = tr.first { it.start == LocalDate.parse("2026-11-23") }
        assertEquals(-200.0, w.balance!!, 0.1)
        assertFalse(w.thin)
        assertNotNull(tr.last())
    }
}
