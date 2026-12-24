package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RouteShapeTest {
    companion object {
        /** Erfundene Runde (Kreis mit Ausbuchtungen, ca. 25 km) um einen beliebigen Punkt. */
        fun loop(): List<RouteShape.Point> = (0..240).map { i ->
            val a = i / 240.0 * 2 * PI
            val r = 0.03 * (1 + 0.28 * sin(3 * a) + 0.12 * cos(5 * a + 1))
            RouteShape.Point(50.0 + r * sin(a) * 0.7, 8.0 + r * cos(a) * 1.3)
        }
    }

    @Test fun parseStream() {
        val s = JSONObject().put("stream", JSONObject().put("samples", JSONArray(listOf("t=0 pos50.10000,8.20000", "t=60 hr120", "t=120 pos50.10100,8.20200 hr130"))))
        val p = RouteShape.parse(s)
        assertEquals(2, p.size)
        assertEquals(8.202, p[1].lng, 1e-9)
    }

    @Test fun trimRemovesStartAndFinish() {
        val pts = loop()
        val t = RouteShape.trim(pts, 500.0)
        assertTrue(t.size in 200 until pts.size)
        assertTrue(RouteShape.meters(pts.first(), t.first()) >= 300)   // Start liegt nicht mehr auf dem Bild
        assertTrue(RouteShape.meters(pts.last(), t.last()) >= 300)
        // Kurze Strecken: lieber gar nichts zeigen
        assertEquals(0, RouteShape.trim(pts.take(5), 500.0).size)
    }

    @Test fun projectKeepsInsideBox() {
        val xy = RouteShape.project(loop(), 300f, 200f, 10f)
        assertTrue(xy.all { (x, y) -> x in 9.9f..290.1f && y in 9.9f..190.1f })
    }
}
