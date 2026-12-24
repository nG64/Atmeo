package health.athletedata.app

import org.json.JSONObject

/** Verlauf einer Nacht aus Garmins sleepLevelsMap, in gleich lange Stücke zerlegt – für das Nachtbild und den Tagesring. */
object NightCurve {
    const val AWAKE = 0; const val REM = 1; const val LIGHT = 2; const val DEEP = 3
    private val keys = listOf("awake", "rem", "light", "deep")
    private val level = floatArrayOf(0.17f, 0.50f, 0.72f, 1f)

    /** [stages] = Phase je Stück (−1 = keine Aufzeichnung); [depth] = Tiefe 0..1, an den Übergängen weich. Zeiten in Sekunden. */
    class Night(val start: Long, val end: Long, val stages: IntArray, val depth: FloatArray) {
        private fun index(f: Float) = (f * stages.size).toInt().coerceIn(0, stages.size - 1)
        fun stage(f: Float) = stages[index(f)]
        fun time(f: Float) = start + ((end - start) * f.toDouble()).toLong()
        /** Tiefe zu einer Uhrzeit in Sekunden; null außerhalb der Nacht oder in einer Lücke. */
        fun depthAt(sec: Long): Float? { if (sec < start || sec >= end) return null; val i = index(((sec - start).toDouble() / (end - start)).toFloat()); return depth[i].takeIf { stages[i] >= 0 } }
    }

    fun name(stage: Int) = when (stage) {
        AWAKE -> t("Wach", "Awake"); REM -> "REM"; LIGHT -> t("Leichtschlaf", "Light sleep"); DEEP -> t("Tiefschlaf", "Deep sleep"); else -> t("Keine Aufzeichnung", "Not recorded")
    }

    fun parse(rec: JSONObject?, n: Int = 108): Night? {
        val map = rec?.optJSONObject("sleepLevelsMap") ?: return null
        data class Seg(val stage: Int, val a: Long, val b: Long)
        val segs = keys.flatMapIndexed { s, k ->
            map.optJSONArray(k).objects().map { Seg(s, it.optLong("startTimeInSeconds"), it.optLong("endTimeInSeconds")) }
        }.filter { it.a > 0 && it.b > it.a }
        if (segs.isEmpty() || n < 2) return null
        val t0 = segs.minOf { it.a }; val t1 = segs.maxOf { it.b }
        if (t1 - t0 !in 600..86_400) return null
        val stages = IntArray(n) { i ->
            val a = t0 + (t1 - t0) * i / n; val b = t0 + (t1 - t0) * (i + 1) / n
            // Kurz wach zu sein dauert oft nur wenige Minuten: doppelt zählen, sonst verschwindet es im Bild
            val sum = LongArray(4); segs.forEach { s -> val o = minOf(b, s.b) - maxOf(a, s.a); if (o > 0) sum[s.stage] += if (s.stage == AWAKE) 2 * o else o }
            sum.indices.maxByOrNull { sum[it] }?.takeIf { sum[it] > 0 } ?: -1
        }
        val w = floatArrayOf(1f, 2f, 3f, 2f, 1f)
        val depth = FloatArray(n) { i ->
            if (stages[i] < 0) return@FloatArray 0f
            var s = 0f; var c = 0f
            for (k in -2..2) { val st = stages.getOrNull(i + k)?.takeIf { it >= 0 } ?: continue; s += level[st] * w[k + 2]; c += w[k + 2] }
            s / c
        }
        return Night(t0, t1, stages, depth)
    }
}
