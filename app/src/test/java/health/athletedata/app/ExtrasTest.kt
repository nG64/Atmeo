package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExtrasTest {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private val sunday = LocalDate.parse("2026-11-29")

    @org.junit.Before fun berlin() { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin")) }

    @Test fun parseTimes() {
        assertEquals(listOf("6:00–7:00", "18:30–20:00"), Pool.parse("18:30 - 20:00, 6-7").map { it.text })
        assertEquals(listOf("6:00–7:30"), Pool.parse("6.00 bis 7.30").map { it.text })
        assertTrue(Pool.parse("abends").isEmpty())
        assertTrue(Pool.parse("20:00-19:00").isEmpty())
    }

    @Test fun poolFromMemory() {
        val days = Pool.fromMemory(json("profile_mem.json"))
        assertEquals("12:00–14:30, 19:00–20:30", days[2]!!.times)
        assertEquals("11:00–14:00, 17:30–19:00", days[7]!!.times)
        assertEquals(7, days.size)
    }

    @Test fun poolHint() {
        val days = Pool.fromMemory(json("profile_mem.json"))
        assertEquals("Bad offen: 11:00–14:00 · 17:30–19:00", Pool.hint(days, sunday, 35.0))
        val noMonday = days + (1 to Pool.Day(false, ""))
        assertEquals("Laut deinen Schwimmzeiten ist das Bad an diesem Tag zu", Pool.hint(noMonday, LocalDate.parse("2026-11-30"), 35.0))
        assertNull(Pool.hint(emptyMap(), sunday, 35.0))
        assertTrue(Pool.hint(days, LocalDate.parse("2026-12-04"), 60.0)!!.contains("knapp").not())
    }

    @Test fun calendarFreeAndPool() {
        val ev = DayCheck.events(json("calendar.json"), sunday, java.time.ZoneId.of("Europe/Berlin"))
        assertEquals(listOf("Zahnarzt", "Familienessen", "Lauf (35 min)"), ev.map { it.title })
        val free = DayCheck.free(ev, 30)
        assertEquals(listOf("6:00–9:30", "10:30–12:30", "15:00–21:30"), free.map { it.text })
        val pool = Pool.fromMemory(json("profile_mem.json"))
        val fit = DayCheck.intersect(DayCheck.free(ev, 0), Pool.slotsOn(pool, sunday), 45)
        assertEquals(listOf("11:00–12:30", "17:30–19:00"), fit.map { it.text })
        assertEquals("Lauf (35 min)" to "Familienessen", DayCheck.conflicts(ev).single().let { it.first.title to it.second.title })
        assertEquals(listOf("16:00–21:30"), DayCheck.free(ev, 30, after = LocalTime.of(16, 0)).map { it.text })
    }

    @Test fun fueling() {
        val products = Fueling.Settings("Maltodextrin", "60", "Salztablette", "300").products
        assertEquals(listOf("Maltodextrin", "Salztablette"), products.map { it.name })
        assertTrue(Fueling.Settings("", "60").products.isEmpty())
        assertNull(Fueling.advice("Run", "Lockerer Lauf", 40.0))
        assertNull(Fueling.advice("Strength", "Kraft", 120.0))
        val ride = Fueling.advice("Ride", "Lange Ausfahrt – 3:00 h", 180.0, products)!!
        assertEquals("Ca. 230 g Kohlenhydrate · 1,9 l", ride.headline)
        assertTrue(ride.lines.any { it.contains("4 Portionen Maltodextrin") })
        val indoor = Fueling.advice("Ride", "Rouvy indoor 1:30", 90.0)!!
        assertTrue(indoor.lines[1].contains("drinnen"))
    }

    @Test fun clothing() {
        val w = Weather.Window("Morgens", -1.0, 1.0, -5.0, 10, 0.0, 15.0, 25.0)
        assertTrue(Weather.clothing(w).startsWith("Winterjacke, Thermohose"))
        assertTrue(Weather.clothing(w.copy(feelsMin = 10.0, rainProb = 70)).endsWith("Regenjacke"))
        val c = Weather.Commute("2026-11-30", listOf(w, w.copy(label = "Nachmittags")), emptyList(), null, "07:40", "16:24")
        assertEquals("🔦 Licht nicht vergessen – dunkel morgens bis 7:40 und ab 16:24", c.lightHint)
        assertEquals("gleich an beiden Zeiten: nur einmal", 1, c.wear.size)
        val rain = c.copy(windows = listOf(w, w.copy(label = "Nachmittags", rainProb = 80)))
        assertEquals("Nachmittags dazu: Regenjacke", rain.wear[1])
        val mild = c.copy(windows = listOf(w.copy(feelsMin = 1.0), w.copy(label = "Nachmittags", feelsMin = 15.0)))
        assertEquals(listOf("Morgens", "Nachmittags"), mild.wear.map { it.substringBefore(":") })
    }

    @Test fun temperatureRange() {
        assertEquals("13 °C", Weather.temps(12.6, 13.4))
        assertEquals("11–12 °C", Weather.temps(11.0, 12.4))
        assertEquals("-3 bis 1 °C", Weather.temps(-3.0, 1.0))
        assertEquals("0 °C", Weather.temps(-0.4, 0.3))
    }

    @Test fun smallStepsInOneZoneStayVisible() {
        val by = json("plan_steps.json").getJSONArray("sessions").objects().associateBy { it.getString("title") }
        val steps = Workout.segments(by.getValue("Grundlage in Stufen – 2:00 h"))
        assertEquals("alles in einer Zone", setOf(2), steps.map { it.intensity }.toSet() - 1)
        assertTrue(steps[2].level - steps[1].level > 0.6 && steps[1].level > steps[0].level)
        val drift = Workout.segments(by.getValue("Lauf mit Endspurt – 40 min"))
        assertTrue("schneller ist höher", drift[1].level > drift[0].level + 0.5)
        val reps = Workout.segments(by.getValue("Tempo – 6×800 m"))
        assertTrue(reps[1].level > 4 && reps[2].level < 1)
        assertTrue(by.values.flatMap { Workout.segments(it) }.all { it.level in 0.0..5.0 })
        // Eine Stufe allein bleibt, wie sie ist
        assertEquals(2.0, Workout.segments(by.getValue("Lockerer Dauerlauf – 45 min")).single().level, 0.001)
    }

    @Test fun morningExtras() {
        val plan = JSONObject("""{"sessions":[{"date":"2026-11-29","sport":"Swim","title":"Ruhiges Schwimmen – 1.400 m","targetDurationMin":35,"status":"planned"},
            {"date":"2026-11-29","sport":"Ride","title":"Lange Ausfahrt – 2:30 h","targetDurationMin":150,"status":"planned"}]}""")
        val lines = health.athletedata.app.notify.NotificationPlanner.morningExtras(plan, sunday, json("calendar.json"),
            Pool.fromMemory(json("profile_mem.json")), Fueling.Settings("Maltodextrin", "60").products)
        assertEquals(3, lines.size)
        assertTrue(lines[0], lines[0].startsWith("📅 2 Termin(e) · frei: 6:00–9:30"))
        assertEquals("🏊 Bad offen: 11:00–14:00 · 17:30–19:00", lines[1])
        assertTrue(lines[2], lines[2].startsWith("🍌 Lange Ausfahrt:"))
    }

    @Test fun activityNotificationCanBeRated() {
        val m = health.athletedata.app.notify.NotificationPlanner.newActivity(
            health.athletedata.app.notify.NotificationPlanner.Activity("123", "garmin", "ride", "Nachbarstadt", "1h04m", "24.6km", 80.0))
        assertNotNull(m.rate)
        assertEquals("garmin" to "123", m.rate)
    }

    @Test fun weeklyTrend() {
        val rows = (0 until 21).map { i -> JSONObject().put("date", LocalDate.parse("2026-11-02").plusDays(i.toLong()).toString()).put("hrv", 40 + i) }
        val w = health.athletedata.app.ui.weekly(rows, "hrv", LocalDate.parse("2026-11-01"))
        assertEquals(listOf(43.0, 50.0, 57.0), w.map { it.second })
    }
}
