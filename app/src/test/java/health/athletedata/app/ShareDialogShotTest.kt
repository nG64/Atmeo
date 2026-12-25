package health.athletedata.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.captureScreenRoboImage
import health.athletedata.app.ui.ActivityShareDialog
import health.athletedata.app.ui.ActivityActions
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
    /** Das Test-Fenster steht nur im Debug-Manifest – für Release-Tests hier selbst anmelden (landet nicht in der App). */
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

    /** Vorschau wird im Hintergrund gezeichnet: kurz echte Zeit lassen und die Compose-Uhr mitziehen. */
    private fun settle() = repeat(30) { rule.mainClock.advanceTimeBy(100); Thread.sleep(50) }

    /** Tipp auch auf Knöpfe außerhalb des Bildes; Scrollen dorthin geht bei angehaltener Uhr nicht. */
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.tap() {
        performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.runOnUiThread { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
    }

    @Test fun shareDialogOverlay() {
        rule.mainClock.autoAdvance = false   // Ladeanimation läuft endlos – Zeit selbst vorspulen
        rule.setContent { AthleteTheme { ActivityShareDialog(json("ride_detail.json"), RouteShapeTest.loop()) {} } }
        settle()
        rule.onNodeWithText("Alle Stile, Foto und Anpassen").tap(); settle()
        captureScreenRoboImage("build/screenshots/97a_teilen_dialog_karte.png")
        rule.onNodeWithText("Stil").tap(); settle()
        rule.onAllNodesWithText("Komplett hell").onFirst().tap()
        settle()
        captureScreenRoboImage("build/screenshots/97b_teilen_dialog_galerie.png")
        rule.onNodeWithText("Format").tap(); settle()
        rule.onNodeWithText("Quadrat").tap()
        settle()
        captureScreenRoboImage("build/screenshots/97c_teilen_dialog_quadrat.png")
    }

    /** Beim ersten Mal fragt das Studio, ob das Straßennetz geladen werden darf; danach nie wieder. */
    @Test fun mapIsOnlyLoadedAfterAsking() {
        val prefs = appPrefs(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        rule.setContent { AthleteTheme { ActivityShareDialog(json("ride_detail.json"), RouteShapeTest.loop()) {} } }
        settle()
        org.junit.Assert.assertFalse(MapTiles.decided(prefs)); org.junit.Assert.assertFalse(MapTiles.enabled(prefs))
        captureScreenRoboImage("build/screenshots/97d_teilen_dialog_frage.png")
        rule.onNodeWithText("Ohne Karte").tap()
        settle()
        rule.onNodeWithText("Straßennetz hinter der Strecke?").assertDoesNotExist()
        org.junit.Assert.assertTrue(MapTiles.decided(prefs)); org.junit.Assert.assertFalse(MapTiles.enabled(prefs))
    }

    @Test fun hideDialog() {
        rule.setContent { AthleteTheme { health.athletedata.app.ui.HideDialog({}, {}) } }
        captureScreenRoboImage("build/screenshots/101_ausblenden_dialog.png")
    }

    /** Kopfzeile der Einheiten-Details (Fortschritt → Sportart): Teilen und Ausblenden müssen da sein, auch bei Rouvy ohne GPS. */
    @Test fun activityActionsRouvy() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val json = JSONObject("""{"status":"ok","activity":{"id":"x","date":"2026-12-09","source":"rouvy","sourceActivityId":"demo-rouvy-1",
            "sportType":"Ride","name":"1 h locker","startLat":null,"distanceMeters":26100.0,"avgPower":142}}""")
        rule.setContent { AthleteTheme { androidx.compose.foundation.layout.Row {
            health.athletedata.app.ui.Caps("Einheiten", androidx.compose.ui.Modifier.weight(1f))
            ActivityActions(AppViewModel(app), Load.Ok(json), null, null) {}
        } } }
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Teilen")).assertExists()
        rule.onNode(androidx.compose.ui.test.hasContentDescription("In atmeo ausblenden")).assertExists()
        captureScreenRoboImage("build/screenshots/103_einheiten_kopf.png")
    }
}
