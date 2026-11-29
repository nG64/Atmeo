package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SwimBestsTest {
    private fun swim() = SwimBests.parse(JSONObject(javaClass.classLoader!!.getResource("swim_detail.json")!!.readText()))!!

    @Test fun bestsFromLengths() {
        val s = swim()
        assertEquals(102.0, SwimBests.bestIn(s, 100)!!, 0.01)   // 50 + 52, nicht der Fehlmess-Sprint
        assertEquals(232.0, SwimBests.bestIn(s, 200)!!, 0.01)   // 4 × 58 schlägt die ersten 4 aus dem 400er
        assertEquals(508.0, SwimBests.bestIn(s, 400)!!, 0.01)
        assertNull(SwimBests.bestIn(s, 800))
        assertNull(SwimBests.bestIn(s, 125))
    }

    @Test fun summaryAndCss() {
        val sum = SwimBests.summary(listOf(swim(), swim().copy(date = "2026-01-10")), LocalDate.parse("2026-11-29"), 2, 2)
        assertEquals(400, sum.longest90!!.distM)
        assertEquals(138.0, sum.css!!, 0.01)
        assertEquals("2026-11-22", sum.best90[100]!!.date)
        assertEquals(1300, sum.longestSession!!.distM)
    }

    @Test fun roundTripAndYards() {
        val s = swim()
        assertEquals(s, SwimBests.Swim.fromJson(s.toJson()))
        val yd = JSONObject("""{"activity":{"sportType":"Swim","poolLengthMeters":22.86,"poolLengths":["#1 freestyle 20.0s 1:20/100yd"]}}""")
        assertNull(SwimBests.parse(yd))
        assertNull(SwimBests.parse(JSONObject("""{"activity":{"sportType":"Run"}}""")))
    }
}
