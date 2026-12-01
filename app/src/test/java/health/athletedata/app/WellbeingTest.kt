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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WellbeingTest {
    @Before fun de() { I18n.lang = "de" }

    companion object {
        /** 14 Nächte: werktags ~23:00–6:15, Wochenende später. Wake-Datum = Datum. */
        fun sleep(): JSONObject {
            val a = JSONArray()
            val start = LocalDate.parse("2026-11-17")
            for (i in 0 until 14) {
                val d = start.plusDays(i.toLong())
                val we = d.dayOfWeek.value >= 6
                a.put(JSONObject().put("date", d.toString()).put("bedtime", if (we) "23:50" else listOf("22:55", "23:05", "23:00", "22:50")[i % 4])
                    .put("wake_time", if (we) "07:40" else listOf("06:10", "06:15", "06:20", "06:05")[i % 4]))
            }
            return JSONObject().put("nights", a)
        }
        fun daily(rhr: Double, hrv: Double, flag: Any? = null): JSONObject = JSONObject().put("rows", JSONArray().put(JSONObject()
            .put("date", "2026-12-01").put("restingHr", rhr).put("rhrBaseline60d", 46.0).put("hrv", hrv).put("hrvBaseline60d", 50.0)
            .put("respiratoryRate", 13.1).put("respiratoryRateZScore", 1.8).put("illnessFlag", flag ?: JSONObject.NULL)))
    }

    @Test fun regularity() {
        val r = SleepRegularity.analyze(sleep())!!
        assertEquals(14, r.nights.size)
        assertTrue("bed ${r.bedDev}", r.bedDev in 5..40)
        assertTrue(r.wakeShiftWeekend!! >= 80)
        assertTrue(SleepRegularity.hint(r)!!.contains("Wochenende"))
        assertEquals("23:50", SleepRegularity.clock(SleepRegularity.minutes("23:50")!!))
        assertEquals("0:30", SleepRegularity.clock(SleepRegularity.minutes("00:30")!!))
        assertNull(SleepRegularity.analyze(JSONObject().put("nights", JSONArray())))
    }

    @Test fun infection() {
        val today = LocalDate.parse("2026-12-01")
        val w = Infection.check(daily(52.0, 38.0), today)!!
        assertEquals(3, w.signals.size)                       // Ruhepuls, HRV, Atemfrequenz
        assertNull(Infection.check(daily(47.0, 49.0).apply { getJSONArray("rows").getJSONObject(0).put("respiratoryRateZScore", 0.2) }, today))
        assertNotNull(Infection.check(daily(47.0, 49.0, true), today))   // Signal von athletedata reicht
        assertNull(Infection.check(daily(52.0, 38.0), today.plusDays(3))) // veraltete Werte
    }

    @Test fun backupRoundTrip() {
        val ctx = RuntimeEnvironment.getApplication()
        val a = ctx.getSharedPreferences("a", 0); val b = ctx.getSharedPreferences("b", 0)
        a.edit().putString("api_key", "sk_geheim").putString("wake_time", "05:45").putBoolean("n_protein", false)
            .putStringSet("pack_2027-07-04", setOf("bib")).putString("n_last_morning", "2026-12-01").putString("food_favorites", "[]").commit()
        val json = Backup.export(a)
        assertFalse(json.toString().contains("sk_geheim"))
        assertFalse(json.getJSONObject("prefs").has("n_last_morning"))
        assertTrue(Backup.summary(json)!!.contains("Weckzeit"))
        Backup.restore(b, JSONObject(json.toString()))
        assertEquals("05:45", b.getString("wake_time", null))
        assertEquals(false, b.getBoolean("n_protein", true))
        assertEquals(setOf("bib"), b.getStringSet("pack_2027-07-04", null))
        assertNull(b.getString("api_key", null))
        assertNull(Backup.summary(JSONObject().put("x", 1)))
    }

    @Test fun yearAgoAround() {
        fun sum(h: Double, km: String) = JSONObject().put("range_totals", JSONObject().put("hours", h).put("by_sport_distance_display", JSONObject().put("Ride", km)))
        val y = Compare.yearAgoAround(sum(45.2, "1048.0km"), sum(20.5, "310.0km"), 47, 51, 2025)
        assertEquals(4.1, y.hoursThen, 0.01); assertEquals(11.3, y.hoursNow, 0.01)
        assertEquals("Schnitt KW 47–51 2025", y.label)
        assertTrue(Compare.yearAgoAround(sum(45.2, "1048.0km"), sum(0.0, "0km"), 47, 51, 2025).none)
    }
}
