package health.athletedata.app

import kotlin.math.ceil
import kotlin.math.roundToInt

/** Testtag: Schwellenwerte für Rad, Laufen und Schwimmen aus kurzen Tests. */
object TestDay {
    class Block(val minutes: Int, val label: String, val hard: Boolean, val height: Float)

    fun steps(sport: String): List<Block> = when (sport) {
        "run" -> listOf(Block(15, t("Einlaufen", "Warm-up"), false, 0.35f), Block(30, t("30 min Test", "30 min test"), true, 1f), Block(10, t("Auslaufen", "Cool-down"), false, 0.3f))
        "swim" -> listOf(Block(10, t("Ein", "Easy"), false, 0.35f), Block(8, "400 m", true, 0.9f), Block(5, t("Pause", "Rest"), false, 0.2f), Block(4, "200 m", true, 1f), Block(5, t("Aus", "Easy"), false, 0.3f))
        else -> listOf(Block(20, t("Ein", "Warm"), false, 0.35f), Block(5, t("Hart", "Hard"), true, 0.85f), Block(10, t("Locker", "Easy"), false, 0.28f), Block(20, t("Test", "Test"), true, 1f), Block(10, t("Aus", "Cool"), false, 0.28f))
    }

    fun ftp(avg20: Double): Int? = (avg20 * 0.95).roundToInt().takeIf { it in 50..600 }
    fun pace(sec30min: Double): Int? = sec30min.roundToInt().takeIf { it in 150..600 }
    fun lthr(bpm: Double): Int? = bpm.roundToInt().takeIf { it in 100..220 }
    fun css(t400: Int, t200: Int): Int? = if (t400 <= t200) null else ((t400 - t200) / 2.0).roundToInt().takeIf { it in 50..360 }

    /** „7:05“ → 425; auch nur Sekunden. */
    fun seconds(text: String): Int? {
        val p = text.trim().split(":", ".")
        val n = p.map { it.toIntOrNull() ?: return null }
        return when { n.size == 1 -> n[0]; n.size == 2 && n[1] in 0..59 -> n[0] * 60 + n[1]; else -> null }?.takeIf { it > 0 }
    }

    /** Fünf Zonen mit denselben Grenzen wie [RideStream.zone]. */
    fun zones(ftp: Int): List<Pair<String, String>> {
        val z = listOf(0.56, 0.76, 0.91, 1.06).map { ceil(it * ftp - 1e-9).toInt() }
        return listOf(t("Z1 Erholung", "Z1 Recovery") to t("unter ${z[0]} W", "below ${z[0]} W"), t("Z2 Grundlage", "Z2 Endurance") to "${z[0]}–${z[1] - 1} W",
            "Z3 Tempo" to "${z[1]}–${z[2] - 1} W", t("Z4 Schwelle", "Z4 Threshold") to "${z[2]}–${z[3] - 1} W", "Z5 VO2max" to t("ab ${z[3]} W", "from ${z[3]} W"))
    }

    /** Bestes Mittel über 20 Minuten (Watt); null, wenn der Verlauf dafür nicht reicht. Lücken über 60 s brechen das Fenster. */
    fun best20(d: RideStream.Data): Double? {
        var best: Double? = null; var a = 0; var sum = 0.0; var dur = 0.0
        val step = DoubleArray(d.t.size) { if (it == 0) 0.0 else (d.t[it] - d.t[it - 1]).toDouble() }
        for (i in 1 until d.t.size) {
            val w = d.watts[i]
            if (w == null || step[i] > 60) { a = i; sum = 0.0; dur = 0.0; continue }
            sum += w * step[i]; dur += step[i]
            while (dur - step[a + 1] >= 1200) { a++; sum -= d.watts[a]!! * step[a]; dur -= step[a] }
            if (dur >= 1200) best = maxOf(best ?: 0.0, sum / dur)
        }
        return best
    }
}
