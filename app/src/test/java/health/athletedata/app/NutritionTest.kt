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
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NutritionTest {
    @Before fun de() { I18n.lang = "de" }

    companion object {
        val today: LocalDate = LocalDate.parse("2026-06-10")
        val zone: ZoneId = ZoneId.of("Europe/Berlin")

        /** Beispiel-Tag mit neutralen Werten. */
        fun log(): JSONObject = JSONObject("""
            {"daily_totals":[{"date":"2026-06-10","calories":2140,"protein":86,"carbs":248,"fat":64}],
             "entries":[
              {"mealType":"breakfast","description":"Haferflocken mit Banane und Joghurt","date":"2026-06-10","loggedAt":"2026-06-10T05:30:00Z","calories":620,"proteinGrams":24,"carbsGrams":98,"fatGrams":14},
              {"mealType":"lunch","description":"Nudeln mit Hähnchen","date":"2026-06-10","loggedAt":"2026-06-10T10:45:00Z","calories":880,"proteinGrams":42,"carbsGrams":110,"fatGrams":24},
              {"mealType":"snack","description":"Proteinshake mit Wasser","date":"2026-06-10","loggedAt":"2026-06-10T14:10:00Z","calories":120,"proteinGrams":23,"carbsGrams":2,"fatGrams":2},
              {"mealType":"snack","description":"Riegel und Saftschorle","date":"2026-06-10","loggedAt":"2026-06-10T15:20:00Z","calories":520,"proteinGrams":0,"carbsGrams":38,"fatGrams":24},
              {"mealType":"dinner","description":"Magerquark mit Beeren","date":"2026-06-09","loggedAt":"2026-06-09T18:00:00Z","calories":260,"proteinGrams":32,"carbsGrams":20,"fatGrams":1},
              {"mealType":"lunch","description":"Nudeln mit Hähnchen","date":"2026-06-08","loggedAt":"2026-06-08T11:00:00Z","calories":880,"proteinGrams":42,"carbsGrams":110,"fatGrams":24}
             ]}""")

        fun daily(): JSONObject = JSONObject("""
            {"rows":[
              {"date":"2026-06-08","bmrKcal":1915,"activeKcal":900,"weight":75.4},
              {"date":"2026-06-09","bmrKcal":1930,"activeKcal":1400,"weight":null},
              {"date":"2026-06-10","bmrKcal":1500,"activeKcal":1590,"burnPartial":true}
            ]}""")

        fun plan(): JSONObject = JSONObject("""
            {"sessions":[
              {"date":"2026-06-10","sport":"Ride","title":"Grundlage","targetDurationMin":105,"status":"completed"},
              {"date":"2026-06-11","sport":"Ride","title":"Lange Ausfahrt","targetDurationMin":180,"status":"planned"}
            ]}""")

        val sessions = listOf(Nutrition.Session("Ride", 105.0, 1120.0), Nutrition.Session("Strength", 40.0, null))
        val noTargets: JSONObject = JSONObject("""{"targets":null,"today":{"targets":null}}""")

        fun day() = Nutrition.build(log(), noTargets, daily(), sessions, plan(), today, zone = zone)!!
    }

    @Test fun balanceAndTargets() {
        val d = day()
        assertEquals(1930.0, d.bmr!!, 0.1)                       // letzter vollständiger Tag
        // Rad: 1120 − 1930/1440 × 105 ≈ 979; Kraft ohne kcal: 40 min × 5 = 200
        assertEquals(1179.0, d.training!!, 2.0)
        assertEquals(1590 - 1179.0, d.everyday!!, 2.0)
        assertEquals(1930 + 1590.0, d.burn!!, 2.0)
        assertEquals(2140.0, d.eatenKcal, 0.1)
        assertEquals(4, d.meals.size)
        assertEquals("Haferflocken mit Banane und Joghurt", d.meals.first().description)
        assertEquals(7, d.meals.first().time!!.hour)              // 05:30 UTC = 07:30 Sommerzeit
        // Krafttag → 1,8 g/kg × 75,4 kg
        assertEquals(136.0, d.protein!!.grams, 0.1)
        assertTrue(d.protein!!.reason.contains("Krafttag"))
        // 2,4 h Training → 6 g/kg (gerundet auf 5 g)
        assertEquals(450.0, d.carbs!!.grams, 0.1)
        assertTrue(d.fat!!.grams >= 75)
        assertTrue(d.tip!!.startsWith("Morgen 3:00 h Rad"))
        assertTrue(!d.ownTargets)
    }

    @Test fun ownTargetsWin() {
        val t = JSONObject("""{"today":{"targets":{"kcal":3000,"protein_g":150,"carbs_g":380,"fat_g":90}}}""")
        val d = Nutrition.build(log(), t, daily(), sessions, plan(), today, zone = zone)!!
        assertEquals(150.0, d.protein!!.grams, 0.1)
        assertEquals(3000.0, d.need!!, 0.1)
        assertTrue(d.ownTargets)
    }

    @Test fun recentMealsSkipTodayAndDuplicates() {
        val r = Nutrition.recent(log(), today)
        assertEquals(listOf("Magerquark mit Beeren", "Nudeln mit Hähnchen"), r.map { it.second.name })
    }

    @Test fun proteinReminder() {
        val favs = listOf(Nutrition.Favorite("Proteinshake", 120.0, 23.0, 2.0, 2.0), Nutrition.Favorite("Riegel", 220.0, 4.0, 30.0, 8.0))
        val (title, text) = Nutrition.proteinReminder(day(), favs)!!
        assertEquals("Noch 50 g Eiweiß offen", title)
        assertTrue(text, text.contains("Proteinshake (23 g)") && !text.contains("Riegel"))
        // ohne Einträge keine Erinnerung
        val empty = Nutrition.build(JSONObject("""{"entries":[]}"""), noTargets, daily(), sessions, plan(), today, zone = zone)
        assertNull(Nutrition.proteinReminder(empty, favs))
        val msg = health.athletedata.app.notify.NotificationPlanner.protein(day(), favs)
        assertNotNull(msg); assertEquals("Proteinshake", msg!!.food!!.name); assertEquals("food", msg.open)
    }

    @Test fun sessionsFromActivityDetail() {
        val detail = JSONObject("""{"activity":{"date":"2026-06-10","sportType":"Ride","durationDisplay":"1h45m00s"},"energy_kcal":1120,
            "other_activities_on_date":[{"source_activity_id":"x1","sport_type":"Strength","duration_display":"40m00s"}]}""")
        val s = Nutrition.sessions(detail, today, mapOf("x1" to 210.0))
        assertEquals(listOf(105.0, 40.0), s.map { it.minutes })
        assertEquals(listOf(1120.0, 210.0), s.map { it.kcal })
    }

    @Test fun statusAndHints() {
        assertEquals(Nutrition.Status.OPEN, Nutrition.status(60.0, 136.0, 12))
        assertEquals(Nutrition.Status.LOW, Nutrition.status(60.0, 136.0, 19))
        assertEquals(Nutrition.Status.OK, Nutrition.status(120.0, 136.0, 19))
        assertEquals(Nutrition.Status.HIGH, Nutrition.status(200.0, 136.0, 10))
        val d = day()
        val favs = listOf(Nutrition.Favorite("Proteinshake", 120.0, 23.0, 2.0, 2.0))
        assertTrue(Nutrition.dayHint("protein", d, 19, favs)!!.contains("Proteinshake (23 g)"))
        assertTrue(Nutrition.dayHint("carbs", d, 19)!!.startsWith("Morgen 3:00 h Rad"))   // Tipp für morgen hat Vorrang
        assertNull(Nutrition.dayHint("carbs", d, 12))                                    // vor 18 Uhr nur „noch offen“
        val (low, high) = Nutrition.effects("carbs")
        assertTrue(low.contains("Glykogen") && high.contains("Fett"))
    }

    @Test fun entryArgs() {
        val a = Nutrition.entryArgs(Nutrition.Favorite("Shake", 120.0, 23.0, 2.0, 2.0), "snack")
        assertEquals("snack", a.getString("meal_type")); assertEquals(23.0, a.getDouble("protein_grams"), 0.01)
    }
}
