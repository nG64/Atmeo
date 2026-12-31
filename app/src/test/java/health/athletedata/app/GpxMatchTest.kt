package health.athletedata.app

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import health.athletedata.app.ui.GpxContent
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** GPX-Dateien finden ihre Einheit. Alles erfunden. */
class GpxMatchTest : IdeaBase() {
    private fun line(km: Double) = (0..200).map { RouteShape.Point(50.0 + km * it / 200 / 111.195, 8.0) }
    private val day = LocalDate.parse("2026-10-10"); private val noon = day.atTime(12, 0).toEpochSecond(ZoneOffset.UTC)
    private fun ride(id: String, name: String, km: Double, d: LocalDate = day, start: Long? = null, indoor: Boolean = true) = RouteBook.Item(id, if (indoor) "rouvy" else "garmin", d, "ride", name, km, km * 120, 0.0, indoor, start)
    private fun find(title: String, km: Double, items: List<RouteBook.Item>, start: Long? = null, taken: Set<String> = emptySet()) = GpxMatch.find(title, OwnRoute.File(null, line(km), start), items, ZoneOffset.UTC) { it.id in taken }

    @Test fun sameStartWins() {
        val l = listOf(ride("a", "Musterrunde", 100.0, start = noon), ride("b", "Musterrunde", 100.0, start = noon + 9000), ride("c", "Kurz", 20.0, start = noon + 60))
        assertEquals("a", find("Egal", 99.0, l, noon + 45).sure?.id)
        // Uhrzeit um Stunden verschoben: Tag und Länge entscheiden, bei zweien wird gefragt
        assertEquals("c", find("Egal", 20.2, l, noon - 7200).sure?.id); find("Egal", 100.0, l, noon - 7200).let { assertNull(it.sure); assertEquals(listOf("a", "b"), it.maybe.map { i -> i.id }) }
    }
    @Test fun namesMatchWithoutATime() {
        val l = listOf(ride("a", "Langdistanz Musterstadt | Germany", 100.0), ride("b", "1 h Easy", 27.0), ride("c", "Grundlage", 60.0), ride("d", "Feierabendrunde", 180.0, indoor = false))
        assertEquals("kürzer gefahren als die Datei", "a", find("ROUVY - Langdistanz Musterstadt", 180.0, l).sure?.id)
        find("Unbekannt", 180.0, l).let { assertNull(it.sure); assertEquals("gleiche Länge zuerst", "d", it.maybe.first().id); assertEquals(4, it.maybe.size) }
        assertTrue("schon vergeben", find("Langdistanz Musterstadt", 180.0, l, taken = setOf("a")).let { it.sure == null && it.maybe.none { i -> i.id == "a" } })
        assertTrue("zu kurz für alle", find("Unbekannt", 5.0, l).let { it.sure == null && it.maybe.isEmpty() })
        val twice = l + ride("e", "Langdistanz Musterstadt | Germany", 90.0, day.plusDays(3)); assertEquals(listOf("e", "a"), find("Langdistanz Musterstadt", 180.0, twice).maybe.map { it.id })
        assertFalse(GpxMatch.alike("Rouvy", "Rouvy")); assertFalse(GpxMatch.alike("", "Runde")); assertTrue(GpxMatch.alike("Musterstadt", "Musterstadt 45 Km"))
    }
    @Test fun fileKnowsItsStart() {
        fun gpx(at: String, head: String = "") = OwnRoute.read(("<gpx><metadata><time>2020-01-01T00:00:00Z</time></metadata><trk><name>Runde</name>$head<trkseg>" + line(5.0).joinToString("") { "<trkpt lat=\"${it.lat}\" lon=\"${it.lng}\">$at</trkpt>" } + "</trkseg></trk></gpx>").byteInputStream())!!
        assertEquals(noon, gpx("<time>2026-10-10T12:00:00Z</time>").start); assertEquals(noon, gpx("<time>2026-10-10T14:00:00.000+02:00</time>").start); assertNull("Zeit im Kopf zählt nicht", gpx("").start); assertNull(gpx("<time>gestern</time>").start)
    }
    /** Vom Lesen bis zum Eintrag, mit den Demo-Daten. */
    @Test fun filesReachTheirSessions() = kotlinx.coroutines.runBlocking { val vm = demo(); vm.collectRoutes(RouteBook.Span.TWELVE)
        val items = vm.routeBook.value.items.filter { it.start != null }; assertTrue(items.isNotEmpty())
        fun file(x: RouteBook.Item) = GpxMatch.File("Datei", OwnRoute.File("Musterkurs", line(x.km), x.start))
        val rows = vm.matchGpx(items.groupBy { it.sport }.values.flatMap { it.take(6) }.map(::file) + GpxMatch.File("Leer", null))
        assertEquals(GpxMatch.State.BAD, rows.last().state)
        // Draußen aufgezeichnet: Die Datei ersetzt nichts
        val has = rows.first { it.state == GpxMatch.State.HAS }.item!!; assertNull(OwnRoute.route(has.id))
        // Fahrt von der Rolle ohne Position: Die Strecke wird eingetragen, die Sammlung entsteht neu
        val roll = ride("demo-ride-0001", "Indoor-Intervalle", 38.6); assertEquals(GpxMatch.State.ADDED, vm.assign(roll, file(roll))); assertNotNull(OwnRoute.route(roll.id)); assertTrue(vm.routeBook.value.items.isEmpty())
        OwnRoute.remove(appPrefs(app), roll.id)
    }
    @Test fun resultCard() { var chosen = ""; var undone = 0; val a = ride("a", "Langdistanz Musterstadt", 100.4); val b = ride("b", "Lange Grundlage", 115.6, day.plusDays(20)); val c = ride("c", "Lockere Stunde", 88.9, day.plusDays(28)); val f = OwnRoute.File(null, line(5.0))
        val rows = listOf(GpxMatch.Row(GpxMatch.File("Langdistanz Musterstadt", f), GpxMatch.State.ADDED, a), GpxMatch.Row(GpxMatch.File("Küstenrunde", f), GpxMatch.State.CHOOSE, options = listOf(b, c)), GpxMatch.Row(GpxMatch.File("Notizen", null), GpxMatch.State.BAD))
        show { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { GpxContent(null); GpxContent(GpxMatch.Import(false, rows), onChoose = { _, x -> chosen = x.id }, onUndo = { undone++ }) } }
        snap("168_gpx"); rule.onNodeWithText("Lange Grundlage").performClick(); assertEquals("b", chosen); rule.onNodeWithText("Rückgängig").performClick(); assertEquals(1, undone)
    }
}
