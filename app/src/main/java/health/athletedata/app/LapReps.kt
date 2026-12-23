package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max

/**
 * Wiederholungen einer Intervall-Einheit aus den Runden der Uhr: Belastung und Pause wechseln sich ab, und die
 * Belastungen sind gleich lang (Zeit oder Strecke). Automatische Kilometer-Runden zählen nicht als Intervall.
 */
object LapReps {
    data class Rep(val start: Double, val sec: Double, val meters: Double?, val watts: Double?, val hr: Double?) {
        val kmh get() = if (meters != null && meters > 0 && sec > 0) meters / sec * 3.6 else null
    }

    /** [byDistance] = die Wiederholungen haben die gleiche Strecke (8 × 400 m), sonst die gleiche Zeit (6 × 20 s). */
    data class Result(val reps: List<Rep>, val byDistance: Boolean) {
        val label: String get() {
            val n = reps.size
            if (byDistance) return "$n × ${Math.round(reps.mapNotNull { it.meters }.average() / 10) * 10} m"
            val s = Math.round(reps.map { it.sec }.average()).toInt()
            return "$n × " + if (s >= 60 && s % 60 == 0) "${s / 60} min" else if (s > 90) "%d:%02d min".format(s / 60, s % 60) else "$s s"
        }
    }

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun same(a: Double, b: Double) = abs(a - b) <= max(1.5, 0.02 * b)
    private fun sameM(a: Double?, b: Double?) = a != null && b != null && b >= 50 && abs(a - b) <= max(6.0, 0.015 * b)

    private fun rows(arr: JSONArray?, start: String, sec: String, m: String): List<Rep> =
        (0 until (arr?.length() ?: 0)).mapNotNull { arr!!.optJSONObject(it) }.mapNotNull { l ->
            val s = l.d(sec)?.takeIf { it > 0 } ?: return@mapNotNull null
            Rep(l.d(start) ?: return@mapNotNull null, s, l.d(m), l.d("avgWatts"), l.d("avgHr"))
        }

    /** [detail] = Antwort von get_activity_detail; fehlende Puls- und Wattwerte kommen aus dem Verlauf [trace]. */
    fun find(detail: JSONObject?, trace: RideStream.Data? = null): Result? {
        val plain = rows(detail?.optJSONObject("activity")?.optJSONArray("laps"), "startSec", "durationSec", "distanceMeters")
        // Bei vielen Runden kürzt der Server die Liste; die Lauf-Werte je Runde sind dann vollständiger
        val dyn = rows(detail?.optJSONObject("lap_dynamics")?.optJSONArray("laps"), "start_s", "duration_s", "distance_m")
        val laps = (if (dyn.size > plain.size) dyn else plain).sortedBy { it.start }
        if (laps.size < 4) return null
        var best: Pair<List<Int>, Boolean>? = null
        for (byDist in listOf(false, true)) for (i in laps.indices) {
            fun match(a: Rep, b: Rep) = if (byDist) sameM(a.meters, b.meters) else same(a.sec, b.sec)
            val idx = mutableListOf(i)
            while (idx.last() + 2 < laps.size && match(laps[idx.last() + 2], laps[i]) && !match(laps[idx.last() + 1], laps[i])) idx += idx.last() + 2
            if (idx.size < (if (laps[i].sec >= 180) 2 else 3)) continue
            val rest = idx.dropLast(1).map { laps[it + 1] }
            // Belastung muss klar härter sein als die Pause dazwischen (Watt oder Tempo)
            fun avg(l: List<Rep>, f: (Rep) -> Double?) = l.mapNotNull(f).takeIf { it.size == l.size }?.average()
            val work = idx.map { laps[it] }
            val w = avg(work) { it.watts }; val rw = avg(rest) { it.watts }
            val v = avg(work) { it.kmh }; val rv = avg(rest) { it.kmh }
            val hard = if (w != null && rw != null) w > rw * 1.1 else if (v != null && rv != null) v > rv * 1.05 else false
            if (hard && idx.size > (best?.first?.size ?: 0)) best = idx.toList() to byDist
        }
        val (idx, byDist) = best ?: return null
        fun mean(ch: List<Double?>?, r: Rep): Double? {
            val d = trace ?: return null; val c = ch ?: return null
            return d.t.indices.filter { d.t[it] - d.start >= r.start && d.t[it] - d.start < r.start + r.sec }.mapNotNull { c[it] }.takeIf { it.isNotEmpty() }?.average()
        }
        return Result(idx.map { laps[it] }.map { it.copy(watts = it.watts ?: mean(trace?.watts, it), hr = it.hr ?: mean(trace?.hr, it)) }, byDist)
    }
}
