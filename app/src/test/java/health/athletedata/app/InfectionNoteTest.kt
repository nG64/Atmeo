package health.athletedata.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** „Notiz anlegen“ in der Infekt-Karte öffnet das Notiz-Fenster mit Vorschlag; Speichern legt genau eine Notiz an, danach zeigt der Knopf „angelegt“. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xxhdpi")
class InfectionNoteTest {
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule val compose = createEmptyComposeRule()
    @Before fun setup() {
        I18n.lang = "de"
        runCatching { androidx.work.WorkManager.initialize(RuntimeEnvironment.getApplication(), androidx.work.Configuration.Builder().setExecutor { it.run() }.build()) }
        appPrefs(RuntimeEnvironment.getApplication()).edit().clear().putString("lang", "de").putBoolean("onboarded", true).commit()
    }

    @Test fun buttonOpensDialogAndSaves() {
        val today = LocalDate.now()
        val saved = mutableListOf<Pair<Notes.Note, Boolean>>()
        val w = Infection.Warning(today, listOf(Infection.Signal("HRV", "35 ms · −15 unter normal", true)), false)
        org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().use { ctl ->
            ctl.get().let { a -> a.setContent {
                var notes by remember { mutableStateOf(listOf<Notes.Note>()) }
                health.athletedata.app.ui.InfectionWithNote(w, health.athletedata.app.ui.NotesUi(notes, { n, send -> saved += n to send; notes = listOf(n) + notes }), today) { d, save, _ ->
                    // Platzhalter statt Dialog-Fenster (Robolectric wird mit Dialogen nicht „idle“)
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text("Neue Notiz")
                        androidx.compose.material3.Text("Speichern", androidx.compose.ui.Modifier.clickable { save(d.copy(id = "1"), true) })
                    }
                }
            } }
            compose.waitForIdle()
            compose.onNodeWithText("Notiz anlegen").performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Neue Notiz").assertExists()
            compose.onNodeWithText("Speichern").performClick()
            compose.waitForIdle()
            assertEquals(1, saved.size)
            assertEquals(Notes.Kind.ILL, saved[0].first.kind)
            assertTrue(saved[0].first.text.startsWith("Infekt-Anzeichen"))
            assertTrue(saved[0].second)   // an den Coach senden ist voreingestellt
            assertTrue(compose.onAllNodesWithText("Neue Notiz").fetchSemanticsNodes().isEmpty())
            compose.onNodeWithText("✓ Notiz für heute angelegt").assertExists()
        }
    }
}
