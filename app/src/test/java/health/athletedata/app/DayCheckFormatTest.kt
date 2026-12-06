package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
/** google_calendar_get_events liefert seit Dezember 2026 eine kompakte Textform – die App darf daran nicht abstürzen. */
class DayCheckFormatTest {
    @org.junit.Before fun de() { I18n.lang = "de" }
    private val zone = ZoneId.of("Europe/Berlin")
    private val compact = JSONObject("""{"timeZone":"Europe/Berlin","calendars":["Mein Kalender; calendarId:alex@example.com"],
        "flags":["planMirror=true selfIsOrganizer=true timezone=Europe/Berlin","selfIsOrganizer=true"],
        "items":["2026-12-07 08:00+01:00-08:10+01:00 Mobilität – Waden und Hüfte (10 min) calendar[0] id:a035 flags[0]",
                 "2026-12-07 08:10+01:00-08:45+01:00 Langer Grundlagenlauf – 35 min (35 min) calendar[0] id:9ac2 flags[0]",
                 "2026-12-07 12:30+01:00-13:00+01:00 Zahnarzt (30 min) calendar[0] id:zz flags[1]",
                 "2026-12-07 Geburtstag calendar[0] id:gb",
                 "2026-12-07 22:00+01:00-2026-12-08 01:00+01:00 Nachtschicht calendar[0] id:ns",
                 42, null]}""")

    @Test fun readsCompactLines() {
        val ev = DayCheck.events(compact, LocalDate.parse("2026-12-07"), zone)
        assertEquals(listOf("Mobilität – Waden und Hüfte", "Langer Grundlagenlauf – 35 min", "Zahnarzt", "Nachtschicht"), ev.map { it.title })
        assertEquals(listOf(true, true, false, false), ev.map { it.plan })
        assertEquals(LocalTime.of(8, 10), ev[1].start)
        assertEquals(LocalTime.of(8, 45), ev[1].end)
        assertEquals(LocalTime.of(23, 59), ev[3].end)
        assertTrue(DayCheck.events(compact, LocalDate.parse("2026-12-06"), zone).isEmpty())
    }

    @Test fun stillReadsObjects() {
        val obj = JSONObject("""{"items":[{"summary":"Meeting","start":{"dateTime":"2026-12-07T09:00:00+01:00"},"end":{"dateTime":"2026-12-07T10:00:00+01:00"}},
            {"summary":"Abgesagt","status":"cancelled","start":{"dateTime":"2026-12-07T11:00:00+01:00"},"end":{"dateTime":"2026-12-07T12:00:00+01:00"}},"kaputt"]}""")
        assertEquals(listOf("Meeting"), DayCheck.events(obj, LocalDate.parse("2026-12-07"), zone).map { it.title })
    }
}
