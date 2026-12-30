package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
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
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

/**
 * Das Jahr als Flug durch die eigenen Strecken: Sie liegen nach Datum hintereinander, die Kamera taucht hindurch und bremst bei Höhepunkten.
 * Jede Strecke steht für sich in ähnlicher Größe; wo sie auf der Karte liegt, verrät das Bild nicht.
 */
object YearFilm {
    class Leg(val date: LocalDate, val sport: String, val km: Double, val minutes: Double, val up: Double, val way: List<RouteShape.Point>)
    class Mark(/** Stelle in den nach Datum geordneten Einheiten. */ val leg: Int, val title: String, val facts: List<String>, /** Farbe in [tints]; Rennen sind immer golden. */ val tint: Int = 0)
    class Year(val title: String, legs: List<Leg>, races: Map<LocalDate, String> = emptyMap(), /** Zeile über den Kilometern. */ val caption: String = t("Mein Jahr im Sport", "My year in sport"),
        /** Einheiten desselben Zeitraums ohne Strecke: nicht zu sehen, aber sie zählen mit, und „Längste Fahrt“ steht nur da, wo es auch stimmt. */ val unseen: List<Leg> = emptyList(),
        /** Reicht der Zeitraum bis zum Jahresanfang? Nur dann gibt es „Erste 100 km“. */ firsts: Boolean = true,
        /** Name der Karte im Teilen-Studio. */ val name: String = t("Jahresfilm", "Year film")) { val legs = legs.sortedBy { it.date }; val marks = marks(this.legs, races, unseen, firsts)
        /** Kommt ein Rennen mit Namen vor? */ val named = marks.any { this.legs[it.leg].date in races } }

    /** Rennen mit Namen, dazu die herausragenden Einheiten des Jahres; jede Einheit höchstens einmal, nicht zu dicht aufeinander. */
    internal fun marks(l: List<Leg>, races: Map<LocalDate, String>, unseen: List<Leg> = emptyList(), firsts: Boolean = true): List<Mark> {
        val out = LinkedHashMap<Int, Pair<String, String?>>(); val room = maxOf(1, l.size / 24)
        fun put(i: Int?, title: String, note: String?) { if (i != null && l[i].way.size > 2 && out.size < 6 && out.keys.none { abs(it - i) < room }) out[i] = title to note }
        races.forEach { (d, name) -> put(l.indices.filter { l[it].date == d }.maxByOrNull { l[it].km }, name, t("Rennen", "Race")) }
        fun top(sport: String?, v: (Leg) -> Double) = l.indices.filter { (sport == null || l[it].sport == sport) && l[it].way.size > 2 }.takeIf { it.size >= 5 }?.maxByOrNull { v(l[it]) }?.takeIf { i -> unseen.none { (sport == null || it.sport == sport) && v(it) > v(l[i]) } }
        put(top("ride") { it.km }, t("Längste Fahrt", "Longest ride"), null); put(top("run") { it.km }, t("Längster Lauf", "Longest run"), null)
        put(top(null) { it.up }?.takeIf { l[it].up >= 300 }, t("Meiste Höhenmeter", "Most climbing"), "+up")
        fun ten(x: Leg) = x.sport == "run" && x.km in 9.8..10.9 && x.minutes > 25
        put(l.indices.filter { ten(l[it]) }.takeIf { it.size >= 3 }?.minByOrNull { l[it].minutes / l[it].km }?.takeIf { i -> unseen.none { ten(it) && it.minutes / it.km < l[i].minutes / l[i].km } }, t("Schnellste 10 km", "Fastest 10 km"), null)
        fun first(ok: (Leg) -> Boolean) = if (!firsts) null else l.indices.firstOrNull { ok(l[it]) }?.takeIf { i -> unseen.none { ok(it) && it.date <= l[i].date } }
        put(first { it.sport == "ride" && it.km >= 100 }, t("Erste 100 km", "First 100 km"), null); put(first { it.sport == "run" && it.km >= 21.0 }, t("Erster Halbmarathon", "First half marathon"), null)
        return out.toSortedMap().map { (i, v) -> val x = l[i]; val s = Math.round(x.minutes).toInt()
            Mark(i, v.first, listOfNotNull(day(x.date), "${ShareReport.f1(x.km)} km", "%d:%02d h".format(s / 60, s % 60), if (v.second == "+up") "+${ShareReport.int(x.up)} m" else v.second)) }.let { all -> var k = 0; all.map { m -> if (l[m.leg].date in races) m else Mark(m.leg, m.title, m.facts, 1 + k++ % (tints.size - 1)) } }
    }
    private fun day(d: LocalDate) = d.format(DateTimeFormatter.ofPattern(t("d. MMM", "d MMM"), I18n.locale)).trimEnd('.')

    // ---------- Ablauf ----------

    // Eigene Namen: [Play] hat selbst Konstanten LEAD und HOLD, die in [Run] sonst gewinnen
    private const val APPROACH = 3.0; private const val AWAY = 3.4; private const val SIGHT = 4.2; private const val RISE = 3.2; private const val FINALE = 4.6; private const val STEP = 1 / 60.0; /** Größe im Schlussbild. */ private const val FULL = 0.74

    /** Eine Strecke auf Einheitsgröße um ihre Mitte, dazu ihr Versatz im Raum. */
    private class Sheet(val path: Path, /** Weniger Punkte, für die Ferne. */ val rough: Path, val dx: Float, val dy: Float, /** Nur bei Höhepunkten: der Weg, den der Punkt abfährt. */ val lap: Lap?)
    /** Ein Weg zum Abfahren: die Linie selbst und, etwas geglättet, die Stellen des Punkts bei gleichen Abständen. */
    private class Lap(path: Path) {
        private val m = PathMeasure(path, false); private val long = m.length; private val x: FloatArray; private val y: FloatArray
        init { val a = FloatArray(PARTS + 1); val b = FloatArray(PARTS + 1); val q = FloatArray(2); for (i in 0..PARTS) { m.getPosTan(long * i / PARTS, q, null); a[i] = q[0]; b[i] = q[1] }
            fun calm(v: FloatArray) = FloatArray(v.size) { i -> val r = minOf(5, i, v.lastIndex - i); var s = 0f; for (j in i - r..i + r) s += v[j]; s / (2 * r + 1) }
            x = calm(a); y = calm(b) }
        fun at(f: Float, out: FloatArray) { val q = f.coerceIn(0f, 1f) * PARTS; val i = q.toInt().coerceAtMost(PARTS - 1); out[0] = x[i] + (x[i + 1] - x[i]) * (q - i); out[1] = y[i] + (y[i + 1] - y[i]) * (q - i) }
        /** Das Stück von [a] bis [b], beides 0..1. */ fun part(a: Float, b: Float) = Path().also { m.getSegment(long * a.coerceIn(0f, 1f), long * b.coerceIn(0f, 1f), it, true) }
        private companion object { const val PARTS = 400 }
    }

    internal class Run(val y: Year, f: Double) : Play(null, 1.0) {
        val n = y.legs.size; private val cruise = (6.0 + 13.0 * (n / 90.0).coerceAtMost(1.0)) * f
        /** Abstand, in dem eine Strecke genau passend groß erscheint. */ val near = maxOf(1.3, n * 0.055)
        /** So lange dauert ein Höhepunkt samt Bremsen und Anfahren. */ private val stay = if (y.marks.size > 4) 2.9 else 3.4
        /** Übliches Tempo zwischen den Höhepunkten, in Tiefe je Sekunde. */ val pace = n / cruise / near
        private val pos: DoubleArray; /** Mitte jedes Höhepunkts in Sekunden. */ private val mid = DoubleArray(y.marks.size); /** Tempo zu Beginn, in Tiefe je Sekunde. */ private val entry: Double
        /** Die letzte Strecke ist erreicht. */ val end: Double; /** Das ganze Jahr taucht vorn auf. */ private val rise: Double; val total: Double
        init {
            // Tempo über die Zeit: ruhige Wellen, bei jedem Höhepunkt nur noch ein langsames Gleiten; kräftig geglättet und aufsummiert zur Stelle im Jahr
            val raw = ArrayList<Double>(); val v0 = n / cruise; val glide = 0.035 * near * stay / 2; var at = 0.0
            fun ride(to: Double) { if (to <= at) return; val k = maxOf(1, Math.round((to - at) / v0 / STEP).toInt()); val waves = maxOf(1, Math.round(k * STEP / 3.0).toInt()); val w = DoubleArray(k) { 1 - 0.35 * cos(2 * PI * waves * (it + 0.5) / k) }; val g = (to - at) / STEP / w.sum(); w.forEach { raw += it * g }; at = to }
            y.marks.forEachIndexed { i, m -> val s = m.leg + 1.0; val h = minOf(glide, s - at); ride(s - h); val k = (stay / STEP).toInt(); mid[i] = APPROACH + (raw.size + k / 2.0) * STEP; repeat(k) { raw += 2 * h / k / STEP }; at = s + h }
            // Nach der letzten Strecke geht es im selben Tempo weiter, bis alle am Betrachter vorbei sind
            ride(n + 1.05 * near)
            val r = (0.35 / STEP).toInt(); val pad = 3 * r + 1; val first = raw.first(); var v = DoubleArray(raw.size + 2 * pad) { raw[(it - pad).coerceIn(0, raw.lastIndex)] }
            repeat(3) { val sum = DoubleArray(v.size + 1); for (q in v.indices) sum[q + 1] = sum[q] + v[q]; v = DoubleArray(v.size) { q -> val a = maxOf(0, q - r); val b = minOf(v.size, q + r + 1); (sum[b] - sum[a]) / (b - a) } }
            pos = DoubleArray(raw.size + 1); pos[0] = (0 until pad).sumOf { v[it] - first } * STEP; for (q in raw.indices) pos[q + 1] = pos[q] + v[q + pad] * STEP
            // Das Glätten verschiebt den Anfang etwas; bis zum ersten Höhepunkt wird das ausgeglichen, damit der Film bei null beginnt und immer vorwärts geht
            val turn = minOf(1.2 / STEP, raw.size - 1.0, ((mid.firstOrNull() ?: 1e9) - APPROACH) / STEP).toInt().coerceAtLeast(1); val from = pos[0]; val fit = pos[turn] / (pos[turn] - from).coerceAtLeast(1e-9); for (q in 0 until turn) pos[q] = (pos[q] - from) * fit
            entry = v[pad] / near; val done = mid.lastOrNull()?.let { it + stay / 2 } ?: 0.0
            end = maxOf(APPROACH + pos.indexOfFirst { it >= n - 1e-6 }.let { if (it < 0) pos.lastIndex else it } * STEP, done); rise = maxOf(end - 1.2, done - 0.4); total = maxOf(end, rise + 1.2) + FINALE
        }
        /** Stelle der Kamera, gezählt in Einheiten. */ var z = 0.0; private set
        /** Anflug, 0..1: Der Punkt fliegt auf das Knäuel aller Strecken zu. */ var x = 0f; private set
        /** So weit ist das Knäuel noch weg. Es wächst von Anfang an gleichmäßig und geht am Ende im Tempo des Flugs auf. */
        private val back: Double get() { val q = x.toDouble(); val l = ln(1 + AWAY); return exp(l * (2 * q * q * q - 3 * q * q + 1) - 0.8 * l * (q * q * q - 2 * q * q + q) - (entry * APPROACH).coerceAtMost(3 * l) * (q * q * q - q * q)).coerceAtLeast(1.0) - 1 }
        /** 0..1: Kurven, Schräglage und Lichtschein des Flugs setzen ein. */ var open = 0f; private set
        /** Abstand der Einheit [i] zum Betrachter. Was weit vorn liegt, staut sich als Knäuel in der Ferne; alles kommt nur näher, nie zurück. */
        fun depth(i: Int): Double { val e = (i - z) / near; return (if (e > 0) SIGHT * (1 - exp(-e / SIGHT)) else e) + back }
        /** Größe des ganzen Jahres, das zum Schluss von vorn herankommt; am Ende [FULL]. */ var goal = 0.0; private set
        /** 0..1: so deutlich ist es schon zu sehen. */ var dawn = 0f; private set
        /** 0..1: Der Schluss mit allen Strecken ist da. */ var last = 0f; private set
        /** 0..1: Der Punkt taucht in das Jahr ein. */ var dive = 0f; private set
        private fun spot(s: Double): Double { val q = (s / STEP).coerceIn(0.0, pos.size - 1.0); val a = q.toInt(); val b = minOf(a + 1, pos.size - 1); return pos[a] + (pos[b] - pos[a]) * (q - a) }
        private fun ramp(s: Double, from: Double, long: Double) = ease(((s - from) / long).toFloat().coerceIn(0f, 1f))
        override fun seek(s: Double) { now = s; whole = (s / total).toFloat().coerceIn(0f, 1f); z = spot(s - APPROACH) - 1.0
            x = (s / APPROACH).toFloat().coerceIn(0f, 1f); open = ease(((x - 0.30f) / 0.70f).coerceIn(0f, 1f)); last = ramp(s, end + 0.1, 1.6); dive = ramp(s, end - 0.2, 1.3); dawn = ramp(s, rise, 1.0)
            // Kommt zügig heran, bremst sehr weich und schiebt sich bis fast zum Ende noch unmerklich weiter
            val q = ((s - rise) / RISE).coerceIn(0.0, 1.0); val far = (1 - q).pow(3) * (1 + 3 * q); val u = 1 - ((s - rise) / (total - 0.8 - rise)).coerceIn(0.0, 1.0); goal = FULL * exp(-far * ln((1 + SIGHT) * FULL)) * (1 - 0.03 * u * u)
            at = if (last >= 1f) 1f else whole.coerceAtMost(0.99f); rest = last }
        /** Verlauf der Flugbahn an der Stelle [i], gemessen in Reisesekunden: Wird der Flug langsam, wird auch sie langsam. */
        private fun q(i: Double) = i * cruise / (n + 1)
        /** Die ersten Reisesekunden geht es geradeaus hinein, erst dann beginnen die Kurven. */
        private fun soft(i: Double): Double { val a = (q(i) / 3.2).coerceIn(0.0, 1.0); return a * a * (3 - 2 * a) }
        fun curveX(i: Double) = soft(i) * (0.62 * sin(q(i) * 1.15) + 0.34 * sin(q(i) * 2.2))
        fun curveY(i: Double) = -soft(i) * (0.34 * sin(q(i) * 0.95) + 0.18 * sin(q(i) * 1.9))
        /** Schräglage in Grad: in die Kurve hinein. */ fun roll() = soft(z) * (17 * cos(q(z) * 1.15) + 8 * cos(q(z) * 2.2))
        /** Anteil des Höhepunkts [k], den der Punkt schon abgefahren ist: zügig, an beiden Enden weich. */
        fun lap(k: Int): Float { val q = ((now - mid[k] + stay / 2 - 0.55) / (stay - 1.05)).coerceIn(0.0, 1.0); val r = 0.16; val w = 1 / (1 - r); return (w * (if (q < r) q * q / (2 * r) else if (q > 1 - r) 1 - r - (1 - q) * (1 - q) / (2 * r) else q - r / 2)).toFloat().coerceIn(0f, 1f) }
        /** 0..1: Der Punkt ist auf der Strecke des Höhepunkts [k] statt auf seinem Platz im Flug. */
        fun ride(k: Int): Float { val a = mid[k] - stay / 2 + 0.55; val b = mid[k] + stay / 2 - 0.5; return ramp(now, a - 0.6, 0.6) * (1f - ramp(now, b, 0.6)) }
        /** 0..1: wie ruhig der Flug wegen eines Höhepunkts gerade ist. */
        fun calm(): Float = mid.maxOfOrNull { ease((1 - (abs(now - it) - (stay / 2 - 0.7)) / 1.1).toFloat().coerceIn(0f, 1f)) } ?: 0f
        private val slot = y.marks.withIndex().associate { it.value.leg to it.index }
        /** Gezählter Anteil der Einheit [i]; ein Höhepunkt zählt mit, während der Punkt ihn abfährt. */
        fun share(i: Int) = if (last > 0f) 1.0 else slot[i]?.let { lap(it).toDouble() } ?: (z - i + 1).coerceIn(0.0, 1.0)
        /** 0..1: wie sehr der Höhepunkt [m] gerade im Vordergrund steht. */
        fun focus(m: Mark): Float { val k = slot[m.leg] ?: return 0f; return ease((1 - (abs(now - mid[k]) - (stay / 2 - 0.65)) / 0.55).toFloat().coerceIn(0f, 1f)) }
        fun month(): LocalDate = y.legs[(z + 0.5).toInt().coerceIn(0, n - 1)].date
        /** Farbe der Sportart rund um die Kamera; sie geht weich über, statt bei jeder Einheit umzuspringen. */
        fun tone(color: (String) -> Int): Int {
            val r = maxOf(1.5, near * 0.7); val w = HashMap<String, Double>(); val a = (z - 3 * r).toInt().coerceIn(0, n - 1); val b = (z + 3 * r).toInt().coerceIn(0, n - 1)
            for (i in a..b) { val d = (i - z) / r; val s = y.legs[i].sport; w[s] = (w[s] ?: 0.0) + exp(-d * d) + 1e-9 }
            val sum = w.values.sum(); var cr = 0.0; var cg = 0.0; var cb = 0.0; var all = 0.0
            // Die häufigste Sportart setzt sich durch, damit keine Mischfarbe stehen bleibt
            w.forEach { (s, v) -> val f = (v / sum).pow(6); val c = color(s); cr += (c shr 16 and 255) * f; cg += (c shr 8 and 255) * f; cb += (c and 255) * f; all += f }
            val mix = (0xFF shl 24) or (Math.round(cr / all).toInt() shl 16) or (Math.round(cg / all).toInt() shl 8) or Math.round(cb / all).toInt()
            return y.marks.fold(mix) { c, m -> val f = focus(m); if (f > 0f) Ramps.mix(c, color(y.legs[m.leg].sport), f) else c }
        }
    }

    /** Weniger Strecken ergeben keinen Flug. */ const val LEAST = 5
    fun film(ctx: Context, y: Year, height: Int, length: FilmLength = FilmLength.NORMAL, /** Eigene Zeile über den Kilometern. */ caption: String? = null): ShareFilm { val run = Run(y, length.f); return ShareFilm(run, run.total, close = { free(run) }) { p -> frame(ctx, y, p as Run, height, caption ?: y.caption) } }
    /** Das Schlussbild mit allen Strecken. */
    fun picture(ctx: Context, y: Year, height: Int, caption: String? = null): Bitmap = film(ctx, y, height, caption = caption).let { it.play.seek(it.seconds); it.draw(it.play).also { _ -> it.close() } }
    /** Gibt die Zeichenflächen zurück, das zuletzt gezeichnete Bild bleibt. */
    private fun free(p: Run) { (p.keep as? Desk)?.lanes?.forEach { it.sky.recycle(); it.mist.recycle() }; p.keep = null }

    private val tints = intArrayOf(0xFFE8C15A.toInt(), 0xFF6FB4E8.toInt(), 0xFFB79CEB.toInt(), 0xFF63CDB9.toInt(), 0xFFE58AA4.toInt(), 0xFFA9CF6A.toInt())
    /** Schein der Höhepunkte im Schlussbild: Breite, Weichheit, Helligkeit. */ private val GLOW = listOf(Triple(2.2f, 2.4f, 0x5C), Triple(4.5f, 7f, 0x38))
    private const val LINE = 0xFFE9EEF2.toInt()

    private fun sheets(y: Year): List<Sheet?> {
        val rnd = java.util.Random(11); val mid = y.legs.filter { it.way.size > 2 }.map { l -> l.way.map { it.lat }.average() to l.way.map { it.lng }.average() }
        val lat0 = mid.map { it.first }.sorted().getOrElse(mid.size / 2) { 0.0 }; val lng0 = mid.map { it.second }.sorted().getOrElse(mid.size / 2) { 0.0 }; val k = cos(lat0 * PI / 180)
        val hot = y.marks.map { it.leg }.toSet()
        return y.legs.mapIndexed { n, l -> if (l.way.size < 3) return@mapIndexed null
            val p = if (l.way.size > 260) l.way.filterIndexed { i, _ -> i % (l.way.size / 220 + 1) == 0 } + l.way.last() else l.way; val xs = p.map { it.lng * k }; val ys = p.map { -it.lat }
            val cx = (xs.min() + xs.max()) / 2; val cy = (ys.min() + ys.max()) / 2; val ext = maxOf(xs.max() - xs.min(), ys.max() - ys.min(), 1e-5)
            // Kurze Läufe bleiben kleiner als lange Fahrten, aber gut zu sehen
            val size = if (n in hot) 0.92 else ((l.km / 60).pow(0.22)).coerceIn(0.5, 1.15); val xy = p.indices.map { i -> ((xs[i] - cx) / ext * size).toFloat() to ((ys[i] - cy) / ext * size).toFloat() }
            val ox = cx - lng0 * k; val oy = cy + lat0; val o = hypot(ox, oy).coerceAtLeast(1e-9); val reach = (o / ext).coerceAtMost(1.0) * 0.34; val loose = if (n in hot) 0.15 else 1.0
            val fine = round(thin(xy, 0.0006f)); Sheet(fine, path(thin(xy, 0.0024f)), ((ox / o * reach + rnd.nextGaussian() * 0.13) * loose).toFloat(), ((oy / o * reach + rnd.nextGaussian() * 0.10) * loose).toFloat(), if (n in hot) Lap(fine) else null) }
    }

    private fun path(p: List<Pair<Float, Float>>) = Path().apply { p.forEachIndexed { i, (a, b) -> if (i == 0) moveTo(a, b) else lineTo(a, b) } }
    /** Wie [path], nur mit gerundeten Ecken: Aus der Nähe wirkt die Linie sonst eckig. */
    private fun round(p: List<Pair<Float, Float>>) = Path().apply { moveTo(p[0].first, p[0].second)
        for (i in 1 until p.lastIndex) { val (x, y) = p[i]; fun near(q: Pair<Float, Float>): Pair<Float, Float> { val dx = q.first - x; val dy = q.second - y; val f = (0.012f / hypot(dx, dy).coerceAtLeast(1e-6f)).coerceAtMost(0.5f); return x + dx * f to y + dy * f }
            val a = near(p[i - 1]); val b = near(p[i + 1]); lineTo(a.first, a.second); quadTo(x, y, b.first, b.second) }
        lineTo(p.last().first, p.last().second) }
    /** Lässt Punkte weg, die weniger als [eps] neben der geraden Verbindung liegen; Anfang und Ende bleiben. */
    internal fun thin(p: List<Pair<Float, Float>>, eps: Float): List<Pair<Float, Float>> {
        if (p.size < 3) return p; val keep = BooleanArray(p.size); keep[0] = true; keep[p.lastIndex] = true; val todo = ArrayDeque(listOf(0 to p.lastIndex))
        while (todo.isNotEmpty()) { val (a, b) = todo.removeLast(); val (ax, ay) = p[a]; val dx = p[b].first - ax; val dy = p[b].second - ay; val l = dx * dx + dy * dy; var far = eps * eps; var at = -1
            for (i in a + 1 until b) { val x = p[i].first - ax; val y = p[i].second - ay; val f = if (l > 0) ((x * dx + y * dy) / l).coerceIn(0f, 1f) else 0f; val u = x - f * dx; val v = y - f * dy; val d = u * u + v * v; if (d > far) { far = d; at = i } }
            if (at > 0) { keep[at] = true; todo.add(a to at); todo.add(at to b) } }
        return p.filterIndexed { i, _ -> keep[i] }
    }

    // ---------- Bild ----------

    /** Eigene Zeichenflächen je Kern: Linien in voller, ihre Lichthöfe in halber Größe. */
    private class Lane(w: Int, h: Int) {
        val sky: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val mist: Bitmap = Bitmap.createBitmap(w / 2, h / 2, Bitmap.Config.ARGB_8888)
        val a = Canvas(sky); val b = Canvas(mist); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; val m = Matrix(); val q = Path()
        fun open(tilt: Matrix) { sky.eraseColor(0); mist.eraseColor(0); a.save(); a.concat(tilt); b.save(); b.scale(0.5f, 0.5f); b.concat(tilt) }
        fun shut() { a.restore(); b.restore() }
    }
    private class Desk(val sheets: List<Sheet?>, val lanes: List<Lane>)
    private val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    /** Helfer beim Zeichnen; gehen von selbst, wenn nichts mehr zu tun ist. */
    private val crew by lazy { java.util.concurrent.ThreadPoolExecutor(3, 3, 5, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { Thread(it, "jahresfilm").apply { isDaemon = true } }.apply { allowCoreThreadTimeOut(true) } }

    /** Weichzeichner für kleine Bilder: Mittel über [r] Punkte, zweimal waagerecht und senkrecht; Farben sind schon mit der Deckkraft gewichtet. */
    private fun soft(p: IntArray, w: Int, h: Int, r: Int): IntArray {
        var a = p; var o = IntArray(w * h)
        fun pass(n: Int, m: Int, step: Int, line: Int) { val k = 2 * r + 1; for (y in 0 until m) { var s1 = 0; var s2 = 0; var s3 = 0
            fun at(i: Int) = if (i in 0 until n) a[y * line + i * step] else 0
            for (i in -r..r) { val x = at(i); s1 += x shr 16 and 255; s2 += x shr 8 and 255; s3 += x and 255 }
            for (i in 0 until n) { o[y * line + i * step] = ((s1 / k) shl 16) or ((s2 / k) shl 8) or (s3 / k); val x = at(i + r + 1); val z = at(i - r); s1 += (x shr 16 and 255) - (z shr 16 and 255); s2 += (x shr 8 and 255) - (z shr 8 and 255); s3 += (x and 255) - (z and 255) } }; val t = a; a = o; o = t }
        repeat(2) { pass(w, h, 1, w); pass(h, w, w, 1) }
        return a
    }

    /** Lichtschein aus dem verkleinerten Bild [b]: enger Schein mal [tight] plus weiter Schein mal [wide], als undurchsichtiges Bild zum Aufaddieren. Farbiges leuchtet um [vivid] stärker als Weißes. */
    private fun bloom(b: Bitmap, tight: Float, wide: Float, vivid: Float): Bitmap {
        val w = b.width; val h = b.height; val a = IntArray(w * h); b.getPixels(a, 0, w, 0, 0, w, h)
        for (i in a.indices) { val x = a[i]; val q = x ushr 24; a[i] = (((x shr 16 and 255) * q / 255) shl 16) or (((x shr 8 and 255) * q / 255) shl 8) or ((x and 255) * q / 255) }
        val near = soft(a, w, h, 2); val w2 = w / 2; val h2 = h / 2; val half = IntArray(w2 * h2) { i -> val o = (i / w2) * 2 * w + (i % w2) * 2; var v = 0; for (s in intArrayOf(16, 8, 0)) v = v or (((near[o] shr s and 255) + (near[o + 1] shr s and 255) + (near[o + w] shr s and 255) + (near[o + w + 1] shr s and 255)) / 4 shl s); v }
        val far = soft(half, w2, h2, 4); val out = IntArray(w * h)
        for (y in 0 until h) { val v = ((y + 0.5f) / 2 - 0.5f).coerceIn(0f, h2 - 1f); val y0 = v.toInt(); val y1 = minOf(y0 + 1, h2 - 1); val fy = v - y0
            for (x in 0 until w) { val u = ((x + 0.5f) / 2 - 0.5f).coerceIn(0f, w2 - 1f); val x0 = u.toInt(); val x1 = minOf(x0 + 1, w2 - 1); val fx = u - x0; val k = y * w + x
                val a0 = far[y0 * w2 + x0]; val a1 = far[y0 * w2 + x1]; val b0 = far[y1 * w2 + x0]; val b1 = far[y1 * w2 + x1]; 
                fun at(s: Int): Float { val f = ((a0 shr s and 255) * (1 - fx) + (a1 shr s and 255) * fx) * (1 - fy) + ((b0 shr s and 255) * (1 - fx) + (b1 shr s and 255) * fx) * fy; return (near[k] shr s and 255) * tight + f * wide }
                val r = at(16); val g = at(8); val q = at(0); val top = maxOf(r, g, q); val sat = if (top < 1f) 0f else (top - minOf(r, g, q)) / top
                // Kräftiger und zugleich satter, damit der Schein farbig bleibt und nicht ins Weiße kippt
                val m = 1f + vivid * sat; val deep = 0.35f * sat; fun up(v: Float) = minOf(255, ((v - (top - v) * deep).coerceAtLeast(0f) * m + 0.5f).toInt())
                val c = (0xFF shl 24) or (up(r) shl 16) or (up(g) shl 8) or up(q)
                out[k] = c } }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(out, 0, w, 0, 0, w, h) }
    }

    private fun frame(ctx: Context, y: Year, p: Run, height: Int, caption: String): Bitmap {
        val out = p.sheet ?: Bitmap.createBitmap(W.toInt(), height, Bitmap.Config.ARGB_8888).also { p.sheet = it }
        val look = SharePoster.Look(false, "ride"); val g = Kit(ctx, out, look, height, p); val c = g.c; val story = height >= 1600
        val low = height - (if (story) 700f else 430f); val tone = p.tone(look::sport)
        g.fill(-1); g.p.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), intArrayOf(0xFF15191E.toInt(), 0xFF101317.toInt(), 0xFF0A0C0F.toInt()), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, height.toFloat(), g.p); g.p.shader = null

        // Strecken: hinten klein und blass, vorn groß; was vorbei ist, zieht am Betrachter vorbei
        val vx = W / 2; val vy = low * (if (story) 0.52f else 0.50f); val unit = minOf(W * 0.74f, low * 0.70f)
        // Die Strecken kommen auf ein eigenes Blatt; daraus entsteht auch der Lichtschein
        val desk = p.keep as? Desk ?: Desk(sheets(y), List(if (y.legs.size < 12) 1 else cores) { Lane(W.toInt(), (low + 80f).toInt() / 2 * 2) }).also { p.keep = it }; val sheets = desk.sheets
        val tilt = Matrix().apply { val s = 1f - p.last; val e = 150f * s; setPolyToPoly(floatArrayOf(0f, 0f, W, 0f, W, low, 0f, low), 0, floatArrayOf(e, 40f * s, W - e, 40f * s, W + e, low, -e, low), 0, 4) }
        val focus = y.marks.maxOfOrNull { p.focus(it) } ?: 0f; val add = PorterDuffXfermode(PorterDuff.Mode.ADD); val whole = maxOf(1f - p.open, p.last); val crowd = (60f / p.n).coerceIn(0.45f, 1f)
        // Im Schlussbild liegt alles übereinander: je mehr Strecken und je kleiner die Fläche, desto weniger Licht je Linie
        val dense = (60f / p.n).coerceIn(0.15f, 1f) * (unit / (W * 0.74f)).coerceIn(0.5f, 1f)
        val calm = p.calm(); val wild = (1f - whole) * (1f - 0.75f * calm); val roll = p.roll().toFloat() * wild; val hx = p.curveX(p.z); val hy = p.curveY(p.z)
        // Bei sehr vielen Einheiten reicht in der Ferne jede zweite oder dritte
        val step = Math.round(p.n / 130f).coerceAtLeast(1)
        /** Legt eine Strecke im Flug an ihre Stelle: Was noch vorn liegt, weicht in der Kurve zur Seite aus; dazu dreht sich der Tunnel in die Tiefe hinein. */
        fun lay(m: Matrix, s: Sheet, i: Int, d: Double, z: Float) {
            val size = unit * z; val bend = (1f - whole) * (if (d > 0) 1f else 0.6f + 0.4f * (1 + d / 0.3).toFloat().coerceIn(0f, 1f)); val k = unit * bend * z.coerceAtMost(1.4f)
            m.reset(); m.postScale(size, size); m.postTranslate(s.dx * size + ((p.curveX(i.toDouble()) - hx) * k).toFloat(), s.dy * size + ((p.curveY(i.toDouble()) - hy) * k).toFloat())
            m.postRotate(roll + (d.coerceIn(-0.8, 4.0) * 17).toFloat() * (1f - p.last)); m.postTranslate(vx, vy)
        }
        /** Eine Linie mit ihrem Lichthof; [a] ist die Helligkeit, [z] die Größe. */
        fun line(v: Lane, path: Path, color: Int, a: Float, z: Float, hot: Boolean, /** 0..1: wie farbig sie gerade leuchtet. */ shine: Float = 0f, /** 0..1: wie hell der Kern eines Höhepunkts ist. */ core: Float = 1f) {
            val w = (if (hot) 6.5f else 3.6f) * z.coerceIn(0.5f, 3.4f); val g2 = v.p; path.transform(v.m, v.q)
            val blur = w * (if (hot) 3.6f else 2.4f * shine)
            g2.color = alpha(color, (a * (if (hot) (0x60 + 0x48 * core).toInt() else 0x30 + (0x50 * shine).toInt())).toInt()); g2.strokeWidth = w * (if (hot) 2.6f else 3.8f - 1.2f * shine); g2.xfermode = add; if (blur > 0.3f) g2.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL); v.b.drawPath(v.q, g2); g2.maskFilter = null
            // Der Kern ist heller als sein Schein, wie bei einer Leuchtröhre
            g2.color = alpha(Ramps.mix(color, -1, if (hot) 0.42f * core * a.coerceAtMost(1f) else 0.38f * shine), (a * (if (hot) 0xF0 else 0xE0)).toInt()); g2.strokeWidth = w * (if (hot) 1.05f - 0.2f * core else 1f); g2.xfermode = if (hot) null else add; v.a.drawPath(v.q, g2)
        }
        /** Strecke [i] im Flug, nach ihrer Tiefe; [mark] ist die Nummer des Höhepunkts oder -1. */
        fun draw(v: Lane, i: Int, mark: Int) {
            val s = sheets[i] ?: return; val d = p.depth(i); if (d <= -0.86) return; val z = (1 / (d + 1)).toFloat()
            var a = if (d < 0) (1f - (-d / 0.80).toFloat()).coerceIn(0f, 1f).let { it * it * 0.9f } else (1f / (1f + d * 0.75)).toFloat().pow(1.5f) * (1f - (d / 9).toFloat()).coerceIn(0f, 1f)
            // Das Knäuel in der Ferne bleibt immer sichtbar; je mehr Strecken darin liegen, desto weniger Licht braucht jede
            if (d > 0) a = maxOf(a, 0.115f * crowd)
            if (mark >= 0) a = maxOf(a, if (d in -0.6..2.0) 0.95f * (if (d < 0) (1 + d / 0.6).toFloat() else (1 - d / 2).toFloat()) else 0f) else a *= 1f - 0.5f * focus
            if (i % step != 0 && mark < 0) a *= (1f - ((d - 2.4) / 1.0).toFloat()).coerceIn(0f, 1f)
            a *= 1f - p.last; if (a < 0.02f) return
            lay(v.m, s, i, d, z)
            if (mark < 0) { // Neue Strecken leuchten kurz in der Farbe der Sportart auf
                val fresh = Play.ease(((1f - abs(d + 0.05).toFloat() / 0.24f) * 1.5f).coerceIn(0f, 1f)) * (1f - whole)
                line(v, if (z < 0.32f) s.rough else s.path, Ramps.mix(LINE, look.sport(y.legs[i].sport), maxOf(fresh, 0.45f * whole)), a, z, false, fresh); return }
            // Ein Höhepunkt kommt gedämpft heran; hell wird er dort, wo der Punkt schon war
            val color = tints[y.marks[mark].tint]; val f = p.lap(mark); val lap = s.lap
            if (lap == null || f <= 0f || f >= 1f) { line(v, s.path, color, if (f >= 1f) a else a * 0.42f, z, true); return }
            line(v, lap.part(f, 1f), color, a * 0.42f, z, true); line(v, lap.part(0f, f), color, a, z, true)
            // Direkt hinter dem Punkt ist die Linie noch weiß; kommt er an, verglüht das
            val glow = a * 0.34f * Play.ease((1f - f) / 0.12f); if (glow > 0.01f) for (q in 1..3) line(v, lap.part(f - 0.03f * q, f), Ramps.mix(color, -1, 0.75f), glow, z, true)
        }
        /** Dieselbe Strecke im Bild des ganzen Jahres, das zum Schluss von vorn herankommt. */
        val goal = p.goal.toFloat(); val thin = (goal / FULL.toFloat()).let { it * it.coerceAtLeast(0.35f) }
        fun rise(v: Lane, i: Int, mark: Int) {
            val s = sheets[i] ?: return; val a = p.dawn * (if (mark >= 0) 0.95f else 0.24f * dense * thin); if (a < 0.004f) return; val size = unit * goal; val m = v.m
            m.reset(); m.postScale(size, size); m.postTranslate(s.dx * size, s.dy * size); m.postRotate(-16f * (1f - goal / FULL.toFloat())); m.postTranslate(vx, vy)
            // Höhepunkte liegen hier auf allen anderen Strecken und brauchen einen eigenen, breiten Schein
            if (mark >= 0) { val w = 6.5f * goal.coerceAtLeast(0.5f); val g2 = v.p; s.path.transform(m, v.q); g2.xfermode = add
                for ((wide, soft, light) in GLOW) { g2.color = alpha(tints[y.marks[mark].tint], (a * light * goal / FULL.toFloat()).toInt()); g2.strokeWidth = w * wide; g2.maskFilter = BlurMaskFilter(w * soft, BlurMaskFilter.Blur.NORMAL); v.b.drawPath(v.q, g2) }; g2.maskFilter = null }
            line(v, if (goal < 0.32f) s.rough else s.path, if (mark >= 0) tints[y.marks[mark].tint] else Ramps.mix(LINE, look.sport(y.legs[i].sport), 0.30f * maxOf(p.last, p.dawn)), a, goal, mark >= 0, core = 0.1f)
        }
        val hot = y.marks.withIndex().associate { it.value.leg to it.index }; val lanes = desk.lanes; val main = lanes[0]; lanes.forEach { it.open(tilt) }
        // Alle Linien werden aufaddiert, die Reihenfolge ist also egal: Jeder Kern nimmt seinen Teil
        fun part(k: Int) { var i = k; while (i < p.n) { if (i !in hot) { draw(lanes[k], i, -1); if (p.dawn > 0f) rise(lanes[k], i, -1) }; i += lanes.size } }
        val jobs = (1 until lanes.size).map { k -> crew.submit { part(k) } }; part(0); jobs.forEach { it.get() }
        val plus = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = add }; main.shut(); lanes.drop(1).forEach { it.shut(); main.a.drawBitmap(it.sky, 0f, 0f, plus); main.b.drawBitmap(it.mist, 0f, 0f, plus) }
        main.a.save(); main.a.concat(tilt); main.b.save(); main.b.scale(0.5f, 0.5f); main.b.concat(tilt); hot.forEach { (i, k) -> draw(main, i, k); if (p.dawn > 0f) rise(main, i, k) }; main.shut()
        // Lichtschein: stark verkleinert und weich wieder vergrößert, eng und weit. In der Gesamtansicht liegen alle Strecken übereinander, dort genügt ein Hauch
        val sky = main.sky; val mist = main.mist; val sum = mist.copy(Bitmap.Config.ARGB_8888, true); val halfSize = RectF(0f, 0f, mist.width.toFloat(), mist.height.toFloat()); Canvas(sum).drawBitmap(sky, null, halfSize, plus)
        val b2 = Bitmap.createScaledBitmap(sum, sky.width / 4, sky.height / 4, true); val b3 = Bitmap.createScaledBitmap(b2, sky.width / 8, sky.height / 8, true); val mute = maxOf(whole, p.dawn); val glow = bloom(b3, 1.5f - 1.05f * mute, 1.7f - 1.35f * mute, 1.3f + 0.5f * mute)
        main.b.drawBitmap(glow, null, halfSize, Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER) }); c.drawBitmap(mist, null, RectF(0f, 0f, W, sky.height.toFloat()), plus); g.fill(-1); c.drawBitmap(sky, 0f, 0f, g.p); listOf(sum, b2, b3, glow).forEach { it.recycle() }
        // Unten und oben weich auslaufen lassen, damit Schrift ruhig steht
        fun veil(a: Float, b: Float, x: Int, z: Int) { g.fill(-1); g.p.shader = LinearGradient(0f, a, 0f, b, x, z, Shader.TileMode.CLAMP); c.drawRect(0f, minOf(a, b), W, maxOf(a, b), g.p); g.p.shader = null }
        val base = 0xFF0C0F12.toInt(); veil(low - 210f, low + 82f, alpha(base, 0), base); veil(0f, if (story) 330f else 210f, alpha(base, 0xF0), alpha(base, 0))

        // Du selbst: Der Punkt bleibt vorn, seine Spur schwingt mit
        val here = 1f - p.last; val come = Play.ease((p.x / 0.85f).coerceAtMost(1f))
        if (here > 0.02f) { // Am Anfang kommt der Punkt groß von unten ins Bild, zieht in einem Bogen auf das Knäuel zu und bleibt dann auf seinem Platz, während es ihn umschließt
            val arc = (sin(PI * come * 1.15) * 120).toFloat() * (1f - p.open)
            val sway = (sin(p.now * 1.3) * 16).toFloat(); var rx = vx + roll * 4.2f + sway - 190f * (1f - come) + arc; var ry = vy + low * 0.17f - abs(roll) * 0.8f + (low * 0.86f - vy - low * 0.17f) * (1f - come); val dot = (15f + 9f * (1f - come)) * (1f - 0.5f * p.dive)
            // Bei einem Höhepunkt fährt er dessen Strecke ab, am Ende taucht er in das ganze Jahr ein
            var on = 0f; var ridden = -1; y.marks.forEachIndexed { k, mk -> val f = p.ride(k); val s = sheets[mk.leg]; val lap = s?.lap; if (f > 0f && lap != null) { val d = p.depth(mk.leg).coerceAtLeast(-0.8); val m = Matrix(); lay(m, s, mk.leg, d, (1 / (d + 1)).toFloat()); m.postConcat(tilt)
                val q = FloatArray(2); lap.at(p.lap(k), q); m.mapPoints(q); rx += (q[0] - rx) * f; ry += (q[1] - ry) * f; on = f; ridden = k } }
            rx += (vx - rx) * p.dive; ry += (vy - ry) * p.dive
            val by = low + 10f; val bx = vx - roll * 9f + (sin(p.now * 1.3 - 1.1) * 70).toFloat() - 330f * (1f - come)
            // Spur als eine Fläche, die nach hinten breiter wird und vor der Schrift ausläuft
            val trail = Path(); val steps = 30; for (i in 0..steps) { val f = i / steps.toFloat(); val x = rx + (bx - rx) * f * f - 4f - 8f * f; val yy = ry + (by - ry) * f; if (i == 0) trail.moveTo(x, yy) else trail.lineTo(x, yy) }
            for (i in steps downTo 0) { val f = i / steps.toFloat(); trail.lineTo(rx + (bx - rx) * f * f + 4f + 8f * f, ry + (by - ry) * f) }; trail.close()
            val tail = here * (1f - on) * (1f - on); if (tail > 0.01f && by > ry + 1f) { g.fill(-1); g.p.shader = LinearGradient(0f, ry, 0f, by, alpha(tone, (tail * 255).toInt()), alpha(tone, 0), Shader.TileMode.CLAMP)
                g.p.style = Paint.Style.STROKE; g.p.strokeWidth = 16f; g.p.maskFilter = BlurMaskFilter(20f, BlurMaskFilter.Blur.NORMAL); c.drawPath(trail, g.p); g.p.maskFilter = null; g.p.style = Paint.Style.FILL; c.drawPath(trail, g.p); g.p.shader = null }
            // Farbiger Schein um den Punkt: in der Farbe des Höhepunkts, sonst der Sportart
            val aura = Ramps.mix(tone, y.marks.getOrNull(ridden)?.let { tints[it.tint] } ?: tone, on); val wide = dot * 6.5f; g.fill(-1); g.p.xfermode = add; g.p.shader = RadialGradient(rx, ry, wide, intArrayOf(alpha(aura, (here * 0x90).toInt()), alpha(aura, (here * 0x30).toInt()), alpha(aura, 0)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP); c.drawCircle(rx, ry, wide, g.p); g.p.shader = null; g.p.xfermode = null
            g.fill(alpha(-1, (here * 0x38).toInt())); c.drawCircle(rx, ry, dot * 2, g.p); g.fill(alpha(-1, (here * 255).toInt())); c.drawCircle(rx, ry, dot, g.p) }

        // Schrift
        val top = if (story) 232f else 120f; val head = if (story) 68f else 56f
        var fit = head; while (g.width(y.title, fit, g.num) > W - 2 * M - 230f && fit > 36f) fit -= 2f
        g.text(y.title, M, top, fit, look.ink, g.num)
        if (p.last < 0.5f) g.text(p.month().format(DateTimeFormatter.ofPattern("MMM", I18n.locale)).trimEnd('.').uppercase(I18n.locale), W - M, top, head, look.ink, g.num, Paint.Align.RIGHT)
        else { val f = (p.last - 0.5f) * 2; g.logo(W - M - 178f, top - 52f, 62f, alpha(look.ink, (f * 255).toInt())); g.text("atmeo", W - M, top, 50f, alpha(look.ink, (f * 255).toInt()), g.semi, Paint.Align.RIGHT) }
        y.marks.forEach { k -> val f = p.focus(k); if (f <= 0f) return@forEach; val a = (f * 255).toInt(); val color = tints[k.tint]; val ty = low - (if (story) 44f else 40f)
            var size = 82f; val title = k.title.uppercase(I18n.locale); while (g.width(title, size, g.num) > W - 2 * M && size > 40f) size -= 2f
            g.width(title, size, g.num); g.p.color = alpha(color, (f * 0xC0).toInt()); g.p.textAlign = Paint.Align.CENTER; g.p.maskFilter = BlurMaskFilter(24f, BlurMaskFilter.Blur.NORMAL); c.drawText(title, W / 2, ty, g.p); g.p.maskFilter = null
            g.text(title, W / 2, ty, size, alpha(color, a), g.num, Paint.Align.CENTER, W - 2 * M)
            val z = 38f; val gap = 34f; val w = k.facts.sumOf { g.width(it, z, g.semi).toDouble() }.toFloat() + gap * (k.facts.size - 1); var x = W / 2 - w / 2
            k.facts.forEachIndexed { q, s -> x += g.text(s, x, ty + 56f, z, alpha(if (q == 0 || q == 3) color else look.ink, a), g.semi) + gap } }
        val legs = y.legs; var km = 0.0; var min = 0.0; var up = 0.0; var count = 0.0; legs.forEachIndexed { i, l -> val f = p.share(i); km += l.km * f; min += l.minutes * f; up += l.up * f; count += f }; val rest = count / legs.size.coerceAtLeast(1); y.unseen.forEach { l -> km += l.km * rest; min += l.minutes * rest; up += l.up * rest }; count += y.unseen.size * rest
        val y0 = low + (if (story) 104f else 84f); val big = if (story) 230f else 170f
        g.caps(caption, M, y0, 27f, tone, maxW = W - 2 * M); g.value(ShareReport.int(km), "km", M - 6f, y0 + big * 0.86f, big, big * 0.36f)
        val sy = y0 + big * 0.86f + (if (story) 84f else 62f); val h = Math.round(min).toInt()
        listOf(t("Einheiten", "Sessions") to ("${Math.round(count)}" to ""), t("Zeit", "Time") to ("${h / 60}:%02d".format(h % 60) to "h"), t("Anstieg", "Ascent") to (ShareReport.int(up) to "m")).forEachIndexed { i, (n, v) -> val x = M + i * 306f; g.caps(n, x, sy, 23f); g.value(v.first, v.second, x, sy + 66f, 62f, 34f) }
        return out
    }
}
