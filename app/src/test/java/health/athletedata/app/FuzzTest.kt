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
@Config(sdk = [34], qualifiers = "w400dp-h2600dp-xxhdpi")
class FuzzTest {
    /** Wie in ShareDialogShotTest: Test-Fenster auch in der Release-Variante anmelden. */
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
            Share.activity(ctx, card).recycle()
            Share.overlay(ctx, OverlayData.of(card), OverlayStyle.STICKER).recycle()
        } }
        variants("strength_detail.json").forEach { (l, j) -> check(l) { health.athletedata.app.ui.activityShareCard(j) } }
        variants("swim_detail.json").forEach { (l, j) -> check(l) { health.athletedata.app.ui.activityShareCard(j) } }
        variants("routes.json").forEach { (l, j) -> check(l) { Progress.routes(j) } }
        variants("hevy.json").forEach { (l, j) -> check(l) { j.optJSONArray("workouts")?.let { Progress.strength(it) } } }
        variants("swim_sessions.json").forEach { (l, j) -> check(l) { Progress.sessions(j) } }
        variants("history.json").forEach { (l, j) -> check(l) { Season.dayPoints(j.optJSONArray("rows").objects()) } }
        variants("plan120.json").forEach { (l, j) -> check(l) { Season.plannedWeekly(j) } }
        variants("weather.json").forEach { (l, j) -> check(l) { Weather.commute(j, "2026-11-29") } }
        variants("training.json").forEach { (l, j) -> check(l) {
            WeekShareBuilder.build(j, json("recap_sessions.json"), json("sleep.json"), json("pmc.json"),
                java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(200))
                ?.let { Share.overlay(ctx, OverlayData.of(it), OverlayStyle.STACK).recycle() }
        } }
        variants("recap_sessions.json").forEach { (l, j) -> check(l) {
            WeekShareBuilder.build(json("training.json"), j, json("sleep.json"), json("pmc.json"),
                java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(200))
        } }
        assertTrue("Abstürze bei verfälschten Daten:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun screens() {
        rule.mainClock.autoAdvance = false
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
        var error: Throwable? = null
        rule.setContent {
            AthleteTheme { content?.invoke() }
        }
        fun show(label: String, c: @Composable () -> Unit) {
            error = null
            check(label) {
                content = c
                rule.mainClock.advanceTimeBy(500)
            }
        }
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
        variants("training.json").forEach { (l, j) -> show(l) { health.athletedata.app.ui.TrainingContent(j) } }
        listOf("ride_detail.json", "strength_detail.json", "swim_detail.json").forEach { n ->
            variants(n).forEach { (l, j) -> show(l) { health.athletedata.app.ui.ActivityContent(j) } }
        }
        variants("curves.json").forEach { (l, j) -> show(l) { health.athletedata.app.ui.BestsContent(j) } }
        variants("plan_weeks.json").forEach { (l, j) -> show(l) {
            health.athletedata.app.ui.PlanContent(PlanData(j.optJSONArray("sessions").objects(), emptySet()), java.time.LocalDate.of(2026, 11, 28))
        } }
        content = null
        assertTrue("Abstürze bei verfälschten Daten:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
