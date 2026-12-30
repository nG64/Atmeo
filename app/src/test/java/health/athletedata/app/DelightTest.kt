package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DelightTest {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())

    @Test fun nameFromMemory() {
        val ctx = JSONObject("""{"memory":{"files":[{"slug":"personal","content":"- Name: Alex\n- Trainiert gern morgens."}]}}""")
        assertEquals("Alex", Greeting.name(ctx))
        assertNull(Greeting.name(JSONObject()))
    }

    @Test fun salutationByHour() {
        assertEquals("Guten Morgen", Greeting.salutation(7))
        assertEquals("Hallo", Greeting.salutation(13))
        assertEquals("Guten Abend", Greeting.salutation(20))
        assertEquals("Gute Nacht", Greeting.salutation(2))
    }

    @Test fun currentWeather() {
        val f = JSONObject("""{"current":{"temperature_2m":-1.5,"weather_code":3}}""")
        assertEquals("-2\u00A0°C, bewölkt, trocken", Greeting.weather(Greeting.now(f)))
    }

    @Test fun sentenceForOpenSession() {
        val d = LocalDate.parse("2026-11-28")
        val plan = JSONObject("""{"sessions":[{"date":"2026-11-28","title":"Lockerer Lauf – 40 min","status":"planned"}]}""")
        assertEquals("Lockerer Lauf steht an\n2\u00A0°C, klar", Greeting.sentence(plan, d, Greeting.Now(2.0, 0), 7))
        val done = JSONObject("""{"sessions":[{"date":"2026-11-28","title":"Rad","status":"completed"},{"date":"2026-11-29","title":"Langer Lauf – 1:30 h"}]}""")
        assertEquals("Heute alles erledigt. Morgen: Langer Lauf", Greeting.sentence(done, d, null, 18))
        assertEquals("Ruhetag – gönn dir Erholung", Greeting.sentence(JSONObject(), d, null, 9))
    }

    @Test fun countdownMarks() {
        val race = LocalDate.parse("2027-08-01")
        assertEquals("Noch 100 Tage bis Musterstadt", Milestones.countdown("Musterstadt", race, race.minusDays(100))!!.title)
        assertEquals("Noch 100 Tage bis Musterstadt", Milestones.countdown("Musterstadt", race, race.minusDays(98))!!.title)
        assertNull(Milestones.countdown("Musterstadt", race, race.minusDays(97)))
        assertNull(Milestones.countdown("Musterstadt", race, race.minusDays(120)))
        assertEquals("Morgen: Musterstadt", Milestones.countdown("Musterstadt", race, race.minusDays(1))!!.title)
    }

    @Test fun powerBests() {
        val m = Milestones.powerBests(json("curves.json"))
        // 20 min (261,4) und 60 min (233,3) sind in den letzten 90 Tagen genauso gut wie im ganzen Jahr
        assertEquals(listOf("Jahresbestwert 20 min: 261 W", "Jahresbestwert 1 h: 233 W"), m.map { it.title })
    }

    @Test fun longestThisWeek() {
        val m = Milestones.longest(json("training.json"), LocalDate.parse("2026-11-24"))
        assertEquals(listOf("Längste Radfahrt seit 2 Wochen: 118,4 km", "Längste Schwimmeinheit seit 2 Wochen: 3.600 m"), m.map { it.title })
    }

    @Test fun longestRunIsMasculine() {
        val day = org.json.JSONObject().put("date", "2026-11-22").put("distance_display", "16.2km")
        val j = org.json.JSONObject().put("daily_records", org.json.JSONObject().put("by_sport", org.json.JSONObject().put("run", org.json.JSONObject().put("best_day", day))))
        assertEquals(listOf("Längster Lauf seit 4 Wochen: 16,2 km"), Milestones.longest(j, LocalDate.parse("2026-11-24")).map { it.title })
    }

    @Test fun planStreakNeeds90() {
        assertNull(Milestones.planStreak(json("training.json"), LocalDate.now()))
        val s = json("training.json")
        s.getJSONObject("plan_adherence").put("completion_pct", 92)
        assertTrue(Milestones.planStreak(s, LocalDate.now())!!.title.contains("92 %"))
    }

    @Test fun recapPages() {
        val pages = WeekRecap.pages(json("training.json"), json("sleep.json"), json("pmc.json"), LocalDate.parse("2026-11-16"))
        assertEquals(listOf("week", "sports", "intensity", "highlight", "plan", "fitness", "badges"), pages.map { it.key }.filter { it != "sleep" })
        assertEquals("Deine Woche · 16.11. – 22.11.", pages[0].kicker)
        assertEquals("21:12", pages[0].big)
        assertEquals("118,4", pages.first { it.kicker == "Highlight" }.big)
        assertEquals("78", pages.first { it.kicker == "Plan" }.big)
    }

    @Test fun recapWeekStart() {
        assertEquals(LocalDate.parse("2026-11-23"), WeekRecap.weekStart(LocalDate.parse("2026-11-29")))
        assertEquals(LocalDate.parse("2026-11-16"), WeekRecap.weekStart(LocalDate.parse("2026-11-28")))
        assertEquals(LocalDate.parse("2026-11-23"), WeekRecap.weekStart(LocalDate.parse("2026-11-30")))
    }

    @Test fun recapNotification() {
        val pages = WeekRecap.pages(json("training.json"), null, json("pmc.json"), LocalDate.parse("2026-11-16"))
        val m = health.athletedata.app.notify.NotificationPlanner.recap(pages)!!
        assertEquals("recap", m.open)
        assertTrue(m.text, m.text.startsWith("21:12 h Training · 16 Einheiten"))
    }

    @Test fun weekShareData() {
        val w = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"),
            LocalDate.parse("2026-11-16"), "Musterstadt", LocalDate.now().plusDays(10))!!
        assertEquals(listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"), w.days.map { it.first })
        assertEquals(126.5, w.days[0].second["ride"]!!, 0.01)
        assertEquals(setOf("ride", "strength"), w.days[2].second.keys)
        assertEquals("ride", w.sports.first().first)
        assertEquals("ride", w.highlightSport)
        assertEquals(10L, w.daysToRace)
        assertEquals("VOLLGAS-\nWOCHE.", w.motto)
    }
}
