package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnalysisTest {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())

    @Test fun intensityOverall() {
        val i = Analysis.intensity(json("analysis_intensity.json"))!!
        assertEquals(78, i.easy); assertEquals(4, i.weeks.size)
        assertEquals(17, i.measured); assertEquals(19, i.total)
        assertFalse(i.lowCoverage)
        assertEquals(Analysis.Tone.GOOD, i.verdict!!.tone)
    }

    @Test fun intensityLowCoverageHasNoVerdict() {
        // Form wie live: overall null, nur gemessene Wochen
        val o = JSONObject("""{"overall":null,"weekly":[{"week_start":"2026-11-30","easy_pct":52,"moderate_pct":38,"hard_pct":10,"hours":3.7,"sessions":3,"eligible_sessions":3},
            {"week_start":"2026-12-07","easy_pct":99,"moderate_pct":1,"hard_pct":0,"hours":5.4,"sessions":3,"eligible_sessions":3}],
            "excluded":{"non_endurance_sessions":4,"endurance_sessions_without_zone_data":14},"status":"low_coverage"}""")
        val i = Analysis.intensity(o)!!
        assertNull(i.easy); assertNull(i.verdict)
        assertEquals(6, i.measured); assertEquals(20, i.total); assertTrue(i.lowCoverage)
    }

    @Test fun intensityVerdicts() {
        assertEquals(Analysis.Tone.WARN, Analysis.verdict(60, 30, 10).tone)   // Grauzone
        assertEquals(Analysis.Tone.WARN, Analysis.verdict(70, 15, 15).tone)   // zu wenig locker
        assertEquals(Analysis.Tone.OK, Analysis.verdict(98, 2, 0).tone)       // kaum hart
        assertEquals(Analysis.Tone.GOOD, Analysis.verdict(80, 12, 8).tone)
    }

    @Test fun balance() {
        val b = Analysis.balance(json("analysis_balance.json"))!!
        assertEquals(1.08, b.acwr!!, 0.001)
        assertEquals("ride", b.split.first().first)
        assertEquals(28, b.daily.size)
        assertTrue(b.mixed)
        assertEquals(Analysis.Tone.GOOD, b.verdict!!.tone)
        assertEquals(0, Analysis.acwrZone(0.5)); assertEquals(2, Analysis.acwrZone(1.4)); assertEquals(3, Analysis.acwrZone(1.7))
        // Hohe Gleichförmigkeit wird angemerkt
        val mono = json("analysis_balance.json").apply { getJSONObject("current").put("monotony", 2.4) }
        assertEquals(Analysis.Tone.WARN, Analysis.balance(mono)!!.verdict!!.tone)
    }

    @Test fun efficiency() {
        val e = Analysis.efficiency(json("analysis_efficiency.json"))
        assertEquals(listOf("ride", "run"), e.map { it.sport })
        assertEquals(12, e[0].weeks.size)
        assertEquals(Analysis.Tone.GOOD, Analysis.efVerdict(e[0]).tone)
        // Lauf: 5 Schläge ruhiger → Hinweis auf verzerrten Vergleich
        assertTrue(Analysis.efVerdict(e[1]).text.contains("5"))
        // Rückgang bei deutlich ruhigerem Puls wird nicht als Warnung gezeigt
        val down = e[0].copy(label = "declining", changePct = -10.8, hrShift = -7.0)
        assertEquals(Analysis.Tone.OK, Analysis.efVerdict(down).tone)
    }

    @Test fun goalValues() {

        assertEquals(250.0, Analysis.parseGoalValue(Analysis.GoalMetric.FTP, "250 W")!!, 0.0)
        assertEquals(1350.0, Analysis.parseGoalValue(Analysis.GoalMetric.K5, "22:30")!!, 0.0)
        assertEquals(6300.0, Analysis.parseGoalValue(Analysis.GoalMetric.HALF, "1:45")!!, 0.0)
        assertEquals(10800.0, Analysis.parseGoalValue(Analysis.GoalMetric.MARA, "sub 3:00:00")!!, 0.0)
        assertEquals(1443.0, Analysis.parseGoalValue(Analysis.GoalMetric.K5, "24m03s")!!, 0.0)
        assertNull(Analysis.parseGoalValue(Analysis.GoalMetric.FTP, "viel"))
        assertEquals("1:45:00", Analysis.formatGoalValue(Analysis.GoalMetric.HALF, 6300.0))
        assertEquals("22:30", Analysis.formatGoalValue(Analysis.GoalMetric.K5, 1350.0))
    }

    @Test fun goalCheck() {

        val rc = JSONObject("""{"current_value_check":{"ride":{"ftp_watts":215,"best_20min_power_watts":227}},
            "pmc_status":{"ctl":60.5,"fitness_trend":"falling"},"training_trends_28d":{"training":{"total_duration_minutes":1872}}}""")
        val r = Analysis.goalCheck(Analysis.GoalMetric.FTP, 200.0, 220.0, 12, rc)
        assertEquals(Analysis.Realism.REALISTIC, r.realism)
        assertEquals(7.8, r.hoursPerWeek!!, 0.01)
        assertEquals(2, r.evidence.size)
        assertEquals(Analysis.Realism.AMBITIOUS, Analysis.goalCheck(Analysis.GoalMetric.FTP, 200.0, 230.0, 10, null).realism)
        assertEquals(Analysis.Realism.UNLIKELY, Analysis.goalCheck(Analysis.GoalMetric.FTP, 200.0, 280.0, 8, null).realism)
        assertEquals(Analysis.Realism.DONE, Analysis.goalCheck(Analysis.GoalMetric.K10, 2900.0, 3000.0, 8, null).realism)
        // 10 km 50:00 → 48:00 in 12 Wochen = 4 % → 0,33 %/Woche: ehrgeizig
        assertEquals(Analysis.Realism.AMBITIOUS, Analysis.goalCheck(Analysis.GoalMetric.K10, 3000.0, 2880.0, 12, null).realism)
    }

    @Test fun raceResults() {
        val text = """Account holder: Alex Muster. No entry below carries their surname.

Kim Beispiel — IRONMAN (ironman) [NOT the account holder: another finisher]
Finish: 8:06:22
Placement: overall 1, gender 1, MPRO 1
Splits:
  Swim: 0:47:50 (pos 5)
  T1: 0:03:06
  Bike: 4:31:28 (pos 1)
  T2: 0:02:12
  Run: 2:41:46 (pos 1)
Source: https://example.org/results"""
        val r = Analysis.results(text)
        assertEquals(1, r.size)
        val e = r[0]
        assertEquals("Kim Beispiel", e.name); assertEquals("ironman", e.provider); assertTrue(e.otherAthlete)
        assertEquals("8:06:22", e.finish)
        assertEquals(listOf("overall" to "1", "gender" to "1", "MPRO" to "1"), e.placement)
        assertEquals(5, e.splits.size); assertEquals(5, e.splits[0].pos); assertNull(e.splits[1].pos)
        assertNotNull(e.source)
        assertTrue(Analysis.results("No results found for that name.").isEmpty())
    }

    @Test fun covered() {
        assertTrue(Analysis.resultsCovered("IRONMAN 70.3 Musterstadt"))
        assertTrue(Analysis.resultsCovered("HYROX Berlin"))
        assertTrue(Analysis.resultsCovered("BMW Berlin Marathon"))
        assertFalse(Analysis.resultsCovered("Stadtlauf Musterstadt"))
        assertFalse(Analysis.resultsCovered("Musterstadt Marathon"))
    }
}
