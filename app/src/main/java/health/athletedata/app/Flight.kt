package health.athletedata.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/** Web-Mercator in Metern, wie ihn Kachel-Dienste benutzen. */
object Merc {
    const val R = 20037508.342789244
    fun x(lng: Double) = lng / 180 * R
    fun y(lat: Double) = ln(tan(PI / 4 + lat.coerceIn(-85.0, 85.0) * PI / 360)) / PI * R
    fun lat(y: Double) = atan(sinh(y / R * PI)) * 180 / PI
    fun lng(x: Double) = x / R * 180
    fun size(z: Int) = 2 * R / (1 shl z)
    /** Westen, Süden, Osten, Norden einer Kachel. */
    fun box(t: MapTiles.Tile): DoubleArray { val s = size(t.z); return doubleArrayOf(-R + t.x * s, R - (t.y + 1) * s, -R + (t.x + 1) * s, R - t.y * s) }
    fun tile(z: Int, x: Double, y: Double) = MapTiles.Tile(z, floor((x + R) / size(z)).toInt(), floor((R - y) / size(z)).toInt())
}

/** Höhen in Metern über einem Rechteck, aus Kacheln der Stufe [z] zusammengesetzt; außerhalb gilt der Rand. */
class Heights(val z: Int, private val x0: Int, private val y0: Int, private val cols: Int, private val rows: Int, private val tiles: List<FloatArray?>) {
    private val step = Merc.size(z) / SIZE
    private val mean = tiles.filterNotNull().flatMap { a -> (0 until a.size step 997).map { a[it] } }.average().let { if (it.isNaN()) 0f else it.toFloat() }
    private fun px(cx: Int, cy: Int): Float {
        val x = cx.coerceIn(0, cols * SIZE - 1); val y = cy.coerceIn(0, rows * SIZE - 1)
        return tiles[y / SIZE * cols + x / SIZE]?.get(y % SIZE * SIZE + x % SIZE) ?: mean
    }
    fun at(mx: Double, my: Double): Float {
        val u = (mx + Merc.R) / step - x0 * SIZE - 0.5; val v = (Merc.R - my) / step - y0 * SIZE - 0.5
        val i = floor(u).toInt(); val j = floor(v).toInt(); val f = (u - i).toFloat(); val g = (v - j).toFloat()
        return (px(i, j) * (1 - f) + px(i + 1, j) * f) * (1 - g) + (px(i, j + 1) * (1 - f) + px(i + 1, j + 1) * f) * g
    }
    companion object {
        const val SIZE = 256
        /** Kacheln, die [box] (Mercator) bedecken; so fein wie möglich, aber höchstens [max] Stück und Stufe [top]. */
        fun cover(box: DoubleArray, max: Int, top: Int): Triple<Int, List<MapTiles.Tile>, IntArray> {
            var z = top
            while (true) {
                val a = Merc.tile(z, box[0], box[3]); val b = Merc.tile(z, box[2], box[1]); val c = b.x - a.x + 1; val r = b.y - a.y + 1
                if (c * r <= max || z == 0) return Triple(z, (a.y..b.y).flatMap { y -> (a.x..b.x).map { MapTiles.Tile(z, it, y) } }, intArrayOf(a.x, a.y, c, r))
                z--
            }
        }
        fun of(box: DoubleArray, max: Int, top: Int, load: (List<MapTiles.Tile>) -> Map<MapTiles.Tile, FloatArray>): Heights {
            val (z, list, g) = cover(box, max, top); val got = load(list)
            return Heights(z, g[0], g[1], g[2], g[3], list.map { got[it] })
        }
    }
}

/**
 * Überflug über eine Strecke: Kamera hinter dem Punkt her, am Ende heraus, bis alles zu sehen ist. Reine Rechnung, ohne Zeichnen.
 * Weltpunkte in Metern: x nach Osten, y nach Norden, z nach oben, Mitte der Strecke bei 0/0.
 * [headEnd] = Bildzeile, unter der die Strecke am Ende liegen soll (darüber stehen die Werte).
 */
class Flight(route: List<RouteShape.Point>, val w: Int, val h: Int, private val headEnd: Float,
    /** Bildzeile, über der die Strecke am Ende liegen soll. */ private val foot: Float = h * 0.9f) {
    private val lat = route.map { it.lat }.average()
    /** Mercator-Meter → echte Meter an diesem Ort. */
    val k = cos(lat * PI / 180)
    private val mx = route.map { Merc.x(it.lng) }; private val my = route.map { Merc.y(it.lat) }
    val cx = (mx.min() + mx.max()) / 2; val cy = (my.min() + my.max()) / 2
    val px = FloatArray(N); val py = FloatArray(N); val pz = FloatArray(N)
    /** Länge der gezeigten Strecke in Metern, mit Lücken in der Aufzeichnung. */
    val length: Double
    /** Länge ohne die Lücken: das, was wirklich gefahren oder gelaufen und aufgezeichnet wurde. */
    val ridden: Double
    /** Liegt der Punkt in einer Lücke? Dort ist die Strecke nur überbrückt. */
    val skipped = BooleanArray(N)
    private val done = FloatArray(N)

    init {
        val cum = DoubleArray(route.size); for (i in 1 until route.size) cum[i] = cum[i - 1] + hypot(mx[i] - mx[i - 1], my[i] - my[i - 1]) * k
        length = cum.last(); var j = 0; val gap = RouteShape.gaps(route); val real = DoubleArray(route.size)
        for (i in 1 until route.size) real[i] = real[i - 1] + if (gap[i]) 0.0 else cum[i] - cum[i - 1]
        ridden = real.last()
        for (q in 0 until N) { val m = length * q / (N - 1); while (j < cum.size - 2 && cum[j + 1] < m) j++
            val f = ((m - cum[j]) / (cum[j + 1] - cum[j]).coerceAtLeast(1e-6)).coerceIn(0.0, 1.0)
            skipped[q] = gap[j + 1] && f > 0 && f < 1; done[q] = ((real[j] + (real[j + 1] - real[j]) * f) / ridden.coerceAtLeast(1e-6)).toFloat()
            px[q] = ((mx[j] + (mx[j + 1] - mx[j]) * f - cx) * k).toFloat(); py[q] = ((my[j] + (my[j + 1] - my[j]) * f - cy) * k).toFloat() }
    }

    /** Anteil des Wegs auf dem Bild (0..1, mit Lücken) → Anteil der aufgezeichneten Strecke. */
    fun real(way: Float): Float { if (way >= 1f) return 1f; val i = way.coerceAtLeast(0f) * (N - 1); val a = i.toInt().coerceAtMost(N - 2); return done[a] + (done[a + 1] - done[a]) * (i - a) }
    /** Umgekehrt: Anteil der aufgezeichneten Strecke → Stelle auf dem Bild. */
    fun spot(part: Float): Float { if (part >= 1f) return 1f; val b = done.indexOfFirst { it >= part }.coerceAtLeast(1); val s = done[b] - done[b - 1]; return (b - 1 + if (s > 0) ((part - done[b - 1]) / s).coerceIn(0f, 1f) else 1f) / (N - 1) }

    /** Flugzeit entlang der Strecke: lange Touren fliegen länger und höher. */
    val run = (9.7 + 2.4 * log2(length / 14_400)).coerceIn(7.0, 17.0)
    val seconds = LEAD + run + OUT + HOLD
    /** Abstand der Kamera beim Verfolgen. */
    private val near = (length / run * 1.55).coerceIn(750.0, 14_000.0)

    /** Brennweiten: hochkant wie bei einer Handykamera, breitere Formate sehen zur Seite mehr. */
    private val fx = when { h >= w * 1.6 -> 3.99; h > w * 1.1 -> 3.4; else -> 2.9 }
    private val fy = fx * w / h

    private var near0: Heights? = null; private var far0: Heights? = null; private var nearBox = DoubleArray(4)
    /** Überhöhung: flaches Land etwas kräftiger. */
    private var lift = 1f; private var base = 0f

    private fun blur(a: FloatArray, sigma: Double): FloatArray {
        val s = (sigma / length * N).coerceIn(1.0, N / 3.0); val r = ceil(3 * s).toInt(); val st = (s / 6).toInt().coerceAtLeast(1)
        val g = (-r..r step st).map { it to exp(-it * it / 2.0 / s / s) }
        return FloatArray(N) { i -> var v = 0.0; var c = 0.0; for ((o, e) in g) { v += a[(i + o).coerceIn(0, N - 1)] * e; c += e }; (v / c).toFloat() }
    }
    private val tx = blur(px, near * 0.11); private val ty = blur(py, near * 0.11); private var tz = FloatArray(N)
    /** Blickrichtung (0 = Norden, im Uhrzeigersinn), geglättet und ohne Sprünge. */
    private val head: FloatArray = run {
        val wide = length * 0.08; val dx = blur(px, wide); val dy = blur(py, wide); var last = 0.0; var known = false
        val raw = DoubleArray(N) { i -> val a = (i - N / 24).coerceAtLeast(0); val b = (i + N / 24).coerceAtMost(N - 1); val ex = (dx[b] - dx[a]).toDouble(); val ey = (dy[b] - dy[a]).toDouble()
            // Auf der Stelle (Wendepunkt) bleibt die Richtung, wie sie war
            if (hypot(ex, ey) > length * 0.003) { var x = atan2(ex, ey); if (known) { while (x - last > PI) x -= 2 * PI; while (x - last < -PI) x += 2 * PI }; last = x; known = true }; last }
        blur(FloatArray(N) { raw[it].toFloat() }, length * 0.05)
    }

    /** Verschiebt die Bildmitte weich zum Punkt, wenn die Strecke stark abbiegt: Er bleibt im Bild, gerade Stücke behalten den Vorausblick. */
    private val pullX = FloatArray(N); private val pullY = FloatArray(N)
    init {
        for (i in 0 until N) { val j = (i + (N * AHEAD).toInt()).coerceAtMost(N - 1); val s = sin(head[j].toDouble()); val c = cos(head[j].toDouble()); val ox = (px[i] - tx[j]).toDouble(); val oy = (py[i] - ty[j]).toDouble()
            val side = ox * c - oy * s; val deep = ox * s + oy * c
            val lim = near * (if (deep < 0) 0.3 else 0.9); val deep2 = lim * tanh(deep / lim); val wide = 0.55 * near * (1 + 0.94 * deep2 / near) / fx; val side2 = wide * tanh(side / wide)
            val ds = side - side2; val dd = deep - deep2; pullX[i] = (ds * c + dd * s).toFloat(); pullY[i] = (dd * c - ds * s).toFloat() }
        blur(pullX, near * 0.1).copyInto(pullX); blur(pullY, near * 0.1).copyInto(pullY)
    }

    /** Endblick: Richtung, Neigung und Abstand, in dem die ganze Strecke unter die Werte passt. */
    private val endHead = head[N - 1] - 1.15; private val endTilt = 0.72
    private var end = 0.0; private var mz = 0f
    /** Entferntester Streckenpunkt im Endblick: Bis dorthin muss das Land klar zu sehen sein. */
    private var last = 0.0

    init { ground(null, null) }

    /** Setzt das Gelände; ohne Höhen bleibt es flach. */
    fun ground(near: Heights?, far: Heights?) {
        near0 = near; far0 = far; nearBox = box(MARGIN * this.near); lift = 1f; base = 0f
        val raw = FloatArray(N) { height(px[it].toDouble(), py[it].toDouble()) }
        base = raw.min(); lift = if (raw.max() - raw.min() < 150) 1.6f else 1.35f
        for (i in 0 until N) pz[i] = height(px[i].toDouble(), py[i].toDouble()) + (this.near * 0.0025).toFloat()
        tz = blur(pz, this.near * 0.2); mz = (pz.min() + pz.max()) / 2
        end = this.near
        while (end < 400_000) { if (fits(place(0f, 0f, mz, endHead, endTilt, end))) break; end *= 1.03 }
        val c = place(0f, 0f, mz, endHead, endTilt, end); val p = FloatArray(3); last = (0 until N step 4).maxOf { c.at(px[it], py[it], pz[it], p)[2] }.toDouble()
    }

    /** Rechteck um die Strecke in Mercator-Metern mit [margin] echten Metern Rand. */
    fun box(margin: Double) = doubleArrayOf(mx.min() - margin / k, my.min() - margin / k, mx.max() + margin / k, my.max() + margin / k)
    val nearArea get() = box(MARGIN * near)
    val farArea get() = box(reach)
    /** So weit reicht der Blick. */
    val reach get() = maxOf(16_000 + near * 2 + end * 0.9, last * 1.35)

    /** Geländehöhe an einem Weltpunkt, überhöht und bezogen auf den tiefsten Punkt der Strecke. */
    fun height(x: Double, y: Double): Float {
        val ax = cx + x / k; val ay = cy + y / k; val n = near0; val f = far0 ?: return 0f
        val inner = minOf(ax - nearBox[0], nearBox[2] - ax, ay - nearBox[1], nearBox[3] - ay)
        val e = if (n == null) 0f else (inner / (MARGIN * near / k) * 3).coerceIn(0.0, 1.0).toFloat()
        val v = if (e >= 1f) n!!.at(ax, ay) else if (e <= 0f) f.at(ax, ay) else n!!.at(ax, ay) * e + f.at(ax, ay) * (1 - e)
        return (v - base) * lift
    }

    // ---------- Kamera ----------

    /** Kamera mit Blickrichtungen [r]echts, [u] oben, [f] vorn; Bildpunkt = Projektion mit nach unten verschobener Mitte. */
    inner class Cam(val x: Double, val y: Double, val z: Double, val r: DoubleArray, val u: DoubleArray, val f: DoubleArray, val dist: Double) {
        /** Bildpunkt (x, y) und Abstand in Blickrichtung. */
        fun at(px: Float, py: Float, pz: Float, out: FloatArray = FloatArray(3)): FloatArray {
            val a = px - x; val b = py - y; val c = pz - z; val d = a * f[0] + b * f[1] + c * f[2]; val q = d.coerceAtLeast(1.0)
            out[0] = ((1 + fx * (a * r[0] + b * r[1] + c * r[2]) / q) / 2 * w).toFloat()
            out[1] = ((1 - fy * (a * u[0] + b * u[1] + c * u[2]) / q + SHIFT) / 2 * h).toFloat(); out[2] = d.toFloat(); return out
        }
        /** Könnte die Kugel um den Punkt mit Radius [rad] im Bild sein? */
        fun sees(px: Double, py: Double, pz: Double, rad: Double): Boolean {
            val a = px - x; val b = py - y; val c = pz - z; val d = a * f[0] + b * f[1] + c * f[2]; if (d < -rad) return false
            val s = a * r[0] + b * r[1] + c * r[2]; val t = a * u[0] + b * u[1] + c * u[2]
            if (abs(s) > d / fx + rad * sqrt(1 + 1 / fx / fx)) return false
            val hi = (1 + SHIFT) / fy; val lo = (1 - SHIFT) / fy
            return t < d * hi + rad * sqrt(1 + hi * hi) && t > -d * lo - rad * sqrt(1 + lo * lo)
        }
        val fogNear get() = (6_000 + near * 1.2).let { it + dist * maxOf(0.9, (last * 1.04 - it) / end) }
        val fogFar get() = reach
        /** Spaltenweise 4×4-Matrix für die Grafikeinheit; das Bild steht darin auf dem Kopf, weil sie von unten nach oben ausliest. */
        fun matrix(): FloatArray {
            val n = dist * 0.04; val q = reach * 1.6; val dz = (q + n) / (q - n); val dw = -2 * q * n / (q - n)
            fun dot(v: DoubleArray) = v[0] * x + v[1] * y + v[2] * z
            val m = Array(4) { DoubleArray(4) }
            for (i in 0..3) { fun c(v: DoubleArray) = if (i < 3) v[i] else -dot(v)
                m[0][i] = fx * c(r); m[1][i] = SHIFT * c(f) - fy * c(u); m[2][i] = dz * c(f) + if (i == 3) dw else 0.0; m[3][i] = c(f) }
            return FloatArray(16) { m[it % 4][it / 4].toFloat() }
        }
        /** Blickrichtung durch eine Bildecke (-1..1, y nach oben). */
        fun ray(nx: Float, ny: Float) = FloatArray(3) { i -> (f[i] + r[i] * nx / fx + u[i] * (ny + SHIFT) / fy).toFloat() }
    }

    private fun place(x: Float, y: Float, z: Float, head: Double, tilt: Double, d: Double): Cam {
        val sx = sin(head); val sy = cos(head); val ex = x - sx * cos(tilt) * d; val ey = y - sy * cos(tilt) * d; var ez = z + sin(tilt) * d
        // Über Kuppen zwischen Kamera und Punkt hinweg
        for (q in 0..5) { val f = q / 6.0 * 0.7; ez = maxOf(ez, height(ex + (x - ex) * f, ey + (y - ey) * f) + d * 0.11 + (ez - z) * f) }
        val a = x - ex; val b = y - ey; val c = z - ez; val l = sqrt(a * a + b * b + c * c); val g = hypot(a, b)
        val f = doubleArrayOf(a / l, b / l, c / l); val r = doubleArrayOf(b / g, -a / g, 0.0)
        val u = doubleArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        return Cam(ex, ey, ez, r, u, f, d)
    }

    private fun fits(c: Cam): Boolean { val p = FloatArray(3)
        for (i in 0 until N step 8) { c.at(px[i], py[i], pz[i], p); if (p[2] < 1 || p[0] < w * 0.08f || p[0] > w * 0.92f || p[1] < headEnd || p[1] > foot) return false }
        return true }

    /** Anteil der Strecke (0..1), an dem der Punkt zur Sekunde [t] steht: sanft an, gleichmäßig, sanft aus. */
    fun way(t: Double): Float { val x = ((t - LEAD) / run).coerceIn(0.0, 1.0); val e = 0.09
        return (if (x < e) x * x / (2 * e * (1 - e)) else if (x > 1 - e) 1 - (1 - x) * (1 - x) / (2 * e * (1 - e)) else (x - e / 2) / (1 - e)).toFloat() }
    /** 0..1: wie weit die Kamera schon herausgezoomt ist. */
    fun out(t: Double): Double = smooth((t - LEAD - run + 0.5) / OUT)
    fun point(f: Float): FloatArray { val i = (f * (N - 1)).coerceIn(0f, N - 1.001f); val a = i.toInt(); val e = i - a; return floatArrayOf(px[a] + (px[a + 1] - px[a]) * e, py[a] + (py[a + 1] - py[a]) * e, pz[a] + (pz[a + 1] - pz[a]) * e) }

    fun cam(t: Double): Cam {
        val i = (way(t) * (N - 1) + (N * AHEAD).toInt()).coerceIn(0f, N - 1.001f); val a = i.toInt(); val e = i - a; val o = out(t)
        fun at(v: FloatArray) = v[a] + (v[a + 1] - v[a]) * e
        // Kein Stillstand am Schluss: Der Blick dreht langsam weiter und steht im letzten Bild genau auf dem Endblick
        val drift = 0.04 * (t - seconds) * o
        val head = at(head) + (endHead - at(head)) * o + drift
        val follow = near * (1 + 0.4 * (1 - smooth(t / 2.2)))
        val d = exp(ln(follow) * (1 - o) + ln(end) * o)
        // Die Mitte wandert im Takt des Abstands, sonst liefe der Punkt beim Herauszoomen aus dem Bild
        val p = (if (end > follow * 1.05) ((d - follow) / (end - follow)).coerceIn(0.0, 1.0) else o).toFloat()
        val w = (way(t) * (N - 1)).coerceIn(0f, N - 1.001f); val b = w.toInt(); fun pull(v: FloatArray) = v[b] + (v[b + 1] - v[b]) * (w - b)
        return place((at(tx) + pull(pullX)) * (1 - p), (at(ty) + pull(pullY)) * (1 - p), at(tz) * (1 - p) + mz * p, head, 0.36 * (1 - o) + endTilt * o, d)
    }

    /** Ist der Streckenpunkt [i] von der Kamera aus frei zu sehen (kein Berg davor)? */
    fun clear(c: Cam, i: Int): Boolean {
        for (q in 1..9) { val f = q / 10.0; if (height(c.x + (px[i] - c.x) * f, c.y + (py[i] - c.y) * f) > c.z + (pz[i] - c.z) * f + near * 0.004) return false }
        return true
    }

    // ---------- Kacheln ----------

    /** Welt-Rechteck einer Kachel: Westen, Süden, Osten, Norden. */
    fun world(t: MapTiles.Tile): DoubleArray { val b = Merc.box(t); return doubleArrayOf((b[0] - cx) * k, (b[1] - cy) * k, (b[2] - cx) * k, (b[3] - cy) * k) }

    fun sees(c: Cam, b: DoubleArray): Boolean { val x = (b[0] + b[2]) / 2; val y = (b[1] + b[3]) / 2; return c.sees(x, y, height(x, y).toDouble(), (b[2] - b[0]) * 0.74 + 150) }

    /**
     * Alle Kacheln, die in den Blicken [cams] vorkommen, jede so fein, wie das Bild sie braucht, und ohne Überlappung.
     * Werden es mehr als [max], sinkt die Schärfe gleichmäßig.
     */
    fun tiles(cams: List<Cam>, max: Int): List<MapTiles.Tile> {
        var fine = 0.33 * (1920.0 / h) * (2.246 / fy)
        while (true) {
            val out = ArrayList<MapTiles.Tile>()
            fun go(t: MapTiles.Tile) {
                val b = world(t); val s = b[2] - b[0]; val seen = cams.filter { sees(it, b) }; if (seen.isEmpty()) return
                var best = Double.MAX_VALUE; var want = Double.MAX_VALUE
                for (c in seen) { val x = c.x.coerceIn(b[0], b[2]); val y = c.y.coerceIn(b[1], b[3]); val d = sqrt((x - c.x) * (x - c.x) + (y - c.y) * (y - c.y) + (c.z * c.z).coerceAtLeast(1.0)); best = minOf(best, d); want = minOf(want, d * (1 + d / (near * 8 + c.dist))) }
                if (best > reach) return
                if (t.z < MAXZ && (t.z < MINZ || s > want * fine)) for (i in 0..1) for (j in 0..1) go(MapTiles.Tile(t.z + 1, t.x * 2 + i, t.y * 2 + j)) else out += t
            }
            val a = farArea; val z = ROOT; val p = Merc.tile(z, a[0], a[3]); val q = Merc.tile(z, a[2], a[1])
            for (x in p.x..q.x) for (y in p.y..q.y) go(MapTiles.Tile(z, x, y))
            if (out.size <= max || fine > 6) return out
            fine *= 1.12
        }
    }
    /** Blicke für den ganzen Film, dicht genug, dass zwischendurch keine Kachel fehlt. */
    fun cams(): List<Cam> { val n = ceil(seconds / 0.12).toInt(); return (0..n).map { cam(seconds * it / n) } }

    companion object {
        const val N = 1200
        /** So weit (Anteil der Strecke) schaut die Kamera voraus. */
        private const val AHEAD = 0.02
        const val LEAD = 0.8
        const val OUT = 2.6
        const val HOLD = 1.9
        const val MINZ = 9
        const val MAXZ = 17
        private const val ROOT = 7
        private const val MARGIN = 1.6
        /** Der Horizont liegt über, der Punkt unter der Bildmitte. */
        const val SHIFT = 0.26
        fun smooth(x: Double): Double { val v = x.coerceIn(0.0, 1.0); return v * v * v * (v * (6 * v - 15) + 10) }
    }
}
