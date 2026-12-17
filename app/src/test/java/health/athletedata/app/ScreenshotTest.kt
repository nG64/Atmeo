package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.SleepContent
import health.athletedata.app.ui.TodayContent
import health.athletedata.app.ui.ToolsList
import health.athletedata.app.ui.TrainingContent
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2600dp-xxhdpi")
class ScreenshotTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun json(name: String) = JSONObject(res(name))

    private fun shot(file: String, content: @Composable () -> Unit) =
        captureRoboImage("build/screenshots/$file.png") {
            AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { content() } }
        }

    @Test fun today() = shot("1_heute") {
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList()))
    }

    /** Wie in der App: mit oberer Leiste, damit der Abstand geprüft wird. */
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Test fun todayWithTopBar() = shot("0_heute_mit_leiste") {
        val r = json("readiness.json").put("readiness_score", 83).put("recovery_score", 86).put("verdict", "steady")
            .put("recovery_components", JSONObject("{\"hrv\":12.9,\"rhr\":8.7,\"sleepContribution\":6.6,\"sleepDebt\":-7.3}"))
        val p = json("pmc.json").put("form_status", "slightly fresh").put("tsb", 10.9)
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(1)
        androidx.compose.material3.Scaffold(
            containerColor = Bg,
            topBar = { androidx.compose.material3.TopAppBar(title = { androidx.compose.material3.Text("Heute") }) },
        ) { pad ->
            val today = java.time.LocalDate.now().toString()
            val acts = JSONObject(res("activities.json").replace("TODAY", today))
            val plan = JSONObject(res("plan.json").replace("TODAY", today).replace("TOMORROW", java.time.LocalDate.now().plusDays(1).toString()))
            health.athletedata.app.ui.LoadContent(Load.Ok(TodayData(r, p, sleep, emptyList(), acts, plan)), Modifier.padding(pad), onRetry = {}) {
                TodayContent(it, name = "Alex", now = Greeting.Now(2.0, 3), hour = 7,
                    milestones = listOf(
                        Milestone("a", "⏳", "Noch 200 Tage bis Langdistanz Musterstadt", "Jede Einheit bringt dich näher ran."),
                        Milestone("b", "🏅", "Längste Radfahrt seit 4 Wochen: 152,7 km", "Am 21.11. – stark!"),
                    ))
            }
        }
    }

    @Test fun rideDetail() = shot("5_einheit_rad") {
        health.athletedata.app.ui.ActivityContent(json("ride_detail.json"))
    }

    @Test fun rideDetailTailwind() = shot("5b_einheit_rueckenwind") {
        health.athletedata.app.ui.ActivityContent(json("ride_detail_tail.json"))
    }

    @Test fun strengthDetail() = shot("6_einheit_kraft") {
        health.athletedata.app.ui.ActivityContent(json("strength_detail.json"))
    }

    @org.junit.Before fun berlin() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
        health.athletedata.app.ui.Motion.enabled = false; health.athletedata.app.ui.ThemeState.mode = "dark"
    }

    @Test fun hrvTrend() = shot("7_verlauf_hrv") {
        health.athletedata.app.ui.MetricContent(json("daily.json"), health.athletedata.app.ui.KeyMetric.HRV)
    }

    @Test fun sleepTrend() = shot("8_verlauf_schlaf") {
        health.athletedata.app.ui.MetricContent(json("daily.json"), health.athletedata.app.ui.KeyMetric.SLEEP)
    }

    @Test fun nightDetail() = shot("9_nacht") {
        health.athletedata.app.ui.NightContent(json("night.json"), Load.Ok(json("night_timeline.json")))
    }

    @Test fun settings() = shot("10_einstellungen") {
        health.athletedata.app.ui.SettingsContent("sk_soma_test", health.athletedata.app.notify.NotifySettings(), {}, { _, _ -> }, {})
    }

    private fun season(): Season {
        val rows = json("history.json").getJSONArray("rows").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        // Ziel 110 wie in der athletedata-App, Saisonstart 23.11. mit echtem CTL 75,1
        return Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", java.time.LocalDate.of(2027, 7, 4), 110.0,
            java.time.LocalDate.of(2026, 11, 23), 75.1, Season.dayPoints(rows), Season.plannedWeekly(json("plan120.json")))
    }

    @Test fun seasonScreen() = shot("11_saison") { health.athletedata.app.ui.SeasonContent(season()) }

    @Test fun infoForm() = shot("12_info_form") {
        val ctx = JSONObject().put("tsb", -14.9).put("ctl", 73).put("atl", 87.9)
        androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
            androidx.compose.foundation.layout.Column(
                Modifier.background(health.athletedata.app.ui.CardBg2, androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).padding(24.dp)
            ) {
                androidx.compose.material3.Text("Form (TSB)", color = health.athletedata.app.ui.TextPrimary, fontSize = 22.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
                health.athletedata.app.ui.InfoContent(health.athletedata.app.ui.Info.FORM, health.athletedata.app.ui.formExtra(10.9, ctx))
            }
        }
    }

    private val fixedToday = java.time.LocalDate.of(2026, 11, 28)
    private fun planData(): PlanData {
        val a = json("plan_weeks.json").getJSONArray("sessions")
        val w = org.json.JSONArray(res("watch.json"))
        return PlanData((0 until a.length()).map { a.getJSONObject(it) }, (0 until w.length()).map { w.getString(it) }.toSet())
    }

    @Test fun plan() = shot("15_plan") {
        health.athletedata.app.ui.PlanContent(planData(), fixedToday,
            weather = Weather.commute(json("weather.json"), "2026-11-29"))
    }

    @Test fun planSwim() = shot("16_plan_schwimmen") {
        val s = planData().sessions.first { it.optString("title") == "Lockeres Schwimmen – 1.500 m" }
        health.athletedata.app.ui.PlanSessionContent(s, planData().onWatch, fixedToday)
    }

    @Test fun planRide() = shot("16b_plan_rad") {
        val s = planData().sessions.first { it.optString("title").startsWith("Radtempo") }
        health.athletedata.app.ui.PlanSessionContent(s, planData().onWatch, fixedToday)
    }

    /** Erledigte, verknüpfte Einheit: Teilen oben rechts und Knopf zur aufgezeichneten Einheit. */
    @Test fun planDoneLinked() = shot("16c_plan_erledigt_teilen") {
        val s = JSONObject(planData().sessions.first { it.optString("title").startsWith("Radtempo") }.toString())
            .put("status", "completed").put("linkedActivityId", "a1").put("execution", "DONE")
        androidx.compose.foundation.layout.Column {
            health.athletedata.app.ui.PlanSessionScreen(s, planData().onWatch, onActivity = { _, _ -> }) {}
        }
    }

    @Test fun overview() = shot("17_uebersicht") { health.athletedata.app.ui.TrainingContent(json("training.json"), season(), onRecap = {}) }
    @Test fun swimList() = shot("17b_schwimmen_liste") {
        health.athletedata.app.ui.SportSessionsContent("swim", 28, Progress.sessions(json("swim_sessions.json")))
    }
    @Test fun curves() {
        shot("18_bestwerte") { health.athletedata.app.ui.BestsContent(json("curves.json"), weightKg = 72.0) }
        shot("18b_bestwerte_laufen") { health.athletedata.app.ui.BestsContent(json("curves.json"), startSport = 1) }
    }
    @Test fun strength() = shot("19_kraft") {
        health.athletedata.app.ui.StrengthContent(Progress.strength(json("hevy.json").getJSONArray("workouts")))
    }
    @Test fun body() = shot("20_koerper") { health.athletedata.app.ui.BodyContent(season()) }
    @Test fun routesList() = shot("21_strecken") { health.athletedata.app.ui.RoutesContent(Progress.routes(json("routes.json"))) }

    @Test fun rideWithRating() = shot("22_bewerten") {
        health.athletedata.app.ui.ActivityContent(json("ride_detail.json").also {
            it.getJSONObject("activity").put("id", "e52489a7").put("rpe", 6).put("feel", 4)
        }, onRate = { _, _ -> })
    }

    @Test fun todayWithWarning() = shot("23_warnung") {
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList()),
            warning = Weather.warning(json("anomalies.json"), "2026-11-17"))
    }


    /** Barrierefreiheit: große Schrift (Systemeinstellung 150 %) darf nichts abschneiden. */
    private fun bigShot(file: String, content: @Composable () -> Unit) = shot(file) {
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1.5f)) { content() }
    }
    @Test fun todayLargeFont() = bigShot("98a_gross_heute") {
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        TodayContent(TodayData(json("readiness.json"), json("pmc.json"), sleep, emptyList()))
    }
    @Test fun trainingLargeFont() = bigShot("98b_gross_training") { TrainingContent(json("training.json")) }

    @Test fun sameRoute() = shot("99_gleiche_runde") {
        Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.SameRouteCard(SameRoute.find(SameRouteTest.now(), SameRouteTest.list())!!) }
    }

    @Test fun newCards2026() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Hidden.load(appPrefs(ctx))
        Hidden.hide(appPrefs(ctx), Hidden.Entry("1", "2026-11-28", "Doppelt erkannte Ausfahrt"))
        shot("100_neue_karten") { Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.WhatsNewCard(WhatsNew.Entry("3.30.0", "Renntag, Vorjahresvergleich und mehr",
                listOf("Renntag-Ansicht mit Countdown bis zum Start", "Gleiche Runde vor einem Jahr im Vergleich", "Einheiten in atmeo ausblenden"))) {}
            health.athletedata.app.ui.DemoHintCard {}
            health.athletedata.app.ui.HiddenCard()
            health.athletedata.app.ui.FeedbackCard()
        } }
    }

    @Test fun sleep() = shot("2_schlaf") { SleepContent(json("sleep.json"), 496.0) }

    @Test fun training() = shot("3_training") { TrainingContent(json("training.json")) }

    @Test fun tools() = shot("4_tools") {
        val tools = res("tools.txt").trim().split(Regex("\\s+")).map { ToolInfo(it, "", null) }
        ToolsList(
            ToolsData(tools, setOf("garmin", "google_calendar", "google_health", "hevy", "rouvy", "whoop", "withings")),
            onSelect = {}, initiallyExpanded = listOf("f_SLEEP"),
        )
    }

    private fun recapPages() = WeekRecap.pages(json("training.json"), json("sleep.json"), json("pmc.json"), java.time.LocalDate.parse("2026-11-16"))

    @Test fun recapStory() = shot("30_wochenrueckblick") { health.athletedata.app.ui.RecapStory(recapPages()) }

    @Test fun recapStoryPlan() = shot("31_wochenrueckblick_sport") { health.athletedata.app.ui.RecapStory(recapPages(), startPage = 1) }

    private fun saveBitmap(name: String, b: android.graphics.Bitmap) {
        val f = java.io.File("build/screenshots/$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun shareActivity() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        saveBitmap("32_teilen_einheit", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(json("ride_detail.json"))))
        saveBitmap("32c_teilen_einheit_strecke", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(json("ride_detail.json"))
            .copy(route = RouteShape.trim(RouteShapeTest.loop()))))
        saveBitmap("32e_teilen_einheit_leistung", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(json("ride_detail.json"))
            .copy(route = RouteShape.trim(RouteShapeTest.loop()), power = demoPower(), powerSec = 90 * 60, ftp = 215.0)))
        // Laufen mit Watt: kein Leistungsgraph (FTP gilt nur fürs Rad)
        val run = health.athletedata.app.ui.activityShareCard(json("ride_detail.json")).copy(sport = "run", power = demoPower(), powerSec = 90 * 60, ftp = 215.0)
        saveBitmap("32f_teilen_lauf_ohne_leistungsgraph", Share.activity(ctx, run))
        // Laufen: Pace-Graph in Pulszonen-Farben (Steigerungen als Spitzen, Ampelstopp als Lücke)
        val bounds = RunZones.parse(json("readiness.json"))
        val runCard = health.athletedata.app.ui.activityShareContent(runJson(), RouteShape.trim(RouteShapeTest.loop()),
            pace = health.athletedata.app.ui.paceTrace(demoRunStream(), bounds))
        saveBitmap("32g_teilen_lauf_pace", runCard.card!!(ctx, health.athletedata.app.ui.ShareSel(runCard.title, runCard.stats, emptyList())))
        saveBitmap("32h_teilen_lauf_pace_ohne_zonen", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(runJson())
            .copy(speed = health.athletedata.app.ui.paceTrace(demoRunStream(), null)!!.speed, paceSec = 41 * 60)))
        saveBitmap("32b_teilen_kraft", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(json("strength_detail.json"))))
    }

    /** Synthetische Rad-Einheit, 90 min alle 10 s: Einfahren, 3 × 12 min Sweet Spot, Sprints, Ausfahren. */
    private fun demoPower(): List<Double> {
        val rnd = java.util.Random(7)
        return (0 until 540).map { i ->
            val m = i / 6.0
            val base = when {
                m < 15 -> 110 + m * 4
                m < 75 && ((m - 15) % 17) < 12 -> 200.0
                m < 75 -> 135.0
                m < 80 -> if (i % 6 < 2) 520.0 else 150.0
                else -> 140 - (m - 80) * 3
            }
            (base + rnd.nextGaussian() * base * 0.06).coerceAtLeast(0.0)
        }
    }

    /** Lauf (aus der Rad-Vorlage umgebaut), ohne Watt. */
    private fun runJson() = json("ride_detail.json").also { j ->
        j.getJSONObject("activity").put("sportType", "Run").put("name", "Lockerer Lauf mit Steigerungen").put("distanceDisplay", "6.82km")
            .put("distanceMeters", 6820).put("durationDisplay", "41m02s").put("elapsedSec", 2462).put("avgHr", 141).put("elevationGainM", 38)
            .apply { listOf("avgPower", "normalizedPower", "maxPower", "powerZones").forEach { remove(it) } }
            .getJSONObject("hrZones").getJSONObject("zones").apply {
                listOf(6, 22, 61, 9, 2).forEachIndexed { i, pct -> getJSONObject("z${i + 1}").put("pct", pct) }
            }
    }

    /** Synthetischer Lauf-Stream wie von get_activity_stream: alle 2 s Tempo und Puls; 5 × 20 s Steigerungen und ein Ampelstopp. */
    private fun demoRunStream(): JSONObject {
        val rnd = java.util.Random(11)
        var hr = 95.0
        val lines = (0..1230).map { i ->
            val t = i * 2; val m = t / 60.0
            val v = when {
                m < 3 -> 8.8 + m * 0.4
                m in 14.0..14.4 -> 0.0                                  // Ampel
                m >= 31 && m < 37 && ((m - 31) % 1.2) < 0.34 -> 15.5     // Steigerung 20 s
                m >= 38 -> 9.0
                else -> 10.4 + 0.25 * kotlin.math.sin(m / 3)
            }
            val target = when { v == 0.0 -> 118.0; v > 14 -> 162.0; m < 3 -> 128.0; m >= 38 -> 132.0; else -> 136.0 + m * 0.35 }
            hr += (target - hr) * 0.06
            val speed = if (v == 0.0) 0.0 else v + rnd.nextGaussian() * 0.25
            "t=$t hr${Math.round(hr + rnd.nextGaussian())} ${"%.1f".format(java.util.Locale.ROOT, speed)}km/h"
        }
        return JSONObject().put("stream", JSONObject().put("samples", org.json.JSONArray(lines)))
    }

    /**
     * Becken-Einheit 25 m, 2.000 m: 300 Einschwimmen (Kraul, Rücken, Brust), 8 × 100 Kraul mit Pausen und leichtem Steigern,
     * 4 × 50 Lagen-Wechsel, 300 Kraul locker, 400 Kraul ruhig – dazu eine Fehlmessung (halbe Bahn).
     */
    private fun swimWaveJson(): JSONObject {
        val rnd = java.util.Random(5)
        val lines = mutableListOf<String>()
        fun len(stroke: String, sec: Double) { val s = sec + rnd.nextGaussian() * 0.8; lines += "#${lines.size + 1} $stroke ${"%.1f".format(java.util.Locale.ROOT, s)}s ${(s * 4).toInt() / 60}:${"%02d".format((s * 4).toInt() % 60)}/100m 18str swolf${(s + 18).toInt()} cad30" }
        fun rest(sec: Double) { lines += "#${lines.size + 1} rest ${sec}s" }
        repeat(8) { len("freestyle", 31.0) }; repeat(2) { len("backstroke", 35.0) }; repeat(2) { len("breaststroke", 37.0) }; rest(30.0)
        for (i in 0 until 8) { repeat(4) { len("freestyle", 27.5 - i * 0.35) }; rest(20.0) }
        lines += "#${lines.size + 1} freestyle 9.2s 0:36/100m 6str swolf15 cad30"   // Wandberührung
        repeat(2) { len("backstroke", 33.0) }; repeat(2) { len("breaststroke", 35.0) }; repeat(2) { len("butterfly", 30.5) }; repeat(2) { len("freestyle", 26.0) }; rest(40.0)
        repeat(12) { len("freestyle", 29.5) }; repeat(16) { len("freestyle", 30.5) }
        return json("ride_detail.json").also { j ->
            j.getJSONObject("activity").put("sportType", "Swim").put("name", "Hallenbad").put("distanceMeters", 2000).put("distanceDisplay", "2.00km")
                .put("durationDisplay", "52m30s").put("elapsedSec", 3150).put("poolLengthMeters", 25).put("poolLengths", org.json.JSONArray(lines))
                .apply { listOf("avgPower", "normalizedPower", "maxPower", "powerZones", "elevationGainM").forEach { remove(it) } }
        }
    }

    /** Schwimm-Einheit (aus der Rad-Vorlage umgebaut): Distanz in Metern. */
    private fun swimJson() = json("ride_detail.json").also { j ->
        j.getJSONObject("activity").put("sportType", "Swim").put("distanceDisplay", "1.85km").put("durationDisplay", "48m10s").put("name", "Schwimmen Hallenbad")
            .apply { listOf("avgPower", "normalizedPower", "maxPower", "powerZones", "elevationGainM").forEach { remove(it) } }
    }

    @Test fun shareSwim() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        saveBitmap("32i_teilen_schwimmen_welle", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(swimWaveJson())))
        saveBitmap("32d_teilen_schwimmen", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(swimJson())))
    }

    /** Kraft aus Hevy gegen den Plan (Namen übersetzt, weniger Sätze, Plank in Sekunden). */
    @Test fun strengthVsPlan() = shot("104a_kraft_plan_vs_gemacht") {
        health.athletedata.app.ui.ActivityContent(json("strength_hevy_detail.json"), "Kraft B – Beine & Core", plan = json("strength_hevy_plan.json"))
    }

    @Test fun strengthShareHevy() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        saveBitmap("104b_teilen_kraft_hevy", Share.activity(ctx, health.athletedata.app.ui.activityShareCard(json("strength_hevy_detail.json"))))
    }

    @Test fun analysisCards() = shot("110a_locker_hart_balance_effizienz") {
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.AnalysisCards(JSONObject().put("intensity", json("analysis_intensity.json"))
                .put("balance", json("analysis_balance.json")).put("efficiency", json("analysis_efficiency.json")))
        }
    }

    @Test fun goalAndResult() = shot("110b_zielcheck_ergebnis") {
        val demo = Demo({ res(it) })
        val rc = JSONObject(demo.respond("reality_check_goal", JSONObject()))
        val r = Analysis.goalCheck(Analysis.GoalMetric.FTP, 215.0, 240.0, 16, rc)
        val text = demo.respond("race_results_lookup", JSONObject().put("athlete_name", "Alex Muster"))
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.GoalCheckCard(health.athletedata.app.ui.GoalUi(Load.Ok(r), { 215.0 }, 16, { _, _, _, _ -> }, {}), initialTarget = "240")
            health.athletedata.app.ui.RaceResultCard(health.athletedata.app.ui.ResultsUi(Load.Ok(Analysis.results(text)), "Alex Muster",
                "IRONMAN Musterstadt" to 2026, { _, _, _ -> }, {}))
        }
    }

    @Test fun intensityLowCoverage() = shot("110c_locker_hart_wenig_daten") {
        val o = json("analysis_intensity.json").put("overall", JSONObject.NULL)
        o.getJSONObject("excluded").put("endurance_sessions_without_zone_data", 40)
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.AnalysisCards(JSONObject().put("intensity", o)) }
    }

    /** Neutrales „Foto“ für Vorschaubilder: Himmel, Sonne, Hügel. */
    private fun fakePhoto(): android.graphics.Bitmap {
        val b = android.graphics.Bitmap.createBitmap(1200, 1600, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 1600f, intArrayOf(0xFF2B4C7E.toInt(), 0xFFE58C5A.toInt(), 0xFFF4C27A.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 1200f, 1600f, p); p.shader = null
        p.color = 0xFFFFE2A8.toInt(); c.drawCircle(820f, 900f, 120f, p)
        p.color = 0xFF3A4A3F.toInt(); c.drawPath(android.graphics.Path().apply { moveTo(0f, 1150f); cubicTo(300f, 950f, 600f, 1250f, 1200f, 1050f); lineTo(1200f, 1600f); lineTo(0f, 1600f); close() }, p)
        p.color = 0xFF1F2A24.toInt(); c.drawPath(android.graphics.Path().apply { moveTo(0f, 1350f); cubicTo(400f, 1250f, 800f, 1450f, 1200f, 1300f); lineTo(1200f, 1600f); lineTo(0f, 1600f); close() }, p)
        return b
    }

    private val demoBadges = listOf("Längste Radfahrt seit 4 Wochen: 152,7 km", "12 min schneller als vor einem Jahr")

    @Test fun studioActivity() = shot("120a_teilen_studio") {
        val c = health.athletedata.app.ui.activityShareContent(json("ride_detail.json"), RouteShapeTest.loop(), badges = demoBadges, triathlete = true)
        health.athletedata.app.ui.ShareStudio(c, OverlayStyle.CARD)
    }

    @Test fun studioPhoto() = shot("120b_teilen_studio_foto") {
        val c = health.athletedata.app.ui.activityShareContent(json("ride_detail.json"), RouteShapeTest.loop(), badges = demoBadges, triathlete = true)
        health.athletedata.app.ui.ShareStudio(c, OverlayStyle.STICKER, previewPhoto = fakePhoto(), previewFormat = ShareFormat.FEED)
    }

    @Test fun shareNewCards() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val a = health.athletedata.app.ui.activityShareCard(json("ride_detail.json")).copy(route = RouteShape.trim(RouteShapeTest.loop()), badges = demoBadges)
        saveBitmap("121a_karte_abzeichen", Share.activity(ctx, a))
        val photoFeed = ShareStudio.compose(Share.overlay(ctx, OverlayData.of(a), OverlayStyle.STICKER), true, ShareFormat.FEED, fakePhoto(), Placement.default(OverlayStyle.STICKER, ShareFormat.FEED))
        saveBitmap("121b_foto_sticker_feed", photoFeed)
        saveBitmap("121c_foto_overlay_story", ShareStudio.compose(Share.overlay(ctx, OverlayData.of(a), OverlayStyle.STACK), true, ShareFormat.STORY, fakePhoto(), Placement(0.5f, 0.42f, 0.7f)))
        saveBitmap("121d_karte_quadrat", ShareStudio.compose(Share.activity(ctx, a), false, ShareFormat.SQUARE, null, Placement(0.5f, 0.5f, 1f)))
        val text = Demo({ res(it) }).respond("race_results_lookup", JSONObject().put("athlete_name", "Alex Muster"))
        val r = Analysis.results(text).first()
        saveBitmap("121e_karte_rennergebnis", Share.raceResult(ctx, r, "IRONMAN Musterstadt", 2026))
        saveBitmap("121f_karte_countdown", Share.countdownCard(ctx, "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(87), 87,
            listOf("Fitness" to "58", "Ziel-Fitness" to "85", "Phase" to "Grundlage"), (0 until 90).map { 30 + it * 0.3 + kotlin.math.sin(it / 5.0) * 3 }))
    }

    @Test fun updateBanner() = shot("86_update_hinweis") {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(vertical = 40.dp)) {
            listOf(UpdateState.Available(65), UpdateState.Downloading(62), UpdateState.Ready, UpdateState.Rejected("3.31.4", notNewer = true)).forEach {
                health.athletedata.app.ui.UpdateBanner(it, {}, {}, {})
            }
        }
    }

    @Test fun activitySwim() = shot("32e_einheit_schwimmen") { health.athletedata.app.ui.ActivityContent(swimJson()) }

    @Test fun shareWeek() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val w = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"),
            java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(217))!!
        saveBitmap("33_teilen_woche_dashboard", Share.week(ctx, w, WeekStyle.DASHBOARD))
        saveBitmap("33b_teilen_woche_poster", Share.week(ctx, w, WeekStyle.POSTER))
        saveBitmap("33c_teilen_woche_kompakt", Share.week(ctx, w, WeekStyle.COMPACT))
        saveBitmap("33d_teilen_karte", Share.page(ctx, recapPages().first { it.key == "sleep" }, w))
    }

    @Test fun shareOverlays() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val ride = OverlayData.of(health.athletedata.app.ui.activityShareCard(json("ride_detail.json")).copy(route = RouteShape.trim(RouteShapeTest.loop())))
        val run = OverlayData.of(health.athletedata.app.ui.activityShareCard(json("ride_detail.json").also { j ->
            j.getJSONObject("activity").put("sportType", "Run").put("distanceDisplay", "10.4km").put("durationDisplay", "52m30s").put("name", "Lockerer Lauf")
                .apply { listOf("avgPower", "normalizedPower", "maxPower", "powerZones", "elevationGainM").forEach { remove(it) } }
        }).copy(route = RouteShape.trim(RouteShapeTest.loop())))
        val w = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"),
            java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(217))!!
        saveBitmap("96a_overlay_stack", Share.overlay(ctx, ride, OverlayStyle.STACK))
        saveBitmap("96b_overlay_leiste", Share.overlay(ctx, ride, OverlayStyle.BAR))
        saveBitmap("96c_overlay_sticker", Share.overlay(ctx, ride, OverlayStyle.STICKER))
        saveBitmap("96d_overlay_leiste_dunkel", Share.overlay(ctx, run, OverlayStyle.BAR, dark = true))
        saveBitmap("96e_overlay_lauf_stack", Share.overlay(ctx, run, OverlayStyle.STACK))
        saveBitmap("96f_overlay_woche", Share.overlay(ctx, OverlayData.of(w), OverlayStyle.STACK))
        saveBitmap("96g_overlay_woche_sticker", Share.overlay(ctx, OverlayData.of(w), OverlayStyle.STICKER))
    }

    /** Liquid Glass gegen den bisherigen flachen Stil – Einheit, Kraft, Woche und Sticker auf einem Foto. */
    @Test fun shareGlass() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val ride = health.athletedata.app.ui.activityShareCard(json("ride_detail.json")).copy(route = RouteShape.trim(RouteShapeTest.loop()))
        val strength = health.athletedata.app.ui.activityShareCard(json("strength_detail.json"))
        val w = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"),
            java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(217))!!
        // „Foto“: Abendhimmel mit Horizont, damit man das Glas des Stickers sieht
        fun photo(sticker: android.graphics.Bitmap): android.graphics.Bitmap {
            val b = android.graphics.Bitmap.createBitmap(1080, 1350, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 1350f, intArrayOf(0xFF2B4C8C.toInt(), 0xFFE08A5B.toInt(), 0xFFF5C26B.toInt(), 0xFF3A3F2E.toInt()),
                floatArrayOf(0f, 0.5f, 0.68f, 0.7f), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 1080f, 1350f, p); p.shader = null
            p.color = 0xFFFFE3A0.toInt(); c.drawCircle(760f, 880f, 90f, p)
            p.color = 0xFF23281D.toInt(); c.drawRect(0f, 945f, 1080f, 1350f, p)
            c.drawBitmap(sticker, 40f, 760f, null); return b
        }
        val stickerData = OverlayData.of(ride)
        for (glass in listOf(false, true)) {
            Share.glassStyle = glass
            val sfx = if (glass) "glas" else "alt"
            saveBitmap("102a_${sfx}_einheit", Share.activity(ctx, ride))
            saveBitmap("102b_${sfx}_kraft", Share.activity(ctx, strength))
            saveBitmap("102c_${sfx}_woche", Share.week(ctx, w, WeekStyle.DASHBOARD))
            saveBitmap("102d_${sfx}_sticker_foto", photo(Share.overlay(ctx, stickerData, OverlayStyle.STICKER)))
        }
        Share.glassStyle = true
    }

    @Test fun launcherIcon() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val b = android.graphics.Bitmap.createBitmap(432, 432, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val clip = android.graphics.Path().apply { addCircle(216f, 216f, 216f, android.graphics.Path.Direction.CW) }
        c.clipPath(clip)
        listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground).forEach {
            ctx.getDrawable(it)!!.apply { setBounds(0, 0, 432, 432); draw(c) }
        }
        saveBitmap("34_icon", b)
    }

    private fun pool() = Pool.fromMemory(json("profile_mem.json"))

    @Composable private fun withProfile(content: @Composable () -> Unit) =
        androidx.compose.runtime.CompositionLocalProvider(
            health.athletedata.app.ui.LocalPool provides pool(),
            health.athletedata.app.ui.LocalProducts provides Fueling.Settings("Maltodextrin", "60", "Salztablette", "300").products,
        ) { content() }

    @Test fun settingsPool() = shot("40_einstellungen_schwimmzeiten") {
        health.athletedata.app.ui.PoolSettingsCard((1..7).associateWith { pool()[it] ?: Pool.Day(false, "") } + (1 to Pool.Day(false, "")), {}, {})
    }

    @Test fun planSwimWithPool() = shot("41_plan_schwimmen_bad") {
        withProfile {
            val s = planData().sessions.first { it.optString("title") == "Lockeres Schwimmen – 1.500 m" }
            health.athletedata.app.ui.PlanSessionContent(s, planData().onWatch, java.time.LocalDate.of(2026, 11, 28))
        }
    }

    @Test fun planLongRideFueling() = shot("42_plan_verpflegung") {
        withProfile {
            val s = JSONObject("""{"date":"2026-12-05","sport":"Ride","title":"Lange Radgrundlage – 3:00 h","targetDurationMin":180,"targetLoad":160,"status":"planned"}""")
            health.athletedata.app.ui.PlanSessionContent(s, emptySet(), java.time.LocalDate.of(2026, 11, 28))
        }
    }

    @Test fun dayCard() = shot("43_dein_tag") {
        val plan = JSONObject("""{"sessions":[{"date":"2026-11-29","sport":"Swim","title":"Lockeres Schwimmen – 1.500 m","targetDurationMin":35,"status":"planned"},
            {"date":"2026-11-29","sport":"Run","title":"Lauf","targetDurationMin":35,"status":"planned"}]}""")
        androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) {
            health.athletedata.app.ui.DayPlanCard(json("calendar.json"), plan, pool(), java.time.LocalDate.of(2026, 11, 29), java.time.LocalTime.of(5, 30))
        }
    }

    @Test fun weatherClothing() = shot("44_plan_wetter_kleidung") {
        val w = Weather.commute(json("weather.json"), "2026-11-29")!!.copy(sunrise = "07:40", sunset = "16:24")
        health.athletedata.app.ui.PlanContent(planData(), fixedToday, weather = w)
    }

    @Test fun seasonPrediction() = shot("45_saison_prognose") {
        val p = health.athletedata.app.AppViewModel.Prediction("marathon", "3h36m12s", "4h15m43s", "3h52m28s",
            "Langsames Ende ist breit, weil dein längster Lauf in 90 Tagen (20,5 km) noch kurz ist.",
            listOf("2026-11-01" to 14400.0, "2026-11-08" to 14250.0, "2026-11-15" to 14100.0, "2026-11-22" to 14000.0, "2026-11-29" to 13948.0))
        val est = TriEstimate.estimate(TriEstimate.Inputs(107.0, 215.0, 68.0, 12972.0, 15343.0, 3.8, 180.0, 42.2, 1500.0))
        val s = season().copy(otherRaces = listOf(Race("Volkstriathlon Musterstadt", java.time.LocalDate.of(2027, 6, 6), "B", "Sprint am See")), goalHours = 12.0 to 14.0)
        val prepRace = s.otherRaces.first()
        val run = RaceDistances.runFromPerf(json("perf.json"), 10.0)!!
        val prepEst = TriEstimate.estimate(TriEstimate.Inputs(107.0, 215.0, 68.0, run.first, run.second, 0.8, 40.0, 10.0, 200.0))
        health.athletedata.app.ui.SeasonContent(s, p, est, listOf("2026-11-15" to 46200.0, "2026-11-22" to 45600.0, "2026-11-29" to 45100.0),
            mapOf(prepRace to (Distances(0.8, 40.0, 10.0) to prepEst)), fuel = fuelUi(s, est, prepRace, prepEst))
    }

    private fun fuelUi(s: Season, est: TriEstimate.Result?, prepRace: Race, prepEst: TriEstimate.Result?, open: Boolean = false): health.athletedata.app.ui.FuelUi {
        val prod = Fueling.Settings("Maltodextrin", "60", "Salztablette", "300").products
        val tests = listOf(RaceFuel.SweatTest("2026-11-20", "Lange Ausfahrt", 1.05, 18.0, 560.0))
        return health.athletedata.app.ui.FuelUi(
            mainRace = Race(s.raceName, s.raceDate, "A", s.raceType),
            main = est?.let { RaceFuel.plan(it, 25.0, tests, prod) },
            prep = mapOf(prepRace to prepEst?.let { RaceFuel.plan(it, 20.0, tests, prod) }),
            weather = { r -> AppViewModel.RaceWeather(if (r == prepRace) 20.0 else 25.0, false, null) },
            tests = tests,
            candidates = Load.Ok(listOf(RaceFuel.Candidate("2026-11-28", "Morgenrunde", 1.31, 72.4, 71.5, 560.0, 6.0))),
            initiallyExpanded = open,
        )
    }

    /** Verpflegung im Rennen, aufgeklappt (Hauptrennen). */
    @Test fun raceFueling() = shot("48_verpflegung_rennen") {
        val est = TriEstimate.estimate(TriEstimate.Inputs(107.0, 215.0, 72.0, 12972.0, 15343.0, 3.8, 180.0, 42.2, 1500.0))
        val s = season()
        val prep = Race("Volkstriathlon Musterstadt", java.time.LocalDate.of(2027, 6, 6), "B", null)
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
            health.athletedata.app.ui.RaceFuelCard(fuelUi(s, est, prep, null, open = true))
        }
    }

    @Test fun swimBests() = shot("49_bestwerte_schwimmen") {
        val sw = SwimBests.parse(json("swim_detail.json"))!!
        val sum = SwimBests.summary(listOf(sw, sw.copy(date = "2026-06-01", lengths = sw.lengths.map { it.first to it.second * 1.05 })), java.time.LocalDate.parse("2026-11-29"), 2, 2)
        health.athletedata.app.ui.BestsContent(json("curves.json"), sum, 107.0, startSport = 2)
    }

    @Test fun yearRecap() {
        val pages = YearRecap.pages(json("year.json"), json("year_older.json"), 2026, json("curves.json"), null, "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(217))
        listOf(0, 1, 3, 4).forEach { i ->
            captureRoboImage("build/screenshots/50_jahr_$i.png") {
                AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { health.athletedata.app.ui.RecapStory(pages, startPage = i, title = "Jahresrückblick 2026") } }
            }
        }
    }

    @Test fun notesCard() = shot("51_notizen") {
        val today = java.time.LocalDate.now()
        val notes = listOf(
            Notes.Note("1", today.minusDays(6).toString(), Notes.Kind.PAIN, "Achillessehne", 3, "zwickt beim Antritt"),
            Notes.Note("2", today.minusDays(1).toString(), Notes.Kind.PAIN, "Achillessehne", 2, "besser, nur morgens steif"),
            Notes.Note("3", today.toString(), Notes.Kind.TIRED, null, 3, "schwere Beine nach dem langen Ritt"),
            Notes.Note("4", today.minusDays(2).toString(), Notes.Kind.ILL, null, 3, ""),
            Notes.Note("5", today.minusDays(1).toString(), Notes.Kind.ILL, null, 2, ""),
            Notes.Note("6", today.toString(), Notes.Kind.ILL, null, 0, ""),
        )
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { health.athletedata.app.ui.NotesCard(health.athletedata.app.ui.NotesUi(notes), today) }
    }

    @Test fun sportSplit() = shot("52_verteilung") {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
            health.athletedata.app.ui.SportSplitCard(SportSplit.of(json("training.json"), "Langdistanz Musterstadt", "Langdistanz-Triathlon")!!)
        }
    }

    @Test fun heatCard() = shot("53_hitze") {
        val today = java.time.LocalDate.now()
        val race = Race("Langdistanz Musterstadt", today.plusDays(26), "A", null)
        val (from, to) = HeatPrep.window(race.date)
        val list = listOf(HeatPrep.Session(today.minusDays(1).toString(), "Lange Ausfahrt", "27 °C"), HeatPrep.Session(today.minusDays(3).toString(), "Sauna", "eingetragen"),
            HeatPrep.Session(today.minusDays(5).toString(), "Lauf am Nachmittag", "29 °C"), HeatPrep.Session(today.minusDays(7).toString(), "Rouvy indoor", "Indoor"))
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) {
            health.athletedata.app.ui.HeatCard(AppViewModel.Heat(race, from, to, list, true), today)
        }
    }

    @Test fun onboarding() = captureRoboImage("build/screenshots/54_einrichtung.png") {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        appPrefs(app).edit().clear().apply()
        AthleteTheme { health.athletedata.app.ui.OnboardingScreen(AppViewModel(app)) {} }
    }

    @Test fun newCards() {
        val race = Race("Langdistanz Musterstadt", java.time.LocalDate.parse("2027-07-04"), "A", "Langdistanz-Triathlon")
        val est = TriEstimate.estimate(TriEstimate.Inputs(107.0, 215.0, 72.0, 12972.0, 15343.0, 3.8, 180.0, 42.2, 1500.0))
        val report = RaceReport.build(race, RaceReportTest().sessions(), est, 12.0 to 14.0)!!
        shot("55_rennbericht") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { health.athletedata.app.ui.RaceReportCard(report) } }
        val rows = org.json.JSONArray()
        listOf(52, 51, 50, 38, 42, 46).forEachIndexed { i, h -> rows.put(JSONObject().put("date", java.time.LocalDate.parse("2027-07-01").plusDays(i.toLong()).toString())
            .put("hrv", h).put("hrvBaseline60d", 50).put("restingHr", if (i >= 3) 52 else 46).put("rhrBaseline60d", 46).put("sleepDurationMin", 492)) }
        val rc = RaceReport.recovery(listOf(race), JSONObject().put("rows", rows), java.time.LocalDate.parse("2027-07-07"))!!
        shot("56_erholung") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { health.athletedata.app.ui.RecoveryCard(rc) } }
        val tr = org.json.JSONArray(); val st = java.time.LocalDate.parse("2026-06-01"); var next = 50.0
        for (i in 0 until 160) {
            val load = when { i % 7 == 0 -> 0.0; i % 7 == 3 -> 250.0; else -> 80.0 }; val sl = if (i % 5 == 0) 380.0 else 470.0
            tr.put(JSONObject().put("date", st.plusDays(i.toLong()).toString()).put("hrv", next).put("rdy", if (sl < 420) 61.0 else 73.0).put("sleepDurationMin", sl).put("load", load))
            next = when (load) { 250.0 -> 46.0; 0.0 -> 54.0; else -> 50.0 }
        }
        shot("57_erkenntnisse") { health.athletedata.app.ui.InsightsContent(Insights.all(JSONObject().put("rows", tr)), 160) }
        shot("58_koerper") { health.athletedata.app.ui.BodyContent(season(), 215.0, 68.5 to 69.5) }
        val hevy = JSONObject(javaClass.classLoader!!.getResource("hevy.json")!!.readText()).getJSONArray("workouts")
        shot("59_kraft") { health.athletedata.app.ui.StrengthContent(Progress.strength(hevy)) }
        shot("60_urlaub") { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { health.athletedata.app.ui.VacationBanner(java.time.LocalDate.now().plusDays(10)) } }
    }

    @Test fun nutritionAndYearShare() {
        val day = NutritionTest.day()
        val favs = listOf(Nutrition.Favorite("Proteinshake", 120.0, 23.0, 2.0, 2.0), Nutrition.Favorite("Haferflocken mit Banane", 620.0, 24.0, 98.0, 14.0), Nutrition.Favorite("Riegel", 220.0, 4.0, 30.0, 8.0))
        val ui = health.athletedata.app.ui.NutritionUi(day, Nutrition.recent(NutritionTest.log(), NutritionTest.today), favs)
        shot("61_ernaehrung_zu") { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.NutritionCard(ui, today = NutritionTest.today) } }
        shot("62_ernaehrung_auf") { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.NutritionCard(ui, startExpanded = true, today = NutritionTest.today) } }
        shot("65_weckzeit") { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.TimeChoice("Normale Weckzeit", java.time.LocalTime.of(5, 45)) {} } }
        shot("66_benachrichtigung_status") { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.NotifyStatus() } }
        shot("63_mahlzeit_eintragen") { health.athletedata.app.ui.FoodSheetContent(ui, NutritionTest.today) }
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val y = YearRecap.share(json("year.json"), json("year_older.json"), 2026, json("curves.json"))!!
        saveBitmap("64_teilen_jahr_dashboard", Share.year(ctx, y, WeekStyle.DASHBOARD))
        saveBitmap("64b_teilen_jahr_poster", Share.year(ctx, y, WeekStyle.POSTER))
        saveBitmap("64c_teilen_jahr_kompakt", Share.year(ctx, y, WeekStyle.COMPACT))
    }

    @Test fun nutritionTab() {
        val day = NutritionTest.day()
        val favs = listOf(Nutrition.Favorite("Proteinshake", 120.0, 23.0, 2.0, 2.0))
        val ui = health.athletedata.app.ui.NutritionUi(day, Nutrition.recent(NutritionTest.log(), NutritionTest.today), favs)
        shot("71_ernaehrung_tab") { health.athletedata.app.ui.NutritionContent(0, {}, ui, NutritionTest.plan(), today = NutritionTest.today, hour = 19, openExplain = "carbs") }
        shot("72_ernaehrung_woche") { health.athletedata.app.ui.NutritionContent(1, {}, ui, planData().let { p -> JSONObject().put("sessions", org.json.JSONArray(p.sessions)) }, today = fixedToday) }
        shot("73_heute_ernaehrung_zeile") { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.NutritionSummaryRow(day) {} } }
    }

    @Test fun wellbeing() {
        val w = Infection.check(WellbeingTest.daily(52.0, 38.0), java.time.LocalDate.parse("2026-12-01"))!!
        val r = SleepRegularity.analyze(WellbeingTest.sleep())!!
        shot("74_infekt_schlaf_vorjahr") { Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.InfectionCard(w, {})
            health.athletedata.app.ui.SleepRegularityCard(r)
            health.athletedata.app.ui.YearAgoCard(YearAgo(4.1, 11.3, 62.0, 262.0, 41.0, 71.0, label = "Schnitt KW 47–51 2025"), 49)
            health.athletedata.app.ui.BackupCard({ "{}" }, { 0 }, 0L, {})
        } }
    }

    @Test fun coaching() {
        val c = CoachingTest
        val rw = health.athletedata.app.ui.RaceWeekUi(c.race, 4, RaceWeek.taper(c.daily(), c.plan(), c.race.date, c.today),
            RaceWeek.carbLoading(c.race.date, 68.0), 412.0, RaceWeek.defaultItems(c.race), setOf("bib", "wetsuit", "watch"),
            start = java.time.LocalTime.of(6, 30), timeline = RaceWeek.timeline(java.time.LocalTime.of(6, 30), c.race, 68.0), weather = "Vorhersage: 17 °C · Musterstadt")
        shot("67_rennwoche") { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.RaceWeekCards(rw, c.race.date.minusDays(1)) } }
        val rd = health.athletedata.app.ui.RaceWeekUi(c.race, 0, rw.taper, emptyList(), null, rw.items, rw.checked,
            start = rw.start, timeline = rw.timeline, weather = rw.weather)
        shot("67b_renntag") { Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.RaceWeekCards(rd, c.race.date, java.time.LocalTime.of(4, 50)) } }
        val start = java.time.ZonedDateTime.of(2027, 6, 26, 8, 0, 0, 0, java.time.ZoneId.systemDefault()).toEpochSecond()
        val act = JSONObject().put("date", "2027-06-26").put("sportType", "Ride").put("elapsedSec", 3 * 3600 + 600).put("startTimeSec", start)
        val log = JSONObject().put("entries", org.json.JSONArray()
            .put(JSONObject().put("date", "2027-06-26").put("description", "3 Gels während der Ausfahrt").put("carbsGrams", 75))
            .put(JSONObject().put("date", "2027-06-26").put("description", "1 Riegel unterwegs").put("carbsGrams", 40).put("waterMl", 1600)))
        val r = Intervals.compare(c.intervalSession(), c.intervalStream(), 250.0, (600 + 4 * 480 + 600).toDouble())!!
        shot("68_einheit_verpflegung_intervalle") { Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.IntervalCard(r); health.athletedata.app.ui.TrainingFuelCard(TrainingFuel.eval(act, log)!!) } }
        val food = JSONObject().put("weekly_summaries", org.json.JSONArray().apply {
            listOf(2900, 2700, 2600, 2400, 2800, 3100, 2750, 2650).forEachIndexed { i, k ->
                put(JSONObject().put("week_start", java.time.LocalDate.parse("2026-10-05").plusWeeks(i.toLong()).toString()).put("days_logged", if (i == 3) 2 else 6)
                    .put("avg_kcal_per_logged_day", k).put("avg_protein_g", 130).put("avg_carbs_g", 310)) } })
        val rows = (0 until 56).map { i -> JSONObject().put("date", java.time.LocalDate.parse("2026-10-05").plusDays(i.toLong()).toString())
            .put("burnKcal", 2950).put("weight", 69.4 - i * 0.02) }
        val trend = Nutrition.trend(food, rows, 8, java.time.LocalDate.parse("2026-11-30"))
        val y = YearAgo(9.2, 11.3, 214.0, 262.0, 58.0, 71.0)
        shot("69_trend_vorjahr_bericht") { Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.NutritionTrendCard(trend, 68.3); health.athletedata.app.ui.YearAgoCard(y, 48)
            health.athletedata.app.ui.MonthReportRow("November 2026", false) {} } }
    }

    @Test fun trends() = shot("46_trends") {
        val rows = org.json.JSONArray()
        val start = java.time.LocalDate.now().minusDays(200)
        for (i in 0 until 200) {
            val r = JSONObject().put("date", start.plusDays(i.toLong()).toString())
                .put("ctl", 30 + i * 0.2 + 3 * Math.sin(i / 9.0)).put("hrv", 46 + i * 0.02 + 2 * Math.sin(i / 3.0))
                .put("restingHr", 49 - i * 0.015 + Math.sin(i / 4.0)).put("sleepDurationMin", 420 + 25 * Math.sin(i / 5.0))
            rows.put(r)
        }
        health.athletedata.app.ui.TrendsContent(JSONObject().put("rows", rows), 6, {})
    }

    @Test fun widgetOrbs() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val b = android.graphics.Bitmap.createBitmap(420, 200, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); c.drawColor(0xFF121418.toInt())
        c.drawBitmap(health.athletedata.app.widget.OrbBitmap.render(ctx, 0.63f, 0xFF1ED67A.toInt(), 170, "63", "%"), 15f, 15f, null)
        c.drawBitmap(health.athletedata.app.widget.OrbBitmap.render(ctx, 0.85f, 0xFF8E7DFF.toInt(), 130, "85", "%"), 200f, 35f, null)
        saveBitmap("47_widget_kugeln", b)
    }

    @Test fun allRaces() = shot("85_alle_rennen") {
        val races = listOf(
            Race("Stadtlauf Halbmarathon", java.time.LocalDate.of(2027, 4, 11), "B", null),
            Race("Langdistanz Musterstadt", java.time.LocalDate.of(2027, 7, 4), "A", null),
            Race("Radmarathon Musterberg", java.time.LocalDate.of(2027, 8, 22), "C", null),
            Race("Herbstmarathon", java.time.LocalDate.of(2027, 10, 3), "B", null),
        )
        val dists = races.associateWith { RaceDistances.detect(it.name, it.notes) }
        androidx.compose.foundation.layout.Column(Modifier.padding(vertical = 16.dp)) {
            health.athletedata.app.ui.AllRacesCard(races, java.time.LocalDate.of(2026, 12, 3), dists)
            health.athletedata.app.ui.DarkCard { health.athletedata.app.ui.DistancePicker(Distances(0.0, 0.0, 21.1)) {} }
        }
    }

    @Test fun refreshBar() = shot("84_neu_laden_leiste") {
        health.athletedata.app.ui.PullRefresh(true, {}) {
            TodayContent(TodayData(json("readiness.json"), json("pmc.json"), null, emptyList()))
        }
    }

    @Test fun morningRound() {
        val today = java.time.LocalDate.now()
        val r = json("readiness.json").put("as_of", today.minusDays(1).toString())
        shot("80_heute_nacht_fehlt") { TodayContent(TodayData(r, json("pmc.json"), null, emptyList()), today = today, hour = 8) }
        val none = JSONObject().put("status", "not_computed").put("date", today.toString())
            .put("message", "Recovery score has not been computed yet, and it will NOT compute from waiting - see withheld_resting_hr.")
            .put("withheld_resting_hr", "Garmin DID report a resting HR")
        val oldNight = json("sleep.json").getJSONArray("nights").getJSONObject(0).put("date", today.minusDays(1).toString())
        shot("80b_heute_keine_nacht") { TodayContent(TodayData(none, json("pmc.json"), oldNight, emptyList()), today = today, hour = 19) }
        val prov = json("readiness.json").put("as_of", today.toString()).put("adjusted_zones", JSONObject().put("signal_status", "unscored"))
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0).put("date", today.toString())
        shot("81_heute_vorlaeufig") { TodayContent(TodayData(prov, json("pmc.json"), sleep, emptyList()), today = today) }
        val d = java.time.LocalDate.parse("2026-06-10")
        val plan = JSONObject("""{"sessions":[{"date":"2026-06-10","sport":"Ride","title":"Grundlage","targetDurationMin":75,"status":"planned"}]}""")
        val day = Nutrition.build(NutritionTest.log(), NutritionTest.noTargets, NutritionTest.daily(), emptyList(), plan, d, zone = NutritionTest.zone)!!
        val entries = listOf(200, 500, 300, 500).mapIndexed { i, ml -> Hydration.Entry("2026-06-10", 1781078400000L + i * 3_600_000L, ml, Hydration.sizes.first { it.ml == ml }.name) }
        val hyd = health.athletedata.app.ui.HydrationUi(Hydration.goal(75.0, 75.0, 24.0), entries, tip = Hydration.sessionTip(75.0, 24.0))
        shot("82_ernaehrung_geplant_trinken") {
            health.athletedata.app.ui.NutritionContent(0, {}, health.athletedata.app.ui.NutritionUi(day), plan, today = d, hour = 12, hydration = hyd)
        }
        val hardRun = JSONObject("""{"date":"2026-06-10","sport":"Run","title":"Schwelle 5×4 min","targetDurationMin":60,"status":"planned",
            "workoutBlocks":{"blocks":[{"kind":"interval","repeats":5,"work":{"kind":"steady","durationSec":240,"targetRpe":[7,8]},"rest":{"kind":"rest","durationSec":120}}]}}""")
        val race = Race("Stadtlauf Halbmarathon", d.minusDays(1), "A", null)
        val rep = RaceReport.build(race, JSONObject("""{"sessions":[{"date":"2026-06-09","sport":"Run","duration":"1:38:12","distance":"21.1 km"}]}"""), null, 1.5 to 1.75)!!
        shot("83_tauschen_rennen") { Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            health.athletedata.app.ui.SwapCard(hardRun, health.athletedata.app.ui.SwapUi(reason = "Bereitschaft 38 · HRV deutlich unter normal")) {}
            health.athletedata.app.ui.RaceReportCard(rep, RaceReport.advice(rep), "Rennen gestern")
        } }
    }

    @Test fun improvements() {
        val today = java.time.LocalDate.now()
        val sleep = json("sleep.json").getJSONArray("nights").getJSONObject(0)
        val ill = listOf(Notes.Note("1", today.minusDays(1).toString(), Notes.Kind.ILL, null, 2, "Halskratzen"))
        shot("90_heute_befinden_stand") {
            TodayContent(TodayData(json("readiness.json").put("as_of", today.toString()), json("pmc.json"), sleep.put("date", today.toString()), emptyList()), today = today, hour = 8,
                notes = health.athletedata.app.ui.NotesUi(ill), savedAt = System.currentTimeMillis() - 3 * 3600_000L)
        }
        shot("91_wiedereinstieg") {
            val c = Notes.comeback(listOf(Notes.Note("a", today.minusDays(5).toString(), Notes.Kind.ILL, null, 3, ""),
                Notes.Note("b", today.minusDays(3).toString(), Notes.Kind.ILL, null, 2, ""), Notes.Note("c", today.minusDays(1).toString(), Notes.Kind.ILL, null, 0, "")), today)!!
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { health.athletedata.app.ui.ComebackCard(c) }
        }
        shot("92_plan_details") {
            val b = { k: String -> JSONObject().put("kind", k) }
            val s = JSONObject().put("date", today.toString()).put("sport", "Ride").put("title", "Rad – Tempo-Rampen").put("targetDurationMin", 65)
                .put("workoutBlocks", JSONObject().put("blocks", org.json.JSONArray(listOf(
                    b("warmup").put("durationSec", 600).put("targetFtpPct", org.json.JSONArray(listOf(55, 65))),
                    b("ramp").put("label", "Tempo-Rampe im Sitzen").put("durationSec", 900).put("targetFtpPct", org.json.JSONArray(listOf(65, 92))).put("targetCadence", 65),
                    b("rest").put("durationSec", 300).put("targetFtpPct", org.json.JSONArray(listOf(50, 60))),
                    b("cooldown").put("durationSec", 1200).put("targetFtpPct", org.json.JSONArray(listOf(56, 65)))))))
            health.athletedata.app.ui.PlanSessionContent(s, emptySet(), today)
        }
    }

    @Test fun githubUpdate() {
        shot("93_update_github") {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 16.dp)) {
                health.athletedata.app.ui.UpdateBanner(UpdateState.Available(32600, "3.26.0", "Update direkt aus der App",
                    listOf("Neue Versionen von GitHub mit kurzem Changelog", "Laden und installieren nach Bestätigung", "Signatur wird geprüft")), {}, {}, {})
                health.athletedata.app.ui.UpdateBanner(UpdateState.Downloading(62), {}, {}, {})
                health.athletedata.app.ui.UpdateBanner(UpdateState.Install("3.26.0"), {}, {}, {})
            }
        }
    }

    @Test fun supportCard() = shot("94_unterstuetzen") {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp)) { health.athletedata.app.ui.SupportCard(AppInfo.SUPPORT_URL) }
    }

    @Test fun updateDialog() {
        shot("95_update_fenster") {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(24.dp)) {
                health.athletedata.app.ui.UpdateDialogContent(UpdateState.Available(32800, "3.28.0", "Update-Fenster beim Start",
                    listOf("Prüft bei jedem Öffnen, ob es eine neue Version gibt", "Fenster mit kurzem Changelog", "„Jetzt aktualisieren“ auch in den Einstellungen")), {}, {})
            }
        }
    }
}
