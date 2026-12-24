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
        val r = zones("""{"z1Max":128,"z2Max":146,"z3Max":157,"z4Max":169}""", """{"z1Max":125,"z2Max":142,"z3Max":153,"z4Max":165}""")
        assertEquals(listOf(128.0, 146.0, 157.0, 169.0), RunZones.parse(r))
        assertEquals(listOf(125.0, 142.0, 153.0, 165.0), RunZones.parse(zones(null, """{"z1Max":125,"z2Max":142,"z3Max":153,"z4Max":165}""")))
    }

    @Test fun rejectsBrokenBounds() {
        assertNull(RunZones.parse(zones(null, """{"z1Max":125,"z2Max":115,"z3Max":153,"z4Max":165}""")))
        assertNull(RunZones.parse(zones(null, """{"z1Max":125,"z2Max":142}""")))
        assertNull(RunZones.parse(JSONObject()))
    }

    @Test fun remembersLastBounds() {
        val p = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("t", 0)
        val r = zones(null, """{"z1Max":125,"z2Max":142,"z3Max":153,"z4Max":165}""")
        assertEquals(4, RunZones.bounds(r, p)?.size)
        assertEquals(listOf(125.0, 142.0, 153.0, 165.0), RunZones.bounds(null, p))
    }
}
