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
        assertEquals(LocalDate.of(2027, 7, 4), g.date)
        assertEquals(100.0, g.targetCtl!!, 0.01)
    }

    /** Muss exakt die Phasen der athletedata-App ergeben. */
    @Test fun phasesMatchAthletedataApp() {
        val p = Season.phases(LocalDate.of(2027, 7, 4), LocalDate.of(2026, 11, 23)).associate { it.phase to (it.start to it.end) }
        assertEquals(LocalDate.of(2026, 11, 23) to LocalDate.of(2027, 4, 11), p[Phase.BASE])
        assertEquals(LocalDate.of(2027, 4, 12) to LocalDate.of(2027, 6, 6), p[Phase.BUILD])
        assertEquals(LocalDate.of(2027, 6, 7) to LocalDate.of(2027, 6, 20), p[Phase.PEAK])
        assertEquals(LocalDate.of(2027, 6, 21) to LocalDate.of(2027, 6, 27), p[Phase.TAPER])
        assertEquals(LocalDate.of(2027, 6, 28) to LocalDate.of(2027, 7, 4), p[Phase.RACE])
    }

    @Test fun targetCurve() {
        val s = Season("Langdistanz Musterstadt", null, LocalDate.of(2027, 7, 4), 110.0, LocalDate.of(2026, 11, 23), 75.1, emptyList(), emptyMap())
        assertEquals(75.1, s.targetAt(LocalDate.of(2026, 11, 23)), 0.01)
        assertEquals(110.0, s.targetAt(LocalDate.of(2027, 6, 20)), 0.01)
        assertEquals(110.0 * 0.88, s.targetAt(LocalDate.of(2027, 7, 4)), 0.01)
    }
}
