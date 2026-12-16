package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RunZonesTest {
    private fun zones(static: String?, adjusted: String) = JSONObject("""{"adjusted_zones":{"hr_run":{${static?.let { "\"static\":$it," } ?: ""}"adjusted":$adjusted}}}""")

    @Test fun staticBeforeAdjusted() {
        val r = zones("""{"z1Max":134,"z2Max":148,"z3Max":156,"z4Max":164}""", """{"z1Max":130,"z2Max":143,"z3Max":151,"z4Max":159}""")
        assertEquals(listOf(134.0, 148.0, 156.0, 164.0), RunZones.parse(r))
        assertEquals(listOf(130.0, 143.0, 151.0, 159.0), RunZones.parse(zones(null, """{"z1Max":130,"z2Max":143,"z3Max":151,"z4Max":159}""")))
    }

    @Test fun rejectsBrokenBounds() {
        assertNull(RunZones.parse(zones(null, """{"z1Max":130,"z2Max":120,"z3Max":151,"z4Max":159}""")))
        assertNull(RunZones.parse(zones(null, """{"z1Max":130,"z2Max":143}""")))
        assertNull(RunZones.parse(JSONObject()))
    }

    @Test fun remembersLastBounds() {
        val p = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("t", 0)
        val r = zones(null, """{"z1Max":130,"z2Max":143,"z3Max":151,"z4Max":159}""")
        assertEquals(4, RunZones.bounds(r, p)?.size)
        assertEquals(listOf(130.0, 143.0, 151.0, 159.0), RunZones.bounds(null, p))
    }

    @Test fun paceTraceReadsSpeedAndHr() {
        val lines = (0 until 30).map { "t=${it * 2} hr${120 + it} ${if (it == 5) "" else "10.5km/h"}".trim() }
        val tr = health.athletedata.app.ui.paceTrace(JSONObject().put("stream", JSONObject().put("samples", org.json.JSONArray(lines))), null)!!
        assertEquals(30, tr.speed.size)
        assertNull(tr.speed[5])                 // fehlender Wert ist keine 0
        assertEquals(125.0, tr.hr[5]!!, 0.0)
        assertEquals(58, tr.sec)
        assertNull(health.athletedata.app.ui.paceTrace(JSONObject().put("stream", JSONObject().put("samples", org.json.JSONArray(listOf("t=0 hr100 0.0km/h")))), null))
    }

    @Test fun zoneAndPaceHelpers() {
        val b = listOf(130.0, 143.0, 151.0, 159.0)
        assertEquals(0, Share.hrZone(120.0, b)); assertEquals(2, Share.hrZone(145.0, b)); assertEquals(4, Share.hrZone(170.0, b))
        assertEquals("6:00", Share.paceLabel(10.0)); assertEquals("4:00", Share.paceLabel(15.0))
    }
}
