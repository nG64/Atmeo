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
import androidx.compose.ui.test.performScrollTo

/** Paket „Training“ im Zusammenspiel mit dem ViewModel und den Demo-Daten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class TrainingIdeaFlowTest {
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

    /** Intervalle aus den Demo-Einheiten, danach aus dem Speicher ohne neue Abfragen. */
    @Test fun keySessionsFromDemo() {
        val vm = demo(); vm.loadKeySessions(); until("durchgesehen") { vm.keySessions.value.let { it.started && !it.loading } }
        val st = vm.keySessions.value; assertEquals(null, st.error); assertEquals(st.total, st.seen); val g = KeySessions.groups(st.entries)
        println("KEYS ${st.total} Einheiten, ${st.entries.size} mit Intervallen, Gruppen " + g.joinToString { "${it.sport} ${it.title} ${it.entries.size} ${KeySessions.line(it)}" }); assertTrue(g.isNotEmpty())
        val again = AppViewModel(app); again.loadKeySessions(); until("aus dem Speicher") { again.keySessions.value.let { it.started && !it.loading } }; assertEquals(st.entries.size, again.keySessions.value.entries.size)
    }

    @Test fun weatherOnlyOutside() {
        val vm = demo(); val d = org.json.JSONObject(Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { today }, {}).respond("get_activity_detail", org.json.JSONObject().put("source_activity_id", "")))
        val a = d.getJSONObject("activity").put("sourceActivityId", "wetter").put("startLat", 50.0).put("startLng", 8.0).put("startTimeSec", today.minusDays(3).atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toEpochSecond())
        vm.loadSessionWeather(a); until("Wetter") { "wetter" in vm.sessionWeather.value }; assertTrue(vm.sessionWeather.value["wetter"] != null)
        a.remove("startLat"); a.put("sourceActivityId", "drinnen"); vm.loadSessionWeather(a); rule.waitForIdle(); Thread.sleep(100); assertTrue("drinnen" !in vm.sessionWeather.value)
    }

    /** Saison: Rennstrecke öffnen, Strecke liegt da, zurück an dieselbe Stelle. */
    @Test fun courseFromSeason() {
        val vm = demo(); rule.setContent { AthleteTheme { health.athletedata.app.ui.SeasonScreen(vm) {} } }
        val row = hasText("GPX laden", substring = true) and androidx.compose.ui.test.hasClickAction(); until("Saison") { shows(row) }
        // Warten, bis nachladende Karten nichts mehr verschieben
        fun pos() = rule.onAllNodes(row).onFirst().getUnclippedBoundsInRoot().top
        var last = pos(); var calm = 0; until("Seite steht") { Thread.sleep(50); val now = pos(); calm = if (now == last) calm + 1 else 0; last = now; calm >= 8 }
        rule.onAllNodes(row).onFirst().performScrollTo(); rule.waitForIdle(); val at = pos(); rule.onAllNodes(row).onFirst().performClick(); until("Rennstrecke") { shows(hasText("Noch keine Strecke")) }; assertEquals("eine Kopfzeile", 1, rule.onAllNodes(hasContentDescription("Zurück")).fetchSemanticsNodes().size)
        val race = (vm.season.value as Load.Ok).value.let { s -> s.upcomingRaces.first { it.date == s.raceDate } }
        rule.runOnIdle { Course.put(appPrefs(app), Course.key(race, "ride"), TrainingIdeaTest.course()) }; until("Strecke") { shows(hasText("Strecke abfliegen")) }
        rule.runOnIdle { Course.put(appPrefs(app), Course.key(race, "ride"), null) }; back(); until("Saison wieder da") { shows(row) }; assertEquals(at, rule.onAllNodes(row).onFirst().getUnclippedBoundsInRoot().top)
    }

    /** Ein Jahresziel lädt die Einheiten bis Januar nach. */
    @Test fun yearGoalLoadsTheYear() {
        val vm = demo(); OwnGoals.set(appPrefs(app), OwnGoals.What.RIDE, true, 5000.0); rule.setContent { AthleteTheme { health.athletedata.app.ui.TrainingScreen(vm, Modifier) } }
        rule.runOnIdle { vm.loadTraining() }; until("Ziel") { shows(hasText("Rad ${today.year}")) }
        until("Jahr geladen") { vm.allSessions.value.let { !it.loading && (it.done || it.oldest?.isAfter(today.withDayOfYear(1)) == false) } }; rule.waitForIdle(); assertTrue(!shows(hasText("Einheiten des Jahres werden geladen", substring = true)))
        OwnGoals.set(appPrefs(app), OwnGoals.What.RIDE, true, null); until("ohne Ziel") { shows(hasText("Wochen- oder Jahresziel", substring = true)) }
    }
}
