package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.TodayContent
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Vorschauen „übersichtlicher“: Plan ab heute, Ernährung offen, Fortschritt-Bereiche, Tagesantwort, Form-Skala. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2600dp-xxhdpi")
class ClarityShots {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun json(name: String) = JSONObject(res(name))

    private fun shot(file: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screenshots/$file.png") {
            AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { content() } }
        }

    @org.junit.Before fun setUp() {
        I18n.lang = "de"; health.athletedata.app.ui.ThemeState.mode = "dark"; health.athletedata.app.ui.ThemeState.dynamic = false
        health.athletedata.app.ui.Motion.enabled = false
    }

    private val fixedToday = java.time.LocalDate.of(2026, 11, 28)
    private fun planData(): PlanData {
        val a = json("plan_weeks.json").getJSONArray("sessions")
        val w = org.json.JSONArray(res("watch.json"))
        return PlanData((0 until a.length()).map { a.getJSONObject(it) }, (0 until w.length()).map { w.getString(it) }.toSet())
    }

    @Test fun plan() = shot("150a_plan") {
        health.athletedata.app.ui.PlanContent(planData(), fixedToday)
    }

    @Test fun nutrition() {
        val ui = health.athletedata.app.ui.NutritionUi(NutritionTest.day(), Nutrition.recent(NutritionTest.log(), NutritionTest.today),
            listOf(Nutrition.Favorite("Proteinshake", 120.0, 23.0, 2.0, 2.0)))
        shot("150b_ernaehrung") { health.athletedata.app.ui.NutritionContent(0, {}, ui, NutritionTest.plan(), today = NutritionTest.today, hour = 19) }
    }

    /** Morgens um 7, Nacht da, eine Einheit steht noch an. */
    @Test fun today() = shot("150d_heute") {
        val today = java.time.LocalDate.now()
        val r = SampleMorning.readiness(json("readiness.json")).put("as_of", today.toString())
        val p = json("pmc.json").put("form_status", "slightly fresh").put("tsb", 9.6)
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0).put("date", today.toString())
        val plan = JSONObject().put("sessions", org.json.JSONArray(listOf(
            JSONObject().put("date", today.toString()).put("sport", "Ride").put("title", "Tempofahrt – 4×8 min").put("targetDurationMin", 75).put("status", "planned"),
            JSONObject().put("date", today.plusDays(1).toString()).put("sport", "Run").put("title", "Dauerlauf – 40 min").put("targetDurationMin", 30).put("status", "planned"),
        )))
        TodayContent(TodayData(r, p, sleep, emptyList(), null, plan),
            name = "Alex", now = Greeting.Now(2.0, 3), hour = 7, today = today,
            milestones = listOf(Milestone("a", "⏳", "Noch 200 Tage bis Langdistanz Musterstadt", "Jede Einheit bringt dich näher ran.")))
    }

    private fun season(): Season {
        val rows = json("history.json").getJSONArray("rows").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        return Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", java.time.LocalDate.of(2027, 8, 1), 105.0,
            java.time.LocalDate.of(2026, 11, 23), 60.3, Season.dayPoints(rows), Season.plannedWeekly(json("plan120.json")))
    }

    /** Die bisherige Chip-Leiste (sieben Bereiche, seitlich scrollbar) zum Vergleich. */
    @Test fun progressOld() = shot("150c_fortschritt_alt") {
        androidx.compose.foundation.layout.Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf("Übersicht", "Bestwerte", "Kraft", "Körper", "Strecken", "Trends", "Was dir guttut").forEachIndexed { i, l ->
                androidx.compose.material3.FilterChip(selected = i == 3, onClick = {}, label = { androidx.compose.material3.Text(l) },
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = health.athletedata.app.ui.CardBg,
                        labelColor = health.athletedata.app.ui.TextSecondary, selectedContainerColor = health.athletedata.app.ui.TextPrimary,
                        selectedLabelColor = health.athletedata.app.ui.OnText), border = null)
            }
        }
        health.athletedata.app.ui.TrendsContent(health.athletedata.app.ui.TrendsUi(JSONObject().put("rows", json("history.json").getJSONArray("rows")), 3, today = season().history.last().date, days = season().history, ftp = 248.0))
    }

    /** Neu: vier Bereiche, darunter die zweite Ebene. */
    @Test fun progressNew() = shot("150c_fortschritt") {
        health.athletedata.app.ui.ProgressTabs(3) {}
        health.athletedata.app.ui.TrendsContent(health.athletedata.app.ui.TrendsUi(JSONObject().put("rows", json("history.json").getJSONArray("rows")), 3, today = season().history.last().date, days = season().history, ftp = 248.0))
    }

    @Test fun progressNewTrends() = shot("150c2_fortschritt_trends") {
        health.athletedata.app.ui.ProgressTabs(6) {}
    }

    @Test fun answerVariants() = shot("150e_antwort_varianten") {
        val today = java.time.LocalDate.now()
        val plan = JSONObject().put("sessions", org.json.JSONArray(listOf(
            JSONObject().put("date", today.toString()).put("sport", "Run").put("title", "Intervalle – 6×800 m").put("targetDurationMin", 55).put("status", "planned"))))
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            listOf("go_hard" to "train", "easy" to "reduce", "rest" to "rest").forEach { (v, c) ->
                val r = JSONObject().put("verdict", v).put("readiness_call", JSONObject().put("call", c))
                health.athletedata.app.ui.DayAnswerPreview(Greeting.answer(r, plan, today)!!)
            }
        }
    }

    @Test fun sleepAreas() = shot("150f_schlaf") { health.athletedata.app.ui.SleepContent(json("sleep.json"), 496.0) }

    /** Mahlzeiten mit Plus, eigene Einträge änderbar. */
    @Test fun mealPlus() {
        val log = NutritionTest.log()
        val e = log.getJSONArray("entries")
        (0 until e.length()).forEach { e.getJSONObject(it).put("id", "e$it").put("source", "manual") }
        val day = Nutrition.build(log, NutritionTest.noTargets, NutritionTest.daily(), NutritionTest.sessions, NutritionTest.plan(), NutritionTest.today, zone = NutritionTest.zone)!!
        val ui = health.athletedata.app.ui.NutritionUi(day)
        shot("151a_ernaehrung_plus") { health.athletedata.app.ui.NutritionContent(0, {}, ui, NutritionTest.plan(), today = NutritionTest.today, hour = 19) }
        shot("151b_mahlzeit_menge") {
            androidx.compose.foundation.layout.Box(Modifier.padding(top = 40.dp)) {
                health.athletedata.app.ui.MealSheetContent(Nutrition.Meal(null, "breakfast", "Apfelkuchen", 180.0, 2.0, 18.0, 8.0, "e1"), ui, startFactor = 1.5)
            }
        }
        shot("151c_mahlzeit_fremd") {
            androidx.compose.foundation.layout.Box(Modifier.padding(top = 40.dp)) {
                health.athletedata.app.ui.MealSheetContent(Nutrition.Meal(null, "lunch", "Nudeln mit Hähnchen", 880.0, 42.0, 105.0, 24.0, null), ui)
            }
        }
    }
}
