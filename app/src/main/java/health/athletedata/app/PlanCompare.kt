package health.athletedata.app

import org.json.JSONObject
import kotlin.math.abs

/** Soll und Ist im Verlauf: Zielband je Planschritt gegen gefahrene Leistung (Rad) oder Pace (Laufen). */
object PlanCompare {
    data class Step(val start: Int, val seconds: Int, val lo: Double?, val hi: Double?, val mean: Double? = null) {
        val judged get() = lo != null && mean != null
        /** Gleiche Toleranz wie beim Intervall-Vergleich. */
        val hit get() = judged && mean!! >= lo!! * 0.98 && mean <= hi!! * 1.05
    }
    /** [points] = (Sekunde der Aufzeichnung, Wert, geglättet); [offset] = Beginn des Plans in der Aufzeichnung. */
    data class Result(val pace: Boolean, val steps: List<Step>, val offset: Int, val points: List<Pair<Int, Double>>, val duration: Int, val sentence: String) {
        val judged get() = steps.count { it.judged }
        val hits get() = steps.count { it.hit }
    }

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONObject.band(k: String) = optJSONArray(k).range() ?: d(k)?.let { it to it }

    fun planSteps(session: JSONObject, ftp: Double?): List<Step> {
        val sport = session.optString("sport"); val run = sport.equals("run", true)
        val out = mutableListOf<Step>(); var t = 0
        fun add(b: JSONObject) {
            val sec = Math.round(Workout.seconds(b, sport)).toInt(); if (sec <= 0) return
            val band = if (run) b.band("targetPaceSecPerKm") else b.band("targetPowerWatts")
                ?: b.band("targetFtpPct")?.let { (a, c) -> ftp?.let { f -> a * f / 100 to c * f / 100 } }
            val ok = band?.takeIf { it.first > 0 && it.second > 0 }?.let { minOf(it.first, it.second) to maxOf(it.first, it.second) }
            out += Step(t, sec, ok?.first, ok?.second); t += sec
        }
        session.optJSONObject("workoutBlocks")?.optJSONArray("blocks").objects().forEach { b ->
            if (b.optString("kind") == "interval") repeat(b.optInt("repeats", 1).coerceIn(0, 100)) {
                b.optJSONObject("work")?.let(::add); b.optJSONObject("rest")?.let(::add)
            } else add(b)
        }
        return out
    }

    /**
     * null, wenn nichts Ehrliches zu zeigen ist: falsche Sportart, weniger als zwei Schritte mit Ziel, kein Verlauf,
     * Dauer weicht über 20 % ab oder die erste harte Wiederholung lässt sich nicht finden (±5 min).
     */
    fun compare(session: JSONObject?, data: RideStream.Data?, ftp: Double?, actualSec: Double?): Result? {
        if (session == null || data == null) return null
        val sport = session.optString("sport"); val pace = sport.equals("run", true)
        if (!pace && !sport.equals("ride", true)) return null
        val steps = planSteps(session, ftp)
        if (steps.count { it.lo != null } < 2) return null
        val planned = steps.sumOf { it.seconds }
        val actual = actualSec ?: data.duration.toDouble()
        if (planned <= 0 || abs(actual / planned - 1) > 0.2) return null
        val raw = data.t.indices.mapNotNull { i ->
            val v = if (pace) data.speed[i]?.takeIf { it > 3 }?.let { 3600 / it } else data.watts[i]
            v?.let { data.t[i] - data.start to it }
        }
        if (raw.size < 20) return null

        fun mean(from: Int, to: Int): Double? {
            var sum = 0.0; var n = 0
            for ((t, v) in raw) if (t >= from && t < to) { sum += v; n++ }
            return if (n == 0) null else sum / n
        }
        /** Wie „hart“ ein Wert ist: bei Pace zählt das Tempo. */
        fun effort(v: Double) = if (pace) 1000 / v else v
        fun mid(s: Step) = (s.lo!! + s.hi!!) / 2
        val targeted = steps.filter { it.lo != null }
        val top = targeted.maxOf { effort(mid(it)) }
        val hard = targeted.first { effort(mid(it)) >= top * 0.98 }
        val flank = (hard.seconds / 2).coerceIn(30, 240)
        var best: Int? = null; var bestScore = -1e18
        // von der Mitte nach außen: bei Gleichstand gewinnt der kleinste Versatz
        for (off in (0..300 step 5).flatMap { if (it == 0) listOf(0) else listOf(it, -it) }) {
            val from = hard.start + off
            val inside = mean(from, from + hard.seconds)?.let(::effort) ?: continue
            val around = listOfNotNull(mean(from - flank, from), mean(from + hard.seconds, from + hard.seconds + flank)).map(::effort)
            if (around.isEmpty()) continue
            val score = inside - around.average()
            if (score > bestScore + top * 0.003) { bestScore = score; best = off }
        }
        val off = best ?: return null
        val found = mean(hard.start + off, hard.start + off + hard.seconds)?.let(::effort) ?: return null
        if (found / effort(mid(hard)) !in 0.85..1.18) return null

        // Die ersten 15 s jedes Schritts sind Anlauf
        val done = steps.map { s -> s.copy(mean = if (s.lo == null) null else mean(s.start + off + minOf(15, s.seconds / 4), s.start + off + s.seconds)) }
        if (done.count { it.judged } < 2) return null
        val smooth = smooth(raw, 20)
        return Result(pace, done, off, smooth, maxOf(data.duration, 1), sentence(done, off, smooth, pace))
    }

    private fun smooth(p: List<Pair<Int, Double>>, window: Int): List<Pair<Int, Double>> {
        var a = 0; var b = 0; var sum = 0.0
        return p.map { (t, _) ->
            while (b < p.size && p[b].first <= t + window / 2) sum += p[b++].second
            while (p[a].first < t - window / 2) sum -= p[a++].second
            t to sum / (b - a)
        }
    }

    /** Alle Mittelwerte passen: trotzdem sagen, wenn ein Schritt mindestens eine Minute lang daneben lag. */
    private fun drift(judged: List<Step>, off: Int, points: List<Pair<Int, Double>>, pace: Boolean): String {
        for (s in judged) {
            var from: Int? = null; var low = false
            for ((sec, v) in points) {
                if (sec < s.start + off + minOf(15, s.seconds / 4) || sec >= s.start + off + s.seconds - minOf(10, s.seconds / 4)) continue
                val under = v < s.lo!! * 0.98; val over = v > s.hi!! * 1.05
                if (!under && !over) { from = null; continue }
                if (from == null || low != under) { from = sec; low = under }
                if (sec - from!! >= 60) {
                    val m = from!! / 60 + 1
                    val where = if (pace) (if (low) t("schneller als das Ziel", "faster than target") else t("langsamer als das Ziel", "slower than target"))
                        else (if (low) t("unter dem Ziel", "below target") else t("über dem Ziel", "above target"))
                    return t("Im Schnitt passte jeder Schritt, ab Minute $m lagst du aber zeitweise $where.", "Every step averaged on target, but from minute $m you were $where for a while.")
                }
            }
        }
        return t("Alle Schritte lagen im Zielbereich.", "Every step was inside its target.")
    }

    /** Wann es kippte: erster Schritt außerhalb des Ziels, mit Minute und Abweichung. */
    fun sentence(steps: List<Step>, off: Int, points: List<Pair<Int, Double>>, pace: Boolean): String {
        val judged = steps.filter { it.judged }
        val miss = judged.firstOrNull { !it.hit } ?: return drift(judged, off, points, pace)
        val mean = miss.mean!!; val low = mean < miss.lo!!
        val inside = points.filter { it.first >= miss.start + off + minOf(15, miss.seconds / 4) && it.first < miss.start + off + miss.seconds }
        val from = inside.firstOrNull { if (low) it.second < miss.lo else it.second > miss.hi!! }?.first ?: (miss.start + off)
        val diff = Math.round(if (low) miss.lo - mean else mean - miss.hi!!).coerceAtLeast(1)
        val minute = (from / 60).coerceAtLeast(0) + 1
        val step = judged.indexOf(miss) + 1
        val what = if (pace) (if (low) t("$diff s/km schneller als das Ziel", "$diff s/km faster than target") else t("$diff s/km langsamer als das Ziel", "$diff s/km slower than target"))
            else (if (low) t("$diff W unter dem Ziel", "$diff W below target") else t("$diff W über dem Ziel", "$diff W above target"))
        return t("Ab Minute $minute (Schritt $step von ${judged.size}) lagst du im Schnitt $what.", "From minute $minute (step $step of ${judged.size}) you averaged $what.")
    }
}
