package health.athletedata.app

import health.athletedata.app.ui.Info
import health.athletedata.app.ui.InfoEn
import org.junit.Assert.assertTrue
import org.junit.Test

/** Jeder Info-Text braucht eine englische Fassung, sonst sehen englische Nutzer Deutsch. */
class I18nCoverageTest {
    @Test fun everyInfoHasEnglish() {
        val missing = Info.entries.filter { it !in InfoEn.map.keys }
        assertTrue("Ohne Englisch: $missing", missing.isEmpty())
    }
}
