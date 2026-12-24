package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PortionTest {
    @Before fun de() { I18n.lang = "de" }

    private fun meal(desc: String, id: String? = "x") = Nutrition.Meal(null, "snack", desc, 180.0, 2.0, 18.0, 8.0, id)

    @Test fun faktorText() {
        assertEquals("½", Nutrition.factorLabel(0.5))
        assertEquals("1½", Nutrition.factorLabel(1.5))
        assertEquals("¼", Nutrition.factorLabel(0.25))
        assertEquals("2", Nutrition.factorLabel(2.0))
        assertEquals("2¾", Nutrition.factorLabel(2.75))
        assertEquals("1,3", Nutrition.factorLabel(1.3))
    }

    @Test fun portionRechnetHochUndBenennt() {
        val p = Nutrition.portion(meal("Apfelkuchen"), 1.5)
        assertEquals("1½× Apfelkuchen", p.name)
        assertEquals(270.0, p.kcal, 0.01)
        assertEquals(27.0, p.carbs, 0.01)
        assertEquals(12.0, p.fat, 0.01)
        assertEquals("Apfelkuchen", Nutrition.portion(meal("Apfelkuchen"), 1.0).name)
    }

    @Test fun vorhandenesPraefixWirdVerrechnet() {
        assertEquals(1.5 to "Apfelkuchen", Nutrition.portionOf("1½× Apfelkuchen"))
        assertEquals(2.0 to "Müsli", Nutrition.portionOf("2× Müsli"))
        // 1½× davon nochmal halbiert = ¾×
        assertEquals("¾× Apfelkuchen", Nutrition.portion(meal("1½× Apfelkuchen"), 0.5).name)
        // zurück auf 1 → ohne Präfix
        assertEquals("Apfelkuchen", Nutrition.portion(meal("2× Apfelkuchen"), 0.5).name)
        // Mengenangaben in der Beschreibung bleiben unangetastet
        assertEquals(1.0 to "50 g Müsli", Nutrition.portionOf("50 g Müsli"))
    }

    @Test fun idNurBeiEigenenEintraegen() {
        val log = JSONObject("""{"entries":[
            {"id":"abc","source":"manual","mealType":"breakfast","description":"Apfelkuchen","date":"2026-12-22","loggedAt":"2026-12-22T07:15:00Z","calories":180},
            {"source":"garmin","mealType":"lunch","description":"Nudeln","date":"2026-12-22","loggedAt":"2026-12-22T11:00:00Z","calories":600}]}""")
        val m = Nutrition.meals(log, java.time.LocalDate.parse("2026-12-22"), java.time.ZoneId.of("Europe/Berlin"))
        assertEquals("abc", m.first { it.description == "Apfelkuchen" }.id)
        assertNull(m.first { it.description == "Nudeln" }.id)
        assertEquals("abc", Nutrition.updateArgs("abc", Nutrition.portion(m[0], 2.0)).getString("id"))
    }
}
