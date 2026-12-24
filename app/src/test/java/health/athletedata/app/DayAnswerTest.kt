package health.athletedata.app

import org.json.JSONArray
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DayAnswerTest {
    private val today = LocalDate.of(2026, 12, 22)
    @Before fun de() { I18n.lang = "de" }

    private fun r(verdict: String, call: String? = null) = JSONObject().put("verdict", verdict)
        .apply { call?.let { put("readiness_call", JSONObject().put("call", it)) } }
    private fun plan(vararg s: JSONObject) = JSONObject().put("sessions", JSONArray(s.toList()))
    private fun session(title: String, min: Int, status: String = "planned") =
        JSONObject().put("date", today.toString()).put("sport", "Ride").put("title", title).put("targetDurationMin", min).put("status", status)

    @Test fun ohneBereitschaftKeineAntwort() {
        assertNull(Greeting.answer(null, null, today))
        assertNull(Greeting.answer(JSONObject(), null, today))
    }

    @Test fun tonUndGeplanteEinheit() {
        val p = plan(session("Tempofahrt – 4×8 min", 75))
        val go = Greeting.answer(r("steady", "train"), p, today)!!
        assertEquals(0, go.tone)
        assertEquals("Tempofahrt (1:15 h) kann wie geplant laufen.", go.text)
        assertEquals(1, Greeting.answer(r("steady", "reduce"), p, today)!!.tone)
        val rest = Greeting.answer(r("rest"), p, today)!!
        assertEquals(2, rest.tone)
        assertTrue(rest.text.contains("verschieben"))
    }

    @Test fun erledigtUndRuhetag() {
        assertTrue(Greeting.answer(r("steady"), plan(session("Lauf", 40, "completed")), today)!!.text.startsWith("Training erledigt"))
        assertTrue(Greeting.answer(r("go_hard"), plan(), today)!!.text.startsWith("Kein Training geplant"))
    }
}
