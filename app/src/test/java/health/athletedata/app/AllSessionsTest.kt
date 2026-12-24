package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** „Alle Einheiten“: Abschnitte, Einsortieren, Filter, Monate, Demo-Verlauf. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AllSessionsTest {
    @Before fun de() { I18n.lang = "de" }

    private fun s(date: String, sport: String?, name: String, km: Double? = 10.0, min: Double = 60.0) = Progress.Session(date, name, km, min, sport)

    @Test fun liestSportartUndMehrkampf() {
        val json = JSONObject().put("sessions", JSONArray()
            .put(JSONObject().put("date", "2026-12-15").put("sport", "run").put("name", "Lauf").put("distance", "6.08 km").put("duration", "33:38").put("multisport_leg", "Duathlon leg 1 of 2"))
            .put(JSONObject().put("date", "2026-12-13").put("sport", "strength").put("name", "Kraft").put("duration", "25:44")))
        val l = Progress.sessions(json)
        assertEquals("run", l[0].sport)
        assertEquals("Duathlon 1/2", AllSessions.legLabel(l[0].leg))
        assertNull(l[1].km)
        assertEquals(25.73, l[1].minutes!!, 0.01)
        assertNull(AllSessions.legLabel(null))
    }

    @Test fun abschnittSindDreiKalendermonate() {
        assertEquals(LocalDate.parse("2026-10-01") to LocalDate.parse("2026-12-23"), AllSessions.chunk(LocalDate.parse("2026-12-23")))
        assertEquals(LocalDate.parse("2026-07-01") to LocalDate.parse("2026-09-30"), AllSessions.chunk(LocalDate.parse("2026-09-30")))
    }

    @Test fun neuLadenErsetztNurDenZeitraum() {
        val old = listOf(s("2026-12-20", "ride", "Alt heute"), s("2026-09-10", "run", "September"))
        val got = listOf(s("2026-12-22", "ride", "Neu"), s("2026-12-20", "ride", "Alt heute"))
        val m = AllSessions.merge(old, got, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-12-23"))
        assertEquals(listOf("Neu", "Alt heute", "September"), m.map { it.name })
    }

    @Test fun filterUndSucheUndMonate() {
        val l = listOf(s("2026-12-22", "ride", "Schwelle 3 × 10 min"), s("2026-12-20", "walk", "Spaziergang"), s("2026-11-30", "run", "Langer Lauf"), s("2026-11-02", "ride", "Lange Ausfahrt"))
        assertEquals(listOf("ride", "run", "other"), AllSessions.sports(l))
        assertEquals(2, AllSessions.filter(l, "ride", "").size)
        assertEquals(listOf("Spaziergang"), AllSessions.filter(l, "other", "").map { it.name })
        assertEquals(listOf("Langer Lauf", "Lange Ausfahrt"), AllSessions.filter(l, "all", "lang").map { it.name })
        assertEquals(listOf("Langer Lauf"), AllSessions.filter(l, "all", "laufen") { if (it == "run") "Laufen" else it }.map { it.name })
        val months = AllSessions.months(l)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), months.map { it.ym })
        assertEquals(120.0, months[0].minutes, 0.01)
        assertEquals("Dezember 2026", AllSessions.monthLabel(months[0].ym))
    }

    @Test fun demoHatMonateVollerEinheitenUndHoertIrgendwannAuf() {
        val today = LocalDate.parse("2026-12-23")
        val demo = Demo({ File("src/main/assets/demo/$it").readText() }, { today })
        fun chunk(end: LocalDate): List<Progress.Session> {
            val (a, b) = AllSessions.chunk(end)
            return Progress.sessions(JSONObject(demo.respond("analyze_pattern", JSONObject().put("view", "sessions").put("start", a.toString()).put("end", b.toString()))))
        }
        val recent = chunk(today)
        assertTrue("genug Einheiten: ${recent.size}", recent.size > 40)
        assertEquals(setOf("ride", "run", "swim", "strength"), recent.mapNotNull { it.sport }.toSet())
        assertFalse(recent.any { it.date > today.toString() })
        assertTrue(chunk(today.minusYears(3)).isEmpty())
        // Eine Woche (Wochenrückblick) bleibt bei der Datei
        val week = JSONObject(demo.respond("analyze_pattern", JSONObject().put("view", "sessions").put("start", today.minusDays(6).toString()).put("end", today.toString())))
        assertTrue(week.getJSONArray("sessions").length() <= 12)
    }
}
