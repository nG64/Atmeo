package health.athletedata.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import health.athletedata.app.ui.Motion
import health.athletedata.app.ui.NutritionUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Mengen-Fenster einer Mahlzeit: nochmal eintragen, ändern, löschen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class MealSheetTest {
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

    @Before fun setUp() { I18n.lang = "de"; Motion.enabled = false }

    private val meal = Nutrition.Meal(null, "snack", "Apfelkuchen", 180.0, 2.0, 18.0, 8.0, "e1")

    @Test fun nochmalEintragenMitPortion() {
        var logged: Nutrition.Favorite? = null
        var closed = false
        val ui = NutritionUi(null, onLog = { f, _, _, cb -> logged = f; cb(true) })
        rule.setContent { health.athletedata.app.ui.MealSheetContent(meal, ui, onClose = { closed = true }) }
        rule.onNodeWithText("2×").performClick()
        rule.onNodeWithText("Nochmal eintragen · 360 kcal").performScrollTo().performClick()
        assertEquals("2× Apfelkuchen", logged!!.name)
        assertEquals(36.0, logged!!.carbs, 0.01)
        assert(closed)
    }

    @Test fun mengeAendernUndLoeschen() {
        var updated: Pair<String, Nutrition.Favorite>? = null
        var deleted: String? = null
        val ui = NutritionUi(null, onUpdate = { id, f, cb -> updated = id to f; cb(true) }, onDelete = { id, cb -> deleted = id; cb(true) })
        rule.setContent { health.athletedata.app.ui.MealSheetContent(meal, ui) }
        rule.onNodeWithText("½×").performClick()
        rule.onNodeWithText("Diesen Eintrag auf ½× ändern").performScrollTo().performClick()
        assertEquals("e1", updated!!.first)
        assertEquals(90.0, updated!!.second.kcal, 0.01)
        // Löschen braucht zwei Tipps
        rule.onNodeWithText("Eintrag löschen").performScrollTo().performClick()
        assertNull(deleted)
        rule.onNodeWithText("Wirklich löschen? Nochmal tippen").performScrollTo().performClick()
        assertEquals("e1", deleted)
    }
}
