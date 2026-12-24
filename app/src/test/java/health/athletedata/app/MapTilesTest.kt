package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MapTilesTest {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun json(name: String) = org.json.JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private val loop = RouteShapeTest.loop()

    /** Bekannte Kachel: 50° N, 8° O liegt auf Stufe 12 in Spalte 2139, Zeile 1389. */
    @Test fun tileNumbersFollowTheStandard() {
        val p = listOf(RouteShape.Point(50.0, 8.0), RouteShape.Point(50.001, 8.001))
        val v = MapTiles.view(p, 300f, 300f, 0f)!!
        val f = 1 shl (v.z - 12)
        assertTrue(v.tiles.any { it.x / f == 2139 && it.y / f == 1389 })
    }

    @Test fun routeFitsAndTilesCoverThePanel() {
        for ((w, h) in listOf(936f to 540f, 530f to 330f, 300f to 700f)) {
            val v = MapTiles.view(loop, w, h, 40f)!!
            loop.map { v.at(it) }.forEach { (x, y) -> assertTrue("$x/$y", x in 39f..w - 39f && y in 39f..h - 39f) }
            assertTrue(v.scale in 0.85..1.75)
            assertTrue(v.edgeX(v.tiles.minOf { it.x }) <= 0f && v.edgeX(v.tiles.maxOf { it.x } + 1) >= w - 0.01f)
            assertTrue(v.edgeY(v.tiles.minOf { it.y }) <= 0f && v.edgeY(v.tiles.maxOf { it.y } + 1) >= h - 0.01f)
            assertTrue("nur der sichtbare Ausschnitt", v.tiles.size <= 30)
        }
    }

    @Test fun shortAndOddRoutes() {
        assertNull(MapTiles.view(loop.take(1), 500f, 300f, 40f))
        val same = MapTiles.view(List(5) { RouteShape.Point(50.0, 8.0) }, 500f, 300f, 40f)!!
        assertEquals(17, same.z)
        val world = MapTiles.view(listOf(RouteShape.Point(-80.0, -179.0), RouteShape.Point(84.0, 179.0)), 500f, 300f, 40f)!!
        assertTrue(world.tiles.all { it.y in 0 until (1 shl it.z) })
        assertEquals("https://tile.openstreetmap.org/1/1/0.png", MapTiles.url(MapTiles.Tile(1, -1, 0)))
    }

    /** Die Kachel-Server verlangen einen eigenen Namen; er darf nichts über Person oder Gerät enthalten. */
    @Test fun userAgentNamesTheApp() = assertEquals("atmeo/3.46.0 (Android app; +https://github.com/nG64/Atmeo)", MapTiles.userAgent("3.46.0"))

    @Test fun switchIsOffByDefault() {
        val p = ctx.getSharedPreferences("map", 0)
        assertFalse(MapTiles.decided(p)); assertFalse(MapTiles.enabled(p)); MapTiles.setEnabled(p, true); assertTrue(MapTiles.decided(p)); assertTrue(MapTiles.enabled(p))
    }

    /** Nur die gekürzte Strecke bestimmt den Ausschnitt; ohne Schalter wird gar nichts geladen; ohne Netz bleibt das Raster. */
    @Test fun cardUsesTilesOnlyWithSwitch() {
        val src = FakeTiles()
        fun render(tiles: MapTiles.Source?): android.graphics.Bitmap {
            val c = health.athletedata.app.ui.activityShareContent(json("ride_detail.json"), loop, trimM = 500, tiles = tiles)
            return c.cards[0].render(ctx, health.athletedata.app.ui.ShareSel(c.title, c.stats, emptyList()), ShareFormat.FEED)
        }
        val plain = render(null); assertTrue(src.asked.isEmpty())
        val map = render(src); assertTrue(src.asked.isNotEmpty())
        assertFalse(plain.sameAs(map))
        assertTrue("unvollständige Karte wird nicht gezeigt", plain.sameAs(render(FakeTiles(missing = 1))))
        assertTrue(plain.sameAs(render { emptyMap() }))
    }

    /** Kleiner Kachel-Server auf diesem Rechner: merkt sich Pfad und User-Agent jeder Anfrage. */
    private class Server(private val status: String = "200 OK") : AutoCloseable {
        val asked = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String>>())
        private val socket = java.net.ServerSocket(0, 50, java.net.InetAddress.getLoopbackAddress())
        val url = "http://127.0.0.1:${socket.localPort}"
        private val png = java.io.ByteArrayOutputStream().also { FakeTiles().load(listOf(MapTiles.Tile(1, 0, 0))).values.first().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        init { Thread { runCatching { while (true) socket.accept().use { c ->
            val lines = c.getInputStream().bufferedReader().let { r -> generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.toList() }
            asked += lines.first().split(" ")[1] to (lines.firstOrNull { it.startsWith("User-Agent:", true) }?.substringAfter(":")?.trim() ?: "")
            c.getOutputStream().apply { write("HTTP/1.1 $status\r\nContent-Type: image/png\r\nCache-Control: max-age=604800\r\nContent-Length: ${png.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(png); flush() }
        } } }.apply { isDaemon = true; start() } }
        override fun close() = socket.close()
    }

    @Test fun loadsOnceWithOurNameAndReportsFailure() {
        val before = MapTiles.base
        try {
            val tiles = listOf(MapTiles.Tile(12, 100, 200), MapTiles.Tile(12, 101, 200), MapTiles.Tile(12, 100, 201))
            Server().use { srv ->
                MapTiles.base = srv.url
                assertEquals(tiles.toSet(), MapTiles.online(ctx).load(tiles).keys)
                assertFalse(MapTiles.failed.value)
                assertEquals(setOf("/12/100/200.png", "/12/101/200.png", "/12/100/201.png"), srv.asked.map { it.first }.toSet())
                assertTrue(srv.asked.all { it.second.startsWith("atmeo/") })
                MapTiles.online(ctx).load(tiles)
                assertEquals("zweite Vorschau lädt nichts neu", 3, srv.asked.size)
            }
            Server("403 Forbidden").use { srv ->
                MapTiles.base = srv.url
                assertTrue(MapTiles.online(ctx).load(listOf(MapTiles.Tile(12, 300, 300))).isEmpty()); assertTrue(MapTiles.failed.value)
            }
            // Server weg (kein Netz): kein Absturz, Hinweis im Studio
            assertTrue(MapTiles.online(ctx).load(listOf(MapTiles.Tile(12, 400, 400))).isEmpty())
            assertTrue("zu viele Kacheln werden gar nicht erst geladen", MapTiles.online(ctx).load(List(60) { MapTiles.Tile(12, it, 1) }).isEmpty())
        } finally { MapTiles.base = before; MapTiles.failed.value = false }
    }
}
