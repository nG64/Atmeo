package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Strecken aus dem Garmin-Export. Die Dateien sind erfunden und mit einem fremden FIT-Schreiber erzeugt, nicht mit dem eigenen Leser abgestimmt. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TracksTest {
    private val start = 1_767_258_000L; private val dir = File("build/tmp/tracks_test")
    private fun export() = javaClass.getResourceAsStream("/garmin_export.zip")!!
    private fun args(id: String, ch: String = "watts,hr,cadence,velocity,altitude,distance", step: Int = 6) = JSONObject().put("source_activity_id", id).put("channels", ch).put("sample_seconds", step)
    private val list = JSONObject().put("activities", JSONArray().put(JSONObject().put("activityId", 7L).put("sport", "Ride").put("startTimeInSeconds", start).put("distanceInMeters", 37699.0).put("local_date", "2026-01-01").put("durationInSeconds", 3600))
        .put(JSONObject().put("activityId", 8L).put("sport", "Run").put("startTimeInSeconds", start + 90_000).put("distanceInMeters", 7540.0)).put(JSONObject().put("activityId", 9L).put("sport", "Run").put("startTimeInSeconds", start + 5000).put("distanceInMeters", 37699.0)))
    @Before fun fresh() { dir.deleteRecursively(); Tracks.load(dir) }

    @Test fun exportIsReadAndMatched() {
        var bytes = 0L; assertEquals(Tracks.Result(2, 2, 4), Tracks.import(export(), read = { bytes += it })); assertTrue(bytes > 10_000)
        assertEquals(listOf("ride", "run"), Tracks.entries.value.map { it.sport }); assertEquals(3600, Tracks.entries.value[0].seconds)
        // Zweites Mal: nichts doppelt, und nach einem Neustart ist alles noch da
        assertEquals(0, Tracks.import(export()).added); Tracks.load(dir); assertEquals(2, Tracks.entries.value.size)
        assertNull(Tracks.of("7")); Tracks.note(list); assertEquals("ride", Tracks.of("7")?.sport); assertEquals("run", Tracks.of("8")?.sport); assertNull(Tracks.of("9"))
        Tracks.clear(); assertTrue(Tracks.entries.value.isEmpty()); assertEquals(0, dir.list()!!.size)
    }

    @Test fun answersLikeTheServer() {
        Tracks.import(export()); Tracks.note(list)
        val none = JSONObject().put("status", "no_stream"); val d = RideStream.parse(Tracks.fill(args("7"), none))!!
        assertEquals(601, d.t.size); assertEquals(3600, d.duration); assertEquals(37.699, d.km.last()!!, 0.01); assertEquals(85.0, d.cad[5]!!, 0.0); assertEquals(200 + 50 * Math.sin(100 / 90.0), d.alt[100]!!, 0.3)
        assertEquals((180 + (60 * Math.sin(100 / 30.0)).toInt()).toDouble(), d.watts[100]!!, 0.6); assertEquals(37.7, d.speed[50]!!, 0.1)
        assertEquals("Laufen: Schritte beider Füße", 170.0, RideStream.parse(Tracks.answer(args("8")))!!.cad[3]!!, 0.0)
        val way = RouteShape.parse(Tracks.fill(args("7", "lat,lng", 20), none)); assertEquals(181, way.size, 1); assertEquals(50.0, way[0].lat, 0.002); assertEquals(8 + 6 / 71.5, way[0].lng, 0.002); assertEquals(37.7, OwnRoute.length(way) / 1000, 0.4)
        assertTrue(RouteBook.way(Tracks.answer(args("7", "lat,lng", 20))!!, "7")!!.parts.isNotEmpty())
        // Was athletedata hat, gilt; eine Störung ist kein „fehlt“
        for (s in listOf("ok", "stream_unavailable")) { val o = JSONObject().put("status", s); assertSame(o, Tracks.fill(args("7"), o)) }; assertSame(none, Tracks.fill(args("99"), none))
    }
    private fun assertEquals(a: Int, b: Int, off: Int) = assertTrue("$a $b", Math.abs(a - b) <= off)

    @Test fun startAndLengthDecide() {
        val f = File("x"); val l = listOf(Tracks.Entry(1000, 3600, 40_000, "ride", f), Tracks.Entry(1200, 3600, 10_000, "run", f))
        assertEquals("ride", Tracks.find(1002, 39_500.0, l)?.sport); assertEquals("run", Tracks.find(1010, 10_010.0, l)?.sport); assertNull(Tracks.find(1000, 20_000.0, l)); assertNull(Tracks.find(1600, 40_000.0, l)); assertNull(Tracks.find(1250, 39_000.0, listOf(l[1]))); assertEquals("ride", Tracks.find(1000, 0.0, l)?.sport)
    }

    @Test fun damagedFilesDoNoHarm() {
        val all = export().readBytes(); val r = java.util.Random(4)
        for (n in listOf(0, 1, 10, 100, all.size / 2, all.size - 30)) Tracks.import(all.copyOf(n).inputStream())
        repeat(60) { val b = all.copyOf(); repeat(5) { b[r.nextInt(b.size)] = r.nextInt().toByte() }; Tracks.import(b.inputStream()) }
        // Eine einzelne FIT-Datei, auch abgeschnitten oder verfälscht
        val part = ZipInputStream(export()).use { z -> generateSequence { z.nextEntry }.first { it.name.endsWith("Part1.zip") }; z.readBytes() }; val fit = ZipInputStream(part.inputStream()).use { z -> z.nextEntry; z.readBytes() }
        fresh(); assertEquals(Tracks.Result(1, 1, 1), Tracks.import(fit.inputStream())); assertTrue(Fit.read(fit.copyOf(fit.size / 2)).single().rows.size in 250..350)
        repeat(3000) { val b = fit.copyOf(); repeat(4) { b[r.nextInt(if (it < 2) 400 else b.size)] = r.nextInt().toByte() }; Fit.read(b).forEach { a -> Tracks.pack(a) } }
        fresh(); assertEquals(0, Tracks.import("Hallo".byteInputStream()).files)
    }

    /** Ältere Geräte: große Bytes zuerst, Zeit nur als Rest im Kopf, Felder von Zusatzgeräten; dazu Triathlon mit zwei Einheiten in einer Datei. */
    @Test fun rareLayouts() {
        val o = ByteArrayOutputStream()
        fun b(vararg x: Int) = x.forEach { o.write(it) }
        fun i4(v: Long) = b((v shr 24).toInt(), (v shr 16).toInt(), (v shr 8).toInt(), v.toInt())
        val t0 = start - 631_065_600L
        fun deg(d: Double) = Math.round(d / 180 * 2147483648.0)
        b(0x60, 0, 1, 0, 20, 4, 253, 4, 0x86, 0, 4, 0x85, 1, 4, 0x85, 3, 1, 2, 1, 0, 2, 0) // Definition 0, mit einem fremden Feld
        b(0x41, 0, 1, 0, 20, 3, 0, 4, 0x85, 1, 4, 0x85, 3, 1, 2) // Definition 1 ohne Zeit
        b(0x42, 0, 1, 0, 18, 4, 2, 4, 0x86, 7, 4, 0x86, 9, 4, 0x86, 5, 1, 0)
        b(0); i4(t0); i4(deg(50.0)); i4(deg(-8.0)); b(120, 9, 9)
        for (k in 1..99) { b(0x80 or (1 shl 5) or ((t0 + k * 5) and 31).toInt()); i4(deg(50 + k * 0.001)); i4(deg(-8.0)); b(if (k == 7) 255 else 130) }
        b(2); i4(t0); i4(250_000); i4(500_000); b(2); b(2); i4(t0 + 251); i4(240_000); i4(300_000); b(1)
        val body = o.toByteArray(); val n = body.size; val fit = byteArrayOf(12, 16, 0, 0, n.toByte(), (n shr 8).toByte(), 0, 0) + ".FIT".toByteArray() + body
        val a = Fit.read(fit); assertEquals(listOf("ride", "run"), a.map { it.sport }); assertEquals(start, a[0].start); assertEquals(51, a[0].rows.size); assertEquals(5000.0, a[0].meters, 0.0)
        assertEquals(start + 490, a[1].rows.t.last()); assertEquals(-8.0, a[0].rows.lng[3], 1e-6); assertEquals(50.003, a[0].rows.lat[3], 1e-6); assertTrue(a[0].rows.hr[7].isNaN()); assertEquals(130.0, a[0].rows.hr[8], 0.0)
        assertTrue("Strecke aus den Punkten", Tracks.pack(a[0])!!.km.last()!! in 5.4f..5.7f)
    }

    @Test fun cancellingKeepsWhatIsThere() {
        val big = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> repeat(3) { i -> z.putNextEntry(ZipEntry("$i.zip")); z.write(ZipInputStream(export()).use { e -> generateSequence { e.nextEntry }.first { it.name.endsWith("Part${i % 2 + 1}.zip") }; e.readBytes() }); z.closeEntry() } } }.toByteArray()
        var n = 0; Tracks.import(big.inputStream(), found = { n = it }, active = { n < 1 }); assertEquals(1, Tracks.entries.value.size)
    }

    @Test fun treadmillIsNotMissing() {
        fun run(name: String) = JSONObject().put("activities", JSONArray().put(JSONObject().put("activityId", 1L).put("sport", "Run").put("activity_name", name).put("distanceInMeters", 5000).put("local_date", "2026-02-19")))
        for (x in listOf("Laufbandtraining", "Treadmill Running", "Musterstadt Laufband")) assertTrue(x, RouteBook.items(run(x)).isEmpty()); assertEquals(1, RouteBook.items(run("Musterstadt Laufen")).size)
    }

    @Test fun hintNamesTheFirstRecordedDay() {
        fun item(i: Int, d: String) = RouteBook.Item("$i", null, java.time.LocalDate.parse(d), "ride", "", 30.0, 3600.0, 0.0)
        val l = listOf(item(1, "2026-03-01"), item(2, "2026-04-01"), item(3, "2026-09-15"), item(4, "2026-10-02"))
        assertEquals("2026-09-15", RouteBook.State(items = l, ways = l.associate { it.id to emptyList<List<RouteShape.Point>>() }, none = setOf("1", "2", "4")).since.toString())
        assertNull(RouteBook.State(items = l, ways = l.associate { it.id to emptyList<List<RouteShape.Point>>() }, none = setOf("4")).since); assertNull(RouteBook.State(items = l, none = setOf("1")).since)
    }
}
