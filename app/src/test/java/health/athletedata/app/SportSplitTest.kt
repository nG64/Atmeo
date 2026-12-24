package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SportSplitTest {
    @Before fun de() { I18n.lang = "de" }
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())

    @Test fun longDistanceRunFallsShort() {
        // training.json: Rad 14,2 h, Schwimmen 3,7 h, Laufen 2,0 h
        val r = SportSplit.of(json("training.json"), "Langdistanz Musterstadt", "Langdistanz-Triathlon")!!
        val run = r.shares.first { it.key == "run" }
        assertEquals(10.1, run.pct, 0.2)
        assertEquals(-1, run.status)
        assertTrue(r.hint!!.startsWith("Laufen kommt zu kurz"))
        assertEquals(19.9, r.totalHours, 0.01)
    }

    @Test fun balancedShortRace() {
        val s = JSONObject("""{"range_totals":{"by_sport":{"Swim":2.2,"Ride":4.5,"Run":3.3,"Strength":1.0}}}""")
        val r = SportSplit.of(s, "Sprint am See", "Sprint-Triathlon")!!
        assertNull(r.hint)
        assertNull(SportSplit.of(JSONObject("""{"range_totals":{"by_sport":{"Strength":3.0}}}""")))
        assertNotNull(r.profile)
    }
}
