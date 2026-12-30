package health.athletedata.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import health.athletedata.app.ui.AthleteTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/**
 * Robustheit: echte Beispielantworten werden absichtlich verfälscht (falsche Typen, null, fehlende Felder,
 * leere Listen, Unsinn statt Datum) und damit Parser und Bildschirme aufgebaut. Nichts davon darf abstürzen.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h2600dp-xxhdpi")
class FuzzTest {
    /** Wie in ShareDialogShotTest: Test-Fenster auch in der Release-Variante anmelden. */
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

    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private fun json(name: String) = JSONObject(res(name))

    enum class Kind { TYPES, NULLS, DROP, EMPTY, DATES, NUMBERS }

    companion object {
        /** Verfälscht etwa [p] der Werte im ganzen Baum. */
        fun mutate(v: Any?, kind: Kind, rnd: Random, p: Double = 0.35): Any? = when (v) {
            is JSONObject -> JSONObject().also { o ->
                v.keys().asSequence().toList().forEach { k ->
                    if (kind == Kind.DROP && rnd.nextDouble() < p) return@forEach
                    o.put(k, mutate(v.opt(k), kind, rnd, p))
                }
            }
            is JSONArray -> if (kind == Kind.EMPTY && rnd.nextDouble() < p) JSONArray()
                else JSONArray().also { a -> for (i in 0 until v.length()) a.put(mutate(v.opt(i), kind, rnd, p)) }
            else -> if (rnd.nextDouble() >= p) v else when (kind) {
                Kind.TYPES -> when (v) { is Number -> "x${v}"; is String -> 42; is Boolean -> "ja"; else -> v }
                Kind.NULLS -> JSONObject.NULL
                Kind.DATES -> if (v is String && Regex("\\d{4}-\\d{2}-\\d{2}").containsMatchIn(v)) "2026-13-45" else v
                Kind.NUMBERS -> when (v) { is Number -> listOf(0, -1, 1e12, -1e12, 0.0000001).random(rnd); else -> v }
                else -> v
            }
        }
    }

    private val failures = mutableListOf<String>()

    private fun check(label: String, block: () -> Unit) {
        try { block() } catch (t: Throwable) {
            val at = t.stackTrace.firstOrNull { it.className.startsWith("health.athletedata") }
            failures += "$label: ${t::class.simpleName}: ${t.message?.take(120)} @ ${at?.fileName}:${at?.lineNumber}"
        }
    }

    private fun variants(name: String): List<Pair<String, JSONObject>> = Kind.entries.flatMap { k ->
        (1..2).map { s -> "$name/$k#$s" to (mutate(json(name), k, Random(name.hashCode() * 31 + k.ordinal * 7 + s)) as JSONObject) }
    }

    @Test fun parsers() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        variants("ride_detail.json").forEach { (l, j) -> check(l) {
            val card = health.athletedata.app.ui.activityShareCard(j)
            ShareReport.activity(ctx, card.copy(reps = LapReps.find(j)), dark = true, height = 1350).recycle(); SharePoster.activity(ctx, card, height = 1080).recycle(); SharePoster.full(ctx, card.copy(reps = LapReps.find(j))).recycle()
            Share.overlay(ctx, OverlayData.of(card), OverlayStyle.STICKER).recycle()
        } }
        variants("strength_detail.json").forEach { (l, j) -> check(l) { health.athletedata.app.ui.activityShareCard(j).let { ShareReport.activity(ctx, it, height = 1080).recycle(); SharePoster.activity(ctx, it, height = 1080).recycle(); SharePoster.full(ctx, it).recycle() } } }
        variants("swim_detail.json").forEach { (l, j) -> check(l) { health.athletedata.app.ui.activityShareCard(j).let { ShareReport.activity(ctx, it).recycle(); SharePoster.activity(ctx, it, height = 1080).recycle(); SharePoster.full(ctx, it).recycle() } } }
        variants("routes.json").forEach { (l, j) -> check(l) { Progress.routes(j) } }
        variants("hevy.json").forEach { (l, j) -> check(l) { j.optJSONArray("workouts")?.let { Progress.strength(it) } } }
        variants("swim_sessions.json").forEach { (l, j) -> check(l) { Progress.sessions(j) } }
        variants("history.json").forEach { (l, j) -> check(l) { Season.dayPoints(j.optJSONArray("rows").objects()) } }
        variants("plan120.json").forEach { (l, j) -> check(l) { Season.plannedWeekly(j) } }
        variants("weather.json").forEach { (l, j) -> check(l) { Weather.commute(j, "2026-11-29") } }
        variants("training.json").forEach { (l, j) -> check(l) {
            WeekShareBuilder.build(j, json("recap_sessions.json"), json("sleep.json"), json("pmc.json"),
                java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(200))
                ?.let { Share.overlay(ctx, OverlayData.of(it), OverlayStyle.STACK).recycle(); ShareReport.week(ctx, it).recycle(); SharePoster.week(ctx, it, height = 1080).recycle() }
        } }
        variants("recap_sessions.json").forEach { (l, j) -> check(l) {
            WeekShareBuilder.build(json("training.json"), j, json("sleep.json"), json("pmc.json"),
                java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(200))
        } }
        assertTrue("Abstürze bei verfälschten Daten:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private fun interface Show { operator fun invoke(label: String, c: @Composable () -> Unit) }
    /** Bühne für Seiten: aufbauen und wirklich zeichnen, denn Fehler in den Zeichenflächen fallen sonst nicht auf. Dazu die Zahl der gezeichneten Seiten. */
    private fun stage(): Pair<Show, () -> Int> {
        rule.mainClock.autoAdvance = false
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
        var view: android.view.View? = null; var drawn = 0
        rule.setContent { view = androidx.compose.ui.platform.LocalView.current; AthleteTheme { content?.invoke() } }
        val bmp = android.graphics.Bitmap.createBitmap(400, 2600, android.graphics.Bitmap.Config.ARGB_8888); val canvas = android.graphics.Canvas(bmp).apply { scale(1 / 3f, 1 / 3f) }
        return Show { label, c -> check(label) {
            var built = false
            rule.runOnUiThread { content = { built = true; c() }; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
            rule.mainClock.advanceTimeBy(300)
            bmp.eraseColor(0); rule.runOnUiThread { view!!.draw(canvas) }
            if (built && (0 until 2600 step 7).any { y -> (0 until 400 step 5).any { x -> bmp.getPixel(x, y) != 0 } }) drawn++
        } } to { drawn }
    }

    @Test fun screens() {
        val (show, drawn) = stage()
        val today = java.time.LocalDate.now().toString()
        val night = json("sleep.json").optJSONArray("nights")?.optJSONObject(0)
        variants("readiness.json").forEach { (l, j) -> show(l) { health.athletedata.app.ui.TodayContent(TodayData(j, json("pmc.json"), night, emptyList())) } }
        variants("pmc.json").forEach { (l, j) -> show(l) { health.athletedata.app.ui.TodayContent(TodayData(json("readiness.json"), j, night, emptyList())) } }
        variants("sleep.json").forEach { (l, j) -> show(l) {
            health.athletedata.app.ui.TodayContent(TodayData(json("readiness.json"), json("pmc.json"), j.optJSONArray("nights")?.optJSONObject(0), emptyList()))
        } }
        variants("sleep.json").forEach { (l, j) -> show("$l (Schlaf)") { health.athletedata.app.ui.SleepContent(j, 480.0) } }
        listOf("activities.json", "plan.json").forEach { n ->
            Kind.entries.forEachIndexed { i, k ->
                val raw = JSONObject(res(n).replace("TODAY", today).replace("TOMORROW", java.time.LocalDate.now().plusDays(1).toString()))
                val j = mutate(raw, k, Random(i + 99)) as JSONObject
                show("$n/$k") {
                    health.athletedata.app.ui.TodayContent(TodayData(json("readiness.json"), json("pmc.json"), night, emptyList(),
                        if (n == "activities.json") j else null, if (n == "plan.json") j else null))
                }
            }
        }
        variants("training.json").forEach { (l, j) -> show(l) { health.athletedata.app.ui.TrainingContent(j, expanded = true) } }
        listOf("ride_detail.json", "strength_detail.json", "swim_detail.json").forEach { n ->
            variants(n).forEach { (l, j) -> show(l) { health.athletedata.app.ui.ActivityContent(j) } }
        }
        variants("curves.json").forEach { (l, j) -> show(l) { health.athletedata.app.ui.BestsContent(j) } }
        fun season(history: JSONObject, plan: JSONObject, race: java.time.LocalDate, target: Double = 105.0) = Season("Langdistanz Musterstadt", "Langdistanz-Triathlon", race, target,
            java.time.LocalDate.now().minusDays(30), 60.3, Season.dayPoints(history.optJSONArray("rows").objects()), Season.plannedWeekly(plan))
        val far = java.time.LocalDate.now().plusDays(190)
        variants("history.json").forEach { (l, j) -> show("$l (Saison)") { health.athletedata.app.ui.SeasonContent(season(j, json("plan120.json"), far)) } }
        variants("plan120.json").forEach { (l, j) -> show("$l (Saison)") { health.athletedata.app.ui.SeasonContent(season(json("history.json"), j, far)) } }
        listOf(-3L, 0L, 1L, 6L, 900L).forEach { n -> show("Saison $n Tage") { health.athletedata.app.ui.SeasonContent(season(json("history.json"), json("plan120.json"), java.time.LocalDate.now().plusDays(n), if (n == 6L) 0.0 else 105.0)) } }
        variants("plan_weeks.json").forEach { (l, j) -> show(l) {
            health.athletedata.app.ui.PlanContent(PlanData(j.optJSONArray("sessions").objects(), emptySet()), java.time.LocalDate.of(2026, 11, 28))
        } }
        assertTrue("Abstürze bei verfälschten Daten:\n" + failures.joinToString("\n"), failures.isEmpty())
        assertTrue("nur ${drawn()} Seiten gezeichnet", drawn() > 80)
    }

    /** Die gezeichneten Seiten: Strecke, kleine Bilder, Tagebuch, Nachtbild und Tagesring. */
    @Test fun drawnScreens() {
        health.athletedata.app.ui.Motion.enabled = false
        val (show, drawn) = stage()
        val day = java.time.LocalDate.parse("2026-11-28")
        val demo = Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { day })
        fun call(name: String, vararg a: Pair<String, Any>) = JSONObject(demo.respond(name, JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }))
        fun each(n: String, j: JSONObject, use: (String, JSONObject) -> Unit) = Kind.entries.forEach { k -> (1..2).forEach { s -> use("$n/$k#$s", mutate(j, k, Random(n.hashCode() + k.ordinal * 7 + s)) as JSONObject) } }
        val night = call("garmin_get_sleep", "start_date" to day.toString()).getJSONArray("records").getJSONObject(0)
        val today = TodayData(json("readiness.json"), json("pmc.json"), json("sleep.json").getJSONArray("nights").getJSONObject(0), emptyList(), json("ride_detail.json"), json("plan_weeks.json"))
        fun ring(d: TodayData, n: JSONObject? = night, c: JSONObject? = json("calendar.json")): @Composable () -> Unit = { health.athletedata.app.ui.TodayContent(d, today = day, hour = 9, ring = true, onRing = {}, night = n, calendar = c) }
        each("Ring Nacht", night) { l, j -> show(l, ring(today, j)); show("$l (Schlaf)") { health.athletedata.app.ui.SleepContent(json("sleep.json"), 480.0, SleepRegularity.analyze(json("sleep.json")), Load.Ok(j)) } }
        each("Ring Schlaf", json("sleep.json")) { l, j -> show(l, ring(today.copy(sleep = j.optJSONArray("nights")?.optJSONObject(0)))); show("$l (Rhythmus)") { SleepRegularity.analyze(j)?.let { health.athletedata.app.ui.SleepRhythm(it) } } }
        each("Ring Einheit", json("ride_detail.json")) { l, j -> show(l, ring(today.copy(activities = j))) }
        each("Ring Plan", json("plan_weeks.json")) { l, j -> show(l, ring(today.copy(plan = j))) }
        each("Ring Kalender", json("calendar.json")) { l, j -> show(l, ring(today, c = j)) }
        val route = call("get_activity_stream", "source_activity_id" to "x-ride", "channels" to "lat,lng,watts,hr,velocity,distance")
        each("Strecke", route) { l, j ->
            show(l) { health.athletedata.app.ui.ActivityContent(json("ride_detail.json"), trace = health.athletedata.app.ui.StreamUi(RideStream.parse(j), false, 248.0), route = health.athletedata.app.ui.RouteUi(RouteShape.parse(j))) }
            check("$l (klein)") { MiniArt.of(json("ride_detail.json"), j).toJson() }
        }
        listOf("ride_detail.json", "run_detail.json", "swim_detail.json", "strength_detail.json").forEach { n -> each(n, json(n)) { l, j ->
            check("$l (klein)") { MiniArt.of(j, route); MiniArt.of(j, null) }
            show("$l (Strecke)") { health.athletedata.app.ui.ActivityContent(j, trace = health.athletedata.app.ui.StreamUi(RideStream.parse(route), false, null), route = health.athletedata.app.ui.RouteUi(RouteShape.parse(route))) }
        } }
        each("Gespeichertes Bild", MiniArt.of(json("ride_detail.json"), route).toJson()) { l, j -> show(l) { health.athletedata.app.ui.MiniPicture(MiniArt.parse(j), "ride") } }
        each("Tagebuch", json("recap_sessions.json")) { l, j -> val list = Progress.sessions(j)
            show(l) { health.athletedata.app.ui.DiaryContent(AllSessions.State(list, day.minusMonths(3)), day, startDay = list.firstOrNull()?.date) }
            show("$l (Liste)") { health.athletedata.app.ui.AllSessionsContent(AllSessions.State(list, day.minusMonths(3))) } }
        assertTrue("Abstürze bei verfälschten Daten:\n" + failures.joinToString("\n"), failures.isEmpty())
        assertTrue("nur ${drawn()} Seiten gezeichnet", drawn() > 150)
    }
}
