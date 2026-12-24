package health.athletedata.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Die echte App im Demo-Modus: alle Tabs mit Beispieldaten (Bilder in build/demo/). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xxhdpi")
class DemoShots {
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule val compose = createEmptyComposeRule()

    @org.junit.Before fun work() {
        val ctx = RuntimeEnvironment.getApplication()
        runCatching { androidx.work.WorkManager.initialize(ctx, androidx.work.Configuration.Builder().setExecutor { it.run() }.build()) }
    }

    private fun settle() {
        repeat(30) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(100)
            compose.waitForIdle()
        }
    }

    private fun tab(name: String) {
        compose.onAllNodesWithText(name)[0].performClick()
        settle()
    }

    /** Echter Ablauf: Start → „Ohne Konto ausprobieren“ → alle Tabs → Beenden → wieder die Einrichtung. */
    @Test fun demoFlow() {
        val p = appPrefs(RuntimeEnvironment.getApplication())
        p.edit().clear().putString("lang", "de").putInt("tour_v", 99).commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            settle()
            compose.onRoot().captureRoboImage("build/demo/0_start.png")
            compose.onAllNodesWithText("Ohne Konto ausprobieren (Demo)")[0].performClick()
            settle()
            org.junit.Assert.assertTrue(p.getBoolean(Demo.PREF, false))
            // Tour überspringen
            compose.onAllNodesWithText("Überspringen", substring = true).fetchSemanticsNodes().takeIf { it.isNotEmpty() }
                ?.let { compose.onAllNodesWithText("Überspringen", substring = true)[0].performClick(); settle() }
            compose.onRoot().captureRoboImage("build/demo/1_heute.png")
            tab("Plan"); compose.onRoot().captureRoboImage("build/demo/2_plan.png")
            tab("Ernährung"); compose.onRoot().captureRoboImage("build/demo/3_ernaehrung.png")
            tab("Schlaf"); compose.onRoot().captureRoboImage("build/demo/4_schlaf.png")
            tab("Fortschritt"); compose.onRoot().captureRoboImage("build/demo/5_fortschritt.png")
            compose.onAllNodesWithText("Beenden")[0].performClick()
            settle()
            org.junit.Assert.assertFalse(p.getBoolean(Demo.PREF, false))
            org.junit.Assert.assertFalse(p.contains("first_name"))
            compose.onRoot().captureRoboImage("build/demo/6_beendet.png")
            org.junit.Assert.assertTrue(compose.onAllNodesWithText("Ohne Konto ausprobieren (Demo)").fetchSemanticsNodes().isNotEmpty())
        }
    }
}
