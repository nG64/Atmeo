package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Regeln des Update-Hinweises. */
class UpdatesTest {
    private val today = LocalDate.of(2026, 12, 3)

    @Test fun checksAtMostOncePerDay() {
        assertTrue(UpdatePolicy.shouldCheck(null, today, manual = false))
        assertTrue(UpdatePolicy.shouldCheck("2026-12-02", today, manual = false))
        assertFalse(UpdatePolicy.shouldCheck("2026-12-03", today, manual = false))
        assertTrue(UpdatePolicy.shouldCheck("2026-12-03", today, manual = true))
    }

    @Test fun laterHidesThisVersionForThreeDays() {
        val until = today.plusDays(UpdatePolicy.SNOOZE_DAYS).toString()
        assertTrue(UpdatePolicy.snoozed(65, 65, until, today))
        assertTrue(UpdatePolicy.snoozed(65, 65, until, today.plusDays(2)))
        assertFalse(UpdatePolicy.snoozed(65, 65, until, today.plusDays(3)))
        // Eine neuere Version erscheint sofort wieder
        assertFalse(UpdatePolicy.snoozed(66, 65, until, today))
        assertFalse(UpdatePolicy.snoozed(65, -1, null, today))
    }

    @Test fun percent() {
        assertEquals(62, UpdatePolicy.percent(62, 100))
        assertEquals(0, UpdatePolicy.percent(5, 0))
        assertEquals(100, UpdatePolicy.percent(120, 100))
    }
}
