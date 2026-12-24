package health.athletedata.app

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import health.athletedata.app.ui.Motion
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Story blättert automatisch weiter und bleibt dabei nicht halb verschoben stehen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class RecapAutoAdvanceTest {
    /** Wie in FuzzTest: Test-Fenster auch in der Release-Variante anmelden. */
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
    private val before = Motion.enabled

    @After fun restore() { Motion.enabled = before }

    @Test fun autoAdvanceSettlesOnNextPage() {
        Motion.enabled = true
        val pages = listOf("111", "222", "333").mapIndexed { i, big ->
            RecapPage("SEITE $i", big, "h", "Text $i", color = 0xFF3D8BFF, key = "k$i")
        }
        rule.mainClock.autoAdvance = false
        rule.setContent { health.athletedata.app.ui.RecapStory(pages) }
        rule.mainClock.advanceTimeBy(7000 + 3000)
        // Seite 2 liegt ganz links an derselben Stelle, an der Seite 1 vorher lag
        val left = rule.onNodeWithText("222").getUnclippedBoundsInRoot().left
        val start = 16.dp
        assert(left >= start && left < start + 40.dp) { "Seite 2 nicht eingerastet: left=$left" }
    }
}
