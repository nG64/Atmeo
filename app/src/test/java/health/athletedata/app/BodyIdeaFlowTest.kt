package health.athletedata.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Motion
import health.athletedata.app.ui.SlideNav
import health.athletedata.app.ui.trail
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.compose.ui.test.performScrollTo

/** Oft gegessen, Magen und Körperkarte im Zusammenspiel mit dem ViewModel und den Demo-Daten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class BodyIdeaFlowTest {
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule(order = 0) val testActivity = object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
            val cn = android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java)
            val pm = org.robolectric.Shadows.shadowOf(app.packageManager)
            pm.addActivityIfNotPresent(cn)
            pm.addIntentFilterForActivity(cn, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
        }
    }
    @get:Rule(order = 1) val rule = createComposeRule()
    private val before = Motion.enabled
    private val app get() = RuntimeEnvironment.getApplication()

    @Before fun setUp() { I18n.lang = "de"; Motion.enabled = false }
    @After fun restore() { Motion.enabled = before; appPrefs(app).edit().clear().commit() }

    private fun demo(): AppViewModel { Demo.begin(appPrefs(app)); return AppViewModel(app) }
    private fun until(what: String, ok: () -> Boolean) { repeat(200) { rule.waitForIdle(); if (ok()) return; Thread.sleep(50) }; throw AssertionError("nicht erreicht: $what") }
    private fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun back() { rule.onAllNodes(hasContentDescription("Zurück")).onFirst().performClick(); rule.waitForIdle() }

    private val today = java.time.LocalDate.now()

    /** Oft Gegessenes mit einem Tipp eintragen und gleich zurücknehmen. */
    @Test fun frequentFoodInTheDemo() {
        val vm = demo(); vm.loadNutrition(); until("oft gegessen") { vm.frequentFood.value.isNotEmpty() }; val f = vm.frequentFood.value; assertTrue(f.all { it.times >= 2 } && f.size <= 4)
        rule.setContent { AthleteTheme { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { health.athletedata.app.ui.FrequentCard(health.athletedata.app.ui.NutritionUi(vm.nutrition.collectAsState().value, frequent = f, onLog = vm::logFood, onDelete = vm::deleteFood)) } } }
        val before = vm.nutrition.value!!.meals.size; rule.onNode(hasContentDescription("${f[0].food.name} eintragen")).performClick(); until("eingetragen") { shows(hasText("Rückgängig")) }
        assertEquals(before + 1, vm.nutrition.value!!.meals.size); rule.onNodeWithText("Rückgängig").performClick(); until("zurückgenommen") { vm.nutrition.value?.meals?.size == before && !shows(hasText("Rückgängig")) }
    }

    /** Körperkarte lädt die Einheiten bis fünf Wochen vor den ersten Beschwerden nach. */
    @Test fun bodyMapLoadsFarEnough() {
        Demo.begin(appPrefs(app)); Notes.save(appPrefs(app), listOf(120L, 4L).map { Notes.Note("$it", today.minusDays(it).toString(), Notes.Kind.PAIN, "Wade", 3, "", side = "L") }); val vm = AppViewModel(app)
        rule.setContent { AthleteTheme { health.athletedata.app.ui.BodyScreen(vm) {} } }; until("Wade") { shows(hasText("Wade links")) }
        until("weit genug") { vm.allSessions.value.let { !it.loading && (it.done || it.oldest?.isAfter(today.minusDays(155)) == false) } }; rule.waitForIdle(); assertTrue(!shows(hasText("Ältere Einheiten werden geladen", substring = true))); assertTrue(shows(hasText("2 Mal", substring = true)))
    }

    /** Nach einer langen Radfahrt fragt die Einheit nach dem Magen; die Antwort bleibt gespeichert. */
    @Test fun gutAfterALongRide() {
        val vm = demo(); vm.loadAllSessions(); until("Einheiten") { vm.allSessions.value.let { !it.loading && it.list.isNotEmpty() } }
        val rides = vm.allSessions.value.list.filter { AllSessions.group(it) == "ride" }; val long = rides.first { (it.minutes ?: 0.0) >= 95 }; val short = rides.first { (it.minutes ?: 99.0) < 80 }; var open by androidx.compose.runtime.mutableStateOf(short)
        rule.setContent { AthleteTheme { androidx.compose.runtime.key(open) { health.athletedata.app.ui.ActivityByDateScreen(vm, open.date, open.name) {} } } }; until("kurze Einheit") { shows(hasText(short.name, substring = true)) && shows(hasText("Einheit teilen", substring = true) or hasContentDescription("Teilen", substring = true)) }; assertTrue("kurz: keine Frage", !shows(hasText("Dein Magen", ignoreCase = true)))
        rule.runOnIdle { open = long }; until("Magen-Frage") { shows(hasText("Dein Magen", ignoreCase = true)) }
        fun pos() = rule.onAllNodes(hasText("Flau")).onFirst().getUnclippedBoundsInRoot().top
        var last = pos(); var calm = 0; until("Seite steht") { Thread.sleep(50); val now = pos(); calm = if (now == last) calm + 1 else 0; last = now; calm >= 8 }
        rule.onNodeWithText("Flau").performScrollTo().performClick(); until("gemerkt") { Gut.entries.value.size == 1 && shows(hasText("Was hattest du dabei?")) }; assertEquals("ride", Gut.entries.value[0].sport); Gut.load(appPrefs(app)); assertEquals(Gut.Feel.QUEASY, Gut.entries.value[0].feel)
        rule.runOnIdle { Gut.remove(appPrefs(app), Gut.entries.value[0].id) }
    }
}
