package health.athletedata.app

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/**
 * Verlauf einer Einheit aus get_activity_stream für die Detailseite (Rad, Laufen, Schwimmen …): Leistung, Puls,
 * Tritt- oder Schrittfrequenz, Tempo, Strecke und Höhe je Messpunkt. Ein fehlender Wert ist null (kein Messwert), nicht 0.
 */
object RideStream {
    data class Data(
        val t: List<Int>,
        val watts: List<Double?>,
        val hr: List<Double?>,
        val cad: List<Double?>,
        val speed: List<Double?>,
        val km: List<Double?>,
        val alt: List<Double?>,
    ) {
        val start get() = t.first()
        val duration get() = (t.last() - t.first()).coerceAtLeast(1)
        /** Genug Werte für ein Diagramm? */
        fun has(ch: List<Double?>) = ch.count { it != null } >= 20
    }

    private val tRe = Regex("(?:^|\\s)t=(\\d+)")
    private val wRe = Regex("(?:^|\\s)(\\d+(?:\\.\\d+)?)W(?=\\s|$)")
    private val hrRe = Regex("(?:^|\\s)hr(\\d+(?:\\.\\d+)?)")
    private val cadRe = Regex("(?:^|\\s)cad(\\d+(?:\\.\\d+)?)")
    private val vRe = Regex("(?:^|\\s)(\\d+(?:\\.\\d+)?)km/h")
    private val kmRe = Regex("(?:^|\\s)(\\d+(?:\\.\\d+)?)km(?=\\s|$)")
    private val altRe = Regex("(?:^|\\s)alt(-?\\d+(?:\\.\\d+)?)m")

    /** Zeilen wie „t=300 168W hr123 cad88 22.7km/h 1.72km alt44.8m“; null bei zu wenig Messpunkten. */
    fun parse(stream: JSONObject?): Data? {
        val arr = stream?.optJSONObject("stream")?.optJSONArray("samples") ?: return null
        val rows = (0 until arr.length()).mapNotNull { i ->
            val s = arr.optString(i)
            val t = tRe.find(s)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            fun num(r: Regex) = r.find(s)?.groupValues?.get(1)?.toDoubleOrNull()
            listOf(t.toDouble(), num(wRe), num(hrRe), num(cadRe), num(vRe), num(kmRe), num(altRe))
        }.sortedBy { it[0] }
        if (rows.size < 20) return null
        val d = Data(rows.map { it[0]!!.toInt() }, rows.map { it[1] }, rows.map { it[2] }, rows.map { it[3] }, rows.map { it[4] }, rows.map { it[5] }, rows.map { it[6] })
        return d.takeIf { listOf(it.watts, it.hr, it.cad, it.speed).any { ch -> it.has(ch) } }
    }

    /** Mittelwert je Zeitstück: [n] gleich lange Stücke über die ganze Einheit; null, wo kein Messwert liegt. */
    fun buckets(d: Data, ch: List<Double?>, n: Int): List<Double?> {
        val sum = DoubleArray(n); val cnt = IntArray(n)
        d.t.forEachIndexed { i, t ->
            val v = ch[i] ?: return@forEachIndexed
            val b = ((t - d.start).toDouble() / d.duration * n).toInt().coerceIn(0, n - 1)
            sum[b] += v; cnt[b]++
        }
        // Lücken (Stück ohne Messpunkt, weil die Abtastung gröber ist) mit dem Nachbarn füllen, echte Aussetzer bleiben leer
        val raw = (0 until n).map { if (cnt[it] > 0) sum[it] / cnt[it] else null }
        return raw.mapIndexed { i, v -> v ?: if (raw.getOrNull(i - 1) != null && raw.getOrNull(i + 1) != null) (raw[i - 1]!! + raw[i + 1]!!) / 2 else null }
    }

    /** Leistungszone 1–7 nach Coggan, bezogen auf die FTP. */
    fun zone(watts: Double, ftp: Double): Int {
        val p = watts / ftp
        return when {
            p < 0.56 -> 1; p < 0.76 -> 2; p < 0.91 -> 3; p < 1.06 -> 4; p < 1.21 -> 5; p < 1.51 -> 6; else -> 7
        }
    }

    /** Abschnitt im Zonen-Balken: [from]/[to] als Anteil der Dauer (0..1). */
    data class Block(val from: Float, val to: Float, val watts: Double, val zone: Int) {
        val sec get() = to - from
    }

    /** Einheit in [n] Stücke teilen, nach Leistungszone färben und gleiche Nachbarn zu einem breiteren Balken zusammenfassen. */
    fun blocks(d: Data, ftp: Double, n: Int = 72): List<Block> {
        if (ftp <= 0 || !d.has(d.watts)) return emptyList()
        val b = buckets(d, d.watts, n)
        val out = mutableListOf<Block>()
        b.forEachIndexed { i, w ->
            val v = w ?: 0.0
            val z = zone(v, ftp)
            val from = i.toFloat() / n; val to = (i + 1).toFloat() / n
            val last = out.lastOrNull()
            if (last != null && last.zone == z) {
                val wl = last.to - last.from
                out[out.lastIndex] = last.copy(to = to, watts = (last.watts * wl + v * (to - from)) / (wl + (to - from)))
            } else out += Block(from, to, v, z)
        }
        return out
    }

    /**
     * Leistungskurve dieser Einheit: beste Durchschnittsleistung je Dauer, aus stream_analysis.best_efforts (ab 5 s)
     * und mean_max_peaks (1–90 min) zusammengeführt.
     */
    fun curve(detail: JSONObject): List<Pair<Int, Double>> {
        val pts = sortedMapOf<Int, Double>()
        detail.optJSONObject("stream_analysis")?.optJSONObject("best_efforts")?.takeIf { it.optString("metric", "power") == "power" }
            ?.optJSONArray("efforts")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { e ->
                    val s = e.optInt("duration_sec"); val v = e.optDouble("value", Double.NaN)
                    if (s > 0 && !v.isNaN() && v > 0) pts[s] = v
                }
            }
        detail.optJSONObject("mean_max_peaks")?.optJSONArray("power")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { e ->
                val s = e.optInt("durationSec"); val v = e.optDouble("bestValue", Double.NaN)
                if (s > 0 && !v.isNaN() && v > 0) pts[s] = max(pts[s] ?: 0.0, v)
            }
        }
        // Eine längere Dauer kann nie mehr Watt haben als eine kürzere
        var cap = Double.MAX_VALUE
        return pts.entries.map { (s, v) -> cap = minOf(cap, v); s to cap }
    }

    /** Beschriftung der x-Achse: Anteil der Dauer → „10 km“ oder, ohne Strecke, „0:30 h“. */
    fun marks(d: Data): List<Pair<Float, String>> {
        val totalKm = d.km.lastOrNull { it != null }
        if (totalKm != null && totalKm >= 2) {
            val step = axisStep(totalKm)
            val out = mutableListOf<Pair<Float, String>>()
            var m = step
            while (m < totalKm - step * 0.3) {
                val i = d.km.indexOfFirst { (it ?: -1.0) >= m }
                if (i >= 0) out += ((d.t[i] - d.start).toFloat() / d.duration) to "${if (m % 1.0 == 0.0) m.toInt().toString() else m.fmt1()} km"
                m += step
            }
            return out
        }
        val min = d.duration / 60.0
        val step = listOf(5, 10, 15, 30, 60, 120).firstOrNull { min / it <= 4 } ?: 120
        return (step until min.toInt() step step).map { (it * 60f / d.duration) to hm(it * 60) }
    }

    /** Strecke bzw. Zeit an einer Stelle (Anteil 0..1), für die Wert-Blase. */
    fun where(d: Data, frac: Float): String {
        val i = index(d, frac)
        val time = hm(d.t[i] - d.start)
        val km = (i downTo 0).firstNotNullOfOrNull { d.km[it] }
        return if (km != null && (d.km.lastOrNull { it != null } ?: 0.0) >= 1) "${km.fmt1()} km · $time" else time
    }

    /** Messpunkt, der am nächsten an der Stelle (Anteil der Dauer, 0..1) liegt. */
    fun index(d: Data, frac: Float): Int {
        val target = d.start + frac.coerceIn(0f, 1f) * d.duration
        var lo = 0; var hi = d.t.size - 1
        while (lo < hi) { val mid = (lo + hi) / 2; if (d.t[mid] < target) lo = mid + 1 else hi = mid }
        return if (lo > 0 && abs(d.t[lo - 1] - target) <= abs(d.t[lo] - target)) lo - 1 else lo
    }

    /** Echter Messwert an der Stelle (nicht gemittelt); fehlt er dort, der nächste innerhalb von 3 Punkten. */
    fun at(d: Data, ch: List<Double?>, frac: Float): Double? {
        val i = index(d, frac)
        for (k in 0..3) { ch.getOrNull(i - k)?.let { return it }; ch.getOrNull(i + k)?.let { return it } }
        return null
    }

    /** Höchster Messwert eines Kanals. */
    fun peak(ch: List<Double?>): Double? = ch.filterNotNull().maxOrNull()

    /** Schritt der Strecken-Achse: 1/2/5 × 10^k, höchstens fünf Abschnitte. */
    fun axisStep(total: Double): Double {
        val e = 10.0.pow(kotlin.math.floor(kotlin.math.log10(total / 5.2)))
        return listOf(1.0, 2.0, 5.0, 10.0).map { it * e }.first { total / it <= 5.2 }
    }

    /** Achsenschritt 1, 2, 2,5 oder 5 × 10^k. */
    fun niceStep(raw: Double): Double {
        if (raw <= 0) return 1.0
        val e = 10.0.pow(kotlin.math.floor(kotlin.math.log10(raw)))
        val f = raw / e
        return e * when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 2.5 -> 2.5; f <= 5 -> 5.0; else -> 10.0 }
    }

    /** Ein Kilometer (der letzte darf kürzer sein): [km] = Länge, [sec] = Zeit, [climb] = Höhe am Ende minus Höhe am Anfang. */
    data class Split(val index: Int, val km: Double, val sec: Double, val hr: Double?, val climb: Double?) {
        /** Sekunden pro Kilometer. */
        val pace get() = sec / km
        val full get() = km > 0.99
    }

    /** Kilometer-Zeiten aus der Strecke; der Rest am Ende zählt ab 200 m. */
    fun splits(d: Data): List<Split> {
        val pts = d.t.indices.mapNotNull { i -> d.km[i]?.let { Triple(d.t[i].toDouble(), it, i) } }
        if (pts.size < 10) return emptyList()
        val total = pts.last().second
        if (total < 1) return emptyList()
        // Zeitpunkt, an dem eine Strecke erreicht ist – zwischen zwei Messpunkten gerade verbunden
        fun timeAt(km: Double): Double {
            val k = pts.indexOfFirst { it.second >= km }
            if (k <= 0) return pts[if (k < 0) pts.lastIndex else 0].first
            val (t0, k0) = pts[k - 1]; val (t1, k1) = pts[k]
            return if (k1 - k0 < 1e-9) t1 else t0 + (t1 - t0) * (km - k0) / (k1 - k0)
        }
        val out = mutableListOf<Split>()
        var from = 0.0
        while (from < total - 1e-6) {
            val to = minOf(from + 1, total)
            val len = to - from
            if (len < 0.2) break
            val t0 = timeAt(from); val t1 = timeAt(to)
            val idx = d.t.indices.filter { d.t[it] >= t0 && d.t[it] <= t1 }
            val hr = idx.mapNotNull { d.hr[it] }.takeIf { it.isNotEmpty() }?.average()
            val alt = idx.mapNotNull { d.alt[it] }
            if (t1 > t0) out += Split(out.size + 1, len, t1 - t0, hr, if (alt.size >= 2) alt.last() - alt.first() else null)
            from = to
        }
        return out
    }

    /** Achse eines Diagramms: Bereich und beschriftete Striche. */
    data class Axis(val lo: Double, val hi: Double, val ticks: List<Pair<Double, String>>)

    /** Sekunden als „5:12“ bzw. „1:02:30“. */
    fun clock(sec: Double): String {
        val s = Math.round(sec).toInt()
        return if (s >= 3600) "${s / 3600}:${"%02d".format(s % 3600 / 60)}:${"%02d".format(s % 60)}" else "${s / 60}:${"%02d".format(s % 60)}"
    }

    /** Tempo in km/h → Pace „5:12“ je [per] Kilometer (1 = pro km, 0,1 = pro 100 m); „–“ im Stand. */
    fun pace(kmh: Double, per: Double = 1.0): String = if (kmh < 0.3) "–" else clock(3600 * per / kmh)

    /**
     * Pace-Achse über Tempo-Werte (km/h, schnell = oben): Stehen und Gehpausen sprengen die Achse nicht,
     * sie laufen unten am Rand. Striche auf runden Zeiten (5/10/15/30/60 s …).
     */
    fun paceAxis(speeds: List<Double?>, per: Double = 1.0, moving: Double = 4.0): Axis? {
        val v = speeds.filterNotNull().filter { it >= moving }.sorted()
        if (v.size < 2) return null
        val fast = 3600 * per / v[((v.size - 1) * 0.99).toInt()]
        // Langsamster Bereich: 5 % außen vor, höchstens das Doppelte der schnellsten Pace
        val slow = (3600 * per / v[((v.size - 1) * 0.05).toInt()]).coerceIn(fast + 10, maxOf(fast * 2, fast + 10))
        val step = listOf(5, 10, 15, 30, 60, 120, 300, 600).firstOrNull { (slow - fast) / it <= 4 } ?: 600
        val lo = slow + step * 0.5; val hi = (fast - step * 0.5).coerceAtLeast(fast * 0.6)
        val ticks = generateSequence((ceil(hi / step) * step)) { it + step }.takeWhile { it <= lo + 1e-6 }.toList()
        return Axis(3600 * per / lo, 3600 * per / hi, ticks.map { 3600 * per / it to clock(it) })
    }

    /** Achse für Werte, bei denen Pausen (0 oder weit unter dem Üblichen) nicht den Maßstab bestimmen, z. B. Schrittfrequenz. */
    fun steadyAxis(values: List<Double?>): Axis? {
        val all = values.filterNotNull().filter { it > 0 }.sorted()
        if (all.size < 2) return null
        val med = all[all.size / 2]
        val v = all.filter { it >= med * 0.75 }
        val step = niceStep((v.last() - v.first()).coerceAtLeast(6.0) / 3)
        val lo = kotlin.math.floor(v.first() / step) * step; val hi = (ceil(v.last() / step) * step).coerceAtLeast(lo + step)
        return Axis(lo, hi, generateSequence(lo) { it + step }.takeWhile { it <= hi + 1e-6 }.map { it to it.toInt().toString() }.toList())
    }

    /** Pulszone 1–5 aus den Obergrenzen von Z1–Z4. */
    fun hrZone(bpm: Double, bounds: List<Double>): Int = bounds.indexOfFirst { bpm <= it }.let { if (it < 0) bounds.size + 1 else it + 1 }

    /** Dauer-Beschriftung der Leistungskurve: 5 s, 1 min, 20 min, 1 h. */
    fun durLabel(sec: Int): String = when {
        sec < 60 -> "$sec s"
        sec < 3600 -> "${sec / 60} min"
        sec % 3600 == 0 -> "${sec / 3600} h"
        else -> "${sec / 3600}:${"%02d".format((sec % 3600) / 60)} h"
    }

    /** Position einer Dauer auf der logarithmischen x-Achse (0..1). */
    fun logX(sec: Int, minSec: Int, maxSec: Int): Float =
        if (maxSec <= minSec) 0f else ((ln(sec.toDouble()) - ln(minSec.toDouble())) / (ln(maxSec.toDouble()) - ln(minSec.toDouble()))).toFloat().coerceIn(0f, 1f)

    private fun hm(sec: Int): String = if (sec >= 3600) "${sec / 3600}:${"%02d".format((sec % 3600) / 60)} h" else "${sec / 60}:${"%02d".format(sec % 60)}"
    private fun Double.fmt1() = String.format(I18n.locale, "%.1f", this)

    /** Erfundene Beispielfahrt für die Demo und Tests: Einfahren, 3 × 8 min Schwelle, Sprints, Ausfahren, welliges Profil. */
    fun demo(durationSec: Int = 4320, km: Double = 28.41, step: Int = 5, seed: Long = 3): JSONObject {
        val rnd = java.util.Random(seed)
        var hr = 92.0
        // Erst alle Punkte, dann das Tempo so strecken, dass die Strecke genau stimmt
        class P(val t: Int, val w: Double, val hr: Double, val cad: Int, val v: Double, val alt: Double)
        val raw = (0..durationSec / step).map { i ->
            val t = i * step; val m = t / 60.0
            val target = when {
                m < 12 -> 130 + m * 4.5
                m < 54 && ((m - 12) % 14) < 8 -> 246.0
                m < 54 -> 158.0
                m < 62 -> if (((m - 54) * 60).toInt() % 120 < 12) 620.0 else 168.0
                else -> (166 - (m - 62) * 2.4).coerceAtLeast(130.0)
            }
            val coast = rnd.nextDouble() < 0.04
            val w = if (coast) 0.0 else (target + rnd.nextGaussian() * target * 0.14).coerceAtLeast(0.0)
            val alt = 120 + 18 * kotlin.math.sin(m / 9) + 9 * kotlin.math.sin(m / 3.1 + 1)
            val v = (km / (durationSec / 3600.0)) * (0.82 + 0.25 * (w / 230).coerceAtMost(1.6) * 0.6) + rnd.nextGaussian() * 0.8 - 3 * kotlin.math.cos(m / 9)
            val hrTarget = 96 + w.coerceAtMost(350.0) * 0.28
            hr += (hrTarget - hr) * 0.12
            val cad = if (coast) 0 else (86 + rnd.nextGaussian() * 4 + (if (target > 400) 14 else 0)).toInt()
            P(t, w, hr, cad, v.coerceAtLeast(0.0), alt)
        }
        val k = km / raw.sumOf { it.v / 3600 * step }.coerceAtLeast(1e-6); var dist = 0.0
        val lines = raw.map { p ->
            dist += p.v * k / 3600 * step
            "t=${p.t} ${p.w.toInt()}W hr${p.hr.toInt()} cad${p.cad} ${"%.1f".format(java.util.Locale.ROOT, p.v * k)}km/h " +
                "${"%.2f".format(java.util.Locale.ROOT, dist)}km alt${"%.1f".format(java.util.Locale.ROOT, p.alt)}m"
        }
        return JSONObject().put("status", "ok").put("stream", JSONObject().put("samples", org.json.JSONArray(lines)))
    }

    /** Erfundener Beispiellauf: Einlaufen, zügiger Mittelteil, Trinkpause, Auslaufen auf welliger Runde. */
    fun demoRun(durationSec: Int = 2900, km: Double = 10.04, step: Int = 4, seed: Long = 5): JSONObject {
        val rnd = java.util.Random(seed)
        val base = km / (durationSec / 3600.0)
        // Erst das Tempo je Punkt, dann so strecken, dass die Strecke genau stimmt
        val n = durationSec / step
        val raw = (0..n).map { i ->
            val x = i.toDouble() / n
            val f = when { x < 0.18 -> 0.90 + x * 0.35; x < 0.42 -> 1.02; x < 0.70 -> 1.12; x < 0.71 -> 0.0; x < 0.86 -> 1.03; else -> 0.94 }
            if (f == 0.0) 0.0 else base * f * (1 - 0.05 * kotlin.math.sin(x * 14)) + rnd.nextGaussian() * 0.22
        }
        val k = km / raw.sumOf { it / 3600 * step }
        var dist = 0.0; var hr = 98.0
        val lines = raw.mapIndexed { i, v0 ->
            val v = (v0 * k).coerceAtLeast(0.0)
            if (i > 0) dist += v / 3600 * step
            val x = i.toDouble() / n
            hr += ((if (v < 3) 124.0 else 92 + v * 5.0 + x * 8) - hr) * 0.05
            val cad = if (v < 3) 0 else (164 + (v - base) * 3.4 + rnd.nextGaussian() * 1.6).toInt()
            val alt = 62 + 11 * kotlin.math.sin(x * 9) + 5 * kotlin.math.sin(x * 23 + 1)
            "t=${i * step} hr${hr.toInt()} cad$cad ${"%.1f".format(java.util.Locale.ROOT, v)}km/h " +
                "${"%.3f".format(java.util.Locale.ROOT, dist)}km alt${"%.1f".format(java.util.Locale.ROOT, alt)}m"
        }
        return JSONObject().put("status", "ok").put("stream", JSONObject().put("samples", org.json.JSONArray(lines)))
    }

    /** Beispielpuls ohne Tempo und Strecke (Becken, Kraft): Belastung und Pausen im Wechsel. */
    fun demoHr(durationSec: Int = 1860, step: Int = 5, seed: Long = 9): JSONObject {
        val rnd = java.util.Random(seed)
        var hr = 92.0
        val lines = (0..durationSec / step).map { i ->
            val target = if ((i * step) % 330 < 270) 138.0 else 112.0
            hr += (target - hr) * 0.08
            "t=${i * step} hr${(hr + rnd.nextGaussian()).toInt()}"
        }
        return JSONObject().put("status", "ok").put("stream", JSONObject().put("samples", org.json.JSONArray(lines)))
    }
}
