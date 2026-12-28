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

/** Wochen-Check, Kalender, Vorlesen und Export im Zusammenspiel mit dem ViewModel und den Demo-Daten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class EverydayIdeaFlowTest {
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

    private fun plan(vm: AppViewModel) = (vm.plan.value as Load.Ok).value.sessions

    /** Plan → Wochen-Check: alles eintragen, danach stehen die Einheiten im Kalender und zählen nicht als fremde Termine. */
    @Test fun weekCheckAndCalendar() {
        val vm = demo(); vm.loadPlan(); rule.setContent { AthleteTheme { health.athletedata.app.ui.PlanScreen(vm, Modifier) } }; until("Plan") { shows(hasText("Wochen-Check")) }; rule.onNodeWithText("Wochen-Check").performClick()
        until("Ergebnis") { vm.weekCalendar.value.json != null && shows(hasText("Einheit", substring = true) and hasText("·", substring = true)) }; assertEquals(1, rule.onAllNodes(hasContentDescription("Zurück")).fetchSemanticsNodes().size)
        val (a, b) = WeekCheck.range(today); fun check() = WeekCheck.check(plan(vm), vm.weekCalendar.value.json, vm.pool.value, a, b, today, 0)
        val r = check(); println("WOCHE ${r.from} ${WeekCheck.headline(r)} ${r.days.map { d -> d.slots.map { it.title + " " + (it.time ?: it.why) } }} ${r.moves.map(WeekCheck::line)}"); val fit = r.slots.filter { it.start != null }; assertTrue(fit.isNotEmpty())
        rule.runOnIdle { fit.forEach { vm.addToCalendar(it.session, it.start!!) } }; until("eingetragen") { CalendarPlan.entries.value.size == fit.size && vm.calendarStatus.value.isEmpty() }; assertTrue(CalendarPlan.entries.value.all { it.id.startsWith("demo-event-") })
        rule.runOnIdle { vm.loadWeekCalendar() }; until("neu geladen") { !vm.weekCalendar.value.loading }; val again = check(); assertEquals(fit.map { it.start }, again.slots.filter { it.start != null }.map { it.start }); assertEquals("eigene Einträge sind keine Termine", r.days.map { it.events }, again.days.map { it.events })
        rule.runOnIdle { fit.forEach { vm.removeFromCalendar(it.session) } }; until("entfernt") { CalendarPlan.entries.value.isEmpty() && vm.calendarStatus.value.isEmpty() }
        rule.runOnIdle { vm.loadWeekCalendar() }; until("wieder wie vorher") { !vm.weekCalendar.value.loading }; assertEquals(r.days.map { it.events }, check().days.map { it.events }); back(); until("Plan wieder da") { shows(hasText("Diese Woche", ignoreCase = true)) }
    }

    /** Geplante Einheit: Kalender-Karte mit passender Uhrzeit. */
    @Test fun calendarCardOnASession() {
        val vm = demo(); vm.loadPlan(); until("Plan") { vm.plan.value is Load.Ok }; val s = plan(vm).first { it.optString("status") == "planned" && it.optString("sport") != "Rest" && it.optString("date") > today.toString() }
        rule.setContent { AthleteTheme { health.athletedata.app.ui.PlanSessionScreen(s, emptySet(), calendar = health.athletedata.app.ui.calendarUi(vm, s)) {} } }; until("Karte") { shows(hasText("In den Kalender eintragen")) }
        rule.onNodeWithText("In den Kalender eintragen").performScrollTo().performClick(); until("steht") { shows(hasText("Steht in deinem Kalender")) }; rule.onNodeWithText("Entfernen").performScrollTo().performClick(); until("weg") { shows(hasText("In den Kalender eintragen")) }
    }

    /** Aufzeichnung einer Demo-Fahrt als GPX, Tabelle über das ganze Jahr. */
    @Test fun exports() {
        val vm = demo(); vm.loadAllSessions(); until("Einheiten") { vm.allSessions.value.let { !it.loading && it.list.isNotEmpty() } }; val ride = vm.allSessions.value.list.first { AllSessions.group(it) == "ride" && (it.minutes ?: 0.0) > 90 }; vm.loadActivityByDate(ride.date, ride.name); until("Einheit") { vm.activity.value is Load.Ok }
        val a = (vm.activity.value as Load.Ok).value.getJSONObject("activity"); val x = kotlinx.coroutines.runBlocking { vm.gpx(a.getString("sourceActivityId"), null, a) }; assertTrue("GPX", x != null && x.contains("<trkpt") && x.contains("<gpxtpx:hr>") && x.contains("<name>")); assertTrue("eigener Leser", OwnRoute.raw(x!!.byteInputStream())!!.points.size > 20)
        rule.setContent { AthleteTheme { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { health.athletedata.app.ui.ExportCard(vm) } } }; until("Jahr geladen") { shows(hasText("Einheiten speichern", substring = true)) }
    }

    /** „Anhören“ spricht die Sätze der Reihe nach, „Stopp“ bricht ab. */
    @Test fun speaks() {
        val sp = Speaker(app); sp.say(listOf("Eins.", "Zwei.")); val tts = org.robolectric.shadows.ShadowTextToSpeech.getLastTextToSpeechInstance(); val sh = org.robolectric.Shadows.shadowOf(tts); assertTrue(sp.state.value is Speaker.State.Starting)
        org.robolectric.shadows.ShadowTextToSpeech.addLanguageAvailability(java.util.Locale.GERMANY); org.robolectric.shadows.ShadowTextToSpeech.addLanguageAvailability(java.util.Locale.GERMAN); sh.onInitListener.onInit(android.speech.tts.TextToSpeech.SUCCESS); org.robolectric.shadows.ShadowLooper.idleMainLooper(); println("STIMME ${sh.spokenTextList} ${sp.state.value}"); assertEquals(listOf("Eins.", "Zwei."), sh.spokenTextList)
        sp.stop(); assertTrue(sp.state.value is Speaker.State.Idle && sh.isStopped); sp.close(); assertTrue(sh.isShutdown)
        val none = Speaker(app); none.say(listOf("Hallo.")); org.robolectric.Shadows.shadowOf(org.robolectric.shadows.ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(android.speech.tts.TextToSpeech.ERROR); org.robolectric.shadows.ShadowLooper.idleMainLooper(); assertTrue(none.state.value is Speaker.State.Failed)
    }
}
