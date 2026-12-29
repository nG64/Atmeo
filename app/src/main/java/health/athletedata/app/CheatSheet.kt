package health.athletedata.app

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Spickzettel fürs Rennen: Zeilen aus Kilometern, Tempo und Essen. */
object CheatSheet {
    class Row(val km: Int, val value: String, val food: String)
    class Slip(val leg: String, val head: String, val sub: String, val unit: String, val rows: List<Row>, val foot: String?)
    /** Abschnitt einer Runde der Rennstrecke. */
    class Part(val from: Double, val to: Double, val watts: Int?, val pace: Double?, val sec: Double)
    /** Eigenes Produkt aus dem Profil. */
    class Food(val name: String, val grams: Double)

    const val MAX = 12
    private const val GRAMS = 25.0

    fun pace(sec: Double) = sec.roundToInt().let { "${it / 60}:${"%02d".format(it % 60)}" }
    private fun r5(v: Double) = (v / 5).roundToInt() * 5

    private fun unroll(parts: List<Part>, laps: Int): List<Part> {
        val lap = parts.lastOrNull()?.to ?: return emptyList()
        return (0 until laps.coerceAtLeast(1)).flatMap { l -> parts.map { Part(it.from + l * lap, it.to + l * lap, it.watts, it.pace, it.sec) } }
    }

    /** Anfangs-Kilometer der Zeilen: festes Raster, dazu die größten Tempowechsel der Strecke. */
    fun starts(leg: String, km: Double, parts: List<Part>): List<Double> {
        if (km <= 0) return emptyList()
        val base = if (leg == "ride") { if (km >= 60) 20 else if (km >= 25) 10 else 5 } else { if (km >= 15) 5 else if (km >= 8) 2 else 1 }
        var step = base
        while (ceil(km / step - 0.25) > MAX) step += base
        val out = generateSequence(0.0) { it + step }.takeWhile { it == 0.0 || it < km - step * 0.25 }.toMutableList()
        fun v(p: Part) = if (leg == "ride") p.watts?.toDouble() else p.pace
        val least = 10.0 // Watt bzw. Sekunden je km
        parts.zipWithNext().mapNotNull { (a, b) -> val x = v(a); val y = v(b); if (x == null || y == null || kotlin.math.abs(y - x) < least) null else b.from to kotlin.math.abs(y - x) }
            .sortedByDescending { it.second }.forEach { (at, _) -> if (out.size < MAX && at < km - step * 0.25 && out.none { kotlin.math.abs(it - at) < step * 0.25 }) out += at }
        return out.sorted()
    }

    /**
     * [km], [sec] = Länge und geschätzte Zeit des Abschnitts; [watts] bzw. [paceSec] gelten ohne Strecke.
     * Essen: gleichmäßig nach [carbsPerH], in ganzen Portionen.
     */
    fun slip(leg: String, race: String, km: Double, sec: Double, watts: Int?, paceSec: Double?, carbsPerH: Int, food: Food?, parts: List<Part> = emptyList(), laps: Int = 1): Slip {
        val all = unroll(parts, laps)
        val from = starts(leg, km, all)
        var due = 0.0; var given = 0
        val grams = food?.grams?.takeIf { it > 0 } ?: GRAMS
        val rows = from.mapIndexed { i, a ->
            val b = from.getOrElse(i + 1) { km }
            // Anteile der Strecken-Abschnitte in dieser Zeile
            val cut = all.mapNotNull { p -> val len = minOf(b, p.to) - maxOf(a, p.from); if (len <= 0 || p.to <= p.from) null else p to len / (p.to - p.from) }
            val time = cut.sumOf { it.first.sec * it.second }.takeIf { it > 0 } ?: (sec * (b - a) / km)
            val value = if (leg == "ride") {
                val w = cut.filter { it.first.watts != null }
                val s = w.sumOf { it.first.sec * it.second }
                (if (s > 0) r5(w.sumOf { it.first.watts!! * it.first.sec * it.second } / s) else watts)?.toString() ?: "–"
            } else {
                val w = cut.filter { it.first.pace != null }
                val d = w.sumOf { (it.first.to - it.first.from) * it.second }
                (if (d > 0) w.sumOf { it.first.pace!! * (it.first.to - it.first.from) * it.second } / d else paceSec)?.let { pace(it) } ?: "–"
            }
            due += carbsPerH * time / 3600
            val n = floor(due / grams + 0.5).toInt() - given
            given += n
            val eat = when {
                n <= 0 -> "–"
                food == null -> "${(n * grams).roundToInt()} g"
                n == 1 -> food.name
                else -> "$n × ${food.name}"
            }
            Row(a.roundToInt(), value, eat)
        }
        val h = TriEstimate.hm(sec)
        val goal = if (leg == "ride") watts?.let { "$it W" } else paceSec?.let { "${pace(it)} /km" }
        val name = if (leg == "ride") t("RAD", "BIKE") else t("LAUFEN", "RUN")
        val len = if (km >= 10 && kotlin.math.abs(km - km.roundToInt()) < 0.05) "${km.roundToInt()}" else String.format(I18n.locale, "%.1f", km)
        return Slip(leg, race, listOfNotNull("$name $len km", t("Ziel $h h", "goal $h h"), goal).joinToString(" · "),
            if (leg == "ride") "Watt" else "Pace", rows,
            carbsPerH.takeIf { it > 0 }?.let { t("$it g Kohlenhydrate pro Stunde", "$it g carbs per hour") })
    }
}
