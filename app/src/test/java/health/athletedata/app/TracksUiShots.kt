package health.athletedata.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import health.athletedata.app.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.github.takahirom.roborazzi.captureRoboImage

/** Garmin-Export einlesen: Anleitung, Fortschritt, Ergebnis. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1500dp-420dpi")
class TracksUiShots {
    @get:Rule val rule = createComposeRule()

    @Test fun states() {
        rule.setContent { AthleteTheme { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { TracksRow {}; TracksContent(null, 0, null)
            TracksContent(AppViewModel.TrackImport(true, 0.4f, 128), 0, null); TracksContent(AppViewModel.TrackImport(false, result = Tracks.Result(412, 412, 980)), 412, null) } } }
        rule.onRoot().captureRoboImage("build/screenshots/167_export.png")
        rule.onNodeWithText("128 Strecken gefunden").assertExists(); rule.onNodeWithText("412 Strecken ergänzt").assertExists()
    }

    @Test fun deletingAsksOnce() {
        var gone = 0; rule.setContent { AthleteTheme { TracksContent(null, 412, null, onClear = { gone++ }) } }
        rule.onNodeWithText("Gespeicherte Strecken löschen").performClick(); assertEquals(0, gone); rule.onNodeWithText("Wirklich löschen?").performClick(); assertEquals(1, gone)
    }
}
