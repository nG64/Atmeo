package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WarningDismissTest {
    private val w = Weather.Warning("Schlaf-Score auffällig", "Text", listOf("2026-01-10"))

    @Test fun sameWarningSameDay_sameKey() =
        assertEquals(Weather.dismissKey(w, "2026-01-10"), Weather.dismissKey(w.copy(text = "anders"), "2026-01-10"))

    @Test fun nextDay_showsAgain() =
        assertNotEquals(Weather.dismissKey(w, "2026-01-10"), Weather.dismissKey(w, "2026-01-11"))

    @Test fun otherWarning_showsAgain() =
        assertNotEquals(Weather.dismissKey(w, "2026-01-10"), Weather.dismissKey(w.copy(title = "HRV auffällig"), "2026-01-10"))
}
