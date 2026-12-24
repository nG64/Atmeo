package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TriEstimateTest {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())

    private fun longDistance() = TriEstimate.estimate(TriEstimate.Inputs(98.0, 248.0, 76.0, 11885.0, 13960.0, 3.8, 180.0, 42.2, 1200.0))!!

    @Test fun plausibleLongDistance() {
        val r = longDistance()
        r.legs.forEach { println("${it.label}: ${TriEstimate.hm(it.time.low)}–${TriEstimate.hm(it.time.high)} · ${it.detail}") }
        println("Gesamt: ${TriEstimate.hm(r.total.low)}–${TriEstimate.hm(r.total.high)}")
        val swim = r.legs.first { it.key == "swim" }.time
        assertTrue(swim.low / 60 in 65.0..80.0)
        val bike = r.legs.first { it.key == "ride" }.time
        assertTrue("Rad ${bike.low / 3600}", bike.low / 3600 in 5.5..7.5 && bike.high / 3600 in 6.0..8.0)
        assertTrue(r.total.low / 3600 in 10.5..13.0)
        assertTrue(r.total.high / 3600 in 12.0..15.0)
    }

    @Test fun needsAllInputs() {
        assertNull(TriEstimate.estimate(TriEstimate.Inputs(null, 248.0, 76.0, 1.0, 2.0, 3.8, 180.0, 42.2, 0.0)))
    }

    @Test fun speedModel() {
        // ca. 200 W auf flacher Strecke → um 33 km/h
        val kmh = TriEstimate.speed(200.0, 78.0) * 3.6
        assertTrue("$kmh", kmh in 30.0..36.0)
    }

    @Test fun parsesHms() {
        assertEquals(11885.0, TriEstimate.parseHms("3h18m05s")!!, 0.1)
        assertEquals(2720.0, TriEstimate.parseHms("45m20s")!!, 0.1)
    }

    @Test fun structuredGoalsWithPrepRace() {
        val g = Season.parseGoal(json("goals_structured.json"))
        assertEquals("Langdistanz Musterstadt", g.name)
        assertEquals(105.0, g.targetCtl!!, 0.01)
        assertEquals("Langdistanz-Triathlon", g.type)
        assertEquals(LocalDate.parse("2027-08-01"), g.date)
        assertEquals(listOf("Volkstriathlon Musterstadt"), g.others.map { it.name })
        assertEquals(11.0 to 13.0, g.goalHours)
    }

    @Test fun memoryOnlyStillWorks() {
        val g = Season.parseGoal(json("goals.json"))
        assertTrue(g.name != null)
    }

    @Test fun detectsDistances() {
        assertEquals(Distances(0.8, 40.0, 10.0), RaceDistances.detect("Volkstriathlon", "Strecke 0,8/40/10 km"))
        assertEquals(Distances(1.5, 40.0, 10.0), RaceDistances.detect("Stadttriathlon", "Olympische Distanz"))
        assertEquals(Distances(3.8, 180.0, 42.2), RaceDistances.detect("Langdistanz Musterstadt", null))
        assertNull(RaceDistances.detect("Irgendein Triathlon", "in der Stadt"))
        assertEquals("0,8 / 40 / 10 km", Distances(0.8, 40.0, 10.0).text)
    }

    @Test fun shortRaceEstimate() {
        val run = RaceDistances.runFromPerf(json("perf.json"), 10.0)!!
        assertEquals(2702.0 * 0.96, run.first, 1.0)
        val r = TriEstimate.estimate(TriEstimate.Inputs(98.0, 248.0, 76.0, run.first, run.second, 0.8, 40.0, 10.0, 200.0))!!
        r.legs.forEach { println("${it.label}: ${TriEstimate.hm(it.time.low)}–${TriEstimate.hm(it.time.high)} · ${it.detail}") }
        println("Gesamt: ${TriEstimate.hm(r.total.low)}–${TriEstimate.hm(r.total.high)}")
        assertTrue(r.total.low / 3600 in 1.8..2.6)
        assertTrue(r.assumptions[1], r.assumptions[1].startsWith("Rad: 80–88 %"))
    }
}
