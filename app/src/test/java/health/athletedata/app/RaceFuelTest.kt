package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RaceFuelTest {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private val long = TriEstimate.estimate(TriEstimate.Inputs(98.0, 248.0, 76.0, 11885.0, 13960.0, 3.8, 180.0, 42.2, 1200.0))!!

    @Test fun longDistancePlan() {
        val p = RaceFuel.plan(long, 20.0, products = Fueling.Settings("Maltodextrin", "60", "Salztablette", "300").products)!!
        p.phases.forEach { println("${it.title} ${it.rate} ${it.lines}") }
        println("${p.carbsG} g · ${p.fluidL} l · ${p.sodiumMg} mg · ${p.basis}")
        val ride = p.phases.first { it.key == "ride" }
        // ~163 W bei 248 W FTP: Verbrauch ≈ 90 g/h, mehr empfiehlt der Plan nie
        assertEquals("90 g/h", ride.rate)
        // Mit weniger Leistung (200 W FTP) sinkt der Verbrauch unter die 90er-Grenze
        val easier = TriEstimate.estimate(TriEstimate.Inputs(98.0, 200.0, 76.0, 11885.0, 13960.0, 3.8, 180.0, 42.2, 1200.0))!!
        println("Watt ${long.bikeWatts} / ${easier.bikeWatts}")
        assertEquals("75 g/h", RaceFuel.plan(easier, 20.0)!!.phases.first { it.key == "ride" }.rate)
        assertEquals("60 g/h", p.phases.first { it.key == "run" }.rate)
        assertTrue(p.carbsG in 700..900)
        assertTrue(p.fluidL in 5.0..9.0)
        assertTrue(ride.lines.any { it.contains("× Maltodextrin") })
        assertTrue(p.basis.startsWith("76 kg"))
    }

    @Test fun heatMeansMoreFluidAndSalt() {
        val cool = RaceFuel.plan(long, 12.0)!!; val hot = RaceFuel.plan(long, 30.0)!!
        assertTrue(hot.fluidL > cool.fluidL + 1)
        assertTrue(hot.sodiumMg > cool.sodiumMg)
        assertEquals(cool.carbsG, hot.carbsG)
    }

    @Test fun shortRaceIsSmallAndWithoutSalt() {
        val run = RaceDistances.runFromPerf(json("perf.json"), 10.0)!!
        val e = TriEstimate.estimate(TriEstimate.Inputs(98.0, 248.0, 76.0, run.first, run.second, 0.8, 40.0, 10.0, 200.0))!!
        val p = RaceFuel.plan(e, 20.0)!!
        println(p.short)
        assertTrue(p.carbsG in 50..150)
        assertTrue(p.sodiumMg in 1..2000)
        assertEquals("30 g/h", p.phases.first { it.key == "run" }.rate)
    }

    @Test fun sweatTestsAdjustFluid() {
        val base = RaceFuel.plan(long, 20.0)!!
        // Heavy sweater: doppelt so viel wie das Modell
        val t = RaceFuel.SweatTest("2026-11-20", "Lange Ausfahrt", RaceFuel.modelSweat(600.0, 18.0) * 1.6, 18.0, 600.0)
        val p = RaceFuel.plan(long, 20.0, listOf(t))!!
        assertTrue(p.fluidL > base.fluidL)
        assertTrue(p.sweatMeasured)
        assertEquals(1.6, RaceFuel.personalFactor(listOf(t))!!, 0.01)
    }

    @Test fun sweatRateAndMatching() {
        assertEquals(1.0, RaceFuel.SweatTest.rate(76.0, 75.2, 0.7, 1.5)!!, 0.001)
        assertNull(RaceFuel.SweatTest.rate(76.0, 75.0, 0.5, 0.1))
        val w = listOf(1000L to 76.4, 3000L to 76.2, 3000L + 3600 + 600 to 75.5, 20000L to 75.9)
        assertEquals(76.2 to 75.5, RaceFuel.match(w, 3600, 3600))
        assertNull(RaceFuel.match(w, 50000, 3600))
        val wi = RaceFuel.weighIns(JSONObject("""{"measurements":[{"date":"2026-11-15T06:30:00.000Z","weight_kg":76.25},{"date":"x","weight_kg":70}]}"""))
        assertEquals(1, wi.size)
    }

    @Test fun dayTemperature() {
        val j = JSONObject("""{"daily":{"time":["2026-07-04","2026-07-05"],"temperature_2m_max":[27.0,30.0],"temperature_2m_min":[15.0,18.0]}}""")
        assertEquals(26.0, RaceFuel.dayTemp(j, "2026-07-05")!!, 0.01)
        assertNull(RaceFuel.dayTemp(j, "2026-07-06"))
        assertNotNull(RaceFuel.dayTemp(j, "2026-07-04"))
    }
}
