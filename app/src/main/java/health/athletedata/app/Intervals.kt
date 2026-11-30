package health.athletedata.app

import org.json.JSONObject
import kotlin.math.abs

/**
 * Plan gegen Umsetzung bei Intervall-Einheiten: Die Arbeits-Abschnitte des Plans werden über ihre Zeit
 * auf den Verlauf (get_activity_stream) gelegt und mit dem Zielbereich verglichen (Watt beim Rad, Pace beim Laufen).
 */
object Intervals {
    data class Rep(val value: Double, val inTarget: Boolean)
    data class Result(
        val label: String, val unit: String, val lo: Double, val hi: Double, val reps: List<Rep>,
        /** Pace: niedriger ist schneller. */
        val pace: Boolean,
    ) {
        val hits get() = reps.count { it.inTarget }
        /** Veränderung der letzten zwei gegenüber den ersten zwei Wiederholungen in % (Leistung: negativ = schwächer). */
        val fade: Double? get() = if (reps.size < 4) null else {
            val a = reps.take(2).map { it.value }.average(); val b = reps.takeLast(2).map { it.value }.average()
            if (pace) (a / b - 1) * 100 else (b / a - 1) * 100
        }
    }

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONObject.band(k: String): Pair<Double, Double>? {
        val a = optJSONArray(k)
        if (a != null && a.length() >= 2) return a.getDouble(0) to a.getDouble(1)
        return d(k)?.let { it to it }
    }

    /** Samples aus get_activity_stream: Sekunde → (Watt, km/h). */
    fun samples(stream: JSONObject?): List<Triple<Int, Double?, Double?>> {
        val arr = stream?.optJSONObject("stream")?.optJSONArray("samples") ?: return emptyList()
        val tRe = Regex("t=(\\d+)"); val wRe = Regex("(?:^|\\s)(\\d+(?:\\.\\d+)?)W(?:\\s|$)"); val vRe = Regex("(\\d+(?:\\.\\d+)?)km/h")
        return (0 until arr.length()).mapNotNull { i ->
            val s = arr.optString(i)
            val t = tRe.find(s)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            Triple(t, wRe.find(s)?.groupValues?.get(1)?.toDouble(), vRe.find(s)?.groupValues?.get(1)?.toDouble())
        }
    }

    /**
     * Vergleicht nur, wenn die Einheit eine Intervall-Gruppe mit Watt-, %FTP- oder Pace-Ziel hat
     * und die Dauer ungefähr zum Plan passt (±15 %). [ftp] für %FTP-Ziele.
     */
    fun compare(session: JSONObject?, stream: JSONObject?, ftp: Double?, actualSec: Double?): Result? {
        val blocks = session?.optJSONObject("workoutBlocks")?.optJSONArray("blocks") ?: return null
        val sport = session.optString("sport")
        val list = (0 until blocks.length()).map { blocks.getJSONObject(it) }
        val planned = list.sumOf { b ->
            if (b.optString("kind") == "interval") {
                val w = b.optJSONObject("work") ?: JSONObject(); val r = b.optJSONObject("rest")
                b.optInt("repeats", 1) * (Workout.seconds(w, sport) + (r?.let { Workout.seconds(it, sport) } ?: 0.0))
            } else Workout.seconds(b, sport)
        }
        if (actualSec == null || planned <= 0 || abs(actualSec / planned - 1) > 0.15) return null
        val s = samples(stream).takeIf { it.size > 20 } ?: return null
        var t = 0.0
        for (b in list) {
            if (b.optString("kind") != "interval") { t += Workout.seconds(b, sport); continue }
            val work = b.optJSONObject("work") ?: return null
            val rest = b.optJSONObject("rest")
            val ws = Workout.seconds(work, sport); val rs = rest?.let { Workout.seconds(it, sport) } ?: 0.0
            val watts = work.band("targetPowerWatts") ?: work.band("targetFtpPct")?.let { (a, c) -> ftp?.let { f -> a * f / 100 to c * f / 100 } }
            val pace = work.band("targetPaceSecPerKm")
            if (watts == null && pace == null) return null
            val reps = (0 until b.optInt("repeats", 1)).mapNotNull { i ->
                // Die ersten 15 s jeder Wiederholung auslassen (Anlaufen)
                val from = t + i * (ws + rs) + 15; val to = t + i * (ws + rs) + ws
                val inRep = s.filter { it.first >= from && it.first < to }
                if (watts != null) inRep.mapNotNull { it.second }.takeIf { it.isNotEmpty() }?.average()?.let { v -> Rep(v, v >= watts.first * 0.98 && v <= watts.second * 1.05) }
                else inRep.mapNotNull { it.third }.filter { it > 1 }.takeIf { it.isNotEmpty() }?.average()?.let { kmh ->
                    val sec = 3600 / kmh; Rep(sec, sec <= pace!!.second * 1.02 && sec >= pace.first * 0.95)
                }
            }
            if (reps.size < 2) return null
            val n = b.optInt("repeats", 1)
            val dur = if (ws % 60 == 0.0) "${(ws / 60).toInt()} min" else "${ws.toInt()} s"
            return if (watts != null) Result("$n × $dur @ ${watts.first.toInt()}–${watts.second.toInt()} W", "W", watts.first, watts.second, reps, false)
            else Result("$n × $dur @ ${pace(pace!!.first)}–${pace(pace.second)} /km", "/km", pace.first, pace.second, reps, true)
        }
        return null
    }

    fun pace(sec: Double) = "${sec.toInt() / 60}:${"%02d".format(sec.toInt() % 60)}"
}
