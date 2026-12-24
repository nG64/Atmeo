package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.DarkCard
import health.athletedata.app.ui.LoadBlue
import health.athletedata.app.ui.Motion
import health.athletedata.app.ui.ThemeState
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Design-Paket: großer Titel, Diagramme antippen, Einstellungs-Unterseite, Platzhalter beim Laden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class DesignShots {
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

    @Before fun setUp() {
        I18n.lang = "de"; ThemeState.mode = "dark"; ThemeState.dynamic = false; Motion.enabled = false
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
    }

    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun json(name: String) = JSONObject(res(name))
    private fun shot(name: String) = rule.onRoot().captureRoboImage("build/screenshots/$name.png")

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun largeTitleCollapses() {
        val today = java.time.LocalDate.now().toString()
        val acts = JSONObject(res("activities.json").replace("TODAY", today))
        val plan = JSONObject(res("plan.json").replace("TODAY", today).replace("TOMORROW", java.time.LocalDate.now().plusDays(1).toString()))
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        var collapsed = 0f
        rule.setContent {
            AthleteTheme {
                val header = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                collapsed = header.state.collapsedFraction
                Scaffold(
                    containerColor = Bg,
                    modifier = Modifier.nestedScroll(header.nestedScrollConnection),
                    topBar = {
                        health.athletedata.app.ui.LargeTitleBar(
                            title = "Heute", behavior = header, showLarge = true,
                            windowInsets = androidx.compose.foundation.layout.WindowInsets(0),
                            large = { health.athletedata.app.ui.GreetingHeader("Alex", Greeting.Now(2.0, 3), plan, hour = 7) },
                        )
                    },
                ) { pad ->
                    Column(Modifier.padding(pad).testTag("content")) {
                        health.athletedata.app.ui.TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList(), acts, plan),
                            name = "Alex", now = Greeting.Now(2.0, 3), hour = 7, greeting = false)
                    }
                }
            }
        }
        rule.waitForIdle()
        shot("160a_grosser_titel")
        rule.onNodeWithTag("content").performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.2f, durationMillis = 600) }
        rule.waitForIdle()
        shot("160b_titel_eingeklappt")
        assertTrue("Titel nicht eingeklappt: $collapsed", collapsed > 0.9f)
    }

    @Config(sdk = [34], qualifiers = "w411dp-h3300dp-xxhdpi")
    @Test fun runDetail() {
        val trace = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demoRun()), false, hrBounds = listOf(125.0, 142.0, 153.0, 164.0))
        rule.setContent { AthleteTheme { Box(Modifier.background(Bg)) {
            health.athletedata.app.ui.ActivityContent(json("run_detail.json"), "Tempodauerlauf 10 km", trace = trace, onRate = { _, _ -> })
        } } }
        rule.waitForIdle()
        shot("172a_lauf_detail")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h2700dp-xxhdpi")
    @Test fun swimDetail() {
        val trace = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demoHr(1500)), false)
        rule.setContent { AthleteTheme { Box(Modifier.background(Bg)) {
            health.athletedata.app.ui.ActivityContent(swimSets(), trace = trace, onRate = { _, _ -> })
        } } }
        rule.waitForIdle()
        shot("172b_schwimmen_detail")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h1900dp-xxhdpi")
    @Test fun compareRides() {
        val a = json("ride_detail.json"); val b = json("ride_detail.json")
        b.getJSONObject("activity").put("date", "2026-10-31").put("elapsedSec", 4955).put("durationDisplay", "1h22m35s").put("avgPower", 146)
            .put("normalizedPower", 176).put("avgHr", 143).put("distanceMeters", 30240).put("trainingLoad", 97).put("distanceDisplay", "30.24km")
        val ua = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demo()), false, 248.0)
        val ub = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demo(4510, 28.36, seed = 12)), false, 248.0)
        rule.setContent { AthleteTheme { Box(Modifier.background(Bg)) { health.athletedata.app.ui.CompareContent(a, ua, b, ub) } } }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Leistung: beide Einheiten übereinander").performTouchInput { click(Offset(right * 0.5f, centerY)) }
        rule.waitForIdle()
        shot("173a_vergleich_rad")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h1700dp-xxhdpi")
    @Test fun compareRuns() {
        val a = json("run_detail.json"); val b = json("run_detail.json")
        b.getJSONObject("activity").put("date", "2026-10-29").put("elapsedSec", 3252).put("durationDisplay", "54m12s").put("avgHr", 149).put("trainingLoad", 66)
        val ua = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demoRun()), false)
        val ub = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demoRun(3252, seed = 11)), false)
        rule.setContent { AthleteTheme { Box(Modifier.background(Bg)) { health.athletedata.app.ui.CompareContent(a, ua, b, ub) } } }
        rule.waitForIdle()
        shot("173b_vergleich_lauf")
    }

    @Test fun comparePicker() {
        fun s(d: String, n: String, km: Double, min: Double) = Progress.Session(d, n, km, min, "run")
        val list = listOf(s("2026-11-26", "Tempodauerlauf – 10 km", 10.04, 48.0), s("2026-11-22", "Langer Lauf", 18.4, 108.0), s("2026-11-19", "Lockerer Dauerlauf", 9.8, 57.0),
            s("2026-11-12", "Tempodauerlauf – 10 km", 10.05, 53.4), s("2026-11-05", "Intervalle 6 × 800 m", 11.2, 61.0), s("2026-10-29", "Tempodauerlauf – 10 km", 10.01, 54.2))
        rule.setContent { AthleteTheme { Box(Modifier.fillMaxSize().background(Bg)) {
            health.athletedata.app.ui.ComparePicker(json("run_detail.json"), AllSessions.State(list, java.time.LocalDate.parse("2026-10-01"))) {}
        } } }
        rule.waitForIdle()
        shot("173c_vergleich_auswahl")
    }

    @Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun todayLayout() {
        val items = TodayLayout.toggle(TodayLayout.move(TodayLayout.DEFAULT, 3, 0), TodayLayout.Card.MILESTONES)
        rule.setContent { AthleteTheme { Box(Modifier.fillMaxSize().background(Bg)) { health.athletedata.app.ui.TodayLayoutScreen(items, {}) {} } } }
        rule.waitForIdle()
        shot("174_heute_anpassen")
    }

    /** Ziehen am Griff: eine Karte um zwei Plätze nach unten. */
    @Test fun todayLayoutDrag() {
        val st = androidx.compose.runtime.mutableStateOf(TodayLayout.DEFAULT)
        rule.setContent { AthleteTheme { Box(Modifier.fillMaxSize().background(Bg)) { health.athletedata.app.ui.TodayLayoutScreen(st.value, { st.value = it }) {} } } }
        rule.onNodeWithContentDescription("Zielrennen verschieben").performTouchInput {
            down(center); repeat(12) { moveBy(Offset(0f, 12.dp.toPx())) }; up()
        }
        rule.waitForIdle()
        org.junit.Assert.assertEquals(TodayLayout.Card.RACE, st.value[2].card)
        rule.onNodeWithContentDescription("Meilensteine anzeigen").performTouchInput { click() }
        rule.waitForIdle()
        org.junit.Assert.assertFalse(st.value.first { it.card == TodayLayout.Card.MILESTONES }.visible)
    }

    @Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
    @Test fun rideTablet() {
        val ui = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demo()), false, 248.0)
        rule.setContent { AthleteTheme { Box(Modifier.fillMaxSize().background(Bg)) { health.athletedata.app.ui.ActivityContent(json("ride_detail.json"), trace = ui, onCompare = {}) } } }
        rule.waitForIdle()
        shot("175_rad_tablet")
    }

    /** Erfundene Becken-Einheit mit Serien und zwei Lagen. */
    private fun swimSets(): JSONObject {
        val rnd = java.util.Random(4); val lines = mutableListOf<String>(); var n = 0
        fun len(stroke: String, sec: Double) { val s = sec + rnd.nextGaussian(); n++
            lines += "#$n $stroke ${"%.1f".format(java.util.Locale.ROOT, s)}s ${RideStream.clock(s * 2)}/100m ${if (stroke == "freestyle") 23 else 30}str swolf${(s + 23).toInt()} cad27" }
        fun rest(sec: Int) { n++; lines += "#$n rest $sec.0s" }
        repeat(4) { len("freestyle", 58.0) }; rest(30)
        repeat(4) { len("freestyle", 51.0); len("freestyle", 52.0); rest(20) }
        repeat(8) { len("freestyle", 54.5 + it * 0.3) }; rest(45)
        repeat(4) { len("breaststroke", 67.0) }; rest(20)
        repeat(4) { len("backstroke", 62.0) }
        val o = json("swim_detail.json"); val sum = lines.size
        o.getJSONObject("activity").put("name", "Technik und Tempo").put("distanceMeters", 1400).put("distanceDisplay", "1.40km").put("poolLengths", org.json.JSONArray(lines))
            .put("durationDisplay", "30m20s").put("avgPaceDisplay", "1:52/100m")
        check(sum > 20)
        return o
    }

    @Test fun chartTap() {
        val values = listOf(62.0, 64.0, 61.0, 66.0, 68.0, 65.0, 70.0, 72.0, 69.0, 74.0)
        val labels = listOf("KW 38", "39", "40", "41", "42", "43", "44", "45", "46", "47")
        rule.setContent {
            AthleteTheme {
                Column(Modifier.fillMaxSize().background(Bg).padding(16.dp)) {
                    DarkCard {
                        health.athletedata.app.ui.Caps("HRV · Wochenschnitt")
                        Box(Modifier.fillMaxWidth().padding(top = 12.dp).testTag("chart")) {
                            health.athletedata.app.ui.LineChart(values, labels, LoadBlue, { "${it.toInt()} ms" }, Modifier, showValues = false)
                        }
                    }
                }
            }
        }
        // Mitten in den Graphen tippen: 7. Woche
        rule.onNodeWithTag("chart").performTouchInput { click(Offset(width * 0.65f, height * 0.55f)) }
        rule.waitForIdle()
        shot("161a_diagramm_angetippt")
    }

    @Config(qualifiers = "w400dp-h1500dp-xxhdpi")
    @Test fun sleepBarsTap() {
        rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { health.athletedata.app.ui.SleepContent(json("sleep.json"), 496.0) } } }
        val hint = rule.onNodeWithText("Tippe auf eine Nacht für Details")
        val b = hint.fetchSemanticsNode().boundsInRoot
        rule.onRoot().performTouchInput { click(Offset(b.left + (b.width * 0.7f).coerceAtLeast(200f), b.bottom + 90.dp.toPx())) }
        rule.waitForIdle()
        shot("161b_schlaf_angetippt")
    }

    @Test fun settingsListAndPage() {
        rule.setContent { AthleteTheme { health.athletedata.app.ui.SettingsContent("sk_soma_test", health.athletedata.app.notify.NotifySettings(), {}, { _, _ -> }, {}) } }
        rule.waitForIdle()
        shot("162a_einstellungen_liste")
        rule.onNodeWithText("Benachrichtigungen").performClick()
        rule.waitForIdle()
        shot("162b_einstellungen_benachrichtigungen")
    }

    /** Rad-Detailseite mit Zonen-Balken, Leistung, Leistungskurve, Puls, Trittfrequenz und Tempo (erfundene Fahrt). */
    @Config(qualifiers = "w400dp-h4400dp-xxhdpi")
    @Test fun rideDetail() {
        val trace = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demo()), false, 248.0)
        rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) {
            health.athletedata.app.ui.ActivityContent(json("ride_detail.json"), "Schwelle – 3 × 8 min", trace = trace, onRate = { _, _ -> })
        } } }
        rule.waitForIdle()
        shot("170a_rad_detail")
        // Mit dem Finger seitlich durch Leistung fahren: alle Verläufe zeigen dieselbe Stelle
        val b = rule.onNodeWithText("LEISTUNG", substring = false, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        rule.onRoot().performTouchInput {
            down(Offset(b.left + 250f, b.bottom + 260f))
            repeat(8) { moveBy(Offset(60f, 0f)) }
            up()
        }
        rule.waitForIdle()
        shot("170b_rad_detail_angetippt")
    }

    /** Finger auf Puls halten, dann frei bewegen: fährt durch, ohne dass die Seite scrollt. */
    @Config(qualifiers = "w400dp-h4400dp-xxhdpi")
    @Test fun rideDetailLongPress() {
        val trace = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demo()), false, 248.0)
        rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) {
            health.athletedata.app.ui.ActivityContent(json("ride_detail.json"), trace = trace, onRate = { _, _ -> })
        } } }
        rule.waitForIdle()
        val before = rule.onNodeWithText("PULS", substring = false, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        rule.onRoot().performTouchInput { down(Offset(before.left + 300f, before.bottom + 260f)) }
        rule.mainClock.advanceTimeBy(800)
        rule.onRoot().performTouchInput {
            moveBy(Offset(0f, 120f)); moveBy(Offset(0f, 120f)); moveBy(Offset(-40f, -60f)); moveBy(Offset(-40f, 0f))
            up()
        }
        rule.waitForIdle()
        val after = rule.onNodeWithText("PULS", substring = false, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Seite darf beim Durchfahren nicht scrollen", kotlin.math.abs(after.top - before.top) < 1f)
        shot("170d_rad_detail_halten")
    }

    /** Alle Einheiten: Liste nach Monaten mit Filter und Suche (erfundene Demo-Wochen). */
    @Config(qualifiers = "w400dp-h2400dp-xxhdpi")
    @Test fun allSessions() {
        val today = java.time.LocalDate.parse("2026-12-23")
        val demo = Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { today })
        val (a, e) = AllSessions.chunk(today)
        val list = Progress.sessions(JSONObject(demo.respond("analyze_pattern", JSONObject().put("view", "sessions").put("start", a.toString()).put("end", e.toString()))))
        val st = AllSessions.State(list, a)
        rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) {
            Box(Modifier.padding(16.dp)) { health.athletedata.app.ui.AllSessionsRow {} }
            health.athletedata.app.ui.AllSessionsContent(st)
        } } }
        rule.waitForIdle()
        shot("171a_alle_einheiten")
        rule.onNodeWithText("Laufen", useUnmergedTree = true).performClick()
        rule.waitForIdle()
        shot("171b_alle_einheiten_laufen")
    }

    @Config(qualifiers = "w400dp-h2000dp-xxhdpi")
    @Test fun rideDetailLoading() {
        rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) {
            health.athletedata.app.ui.ActivityContent(json("ride_detail.json"), trace = health.athletedata.app.ui.StreamUi(null, true, 248.0))
        } } }
        rule.waitForIdle()
        shot("170c_rad_detail_laedt")
    }

    @Test fun skeleton() {
        rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { health.athletedata.app.ui.Skeleton() } } }
        rule.waitForIdle()
        shot("163_platzhalter")
    }
}
