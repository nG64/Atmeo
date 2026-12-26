package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import health.athletedata.app.SharePoster.Kit
import health.athletedata.app.SharePoster.M
import health.athletedata.app.SharePoster.W
import health.athletedata.app.SharePoster.alpha
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Das Jahr als Flug durch die eigenen Strecken: Sie liegen nach Datum hintereinander, die Kamera taucht hindurch und bremst bei Höhepunkten.
 * Jede Strecke steht für sich in ähnlicher Größe; wo sie auf der Karte liegt, verrät das Bild nicht.
 */
object YearFilm {
    class Leg(val date: LocalDate, val sport: String, val km: Double, val minutes: Double, val up: Double, val way: List<RouteShape.Point>)
    class Mark(/** Stelle in den nach Datum geordneten Einheiten. */ val leg: Int, val title: String, val facts: List<String>, /** Farbe in [tints]; Rennen sind immer golden. */ val tint: Int = 0)
    class Year(val title: String, legs: List<Leg>, races: Map<LocalDate, String> = emptyMap()) { val legs = legs.sortedBy { it.date }; val marks = marks(this.legs, races) }

    /** Rennen mit Namen, dazu die herausragenden Einheiten des Jahres; jede Einheit höchstens einmal, nicht zu dicht aufeinander. */
    internal fun marks(l: List<Leg>, races: Map<LocalDate, String>): List<Mark> {
        val out = LinkedHashMap<Int, Pair<String, String?>>(); val room = maxOf(1, l.size / 24)
        fun put(i: Int?, title: String, note: String?) { if (i != null && l[i].way.size > 2 && out.size < 6 && out.keys.none { abs(it - i) < room }) out[i] = title to note }
        races.forEach { (d, name) -> put(l.indices.filter { l[it].date == d }.maxByOrNull { l[it].km }, name, t("Rennen", "Race")) }
        fun top(sport: String?, v: (Leg) -> Double) = l.indices.filter { (sport == null || l[it].sport == sport) && l[it].way.size > 2 }.takeIf { it.size >= 5 }?.maxByOrNull { v(l[it]) }
        put(top("ride") { it.km }, t("Längste Fahrt", "Longest ride"), null); put(top("run") { it.km }, t("Längster Lauf", "Longest run"), null)
        put(top(null) { it.up }?.takeIf { l[it].up >= 300 }, t("Meiste Höhenmeter", "Most climbing"), "+up")
        put(l.indices.filter { l[it].sport == "run" && l[it].km in 9.8..10.9 && l[it].minutes > 25 }.takeIf { it.size >= 3 }?.minByOrNull { l[it].minutes / l[it].km }, t("Schnellste 10 km", "Fastest 10 km"), null)
        put(l.indices.firstOrNull { l[it].sport == "ride" && l[it].km >= 100 }, t("Erste 100 km", "First 100 km"), null); put(l.indices.firstOrNull { l[it].sport == "run" && l[it].km >= 21.0 }, t("Erster Halbmarathon", "First half marathon"), null)
        return out.toSortedMap().map { (i, v) -> val x = l[i]; val s = Math.round(x.minutes).toInt()
            Mark(i, v.first, listOfNotNull(day(x.date), "${ShareReport.f1(x.km)} km", "%d:%02d h".format(s / 60, s % 60), if (v.second == "+up") "+${ShareReport.int(x.up)} m" else v.second)) }.let { all -> var k = 0; all.map { m -> if (l[m.leg].date in races) m else Mark(m.leg, m.title, m.facts, 1 + k++ % (tints.size - 1)) } }
    }
    private fun day(d: LocalDate) = d.format(DateTimeFormatter.ofPattern(t("d. MMM", "d MMM"), I18n.locale)).trimEnd('.')

    // ---------- Ablauf ----------

    // Eigene Namen: [Play] hat selbst Konstanten LEAD und HOLD, die in [Run] sonst gewinnen
    private const val APPROACH = 3.4; private const val STAY = 2.5; private const val SIGHT = 4.2; private const val FINALE = 4.2; private const val STEP = 1 / 60.0

    /** Eine Strecke auf Einheitsgröße um ihre Mitte, dazu ihr Versatz im Raum. */
    private class Sheet(val path: Path, val dx: Float, val dy: Float)

    internal class Run(val y: Year, f: Double) : Play(null, 1.0) {
        val n = y.legs.size; val cruise = (6.0 + 13.0 * (n / 90.0).coerceAtMost(1.0)) * f; val fly = cruise + y.marks.size * STAY; val end = APPROACH + fly; val total = end + FINALE
        /** Abstand, in dem eine Strecke genau passend groß erscheint. */ val near = maxOf(1.3, n * 0.055)
        private val pos: DoubleArray
        init {
            // Tempo über die Zeit: gleichmäßig, bei jedem Höhepunkt fast null; geglättet und aufsummiert zur Stelle im Jahr
            val m = (fly / STEP).toInt() + 1; var v = DoubleArray(m); val stops = y.marks.map { it.leg + 1.0 }; val v0 = (n + 1) / cruise; var at = 0.0; var i = 0
            fun ride(to: Double, k: Int) { if (k <= 0) return; val waves = maxOf(1, Math.round(k * STEP / 2.4).toInt()); val w = DoubleArray(k) { 1 + 0.55 * cos(2 * PI * waves * (it + 0.5) / k) }; val f = (to - at) / STEP / w.sum(); w.forEach { if (i < m) v[i++] = it * f } }
            stops.forEach { s -> val k = ((s - at) / v0 / STEP).toInt(); ride(s, k); repeat((STAY / STEP).toInt()) { if (i < m) v[i++] = 0.0 }; at = s }
            ride(n + 1.0, m - i)
            repeat(2) { val r = (0.24 / STEP).toInt(); val sum = DoubleArray(m + 1); for (q in 0 until m) sum[q + 1] = sum[q] + v[q]; v = DoubleArray(m) { q -> val a = maxOf(0, q - r); val b = minOf(m, q + r + 1); (sum[b] - sum[a]) / (b - a) } }
            pos = DoubleArray(m + 1); for (q in 0 until m) pos[q + 1] = pos[q] + v[q] * STEP
        }
        /** Stelle der Kamera, gezählt in Einheiten. */ var z = 0.0; private set
        /** Anflug, 0..1: Der Punkt fliegt auf das Knäuel aller Strecken zu. */ var x = 0f; private set
        /** So weit ist das Knäuel noch weg; geht am Ende im Tempo des Flugs auf. */ private val back get() = 5.2 * (1 - (0.55 * (x * x * x - 2.0 * x * x + x) + (3.0 * x * x - 2.0 * x * x * x) + 0.75 * (x * x * x - x * x)))
        /** 0..1: Kurven, Schräglage und Lichtschein des Flugs setzen ein. */ var open = 0f; private set
        /** Abstand der Einheit [i] zum Betrachter. Was weit vorn liegt, staut sich als Knäuel in der Ferne; bis zum Schluss kommt alles nur näher, nie zurück. */
        fun depth(i: Int): Double { val e = (i - z) / near; return (if (e > 0) SIGHT * (1 - exp(-e / SIGHT)) else e) + back }
        /** 0..1: Der Schluss mit allen Strecken ist da. */ var last = 0f; private set
        private fun spot(s: Double): Double { val q = (s / STEP).coerceIn(0.0, pos.size - 1.0); val a = q.toInt(); val b = minOf(a + 1, pos.size - 1); return pos[a] + (pos[b] - pos[a]) * (q - a) }
        override fun seek(s: Double) { now = s; whole = (s / total).toFloat().coerceIn(0f, 1f); z = spot(s - APPROACH) - 1.0
            x = (s / APPROACH).toFloat().coerceIn(0f, 1f); open = ease(((x - 0.30f) / 0.70f).coerceIn(0f, 1f)); last = ease(((s - end + 0.3) / 1.5).toFloat().coerceIn(0f, 1f)); at = if (last >= 1f) 1f else whole.coerceAtMost(0.99f); rest = last }
        /** Verlauf der Flugbahn an der Stelle [i], gemessen in Reisesekunden: Im Stillstand bleibt auch sie stehen. */
        private fun q(i: Double) = i * cruise / (n + 1)
        /** Die ersten Reisesekunden geht es geradeaus hinein, erst dann beginnen die Kurven. */
        private fun soft(i: Double): Double { val a = (q(i) / 3.2).coerceIn(0.0, 1.0); return a * a * (3 - 2 * a) }
        fun curveX(i: Double) = soft(i) * (0.62 * sin(q(i) * 1.15) + 0.34 * sin(q(i) * 2.2))
        fun curveY(i: Double) = -soft(i) * (0.34 * sin(q(i) * 0.95) + 0.18 * sin(q(i) * 1.9))
        /** Schräglage in Grad: in die Kurve hinein. */ fun roll() = soft(z) * (17 * cos(q(z) * 1.15) + 8 * cos(q(z) * 2.2))
        /** Gezählter Anteil der Einheit [i]. */ fun share(i: Int) = if (last > 0f) 1.0 else (z - i + 1).coerceIn(0.0, 1.0)
        /** 0..1: wie sehr der Höhepunkt [m] gerade im Vordergrund steht. */
        fun focus(m: Mark): Float { val d = abs(z - m.leg) / near; return if (last > 0f) 0f else (1.0 - ((d - 0.05) / 0.22)).coerceIn(0.0, 1.0).toFloat() }
        fun month(): LocalDate = y.legs[z.toInt().coerceIn(0, n - 1)].date
    }

    fun film(ctx: Context, y: Year, height: Int, length: FilmLength = FilmLength.NORMAL): ShareFilm { val run = Run(y, length.f); return ShareFilm(run, run.total) { p -> frame(ctx, y, p as Run, height) } }

    private val tints = intArrayOf(0xFFE8C15A.toInt(), 0xFF6FB4E8.toInt(), 0xFFB79CEB.toInt(), 0xFF63CDB9.toInt(), 0xFFE58AA4.toInt(), 0xFFA9CF6A.toInt())
    private const val LINE = 0xFFE9EEF2.toInt()

    private fun sheets(y: Year): List<Sheet?> {
        val rnd = java.util.Random(11); val mid = y.legs.filter { it.way.size > 2 }.map { l -> l.way.map { it.lat }.average() to l.way.map { it.lng }.average() }
        val lat0 = mid.map { it.first }.sorted().getOrElse(mid.size / 2) { 0.0 }; val lng0 = mid.map { it.second }.sorted().getOrElse(mid.size / 2) { 0.0 }; val k = cos(lat0 * PI / 180)
        val hot = y.marks.map { it.leg }.toSet()
        return y.legs.mapIndexed { n, l -> if (l.way.size < 3) return@mapIndexed null
            val p = if (l.way.size > 260) l.way.filterIndexed { i, _ -> i % (l.way.size / 220 + 1) == 0 } + l.way.last() else l.way; val xs = p.map { it.lng * k }; val ys = p.map { -it.lat }
            val cx = (xs.min() + xs.max()) / 2; val cy = (ys.min() + ys.max()) / 2; val ext = maxOf(xs.max() - xs.min(), ys.max() - ys.min(), 1e-5)
            // Kurze Läufe bleiben kleiner als lange Fahrten, aber gut zu sehen
            val size = if (n in hot) 1.0 else ((l.km / 60).pow(0.22)).coerceIn(0.5, 1.15); val path = Path(); p.indices.forEach { i -> val a = ((xs[i] - cx) / ext * size).toFloat(); val b = ((ys[i] - cy) / ext * size).toFloat(); if (i == 0) path.moveTo(a, b) else path.lineTo(a, b) }
            val ox = cx - lng0 * k; val oy = cy + lat0; val o = hypot(ox, oy).coerceAtLeast(1e-9); val reach = (o / ext).coerceAtMost(1.0) * 0.34; val loose = if (n in hot) 0.15 else 1.0
            Sheet(path, ((ox / o * reach + rnd.nextGaussian() * 0.13) * loose).toFloat(), ((oy / o * reach + rnd.nextGaussian() * 0.10) * loose).toFloat()) }
    }

    // ---------- Bild ----------

    /** Weichzeichner für kleine Bilder: Mittel über [r] Punkte, zweimal waagerecht und senkrecht. */
    private fun soft(b: Bitmap, r: Int): Bitmap {
        val w = b.width; val h = b.height; var a = IntArray(w * h); b.getPixels(a, 0, w, 0, 0, w, h); var o = IntArray(w * h)
        // Farben mit ihrer Deckkraft gewichten, sonst dunkeln die Ränder nach
        for (i in a.indices) { val x = a[i]; val q = x ushr 24; a[i] = (q shl 24) or (((x shr 16 and 255) * q / 255) shl 16) or (((x shr 8 and 255) * q / 255) shl 8) or ((x and 255) * q / 255) }
        fun pass(n: Int, m: Int, step: Int, line: Int) { val k = 2 * r + 1; for (y in 0 until m) { var s0 = 0; var s1 = 0; var s2 = 0; var s3 = 0
            fun at(i: Int) = if (i in 0 until n) a[y * line + i * step] else 0
            for (i in -r..r) { val x = at(i); s0 += x ushr 24; s1 += x shr 16 and 255; s2 += x shr 8 and 255; s3 += x and 255 }
            for (i in 0 until n) { o[y * line + i * step] = ((s0 / k) shl 24) or ((s1 / k) shl 16) or ((s2 / k) shl 8) or (s3 / k); val x = at(i + r + 1); val z = at(i - r); s0 += (x ushr 24) - (z ushr 24); s1 += (x shr 16 and 255) - (z shr 16 and 255); s2 += (x shr 8 and 255) - (z shr 8 and 255); s3 += (x and 255) - (z and 255) } }; val t = a; a = o; o = t }
        repeat(2) { pass(w, h, 1, w); pass(h, w, w, 1) }
        for (i in a.indices) { val x = a[i]; val q = x ushr 24; if (q > 0) { val u = { v: Int -> minOf(255, v * 255 / q) }; a[i] = (q shl 24) or (u(x shr 16 and 255) shl 16) or (u(x shr 8 and 255) shl 8) or u(x and 255) } }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(a, 0, w, 0, 0, w, h) }
    }

    private fun frame(ctx: Context, y: Year, p: Run, height: Int): Bitmap {
        @Suppress("UNCHECKED_CAST") val sheets = p.keep as? List<Sheet?> ?: sheets(y).also { p.keep = it }
        val out = p.sheet ?: Bitmap.createBitmap(W.toInt(), height, Bitmap.Config.ARGB_8888).also { p.sheet = it }
        val look = SharePoster.Look(false, "ride"); val g = Kit(ctx, out, look, height, p); val c = g.c; val story = height >= 1600
        val low = height - (if (story) 700f else 430f); val sport = y.legs[p.z.toInt().coerceIn(0, p.n - 1)].sport; val tone = look.sport(sport)
        g.fill(-1); g.p.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), intArrayOf(0xFF15191E.toInt(), 0xFF101317.toInt(), 0xFF0A0C0F.toInt()), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, height.toFloat(), g.p); g.p.shader = null

        // Strecken: hinten klein und blass, vorn groß; was vorbei ist, zieht am Betrachter vorbei
        val vx = W / 2; val vy = low * (if (story) 0.52f else 0.50f); val unit = minOf(W * 0.74f, low * 0.70f)
        // Die Strecken kommen auf ein eigenes Blatt; daraus entsteht auch der Lichtschein
        val sky = p.ground ?: Bitmap.createBitmap(W.toInt(), (low + 80f).toInt(), Bitmap.Config.ARGB_8888).also { p.ground = it }; sky.eraseColor(0); val n = android.graphics.Canvas(sky)
        val tilt = Matrix().apply { val s = 1f - p.last; val e = 150f * s; setPolyToPoly(floatArrayOf(0f, 0f, W, 0f, W, low, 0f, low), 0, floatArrayOf(e, 40f * s, W - e, 40f * s, W + e, low, -e, low), 0, 4) }; n.concat(tilt)
        val focus = y.marks.maxOfOrNull { p.focus(it) } ?: 0f; val add = PorterDuffXfermode(PorterDuff.Mode.ADD); val m = Matrix(); val whole = maxOf(1f - p.open, p.last); val crowd = (60f / p.n).coerceIn(0.45f, 1f)
        val calm = Play.ease(focus); val wild = (1f - whole) * (1f - 0.75f * calm); val roll = p.roll().toFloat() * wild; val hx = p.curveX(p.z); val hy = p.curveY(p.z)
        fun draw(i: Int, mark: Int) {
            val s = sheets[i] ?: return; val d = p.depth(i)
            // Im Flug nach Tiefe; am Anfang und Ende alle zusammen als ein Bild
            val depth = if (d > -0.86) (1 / (d + 1)).toFloat() else 0f
            var a = if (d < 0) (1f - (-d / 0.80).toFloat()).coerceIn(0f, 1f).let { it * it * 0.9f } else (1f / (1f + d * 0.75)).toFloat().pow(1.5f) * (1f - (d / 9).toFloat()).coerceIn(0f, 1f)
            var z = depth; val full = 0.74f
            if (p.last > 0f) { z = if (depth <= 0f) full * p.last.coerceAtLeast(0.001f) + (1 - p.last) * 6f else depth + (full - depth) * p.last; a += (0.40f * crowd - a) * p.last }
            // Das Knäuel in der Ferne bleibt immer sichtbar; je mehr Strecken darin liegen, desto weniger Licht braucht jede
            else if (d > 0) a = maxOf(a, 0.115f * crowd)
            if (mark >= 0) a = maxOf(a, if (d in -0.6..2.0) 0.95f * (if (d < 0) (1 + d / 0.6).toFloat() else (1 - d / 2).toFloat()) else 0f, 0.95f * p.last) else a *= 1f - 0.5f * focus
            if (a < 0.02f || z <= 0f) return
            val size = unit * z; 
            // Kurven: Was noch vorn liegt, weicht zur Seite aus; dazu dreht sich der Tunnel in die Tiefe hinein
            val bend = (1f - whole) * (if (d > 0) 1f else 0.6f); val sx = ((p.curveX(i.toDouble()) - hx) * unit * bend * z.coerceAtMost(1.4f)).toFloat(); val sy = ((p.curveY(i.toDouble()) - hy) * unit * bend * z.coerceAtMost(1.4f)).toFloat()
            val spin = roll + (d.coerceIn(-0.8, 4.0) * 17).toFloat() * (1f - p.last)
            m.reset(); m.postScale(size, size); m.postTranslate(s.dx * size + sx, s.dy * size + sy); m.postRotate(spin); m.postTranslate(vx, vy)
            val q = Path(); s.path.transform(m, q); val sp = look.sport(y.legs[i].sport)
            // Neue Strecken leuchten kurz in der Farbe der Sportart auf
            val fresh = (1f - abs(d + 0.05).toFloat() / 0.16f).coerceIn(0f, 1f) * (1f - whole); val color = if (mark >= 0) tints[mark] else Ramps.mix(LINE, sp, maxOf(fresh * 0.85f, 0.30f * whole)); val w = (if (mark >= 0) 6.5f else 3.6f) * z.coerceIn(0.5f, 3.4f)
            val hot = mark >= 0
            g.stroke(alpha(color, (a * (if (hot) 0x70 else 0x30)).toInt()), w * (if (hot) 3.4f else 3.8f)); if (hot && a > 0.2f) g.p.maskFilter = BlurMaskFilter(w * 2.6f, BlurMaskFilter.Blur.NORMAL); g.p.xfermode = add; n.drawPath(q, g.p)
            g.stroke(alpha(color, (a * (if (hot) 0xF0 else 0xE0)).toInt()), w); g.p.xfermode = if (hot) null else add; n.drawPath(q, g.p)
        }
        val hot = y.marks.withIndex().associate { it.value.leg to it.value.tint }
        for (i in p.n - 1 downTo 0) if (i !in hot) draw(i, -1)
        hot.forEach { (i, k) -> draw(i, k) }
        // Lichtschein: stark verkleinert und weich wieder vergrößert, eng und weit
        g.fill(-1); g.p.xfermode = add; g.p.isFilterBitmap = true; val dst = android.graphics.RectF(0f, 0f, W, sky.height.toFloat())
        val b1 = Bitmap.createScaledBitmap(sky, sky.width / 2, sky.height / 2, true); val b2 = Bitmap.createScaledBitmap(b1, sky.width / 4, sky.height / 4, true); val b3 = Bitmap.createScaledBitmap(b2, sky.width / 8, sky.height / 8, true); val near = soft(b3, 2); val b4 = Bitmap.createScaledBitmap(near, sky.width / 16, sky.height / 16, true); val far = soft(b4, 4)
        
        // In der Gesamtansicht liegen alle Strecken übereinander, dort genügt ein Hauch
        fun shine(b: Bitmap, f: Float) { var x = f; while (x > 0.01f) { g.p.alpha = (minOf(1f, x) * 255).toInt(); c.drawBitmap(b, null, dst, g.p); x -= 1f } }
        shine(far, 1.7f - 1.35f * whole); shine(near, 1.5f - 1.05f * whole); g.p.alpha = 0xFF; g.p.xfermode = null; c.drawBitmap(sky, 0f, 0f, g.p); listOf(b1, b2, b3, b4, near, far).forEach { it.recycle() }
        // Unten und oben weich auslaufen lassen, damit Schrift ruhig steht
        fun veil(a: Float, b: Float, x: Int, z: Int) { g.fill(-1); g.p.shader = LinearGradient(0f, a, 0f, b, x, z, Shader.TileMode.CLAMP); c.drawRect(0f, minOf(a, b), W, maxOf(a, b), g.p); g.p.shader = null }
        val base = 0xFF0C0F12.toInt(); veil(low - 210f, low + 82f, alpha(base, 0), base); veil(0f, if (story) 330f else 210f, alpha(base, 0xF0), alpha(base, 0))

        // Du selbst: Der Punkt bleibt vorn, seine Spur schwingt mit
        val here = 1f - p.last; val come = Play.ease((p.x / 0.85f).coerceAtMost(1f))
        if (here > 0.02f) { // Am Anfang kommt der Punkt groß von unten ins Bild, zieht in einem Bogen auf das Knäuel zu und bleibt dann auf seinem Platz, während es ihn umschließt
            val arc = (sin(PI * come * 1.15) * 120).toFloat() * (1f - p.open)
            val rx = vx + roll * 4.2f + (sin(p.now * 1.3) * 16).toFloat() - 190f * (1f - come) + arc; val ry = vy + low * 0.17f - abs(roll) * 0.8f + (low * 0.86f - vy - low * 0.17f) * (1f - come); val dot = 15f + 9f * (1f - come); val by = low + 10f; val bx = vx - roll * 9f + (sin(p.now * 1.3 - 1.1) * 70).toFloat() - 330f * (1f - come)
            // Spur als eine Fläche, die nach hinten breiter wird und vor der Schrift ausläuft
            val trail = Path(); val steps = 30; for (i in 0..steps) { val f = i / steps.toFloat(); val x = rx + (bx - rx) * f * f - 4f - 8f * f; val yy = ry + (by - ry) * f; if (i == 0) trail.moveTo(x, yy) else trail.lineTo(x, yy) }
            for (i in steps downTo 0) { val f = i / steps.toFloat(); trail.lineTo(rx + (bx - rx) * f * f + 4f + 8f * f, ry + (by - ry) * f) }; trail.close()
            val out1 = 1f - 0.42f * focus; g.fill(-1); g.p.shader = LinearGradient(0f, ry, 0f, ry + (by - ry) * out1, alpha(tone, (here * 255).toInt()), alpha(tone, 0), Shader.TileMode.CLAMP); c.drawPath(trail, g.p); g.p.shader = null
            g.fill(alpha(-1, (here * 0x38).toInt())); c.drawCircle(rx, ry, dot * 2, g.p); g.fill(alpha(-1, (here * 255).toInt())); c.drawCircle(rx, ry, dot, g.p) }

        // Schrift
        val top = if (story) 232f else 120f; val head = if (story) 68f else 56f
        g.text(y.title, M, top, head, look.ink, g.num)
        if (p.last < 0.5f) g.text(p.month().format(DateTimeFormatter.ofPattern("MMM", I18n.locale)).trimEnd('.').uppercase(I18n.locale), W - M, top, head, look.ink, g.num, Paint.Align.RIGHT)
        else { val f = (p.last - 0.5f) * 2; g.logo(W - M - 178f, top - 52f, 62f, alpha(look.ink, (f * 255).toInt())); g.text("atmeo", W - M, top, 50f, alpha(look.ink, (f * 255).toInt()), g.semi, Paint.Align.RIGHT) }
        y.marks.forEach { k -> val f = p.focus(k); if (f <= 0f) return@forEach; val a = (f * 255).toInt(); val color = tints[k.tint]; val ty = low - (if (story) 44f else 40f)
            var size = 82f; val title = k.title.uppercase(I18n.locale); while (g.width(title, size, g.num) > W - 2 * M && size > 40f) size -= 2f
            g.text(title, W / 2, ty, size, alpha(color, a), g.num, Paint.Align.CENTER, W - 2 * M)
            val z = 38f; val gap = 34f; val w = k.facts.sumOf { g.width(it, z, g.semi).toDouble() }.toFloat() + gap * (k.facts.size - 1); var x = W / 2 - w / 2
            k.facts.forEachIndexed { q, s -> x += g.text(s, x, ty + 56f, z, alpha(if (q == 0 || q == 3) color else look.ink, a), g.semi) + gap } }
        val legs = y.legs; var km = 0.0; var min = 0.0; var up = 0.0; var count = 0.0; legs.forEachIndexed { i, l -> val f = p.share(i); km += l.km * f; min += l.minutes * f; up += l.up * f; count += f }
        val y0 = low + (if (story) 104f else 84f); val big = if (story) 230f else 170f
        g.caps(t("Mein Jahr im Sport", "My year in sport"), M, y0, 27f, tone); g.value(ShareReport.int(km), "km", M - 6f, y0 + big * 0.86f, big, big * 0.36f)
        val sy = y0 + big * 0.86f + (if (story) 84f else 62f); val h = Math.round(min).toInt()
        listOf(t("Einheiten", "Sessions") to ("${Math.round(count)}" to ""), t("Zeit", "Time") to ("${h / 60}:%02d".format(h % 60) to "h"), t("Anstieg", "Ascent") to (ShareReport.int(up) to "m")).forEachIndexed { i, (n, v) -> val x = M + i * 306f; g.caps(n, x, sy, 23f); g.value(v.first, v.second, x, sy + 66f, 62f, 34f) }
        return out
    }
}
