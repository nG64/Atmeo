package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeasonTest {
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()

    @Test fun parsesGoalFromCoachMemory() {
        val g = Season.parseGoal(JSONObject(res("goals.json")))
        assertEquals("Langdistanz Musterstadt", g.name)
        assertEquals("Langdistanz-Triathlon", g.type)
        assertEquals(LocalDate.of(2027, 8, 1), g.date)
        assertEquals(95.0, g.targetCtl!!, 0.01)
    }

    /** Muss exakt die Phasen der athletedata-App ergeben. */
    @Test fun phasesMatchAthletedataApp() {
        val p = Season.phases(LocalDate.of(2027, 8, 1), LocalDate.of(2026, 11, 23)).associate { it.phase to (it.start to it.end) }
        assertEquals(LocalDate.of(2026, 11, 23) to LocalDate.of(2027, 5, 9), p[Phase.BASE])
        assertEquals(LocalDate.of(2027, 5, 10) to LocalDate.of(2027, 7, 4), p[Phase.BUILD])
        assertEquals(LocalDate.of(2027, 7, 5) to LocalDate.of(2027, 7, 18), p[Phase.PEAK])
        assertEquals(LocalDate.of(2027, 7, 19) to LocalDate.of(2027, 7, 25), p[Phase.TAPER])
        assertEquals(LocalDate.of(2027, 7, 26) to LocalDate.of(2027, 8, 1), p[Phase.RACE])
    }

    @Test fun targetCurve() {
        val s = Season("Langdistanz Musterstadt", null, LocalDate.of(2027, 8, 1), 105.0, LocalDate.of(2026, 11, 23), 60.3, emptyList(), emptyMap())
        assertEquals(60.3, s.targetAt(LocalDate.of(2026, 11, 23)), 0.01)
        assertEquals(105.0, s.targetAt(LocalDate.of(2027, 7, 18)), 0.01)
        assertEquals(105.0 * 0.88, s.targetAt(LocalDate.of(2027, 8, 1)), 0.01)
    }
}
