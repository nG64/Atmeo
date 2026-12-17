package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SwimWaveTest {
    private fun act(pool: Int, dist: Int, vararg lines: String) = JSONObject().put("sportType", "Swim").put("poolLengthMeters", pool)
        .put("distanceMeters", dist).put("poolLengths", JSONArray(lines.toList()))

    @Test fun skipsRestsAndMisreads() {
        val a = act(50, 400,
            "#1 freestyle 52.0s 1:44/100m 24str swolf76 cad27",
            "#2 freestyle 55.0s 1:50/100m 25str swolf80 cad27",
            "#3 rest 20.0s",
            "#4 breaststroke 66.0s 2:12/100m 36str swolf102 cad33",
            "#5 no distance 190.0s",
            "#6 breaststroke 9.0s 0:18/100m 5str swolf14 cad34",      // Wandberührung
            "#7 breaststroke 6.0s 4str swolf10 cad40",                 // ohne Pace
            "#8 backstroke 58.0s 1:56/100m 28str swolf86 cad28",
            "#9 freestyle 27.0s 0:54/100m 13str swolf40 cad26",        // halbe Bahn
            "#10 freestyle 50.0s 1:40/100m 23str swolf73 cad28 false-turn?")
        val tr = SwimWave.parse(a)!!
        assertEquals(listOf("freestyle", "freestyle", "breaststroke", "backstroke"), tr.lengths.map { it.stroke })
        assertEquals(104.0, tr.lengths[0].per100, 0.01)
        assertEquals(400, tr.strokes.sumOf { it.second })            // Meter je Lage ergeben die Gesamtstrecke
        assertEquals("freestyle", tr.strokes.first().first)
        assertEquals(107.0, tr.best100!!, 0.01)                      // Bahn 1 + 2 am Stück
    }

    @Test fun needsEnoughLengths() {
        assertNull(SwimWave.parse(act(25, 50, "#1 freestyle 30.0s 2:00/100m", "#2 freestyle 31.0s 2:04/100m")))
        assertNull(SwimWave.parse(JSONObject().put("sportType", "Swim")))
        assertNull(SwimWave.parse(null))
    }

    @Test fun yardsWithoutBest100() {
        val tr = SwimWave.parse(act(25, 100, "#1 freestyle 25.0s 1:40/100yd", "#2 freestyle 26.0s 1:44/100yd",
            "#3 freestyle 25.5s 1:42/100yd", "#4 freestyle 26.5s 1:46/100yd"))!!
        assertTrue(tr.yards); assertNull(tr.best100)
    }
}
