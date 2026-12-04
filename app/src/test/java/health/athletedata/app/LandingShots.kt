package health.athletedata.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.CardBg
import health.athletedata.app.ui.CardBg2
import health.athletedata.app.ui.TextPrimary
import health.athletedata.app.ui.TextSecondary
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Screenshots in Handy-Größe mit Titel- und Navigationsleiste – für die Startseite auf GitHub. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xxhdpi")
class LandingShots {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun json(name: String) = JSONObject(res(name))

    private val dir get() = if (System.getenv("ATMEO_LANG") == "en") "landing_en" else "landing"

    @Before fun setup() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
        health.athletedata.app.ui.Motion.enabled = false
        // ATMEO_LANG=en erzeugt den kompletten Satz auf Englisch (z. B. für Vorstellungen) nach build/landing_en
        I18n.lang = System.getenv("ATMEO_LANG") ?: "de"; health.athletedata.app.ui.ThemeState.mode = "dark"
    }

    private val tabs get() = listOf(
        t("Heute", "Today") to Icons.Filled.FavoriteBorder, "Plan" to Icons.Filled.CalendarMonth, t("Ernährung", "Nutrition") to Icons.Filled.Restaurant,
        t("Schlaf", "Sleep") to Icons.Filled.Bedtime, t("Fortschritt", "Progress") to Icons.Filled.ShowChart,
    )

    @OptIn(ExperimentalMaterial3Api::class)
    private fun phone(file: String, tab: Int, title: String = tabs[tab].first, content: @Composable (Modifier) -> Unit) =
        captureRoboImage("build/$dir/$file.png") {
            AthleteTheme {
                val d = androidx.compose.ui.platform.LocalDensity.current
                CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, if (big) 1.3f else d.fontScale),
                    health.athletedata.app.ui.LocalPool provides Pool.fromMemory(json("profile_mem.json")),
                    health.athletedata.app.ui.LocalProducts provides Fueling.Settings("Maltodextrin", "60", "Salztablette", "300").products,
                ) {
                    Scaffold(
                        containerColor = Bg,
                        topBar = {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg, titleContentColor = TextPrimary, actionIconContentColor = TextSecondary),
                                title = { Text(title, fontWeight = FontWeight.Black, fontSize = 26.sp) },
                                actions = { Icon(Icons.Filled.Settings, null, Modifier.padding(end = 12.dp)) },
                            )
                        },
                        bottomBar = {
                            NavigationBar(containerColor = CardBg, tonalElevation = 0.dp) {
                                tabs.forEachIndexed { i, (t, icon) ->
                                    NavigationBarItem(
                                        selected = i == tab, onClick = {}, icon = { Icon(icon, t) }, label = { health.athletedata.app.ui.FitText(t, androidx.compose.material3.MaterialTheme.typography.labelMedium, androidx.compose.material3.LocalContentColor.current) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = TextPrimary, selectedTextColor = TextPrimary,
                                            unselectedIconColor = TextSecondary, unselectedTextColor = TextSecondary, indicatorColor = CardBg2,
                                        ),
                                    )
                                }
                            }
                        },
                    ) { pad -> content(Modifier.padding(pad)) }
                }
            }
        }

    private fun season(): Season {
        val rows = json("history.json").getJSONArray("rows").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        return Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", LocalDate.of(2027, 7, 4), 110.0,
            LocalDate.of(2026, 11, 23), 75.1, Season.dayPoints(rows), Season.plannedWeekly(json("plan120.json")))
    }

    @Test fun heute() = today("1_heute")

    /** Große Systemschrift (130 %): nichts darf abgeschnitten werden. */
    @Test fun bigFont() {
        big = true
        try { today("big_1_heute"); phone("big_3_schlaf", 3) { m -> androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.SleepContent(json("sleep.json"), 496.0) } }
            phone("big_5_saison", 0, t("Saison", "Season")) { m -> androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.SeasonContent(season(), null) } }
        } finally { big = false }
    }
    private var big = false

    /** Helles Design: Heute, Plan und Saison. */
    @Test fun light() {
        health.athletedata.app.ui.ThemeState.mode = "light"
        try {
            today("light_1_heute")
            plan2("light_2_plan")
            phone("light_3_saison", 0, t("Saison", "Season")) { m -> androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.SeasonContent(season(), null) } }
        } finally { health.athletedata.app.ui.ThemeState.mode = "dark" }
    }

    /** Dieselbe Startseite auf Englisch – zeigt die Sprachauswahl. */
    @Test fun todayEnglish() { val l = I18n.lang; I18n.lang = "en"; try { today("1_today_en") } finally { I18n.lang = l } }

    private fun today(file: String, demo: Boolean = false) = phone(file, 0) { m ->
        val r = json("readiness.json").put("readiness_score", 83).put("recovery_score", 86).put("verdict", "steady")
            .put("recovery_components", JSONObject("{\"hrv\":12.9,\"rhr\":8.7,\"sleepContribution\":6.6,\"sleepDebt\":-7.3}"))
        val p = json("pmc.json").put("form_status", "slightly fresh").put("tsb", 10.9)
        val today = LocalDate.now().toString()
        // Daten von heute, damit „Heute“ die fertige Nacht zeigt und nicht den Hinweis „Nacht fehlt noch“
        r.put("as_of", today)
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(1).put("date", today)
        val acts = JSONObject(res("activities.json").replace("TODAY", today))
        val plan = JSONObject(res("plan.json").replace("TODAY", today).replace("TOMORROW", LocalDate.now().plusDays(1).toString()))
        androidx.compose.foundation.layout.Column(m) {
        if (demo) health.athletedata.app.ui.DemoBar(onEnd = {}, statusBar = false, modifier = Modifier.padding(bottom = 6.dp))
        health.athletedata.app.ui.LoadContent(Load.Ok(TodayData(r, p, sleep, emptyList(), acts, plan)), Modifier, onRetry = {}) {
            health.athletedata.app.ui.TodayContent(it, name = "Alex", now = Greeting.Now(2.0, 3), hour = 7,
                season = season(), milestones = listOf(Milestone("a", "⏳", t("Noch 217 Tage bis Langdistanz Musterstadt", "217 days to Langdistanz Musterstadt"), t("Jede Einheit bringt dich näher ran.", "Every session brings you closer."))))
        }
        }
    }

    private val fixedToday = LocalDate.of(2026, 11, 28)
    private fun planData(): PlanData {
        val a = json("plan_weeks.json").getJSONArray("sessions")
        val w = org.json.JSONArray(res("watch.json"))
        return PlanData((0 until a.length()).map { a.getJSONObject(it) }, (0 until w.length()).map { w.getString(it) }.toSet())
    }

    @Test fun plan() = plan2("2_plan")
    private fun plan2(file: String) = phone(file, 1) { m ->
        androidx.compose.foundation.layout.Box(m) {
            health.athletedata.app.ui.PlanContent(planData(), fixedToday,
                weather = Weather.commute(json("weather.json"), "2026-11-29")!!.copy(sunrise = "07:40", sunset = "16:24"))
        }
    }

    @Test fun schlaf() = phone("3_schlaf", 3) { m ->
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.SleepContent(json("sleep.json"), 496.0) }
    }

    @Test fun fortschritt() = phone("4_fortschritt", 4) { m ->
        androidx.compose.foundation.layout.Box(m) {
            health.athletedata.app.ui.TrainingContent(json("training.json"), season(), onRecap = {})
        }
    }

    @Test fun saison() = phone("5_saison", 0, t("Saison", "Season")) { m ->
        val p = AppViewModel.Prediction("marathon", "3h36m12s", "4h15m43s", "3h52m28s", null,
            listOf("2026-11-01" to 14400.0, "2026-11-08" to 14250.0, "2026-11-15" to 14100.0, "2026-11-22" to 14000.0, "2026-11-29" to 13948.0))
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.SeasonContent(season(), p) }
    }

    @Test fun demo() = today("15_demo", demo = true)

    @Test fun schwimmen() = phone("14_schwimmen", 0, t("Einheit", "Session")) { m ->
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.ActivityContent(json("swim_detail.json")) }
    }

    @Test fun teilenSchwimmen() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val j = json("swim_detail.json")
        val b = Share.activity(ctx, health.athletedata.app.ui.activityShareCard(j))
        val f = java.io.File("build/$dir/16_teilen_schwimmen.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun einheit() = phone("6_einheit", 0, t("Einheit", "Session")) { m ->
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.ActivityContent(json("ride_detail.json")) }
    }

    @Test fun trends() = phone("7_trends", 4) { m ->
        val rows = org.json.JSONArray()
        val start = LocalDate.now().minusDays(200)
        for (i in 0 until 200) rows.put(JSONObject().put("date", start.plusDays(i.toLong()).toString())
            .put("ctl", 30 + i * 0.2 + 3 * Math.sin(i / 9.0)).put("hrv", 46 + i * 0.02 + 2 * Math.sin(i / 3.0))
            .put("restingHr", 49 - i * 0.015 + Math.sin(i / 4.0)).put("sleepDurationMin", 420 + 25 * Math.sin(i / 5.0)))
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.TrendsContent(JSONObject().put("rows", rows), 6, {}) }
    }

    @Test fun rueckblick() = captureRoboImage("build/$dir/8_rueckblick.png") {
        AthleteTheme {
            androidx.compose.foundation.layout.Box(Modifier.padding(top = 24.dp)) {
                health.athletedata.app.ui.RecapStory(WeekRecap.pages(json("training.json"), json("sleep.json"), json("pmc.json"), LocalDate.parse("2026-11-16")))
            }
        }
    }

    @Test fun ernaehrung() = phone("10_ernaehrung", 2) { m ->
        val ui = health.athletedata.app.ui.NutritionUi(NutritionTest.day(), emptyList(), listOf(Nutrition.Favorite("Proteinshake", 120.0, 23.0, 2.0, 2.0)))
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.NutritionContent(0, {}, ui, NutritionTest.plan(), today = NutritionTest.today, hour = 19) }
    }

    @Test fun tools() = phone("9_tools", 0, "Alle Server-Funktionen") { m ->
        val tools = res("tools.txt").trim().split(Regex("\\s+")).map { ToolInfo(it, "", null) }
        androidx.compose.foundation.layout.Box(m) {
            health.athletedata.app.ui.ToolsList(ToolsData(tools, setOf("garmin", "google_calendar", "google_health", "hevy", "rouvy", "whoop", "withings")),
                onSelect = {}, initiallyExpanded = listOf("f_SLEEP"))
        }
    }

    @Test fun trinken() = phone("11_trinken", 2) { m ->
        val entries = listOf(200, 500, 300, 500).mapIndexed { i, ml -> Hydration.Entry("2026-06-10", 1781078400000L + i * 3_600_000L, ml, Hydration.sizes.first { it.ml == ml }.name) }
        val hyd = health.athletedata.app.ui.HydrationUi(Hydration.goal(75.0, 75.0, 24.0), entries, tip = Hydration.sessionTip(75.0, 24.0))
        androidx.compose.foundation.layout.Column(m.padding(horizontal = 16.dp)) { health.athletedata.app.ui.HydrationCard(hyd) }
    }

    @Test fun tauschen() = phone("12_tauschen", 0) { m ->
        val hard = JSONObject("""{"date":"2026-06-10","sport":"Run","title":"${t("Schwelle 5×4 min", "Threshold 5×4 min")}","targetDurationMin":60,"status":"planned",
            "workoutBlocks":{"blocks":[{"kind":"interval","repeats":5,"work":{"kind":"steady","durationSec":240,"targetRpe":[7,8]},"rest":{"kind":"rest","durationSec":120}}]}}""")
        val race = Race(t("Stadtlauf Halbmarathon", "City Half Marathon"), LocalDate.of(2026, 6, 9), "A", null)
        val rep = RaceReport.build(race, JSONObject("""{"sessions":[{"date":"2026-06-09","sport":"Run","duration":"1:38:12","distance":"21.1 km"}]}"""), null, 1.5 to 1.75)!!
        androidx.compose.foundation.layout.Column(m.padding(horizontal = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.SwapCard(hard, health.athletedata.app.ui.SwapUi(reason = t("Bereitschaft 38 · HRV deutlich unter normal", "Readiness 38 · HRV clearly below normal"))) {}
            health.athletedata.app.ui.RaceReportCard(rep, RaceReport.advice(rep), t("Rennen gestern", "Race yesterday"))
        }
    }

    @Test fun rennen() = phone("13_rennen", 0, t("Saison", "Season")) { m ->
        val races = listOf(
            Race(t("Stadtlauf Halbmarathon", "City Half Marathon"), LocalDate.of(2027, 4, 11), "B", null),
            Race(t("Radmarathon Musterberg", "Sample Hill Gran Fondo"), LocalDate.of(2027, 5, 16), "C", "160 km"),
            Race("Langdistanz Musterstadt", LocalDate.of(2027, 7, 4), "A", null),
            Race(t("Seequerung Freiwasser", "Lake crossing open water"), LocalDate.of(2027, 8, 1), "C", "3,8 km"),
            Race(t("Herbstmarathon", "Autumn Marathon"), LocalDate.of(2027, 10, 3), "B", null),
        )
        androidx.compose.foundation.layout.Column(m.padding(horizontal = 16.dp)) {
            health.athletedata.app.ui.AllRacesCard(races, LocalDate.of(2026, 12, 3), races.associateWith { RaceDistances.detect(it.name, it.notes) })
        }
    }
}
