package health.athletedata.app

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Streckenverlauf für die Teilen-Karte: GPS-Punkte aus get_activity_stream (Kanal lat,lng),
 * optional ohne die ersten und letzten 500 m (Schutz der Wohnadresse), auf eine Fläche projiziert.
 */
object RouteShape {
    data class Point(val lat: Double, val lng: Double)

    /** Liest „pos50.10000,8.20000“ aus den Zeilen des Streams. */
    fun parse(stream: JSONObject?): List<Point> {
        val arr = stream?.optJSONObject("stream")?.optJSONArray("samples") ?: return emptyList()
        val re = Regex("pos(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)")
        return (0 until arr.length()).mapNotNull { i ->
            re.find(arr.optString(i))?.let { m -> Point(m.groupValues[1].toDouble(), m.groupValues[2].toDouble()) }
        }.filter { it.lat != 0.0 || it.lng != 0.0 }
    }

    /** Entfernung in Metern (Haversine). */
    fun meters(a: Point, b: Point): Double {
        val r = 6_371_000.0
        val dLat = (b.lat - a.lat) * PI / 180; val dLng = (b.lng - a.lng) * PI / 180
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(a.lat * PI / 180) * cos(b.lat * PI / 180) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * r * asin(sqrt(h))
    }

    /**
     * Wo die Aufzeichnung springt: true an Stelle i heißt, zwischen Punkt i-1 und i fehlt ein Stück (Uhr pausiert, Bahnfahrt, kein GPS).
     * Gemessen am üblichen Abstand der Punkte, damit grob abgetastete lange Touren nicht als lückenhaft gelten.
     */
    fun gaps(points: List<Point>): BooleanArray {
        val d = DoubleArray(points.size) { if (it == 0) 0.0 else meters(points[it - 1], points[it]) }; val moved = d.filter { it > 1 }.sorted()
        if (moved.size < 20) return BooleanArray(points.size)
        val limit = maxOf(800.0, moved[moved.size / 2] * 10); return BooleanArray(points.size) { d[it] > limit }
    }

    /** Gefahrene Meter bis zu jedem Punkt. Über eine Lücke der Aufzeichnung kommt nichts dazu, damit Kilometer, Farben und der Punkt danach wieder stimmen. */
    fun way(points: List<Point>): DoubleArray {
        val gap = gaps(points); val out = DoubleArray(points.size)
        for (i in 1 until points.size) out[i] = out[i - 1] + if (gap[i]) 0.0 else meters(points[i - 1], points[i])
        return out
    }

    /** Ohne die ersten und letzten [m] Meter (entlang der Strecke). Zu kurze Strecken ergeben eine leere Liste. */
    fun trim(points: List<Point>, m: Double = 500.0): List<Point> {
        if (points.size < 3) return emptyList()
        val cum = way(points); val total = cum.last()
        if (total <= 2 * m + 200) return emptyList()
        return points.filterIndexed { i, _ -> cum[i] >= m && cum[i] <= total - m }
    }

    /** Projiziert in ein Rechteck (w × h) mit Rand, Seitenverhältnis bleibt erhalten; y wächst nach unten. */
    fun project(points: List<Point>, w: Float, h: Float, pad: Float = 0f): List<Pair<Float, Float>> {
        if (points.size < 2) return emptyList()
        val k = cos(points.map { it.lat }.average() * PI / 180)
        val xs = points.map { it.lng * k }; val ys = points.map { it.lat }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val spanX = (maxX - minX).coerceAtLeast(1e-9); val spanY = (maxY - minY).coerceAtLeast(1e-9)
        val s = min((w - 2 * pad) / spanX, (h - 2 * pad) / spanY)
        val ox = (w - spanX * s) / 2; val oy = (h - spanY * s) / 2
        return points.indices.map { i -> (ox + (xs[i] - minX) * s).toFloat() to (oy + (maxY - ys[i]) * s).toFloat() }
    }

    /** Abtastung so wählen, dass etwa 400 Punkte zurückkommen. */
    fun sampleSeconds(durationSec: Double?): Int = ((durationSec ?: 3600.0) / 400).toInt().coerceIn(3, 60)
}
