package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** Strecke eines kommenden Rennens aus einer GPX- oder TCX-Datei, je Rennen eine fürs Rad und eine fürs Laufen. Bleibt auf dem Handy. */
object Course {
    /** Punkte in gleichen Abständen; [alt] = geglättete Höhe je Punkt, null = Datei ohne Höhen. */
    class Track(val name: String, val points: List<RouteShape.Point>, val alt: List<Double>?) {
        val km by lazy { OwnRoute.length(points) / 1000 }
        val climb by lazy { alt?.let { gain(it) } }
        val round get() = RouteShape.meters(points.first(), points.last()) <= maxOf(300.0, km * 30)
    }

    private const val KEY = "race_courses"
    private const val KEEP = 900
    private val state = MutableStateFlow<Map<String, Track>>(emptyMap())
    val entries: StateFlow<Map<String, Track>> = state

    fun key(r: Race, leg: String) = "${r.name}_${r.date}|$leg"
    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)) }
    fun put(p: SharedPreferences, key: String, t: Track?) {
        state.value = if (t == null) state.value - key else state.value + (key to t)
        p.edit().putString(KEY, JSONObject(state.value.mapValues { (_, x) -> JSONObject().put("name", x.name).put("line", OwnRoute.encode(x.points)).apply { x.alt?.let { put("alt", it.joinToString(",") { h -> h.roundToInt().toString() }) } } }).toString()).apply()
    }
    internal fun parse(s: String?): Map<String, Track> = runCatching {
        val o = JSONObject(s ?: return emptyMap())
        o.keys().asSequence().mapNotNull { k -> val x = o.optJSONObject(k) ?: return@mapNotNull null; val pts = OwnRoute.decode(x.optString("line")).takeIf { it.size >= 2 } ?: return@mapNotNull null
            val alt = x.optString("alt").split(",").mapNotNull { it.toDoubleOrNull() }.takeIf { it.size == pts.size }
            k to Track(x.optString("name"), pts, alt?.let { smooth(it, OwnRoute.length(pts) / (pts.size - 1)) }) }.toMap()
    }.getOrDefault(emptyMap())

    /** null = in der Datei steckt keine Strecke. */
    fun read(input: InputStream, fallback: String): Track? = OwnRoute.raw(input)?.let { of(it.name ?: fallback, it.points, it.alt) }

    internal fun of(name: String, raw: List<RouteShape.Point>, alt: List<Double>?): Track {
        val all = OwnRoute.length(raw); val n = KEEP.coerceAtMost((all / 40).toInt() + 2).coerceAtLeast(2); val step = all / (n - 1)
        // Fehlende Höhen zwischen bekannten überbrücken; ohne ein Zehntel bekannter Werte gilt die Datei als „ohne Höhen“
        val h = alt?.takeIf { a -> a.size == raw.size && a.count { !it.isNaN() } >= maxOf(2, a.size / 10) }?.let { fill(it) }
        val pts = ArrayList<RouteShape.Point>(n); val up = ArrayList<Double>(n); pts += raw.first(); h?.let { up += it.first() }
        var m = 0.0; var next = step
        for (i in 1 until raw.size) { val d = RouteShape.meters(raw[i - 1], raw[i])
            while (d > 0 && m + d >= next && pts.size < n - 1) { val f = (next - m) / d; val a = raw[i - 1]; val b = raw[i]
                pts += RouteShape.Point(a.lat + (b.lat - a.lat) * f, a.lng + (b.lng - a.lng) * f); h?.let { up += it[i - 1] + (it[i] - it[i - 1]) * f }; next += step }
            m += d }
        pts += raw.last(); h?.let { up += it.last() }
        return Track(name, pts, h?.let { smooth(up, step) })
    }
    private fun fill(a: List<Double>): List<Double> {
        val out = a.toMutableList(); val known = a.indices.filter { !a[it].isNaN() }
        for (i in a.indices) if (a[i].isNaN()) { val l = known.lastOrNull { it < i }; val r = known.firstOrNull { it > i }
            out[i] = if (l == null) a[r!!] else if (r == null) a[l] else a[l] + (a[r] - a[l]) * (i - l) / (r - l) }
        return out
    }
    /** GPS-Höhen springen: gleitender Schnitt über etwa 250 m. */
    internal fun smooth(a: List<Double>, step: Double): List<Double> {
        val r = (125 / step.coerceAtLeast(1.0)).roundToInt().coerceIn(1, 6)
        return a.indices.map { i -> val k = minOf(r, i, a.lastIndex - i); a.subList(i - k, i + k + 1).average() }
    }
    /** Höhenmeter; Anstiege unter 4 m zählen als Rauschen. */
    fun gain(a: List<Double>): Double { var low = a.first(); var high = a.first(); var sum = 0.0
        for (h in a) { if (h > high) high = h; if (high - h > 4) { if (high - low > 4) sum += high - low; low = h; high = h } else if (h < low) { if (high - low > 4) sum += high - low; low = h; high = h } }
        return sum + if (high - low > 4) high - low else 0.0 }

    /** Wie oft die Strecke im Rennen gefahren oder gelaufen wird; 1, wenn sie nicht zur Renndistanz passt. */
    fun laps(t: Track, legKm: Double?): Int { val x = (legKm ?: return 1) / t.km; val n = x.roundToInt(); return if (n >= 2 && t.round && abs(x - n) / n <= 0.08) n else 1 }

    /** Höhen aus dem Netz für eine Datei ohne Höhen (dieselbe Quelle wie beim Überflug); null = nicht erreichbar. */
    fun heights(ctx: android.content.Context, t: Track): Track? {
        val src = FlightTiles.source(ctx, t.points); val mx = t.points.map { Merc.x(it.lng) }; val my = t.points.map { Merc.y(it.lat) }
        val h = Heights.of(doubleArrayOf(mx.min() - 200, my.min() - 200, mx.max() + 200, my.max() + 200), 16, 13) { list -> list.zip(FlightTiles.all(list, { true }) { src.height(it) }).mapNotNull { (k, v) -> v?.let { k to it } }.toMap() }
        val a = t.points.indices.map { h.at(mx[it], my[it]).toDouble() }
        return if (a.all { it == 0.0 }) null else Track(t.name, t.points, smooth(a, t.km * 1000 / (t.points.size - 1)))
    }
}

/**
 * Tempoplan für eine Rennstrecke: Anstiege, Flachstücke und Abfahrten mit Watt oder Pace, die zusammen die Zielleistung ergeben.
 * Wind und Kurven sind nicht dabei.
 */
object CoursePlan {
    enum class Kind { UP, FLAT, DOWN }
    /** Abschnitt einer Runde. [pace] = Sekunden je km beim Laufen. */
    class Part(val from: Double, val to: Double, val kind: Kind, /** Mittlere Steigung in %. */ val grade: Double, val meters: Double, val watts: Int?, val pace: Double?, val sec: Double) { val km get() = to - from; val kmh get() = km / sec * 3600 }
    /** Hier essen: [km] und [sec] ab dem Start der Strecke. */
    class Feed(val km: Double, val sec: Double, val grams: Int)
    class Plan(val leg: String, val parts: List<Part>, val laps: Int, /** Zeit für alle Runden. */ val sec: Double, val km: Double, val watts: Int?, val pace: Double?, val feeds: List<Feed>, val climb: Double?, private val at: DoubleArray, private val w: DoubleArray?, private val v: DoubleArray) {
        /** Verlauf einer Runde, damit der Überflug die geplanten Werte zeigt. */
        fun trace(alt: List<Double>?) = RideStream.Data(at.map { it.roundToInt() }, w?.toList() ?: List(at.size) { null }, List(at.size) { null }, List(at.size) { null }, v.map { it * 3.6 }, at.indices.map { km / laps * it / (at.size - 1) }, alt ?: List(at.size) { null })
        /** Kilometer der Runde zur Sekunde [s]. */
        internal fun kmAt(s: Double): Double { val i = at.indexOfFirst { it >= s }.let { if (it < 0) at.lastIndex else it }; return km / laps * i / (at.size - 1) }
    }

    /** Aufwand beim Laufen gegenüber der Ebene (nach Minetti); bergab lässt sich nicht alles in Tempo umsetzen. */
    private fun cost(grade: Double): Double { val i = grade.coerceIn(-0.15, 0.2); return ((155.4 * i.pow(5) - 30.4 * i.pow(4) - 43.3 * i.pow(3) + 46.3 * i * i + 19.5 * i + 3.6) / 3.6).coerceAtLeast(0.88) }

    /** Abschnitte: Steigung über etwa 300 m, kurze Stücke gehen in ihren Nachbarn auf. [first], [last] sind Punktnummern. */
    internal class Seg(var first: Int, var last: Int, var kind: Kind)
    internal fun segments(alt: List<Double>, step: Double, run: Boolean): List<Seg> {
        val n = alt.size; val r = (150 / step).roundToInt().coerceAtLeast(1); val lim = if (run) 0.012 else 0.018
        fun grade(i: Int): Double { val a = (i - r).coerceAtLeast(0); val b = (i + r).coerceAtMost(n - 1); return (alt[b] - alt[a]) / ((b - a) * step) }
        val kinds = (0 until n - 1).map { i -> val g = (grade(i) + grade(i + 1)) / 2; if (g >= lim) Kind.UP else if (g <= -lim) Kind.DOWN else Kind.FLAT }
        fun join(l: List<Seg>): MutableList<Seg> { val o = mutableListOf<Seg>(); l.forEach { s -> if (o.lastOrNull()?.kind == s.kind) o.last().last = s.last else o += Seg(s.first, s.last, s.kind) }; return o }
        var segs = join(kinds.mapIndexed { i, k -> Seg(i, i + 1, k) }); var least = if (run) 6.0 else 14.0; val short = if (run) 250.0 else 600.0
        while (true) {
            // Eine kurze Verflachung mitten im Anstieg trennt ihn nicht
            for (i in 1 until segs.lastIndex) { val s = segs[i]; if (s.kind == Kind.FLAT && segs[i - 1].kind == segs[i + 1].kind && (s.last - s.first) * step < short) s.kind = segs[i - 1].kind }
            segs = join(segs); segs.forEach { if (it.kind != Kind.FLAT && abs(alt[it.last] - alt[it.first]) < least) it.kind = Kind.FLAT }; segs = join(segs)
            // Übrig gebliebene kurze Flachstücke, etwa auf der Kuppe, gehören zum längeren Nachbarn
            if (segs.size > 1) { segs.toList().let { l -> l.forEachIndexed { i, s -> if (s.kind == Kind.FLAT && (s.last - s.first) * step < short) s.kind = listOfNotNull(l.getOrNull(i - 1), l.getOrNull(i + 1)).maxBy { it.last - it.first }.kind } }; segs = join(segs) }
            if (segs.size <= 18 || least > 400) return segs
            least *= 1.5
        }
    }

    private fun r5(v: Double) = (v / 5).roundToInt() * 5

    /** Rad: [watts] = Zielleistung (normalisiert), [mass] mit Rad in kg, [carbsPerH] in g. */
    fun ride(t: Course.Track, legKm: Double?, watts: Double, ftp: Double, mass: Double, carbsPerH: Int): Plan {
        val laps = Course.laps(t, legKm); val n = t.points.size; val step = t.km * 1000 / (n - 1); val alt = t.alt ?: List(n) { 0.0 }
        val segs = segments(alt, step, false); val roof = ftp * (if (watts < 0.75 * ftp) 0.88 else 0.98)
        fun mean(s: Seg) = (alt[s.last] - alt[s.first]) / ((s.last - s.first) * step)
        /** Bergauf mehr, bergab weniger: Dort bringt jedes Watt am meisten bzw. am wenigsten. */
        fun factor(s: Seg): Double { val g = mean(s) * 100; return when (s.kind) { Kind.UP -> 1.04 + 0.02 * g.coerceAtMost(8.0); Kind.FLAT -> 1.0; Kind.DOWN -> if (g > -3) 0.8 else 0.55 } }
        var base = watts; val at = DoubleArray(n); val w = DoubleArray(n); val v = DoubleArray(n)
        repeat(8) {
            var sec = 0.0; var sum = 0.0
            segs.forEach { s -> val p = (base * factor(s)).coerceAtMost(max(roof, base))
                for (i in s.first until s.last) { val x = TriEstimate.ride(p, mass, (alt[i + 1] - alt[i]) / step); val d = step / x; w[i] = p; v[i] = x; at[i + 1] = at[i] + d; sec += d; sum += d * p.pow(4) } }
            w[n - 1] = w[n - 2]; v[n - 1] = v[n - 2]; base *= watts / (sum / sec).pow(0.25)
        }
        val parts = segs.map { s -> val sec = at[s.last] - at[s.first]; Part(s.first * step / 1000, s.last * step / 1000, s.kind, mean(s) * 100, alt[s.last] - alt[s.first], r5(w[s.first]), null, sec) }
        val lap = at.last(); val mean = (0 until n - 1).sumOf { (at[it + 1] - at[it]) * w[it] } / lap
        val plan = Plan("ride", parts, laps, lap * laps, t.km * laps, mean.roundToInt(), null, emptyList(), t.climb?.times(laps), at, w, v)
        return Plan("ride", parts, laps, lap * laps, t.km * laps, mean.roundToInt(), null, feeds(plan, segs, at, step, carbsPerH), t.climb?.times(laps), at, w, v)
    }

    /** Alle 20 Minuten etwas essen, aber nicht im Anstieg oder in der Abfahrt: Dann rückt es auf das nächste Flachstück. */
    private fun feeds(p: Plan, segs: List<Seg>, at: DoubleArray, step: Double, carbsPerH: Int): List<Feed> {
        if (carbsPerH <= 0 || p.sec < 50 * 60) return emptyList()
        val grams = (carbsPerH / 3.0 / 5).roundToInt() * 5; val lap = at.last(); val flat = BooleanArray(at.size); segs.filter { it.kind == Kind.FLAT }.forEach { s -> for (i in s.first..s.last) flat[i] = true }
        val out = mutableListOf<Feed>(); var want = 15 * 60.0
        while (want < p.sec - 12 * 60) {
            val round = (want / lap).toInt(); val i = at.indexOfFirst { it >= want - round * lap }.coerceAtLeast(0)
            val near = at.indices.filter { flat[it] && abs(at[it] - at[i]) <= 7 * 60 }.minByOrNull { abs(at[it] - at[i]) + if (it < i) 60 else 0 } ?: i
            out += Feed(round * p.km / p.laps + near * step / 1000, round * lap + at[near], grams); want += 20 * 60
        }
        return out
    }

    /** Laufen: gleiche Anstrengung statt gleicher Pace; zusammen kommt die Zielzeit heraus. */
    fun run(t: Course.Track, legKm: Double?, paceSec: Double): Plan {
        val laps = Course.laps(t, legKm); val n = t.points.size; val step = t.km * 1000 / (n - 1); val alt = t.alt ?: List(n) { 0.0 }
        val c = DoubleArray(n - 1) { cost((alt[it + 1] - alt[it]) / step) }; val k = paceSec / 1000 / c.average()
        val at = DoubleArray(n); for (i in 0 until n - 1) at[i + 1] = at[i] + k * c[i] * step
        val v = DoubleArray(n) { val i = it.coerceAtMost(n - 2); step / (at[i + 1] - at[i]) }
        val parts = segments(alt, step, true).map { s -> val sec = at[s.last] - at[s.first]; val km = (s.last - s.first) * step / 1000
            Part(s.first * step / 1000, s.last * step / 1000, s.kind, (alt[s.last] - alt[s.first]) / (km * 10), alt[s.last] - alt[s.first], null, sec / km, sec) }
        return Plan("run", parts, laps, at.last() * laps, t.km * laps, null, paceSec, emptyList(), t.climb?.times(laps), at, null, v)
    }
}
