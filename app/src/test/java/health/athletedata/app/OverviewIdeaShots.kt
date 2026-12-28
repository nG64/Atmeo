package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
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

/** Kurzes Heute, Galerie, Einfach/Ausführlich, Sprungleiste, Wischen, angepinnte Werte; alle Daten erfunden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class OverviewIdeaShots {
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

    // ---------- Heute ----------
    @Composable private fun Today(brief: Boolean, open: Boolean = false) {
        val now = LocalDate.now()
        val r = SampleMorning.readiness(json("readiness.json")).put("as_of", now.toString())
        val p = json("pmc.json").put("form_status", "slightly fresh").put("tsb", 9.6)
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0).put("date", now.toString())
        val plan = JSONObject().put("sessions", JSONArray(listOf(
            JSONObject().put("date", now.toString()).put("sport", "Ride").put("title", "Tempofahrt – 4×8 min").put("targetDurationMin", 75).put("status", "planned"),
            JSONObject().put("date", now.plusDays(1).toString()).put("sport", "Run").put("title", "Dauerlauf – 40 min").put("targetDurationMin", 40).put("status", "planned"))))
        val food = NutritionUi(NutritionTest.day(), Nutrition.recent(NutritionTest.log(), NutritionTest.today), emptyList())
        TodayContent(TodayData(r, p, sleep, emptyList(), null, plan), name = "Alex", now = Greeting.Now(2.0, 3), hour = 7, today = now, nutrition = food,
            milestones = listOf(Milestone("a", "⏳", "Noch 200 Tage bis Langdistanz Musterstadt", "Jede Einheit bringt dich näher ran.")), brief = brief, startOpen = open)
    }
    @Config(qualifiers = "w411dp-h1500dp-420dpi")
    @Test fun todayBrief() {
        show { Today(false) }; snap("170a_heute_lang")
        show { Today(true) }; snap("170b_heute_kurz"); val more = rule.onNodeWithText(t("Mehr anzeigen", "Show more")); more.assertIsDisplayed(); more.performClick(); snap("170c_heute_kurz_offen")
        rule.onNodeWithText(t("Weniger anzeigen", "Show less")).assertExists()
    }
    @Config(qualifiers = "w411dp-h1100dp-420dpi")
    @Test fun todayLayout() {
        var top by mutableStateOf(TodayLayout.topDefault(false))
        show { TodayLayoutScreen(TodayLayout.DEFAULT, {}, brief = true, onBrief = {}, top = top, onTop = { c, on -> top = if (on) top + c else top - c }) {} }; snap("170d_heute_anpassen")
    }

    // ---------- Einheit ----------
    private val riding by lazy { StreamUi(RideStream.parse(RideStream.demo()), false, 248.0) }
    private val here = Progress.Session("2026-12-19", "Runde am See", 62.0, 134.0, "ride")
    private val newer = Progress.Session("2026-12-20", "Lockerer Dauerlauf", 9.4, 52.0, "run"); private val older = Progress.Session("2026-12-17", "Schwimmen Technik", 2.1, 48.0, "swim")
    @Composable private fun Ride() = ActivityContent(json("ride_detail.json"), "Schwelle – 3 × 8 min", trace = riding, onRate = { _, _ -> }, neighbours = { NeighbourRow(newer, older) {} })
    @Test fun jumpBar() {
        show { Ride() }; snap("171a_sprungleiste")
        rule.onNodeWithText(t("Zonen", "Zones")).performClick(); snap("171b_sprungleiste_zonen")
        rule.onNodeWithText(t("Zonen", "Zones")).assertIsSelected()
        rule.onNodeWithText(t("Überblick", "Overview")).performClick(); rule.waitForIdle(); rule.onNodeWithText(t("Überblick", "Overview")).assertIsSelected()
    }
    @Config(qualifiers = "w411dp-h3600dp-420dpi")
    @Test fun simpleRide() {
        show { Ride() }; snap("172a_einheit_ausfuehrlich"); assertTrue(rule.onAllNodesWithText("NP", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        Detail.preview(true); rule.waitForIdle(); snap("172b_einheit_einfach"); assertEquals(0, rule.onAllNodesWithText("NP", substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
    }
    @Test fun detailSetting() { show { androidx.compose.foundation.layout.Column(Modifier) { DetailCard() } }; snap("172c_anzeige") }
    @Test fun swipeOpensNeighbours() {
        val went = mutableListOf<String>()
        show { SwipeFrame(newer, older, { went += it.name }) { Column(Modifier.fillMaxSize().background(CardBg)) { androidx.compose.material3.Text(here.name) } } }
        rule.onRoot().performTouchInput { swipeLeft() }; rule.waitForIdle(); rule.onRoot().performTouchInput { swipeRight() }; rule.waitForIdle()
        assertEquals(listOf(older.name, newer.name), went)
        rule.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(-40f, 0f)); advanceEventTime(400); moveBy(androidx.compose.ui.geometry.Offset(-20f, 0f)); advanceEventTime(400); up() }; rule.waitForIdle()
        assertEquals("Kleines Wackeln blättert nicht", 2, went.size)
    }

    // ---------- Fortschritt ----------
    private val sessions by lazy { val (a, e) = AllSessions.chunk(today); Progress.sessions(call("analyze_pattern", "view" to "sessions", "start" to a.toString(), "end" to e.toString())) }
    private val days by lazy { Season.dayPoints(call("get_daily_metrics", "start" to today.minusDays(89).toString(), "end" to today.toString()).optJSONArray("rows").objects()) }
    @Config(qualifiers = "w411dp-h1100dp-420dpi")
    @Test fun pins() {
        val values = { keys: List<Pins.Key> -> keys.map { it to Pins.of(it, days, sessions, 248.0, today) } }
        show { TrainingContent(json("training.json"), onAll = {}, onDiary = {}, onGallery = {}, pins = { PinsCard(values(Pins.DEFAULT), {}, {}) }) }; snap("173a_deine_werte")
        show { TrainingContent(json("training.json"), onAll = {}, onDiary = {}, onGallery = {}, pins = { PinsCard(values(listOf(Pins.Key.RIDE, Pins.Key.RUN, Pins.Key.FTP)), {}, {}) }) }; snap("173b_deine_werte_drei")
        ThemeState.mode = "light"; show { TrainingContent(json("training.json"), onAll = {}, onDiary = {}, onGallery = {}, pins = { PinsCard(values(Pins.DEFAULT), {}, {}) }) }; snap("173c_deine_werte_hell")
    }
    @Test fun pinsDialog() {
        var chosen by mutableStateOf(Pins.DEFAULT)
        show { PinsDialog(chosen, { chosen = Pins.toggled(chosen, it) }) {} }
        rule.onNodeWithText("FTP").performClick(); assertEquals("Vier sind voll", Pins.DEFAULT, chosen)
        rule.onNodeWithText(Pins.Key.RHR.title).performClick(); rule.waitForIdle(); rule.onNodeWithText("FTP").performClick(); rule.waitForIdle()
        assertEquals(Pins.DEFAULT - Pins.Key.RHR + Pins.Key.FTP, chosen)
        captureScreen("173d_deine_werte_auswahl")
    }
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    private fun captureScreen(file: String) = com.github.takahirom.roborazzi.captureScreenRoboImage("build/screenshots/$file.png")

    // ---------- Galerie ----------
    private fun part(id: String, move: Long = 0): Gallery.Part { val d = call("get_activity_detail", "source_activity_id" to id); if (move != 0L) d.getJSONObject("activity").put("startTimeSec", move)
        return Gallery.Part(d, id, RouteShape.parse(call("get_activity_stream", "source_activity_id" to id, "channels" to "lat,lng")), RideStream.parse(call("get_activity_stream", "source_activity_id" to id, "channels" to "power,hr"))) }
    private val tracks by lazy { val (a, b) = RouteBook.range(RouteBook.Span.YEAR, today)
        val items = RouteBook.chunks(a, b).flatMap { (x, y) -> RouteBook.items(call("garmin_get_activities", "start_date" to x.toString(), "end_date" to y.toString(), "limit" to 500)) }
        RouteBook.State(RouteBook.Span.YEAR, items, items.associate { it.id to RouteBook.cut(RouteShape.parse(call("get_activity_stream", "source_activity_id" to it.id, "channels" to "lat,lng")), it.id) }) }
    @Config(qualifiers = "w411dp-h2100dp-420dpi")
    @Test fun gallery() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        show { GalleryContent({ null }, null, false) }; snap("174a_galerie_leer")
        val rides = tracks.items.filter { it.sport == "ride" }; val m = part(rides[0].id); val a = m.json.getJSONObject("activity"); val t0 = a.getLong("startTimeSec")
        val run = part(tracks.items.first { it.sport == "run" }.id, t0 + 60 * Bricks.part(m.json)!!.minutes.toLong() + 500)
        val chain = Bricks.chain(listOf(Bricks.part(m.json)!!, Bricks.part(run.json)!!), Bricks.part(m.json)!!.id); val both = listOf(m, run)
        val o = part(rides[0].id, t0 - 30 * 86400L)
        val c = activityShareContent(m.json, m.route, trace = m.trace, last = o.trace?.let { o.json to it }, brick = BrickUi(chain, both.map { it.route }, both.map { it.trace }))
        println("KARTEN ${c.cards.map { it.key }}")
        val year = RouteBook.set(tracks, null, today)!!; val sel = ShareSel(c.title, c.stats.take(c.cardStats), c.badges); val f = ShareFormat.FEED
        var drawn = 0
        val draw: (Gallery.Look) -> ((android.content.Context) -> android.graphics.Bitmap)? = { l -> when (l) {
            Gallery.Look.YEARFILM -> year.year?.let { y -> { x -> YearFilm.picture(x, y, f.h).also { drawn++ } } }
            Gallery.Look.ROUTES -> ({ x -> PosterCards.routes(x, year, false, f.h).also { drawn++ } })
            else -> l.card?.let { k -> c.cards.firstOrNull { it.key == k } }?.let { card -> { x: android.content.Context -> (card.thumb ?: card.render)(x, sel, f).also { drawn++ } } } } }
        val want = Gallery.Look.entries.count { draw(it) != null }; println("KACHELN $want"); assertTrue(want >= 7)
        show { GalleryContent(draw, c, true) }
        rule.waitUntil(60_000) { drawn >= want }; repeat(10) { Thread.sleep(60); rule.waitForIdle() }; snap("174b_galerie")
    }
    @Test fun galleryPick() {
        val list = Gallery.sessions(Gallery.Look.RACE, sessions); assertTrue(Gallery.sessions(Gallery.Look.FLIGHT, sessions).isNotEmpty())
        var picked = ""
        show { GalleryPick(Gallery.Look.FLIGHT, Gallery.sessions(Gallery.Look.FLIGHT, sessions), false, onMore = {}) { picked = it.name } }; snap("174c_galerie_einheit")
        val first = Gallery.sessions(Gallery.Look.FLIGHT, sessions).first(); rule.onAllNodesWithText(first.name)[0].performClick(); assertEquals(first.name, picked)
        show { GalleryPick(Gallery.Look.RACE, emptyList(), false) }; snap("174d_galerie_nichts"); println("KOPPELTAGE ${list.size}")
    }
}
