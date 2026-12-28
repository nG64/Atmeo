package health.athletedata.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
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

/** Zurück aus einer Einheit: Die Liste steht noch da, wo man sie verlassen hat – mit Suchtext und Filter. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class BackKeepsPlaceTest {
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

    @Test fun trailForgetsWhatWasClosed() {
        assertEquals(listOf("a", "b", "c"), trail(trail(listOf("a"), "b"), "c"))
        assertEquals(listOf("a", "b"), trail(listOf("a", "b", "c"), "b"))
        assertEquals(listOf("a"), trail(listOf("a", "b", "c"), "a"))
        assertEquals(listOf("a", "b"), trail(listOf("a", "b"), "b"))
    }

    // ---------- Seitenwechsel allein ----------

    private var page by mutableStateOf<String?>(null)
    @androidx.compose.runtime.Composable private fun Pages() = SlideNav(page) { p -> when (p) {
        null -> Text("Start")
        "liste" -> { var taps by rememberSaveable { mutableStateOf(0) }
            Column { Text("Tipps $taps", Modifier.clickable { taps++ })
                LazyColumn(Modifier.fillMaxSize()) { items(200) { Text("Zeile $it", Modifier.height(48.dp)) } } } }
        else -> Text("Seite $p")
    } }
    private fun go(p: String?) { rule.runOnIdle { page = p }; rule.waitForIdle() }
    private fun top(text: String) = rule.onNodeWithText(text).getUnclippedBoundsInRoot().top
    private fun scrolled() { go("liste"); rule.onNodeWithText("Tipps 0").performClick(); rule.onNode(hasScrollToNodeAction()).performScrollToIndex(120) }

    private fun walk() {
        scrolled(); val at = top("Zeile 121")
        go("einheit"); rule.onNodeWithText("Zeile 121").assertDoesNotExist()
        go("liste"); assertEquals(at, top("Zeile 121")); rule.onNodeWithText("Tipps 1").assertIsDisplayed()
        // Von einer Einheit direkt zur nächsten und dann zurück
        go("einheit"); go("vergleich"); go("liste"); assertEquals(at, top("Zeile 121"))
        // Liste geschlossen: beim nächsten Öffnen wieder von oben
        go(null); go("liste"); rule.onNodeWithText("Zeile 0").assertIsDisplayed(); rule.onNodeWithText("Tipps 0").assertIsDisplayed()
    }
    @Test fun listStays() { rule.setContent { Pages() }; walk() }
    @Test fun listStaysWithAnimation() { Motion.enabled = true; rule.setContent { Pages() }; walk() }

    /** App im Hintergrund beendet oder Handy gedreht, während die Einheit offen war. */
    @Test fun listStaysAfterRestart() {
        val again = StateRestorationTester(rule); again.setContent { Pages() }
        scrolled(); val at = top("Zeile 121"); go("einheit")
        again.emulateSavedInstanceStateRestore(); go("liste"); assertEquals(at, top("Zeile 121"))
        go("einheit"); again.emulateSavedInstanceStateRestore(); go("liste"); go(null); go("liste"); rule.onNodeWithText("Zeile 0").assertIsDisplayed()
    }

    // ---------- Die echten Seiten mit den Demo-Daten ----------

    private fun demo(): AppViewModel { Demo.begin(appPrefs(app)); return AppViewModel(app) }
    private fun until(what: String, ok: () -> Boolean) { repeat(200) { rule.waitForIdle(); if (ok()) return; Thread.sleep(50) }; throw AssertionError("nicht erreicht: $what") }
    private fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private val list get() = rule.onNode(hasScrollToNodeAction())
    /** Kachel „Alle Einheiten“ in der Übersicht (die Überschrift der Liste heißt genauso, lässt sich aber nicht antippen). */
    private val tile = hasText("Alle Einheiten") and androidx.compose.ui.test.hasClickAction()
    private fun back() { rule.onAllNodes(hasContentDescription("Zurück")).onFirst().performClick(); rule.waitForIdle() }

    /** Weit unten eine Einheit öffnen, ansehen, zurück: dieselbe Zeile an derselben Stelle. */
    private fun openAndReturn(vm: AppViewModel, s: Progress.Session) {
        val row = hasText(s.name) and hasText(health.athletedata.app.ui.prettyDate(s.date))
        list.performScrollToNode(row); rule.waitForIdle(); val at = rule.onNode(row).getUnclippedBoundsInRoot().top
        rule.onNode(row).performClick(); until("Einheit offen") { !shows(row) && vm.activity.value is Load.Ok }
        back(); until("Liste da") { shows(hasScrollToNodeAction()) }
        assertTrue("Zeile weg", shows(row)); assertEquals(at, rule.onNode(row).getUnclippedBoundsInRoot().top)
    }

    @Test fun allSessionsStayInAugust() {
        val vm = demo(); rule.setContent { AthleteTheme { health.athletedata.app.ui.TrainingScreen(vm, Modifier) } }
        rule.runOnIdle { vm.loadTraining() }; until("Training") { shows(tile) }
        rule.onNode(tile).performClick()
        until("Einheiten") { vm.allSessions.value.let { it.list.size > 20 && !it.loading } }
        rule.runOnIdle { vm.loadAllSessions(more = true) }; until("ältere") { !vm.allSessions.value.loading }
        val all = vm.allSessions.value.list; val old = all[all.size * 3 / 4]
        openAndReturn(vm, old)
        // Auch Filter und Suchtext bleiben
        list.performScrollToIndex(0); rule.onAllNodesWithText("Laufen").onFirst().performClick(); rule.waitForIdle()
        val runs = AllSessions.filter(all, "run", "") { "Laufen" }; openAndReturn(vm, runs[runs.size / 2])
        list.performScrollToIndex(0); rule.onAllNodes(hasText("Laufen")).onFirst().assertIsSelected()
        // Seite geschlossen und neu geöffnet: von oben, ohne Filter
        back(); until("Training wieder da") { shows(tile) }; rule.onNode(tile).performClick(); rule.waitForIdle()
        rule.onNode(hasSetTextAction()).assertIsDisplayed(); rule.onAllNodes(hasText("Alle")).onFirst().assertIsSelected()
    }

    @Test fun searchKeepsItsHits() {
        val vm = demo(); rule.setContent { AthleteTheme { health.athletedata.app.ui.SearchScreen(vm, {}, {}, {}) } }
        until("Einheiten") { vm.allSessions.value.let { it.list.isNotEmpty() && !it.loading } }
        val s = vm.allSessions.value.list.first { it.name.length > 4 }
        rule.onNode(hasSetTextAction()).performTextInput(s.name); rule.waitForIdle()
        rule.onAllNodes(hasText(s.name, substring = true) and !hasSetTextAction()).onFirst().performClick(); until("Einheit") { !shows(hasSetTextAction()) }
        back(); until("Suche") { shows(hasSetTextAction()) }; rule.onNode(hasSetTextAction() and hasText(s.name)).assertIsDisplayed()
    }

    /** Die Sportart-Liste wird beim Zurückkommen nicht neu geladen, eine andere Sportart schon. */
    @Test fun sportListIsNotRebuilt() {
        val vm = demo(); vm.loadSportSessions("ride", 28); until("Rad") { (vm.sportSessions.value as? Load.Ok)?.refreshing == false }
        val first = vm.sportSessions.value; vm.loadSportSessions("ride", 28); assertTrue(vm.sportSessions.value === first)
        vm.loadSportSessions("ride", 28, force = true); assertTrue("Inhalt bleibt beim Neuladen stehen", (vm.sportSessions.value as Load.Ok).refreshing)
        until("neu") { (vm.sportSessions.value as? Load.Ok)?.refreshing == false }
        vm.loadSportSessions("run", 28); assertEquals(Load.Loading, vm.sportSessions.value); until("Laufen") { (vm.sportSessions.value as? Load.Ok)?.refreshing == false }
    }

    /** Einstellungen: Unterseite beginnt oben, die Übersicht bleibt stehen. */
    @Test @Config(sdk = [34], qualifiers = "w400dp-h480dp-xxhdpi") fun settingsOverviewStays() {
        runCatching { androidx.work.WorkManager.initialize(app, androidx.work.Configuration.Builder().setExecutor { it.run() }.build()) }
        rule.setContent { AthleteTheme { health.athletedata.app.ui.SettingsDialog("sk_soma_test", health.athletedata.app.notify.NotifySettings(), {}, { _, _ -> }, {}) } }
        val row = rule.onNodeWithText("Über die App"); row.performScrollTo(); rule.waitForIdle(); val at = row.getUnclippedBoundsInRoot().top
        rule.onNodeWithText("Einstellungen").assertIsNotDisplayed()
        row.performClick(); rule.waitForIdle(); rule.onNode(hasContentDescription("Zurück")).assertIsDisplayed()
        back(); assertEquals(at, rule.onNodeWithText("Über die App").getUnclippedBoundsInRoot().top)
    }

    @Test @Config(sdk = [34], qualifiers = "w400dp-h480dp-xxhdpi") fun strengthListStays() {
        val d = Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { java.time.LocalDate.parse("2026-12-20") }, {})
        val list = Progress.strength(org.json.JSONObject(d.respond("hevy_get_workouts", org.json.JSONObject())).optJSONArray("workouts"))
        rule.setContent { AthleteTheme { health.athletedata.app.ui.StrengthContent(list) } }
        val row = rule.onAllNodesWithText(list.last().name).onLast(); row.performScrollTo(); rule.waitForIdle(); val at = row.getUnclippedBoundsInRoot().top
        row.performClick(); until("Übung offen") { shows(hasContentDescription("Zurück")) }
        back(); assertEquals(at, rule.onAllNodesWithText(list.last().name).onLast().getUnclippedBoundsInRoot().top)
    }
}
