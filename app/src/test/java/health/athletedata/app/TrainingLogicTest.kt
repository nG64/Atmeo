package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrainingLogicTest {
    @Before fun de() { I18n.lang = "de" }
    private val today = LocalDate.parse("2027-01-13")   // Mittwoch
    private fun s(date: String, title: String, min: Int = 60, sport: String = "Ride", status: String = "planned", id: String = "") =
        JSONObject().put("date", date).put("title", title).put("targetDurationMin", min).put("sport", sport).put("status", status).put("session_id", id)
    private val intervals = JSONObject("""{"sport":"Ride","date":"2027-01-13","workoutBlocks":{"blocks":[
        {"kind":"warmup","durationSec":600,"targetFtpPct":[50,70]},
        {"kind":"interval","repeats":3,"work":{"durationSec":600,"targetPowerWatts":[235,250]},"rest":{"kind":"rest","durationSec":300,"targetPowerWatts":[120,150]}},
        {"kind":"cooldown","durationSec":300}]}}""")

    @Test fun begleiterSchritteUndZeit() {
        val steps = CompanionLogic.steps(intervals, 250.0)
        assertEquals(8, steps.size); assertEquals("125–175 W", steps[0].target); assertEquals("Intervall 1 von 3", steps[1].name)
        assertEquals("Nach Gefühl", CompanionLogic.target(JSONObject("""{"kind":"steady"}"""), "Ride", 250.0).first)
        assertEquals(4, steps[1].zone); assertEquals("", CompanionLogic.target(JSONObject("""{"targetPaceSecPerKm":[300,310]}"""), "Run", null).second)
        assertTrue(CompanionLogic.offers(intervals, "2027-01-13")); assertFalse(CompanionLogic.offers(intervals, "2027-01-14"))
        assertTrue(CompanionLogic.steps(null, null).isEmpty())
        var c = CompanionLogic.Clock().start(1_000)
        val total = CompanionLogic.total(steps)
        assertEquals(5_000, c.elapsed(6_000, total))
        c = c.pause(6_000); assertEquals(5_000, c.elapsed(60_000, total))
        c = c.resume(60_000); assertEquals(6_000, c.elapsed(61_000, total))
        c = c.seek(CompanionLogic.jump(steps, 6_000, true), 61_000); assertEquals(1, CompanionLogic.position(steps, c.elapsed(61_000, total)).index)
        assertEquals(0, CompanionLogic.jump(steps, 601_000, false))
        assertEquals(600_000, CompanionLogic.jump(steps, 605_000, false))
        assertTrue(CompanionLogic.position(steps, total * 1000L).done)
        assertEquals(total * 1000L, c.elapsed(Long.MAX_VALUE / 4, total))
    }

    @Test fun nachtragen() {
        val f = LogSession.Form("Run", today, "7:05", "45", "8,5", rpe = 6)
        assertNull(LogSession.problem(f, today))
        val a = LogSession.args(f)
        assertEquals(8500, a.getInt("distance_meters")); assertEquals("07:05", a.getString("start_time")); assertFalse(a.has("title"))
        assertNotNull(LogSession.problem(f.copy(minutes = ""), today)); assertNotNull(LogSession.problem(f.copy(date = today.plusDays(1)), today))
        assertNotNull(LogSession.problem(f.copy(time = "25:00"), today))
        val ex = LogSession.exercise("Kniebeuge", "3", "8", "60", "")!!
        val st = LogSession.args(f.copy(sport = "Strength", exercises = listOf(ex)))
        assertEquals(3, st.getJSONArray("strength_exercises").getJSONObject(0).getJSONArray("sets").length()); assertFalse(st.has("distance_meters"))
        assertNull(LogSession.exercise("", "3", "8", "", "")); assertNull(LogSession.exercise("Plank", "3", "", "", ""))
        assertTrue(LogSession.reply("""{"result":"Logged Lauf"}""").ok); assertTrue(LogSession.reply("Already logged").ok)
        val err = LogSession.reply("""{"text":"Error: overlaps activity_id 1; pass separate_session=true"}""")
        assertFalse(err.ok); assertTrue(err.offerSeparate)
        assertFalse(LogSession.reply("Error: bad date").offerSeparate)
        assertEquals("Lauf", LogSession.matching(listOf(s("2027-01-13", "Lauf", sport = "Run")), f)?.optString("title"))
    }

    @Test fun monat() {
        val list = (0..5).flatMap { w -> val mo = LocalDate.parse("2026-12-28").plusWeeks(w.toLong())
            listOf(s(mo.plusDays(1).toString(), "A", if (w == 3) 120 else 300), s(mo.plusDays(5).toString(), "B$w", if (w == 3) 120 else 300)) }
        val g = MonthPlan.grid(YearMonth.parse("2027-01"), list, today)
        assertEquals(5, g.weeks.size)
        assertEquals(listOf(false, false, false, true, false), g.weeks.map { it.relief })
        assertTrue(MonthPlan.sentence(g)!!.contains("Entlastungswoche"))
        val empty = MonthPlan.grid(YearMonth.parse("2027-04"), emptyList(), today)
        assertNull(MonthPlan.sentence(empty)); assertTrue(empty.weeks.all { it.minutes == null })
        assertEquals(today.minusDays(30), MonthPlan.range(YearMonth.parse("2026-12"), today).first)
    }

    private fun ride(shift: Int, third: Double = 242.0): RideStream.Data {
        val steps = PlanCompare.planSteps(intervals, 250.0)
        val t = (0..3600 step 5).toList()
        val w = t.map { sec -> val i = steps.indexOfLast { sec - shift >= it.start }; when { i < 0 -> 100.0; i == 5 -> third; else -> steps[i].lo?.let { (it + steps[i].hi!!) / 2 } ?: 100.0 } }
        val n = List<Double?>(t.size) { null }
        return RideStream.Data(t, w, n, n, n, n, n)
    }

    @Test fun sollUndIst() {
        val r = PlanCompare.compare(intervals, ride(120), 250.0, 3600.0)!!
        assertEquals(120, r.offset); assertEquals(r.judged, r.hits)
        assertTrue(r.sentence.startsWith("Alle Schritte"))
        val weak = PlanCompare.compare(intervals, ride(0, 210.0), 250.0, 3600.0)!!
        assertEquals(weak.judged - 1, weak.hits); assertTrue(weak.sentence, weak.sentence.contains("unter dem Ziel"))
        assertNull(PlanCompare.compare(intervals, ride(0), 250.0, 6000.0))
        assertNull(PlanCompare.compare(intervals, null, 250.0, 3600.0))
        assertNull(PlanCompare.compare(JSONObject().put("sport", "Ride"), ride(0), 250.0, 3600.0))
    }

    @Test fun aenderungen() {
        val old = listOf(s("2027-01-14", "Schwelle", 75, id = "a"), s("2027-01-16", "Lange Fahrt", 240, id = "b"), s("2027-01-17", "Lauf", 45, "Run", id = "c"), s("2027-01-26", "Ende", id = "z"))
        val snap = PlanDiff.parse(PlanDiff.format(PlanDiff.snapshot(old, today)!!))!!
        assertTrue(PlanDiff.diff(snap, old, today).isEmpty())
        // Zeit rückt weiter, Einheit erledigt: keine Änderung
        assertTrue(PlanDiff.diff(snap, old.map { if (it.optString("session_id") == "a") s("2027-01-14", "Schwelle", 75, status = "completed", id = "a") else it }, today.plusDays(1)).isEmpty())
        val new = listOf(s("2027-01-14", "Locker", 45, id = "a"), s("2027-01-17", "Lange Fahrt", 240, id = "b"), s("2027-01-15", "Technik", 50, "Swim"), s("2027-01-26", "Ende", id = "z"))
        val d = PlanDiff.diff(snap, new, today)
        assertEquals(listOf(PlanDiff.Kind.CHANGED, PlanDiff.Kind.NEW, PlanDiff.Kind.REMOVED, PlanDiff.Kind.MOVED).sorted(), d.map { it.kind }.sorted())
        assertNull(PlanDiff.snapshot(emptyList(), today)); assertNull(PlanDiff.parse("kaputt"))
    }
}
