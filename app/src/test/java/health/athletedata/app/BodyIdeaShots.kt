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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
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

/** Oft gegessen, Magen-Frage und Körperkarte; alle Daten erfunden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class BodyIdeaShots {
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

    // ---------- Ernährung ----------
    private fun ui(log: JSONObject, freq: List<Frequent.Meal>, onLog: (Nutrition.Favorite, String, Boolean, (Boolean) -> Unit) -> Unit = { _, _, _, _ -> }, onDelete: (String, (Boolean) -> Unit) -> Unit = { _, _ -> }) =
        NutritionUi(Nutrition.build(log, null, null, emptyList(), null, today, weightKg = 75.0, zone = java.time.ZoneOffset.UTC), frequent = freq, onLog = onLog, onDelete = onDelete)
    @Test fun frequent() {
        val freq = Frequent.of(BodyIdeaTest.log(*BodyIdeaTest.food.getJSONArray("entries").let { a -> (0 until a.length()).map { a.getJSONObject(it).apply { if (optInt("calories") in 520..560) put("description", "Haferflocken mit Joghurt") } } }.toTypedArray()), today, 7, listOf(Nutrition.Favorite("Proteinshake", 180.0, 30.0, 6.0, 2.0)), zone = java.time.ZoneOffset.UTC); val logged = mutableListOf<String>(); val gone = mutableListOf<String>(); var now by mutableStateOf(JSONObject())
        show { Column(Modifier.padding(16.dp)) { FrequentCard(ui(now, freq, { f, m, _, cb -> logged += "${f.name}|$m"; now = BodyIdeaTest.log(BodyIdeaTest.meal(today.toString(), 7, f.name, 560, "neu")); cb(true) }, { id, cb -> gone += id; cb(true) }), java.time.LocalTime.of(7, 30)) } }; snap("200a_oft_gegessen")
        rule.onNode(androidx.compose.ui.test.hasContentDescription(t("Haferflocken mit Joghurt eintragen", "Log Haferflocken mit Joghurt"))).performClick(); assertEquals(listOf("Haferflocken mit Joghurt|breakfast"), logged); snap("200b_oft_gegessen_eingetragen")
        rule.onNodeWithText(t("Rückgängig", "Undo")).performClick(); assertEquals(listOf("neu"), gone); assertTrue(rule.onAllNodesWithText(t("Rückgängig", "Undo")).fetchSemanticsNodes().isEmpty())
    }

    // ---------- Magen ----------
    @Test fun gut() {
        var e by mutableStateOf<Gut.Entry?>(null); val old = listOf(Gut.Entry("a", today.minusDays(14), "ride", 180, 60, setOf(Gut.Food.DRINK, Gut.Food.GEL), Gut.Feel.GOOD), Gut.Entry("b", today.minusDays(7), "ride", 200, 80, setOf(Gut.Food.BAR), Gut.Feel.BAD), Gut.Entry("c", today.minusDays(21), "ride", 200, 50, setOf(Gut.Food.DRINK), Gut.Feel.GOOD))
        show { Column(Modifier.padding(16.dp)) { GutCard(GutUi("x", today, "ride", 150, e, 55, Gut.summary(old + listOfNotNull(e), "ride"), { e = it }, { e = null })) } }; snap("201a_magen_frage")
        rule.onNodeWithText(t("Gut", "Good")).performClick(); assertEquals(55, e?.rate); rule.onNodeWithText("Gel").performClick(); rule.onNode(androidx.compose.ui.test.hasContentDescription(t("5 g mehr", "5 g more"))).performClick(); assertEquals(60, e?.rate); assertEquals(setOf(Gut.Food.GEL), e?.foods); snap("201b_magen_antwort")
        rule.onNodeWithText(t("Antwort löschen", "Delete answer")).performClick(); assertEquals(null, e)
    }

    // ---------- Körperkarte ----------
    private fun pain(ago: Long, area: String, sev: Int) = Notes.Note("$ago$area", today.minusDays(ago).toString(), Notes.Kind.PAIN, area, sev, "", side = when (area) { "Knie" -> "L"; "Schulter" -> "R"; else -> "" })
    private val notes = listOf(pain(3, "Wade", 2), pain(5, "Wade", 3), pain(120, "Wade", 0), pain(124, "Wade", 2), pain(126, "Wade", 3), pain(60, "Knie", 0), pain(66, "Knie", 2), pain(40, "Nacken", 1), pain(37, "Nacken", 0), pain(200, "Schulter", 2), pain(196, "Schulter", 0))
    @Config(qualifiers = "w411dp-h1500dp-420dpi")
    @Test fun bodyMap() {
        val runs = (0L..200L step 3).map { val near = it in 5..11 || it in 126..132; Progress.Session(today.minusDays(it).toString(), "Lauf", if (near) 11.0 else 7.0, 50.0, "run") }
        val shoe = Gear.Item("a", Gear.Kind.SHOE, "Alltagsschuh", 250.0, 700, today.minusDays(220))
        show { BodyContent(BodyMap.areas(notes, today), runs, today.minusDays(300), listOf(shoe), today) }; snap("202a_koerperkarte")
        ThemeState.mode = "light"; show { BodyContent(BodyMap.areas(notes, today), runs, today.minusDays(300), emptyList(), today) }; snap("202b_koerperkarte_hell")
    }
    @Test fun bodyEmpty() { show { BodyContent(emptyList(), emptyList(), null, emptyList(), today) }; snap("202c_koerperkarte_leer") }
    @Test fun bodyPicker() {
        var area by mutableStateOf<String?>(null); var side by mutableStateOf(""); show { Column(Modifier.background(CardBg).padding(24.dp)) { BodyPicker(area, side, sevColor(3)) { a, s -> area = a; side = s } } }
        rule.onNode(androidx.compose.ui.test.hasContentDescription(t("Körper von vorn", "Body from the front"))).performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.59f, height * 0.71f)) }; assertEquals("Knie L", "$area $side"); snap("202d_koerper_antippen")
        rule.onNode(androidx.compose.ui.test.hasContentDescription(t("Körper von hinten", "Body from behind"))).performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.42f, height * 0.79f)) }; assertEquals("Wade L", "$area $side")
    }
    @Test fun notesCard() {
        var opened = 0; show { Column(Modifier.padding(16.dp)) { NotesCard(NotesUi(notes) { opened++ }, today) } }; snap("202e_befinden"); rule.onNodeWithText(t("Körperkarte", "Body map"), substring = true).performClick(); assertEquals(1, opened)
    }
}
