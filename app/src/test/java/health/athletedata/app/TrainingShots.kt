package health.athletedata.app

import health.athletedata.app.ui.*
import org.json.JSONObject
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

class TrainingShots : IdeaBase() {
    private val today = LocalDate.parse("2027-01-14")
    private val session = JSONObject("""{"sport":"Ride","date":"2027-01-14","title":"Schwelle 3 × 10 min","workoutBlocks":{"blocks":[
        {"kind":"warmup","durationSec":900,"targetPowerWatts":[150,185]},
        {"kind":"interval","repeats":3,"work":{"durationSec":600,"targetPowerWatts":[235,250],"targetCadence":[85,95]},"rest":{"kind":"rest","durationSec":300,"targetPowerWatts":[120,150]}},
        {"kind":"cooldown","durationSec":900,"targetPowerWatts":[120,150]}]}}""")
    private fun frame(title: String, c: @androidx.compose.runtime.Composable () -> Unit) = show { ExtraFrame(title, {}) { c() } }

    @Config(qualifiers = "w411dp-h860dp-420dpi")
    @Test fun n01() { val steps = CompanionLogic.steps(session, 250.0)
        frame("Trainings-Begleiter") { CompanionContent("Schwelle 3 × 10 min", steps, CompanionLogic.position(steps, 2_172_000), true, true, true) }; snap("n01_companion") }

    @Config(qualifiers = "w411dp-h1550dp-420dpi")
    @Test fun n02() { ThemeState.mode = "light"
        val f = LogSession.Form("Strength", today, "18:30", "50", rpe = 7, feel = 4, exercises = listOf(LogSession.Exercise("Kniebeuge", 3, 8, 60.0, null), LogSession.Exercise("Plank", 3, null, null, 45)))
        frame("Einheit nachtragen") { LogSessionContent(TrainingKit.Log(f), today, "Kraft Beine", listOf("Kreuzheben", "Ausfallschritt", "Rudern")) }; snap("n02_logsession") }

    private fun month() = (0..6).flatMap { w -> val mo = LocalDate.parse("2026-12-28").plusWeeks(w.toLong()); val f = if (w == 3) 0.5 else 1.0
        listOf(Triple(1, "run", 50), Triple(2, "ride", 90), Triple(3, "swim", 45), Triple(5, "ride", 200), Triple(6, "run", 75), Triple(6, "strength", 30)).map { (d, sp, m) ->
            val date = mo.plusDays(d.toLong())
            JSONObject().put("date", date.toString()).put("sport", sp).put("title", if (d == 5) "Lange Fahrt" else "Grundlage").put("targetDurationMin", (m * f).toInt()).put("status", if (date.isBefore(today)) "completed" else "planned") } }

    @Config(qualifiers = "w411dp-h900dp-420dpi")
    @Test fun n03() { val m = YearMonth.parse("2027-01")
        frame("Monatsplan") { MonthPlanContent(m, Load.Ok(MonthPlan.grid(m, month(), today)), today) }; snap("n03_monthplan") }

    @Test fun n04() {
        val t = (0..4500 step 5).toList(); val steps = PlanCompare.planSteps(session, 250.0)
        val w = t.map { sec -> val i = steps.indexOfLast { sec >= it.start }; val s = steps[i]; (if (i == 5 && sec - s.start > 360) 215.0 else (s.lo!! + s.hi!!) / 2) + kotlin.math.sin(sec / 17.0) * 5 }
        val n = List<Double?>(t.size) { null }
        val r = PlanCompare.compare(session, RideStream.Data(t, w, n, n, n, n, n), 250.0, 4500.0)!!
        frame("Soll und Ist") { PlanCompareContent("Schwelle 3 × 10 min", r) }; snap("n04_sollist") }

    @Config(qualifiers = "w411dp-h900dp-420dpi")
    @Test fun n05() { ThemeState.mode = "light"
        fun i(d: String, title: String, min: Int) = PlanDiff.Item("", LocalDate.parse(d), "Ride", title, min)
        val c = TrainingKit.Changes(listOf(PlanDiff.Change(PlanDiff.Kind.CHANGED, i("2027-01-19", "Schwelle 3 × 10 min", 75), i("2027-01-19", "Lockere Runde", 45)),
            PlanDiff.Change(PlanDiff.Kind.NEW, null, i("2027-01-21", "Schwimmen Technik", 50)),
            PlanDiff.Change(PlanDiff.Kind.MOVED, i("2027-01-23", "Lange Fahrt", 240), i("2027-01-24", "Lange Fahrt", 240))), 620, 640, LocalDate.parse("2027-01-18"))
        frame("Was hat sich geändert?") { PlanChangesContent(c) }; snap("n05_changes") }
}
