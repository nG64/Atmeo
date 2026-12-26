package health.athletedata.app

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.InputStream

/** Strecke aus einer Datei für Einheiten ohne GPS (erfundene Runde). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OwnRouteTest {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefs get() = appPrefs(ctx)
    @Before fun fresh() { prefs.edit().clear().commit(); OwnRoute.load(prefs) }
    private fun ring(n: Int = 4000, r: Double = 3.0) = (0..n).map { val a = it * 2 * Math.PI / n; RouteShape.Point(50.0 + r * Math.sin(a) / 111.2, 8.0 + r * Math.cos(a) / 71.5) }
    private fun line(km: Double, n: Int = 200) = (0..n).map { RouteShape.Point(50.0 + km * it / n / 111.195, 8.0) }
    private fun gpx(p: List<RouteShape.Point>, tag: String = "trkpt") = ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><gpx xmlns=\"http://www.topografix.com/GPX/1/1\" xmlns:x=\"urn:x\"><metadata><link><text>Quelle</text></link></metadata>" + (if (tag == "trkpt") "<trk><name>Große Runde</name><trkseg>" else "<rte><name>Große Runde</name>") +
        p.joinToString("") { "<$tag lat=\"${it.lat}\" lon=\"${it.lng}\"><ele>100</ele><extensions><x:hr>120</x:hr></extensions></$tag>" } + (if (tag == "trkpt") "</trkseg></trk>" else "</rte>") + "</gpx>").byteInputStream()
    private fun tcx(p: List<RouteShape.Point>) = ("<TrainingCenterDatabase xmlns=\"http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2\"><Activities><Activity Sport=\"Biking\"><Lap><Track>" +
        p.joinToString("") { "<Trackpoint><Time>2026-01-01T10:00:00Z</Time><Position><LatitudeDegrees>${it.lat}</LatitudeDegrees><LongitudeDegrees>${it.lng}</LongitudeDegrees></Position></Trackpoint>" } + "<Trackpoint><Time>2026-01-01T11:00:00Z</Time></Trackpoint></Track></Lap></Activity></Activities></TrainingCenterDatabase>").byteInputStream()

    @Test fun readsGpxAndTcx() {
        val p = ring(); val km = OwnRoute.length(p)
        listOf(gpx(p), gpx(p, "rtept"), tcx(p)).forEachIndexed { i, s -> val f = OwnRoute.read(s)!!
            assertEquals(if (i < 2) "Große Runde" else null, f.name); assertTrue("${f.points.size}", f.points.size in 800..900); assertEquals(km, OwnRoute.length(f.points), km * 0.002)
            assertTrue(RouteShape.meters(p.first(), f.points.first()) < 1 && RouteShape.meters(p.last(), f.points.last()) < 1); assertFalse(RouteShape.gaps(f.points).any { it }) }
    }

    @Test fun refusesAnythingElse() {
        listOf("", "Hallo", "{\"a\":1}", "<gpx></gpx>", "<gpx><trk><trkseg><trkpt lat=\"50\" lon=\"8\"/></trkseg></trk></gpx>", "<gpx><trk><trkpt lat=\"x\" lon=\"8\"/><trkpt lat=\"99\" lon=\"8\"/>",
            "<!DOCTYPE a [<!ENTITY b SYSTEM \"file:///etc/passwd\">]><gpx><trk><name>&b;</name></trk></gpx>").forEach { assertNull(it, OwnRoute.read(it.byteInputStream())) }
        // Endlose Datei: hört nach der erlaubten Größe auf
        val endless = object : InputStream() { var i = 0L; val head = "<gpx>".toByteArray(); override fun read(): Int = if (i < head.size) head[i++.toInt()].toInt() else 32
            override fun read(b: ByteArray, off: Int, len: Int): Int { for (k in 0 until len) b[off + k] = read().toByte(); return len } }
        assertNull(OwnRoute.read(endless))
    }

    @Test fun fitsTheRiddenDistance() {
        val l = line(180.0); fun km(p: List<RouteShape.Point>?) = OwnRoute.length(p!!) / 1000
        assertEquals(115.6, km(OwnRoute.fit(l, 115.6)), 0.05); assertEquals(180.0, km(OwnRoute.fit(l, 182.0)), 0.2); assertEquals(180.0, km(OwnRoute.fit(l, null)), 0.2)
        assertNull("offene Strecke, viel zu kurz", OwnRoute.fit(line(40.0), 115.6))
        val r = OwnRoute.even(ring()); val round = OwnRoute.length(r) / 1000; val three = OwnRoute.fit(r, round * 2.5)!!
        assertEquals(round * 2.5, km(three), round * 0.02); assertTrue(three.size <= 900)
        assertNull("nichts Endloses", OwnRoute.fit(r, 5000.0))
    }

    @Test fun keepsRoutesOnceAndSurvivesRestartAndBackup() {
        val r = OwnRoute.read(gpx(ring()))!!.points; assertTrue(OwnRoute.add(prefs, "a", 19.0, "Runde", r)); assertTrue(OwnRoute.add(prefs, "b", 10.0, "Runde", OwnRoute.of("a")!!.points))
        assertEquals(1, OwnRoute.entries.value.size); assertEquals(10.0, OwnRoute.length(OwnRoute.route("b")!!) / 1000, 0.05)
        val file = Backup.export(prefs); assertTrue(Backup.summary(file)!!.contains(t("Eigene Strecken", "Your own routes")))
        prefs.edit().clear().commit(); OwnRoute.load(prefs); assertNull(OwnRoute.route("a")); Backup.restore(prefs, org.json.JSONObject(file.toString())); OwnRoute.load(prefs)
        val back = OwnRoute.of("a")!!; assertEquals("Runde", back.name); assertEquals(r.size, back.points.size); assertTrue(r.indices.all { RouteShape.meters(r[it], back.points[it]) < 1.5 })
        OwnRoute.remove(prefs, "a"); assertNotNull(OwnRoute.route("b")); OwnRoute.remove(prefs, "b"); assertTrue(OwnRoute.entries.value.isEmpty())
        assertTrue(OwnRoute.parse("kaputt").isEmpty() && OwnRoute.parse("[{\"line\":\"~~~~\",\"ids\":{\"x\":1}}]").isEmpty())
    }

    /** Auch viele Strecken passen in die Sicherung, die je Wert höchstens 256 KB annimmt. */
    @Test fun fullListFitsTheBackup() {
        (0 until OwnRoute.MAX).forEach { i -> assertTrue(OwnRoute.add(prefs, "e$i", 90.0, "Strecke $i", OwnRoute.even(ring(4000, 14.0 + i * 0.3)))) }
        assertFalse(OwnRoute.add(prefs, "zu viel", 90.0, "Noch eine", line(90.0))); assertEquals(OwnRoute.MAX, OwnRoute.entries.value.size)
        val size = prefs.getString("own_routes", "")!!.length; println("ALLE STRECKEN $size Zeichen"); assertTrue("$size", size < 256 * 1024)
    }
}
