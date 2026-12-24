package health.athletedata.app

import health.athletedata.app.notify.NotifySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuietTest {
    @Test fun quietHoursOverMidnight() {
        val s = NotifySettings(quiet = true, quietFrom = 21, quietTo = 6)
        assertTrue(s.inQuiet(22)); assertTrue(s.inQuiet(5)); assertFalse(s.inQuiet(6)); assertFalse(s.inQuiet(20))
        assertFalse(NotifySettings(quiet = false).inQuiet(23))
        assertTrue(NotifySettings(quiet = true, quietFrom = 12, quietTo = 14).inQuiet(13))
    }

    @Test fun vacation() {
        val today = LocalDate.parse("2026-12-20")
        assertEquals(LocalDate.parse("2027-01-12"), NotifySettings(vacationUntil = "2027-01-12").vacationEnd(today))
        assertEquals(today, NotifySettings(vacationUntil = "2026-12-20").vacationEnd(today))
        assertNull(NotifySettings(vacationUntil = "2026-12-19").vacationEnd(today))
        assertNull(NotifySettings().vacationEnd(today))
    }
}
