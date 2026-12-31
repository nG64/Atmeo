package health.athletedata.app

import health.athletedata.app.TodayLayout.Card
import health.athletedata.app.ui.JumpMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Kurzes Heute, angepinnte Werte, Galerie, Sprungmarken, Nachbar-Einheiten: die Rechenregeln. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OverviewIdeaTest {
    @Before fun de() { I18n.lang = "de" }
    @After fun off() { Detail.preview(false) }
    private val today = LocalDate.parse("2026-12-23") // Mittwoch
    private fun s(date: String, sport: String?, name: String, km: Double? = 10.0, min: Double = 60.0) = Progress.Session(date, name, km, min, sport)

    @Test fun kurzesHeuteVerstecktErstAbZweiKarten() {
        val all = listOf(Card.SESSIONS, Card.NUTRITION, Card.NOTES, Card.ZONES)
        assertEquals(listOf(Card.SESSIONS, Card.NUTRITION) to listOf(Card.NOTES, Card.ZONES), TodayLayout.split(all, TodayLayout.topDefault(false)))
        assertEquals(all.take(3) to emptyList<Card>(), TodayLayout.split(all.take(3), TodayLayout.topDefault(false)))
    }

    @Test fun eigeneWahlBleibtAuchWennSieLeerIst() {
        assertEquals(TodayLayout.topDefault(false), TodayLayout.parseTop(null, false))
        assertTrue(Card.ORBS in TodayLayout.parseTop(null, true))
        assertEquals(emptySet<Card>(), TodayLayout.parseTop("", true))
        assertEquals(setOf(Card.NOTES), TodayLayout.parseTop("notes,quatsch", false))
    }

    @Test fun nachbarnEinerEinheit() {
        val l = listOf(s("2026-12-22", "ride", "C"), s("2026-12-21", "run", "B"), s("2026-12-20", "ride", "A"))
        assertEquals("C" to "A", AllSessions.neighbours(l, "2026-12-21", "B").let { it.first?.name to it.second?.name })
        assertEquals(null to "A", AllSessions.neighbours(l, "2026-12-22", "C", "ride").let { it.first?.name to it.second?.name })
        assertEquals(null to null, AllSessions.neighbours(l, "2026-12-01", "fehlt"))
    }

    @Test fun sprungmarkenFolgenDemScrollen() {
        val m = JumpMarks(); m.at["zones"] = 2000f; m.at["charts"] = 600f
        assertEquals(listOf("top", "charts", "zones"), m.order)
        assertEquals("top", m.current(0f, 100f)); assertEquals("charts", m.current(500f, 100f)); assertEquals("zones", m.current(5000f, 100f))
    }

    @Test fun hoechstensVierWerteAngepinnt() {
        assertEquals(Pins.DEFAULT, Pins.parse(null)); assertEquals(emptyList<Pins.Key>(), Pins.parse(""))
        assertEquals(listOf(Pins.Key.FTP, Pins.Key.RIDE), Pins.parse("ftp,quatsch,ride,ftp"))
        assertEquals(Pins.DEFAULT, Pins.toggled(Pins.DEFAULT, Pins.Key.FTP))
        assertEquals(Pins.DEFAULT.drop(1), Pins.toggled(Pins.DEFAULT, Pins.DEFAULT[0]))
    }

    @Test fun wocheGegenDenSchnittDavor() {
        val list = listOf(s("2026-12-22", "ride", "x", 40.0, 90.0), s("2026-12-15", "ride", "y", 80.0, 180.0), s("2026-12-01", "ride", "z", 80.0, 180.0), s("2026-12-21", "run", "l", 8.0, 45.0))
        val h = Pins.of(Pins.Key.HOURS, emptyList(), list, null, today)!!
        assertEquals("2:15", h.text); assertEquals(12, h.line.size); assertEquals(2.25, h.line.last(), 1e-6); assertEquals("sonst Ø 1:30 h", h.sub); assertNull(h.good)
        assertEquals("40,0", Pins.of(Pins.Key.RIDE, emptyList(), list, null, today)!!.text)
        assertEquals("0", Pins.of(Pins.Key.SWIM, emptyList(), list, null, today)!!.text)
    }

    @Test fun koerperwerteGegenDenVormonat() {
        val days = (0L..34L).map { DayPoint(today.minusDays(it), 60.0, 80.0, 70.0, if (today.minusDays(it) >= Season.monday(today)) 48.0 else 52.0, 60.0, if (today.minusDays(it) >= Season.monday(today)) 420.0 else 450.0) }
        val r = Pins.of(Pins.Key.RHR, days, emptyList(), null, today)!!
        assertEquals("48", r.text); assertEquals("▼ 4 zum Vormonat", r.sub); assertEquals(true, r.good)
        val z = Pins.of(Pins.Key.SLEEP, days, emptyList(), null, today)!!
        assertEquals("7:00", z.text); assertEquals("▼ 0:30 zum Vormonat", z.sub); assertEquals(false, z.good)
        assertEquals("wie im Vormonat", Pins.of(Pins.Key.WEIGHT, days, emptyList(), null, today)!!.sub)
        assertNull(Pins.of(Pins.Key.HRV, emptyList(), emptyList(), null, today)); assertNull(Pins.of(Pins.Key.FTP, days, emptyList(), null, today))
        assertNotNull(Pins.of(Pins.Key.FTP, days, emptyList(), 250.0, today))
    }

    @Test fun fitnessHeisstImEinfachenModusAnders() {
        val detailed = Pins.Key.FITNESS.title; Detail.preview(true); val simple = Pins.Key.FITNESS.title
        assertTrue("$detailed / $simple", "CTL" !in simple)
    }

    @Test fun galerieZeigtNurPassendeEinheiten() {
        val list = listOf(s("2026-12-22", "ride", "Runde", 40.0, 90.0), s("2026-12-22", "run", "Koppellauf", 5.0, 28.0), s("2026-12-20", "strength", "Kraft", null, 40.0),
            s("2026-12-10", "ride", "Runde alt", 40.8, 95.0), s("2026-12-05", "swim", "Bahnen", 2.0, 45.0))
        fun names(l: Gallery.Look) = Gallery.sessions(l, list).map { it.name }
        assertEquals(listOf("Runde", "Koppellauf", "Runde alt"), names(Gallery.Look.FLIGHT))
        assertEquals(listOf("Runde"), names(Gallery.Look.DUEL)); assertEquals(listOf("Runde"), names(Gallery.Look.RACE))
        assertEquals(5, names(Gallery.Look.FULL).size)
        assertEquals(listOf("Koppellauf", "Runde alt"), Gallery.sessions(Gallery.Look.FLIGHT, list) { it.name == "Runde" }.map { it.name })
    }

    /** Zu jeder Kachel mit Karte gibt es im Studio wirklich eine Karte mit diesem Schlüssel. */
    @Test fun kartenSchluesselGibtEs() {
        val src = java.io.File("src/main/java/health/athletedata/app").walk().filter { it.extension == "kt" && it.name != "Gallery.kt" }.joinToString("\n") { it.readText() }
        Gallery.Look.entries.mapNotNull { it.card }.filter { it != "photo" }.forEach { assertTrue(it, "\"$it\"" in src) }
    }
}
