package health.athletedata.app

import kotlin.math.sqrt

/** Farbfamilien je Sportart: für die Poster und für die Bilder in der App dieselben. */
object Ramps {
    private val dark = mapOf(
        "ride" to longArrayOf(0xFF1A5C48, 0xFF2F9D78, 0xFF8FDDB0, 0xFFF2FBDC),
        "run" to longArrayOf(0xFF6E2D18, 0xFFC4562A, 0xFFF09A5E, 0xFFFFEBCF),
        "swim" to longArrayOf(0xFF174B73, 0xFF2B82B5, 0xFF7CC8E6, 0xFFE8F9FD),
        "strength" to longArrayOf(0xFF40347A, 0xFF6F5BC0, 0xFFA997E8, 0xFFF0EBFF),
    )
    private val paper = mapOf(
        "ride" to longArrayOf(0xFFB4CFBF, 0xFF5FA384, 0xFF1F7A58, 0xFF0C3F2E),
        "run" to longArrayOf(0xFFE9C3A8, 0xFFDC8A5A, 0xFFBC4E1C, 0xFF6B220A),
        "swim" to longArrayOf(0xFFB5D0DE, 0xFF6AA5C7, 0xFF1F6F9C, 0xFF0D3B5A),
        "strength" to longArrayOf(0xFFCBC2E2, 0xFF9485C8, 0xFF5F4B9E, 0xFF2F2160),
    )
    private val darkBase = mapOf("ride" to 0xFF56BD93, "run" to 0xFFE58A5A, "swim" to 0xFF5BA8CF, "strength" to 0xFFA08BD8,
        "walk" to 0xFFB5B06C, "hike" to 0xFFB5B06C, "row" to 0xFFC98BA8)
    private val paperBase = mapOf("ride" to 0xFF1F7A58, "run" to 0xFFC4561F, "swim" to 0xFF1F6F9C, "strength" to 0xFF5F4B9E,
        "walk" to 0xFF76702A, "hike" to 0xFF76702A, "row" to 0xFF9A4A70)

    /** Von locker nach hart: auf dunklem Grund heller, auf hellem Grund dunkler werdend. */
    fun of(sport: String, light: Boolean): IntArray {
        (if (light) paper else dark)[sport]?.let { r -> return r.map { it.toInt() }.toIntArray() }
        val b = base(sport, light) ?: return of("ride", light)
        return if (light) intArrayOf(mix(b, WHITE, 0.62f), mix(b, WHITE, 0.32f), b, mix(b, BLACK, 0.5f))
        else intArrayOf(mix(b, BLACK, 0.55f), mix(b, BLACK, 0.22f), mix(b, WHITE, 0.25f), mix(b, WHITE, 0.8f))
    }

    /** Grundfarbe der Sportart; null bei unbekannten Sportarten. */
    fun base(sport: String, light: Boolean): Int? = (if (light) paperBase else darkBase)[sport]?.toInt()

    /** Zonenfarben Z1–Z7 in gedeckten Tönen, von kühl nach heiß und zur Farbwelt der Sportart hin verschoben. */
    fun zones(sport: String, light: Boolean): IntArray = (when {
        sport == "ride" && light -> longArrayOf(0xFF8A9A94, 0xFF3E8296, 0xFF1F7A58, 0xFF6E9A2E, 0xFFBE9416, 0xFFC4661F, 0xFFB0403A)
        sport == "ride" -> longArrayOf(0xFF5E7C76, 0xFF3F97AC, 0xFF4DB885, 0xFFA6CF6B, 0xFFE6C75C, 0xFFE9955A, 0xFFDC625A)
        sport == "run" && light -> longArrayOf(0xFF9C908C, 0xFF6B7FA8, 0xFFA08A2E, 0xFFD0901C, 0xFFC4561F, 0xFFA8302C, 0xFF7E2F5E)
        sport == "run" -> longArrayOf(0xFF85787C, 0xFF7990BA, 0xFFBDA96C, 0xFFF0B85C, 0xFFF0864C, 0xFFDF534A, 0xFFB44C88)
        sport == "swim" && light -> longArrayOf(0xFF8A98A4, 0xFF1F6F9C, 0xFF16858A, 0xFF4F9A5E, 0xFFBE9A1C, 0xFFC4661F, 0xFFB0403A)
        sport == "swim" -> longArrayOf(0xFF64788C, 0xFF3F8BCB, 0xFF41B5BC, 0xFF8FD6A4, 0xFFE4D06C, 0xFFE9995C, 0xFFDC625A)
        light -> longArrayOf(0xFF8E949E, 0xFF2F6FB0, 0xFF2E8C5C, 0xFFC09A1E, 0xFFC4661F, 0xFFB5383E, 0xFF7C45A8)
        else -> longArrayOf(0xFF7C8592, 0xFF4A8BD0, 0xFF4DB885, 0xFFE4C25A, 0xFFE78E4C, 0xFFDB5558, 0xFFA66CD2)
    }).map { it.toInt() }.toIntArray()

    fun tone(ramp: IntArray, f: Float): Int {
        val x = f.coerceIn(0f, 1f) * (ramp.size - 1); val i = x.toInt().coerceAtMost(ramp.size - 2)
        return mix(ramp[i], ramp[i + 1], x - i)
    }

    fun mix(a: Int, b: Int, f: Float): Int {
        fun ch(sh: Int) = (((a ushr sh) and 0xFF) * (1 - f) + ((b ushr sh) and 0xFF) * f).toInt() shl sh
        return 0xFF000000.toInt() or ch(16) or ch(8) or ch(0)
    }
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
}

/** Verlauf der Anstrengung: Leistung, sonst Tempo, sonst Puls; [at] und [byKm] liefern 0 (locker) bis 1 (hart). */
class Effort(val label: String, val lo: String, val hi: String, val at: (Double) -> Float, val byKm: (Double) -> Float,
    /** Messwerte zu 0 und 1; [pulse] = der Verlauf ist der Puls selbst. */
    val from: Double = 0.0, val to: Double = 1.0, val pulse: Boolean = false) {
    companion object {
        fun of(sport: String, d: RideStream.Data?): Effort? {
            if (d == null) return null
            val n = 220
            val watts = sport == "ride" && d.has(d.watts) && d.watts.any { (it ?: 0.0) > 0 }
            val pace = sport == "run" && d.has(d.speed)
            val ch = when { watts -> d.watts; pace -> d.speed; d.has(d.hr) -> d.hr; else -> return null }
            val b = RideStream.buckets(d, ch, n)
            val s = b.indices.map { i -> (i - 2..i + 2).mapNotNull { b.getOrNull(it) }.takeIf { it.isNotEmpty() }?.average() }
            val v = s.filterNotNull().sorted(); if (v.size < 10) return null
            val lo = v[(v.size * 0.05).toInt()]; val hi = v[((v.size - 1) * 0.97).toInt()]; if (hi - lo < 1e-6) return null
            fun norm(x: Double?) = (((x ?: lo) - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
            fun at(f: Double): Float { val x = (f * n - 0.5).coerceIn(0.0, n - 1.0); val i = x.toInt().coerceAtMost(n - 2); val u = (x - i).toFloat(); return norm(s[i]) * (1 - u) + norm(s[i + 1]) * u }
            // Zuordnung Kilometer → Zeit über den Kilometerstand der Aufzeichnung
            val kms = d.km; val known = kms.indices.filter { kms[it] != null }
            val total = known.lastOrNull()?.let { kms[it] } ?: 0.0
            val byKm: (Double) -> Float = if (known.size < 20 || total <= 0) { _ -> 0.5f } else { km ->
                var i = known.binarySearchBy(km) { kms[it] }; if (i < 0) i = (-i - 1).coerceAtMost(known.size - 1)
                at((d.t[known[i]] - d.start).toDouble() / d.duration)
            }
            fun f0(x: Double) = Math.round(x).toString()
            return when {
                watts -> Effort(t("Leistung", "Power"), f0(lo) + " W", f0(hi) + " W", ::at, byKm, lo, hi)
                pace -> Effort("Pace", RideStream.pace(lo), RideStream.pace(hi) + " /km", ::at, byKm, lo, hi)
                else -> Effort(t("Puls", "Heart rate"), f0(lo), f0(hi) + " bpm", ::at, byKm, lo, hi, true)
            }
        }
    }
}

/** Feine Linien in wachsendem Abstand zur Strecke, wie Höhenlinien auf einer Wanderkarte (reiner Schmuck, keine Höhen). */
object Contours {
    /** Eine Linie als Einzelstücke x1, y1, x2, y2 …; [major] = jede vierte, [fade] nimmt nach außen ab. */
    class Line(val pts: FloatArray, val major: Boolean, val fade: Float)

    fun of(xy: List<Pair<Float, Float>>, w: Float, t: Float, b: Float): List<Line> {
        val s = 12f; val nx = (w / s).toInt() + 3; val ny = ((b - t) / s).toInt() + 3; val x0 = -s; val y0 = t - s
        if (xy.size < 2 || ny < 3) return emptyList()
        val pts = xy.filterIndexed { i, _ -> i % maxOf(1, xy.size / 160) == 0 } + xy.last()
        var f = Array(ny) { j -> FloatArray(nx) { i ->
            val x = x0 + i * s; val y = y0 + j * s; var best = Float.MAX_VALUE
            for (q in 1 until pts.size) {
                val (ax, ay) = pts[q - 1]; val (bx, by) = pts[q]; val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy
                val u = if (l2 == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / l2).coerceIn(0f, 1f)
                val ex = ax + u * dx - x; val ey = ay + u * dy - y; val d = ex * ex + ey * ey; if (d < best) best = d
            }
            sqrt(best)
        } }
        repeat(6) { val o = f; f = Array(ny) { j -> FloatArray(nx) { i -> var sum = 0f; var n = 0
            for (dj in -1..1) for (di in -1..1) { val v = o.getOrNull(j + dj)?.getOrNull(i + di) ?: continue; sum += v; n++ }; sum / n } } }
        val out = mutableListOf<Line>()
        var level = 38f; var step = 26f; var i = 0
        while (level < 620f) {
            val seg = ArrayList<Float>()
            for (j in 0 until ny - 1) for (q in 0 until nx - 1) {
                val a = f[j][q]; val c = f[j][q + 1]; val d = f[j + 1][q + 1]; val e = f[j + 1][q]
                if (minOf(a, c, minOf(d, e)) >= level || maxOf(a, c, maxOf(d, e)) < level) continue
                val px = x0 + q * s; val py = y0 + j * s
                val cut = ArrayList<Pair<Float, Float>>(4)
                fun edge(v0: Float, v1: Float, ax: Float, ay: Float, bx: Float, by: Float) { if ((v0 < level) != (v1 < level)) { val u = (level - v0) / (v1 - v0); cut += (ax + (bx - ax) * u) to (ay + (by - ay) * u) } }
                edge(a, c, px, py, px + s, py); edge(c, d, px + s, py, px + s, py + s); edge(d, e, px + s, py + s, px, py + s); edge(e, a, px, py + s, px, py)
                var m = 0; while (m + 1 < cut.size) { seg += cut[m].first; seg += cut[m].second; seg += cut[m + 1].first; seg += cut[m + 1].second; m += 2 }
            }
            if (seg.isNotEmpty()) out += Line(seg.toFloatArray(), i % 4 == 0, 1f - level / 620f)
            level += step; step *= 1.045f; i++
        }
        return out
    }
}
