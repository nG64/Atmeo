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

/** Rennen aller Sportarten: Schnellauswahl, Erkennung, Schätzung und alle kommenden Rennen (Beispielwerte). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RacesTest {
    @Before fun de() { I18n.lang = "de" }

    @Test fun presetsForEverySport() {
        assertEquals(listOf("tri", "run", "ride", "swim"), RaceDistances.sports.map { it.first })
        RaceDistances.sports.forEach { (k, _) -> RaceDistances.presetsFor(k).forEach { assertEquals(k, it.d.sport) } }
        assertEquals("Laufen 21,1 km", RaceDistances.presetsFor("run")[2].d.text)
        assertEquals("1,9 / 90 / 21,1 km", RaceDistances.presetsFor("tri")[2].d.text)
    }

    @Test fun detectSingleSport() {
        assertEquals(21.1, RaceDistances.detect("City Half Marathon", null)!!.runKm, 0.01)
        assertEquals("run", RaceDistances.detect("Stadtlauf Halbmarathon", null)!!.sport)
        assertEquals("ride", RaceDistances.detect("Jedermann Radrennen", "115 km")!!.sport)
        assertNull(RaceDistances.detect("Radmarathon Musterberg", null))          // kein Laufmarathon
        assertEquals("ride", RaceDistances.detect("Radmarathon Musterberg", "160 km")!!.sport)
        assertEquals("swim", RaceDistances.detect("Seequerung Freiwasser", "3,5 km")!!.sport)
        // Triathlon bleibt Triathlon
        assertEquals("tri", RaceDistances.detect("Triathlon Mitteldistanz", null)!!.sport)
        assertEquals("tri", RaceDistances.detect("Ironman 70.3", null)!!.sport)
        // Mehrere km-Angaben ohne Triathlon-Muster: lieber nichts raten
        assertNull(RaceDistances.detect("Volkslauf", "5 km oder 10 km"))
        assertEquals(10, RaceReport.expectedDays(Race("Marathon", LocalDate.parse("2027-04-10"), "B", null)))
    }

    private fun inputs(d: Distances) = TriEstimate.Inputs(swimCssSecPer100 = 105.0, ftpWatts = 250.0, weightKg = 72.0,
        runLowSec = 5700.0, runHighSec = 6000.0, swimKm = d.swimKm, bikeKm = d.bikeKm, runKm = d.runKm, climbM = 0.0)

    @Test fun estimateSingleSport() {
        val run = TriEstimate.estimate(inputs(Distances(0.0, 0.0, 21.1)))!!
        assertEquals(listOf("run"), run.legs.map { it.key })
        assertEquals(5700.0, run.total.low, 1.0)                    // reiner Lauf: kein Ermüdungszuschlag
        val ride = TriEstimate.estimate(inputs(Distances(0.0, 100.0, 0.0)))!!
        assertEquals(listOf("ride"), ride.legs.map { it.key })
        assertNull(RaceFuel.plan(ride, 20.0))                          // Verpflegungsplan nur für Triathlon
        // Für ein Laufrennen braucht es keine Schwimm-Pace oder FTP
        assertNotNull(TriEstimate.estimate(inputs(Distances(0.0, 0.0, 10.0)).copy(swimCssSecPer100 = null, ftpWatts = null)))
        val tri = TriEstimate.estimate(inputs(Distances(1.9, 90.0, 21.1)))!!
        assertEquals(listOf("swim", "t1", "ride", "t2", "run"), tri.legs.map { it.key })
    }

    @Test fun upcomingRacesIncludeLaterOnes() {
        fun g(name: String, date: String, prio: String) = JSONObject().put("goal_type", "race").put("race_name", name).put("race_date", date).put("priority", prio)
        val ctx = JSONObject().put("goals", JSONArray()
            .put(g("Stadtlauf", "2027-04-11", "B")).put(g("Langdistanz Musterstadt", "2027-07-04", "A"))
            .put(g("Herbstmarathon", "2027-10-03", "B")).put(g("Radmarathon", "2027-08-22", "C")))
        val goal = Season.parseGoal(ctx)
        assertEquals("Langdistanz Musterstadt", goal.name)
        assertEquals(setOf("Stadtlauf", "Herbstmarathon", "Radmarathon"), goal.others.map { it.name }.toSet())
        assertTrue(goal.others.any { it.date.isAfter(goal.date) })
        assertFalse(Progress.raceTargets("City Half Marathon", null).containsKey("swim"))
    }
}
