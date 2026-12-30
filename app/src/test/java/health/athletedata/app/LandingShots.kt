package health.athletedata.app

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText().let { if (I18n.en) DemoEnglish.translate(it) else it }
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

    /**
     * Seite wie in der App: großer Titel (auf „Heute“ die Begrüßung), Inhalt, Navigation unten.
     * [detail] = Überschrift einer Detailseite – dann kleine Leiste mit Zurück-Zeile wie beim Öffnen einer Einheit.
     */
    @OptIn(ExperimentalMaterial3Api::class)
    private fun phone(file: String, tab: Int, detail: String? = null, content: @Composable (Modifier) -> Unit) =
        captureRoboImage("build/$dir/$file.png") {
            Frame {
                Scaffold(
                    containerColor = Bg,
                    topBar = { Header(tab, detail) },
                    bottomBar = {
                        NavigationBar(containerColor = CardBg, tonalElevation = 0.dp) {
                            tabs.forEachIndexed { i, (t, icon) ->
                                NavigationBarItem(
                                    selected = i == tab, onClick = {}, icon = { Icon(icon, t) }, label = { TabText(t) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = TextPrimary, selectedTextColor = TextPrimary,
                                        unselectedIconColor = TextSecondary, unselectedTextColor = TextSecondary, indicatorColor = CardBg2,
                                    ),
                                )
                            }
                        }
                    },
                ) { pad -> androidx.compose.foundation.layout.Column(Modifier.padding(pad)) { DetailRow(detail); content(Modifier) } }
            }
        }

    /** Dieselbe Seite auf einem Tablet: Navigation links, Karten in zwei Spalten. */
    private fun tablet(file: String, tab: Int, detail: String? = null, content: @Composable (Modifier) -> Unit) =
        captureRoboImage("build/$dir/$file.png") {
            Frame {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxSize().background(Bg)) {
                    androidx.compose.material3.NavigationRail(containerColor = CardBg) {
                        tabs.forEachIndexed { i, (t, icon) ->
                            androidx.compose.material3.NavigationRailItem(
                                selected = i == tab, onClick = {}, icon = { Icon(icon, t) }, label = { TabText(t) },
                                colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                    selectedIconColor = TextPrimary, selectedTextColor = TextPrimary,
                                    unselectedIconColor = TextSecondary, unselectedTextColor = TextSecondary, indicatorColor = CardBg2,
                                ),
                            )
                        }
                    }
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { Header(tab, detail); DetailRow(detail); content(Modifier) }
                }
            }
        }

    @Composable private fun Frame(content: @Composable () -> Unit) = AthleteTheme {
        val d = androidx.compose.ui.platform.LocalDensity.current
        CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, if (big) 1.3f else d.fontScale),
            health.athletedata.app.ui.LocalPool provides Pool.fromMemory(json("profile_mem.json")),
            health.athletedata.app.ui.LocalProducts provides Fueling.Settings("Maltodextrin", "60", "Salztablette", "300").products,
        ) { content() }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable private fun Header(tab: Int, detail: String?) = androidx.compose.foundation.layout.Box(Modifier.background(Bg).padding(top = 14.dp)) {
        health.athletedata.app.ui.LargeTitleBar(
            title = tabs[tab].first, behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(), showLarge = detail == null,
            windowInsets = androidx.compose.foundation.layout.WindowInsets(0),
            actions = { androidx.compose.material3.IconButton(onClick = {}) { Icon(Icons.Filled.Settings, null) } },
            large = {
                if (tab == 0) health.athletedata.app.ui.GreetingHeader("Alex", Greeting.Now(2.0, 3), todayPlan(), LocalDate.now(), 7)
                else Text(tabs[tab].first, color = TextPrimary, fontSize = health.athletedata.app.ui.TextSize.Display, fontWeight = FontWeight.Black)
            },
        )
    }

    @Composable private fun DetailRow(detail: String?) {
        if (detail != null) androidx.compose.foundation.layout.Row(Modifier.padding(start = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = {}) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = TextPrimary) }
            health.athletedata.app.ui.Caps(detail)
        }
    }

    @Composable private fun TabText(t: String) = health.athletedata.app.ui.FitText(t,
        androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp), androidx.compose.material3.LocalContentColor.current)

    /** true: ein laufender Tag für den Tagesring – Radfahrt am Morgen, der Lauf steht heute noch aus. */
    private var running = false
    private fun todayPlan() = JSONObject(res("plan.json").replace("Dauerlauf – 30", t("Dauerlauf – 30", "Endurance run – 30")).replace("TODAY", LocalDate.now().toString()).replace("TOMORROW", LocalDate.now().plusDays(1).toString())).apply {
        if (running) getJSONArray("sessions").objects().firstOrNull { it.optString("sport") == "Run" }?.put("date", LocalDate.now().toString())
    }

    private fun season(): Season {
        val rows = json("history.json").getJSONArray("rows").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        return Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", LocalDate.of(2027, 8, 1), 105.0,
            LocalDate.of(2026, 11, 23), 60.3, Season.dayPoints(rows), Season.plannedWeekly(json("plan120.json")))
    }

    @Test fun heute() = today("1_heute")

    /** Große Systemschrift (130 %): nichts darf abgeschnitten werden. */
    @Test fun bigFont() {
        big = true
        try { today("big_1_heute"); phone("big_3_schlaf", 3) { m -> androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.SleepContent(call("get_sleep", "days" to 14), 470.0, SleepRegularity.analyze(call("get_sleep", "days" to 14)), Load.Ok(nightRecord())) } }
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
        androidx.compose.foundation.layout.Column(m) {
            if (demo) health.athletedata.app.ui.DemoBar(onEnd = {}, statusBar = false, modifier = Modifier.padding(bottom = 6.dp))
            TodayPage()
        }
    }

    /** Die sechs Tage vor heute aus den Demo-Daten, so wie die App sie unter dem Ring zeigt. */
    private fun ringDays(): List<health.athletedata.app.ui.PastDay> {
        val today = LocalDate.now(); val d = Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { today })
        fun ask(n: String, vararg a: Pair<String, Any>) = JSONObject(d.respond(n, JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }))
        val items = (1L..6L).map { today.minusDays(it) }.associateWith { day ->
            val main = ask("get_activity_detail", "date" to day.toString()); val more = main.optJSONArray("other_activities_on_date") ?: org.json.JSONArray()
            RingDays.items(main, (0 until more.length()).map { more.getJSONObject(it).optString("source_activity_id") }.associateWith { ask("get_activity_detail", "source_activity_id" to it) }, day)
        }
        return health.athletedata.app.ui.pastDays(today, items, ask("get_sleep", "days" to 14), emptyList())
    }

    @Composable private fun TodayPage(ring: Boolean = false) {
        val r = SampleMorning.readiness(json("readiness.json"))
        val p = json("pmc.json")
        val today = LocalDate.now().toString()
        // Daten von heute, damit „Heute“ die fertige Nacht zeigt und nicht den Hinweis „Nacht fehlt noch“
        r.put("as_of", today)
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0).put("date", today)
        val acts = JSONObject(res("activities.json").replace("TODAY", today))
        if (ring) acts.getJSONObject("activity").put("startTimeSec", LocalDate.now().atTime(7, 5).atZone(java.time.ZoneId.systemDefault()).toEpochSecond())
        val se = season(); val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), se.raceDate)
        health.athletedata.app.ui.LoadContent(Load.Ok(TodayData(r, p, sleep, emptyList(), acts, todayPlan())), Modifier, onRetry = {}) {
            health.athletedata.app.ui.TodayContent(it, name = "Alex", hour = if (ring) 9 else 7, minute = if (ring) 40 else 30, greeting = false, onCustomize = {}, ring = ring, onRing = {}, ringDays = if (ring) androidx.compose.runtime.remember { ringDays() } else emptyList(), layout = if (ring) TodayLayout.move(TodayLayout.DEFAULT, 1, 0) else TodayLayout.DEFAULT, night = if (ring) call("garmin_get_sleep", "start_date" to today).getJSONArray("records").getJSONObject(0) else null,
                season = se, milestones = listOf(Milestone("a", "⏳", t("Noch $days Tage bis Langdistanz Musterstadt", "$days days to Langdistanz Musterstadt"), t("Jede Einheit bringt dich näher ran.", "Every session brings you closer."))))
        }
    }

    // ---------- Einheiten mit Verlauf, Vergleich, eigene Reihenfolge, Tablet ----------

    private val ride get() = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demo()), false, 248.0)

    // Die gezeichneten Seiten bekommen ihre Verläufe vom Demo-Server, so wie die App im Demo-Modus
    private val demoDay: LocalDate = LocalDate.parse("2026-12-19")
    private val demo = Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { demoDay })
    private fun call(name: String, vararg a: Pair<String, Any>) = JSONObject(demo.respond(name, JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }))
    private fun route(id: String) = health.athletedata.app.ui.RouteUi(RouteShape.parse(call("get_activity_stream", "source_activity_id" to id, "channels" to "lat,lng")))
    private fun nightRecord() = call("garmin_get_sleep", "start_date" to demoDay.toString()).getJSONArray("records").getJSONObject(0)
    private fun sessions(months: Long) = Progress.sessions(call("analyze_pattern", "view" to "sessions", "start" to demoDay.withDayOfMonth(1).minusMonths(months - 1).toString(), "end" to demoDay.toString()))
    private fun mini(s: Progress.Session): MiniArt {
        val day = call("get_activity_detail", "date" to s.date)
        val d = if (day.optJSONObject("activity")?.optString("name") == s.name) day else day.optJSONArray("other_activities_on_date").objects().firstOrNull { it.optString("name") == s.name }
            ?.let { call("get_activity_detail", "source_activity_id" to it.optString("source_activity_id")) } ?: return MiniArt.NONE
        return MiniArt.of(d, call("get_activity_stream", "source_activity_id" to d.getJSONObject("activity").optString("sourceActivityId"), "channels" to "lat,lng,watts,hr,velocity,distance"))
    }

    @Test fun lauf() = phone("17_lauf", 0, t("Einheit", "Session")) { m ->
        val tr = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demoRun()), false, hrBounds = listOf(128.0, 142.0, 152.0, 162.0))
        val j = json("run_detail.json").also { it.getJSONObject("activity").put("name", t("Tempodauerlauf – 10 km", "Tempo run – 10 km")) }
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.ActivityContent(j, trace = tr, route = route("demo-run@2026-11-26@Lauf")) }
    }

    @Test fun vergleich() = phone("18_vergleich", 0, t("Vergleich", "Comparison")) { m ->
        val a = json("ride_detail.json"); val b = json("ride_detail.json")
        listOf(a, b).forEach { it.getJSONObject("activity").put("name", t("Morgenrunde", "Morning loop")) }
        b.getJSONObject("activity").put("date", "2026-10-31").put("elapsedSec", 4955).put("durationDisplay", "1h22m35s").put("avgPower", 146)
            .put("normalizedPower", 176).put("avgHr", 143).put("distanceMeters", 30240).put("trainingLoad", 97).put("distanceDisplay", "30.24km")
        val ub = health.athletedata.app.ui.StreamUi(RideStream.parse(RideStream.demo(4510, 28.36, seed = 12)), false, 248.0)
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.CompareContent(a, ride, b, ub) }
    }

    @Test fun anpassen() = phone("19_anpassen", 0, t("Heute anpassen", "Customise Today")) { m ->
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.TodayLayoutList(TodayLayout.toggle(TodayLayout.DEFAULT, TodayLayout.Card.MILESTONES), {}) }
    }

    @Test fun alleEinheiten() = phone("20_alle_einheiten", 4, t("Alle Einheiten", "All sessions")) { m ->
        val list = sessions(3); val minis = list.take(10).associate { MiniArt.key(it) to mini(it) }
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.AllSessionsContent(AllSessions.State(list, demoDay.withDayOfMonth(1).minusMonths(2)), minis = minis) }
    }

    @Test fun tagebuch() = phone("23_tagebuch", 4, t("Trainingstagebuch", "Training diary")) { m ->
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.DiaryContent(AllSessions.State(sessions(12), demoDay.withDayOfMonth(1).minusMonths(11)), demoDay) }
    }

    // Ring als erste Karte, so wie man ihn sich unter „Heute anpassen“ nach oben zieht
    @Test fun tagesring() { running = true; try { phone("24_tagesring", 0) { m -> androidx.compose.foundation.layout.Column(m) { TodayPage(ring = true) } } } finally { running = false } }

    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    @Test fun tabletHeute() = tablet("21_tablet_heute", 0) { TodayPage() }

    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    @Test fun tabletEinheit() = tablet("22_tablet_einheit", 0, t("Einheit", "Session")) {
        val j = json("ride_detail.json").also { it.getJSONObject("activity").put("name", t("Morgenrunde", "Morning loop")) }
        health.athletedata.app.ui.ActivityContent(j, trace = ride, onCompare = {}, route = route("demo-ride@2026-11-28@Morgenrunde"))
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
            health.athletedata.app.ui.PlanContent(planData(), fixedToday)
        }
    }

    @Test fun schlaf() = phone("3_schlaf", 3) { m ->
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.SleepContent(call("get_sleep", "days" to 14), 470.0, SleepRegularity.analyze(call("get_sleep", "days" to 14)), Load.Ok(nightRecord())) }
    }

    @Test fun fortschritt() = phone("4_fortschritt", 4) { m ->
        androidx.compose.foundation.layout.Box(m) {
            health.athletedata.app.ui.TrainingContent(json("training.json"), season(), onRecap = {})
        }
    }

    @Test fun saison() = phone("5_saison", 0, t("Saison", "Season")) { m ->
        val p = AppViewModel.Prediction("marathon", "3h18m05s", "3h52m40s", "3h31m20s", null,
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
        val b = ShareReport.activity(ctx, health.athletedata.app.ui.activityShareCard(j))
        val f = java.io.File("build/$dir/16_teilen_schwimmen.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun einheit() = phone("6_einheit", 0, t("Einheit", "Session")) { m ->
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.ActivityContent(json("ride_detail.json").also { it.getJSONObject("activity").put("name", t("Morgenrunde", "Morning loop")) }, trace = ride, route = route("demo-ride@2026-11-28@Morgenrunde")) }
    }

    @Test fun trends() = phone("7_trends", 4) { m ->
        val rows = org.json.JSONArray()
        val start = LocalDate.now().minusDays(200)
        for (i in 0 until 200) rows.put(JSONObject().put("date", start.plusDays(i.toLong()).toString())
            .put("ctl", 30 + i * 0.2 + 3 * Math.sin(i / 9.0)).put("hrv", 58 + i * 0.02 + 2 * Math.sin(i / 3.0))
            .put("restingHr", 55 - i * 0.015 + Math.sin(i / 4.0)).put("sleepDurationMin", 420 + 25 * Math.sin(i / 5.0)))
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.TrendsContent(health.athletedata.app.ui.TrendsUi(JSONObject().put("rows", rows), 6)) }
    }

    @Test fun rueckblick() = captureRoboImage("build/$dir/8_rueckblick.png") {
        AthleteTheme {
            androidx.compose.foundation.layout.Box(Modifier.padding(top = 24.dp)) {
                health.athletedata.app.ui.RecapStory(WeekRecap.pages(json("training.json"), json("sleep.json"), json("pmc.json"), LocalDate.parse("2026-11-16")))
            }
        }
    }

    @Test fun ernaehrung() = phone("10_ernaehrung", 2) { m ->
        val ui = health.athletedata.app.ui.NutritionUi(NutritionTest.day(), emptyList(), listOf(Nutrition.Favorite(t("Proteinshake", "Protein shake"), 120.0, 23.0, 2.0, 2.0)))
        androidx.compose.foundation.layout.Box(m) { health.athletedata.app.ui.NutritionContent(0, {}, ui, NutritionTest.plan(), today = NutritionTest.today, hour = 19) }
    }

    @Test fun tools() = phone("9_tools", 0, t("Alle Server-Funktionen", "All server functions")) { m ->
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
            Race("Langdistanz Musterstadt", LocalDate.of(2027, 8, 1), "A", null),
            Race(t("Seequerung Freiwasser", "Lake crossing open water"), LocalDate.of(2027, 8, 29), "C", "3,8 km"),
            Race(t("Herbstmarathon", "Autumn Marathon"), LocalDate.of(2027, 10, 3), "B", null),
        )
        androidx.compose.foundation.layout.Column(m.padding(horizontal = 16.dp)) {
            health.athletedata.app.ui.AllRacesCard(races, LocalDate.of(2026, 12, 3), races.associateWith { RaceDistances.detect(it.name, it.notes) })
        }
    }
}
