package health.athletedata.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Strecke im Raum: Lage in der Ebene, Höhe und Steigung an gleichmäßig verteilten Stellen. Reine Rechnung, ohne Zeichnen. */
class Relief private constructor(
    /** Lage in der Ebene, Mitte bei 0/0, längste Ausdehnung etwa 2. */
    val x: FloatArray, val y: FloatArray,
    /** Höhe über dem tiefsten Punkt in Metern. */
    val z: FloatArray, val slope: FloatArray, val low: Double, val high: Double,
    /** Zurückgelegter Anteil der ganzen Einheit je Stelle. */
    val way: FloatArray,
    /** Schmucklinien in derselben Ebene. */
    val ground: List<Contours.Line>, private val axis: Double,
) {
    val n get() = x.size
    val range get() = high - low
    /** Größte Steigung in Prozent über rund 400 m. */
    val steepest get() = slope.max() * 100

    class Spot(val x: Float, val y: Float, val depth: Float)

    /** Blick auf die Ebene, um [turn] Grad gedreht; eingepasst in Breite [w] und Höhe [h], Mitte bei 0/0. */
    inner class View(turn: Float, w: Float, h: Float) {
        private val c = cos(axis + turn * PI / 180).toFloat(); private val s = sin(axis + turn * PI / 180).toFloat()
        private val lift = (0.42 * (range / 160).coerceIn(0.35, 1.0)).toFloat() / range.coerceAtLeast(1.0).toFloat()
        private var k = 1f; private var ox = 0f; private var oy = 0f
        private fun raw(px: Float, py: Float, m: Float): Spot {
            val rx = px * c - py * s; val ry = px * s + py * c; val p = FAR / (FAR - ry)
            return Spot(rx * p, (ry * TILT - m * lift) * p, ry)
        }
        init {
            val all = (0 until n).flatMap { listOf(raw(x[it], y[it], z[it]), raw(x[it], y[it], 0f)) }
            val l = all.minOf { it.x }; val r = all.maxOf { it.x }; val t = all.minOf { it.y }; val b = all.maxOf { it.y }
            k = min(w / (r - l).coerceAtLeast(1e-3f), h / (b - t).coerceAtLeast(1e-3f)); ox = -(l + r) / 2; oy = -(t + b) / 2
        }
        fun at(px: Float, py: Float, m: Float = 0f): Spot { val p = raw(px, py, m); return Spot((p.x + ox) * k, (p.y + oy) * k, p.depth) }
        fun top(i: Int) = at(x[i], y[i], z[i])
        fun foot(i: Int) = at(x[i], y[i], 0f)
    }

    /** Die höchsten Kuppen, die sich deutlich abheben; höchstens [max]. */
    fun peaks(max: Int = 3): List<Int> {
        val out = mutableListOf<Int>()
        (0 until n).sortedByDescending { z[it] }.forEach { i ->
            if (out.size >= max || z[i] < range * 0.45) return@forEach
            // Zwischen zwei Kuppen muss es deutlich hinuntergehen
            if (out.all { o -> val a = minOf(i, o); val b = maxOf(i, o); (a..b).minOf { z[it] } < z[i] - range * 0.22 }) out += i
        }
        return out
    }

    companion object {
        private const val N = 460
        private const val TILT = 0.55f
        private const val FAR = 4.2f

        fun of(route: List<RouteShape.Point>, d: RideStream.Data?, fromM: Double): Relief? {
            if (d == null || route.size < 10 || !d.has(d.alt) || !d.has(d.km)) return null
            val total = d.km.lastOrNull { it != null }?.takeIf { it > 0.5 } ?: return null
            val known = d.km.indices.filter { d.km[it] != null && d.alt[it] != null }.map { d.km[it]!! to d.alt[it]!! }
            if (known.size < 20) return null
            fun alt(km: Double): Double { var i = known.binarySearchBy(km) { it.first }; if (i >= 0) return known[i].second; i = -i - 1
                if (i <= 0) return known.first().second; if (i >= known.size) return known.last().second
                val (a, u) = known[i - 1]; val (b, v) = known[i]; return u + (v - u) * ((km - a) / (b - a).coerceAtLeast(1e-9)) }
            val flat = RouteShape.project(route, 1000f, 1000f)
            val cum = DoubleArray(route.size); for (i in 1 until route.size) cum[i] = cum[i - 1] + RouteShape.meters(route[i - 1], route[i])
            val len = cum.last(); if (len < 500) return null
            var j = 0
            val pts = (0 until N).map { q -> val m = len * q / (N - 1); while (j < cum.size - 2 && cum[j + 1] < m) j++
                val f = ((m - cum[j]) / (cum[j + 1] - cum[j]).coerceAtLeast(1e-9)).toFloat().coerceIn(0f, 1f)
                Pair(flat[j].first + (flat[j + 1].first - flat[j].first) * f, flat[j].second + (flat[j + 1].second - flat[j].second) * f) }
            val way = FloatArray(N) { ((fromM + len * it / (N - 1)) / (len + 2 * fromM)).toFloat() }
            val raw = way.map { alt(it * total) }
            val h = raw.indices.map { i -> (i - 3..i + 3).mapNotNull { raw.getOrNull(it) }.average() }
            val low = h.min(); val high = h.max(); if (high - low < 15) return null
            val step = len / (N - 1); val span = maxOf(1, Math.round(200 / step).toInt())
            val slope = FloatArray(N) { i -> val a = maxOf(0, i - span); val b = minOf(N - 1, i + span); ((h[b] - h[a]) / ((b - a) * step)).toFloat() }
            // Mitte auf 0/0, längste Richtung waagrecht
            val mx = pts.map { it.first }.average().toFloat(); val my = pts.map { it.second }.average().toFloat()
            var sxx = 0.0; var syy = 0.0; var sxy = 0.0
            pts.forEach { (a, b) -> sxx += (a - mx) * (a - mx); syy += (b - my) * (b - my); sxy += (a - mx) * (b - my) }
            val axis = -0.5 * atan2(2 * sxy, sxx - syy)
            val r = pts.maxOf { maxOf(abs(it.first - mx), abs(it.second - my)) }.coerceAtLeast(1f)
            // Linien um die Strecke in einer Ebene, die nach allen Seiten übersteht
            val plane = 1440f; val u = 330f / r
            val lines = Contours.of(pts.map { (a, b) -> (a - mx) * u + plane / 2 to (b - my) * u + plane / 2 }, plane, 0f, plane)
                .map { l -> Contours.Line(FloatArray(l.pts.size) { (l.pts[it] - plane / 2) / 330f }, l.major, l.fade) }
            return Relief(FloatArray(N) { (pts[it].first - mx) / r }, FloatArray(N) { (pts[it].second - my) / r }, FloatArray(N) { (h[it] - low).toFloat() }, slope, low, high, way, lines, axis)
        }
    }
}
