package health.athletedata.app

import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPausedLooper

/** Stellt den Hänger nach: Compose hat Änderungen angemeldet, dann leert Robolectric die Warteschlange. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreshComposeTest {
    // Auch dieser Test selbst: Compose wartet schon vor dem ersten Schritt auf Ruhe und hinge sonst am Rest des Tests davor
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Test fun queueRunsAgainAfterLooperReset() {
        val pending = { Snapshot.global { Snapshot.current.hasPendingChanges() } }
        // Verteiler von Compose anmelden, wie es jede Oberfläche beim Start tut
        Class.forName("androidx.compose.ui.platform.GlobalSnapshotManager").let { it.getMethod("ensureStarted").invoke(it.getField("INSTANCE").get(null)) }
        val state = mutableIntStateOf(0); Snapshot.takeMutableSnapshot().dispose()   // erst danach zählen Schreibzugriffe als Änderung
        shadowOf(Looper.getMainLooper()).idle()
        state.intValue = 1; ShadowPausedLooper.resetLoopers()
        state.intValue = 2; shadowOf(Looper.getMainLooper()).idle()
        assertTrue("ohne die Regel bleibt die Änderung liegen", pending())
        FreshCompose().before()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(pending())
    }
}
