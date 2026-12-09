package health.athletedata.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureScreenRoboImage
import health.athletedata.app.ui.ActivityShareDialog
import health.athletedata.app.ui.AthleteTheme
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots vom Teilen-Dialog (Dialoge brauchen ein echtes Fenster). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class ShareDialogShotTest {
    @get:Rule val rule = createComposeRule()
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())

    /** Vorschau wird im Hintergrund gezeichnet: kurz echte Zeit lassen und die Compose-Uhr mitziehen. */
    private fun settle() = repeat(30) { rule.mainClock.advanceTimeBy(100); Thread.sleep(50) }

    @Test fun shareDialogOverlay() {
        rule.mainClock.autoAdvance = false   // Ladeanimation läuft endlos – Zeit selbst vorspulen
        rule.setContent { AthleteTheme { ActivityShareDialog(json("ride_detail.json"), RouteShapeTest.loop()) {} } }
        settle()
        captureScreenRoboImage("build/screenshots/97a_teilen_dialog_karte.png")
        rule.onNodeWithText("Leiste").performClick()
        settle()
        captureScreenRoboImage("build/screenshots/97b_teilen_dialog_leiste.png")
        rule.onNodeWithText("Sticker").performClick()
        settle()
        captureScreenRoboImage("build/screenshots/97c_teilen_dialog_sticker.png")
    }
}
