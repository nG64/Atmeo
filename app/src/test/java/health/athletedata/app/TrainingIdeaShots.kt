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
import androidx.compose.ui.test.performScrollTo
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

/** Rennstrecke mit Tempoplan, Was-wäre-wenn, Schlüsseleinheiten, Ziele, Wetter zur Einheit, Zeitfenster; alle Daten erfunden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class TrainingIdeaShots {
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

    // ---------- Rennstrecke ----------
    private val estimate = TriEstimate.estimate(TriEstimate.Inputs(98.0, 248.0, 76.0, 11885.0, 13960.0, 3.8, 180.0, 42.2, 1200.0))!!
    private val main by lazy { CourseRace(TrainingIdeaTest.race, Distances(3.8, 180.0, 42.2), estimate, RaceFuel.plan(estimate, 20.0)) }
    private val short by lazy { CourseRace(Race("Mitteldistanz Musterstadt", LocalDate.parse("2027-06-13"), "B", null), Distances(1.9, 90.0, 21.1), estimate, RaceFuel.plan(estimate, 20.0)) }
    @Config(qualifiers = "w411dp-h2700dp-420dpi")
    @Test fun course() {
        val c = TrainingIdeaTest.course(); val p = main.plan("ride", c)!!
        show { CourseContent(main, "ride", c, p) }; snap("190a_rennstrecke")
        show { CourseContent(main, "ride", c, p, startPick = p.parts.indexOfFirst { it.kind == CoursePlan.Kind.UP }) }; snap("190b_rennstrecke_anstieg")
        ThemeState.mode = "light"; show { CourseContent(main, "run", c, main.plan("run", c)) }; snap("190c_rennstrecke_lauf_hell")
    }
    @Test fun courseStart() {
        show { CourseContent(main, "ride", null, null) }; snap("190d_rennstrecke_leer")
        val flat = Course.read(TrainingIdeaTest.gpx(ele = false).byteInputStream(), "x")!!; show { CourseContent(main, "ride", flat, main.plan("ride", flat)) }; snap("190e_rennstrecke_ohne_hoehen")
    }
    @Test fun courseTapsPart() {
        val c = TrainingIdeaTest.course(); var file = 0; show { CourseContent(main, "ride", c, main.plan("ride", c), onFile = { file++ }) }
        rule.onNodeWithText(t("Andere Datei", "Other file")).performScrollTo().performClick(); assertEquals(1, file)
        rule.onAllNodesWithText(t("Anstieg", "Climb"), substring = true)[0].performScrollTo().performClick(); rule.waitForIdle()
    }
    @Test fun courseCardAndFlight() {
        val prefs = appPrefs(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()); val c = TrainingIdeaTest.course()
        Course.put(prefs, Course.key(main.race, "ride"), c); Course.put(prefs, Course.key(main.race, "run"), c); var opened = ""; val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        show { Column(Modifier.padding(16.dp)) { CoursesCard(listOf(main, short)) { opened = it.name } } }; snap("190f_rennstrecke_karte"); rule.onNodeWithText(short.race.name).performClick(); assertEquals(short.race.name, opened)
        val share = courseShareContent(main, "ride", c, main.plan("ride", c), air = false) {}; assertTrue(share.cards.map { it.key }.toString(), share.cards.any { it.key == "relief" })
        val sel = ShareSel(share.title, share.stats.take(4), emptyList())
        listOf("relief", "poster").forEach { k -> val b = share.cards.first { it.key == k }.render(ctx, sel, ShareFormat.STORY); File("build/screenshots/190g_rennstrecke_$k.png").outputStream().use { o -> b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) } }
        Course.put(prefs, Course.key(main.race, "ride"), null); Course.put(prefs, Course.key(main.race, "run"), null)
    }

    // ---------- Saison: Was wäre, wenn ----------
    private fun season(): Season {
        val rows = json("history.json").getJSONArray("rows").objects()
        return Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", LocalDate.of(2027, 8, 1), 105.0, LocalDate.of(2026, 11, 23), 60.3, Season.dayPoints(rows), Season.plannedWeekly(json("plan120.json")), plannedDaily = Season.plannedDaily(json("plan120.json")))
    }
    @Config(qualifiers = "w411dp-h700dp-420dpi")
    @Test fun whatIf() {
        val s = season(); val day = s.history.last().date; val plan = FormCurve.of(s, day)!!
        FormCurve.What.entries.forEach { w -> show { Column(Modifier.padding(16.dp)) { FormCurveCard(plan, day, w, if (w == FormCurve.What.PLAN) null else FormCurve.whatIf(s, day, w)) {} } }; snap("191_waswaerewenn_${w.name.lowercase()}") }
        var picked: FormCurve.What? = null; show { Column(Modifier.padding(16.dp)) { FormCurveCard(plan, day) { picked = it } } }; rule.onNodeWithText(FormCurve.What.SICK.title).performClick(); assertEquals(FormCurve.What.SICK, picked)
    }

    // ---------- Ziele ----------
    private val sessions by lazy { val (a, e) = AllSessions.chunk(today); Progress.sessions(call("analyze_pattern", "view" to "sessions", "start" to a.toString(), "end" to e.toString())) }
    @Test fun goals() {
        val g = listOf(OwnGoals.Goal(OwnGoals.What.HOURS, false, 12.0), OwnGoals.Goal(OwnGoals.What.RUN, false, 20.0), OwnGoals.Goal(OwnGoals.What.RIDE, true, 6000.0))
        val list = sessions + (1..40).map { Progress.Session(LocalDate.parse("2026-01-05").plusDays(it * 5L).toString(), "Ausfahrt", 100.0, 200.0, "ride") }
        show { Column(Modifier.padding(16.dp)) { GoalsCard(g.map { OwnGoals.of(it, list, today) }, today) {} } }; snap("192a_ziele")
        show { Column(Modifier.padding(16.dp)) { GoalsCard(emptyList(), today) {} } }; snap("192b_ziele_leer")
    }
    @Test fun goalsFields() {
        val e = GoalsEdit(listOf(OwnGoals.Goal(OwnGoals.What.HOURS, false, 8.0))); var deleted = 0; show { Column(Modifier.background(CardBg).padding(24.dp)) { GoalsFields(e) { deleted++ } } }
        assertEquals(8.0, e.value!!, 0.0); snap("192c_ziele_dialog"); rule.onNodeWithText(t("Ziel löschen", "Delete goal")).performClick(); assertEquals(1, deleted)
        rule.onNodeWithText(t("Jahr", "Year")).performClick(); rule.onNodeWithText(OwnGoals.What.RIDE.title).performClick(); assertEquals(null, e.value); rule.onNodeWithText("%,d km".format(I18n.locale, 5000)).performClick(); rule.waitForIdle()
        assertEquals(Triple(OwnGoals.What.RIDE, true, 5000.0), Triple(e.what, e.year, e.value)); e.type("7,5 x"); assertEquals(7.5, e.value!!, 0.0); e.type("0"); assertEquals(null, e.value)
    }

    // ---------- Schlüsseleinheiten ----------
    private fun key(d: String, sport: String, n: Int, len: Int, w: Double?, kmh: Double, hr: Double?) = KeySessions.Entry(LocalDate.parse(d), "x", sport, n, len, false, w, kmh, hr)
    private val keys = listOf(key("2026-07-14", "ride", 3, 480, 226.0, 34.0, 164.0), key("2026-08-20", "ride", 4, 480, 231.0, 34.0, 163.0), key("2026-10-06", "ride", 4, 480, 238.0, 35.0, 164.0), key("2026-12-10", "ride", 5, 480, 246.0, 36.0, 162.0),
        key("2026-09-03", "run", 5, 180, null, 13.6, 168.0), key("2026-11-26", "run", 6, 180, null, 14.1, 169.0))
    @Config(qualifiers = "w411dp-h1250dp-420dpi")
    @Test fun keySessions() {
        var open: KeySessions.Entry? = null; show { KeySessionsContent(KeySessions.State(keys, 48, 48, false, true), onOpen = { open = it }) }; snap("193a_schluesseleinheiten")
        rule.onNodeWithText(prettyDate("2026-12-10")).performClick(); assertEquals(LocalDate.parse("2026-12-10"), open?.date)
    }
    @Test fun keySessionsLoading() { show { KeySessionsContent(KeySessions.State(emptyList(), 12, 48, true, true)) }; snap("193b_schluesseleinheiten_laden"); show { KeySessionsContent(KeySessions.State(emptyList(), 48, 48, false, true)) }; snap("193c_schluesseleinheiten_leer") }

    // ---------- Wetter ----------
    @Test fun weather() {
        val d = json("ride_detail.json"); val w = SessionWeather.At(3.0, -1.0, 24.0, 0.0, 80.0, 3)
        show { ActivityContent(d, "Schwelle – 3 × 8 min", trace = StreamUi(RideStream.parse(RideStream.demo()), false, 248.0), onRate = { _, _ -> }, weather = w to SessionWeather.line(w, "ride", 62.0, 8040.0, 178.0, 86.0, 0.5, 0.25)) }
        rule.onNodeWithText(t("gefühlt −1 °C", "feels like −1 °C"), substring = true).performScrollTo(); snap("194a_wetter_zur_einheit")
    }
    @Test fun rainWindow() {
        val now = LocalDate.now(); val times = JSONArray((0..23).map { "%sT%02d:00".format(now, it) })
        val wet = Weather.wet(JSONObject().put("hourly", JSONObject().put("time", times).put("precipitation_probability", JSONArray((0..23).map { if (it in 16..18) 85 else 5 })).put("precipitation", JSONArray((0..23).map { if (it in 16..18) 1.4 else 0.0 }))), now)
        val plan = JSONObject().put("sessions", JSONArray(listOf(JSONObject().put("date", now.toString()).put("sport", "Run").put("title", "Dauerlauf 50 min").put("targetDurationMin", 50).put("status", "planned").put("session_id", "a"))))
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0).put("date", now.toString())
        show { TodayContent(TodayData(SampleMorning.readiness(json("readiness.json")).put("as_of", now.toString()), json("pmc.json"), sleep, emptyList(), null, plan), name = "Alex", now = Greeting.Now(9.0, 61), hour = 9, today = now, wet = wet) }
        assertTrue(rule.onAllNodesWithText(t("trocken", "dry"), substring = true).fetchSemanticsNodes().isNotEmpty()); rule.onAllNodesWithText(t("trocken", "dry"), substring = true)[0].performScrollTo(); snap("194b_zeitfenster_regen")
    }
}
