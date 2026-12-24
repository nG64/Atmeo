package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BedtimeTest {
    @Before fun de() { I18n.lang = "de"; java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin")) }
    private val tomorrow = LocalDate.parse("2026-12-01")

    @Test fun normalWakeTime() {
        val tip = Bedtime.tip(tomorrow, null, null, emptyMap(), 480.0, 0.0, LocalTime.of(6, 30))
        assertEquals(LocalTime.of(22, 15), tip.bed)
        assertNull(tip.first)
        assertTrue(tip.text.contains("Weckzeit 6:30"))
    }

    @Test fun earlySwimFromPoolTimes() {
        val plan = JSONObject("""{"sessions":[{"date":"2026-12-01","sport":"Swim","title":"Schwimmen – Technik","status":"planned"}]}""")
        val pool = mapOf(2 to Pool.Day(true, "6:00-7:00, 18:30-20:00"))   // Dienstag
        val tip = Bedtime.tip(tomorrow, plan, null, pool, 480.0, 120.0, LocalTime.of(6, 30))
        // Aufstehen 5:00, 8 h + 30 min (¼ von 120 min Schuld) + 15 min → 20:15
        assertEquals(LocalTime.of(5, 0), tip.wake)
        assertEquals(LocalTime.of(20, 15), tip.bed)
        assertEquals("Schwimmen", tip.first)
        assertEquals(30, tip.extraMin)
        println(tip.text + " | " + tip.debtNote)
    }

    @Test fun calendarAppointment() {
        val cal = JSONObject("""{"items":[{"summary":"Frühschicht","status":"confirmed","start":{"dateTime":"2026-12-01T06:30:00+01:00"},"end":{"dateTime":"2026-12-01T14:00:00+01:00"}}]}""")
        val tip = Bedtime.tip(tomorrow, null, cal, emptyMap(), 450.0, null, LocalTime.of(6, 30))
        assertEquals(LocalTime.of(5, 30), tip.wake)
        assertEquals(LocalTime.of(21, 45), tip.bed)
        // später Termin ändert nichts
        val late = JSONObject("""{"items":[{"summary":"Meeting","status":"confirmed","start":{"dateTime":"2026-12-01T10:00:00+01:00"},"end":{"dateTime":"2026-12-01T11:00:00+01:00"}}]}""")
        assertNull(Bedtime.tip(tomorrow, null, late, emptyMap(), 450.0, null, LocalTime.of(6, 30)).first)
    }

    @Test fun needAndDebtFromDaily() {
        val d = JSONObject("""{"rows":[{"date":"2026-11-29","sleepNeedMin":470,"sleepDebtMin":95},{"date":"2026-11-28","sleepNeedMin":480}]}""")
        assertEquals(470.0 to 95.0, Bedtime.needAndDebt(d))
    }
}
