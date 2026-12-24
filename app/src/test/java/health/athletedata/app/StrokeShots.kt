package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.RouteUi
import health.athletedata.app.ui.StreamUi
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Die gezeichneten Seiten aus 3.48: Strecke, Liste mit Bildern, Tagebuch, Nachtbild, Tagesring (erfundene Daten). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2600dp-xxhdpi")
class StrokeShots {
    // Die leere Test-Activity steckt nur im Debug-Manifest; so laufen die Bilder auch in der Release-Variante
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
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private fun shot(file: String) = rule.onRoot().captureRoboImage("build/screenshots/$file.png")
    private var large = false
    private fun page(content: @Composable () -> Unit) {
        rule.setContent { AthleteTheme {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, if (large) 1.5f else 1f)) {
                Column(Modifier.fillMaxSize().background(Bg)) { content() }
            }
        } }
        rule.waitForIdle()
    }

    @org.junit.Before fun setUp() {
        I18n.lang = "de"; health.athletedata.app.ui.ThemeState.mode = "dark"; health.athletedata.app.ui.ThemeState.dynamic = false
        health.athletedata.app.ui.Motion.enabled = false
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
    }

    private val today: LocalDate = LocalDate.parse("2026-12-23")
    private val demo = Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { today })
    private fun call(name: String, vararg a: Pair<String, Any>) = JSONObject(demo.respond(name, JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }))
    private fun sessions(months: Long) = Progress.sessions(call("analyze_pattern", "view" to "sessions", "start" to today.withDayOfMonth(1).minusMonths(months - 1).toString(), "end" to today.toString()))

    /** So wie die App: Einheit und Verlauf über den Demo-Server holen und das kleine Bild rechnen. */
    private fun mini(s: Progress.Session): MiniArt {
        val day = call("get_activity_detail", "date" to s.date)
        val d = if (day.optJSONObject("activity")?.optString("name") == s.name) day else day.optJSONArray("other_activities_on_date").objects().firstOrNull { it.optString("name") == s.name }
            ?.let { call("get_activity_detail", "source_activity_id" to it.optString("source_activity_id")) } ?: return MiniArt.NONE
        val id = d.getJSONObject("activity").optString("sourceActivityId")
        return MiniArt.of(d, call("get_activity_stream", "source_activity_id" to id, "channels" to "lat,lng,watts,hr,velocity,distance"))
    }

    private fun ride(route: Boolean = true) { page {
        health.athletedata.app.ui.ActivityContent(json("ride_detail.json"), "Schwelle – 3 × 8 min", trace = StreamUi(RideStream.parse(RideStream.demo()), false, 248.0),
            route = RouteUi(if (route) RouteShape.parse(call("get_activity_stream", "source_activity_id" to "demo-ride@2026-11-28@Morgenrunde", "channels" to "lat,lng")) else emptyList(), !route), onCompare = {}, onRate = { _, _ -> })
    } }

    @Test fun rideRoute() {
        ride(); shot("180a_einheit_strecke")
        rule.onNodeWithContentDescription("Höhenprofil", substring = true).performTouchInput { down(Offset(width * 0.3f, height * 0.6f)); repeat(10) { moveBy(Offset(width * 0.031f, 0f)) }; up() }
        rule.waitForIdle(); shot("180b_einheit_strecke_finger")
    }
    @Test fun rideRouteLight() { health.athletedata.app.ui.ThemeState.mode = "light"; ride(); shot("180c_einheit_strecke_hell") }
    @Test fun rideRouteLoading() { ride(false); shot("180d_einheit_strecke_laedt") }
    @Test fun runRoute() {
        val j = json("run_detail.json")
        page { health.athletedata.app.ui.ActivityContent(j, trace = StreamUi(RideStream.parse(RideStream.demoRun()), false, null, listOf(125.0, 145.0, 162.0, 175.0)),
            route = RouteUi(RouteShape.parse(call("get_activity_stream", "source_activity_id" to "demo-run@2026-11-26@Lauf", "channels" to "lat,lng"))), onRate = { _, _ -> }) }
        shot("180e_einheit_lauf")
    }

    @Test fun sessionList() {
        val list = sessions(3); val minis = list.take(24).associate { MiniArt.key(it) to mini(it) }
        page { health.athletedata.app.ui.AllSessionsContent(AllSessions.State(list, today.withDayOfMonth(1).minusMonths(2)), minis = minis) }
        shot("181a_alle_einheiten_bilder")
        assertTrue(minis.values.count { it.kind == MiniArt.Kind.ROUTE } >= 4)
        assertTrue(minis.values.any { it.kind == MiniArt.Kind.DIAL } && minis.values.any { it.kind == MiniArt.Kind.SETS })
    }

    private fun diary(day: String? = null) {
        val list = sessions(12)
        page { health.athletedata.app.ui.DiaryContent(AllSessions.State(list, today.withDayOfMonth(1).minusMonths(11)), today, minis = list.filter { it.date == day }.associate { MiniArt.key(it) to mini(it) }, startDay = day) }
    }
    @Test fun diaryMonths() { diary(); shot("182a_tagebuch") }
    @Test fun diaryDay() { diary(sessions(3).first { it.date < "2026-12-20" }.date); shot("182b_tagebuch_tag") }
    @Test fun diaryLight() { health.athletedata.app.ui.ThemeState.mode = "light"; diary(); shot("182c_tagebuch_hell") }

    // ---------- Schlaf und Tagesring ----------

    private val nightRec get() = call("garmin_get_sleep", "start_date" to today.toString()).getJSONArray("records").getJSONObject(0)
    private fun nights(n: Int) = call("get_sleep", "days" to n)
    private fun sleep(timeline: Load<JSONObject>?) = page { health.athletedata.app.ui.SleepContent(nights(14), 470.0, SleepRegularity.analyze(nights(14)), timeline) }

    @Test fun nightPicture() {
        sleep(Load.Ok(nightRec)); shot("183a_nachtbild")
        rule.onNodeWithContentDescription("Schlafverlauf von", substring = true).performTouchInput { down(Offset(width * 0.2f, height * 0.6f)); repeat(8) { moveBy(Offset(width * 0.03f, 0f)) }; up() }
        rule.waitForIdle(); shot("183b_nachtbild_finger")
        rule.onNodeWithContentDescription("Schlafverlauf von", substring = true).assert(androidx.compose.ui.test.hasContentDescription("Uhr", substring = true))
    }
    @Test fun nightWithoutTimeline() { sleep(null); shot("183c_nachtbild_ohne_verlauf") }
    @Test fun nightLight() { health.athletedata.app.ui.ThemeState.mode = "light"; sleep(Load.Ok(nightRec)); shot("183d_nachtbild_hell") }

    private fun ring(hour: Int = 9, minute: Int = 40, night: JSONObject? = nightRec, on: Boolean = true, past: List<health.athletedata.app.ui.PastDay> = emptyList()) {
        val ride = json("ride_detail.json").apply { getJSONObject("activity").put("date", today.toString()).put("startTimeSec", today.atTime(7, 5).atZone(java.time.ZoneId.systemDefault()).toEpochSecond()) }
        val plan = JSONObject().put("sessions", org.json.JSONArray().put(JSONObject().put("date", today.toString()).put("status", "planned").put("sport", "Run").put("title", "Lockerer Dauerlauf").put("targetDurationMin", 50).put("session_id", "p1")))
        val data = TodayData(call("get_readiness_today").put("as_of", today.toString()), call("get_pmc_status"), nights(1).getJSONArray("nights").getJSONObject(0), emptyList(), ride, plan)
        page { health.athletedata.app.ui.TodayContent(data, today = today, hour = hour, minute = minute, greeting = false, ring = on, onRing = {}, night = night, ringDays = past, onCustomize = {}) }
    }
    /** Sechs erfundene Tage vor heute, gestern zuerst. */
    private fun pastDays(): List<health.athletedata.app.ui.PastDay> {
        fun e(h: Int, m: Int, min: Int, sport: String, title: String) = DayRing.Arc(h * 60 + m, min, DayRing.Kind.DONE, sport, title)
        val done = listOf(listOf(e(17, 40, 52, "Run", "Lockerer Dauerlauf")), listOf(e(6, 40, 48, "Swim", "Technik"), e(17, 15, 55, "Strength", "Rumpf")), listOf(e(10, 5, 96, "Run", "Langer Lauf")),
            listOf(e(9, 30, 215, "Ride", "Lange Ausfahrt")), emptyList(), listOf(e(7, 10, 62, "Ride", "Arbeitsweg"), e(17, 30, 58, "Ride", "Arbeitsweg")))
        val n = nights(14).getJSONArray("nights").objects()
        return done.mapIndexed { i, d -> val night = n[i + 1]; health.athletedata.app.ui.PastDay(DayRing.Day(today.minusDays(i + 1L), DayRing.sleep(night), d, asleep = night.optDouble("asleep_min")), night) }
    }
    @Test fun dayRingWeek() {
        ring(past = pastDays()); shot("185a_ring_woche")
        rule.onNodeWithContentDescription("Dein Tag als Ring", substring = true).performTouchInput { swipeRight() }; rule.waitForIdle()
        rule.onNodeWithText("Gestern").assertExists(); shot("185b_ring_gestern")
        rule.onNodeWithContentDescription("Montag, 21. Dezember", substring = true).performClick(); rule.waitForIdle(); rule.onNodeWithText("2 Einheiten").assertExists(); shot("185c_ring_vorgestern")
        rule.onNodeWithContentDescription("Freitag, 18. Dezember", substring = true).performClick(); rule.waitForIdle(); rule.onNodeWithText("Ruhetag").assertExists(); shot("185d_ring_ruhetag")
    }
    /** Einzelbilder zum Zurückblättern, nur mit ATMEO_FRAMES. */
    @Test fun dayRingSwipeFilm() {
        val out = System.getenv("ATMEO_FRAMES") ?: return
        health.athletedata.app.ui.Motion.enabled = true; rule.mainClock.autoAdvance = false
        try {
            val night = nights(1).getJSONArray("nights").getJSONObject(0)
            val d = health.athletedata.app.ui.DayRingData(DayRing.sleep(night), listOf(DayRing.Arc(425, 72, DayRing.Kind.DONE, "Ride", "Morgenrunde")), listOf(DayRing.Open("Lockerer Dauerlauf", "Run", 50, 17 * 60)), 580, NightCurve.parse(nightRec, 160), today)
            val past = pastDays(); val r = call("get_readiness_today"); val p = call("get_pmc_status")
            page { Box(Modifier.testTag("ring").background(Bg).fillMaxWidth().height(578.dp).padding(horizontal = 16.dp, vertical = 14.dp)) { health.athletedata.app.ui.DayRingCard(r, p, night, d, true, false, {}, {}, past) } }
            var f = 0
            fun run(n: Int) = repeat(n) { rule.onNodeWithTag("ring").captureRoboImage("$out/ringwoche/f%03d.png".format(f++)); rule.mainClock.advanceTimeBy(32) }
            // Finger nach rechts ziehen und loslassen, jedes Bild ein Stück weiter
            fun drag() { rule.onNodeWithTag("ring").performTouchInput { down(Offset(width * 0.25f, height * 0.4f)) }
                repeat(9) { rule.onNodeWithTag("ring").performTouchInput { moveBy(Offset(width * 0.075f, 0f)) }; run(1) }; rule.onNodeWithTag("ring").performTouchInput { up() } }
            run(80); drag(); run(38); drag(); run(38)
            label("Samstag, 19. Dezember").performClick(); run(44); label("Heute, ").performClick(); run(44)
        } finally { health.athletedata.app.ui.Motion.enabled = false; rule.mainClock.autoAdvance = true }
    }
    @Test fun dayRingWeekLight() { health.athletedata.app.ui.ThemeState.mode = "light"; ring(past = pastDays()); shot("185e_ring_woche_hell") }
    @Test fun dayRing() {
        ring(); shot("184a_tagesring")
        // Unter dem Ring steht keine zweite Liste; die Uhrzeit des Vorschlags steht bei der geplanten Einheit
        rule.onNodeWithText("Ziel 50 min · Vorschlag", substring = true).assertExists()
        rule.onNodeWithText("Lockerer Dauerlauf · 50 min", substring = true).assertDoesNotExist()
    }
    @Test fun dayRingEvening() { ring(18, 20, night = null); shot("184b_tagesring_abend") }
    @Test fun dayRingLight() { health.athletedata.app.ui.ThemeState.mode = "light"; ring(); shot("184c_tagesring_hell") }
    private fun label(text: String) = rule.onNodeWithContentDescription(text, substring = true)
    @Test fun dayRingTap() {
        ring()
        label("Schlaf 22:").performClick(); rule.waitForIdle(); rule.onNodeWithText("Lange Striche", substring = true).assertExists(); shot("184f_tagesring_schlaf")
        // ein anderer Bogen löst den ersten ab, ein zweiter Tipp führt zurück zur Bereitschaft
        label("Vorschlag 17:00: Lockerer Dauerlauf").performClick(); rule.waitForIdle(); rule.onAllNodesWithText("Vorschlag").assertCountEquals(1); shot("184g_tagesring_vorschlag")
        label("Vorschlag 17:00: Lockerer Dauerlauf").performClick(); rule.waitForIdle(); rule.onAllNodesWithText("Vorschlag").assertCountEquals(0)
        // auch der Bogen selbst reagiert: Radfahrt ab 7:05, also rechts unten
        rule.onNodeWithContentDescription("Dein Tag als Ring", substring = true).performTouchInput { click(center + Offset(kotlin.math.cos(0.43f), kotlin.math.sin(0.43f)) * (width / 2f * 0.68f)) }
        rule.waitForIdle(); rule.onNodeWithText("7:05 – ", substring = true).assertExists(); shot("184h_tagesring_rad")
    }
    /** Voller Tag auf einem schmalen Handy mit großer Schrift, auf Englisch: Die Schilder dürfen sich nicht überdecken. */
    @Test fun dayRingCrowded() {
        fun done(h: Int, m: Int, min: Int, sport: String, title: String) = DayRing.Arc(h * 60 + m, min, DayRing.Kind.DONE, sport, title)
        val d = health.athletedata.app.ui.DayRingData(DayRing.Arc(23 * 60 + 40, 400, DayRing.Kind.SLEEP), listOf(done(6, 45, 40, "Swim", "Technique"), done(7, 40, 70, "Ride", "Commute"), done(12, 5, 1, "Strength", "Core")),
            listOf(DayRing.Open("Easy run", "Run", 45, 17 * 60, "a"), DayRing.Open("Stretching", "Yoga", 20, 18 * 60 + 30, "b")), 16 * 60 + 40)
        try {
            I18n.lang = "en"
            large = true; page { Box(Modifier.testTag("ring").background(Bg).width(360.dp).padding(16.dp)) { health.athletedata.app.ui.DayRingCard(call("get_readiness_today"), call("get_pmc_status"), null, d, true, true, {}, {}) } }
            rule.onNodeWithTag("ring").captureRoboImage("build/screenshots/184j_tagesring_voll.png")
            val box = listOf("Sleep 23:40", "Done 6:45", "Done 7:40", "Done 12:05", "Suggested 17:00", "Suggested 18:30").map { label(it).fetchSemanticsNode().boundsInRoot }
            box.forEachIndexed { i, x -> box.drop(i + 1).forEach { y -> val o = x.intersect(y); assertTrue("Schilder überdecken sich: $x $y", o.width < x.width * 0.25f || o.height < x.height * 0.25f) } }
        } finally { I18n.lang = "de"; large = false }
    }
    /** Der Aufbau mit echter Uhr: erst leer, dann Nacht, Training und Vorschlag. Mit ATMEO_FRAMES entstehen die Einzelbilder für ein Video. */
    @Test fun dayRingMotion() {
        health.athletedata.app.ui.Motion.enabled = true; rule.mainClock.autoAdvance = false
        try {
            val all = System.getenv("ATMEO_FRAMES"); val r = call("get_readiness_today"); val night = nights(1).getJSONArray("nights").getJSONObject(0)
            if (all == null) ring() else {
                val d = health.athletedata.app.ui.DayRingData(DayRing.sleep(night), listOf(DayRing.Arc(425, 72, DayRing.Kind.DONE, "Ride", "Morgenrunde")), listOf(DayRing.Open("Lockerer Dauerlauf", "Run", 50, 17 * 60)), 580, NightCurve.parse(nightRec, 160), today)
                page { Box(Modifier.testTag("ring").background(Bg).padding(16.dp)) { health.athletedata.app.ui.DayRingCard(r, call("get_pmc_status"), night, d, true, false, {}, {}) } }
            }
            rule.mainClock.advanceTimeByFrame(); rule.onAllNodesWithText("84").assertCountEquals(0)
            if (all == null) { rule.mainClock.advanceTimeBy(900); shot("184i_tagesring_aufbau"); rule.mainClock.advanceTimeBy(1600) }
            else repeat(230) { i ->
                if (i == 105) label("Schlaf 22:").performClick(); if (i == 150) label("Vorschlag 17:00").performClick(); if (i == 195) label("Vorschlag 17:00").performClick()
                rule.onNodeWithTag("ring").captureRoboImage("$all/f%03d.png".format(i)); rule.mainClock.advanceTimeBy(32)
            }
            rule.onNodeWithText("84").assertExists()
        } finally { health.athletedata.app.ui.Motion.enabled = false; rule.mainClock.autoAdvance = true }
    }
    @Test fun dayRingOff() { ring(on = false); shot("184d_kugeln_umschalter"); rule.onNodeWithContentDescription("Zum Tagesring wechseln").performClick() }
    @Test fun dayRingSwitch() { page { health.athletedata.app.ui.TodayLayoutScreen(TodayLayout.DEFAULT, {}, true, {}) {} }; shot("184e_heute_anpassen") }

    // ---------- Wochenblatt ----------

    /** Erfundene Woche: eine offene Einheit am Montag, Stufen innerhalb einer Zone, Pace-Ziele. */
    private fun week() = page {
        health.athletedata.app.ui.PlanContent(PlanData(json("plan_steps.json").optJSONArray("sessions").objects(), setOf("2026-11-27|Lauf mit Endspurt – 40 min")), LocalDate.of(2026, 11, 26))
    }
    @Test fun planWeek() {
        week(); shot("188a_wochenblatt")
        rule.onNodeWithText("2 von 4 erledigt · 1 ausgelassen · 1 offen").assertExists()
        rule.onNodeWithText("Pendel-Wetter", substring = true, ignoreCase = true).assertDoesNotExist()
        rule.onNodeWithText("Nächste Woche").assertExists(); rule.onNodeWithText("Übernächste Woche").assertExists()
    }
    @Test fun planWeekLight() { health.athletedata.app.ui.ThemeState.mode = "light"; week(); shot("188b_wochenblatt_hell") }
    @Test fun planWeekLarge() { large = true; week(); shot("188c_gross_wochenblatt") }
    @Test fun planWeekEnglish() = en { week(); shot("188d_en_wochenblatt") }
    @Config(sdk = [34], qualifiers = "w1280dp-h1400dp-land-xhdpi") @Test fun planWeekTablet() { week(); shot("188e_tablet_wochenblatt") }

    /** Pendel-Wetter steht auf „Heute“, nicht im Plan; nach dem Tag und im Urlaub verschwindet es. */
    private fun commute(date: LocalDate = today.plusDays(1), vacation: LocalDate? = null) {
        val w = Weather.commute(json("weather.json"), "2026-11-29")!!.let { c -> c.copy(date = date.toString(), sunrise = "07:58", sunset = "16:21",
            windows = listOf(c.windows[0].copy(tempMin = 8.2, tempMax = 9.1, feelsMin = 6.0), c.windows[1].copy(tempMin = 9.6, tempMax = 10.3, feelsMin = 7.0))) }
        val data = TodayData(call("get_readiness_today").put("as_of", today.toString()), call("get_pmc_status"), nights(1).getJSONArray("nights").getJSONObject(0), emptyList(), null, json("plan_steps.json"))
        page { health.athletedata.app.ui.TodayContent(data, today = today, hour = 18, greeting = false, commute = w, vacationUntil = vacation, onCustomize = {}) }
    }
    private val commuteTitle get() = rule.onNodeWithText("Pendel-Wetter · Morgen", substring = true, ignoreCase = true)
    @Test fun commuteToday() { commute(); shot("189a_heute_pendelwetter"); commuteTitle.assertExists(); rule.onNodeWithText("10 °C").assertExists() }
    @Test fun commuteHiddenOnHoliday() { commute(vacation = today.plusDays(5)); commuteTitle.assertDoesNotExist() }
    @Test fun commuteOutdated() { commute(today.minusDays(1)); rule.onNodeWithText("Pendel-Wetter", substring = true, ignoreCase = true).assertDoesNotExist() }
    @Test fun commuteLarge() { large = true; commute(); shot("189b_gross_pendelwetter") }
    @Test fun commuteEnglish() = en { commute(); shot("189c_en_pendelwetter") }

    // ---------- Englisch, große Schrift, Tablet ----------

    private fun en(block: () -> Unit) { I18n.lang = "en"; try { block() } finally { I18n.lang = "de" } }
    @Test fun ringEnglish() = en { ring(); shot("185a_en_ring") }
    @Test fun nightEnglish() = en { sleep(Load.Ok(nightRec)); shot("185b_en_schlaf") }
    @Test fun diaryEnglish() = en { diary(); shot("185c_en_tagebuch") }
    @Test fun rideEnglish() = en { ride(); shot("185d_en_strecke") }

    @Test fun ringLarge() { large = true; ring(); shot("186a_gross_ring") }
    @Test fun nightLarge() { large = true; sleep(Load.Ok(nightRec)); shot("186b_gross_schlaf") }
    @Test fun diaryLarge() { large = true; diary(sessions(3).first { it.date < "2026-12-20" }.date); shot("186c_gross_tagebuch") }
    @Test fun rideLarge() { large = true; ride(); shot("186d_gross_strecke") }
    @Test fun listLarge() { large = true; page { health.athletedata.app.ui.AllSessionsContent(AllSessions.State(sessions(1), today)) }; shot("186e_gross_liste") }
    @Test fun planLarge() { large = true; page { health.athletedata.app.ui.PlanContent(PlanData(json("plan_weeks.json").optJSONArray("sessions").objects(), emptySet()), LocalDate.of(2026, 11, 28)) }; shot("186f_gross_plan") }

    @Config(sdk = [34], qualifiers = "w1280dp-h1400dp-land-xhdpi") @Test fun ringTablet() { ring(); shot("187a_tablet_ring") }
    @Config(sdk = [34], qualifiers = "w1280dp-h1400dp-land-xhdpi") @Test fun nightTablet() { sleep(Load.Ok(nightRec)); shot("187b_tablet_schlaf") }
    @Config(sdk = [34], qualifiers = "w1280dp-h1400dp-land-xhdpi") @Test fun diaryTablet() { diary(); shot("187c_tablet_tagebuch") }
    @Config(sdk = [34], qualifiers = "w1280dp-h1400dp-land-xhdpi") @Test fun rideTablet() { ride(); shot("187d_tablet_strecke") }
}
