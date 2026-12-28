package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Wochen-Check, Kalender-Karte, Briefing und Export; alle Daten erfunden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class EverydayIdeaShots {
    @Before fun setUp() { I18n.lang = System.getenv("ATMEO_LANG") ?: "de"; ThemeState.mode = "dark"; ThemeState.dynamic = false; Motion.enabled = false; Detail.preview(false) }
    @After fun tearDown() { ThemeState.mode = "dark"; Detail.preview(false) }
    private fun json(n: String) = JSONObject(javaClass.classLoader!!.getResource(n)!!.readText())
    private val today = LocalDate.parse("2026-12-20")
    private val demo by lazy { Demo({ File("src/main/assets/demo/$it").readText() }, { today }, {}) }
    private fun call(n: String, vararg a: Pair<String, Any>) = JSONObject(demo.respond(n, JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }))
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
    private var page by mutableStateOf<@Composable () -> Unit>({})
    private var set = false
    private fun show(content: @Composable () -> Unit) {
        page = content
        if (!set) { set = true; rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { page() } } } }
        rule.waitForIdle()
    }
    private fun snap(file: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage("build/screenshots/$file.png") }

    private fun result(trip: Boolean): WeekCheck.Result { val x = EverydayIdeaTest; val c = x.cal(*x.work.filterIndexed { i, _ -> !trip || i != 1 }.toTypedArray(), *(if (trip) arrayOf(x.e(1, "06:00", "21:00", "Dienstreise")) else emptyArray())); val (a, b) = WeekCheck.range(x.sunday); return WeekCheck.check(x.week, c, emptyMap(), a, b, x.sunday, 1080) }

    // ---------- Wochen-Check ----------
    @Config(qualifiers = "w411dp-h1150dp-420dpi")
    @Test fun weekCheck() {
        var asked: WeekCheck.Move? = null; var added = emptyList<WeekCheck.Slot>(); val r = result(true); show { WeekCheckContent(r, onAdd = { added = it }, onCoach = { asked = it }) }; snap("210a_wochen_check")
        rule.onNodeWithText(t("Dem Coach vorschlagen", "Suggest to the coach")).performClick(); assertEquals("Schwelle 3 × 10 min", asked!!.slot.title)
        rule.onNodeWithText(t("4 Einheiten in den Kalender eintragen", "Add 4 sessions to your calendar")).performClick(); rule.onNodeWithText(t("Eintragen", "Add")).performClick(); assertEquals(4, added.size)
        ThemeState.mode = "light"; show { WeekCheckContent(result(false)) }; snap("210b_wochen_check_passt")
    }
    @Test fun weekCheckAsked() { val r = result(true); val m = r.moves[0]; show { WeekCheckContent(r, asked = mapOf("${CalendarPlan.key(m.slot.session)}>${m.to}" to "ok")) }; rule.onNodeWithText(t("✓ Dem Coach geschickt", "✓ Sent to the coach"), substring = true).assertExists() }
    @Test fun oldEntries() {
        val e = CalendarPlan.Entry("k", "1", "Tempolauf", EverydayIdeaTest.mon.plusDays(3).atTime(17, 0), 50); var gone: CalendarPlan.Entry? = null; show { WeekCheckContent(result(false), old = listOf(e), onRemove = { gone = it }) }; snap("210d_wochen_check_alt"); rule.onNodeWithText(t("Entfernen", "Remove")).performClick(); assertEquals(e, gone)
    }
    @Test fun noCalendar() { val (a, b) = WeekCheck.range(EverydayIdeaTest.sunday); show { WeekCheckContent(WeekCheck.check(EverydayIdeaTest.week, null, emptyMap(), a, b, EverydayIdeaTest.sunday, 0)) }; snap("210c_wochen_check_ohne_kalender") }

    // ---------- Kalender-Karte ----------
    @Test fun calendarCard() {
        var at = 0; var entry by mutableStateOf<CalendarPlan.Entry?>(null); var gone = 0
        show { Column(Modifier.padding(16.dp)) { CalendarCard(CalendarUi(entry, 17 * 60, null, { at = it; entry = CalendarPlan.Entry("k", "1", "Lauf", EverydayIdeaTest.mon.atTime(it / 60, it % 60), 45) }, { gone++; entry = null }), 45) } }; snap("211a_kalender_eintragen")
        rule.onNode(androidx.compose.ui.test.hasContentDescription(t("15 Minuten später", "15 minutes later"))).performClick(); rule.onNodeWithText(t("In den Kalender eintragen", "Add to calendar")).performClick(); assertEquals(17 * 60 + 15, at); snap("211b_kalender_steht")
        rule.onNodeWithText(t("Entfernen", "Remove")).performClick(); assertEquals(1, gone)
    }

    // ---------- Briefing ----------
    @Test fun listen() {
        val a = Greeting.Answer(t("Trainieren wie geplant", "Train as planned"), t("Bereitschaft 84 %. Heute steht ein lockerer Lauf an.", "Readiness 84%. An easy run is planned today."), 0); var st by mutableStateOf<Speaker.State>(Speaker.State.Idle); val lines = listOf(t("Guten Morgen, Alex.", "Good morning, Alex."), t("Deine Bereitschaft liegt bei 84 Prozent. Du kannst wie geplant trainieren.", "Your readiness is 84 percent. You can train as planned."))
        show { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.DayAnswerPreview(a, health.athletedata.app.ui.ListenUi(lines, st, { st = Speaker.State.Speaking(1) }, { st = Speaker.State.Idle })) } }; snap("212a_anhoeren")
        rule.onNodeWithText(t("Anhören", "Listen")).performClick(); rule.onNodeWithText(lines[1]).assertExists(); snap("212b_anhoeren_laeuft"); rule.onNodeWithText(t("Stopp", "Stop")).performClick(); assertTrue(st is Speaker.State.Idle)
    }

    // ---------- Export ----------
    @Test fun export() {
        val list = (0L..500L step 3).map { Progress.Session(today.minusDays(it).toString(), "Lauf", 8.0, 45.0, "run") }; var st by mutableStateOf(AllSessions.State(list.take(20), today.minusDays(60))); var more = 0
        show { Column(Modifier.padding(16.dp)) { ExportContent(st, today) { more++ } ; androidx.compose.foundation.layout.Spacer(Modifier.padding(6.dp)); GpxRow("x.gpx") { null } } }; assertEquals("lädt selbst nach", 1, more); snap("213a_export_laedt")
        st = AllSessions.State(list, today.minusDays(500)); rule.onNodeWithText(t("12 Monate", "12 months")).performClick(); snap("213b_export")
    }
}
