package health.athletedata.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Überflug: Kamerafahrt, Kacheln und Laden. Strecken sind erfundene Runden um den Kölner Dom. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FlightTest {
    /** Runde mit Schlenkern, [km] lang (ungefähr). */
    private fun loop(km: Double, lat: Double = 50.94, lng: Double = 6.96, n: Int = 400) = (0..n).map { i -> val a = i * 2 * PI / n; val r = km / 6.6 * (1 + 0.18 * sin(3 * a) + 0.03 * sin(17 * a))
        RouteShape.Point(lat + r * sin(a) / 111.2, lng + r * cos(a) / 111.2 / cos(lat * PI / 180)) }
    private fun hills(f: Flight) = f.apply { fun make(b: DoubleArray, n: Int, z: Int) = Heights.of(b, n, z) { l -> l.associateWith { t -> FloatArray(65536) { q -> 60 + 40 * sin((t.x * 256 + q % 256) / 60f) + 30 * sin((t.y * 256 + q / 256) / 45f) } } }
        ground(make(nearArea, 16, 13), make(farArea, 12, 11)) }

    @Test fun mercatorAndTilesFitTogether() {
        val t = Merc.tile(16, Merc.x(6.958), Merc.y(50.941)); val b = Merc.box(t)
        assertTrue(Merc.x(6.958) in b[0]..b[2] && Merc.y(50.941) in b[1]..b[3]); assertEquals(50.941, Merc.lat(Merc.y(50.941)), 1e-9)
        assertEquals("https://www.wms.nrw.de/geobasis/wms_nw_dop?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=nw_dop_rgb&STYLES=&CRS=EPSG:3857&WIDTH=512&HEIGHT=512&FORMAT=image/jpeg&BBOX=" +
            "774154.222,6610274.206,774765.719,6610885.702", AirState.NW.url(t))
        assertEquals("https://s3.amazonaws.com/elevation-tiles-prod/terrarium/${t.z}/${t.x}/${t.y}.png", FlightTiles.heightUrl(t))
    }

    @Test fun onlyRoutesWithImagesGetTheCard() {
        assertTrue(FlightTiles.covers(loop(30.0))); assertTrue(FlightTiles.covers(loop(20.0, 51.96, 7.63))); assertTrue(FlightTiles.covers(loop(10.0, 50.78, 6.12)))
        listOf(52.52 to 13.40, 50.11 to 8.68, 52.37 to 9.73, 48.14 to 11.58, 48.78 to 9.18, 53.55 to 10.0, 53.08 to 8.81, 53.55 to 8.58, 54.32 to 10.13, 54.91 to 8.31, 53.63 to 11.41, 54.42 to 13.43, 51.05 to 13.74, 52.13 to 11.62, 50.98 to 11.03, 49.99 to 8.25, 49.23 to 6.99, 47.42 to 10.98)
            .forEach { (a, b) -> assertTrue("$a $b", FlightTiles.covers(loop(5.0, a, b))) }
        listOf(51.98 to 5.91, 47.37 to 8.54, 48.86 to 2.35, 50.08 to 14.43, 47.80 to 13.06, 48.58 to 7.72, 53.43 to 14.55).forEach { (a, b) -> assertFalse("$a $b", FlightTiles.covers(loop(10.0, a, b))) }
        assertFalse(FlightTiles.covers(null)); assertFalse(FlightTiles.covers(emptyList())); assertFalse("zu kurz", FlightTiles.covers(loop(0.5)))
    }

    @Test fun cameraFollowsAndEndsWithTheWholeRoute() {
        for (km in listOf(1.0, 5.0, 30.0, 120.0)) for (h in listOf(1920, 1350, 1080)) for (up in listOf(false, true)) {
            val f = Flight(loop(km), 1080, h, h * 0.32f); if (up) hills(f); val name = "$km km, Höhe $h, Hügel $up"
            assertTrue(name, f.seconds in 11.0..23.0); assertEquals(0f, f.way(0.0), 0f); assertEquals(1f, f.way(f.seconds), 0f)
            // Der Punkt bleibt den ganzen Flug über im Bild und unter den Werten
            var last: Flight.Cam? = null; var move = 0.0; var when_ = 0.0; val n = (f.seconds * 30).toInt()
            for (i in 0..n) { val t = i / 30.0; val c = f.cam(t); val p = f.point(f.way(t)); val s = c.at(p[0], p[1], p[2])
                assertTrue("$name bei $t: ${s.toList()}", s[2] > 0 && s[0] in 20f..1060f && s[1] in h * 0.3f..h * 0.93f)
                assertTrue("$name bei $t unter dem Boden", c.z > f.height(c.x, c.y) + 20)
                last?.let { l -> val turn = hypot(c.f[0] - l.f[0], c.f[1] - l.f[1]); if (turn > move) { move = turn; when_ = t } }; last = c }
            if (h == 1920) println("Drehung $name: ${"%.3f".format(move)} bei ${"%.1f".format(when_)} von ${"%.1f".format(f.seconds)}")
            assertTrue("$name: Kamera reißt herum ($move)", move < 0.055)
            // Schluss: alles zu sehen und nicht unnötig klein
            val c = f.cam(f.seconds); val q = (0 until Flight.N).map { c.at(f.px[it], f.py[it], f.pz[it]).copyOf() }
            assertTrue(name, q.all { it[0] in 80f..1000f && it[1] >= h * 0.31f && it[1] <= h * 0.91f })
            assertTrue("$name zu klein", q.maxOf { it[0] } - q.minOf { it[0] } > 480 || q.maxOf { it[1] } - q.minOf { it[1] } > h * 0.36f)
        }
    }

    /** Lange Tour von A nach B; [hole] lässt die Aufzeichnung kurz vor Schluss um etwa 12 km springen. */
    private fun oneWay(km: Double, hole: Boolean, turn: Double = 0.4, n: Int = 480): List<RouteShape.Point> { var x = 0.0; var y = 0.0; val lat = 50.6; val lng = 7.2
        return (0..n).map { i -> val a = turn + 0.9 * sin(i / 31.0) + 0.5 * sin(i / 7.0); val d = if (hole && i == n * 19 / 20) 12.0 else km / n; x += d * sin(a); y += d * cos(a); RouteShape.Point(lat + y / 111.2, lng + x / 111.2 / cos(lat * PI / 180)) } }

    @Test fun longToursShowLandUpToTheirEnd() {
        for (km in listOf(5.0, 60.0, 150.0, 260.0)) for (turn in listOf(0.0, 1.6, 3.1, 4.7)) { val f = Flight(oneWay(km, true, turn), 1080, 1920, 610f).let { if (turn == 0.0) hills(it) else it }; val c = f.cam(f.seconds)
            val far = (0 until Flight.N).maxOf { c.at(f.px[it], f.py[it], f.pz[it])[2] }
            assertTrue("$km km $turn: Dunst ab ${c.fogNear}, Strecke bis $far", c.fogNear >= far && c.fogFar > c.fogNear * 1.05)
            val boxes = f.tiles(f.cams(), 300).also { assertTrue("${it.size}", it.size <= 300) }.map { f.world(it) }
            for (i in 0 until Flight.N step 40) assertTrue("$km km $turn: Punkt $i ohne Land", boxes.any { f.px[i] >= it[0] && f.px[i] < it[2] && f.py[i] >= it[1] && f.py[i] < it[3] }) }
    }

    @Test fun gapsAreNotRidden() {
        assertFalse(RouteShape.gaps(oneWay(150.0, false)).any { it }); assertFalse(RouteShape.gaps(loop(30.0)).any { it }); assertEquals(1, RouteShape.gaps(oneWay(150.0, true)).count { it })
        // Ohne Lücke bleibt alles, wie es war
        val e = Flight(oneWay(150.0, false), 1080, 1920, 610f); assertEquals(e.length, e.ridden, 1e-6); assertFalse(e.skipped.any { it }); listOf(0f, 0.3f, 0.77f, 1f).forEach { assertEquals(it, e.real(it), 1e-3f); assertEquals(it, e.spot(it), 1e-3f) }
        // Mit Lücke: Kilometer und Farben stehen über der Brücke still und passen davor und danach
        val f = Flight(oneWay(150.0, true), 1080, 1920, 610f); assertEquals(f.length - f.ridden, 12_000.0, 150.0); val a = f.skipped.indexOfFirst { it }; val b = f.skipped.indexOfLast { it }
        assertEquals(0.074f, (b - a) / Flight.N.toFloat(), 0.004f); assertTrue((a..b).all { f.skipped[it] }); val n = Flight.N - 1f; assertEquals(f.real(a / n), f.real(b / n), 1e-3f); assertEquals(0.95f, f.real((a + b) / 2 / n), 0.01f)
        assertTrue(f.spot(0.94f) < a / n && f.spot(0.96f) > b / n); listOf(0f, 0.2f, 0.94f, 0.96f, 1f).forEach { assertEquals(it, f.real(f.spot(it)), 1e-3f) }
    }

    /** Kurvige Langstrecken mit rechten Winkeln, Kehren und Schleifen (gewürfelt): Der ganze Punkt bleibt im Bild. */
    @Test fun pointStaysInViewOnWindingRoutes() {
        val bad = mutableListOf<String>()
        for (km in listOf(8.0, 40.0, 90.0, 180.0, 260.0)) for (seed in 1..12) { val r = java.util.Random(seed * 1000L + km.toLong()); var x = 0.0; var y = 0.0; var a = r.nextDouble() * 6.28; val step = km / 900; var left = 0
            val way = (0..900).map { if (left-- <= 0) { a += if (r.nextInt(3) == 0) r.nextGaussian() * 1.6 else r.nextGaussian() * 0.5; left = (r.nextDouble() * (if (r.nextInt(3) == 0) 12 else 50)).toInt() }; x += step * Math.sin(a); y += step * Math.cos(a); RouteShape.Point(51.8 + y / 111.2, 10.9 + x / 68.8) }
            for (h in listOf(1920, 1080)) { val f = Flight(way, 1080, h, h * 0.32f); for (i in 0..(f.seconds * 30).toInt()) { val t = i / 30.0; val p = f.point(f.way(t)); val s = f.cam(t).at(p[0], p[1], p[2])
                if (s[2] <= 0 || s[0] !in 30f..1050f || s[1] !in h * 0.3f..h * 0.9f) bad += "$km km, Runde $seed, Höhe $h, $t s: ${s[0]} ${s[1]}" } } }
        assertTrue("${bad.size}: ${bad.take(5)}", bad.isEmpty())
    }

    @Test fun matrixAndPointsAgree() {
        val f = hills(Flight(loop(20.0), 1080, 1350, 420f)); val c = f.cam(5.0); val m = c.matrix()
        for (i in 0 until Flight.N step 90) { val v = floatArrayOf(f.px[i], f.py[i], f.pz[i], 1f); val o = FloatArray(4) { r -> (0..3).map { m[it * 4 + r] * v[it] }.sum() }; if (o[3] < 50) continue
            val s = c.at(v[0], v[1], v[2]); assertEquals(s[0], (1 + o[0] / o[3]) / 2 * 1080, 0.6f); assertEquals("steht auf dem Kopf", s[1], (1 + o[1] / o[3]) / 2 * 1350, 0.6f); assertEquals(s[2], o[3], 2f) }
        // Mitte des Horizonts: Der Strahl durch einen Bildpunkt zeigt dorthin zurück
        val r = c.ray(0.3f, -0.4f); val s = c.at((c.x + r[0] * 900).toFloat(), (c.y + r[1] * 900).toFloat(), (c.z + r[2] * 900).toFloat()); assertEquals(0.65f * 1080, s[0], 1f); assertEquals(0.7f * 1350, s[1], 1f)
    }

    @Test fun tilesCoverTheViewWithoutOverlap() {
        for (km in listOf(1.0, 14.0, 100.0)) {
            val f = hills(Flight(loop(km), 1080, 1920, 610f)); val cams = f.cams(); val tiles = f.tiles(cams, 300)
            println("$km km: ${tiles.size} Kacheln, Stufen ${tiles.groupingBy { it.z }.eachCount().toSortedMap()}, ${"%.1f".format(f.seconds)} s")
            assertTrue("${tiles.size}", tiles.size in 20..300); assertEquals(tiles.size, tiles.toSet().size); val set = tiles.toSet()
            tiles.forEach { t -> var p = t; while (p.z > 7) { p = MapTiles.Tile(p.z - 1, p.x / 2, p.y / 2); assertFalse("$t liegt in $p", p in set) } }
            // Jeder Streckenpunkt, den man sieht, liegt auf einer Kachel
            val boxes = tiles.map { f.world(it) }
            for (i in 0 until Flight.N step 40) assertTrue(boxes.any { f.px[i] >= it[0] && f.px[i] < it[2] && f.py[i] >= it[1] && f.py[i] < it[3] })
            val end = f.tiles(listOf(f.cam(f.seconds)), 90); assertTrue(end.size in 4..90)
        }
    }

    @Test fun valuesMatchThePlaceAlongTheRoute() {
        // Zehn Kilometer mit langer Pause in der Mitte
        val km = List<Double?>(101) { i -> if (i < 40) i * 0.125 else if (i < 60) 5.0 else 5.0 + (i - 60) * 0.125 }; val none = List<Double?>(101) { null }
        val p = Play(RideStream.Data(t = List(101) { it * 30 }, watts = none, hr = none, cad = none, speed = none, alt = none, km = km))
        for (f in listOf(0.1f, 0.3f, 0.7f, 0.9f)) { val at = p.moment(f); assertEquals(if (f < 0.5f) f * 0.8f else 0.6f + (f - 0.5f) * 0.8f, at, 0.01f) }
        listOf(0f, 0.3f, 1f).forEach { assertEquals(it, Play(null).moment(it), 1e-3f) }
    }

    @Test fun lineShowsSportAndEffort() {
        val f = Flight(loop(10.0), 1080, 1350, 420f); val none = List<Double?>(401) { null }; val km = List<Double?>(401) { it * f.length / 400_000 }
        fun share(sport: String, d: RideStream.Data?, ftp: Double? = null) = ActivityShare(sport, "", "Runde", "10", "km", emptyList(), emptyList(), emptyList(), null, "", route = loop(10.0), trace = d, ftp = ftp)
        // Rad mit FTP: erste Hälfte locker (Z1), zweite hart (Z5)
        val ride = RideStream.Data(t = List(401) { it * 5 }, watts = List(401) { if (it < 200) 100.0 else 280.0 }, hr = none, cad = none, speed = none, alt = none, km = km)
        val zones = Ramps.zones("ride", false).map(FlightCard::vivid); val r = FlightCard.Tint(share("ride", ride, 250.0), f).line
        assertEquals(zones[0], r[200]); assertEquals(zones[4], r[1000])
        // Laufen: schneller = wärmer; andere Farbwelt als Rad
        val run = RideStream.Data(t = List(401) { it * 5 }, watts = none, hr = none, cad = none, speed = List(401) { if (it < 200) 10.0 else 14.0 }, alt = none, km = km)
        val l = FlightCard.Tint(share("run", run), f).line; assertTrue(l[200] != l[1000]); assertTrue(l[1000] != r[1000])
        // Ohne Messwerte einfarbig je Sportart
        val plain = listOf("ride", "run", "swim").map { FlightCard.Tint(share(it, null), f).line.toSet() }; assertTrue(plain.all { it.size == 1 }); assertEquals(3, plain.toSet().size)
    }

    @Test fun missingImagesBecomeLand() {
        val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(-1); c.drawRect(0f, 0f, 256f, 512f, Paint().apply { color = 0xFF304020.toInt() })
        assertEquals(0.5f, FlightTiles.cover(b), 0.01f); assertEquals(FlightTiles.LAND, b.getPixel(450, 300)); assertEquals(0xFF304020.toInt(), b.getPixel(100, 300))
        // Ein weißes Dach bleibt weiß
        val r = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888); Canvas(r).apply { drawColor(0xFF304020.toInt()); drawRect(100f, 100f, 140f, 150f, Paint().apply { color = -1 }) }
        assertEquals(0f, FlightTiles.cover(r), 0f); assertEquals(-1, r.getPixel(120, 120))
    }

    // ---------- Mehrere Länder ----------

    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
    private fun paint(c: Int) = FlightTiles.Got.Image(Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(c) })
    /** Baut die Kachel; [answer] spielt den Dienst: Kürzel des Landes („S“ = Satellit) und Stufe. */
    private fun mixer(home: List<AirState>, now: () -> Long = { 0L }, answer: (String, Int, String) -> FlightTiles.Got) = FlightTiles.Mixer(home, now) { name, url, net ->
        if (!net) FlightTiles.Got.Down else { asked += name; val p = name.removeSuffix(".jpg").split("_"); answer(p[0].trimEnd('0', '1'), p[1].toInt(), url) } }
    private fun tile(z: Int, lat: Double, lng: Double) = Merc.tile(z, Merc.x(lng), Merc.y(lat))
    private val red = 0xFFAA2020.toInt(); private val blue = 0xFF2020AA.toInt(); private val green = 0xFF206020.toInt()
    /** Das Satellitenbild kommt aufgehellt an. */ private val lit = 0xFF5EBD4E.toInt()

    @Test fun everyStateHasServiceAndCredit() {
        assertEquals(15, AirState.entries.size); val t = tile(16, 51.0, 10.0)
        AirState.entries.forEach { s -> s.services.indices.forEach { i -> val u = s.url(t, i); assertTrue(u, u.startsWith("https://") && u.count { it == '?' } == 1 && "LAYERS=&" !in u && "|" !in u); java.net.URI(u) }; assertTrue(s.credit.length > 8)
            assertTrue("${s.title} fehlt in der Datenschutzerklärung", java.net.URI(s.url(t)).host.let { it in AppInfo.PRIVACY && it in java.io.File("../PRIVACY.md").readText() }) }
        assertTrue(AirState.HH.url(t).endsWith("&TIME=2025"))
        assertEquals(listOf(AirState.HE), AirState.shares(tile(15, 50.6, 9.0)).map { it.first }); assertEquals(1f, AirState.shares(tile(15, 50.6, 9.0))[0].second, 0f)
        assertEquals(AirState.BB, AirState.along(loop(5.0, 52.52, 13.40)).single())
    }

    @Test fun bordersMixNeighbours() {
        // Mainz/Wiesbaden: links Rheinland-Pfalz, rechts Hessen; jeder Dienst liefert außerhalb seines Landes Weiß
        val t = tile(13, 50.005, 8.27); assertEquals(setOf(AirState.RP, AirState.HE), AirState.shares(t).map { it.first }.toSet())
        val m = mixer(listOf(AirState.RP)) { s, _, _ -> val left = s == "RP"; FlightTiles.Got.Image(Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(-1); Canvas(this).drawRect(if (left) 0f else 256f, 0f, if (left) 256f else 512f, 512f, Paint().apply { color = if (left) red else blue }) }) }
        val p = m.photo(t)!!; assertEquals(red, p.bmp.getPixel(100, 200)); assertEquals(blue, p.bmp.getPixel(400, 200)); assertEquals(0f, p.blank, 0f)
        assertEquals(listOf(AirState.RP.credit, AirState.HE.credit), m.used); assertTrue(asked.none { it.startsWith("S_") })
    }

    @Test fun satelliteFillsWhatIsMissing() {
        // Grenze zu den Niederlanden: rechts Luftbild, links Satellit
        val t = tile(13, 51.40, 6.21)
        fun half() = FlightTiles.Got.Image(Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(-1); Canvas(this).drawRect(256f, 0f, 512f, 512f, Paint().apply { color = red }) })
        val m = mixer(listOf(AirState.NW)) { s, _, _ -> if (s == "S") paint(green) else half() }; val p = m.photo(t)!!
        assertEquals(lit, p.bmp.getPixel(80, 80)); assertEquals(red, p.bmp.getPixel(400, 80)); assertEquals(0f, p.blank, 0f); assertEquals(2, m.used.size)
        // Auch ohne Satellit kein weißes Loch
        val q = mixer(listOf(AirState.NW)) { s, _, _ -> if (s == "S") FlightTiles.Got.Down else half() }.photo(t)!!; assertEquals(FlightTiles.LAND, q.bmp.getPixel(80, 80)); assertTrue(q.blank > 0.4f)
        // Nah dran ist das Satellitenbild zu grob: zählt als leer
        val n = mixer(listOf(AirState.HE)) { s, _, _ -> if (s == "S") paint(green) else FlightTiles.Got.Down }.photo(tile(16, 50.6, 9.0))!!; assertEquals(lit, n.bmp.getPixel(200, 200)); assertEquals(1f, n.blank, 0f); assertTrue(n.down)
    }

    @Test fun servicesWithoutOverviewAreHandled() {
        // Dienst zeigt erst ab Stufe 16 etwas (davor Weiß oder eine Absage)
        for (refuse in listOf(false, true)) { asked.clear()
            val m = mixer(listOf(AirState.HE)) { s, z, _ -> if (s == "S") paint(green) else if (z >= 16) paint(red) else if (refuse) FlightTiles.Got.Refused else paint(-1) }
            assertEquals(lit, m.photo(tile(12, 50.6, 9.0))!!.bmp.getPixel(9, 9)); val p = m.photo(tile(15, 50.6, 9.0))!!; assertEquals(red, p.bmp.getPixel(400, 100)); assertEquals(0f, p.blank, 0f)
            m.photo(tile(15, 50.62, 9.05))
            // Danach fragt die App dort nicht mehr nach groben Stufen
            asked.clear(); m.photo(tile(13, 50.62, 9.02)); assertTrue("$asked", asked.none { it.startsWith("HE") }) }
        // Hessen in echt: Stufe 14 bleibt weiß. Dann Satellit statt vieler kleiner Bilder
        asked.clear(); val far = mixer(listOf(AirState.HE)) { s, z, _ -> if (s == "S") paint(green) else paint(if (z >= 16) red else -1) }.photo(tile(14, 50.6, 9.0))!!
        assertEquals(lit, far.bmp.getPixel(100, 100)); assertEquals(0f, far.blank, 0f); assertTrue("${asked.size}", asked.count { it.startsWith("HE") } <= 5)
        // Eine einzelne Absage stempelt den Dienst nicht ab
        var no = true; val o = mixer(listOf(AirState.HE)) { s, z, _ -> if (s == "S") paint(green) else if (z == 15 && no) { no = false; FlightTiles.Got.Refused } else paint(red) }
        o.photo(tile(15, 50.6, 9.0)); asked.clear(); o.photo(tile(13, 50.6, 9.0)); assertTrue("$asked", asked.any { it.startsWith("HE0_13") })
        // Ausweichadresse
        val m = mixer(listOf(AirState.SL)) { _, _, u -> if ("truedop" in u) FlightTiles.Got.Refused else paint(blue) }; assertEquals(blue, m.photo(tile(16, 49.38, 6.95))!!.bmp.getPixel(5, 5))
        // Grobe Übersicht: nur die Länder der Strecke werden gefragt
        asked.clear(); mixer(listOf(AirState.TH)) { _, _, _ -> paint(red) }.photo(tile(9, 50.9, 11.0)); assertTrue("$asked", asked.all { it.startsWith("TH") || it.startsWith("S_") })
    }

    @Test fun deadServiceIsLeftAlone() {
        var now = 0L; val m = mixer(listOf(AirState.BY), { now }) { s, _, _ -> if (s == "S") paint(green) else FlightTiles.Got.Down }
        repeat(30) { m.photo(tile(16, 48.9, 11.3 + it * 0.02)) }; val n = asked.count { it.startsWith("BY") }; assertTrue("$n", n == 8)
        now = 60_000; m.photo(tile(16, 48.9, 11.3)); assertEquals(9, asked.count { it.startsWith("BY") })
        asked.clear(); m.sealed = true; m.photo(tile(16, 48.9, 11.3)); assertTrue(asked.isEmpty())
    }

    @Test fun loadingReportsAndStops() {
        val seen = mutableListOf<Int>(); assertEquals(listOf(2, 4, 6), FlightTiles.all(listOf(1, 2, 3), { seen += it; true }) { it * 2 }); assertEquals(3, seen.last())
        assertThrows(VideoMaker.Stopped::class.java) { FlightTiles.all(List(50) { it }, { it < 3 }) { Thread.sleep(5); it } }
    }

    @Test fun heightsAreReadFromColours() {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF807B80.toInt()); assertEquals(123.5f, FlightTiles.heights(b)[77], 0.01f)
        val h = Heights.of(doubleArrayOf(0.0, 0.0, 1000.0, 1000.0), 16, 13) { l -> l.associateWith { FloatArray(65536) { 50f } } }; assertEquals(50f, h.at(400.0, 400.0), 0.01f)
        // Fehlt alles, bleibt es flach
        assertEquals(0f, Heights.of(doubleArrayOf(0.0, 0.0, 1000.0, 1000.0), 16, 13) { emptyMap() }.at(1.0, 1.0), 0f)
    }

    @Test fun videoAsksFirstAndCleansUp() {
        var closed = 0; var drawn = 0; val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val f = ShareFilm(Play(null), 12.0, prepare = { step -> if (!step(0.1f)) throw VideoMaker.Stopped() }, close = { closed++ }) { drawn++; bmp }
        assertEquals(360, f.frames); assertThrows(VideoMaker.Stopped::class.java) { VideoMaker.make(f, java.io.File.createTempFile("flug", ".mp4"), onLoad = { false }) }; assertEquals(1, closed); assertEquals(0, drawn)
        assertEquals(240, ShareFilm(Play(null)) { bmp }.frames); assertNull(ShareFilm(Play(null)) { bmp }.prepare); assertSame(bmp, f.draw(f.play)); assertTrue(abs(f.seconds - 12) < 1e-9)
    }
}
