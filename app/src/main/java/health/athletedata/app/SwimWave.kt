package health.athletedata.app

import org.json.JSONObject

/**
 * Bahnen einer Becken-Einheit für die Wellen-Grafik der Teilen-Karte (poolLengths aus get_activity_detail).
 * Pausen und Fehlmessungen der Uhr (halbe Bahnen, Wandberührungen) zählen nicht als Punkt der Welle.
 */
object SwimWave {
    /** Eine geschwommene Bahn: Lage (freestyle, breaststroke, …) und Pace in Sekunden pro 100. */
    data class Length(val stroke: String, val per100: Double)

    /** [lengths] = gültige Bahnen in Reihenfolge; [strokes] = Meter je Lage; [best100] = beste 100 am Stück (Kraul, Sekunden). */
    data class Trace(val lengths: List<Length>, val strokes: List<Pair<String, Int>>, val best100: Double?, val yards: Boolean)

    private val lineRe = Regex("""#\d+\s+(\w+)\s+([\d.]+)s(?:\s+(\d+):(\d+)/100(m|yd))?""")

    fun parse(activity: JSONObject?): Trace? {
        val a = activity ?: return null
        val pool = a.optDouble("poolLengthMeters").takeIf { !it.isNaN() && it in 10.0..100.0 } ?: return null
        val arr = a.optJSONArray("poolLengths") ?: return null
        val lines = (0 until arr.length()).map { arr.optString(it) }
        val yards = lines.any { it.contains("/100yd") }
        // Jede Zeile mit Lage und Dauer; Pausen und „no distance“ (Beine, Technik, lange Stopps) fallen raus
        val swum = lines.mapNotNull { line ->
            val m = lineRe.find(line) ?: return@mapNotNull null
            val stroke = m.groupValues[1]
            if (stroke == "rest" || stroke == "no" || line.contains("no distance")) return@mapNotNull null
            val sec = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            val per100 = if (m.groupValues[3].isNotEmpty()) sec / pool * 100 else null
            Triple(stroke, per100, line.contains("false-turn?"))
        }
        if (swum.isEmpty()) return null
        // Plausibel: mit Pace, nicht schneller als 0:55/100, nicht langsamer als 5:00/100, mindestens 60 % des Medians
        val paces = swum.mapNotNull { it.second }.sorted()
        val median = paces.getOrNull(paces.size / 2) ?: return null
        val lengths = swum.filter { (_, p, falseTurn) -> p != null && !falseTurn && p >= 55 && p <= 300 && p >= median * 0.6 }
            .map { Length(it.first, it.second!!) }
        if (lengths.size < 4) return null
        // Meter je Lage: Anteil der Zeilen an der Gesamtstrecke, auf Beckenlängen gerundet
        val total = a.optDouble("distanceMeters").takeIf { !it.isNaN() && it > 0 } ?: (swum.size * pool)
        val counts = swum.groupingBy { it.first }.eachCount().entries.sortedByDescending { it.value }
        val n = counts.sumOf { it.value }
        val meters = counts.map { (s, c) -> s to (Math.round(total * c / n / pool) * pool).toInt() }.filter { it.second > 0 }.toMutableList()
        val diff = total.toInt() - meters.sumOf { it.second }
        if (meters.isNotEmpty() && diff != 0) meters[0] = meters[0].first to (meters[0].second + diff).coerceAtLeast(0)
        val best = SwimBests.parse(JSONObject().put("activity", a))?.let { SwimBests.bestIn(it, 100) }
        return Trace(lengths, meters, if (yards) null else best, yards)
    }

    fun name(stroke: String) = when (stroke) {
        "freestyle" -> t("Kraul", "Free"); "breaststroke" -> t("Brust", "Breast"); "backstroke" -> t("Rücken", "Back")
        "butterfly" -> t("Delfin", "Fly"); "im", "mixed" -> t("Lagen", "IM"); "drill" -> t("Technik", "Drill")
        else -> t("Sonstige", "Other")
    }

    /** Wasserfarben je Lage. */
    fun color(stroke: String): Int = when (stroke) {
        "freestyle" -> 0xFF3DD6FF.toInt(); "breaststroke" -> 0xFF7D8CFF.toInt(); "backstroke" -> 0xFF3DFFC8.toInt()
        "butterfly" -> 0xFFC77DFF.toInt(); else -> 0xFFB8C4D6.toInt()
    }
}
