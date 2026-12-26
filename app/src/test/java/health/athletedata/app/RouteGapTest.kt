package health.athletedata.app

import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Fehlt in der Aufzeichnung ein Stück (Bahnfahrt, Uhr pausiert), zählt es auf keiner Karte als gefahren. Erfundene Strecken. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RouteGapTest {
    @Before fun de() { I18n.lang = "de" }

    /** [km] Kilometer in [n] Schritten; an der Stelle [hole] springt die Aufzeichnung 12 km weiter. */
    private fun way(km: Double = 30.0, hole: Int? = 240, n: Int = 360): List<RouteShape.Point> { var x = 0.0; var y = 0.0; val lat = 50.6
        return (0..n).map { i -> val a = 0.4 + 1.1 * sin(i / 31.0) + 0.5 * sin(i / 7.0); val d = if (i == 0) 0.0 else if (i == hole) 12.0 else km / n; x += d * sin(a); y += d * cos(a)
            RouteShape.Point(lat + y / 111.2, 7.2 + x / 111.2 / cos(lat * PI / 180)) } }
    /** Dazu die Messwerte: 20 km locker, nach der Lücke 5 km hart, dann wieder locker. Die Uhr zählt nur die gefahrenen Kilometer. */
    private fun trace(n: Int = 360, hole: Int = 240): RideStream.Data { val none = List<Double?>(n + 1) { null }; val step = 30.0 / n
        return RideStream.Data(t = List(n + 1) { it * 10 }, watts = List(n + 1) { if (it in hole..hole + 60) 290.0 else 110.0 }, hr = none, cad = none, speed = none, km = List(n + 1) { (if (it >= hole) it - 1 else it) * step }, alt = List(n + 1) { 120 + 90 * sin(it / 40.0) }) }
    private fun ride(route: List<RouteShape.Point>) = ActivityShare("ride", "Sa., 12. Dez.", "Runde mit Bahnfahrt", "30,0", "km", listOf("Zeit" to "1:00 h", "Schnitt" to "30,0 km/h", "Anstieg" to "310 m"), emptyList(), emptyList(), null, "", route = route, trace = trace(), ftp = 250.0)

    @Test fun nothingIsAddedOverAGap() {
        val p = way(); val w = RouteShape.way(p)
        assertEquals(30_000.0 * 359 / 360, w.last(), 60.0); assertEquals(w[239], w[240], 0.0); assertTrue(w[241] > w[240])
        // Ohne Lücke bleibt es die einfache Summe
        val q = way(hole = null); val sum = DoubleArray(q.size); for (i in 1 until q.size) sum[i] = sum[i - 1] + RouteShape.meters(q[i - 1], q[i])
        assertArrayEquals(sum, RouteShape.way(q), 0.0); assertEquals(0, RouteShape.way(emptyList()).size)
    }

    /** „Start und Ziel weglassen“ meint gefahrene Meter: Ein Sprung kurz nach dem Losfahren verkürzt den Schutz nicht. */
    @Test fun trimmingCountsRiddenMetres() {
        val p = way(hole = 3); val t = RouteShape.trim(p, 500.0); val at = p.indexOf(t.first()); val w = RouteShape.way(p)
        assertTrue("$at", at > 3); assertTrue(w[at] >= 500 && w[at] < 600); assertEquals(w.last() - 500, w[p.indexOf(t.last())], 100.0)
    }

    @Test fun smallPictureKeepsColoursInPlace() {
        val p = way(); val d = trace()
        val stream = JSONObject().put("stream", JSONObject().put("samples", JSONArray(p.indices.map { "t=${d.t[it]} pos%.5f,%.5f ${d.watts[it]!!.toInt()}W %.3fkm".format(java.util.Locale.ROOT, p[it].lat, p[it].lng, d.km[it]!!) })))
        val m = MiniArt.of(JSONObject().put("activity", JSONObject().put("sportType", "Ride")), stream); assertEquals(MiniArt.Kind.ROUTE, m.kind)
        // Die harten 5 von 30 km liegen gleich hinter der Lücke, also zwischen zwei Dritteln und fünf Sechsteln der Strecke
        val hard = m.b.indices.filter { m.b[it] > (m.b.max() + m.b.min()) / 2 }; val n = m.b.size.toDouble()
        assertEquals(2 / 3.0, hard.first() / n, 0.03); assertEquals(5 / 6.0, hard.last() / n, 0.03); assertEquals(hard.size, hard.last() - hard.first() + 1)
    }

    @Test fun ownFileWithoutDistanceCountsRiddenKilometres() {
        val p = way(); val none = DoubleArray(p.size) { Double.NaN }
        val rows = Fit.Rows(LongArray(p.size) { 1_000_000L + it * 10 }, DoubleArray(p.size) { p[it].lat }, DoubleArray(p.size) { p[it].lng }, none, none, none, none, none, none)
        val d = Tracks.pack(Fit.Activity(1_000_000L, 3600, 30_000.0, "ride", rows))!!; assertEquals(p.size, d.n); assertEquals(29.9, d.km.last()!!.toDouble(), 0.2)
    }

    /** Bilder zum Ansehen: Kilometerzahlen und Farben passen vor und nach der Lücke. */
    @Test fun cards() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>(); val a = ride(way()); val dir = File("build/screenshots").apply { mkdirs() }
        listOf("strecke" to SharePoster.activity(ctx, a, false, 1350), "relief" to PosterCards.relief(ctx, a, false, 1350)).forEach { (n, b) ->
            assertEquals(1350, b.height); File(dir, "169_luecke_$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
