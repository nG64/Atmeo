package health.athletedata.app

import kotlin.math.max

/** Anstiege aus dem Höhenverlauf einer Einheit. */
object Climbs {
    data class Climb(
        val fromKm: Double, val toKm: Double, val gain: Double, /** Ø-Steigung in %. */ val avg: Double, /** Steilste 100 m in %. */ val steepest: Double,
        val seconds: Int, val watts: Double?, val wkg: Double?, val hr: Double?,
    ) { val km get() = toKm - fromKm }

    private const val STEP = 0.05 // km

    /** Höhe alle 50 m, leicht geglättet; leer ohne Höhe und Strecke. */
    fun profile(d: RideStream.Data): List<Double> {
        val pts = d.km.indices.mapNotNull { i -> val k = d.km[i]; val a = d.alt[i]; if (k != null && a != null) k to a else null }
        if (pts.size < 20) return emptyList()
        val first = pts.first().first; val n = ((pts.last().first - first) / STEP).toInt()
        if (n < 4) return emptyList()
        var j = 0
        val raw = (0..n).map { s ->
            val x = first + s * STEP
            while (j < pts.size - 2 && pts[j + 1].first < x) j++
            val (k0, a0) = pts[j]; val (k1, a1) = pts[j + 1]
            if (k1 <= k0) a1 else a0 + (a1 - a0) * ((x - k0) / (k1 - k0)).coerceIn(0.0, 1.0)
        }
        return raw.indices.map { i -> val w = minOf(2, i, raw.lastIndex - i); raw.subList(i - w, i + w + 1).average() }
    }

    /** Anstiege als Paare von Profil-Stellen. */
    fun spans(alt: List<Double>, run: Boolean): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        fun emit(a: Int, b: Int) {
            var s = a; var e = b
            // Flacher Anlauf und Auslauf (unter 1,5 % auf 100 m) gehören nicht dazu
            while (e - s > 4 && alt[s + 2] - alt[s] < 1.5) s++
            while (e - s > 4 && alt[e] - alt[e - 2] < 1.5) e--
            val len = (e - s) * STEP * 1000; val gain = alt[e] - alt[s]
            if (len >= (if (run) 300 else 500) - 1e-6 && gain >= (if (run) 20 else 25) && gain / len >= 0.03) out += s to e
        }
        var low = 0; var peak = 0
        for (j in 1 until alt.size) {
            if (alt[j] > alt[peak]) peak = j
            else if (alt[j] < alt[low] || alt[peak] - alt[j] >= 10 || (j - peak) * STEP > 0.5) { emit(low, peak); low = j; peak = j }
        }
        if (alt.isNotEmpty()) emit(low, peak)
        return out
    }

    private fun timeAt(d: RideStream.Data, km: Double): Int {
        var prev = -1
        for (i in d.km.indices) {
            val k = d.km[i] ?: continue
            if (k >= km) {
                if (prev < 0) return d.t[i]
                val k0 = d.km[prev]!!
                return (d.t[prev] + (d.t[i] - d.t[prev]) * if (k > k0) (km - k0) / (k - k0) else 1.0).toInt()
            }
            prev = i
        }
        return d.t.last()
    }

    fun find(d: RideStream.Data, run: Boolean, weightKg: Double?): List<Climb> {
        val alt = profile(d); if (alt.isEmpty()) return emptyList()
        val first = d.km.indices.first { d.km[it] != null && d.alt[it] != null }.let { d.km[it]!! }
        return spans(alt, run).map { (s, e) ->
            val a = first + s * STEP; val b = first + e * STEP; val gain = alt[e] - alt[s]
            val steep = (s..max(s, e - 2)).maxOf { (alt[minOf(e, it + 2)] - alt[it]) / 100 * 100 }
            val t0 = timeAt(d, a); val t1 = timeAt(d, b)
            fun mean(ch: List<Double?>) = d.t.indices.filter { d.t[it] in t0..t1 }.mapNotNull { ch[it] }.takeIf { it.isNotEmpty() }?.average()
            val w = mean(d.watts)
            Climb(a, b, gain, gain / ((b - a) * 1000) * 100, steep, t1 - t0, w, if (w != null && weightKg != null && weightKg > 0) w / weightKg else null, mean(d.hr))
        }
    }
}
