package health.athletedata.app

import health.athletedata.app.notify.Alarms
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class AlarmsTest {
    private fun at(s: String) = LocalDateTime.parse("2026-06-10T$s")
    private val quiet = Alarms.Context(morning = true, wake = LocalTime.of(5, 45), morningDone = true, morningHour = 6, busyHours = emptySet(), openPlanToday = false)

    @Test fun hourlyBase() {
        assertEquals(at("15:02"), Alarms.next(at("14:10"), quiet))
        assertEquals(LocalDateTime.parse("2026-06-11T05:02"), Alarms.next(at("22:30"), quiet))
        assertEquals(at("05:02"), Alarms.next(at("01:00"), quiet))
    }

    @Test fun morningEveryTenMinutesUntilBriefing() {
        val c = quiet.copy(morningDone = false)
        assertEquals(at("06:01"), Alarms.next(at("05:30"), c))     // erst ab 6 Uhr (Briefing frühestens ab 6)
        assertEquals(at("06:20"), Alarms.next(at("06:12"), c))
        assertEquals(at("09:02"), Alarms.next(at("08:05"), c))     // nach 2 h wieder stündlich
    }

    @Test fun busyHoursAndOpenPlan() {
        val busy = Alarms.busyHours(listOf(18, 18, 7, 12))
        assertEquals(setOf(17, 18), busy)
        assertEquals(at("17:15"), Alarms.next(at("17:03"), quiet.copy(busyHours = busy)))
        assertEquals(at("16:15"), Alarms.next(at("16:05"), quiet.copy(busyHours = busy)))   // Stunde davor schon dichter
        assertEquals(at("11:30"), Alarms.next(at("11:10"), quiet.copy(openPlanToday = true)))
    }
}
