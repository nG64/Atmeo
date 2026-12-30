package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Titel ohne doppelte Dauer, Stand der Woche und der Blick auf morgen; alle Einheiten erfunden. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class PlanGlanceTest {
    private val wed = LocalDate.of(2026, 12, 16)
    @Before fun german() { I18n.lang = "de" }
    private fun s(day: LocalDate, sport: String, title: String, min: Int?, status: String = "planned") =
        JSONObject().put("date", "$day").put("sport", sport).put("title", title).put("status", status).apply { min?.let { put("targetDurationMin", it) } }
    private fun title(t: String, min: Int?) = PlanGlance.title(s(wed, "Ride", t, min))

    @Test fun titleDropsOnlyWhatStandsBesideIt() {
        assertEquals("Grundlage" to null, title("Grundlage – 1:15 h", 75)); assertEquals("Dauerlauf" to null, title("Dauerlauf - 40 min", 40)); assertEquals("Ausfahrt" to null, title("Ausfahrt – 2 h", 120))
        assertEquals("Schwimmen" to "1.400\u00A0m", title("Schwimmen – 1.400 m", 35))
        // Andere Dauer, keine Dauer oder ein Aufbau: nichts weglassen
        for ((t, m) in listOf("Dauerlauf – 40 min" to 55, "Dauerlauf – 40 min" to null, "Tempofahrt – 4×8 min" to 75, "Kraft – Beine" to 40, "Ohne Zusatz" to 40, "" to 40, " – 40 min" to 40)) assertEquals(t.trim() to null, title(t, m))
    }
    @Test fun weekCountsWhatIsLeft() {
        val mon = wed.minusDays(2)
        val w = PlanGlance.week(listOf(s(mon, "Rest", "Ruhetag", null), s(mon, "Run", "Lauf", 40, "skipped"), s(mon.plusDays(1), "Swim", "Schwimmen", 40), s(wed, "Ride", "Rad", 75, "completed"),
            s(wed.plusDays(1), "Run", "Lauf", 40), s(wed.plusDays(2), "Run", "Lauf", 30, "moved"), s(wed.plusDays(4), "Ride", "Lang", 180), s(wed.plusDays(5), "Ride", "Nächste Woche", 60)), wed)
        assertEquals(7, w.days.size); assertEquals(75.0, w.done, 0.0); assertEquals(405.0, w.planned, 0.0)
        assertEquals("Ausgelassenes, Verschobenes und Vergangenes ist nicht mehr offen", 2, w.left); assertFalse(w.isEmpty); assertTrue(PlanGlance.week(emptyList(), wed).isEmpty)
    }
    @Test fun nextDayKnowsTheCarbs() {
        val l = listOf(s(wed, "Run", "Lauf", 40), s(wed, "Rest", "Ruhe", null), s(wed, "Ride", "Ausgelassen", 300, "skipped"), s(wed.plusDays(1), "Ride", "Lang", 240))
        val n = PlanGlance.next(l, wed); assertEquals(1, n.sessions.size); assertEquals(Triple(Nutrition.CarbLevel.HIGH, 8, true), n.carbs)
        assertTrue(PlanGlance.next(l, wed.plusDays(5)).sessions.isEmpty())
    }
}
