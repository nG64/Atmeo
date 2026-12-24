package health.athletedata.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import org.robolectric.RuntimeEnvironment
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Einstellungen: langsames Wischen scrollt sofort, Berührungen gehen nicht an die App dahinter.
 * Eigene SDK-Stufe (alle anderen nutzen 34) = eigene Robolectric-Sandbox: In der gemeinsamen Sandbox hing der Test in der
 * vollen Testreihe zeitweise, weil Compose-Zustand früherer Tests (Frame-Uhr) übrig blieb.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h866dp-xxhdpi")
class SettingsScrollTest {
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule val compose = createEmptyComposeRule()
    @Before fun de() {
        I18n.lang = "de"
        runCatching { androidx.work.WorkManager.initialize(RuntimeEnvironment.getApplication(), androidx.work.Configuration.Builder().setExecutor { it.run() }.build()) }
    }

    @Test fun slowSwipeScrollsAndNothingLeaksBehind() {
        var behind = 0
        // Läuft in der App-Activity (auch im Release-Test ohne Test-Manifest)
        appPrefs(RuntimeEnvironment.getApplication()).edit().clear().putString("lang", "de").putBoolean("onboarded", true).commit()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { a -> a.setContent {
            Box(Modifier.fillMaxSize().clickable { behind++ })
            health.athletedata.app.ui.SettingsDialog("sk_soma_test", health.athletedata.app.notify.NotifySettings(), {}, { _, _ -> }, {})
        } }
        compose.waitForIdle()
        // Die Übersicht ist kurz – die lange Unterseite „Benachrichtigungen“ öffnen
        compose.onNodeWithText("Benachrichtigungen").performClick()
        compose.waitForIdle()
        val top0 = compose.onNodeWithText("Morgen-Briefing").getUnclippedBoundsInRoot().top
        // langsam, wie mit dem Finger: viele kleine Schritte
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.4f, durationMillis = 1200) }
        compose.waitForIdle()
        val top1 = compose.onNodeWithText("Morgen-Briefing").getUnclippedBoundsInRoot().top
        assertTrue("nicht gescrollt: $top0 → $top1", top1 < top0 - 100.dp)
        compose.onRoot().performTouchInput { click(center) }
        compose.waitForIdle()
        assertEquals(0, behind)
        scenario.close()
    }
}
