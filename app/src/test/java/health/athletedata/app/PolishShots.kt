package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.ThemeState
import health.athletedata.app.ui.TodayContent
import health.athletedata.app.ui.backPreview
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Vorschauen: Was dir guttut, Daten-Check, Material You, leere Zustände, Fehler, Zurück-Geste. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2600dp-xxhdpi")
class PolishShots {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun json(name: String) = JSONObject(res(name))

    @Before fun setUp() { I18n.lang = "de"; ThemeState.mode = "dark"; ThemeState.dynamic = false; health.athletedata.app.ui.Motion.enabled = false }
    @After fun tearDown() { ThemeState.mode = "dark"; ThemeState.dynamic = false; ThemeState.dynDark = null; ThemeState.dynLight = null }

    private fun shot(file: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screenshots/$file.png") {
            AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { content() } }
        }

    private fun localRows(): JSONObject {
        val tr = org.json.JSONArray(); val st = java.time.LocalDate.parse("2026-06-01"); var next = 50.0
        for (i in 0 until 160) {
            val load = when { i % 7 == 0 -> 0.0; i % 7 == 3 -> 250.0; else -> 80.0 }; val sl = if (i % 5 == 0) 380.0 else 470.0
            tr.put(JSONObject().put("date", st.plusDays(i.toLong()).toString()).put("hrv", next).put("rdy", if (sl < 420) 61.0 else 73.0).put("sleepDurationMin", sl).put("load", load))
            next = when (load) { 250.0 -> 46.0; 0.0 -> 54.0; else -> 50.0 }
        }
        return JSONObject().put("rows", tr)
    }

    /** Demo-Antworten (neutral), wie die App sie in der Demo zeigt. */
    private fun demoPatterns(): JSONObject {
        val d = Demo({ res(it) })
        fun call(tool: String, a: JSONObject) = JSONObject(d.respond(tool, a))
        val y = { f: String -> JSONObject().put("field", f) }
        return JSONObject()
            .put("late", call("analyze_pattern", JSONObject().put("view", "compare").put("group", JSONObject().put("kind", "late_bedtime"))))
            .put("long", call("analyze_pattern", JSONObject().put("view", "compare").put("group", JSONObject().put("min_minutes", 90))))
            .put("hard", call("analyze_dose_response", JSONObject().put("stimulus_type", "high_intensity_session")))
            .put("strength", call("analyze_dose_response", JSONObject().put("stimulus_type", "strength")))
            .put("weekday", call("analyze_pattern", JSONObject().put("view", "weekday").put("y", y("sleep_hours"))))
            .put("scatter", call("analyze_pattern", JSONObject().put("view", "scatter")))
    }

    @Test fun patterns() {
        shot("130a_was_dir_guttut") {
            health.athletedata.app.ui.InsightsContent(Insights.all(localRows()), 160, Patterns.parse(demoPatterns()))
        }
        shot("130b_was_dir_guttut_wenig_daten") {
            health.athletedata.app.ui.InsightsContent(emptyList(), 160, Patterns.parse(PolishTest.all()))
        }
    }

    @Test fun dataCheck() {
        val st = JSONObject(PolishTest.STATUS)
        st.getJSONArray("connections").getJSONObject(0).put("newest_record_date", "2026-12-10")
        st.getJSONArray("connections").getJSONObject(3).put("state", "auth_rejected")
        val r = DataCheck.check(st, JSONObject(PolishTest.COVERAGE), PolishTest.TODAY)
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        shot("131a_daten_check_heute") {
            TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList()), name = "Alex", hour = 8, dataCheck = r)
        }
        val ok = DataCheck.check(JSONObject(PolishTest.STATUS), JSONObject(PolishTest.COVERAGE), PolishTest.TODAY)
        shot("131b_datenquellen") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                health.athletedata.app.ui.DarkCard {
                    health.athletedata.app.ui.Caps("Datenquellen"); health.athletedata.app.ui.DataSourcesList(r)
                }
                health.athletedata.app.ui.DarkCard {
                    health.athletedata.app.ui.Caps("Datenquellen – alles in Ordnung"); health.athletedata.app.ui.DataSourcesList(ok)
                }
            }
        }
    }

    // Beispiel-Farben, wie Android sie aus einem Hintergrundbild ableitet (Robolectric hat kein echtes Hintergrundbild)
    private fun blueDark() = androidx.compose.material3.darkColorScheme(
        primary = Color(0xFFA8C8FF), onPrimary = Color(0xFF07305F), primaryContainer = Color(0xFF254777),
        secondaryContainer = Color(0xFF3C4858), onSecondaryContainer = Color(0xFFD7E3F8),
        surface = Color(0xFF111318), onSurface = Color(0xFFE2E2E9), onSurfaceVariant = Color(0xFFC4C6D0),
        surfaceContainerLowest = Color(0xFF0C0E13), surfaceContainerLow = Color(0xFF191C20), surfaceContainer = Color(0xFF1D2024),
        surfaceContainerHigh = Color(0xFF282A2F), surfaceContainerHighest = Color(0xFF33353A), outlineVariant = Color(0xFF44474E),
    )
    private fun roseLight() = androidx.compose.material3.lightColorScheme(
        primary = Color(0xFF8E4957), onPrimary = Color.White, primaryContainer = Color(0xFFFFD9DF),
        secondaryContainer = Color(0xFFFFD9DF), onSecondaryContainer = Color(0xFF2C1519),
        surface = Color(0xFFFFF8F7), onSurface = Color(0xFF22191B), onSurfaceVariant = Color(0xFF524345),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF0F1), surfaceContainer = Color(0xFFFAEAEB),
        surfaceContainerHigh = Color(0xFFF4E4E5), surfaceContainerHighest = Color(0xFFEEDEE0), outlineVariant = Color(0xFFD6C2C4),
    )

    private fun todayShot(file: String) {
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        shot(file) {
            androidx.compose.material3.Scaffold(containerColor = Bg, bottomBar = {
                androidx.compose.material3.NavigationBar(containerColor = health.athletedata.app.ui.CardBg, tonalElevation = 0.dp) {
                    listOf("Heute" to androidx.compose.material.icons.Icons.Filled.Home, "Plan" to androidx.compose.material.icons.Icons.Filled.DateRange,
                        "Schlaf" to androidx.compose.material.icons.Icons.Filled.Star).forEachIndexed { i, (l, ic) ->
                        NavigationBarItem(selected = i == 0, onClick = {}, icon = { androidx.compose.material3.Icon(ic, null) },
                            label = { androidx.compose.material3.Text(l) },
                            colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                selectedIconColor = ThemeState.dyn?.onSecondaryContainer ?: health.athletedata.app.ui.TextPrimary,
                                selectedTextColor = health.athletedata.app.ui.TextPrimary,
                                unselectedIconColor = health.athletedata.app.ui.TextSecondary, unselectedTextColor = health.athletedata.app.ui.TextSecondary,
                                indicatorColor = ThemeState.dyn?.secondaryContainer ?: health.athletedata.app.ui.CardBg2))
                    }
                }
            }) { pad ->
                Box(Modifier.padding(pad)) {
                    TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList()), name = "Alex", hour = 8, refreshing = true)
                }
            }
        }
    }

    @Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
    @Test fun materialYou() {
        todayShot("132a_farben_standard_dunkel")
        ThemeState.dynamic = true; ThemeState.dynDark = blueDark(); ThemeState.dynLight = roseLight()
        todayShot("132b_farben_hintergrund_blau_dunkel")
        ThemeState.mode = "light"
        todayShot("132c_farben_hintergrund_rose_hell")
    }

    @Config(sdk = [34], qualifiers = "w400dp-h1300dp-xxhdpi")
    @Test fun emptyAndErrors() {
        shot("133a_leer_und_fehler") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                health.athletedata.app.ui.EmptyCard(androidx.compose.material.icons.Icons.Filled.FitnessCenter, "Noch keine Krafteinheiten",
                    "Verbinde Hevy bei athletedata – deine Übungen, Gewichte und Bestwerte erscheinen dann hier.")
                health.athletedata.app.ui.EmptyCard(androidx.compose.material.icons.Icons.Filled.Bedtime, "Keine Nächte im Zeitraum",
                    "Trag deine Uhr nachts und synchronisiere sie – oder wähle oben einen längeren Zeitraum.")
                health.athletedata.app.ui.DarkCard { health.athletedata.app.ui.ErrorState("java.net.UnknownHostException: Unable to resolve host \"mcp.athletedata.health\"") {} }
                health.athletedata.app.ui.DarkCard { health.athletedata.app.ui.ErrorState("HTTP 401 Unauthorized") {} }
            }
        }
    }

    @Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
    @Test fun predictiveBack() {
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        shot("134_zurueck_geste") {
            // Mitten in der Geste (60 %): Detailseite verkleinert mit runden Ecken
            Box(Modifier.fillMaxSize().background(health.athletedata.app.ui.CardBg2)) {
                Box(Modifier.fillMaxSize().backPreview(0.6f).background(Bg)) {
                    TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList()), name = "Alex", hour = 8)
                }
            }
        }
    }
}
