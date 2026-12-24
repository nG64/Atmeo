package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeasonHistoryTest {
    private val p get() = RuntimeEnvironment.getApplication().getSharedPreferences("t", 0)

    @Test fun storesOnePointPerDay() {
        SeasonHistory.rememberEstimate(p, "2027-08-01", 46000.0, LocalDate.parse("2026-12-01"))
        SeasonHistory.rememberEstimate(p, "2027-08-01", 45800.0, LocalDate.parse("2026-12-01"))   // gleicher Tag überschreibt
        val h = SeasonHistory.rememberEstimate(p, "2027-08-01", 45500.0, LocalDate.parse("2026-12-02"))
        assertEquals(listOf("2026-12-01" to 45800.0, "2026-12-02" to 45500.0), h)
    }

    @Test fun mainRaceAndEstimate() {
        val s = Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", LocalDate.parse("2027-08-01"), 105.0, LocalDate.parse("2026-11-01"), 58.0, emptyList(), emptyMap())
        SeasonHistory.saveMainRace(p, s)
        val r = SeasonHistory.mainRace(p)!!
        assertEquals("Langdistanz Musterstadt", r.name)
        assertEquals("marathon", SeasonHistory.predictionDistance(r.name, r.notes))
        val perf = org.json.JSONObject().put("stored_ftp_watts", 248).put("running", org.json.JSONObject().put("storedSwimThresholdPaceSecPer100m", 98))
        val e = SeasonHistory.estimate(r, RaceDistances.detect(r.name, r.notes), perf, 76.0, "3h18m00s", "3h52m00s", "marathon")
        assertNotNull(e)
    }
}
