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

    /**
     * Eine Zeile der Uhr in zeitlicher Folge. [stroke] = null bei Pause; [per100] = null, wenn die Uhr sich hier
     * offensichtlich verzählt hat (Wandberührung, halbe Bahn) – die Bahn zählt, aber ohne Pace.
     */
    data class Row(val stroke: String?, val sec: Double, val per100: Double?, val strokes: Int?, val swolf: Int?)

    /** Eine Serie: Bahnen ohne Pause dazwischen. [per100] = null, wenn eine Bahn darin nicht sicher gemessen ist. */
    data class Rep(val stroke: String, val lengths: Int, val meters: Int, val sec: Double, val per100: Double?, val restAfter: Double?)

    /** Verlauf einer Becken-Einheit; [pool] = Beckenlänge in der Einheit des Beckens. */
    data class Session(val rows: List<Row>, val reps: List<Rep>, val pool: Double, val yards: Boolean) {
        val swum get() = rows.filter { it.stroke != null }
        val duration get() = rows.sumOf { it.sec }
        val swolf get() = swum.filter { it.per100 != null }.mapNotNull { it.swolf }.takeIf { it.size >= 4 }?.average()
        val strokesPerLength get() = swum.filter { it.per100 != null }.mapNotNull { it.strokes }.takeIf { it.size >= 4 }?.average()
    }

    private val strRe = Regex("""\s(\d+)str\b""")
    private val swolfRe = Regex("""\sswolf(\d+)""")
    private val restRe = Regex("""#\d+\s+(?:rest|no distance)\s+([\d.]+)s""")

    fun session(activity: JSONObject?): Session? {
        val a = activity ?: return null
        val meters = a.optDouble("poolLengthMeters").takeIf { !it.isNaN() && it in 10.0..100.0 } ?: return null
        val arr = a.optJSONArray("poolLengths") ?: return null
        val lines = (0 until arr.length()).map { arr.optString(it) }
        val yards = lines.any { it.contains("/100yd") }
        val pool = if (yards) meters / 0.9144 else meters
        val raw = lines.mapNotNull { line ->
            restRe.find(line)?.let { return@mapNotNull Row(null, it.groupValues[1].toDoubleOrNull() ?: 0.0, null, null, null) }
            val m = lineRe.find(line) ?: return@mapNotNull null
            val sec = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            val p = if (m.groupValues[3].isNotEmpty() && !line.contains("false-turn?")) sec / pool * 100 else null
            Row(m.groupValues[1], sec, p, strRe.find(line)?.groupValues?.get(1)?.toIntOrNull(), swolfRe.find(line)?.groupValues?.get(1)?.toIntOrNull())
        }
        val paces = raw.mapNotNull { it.per100 }.sorted()
        val median = paces.getOrNull(paces.size / 2) ?: return null
        // gleiche Regeln wie bei der Welle: 0:55 bis 5:00 pro 100 und mindestens 60 % des Medians
        val rows = raw.map { r -> if (r.per100 != null && (r.per100 < 55 || r.per100 > 300 || r.per100 < median * 0.6)) r.copy(per100 = null) else r }
        if (rows.count { it.per100 != null } < 4) return null
        val reps = mutableListOf<Rep>()
        var cur = mutableListOf<Row>()
        fun close(rest: Double?) {
            if (cur.isEmpty()) { if (rest != null && reps.isNotEmpty()) reps[reps.lastIndex] = reps.last().let { it.copy(restAfter = (it.restAfter ?: 0.0) + rest) }; return }
            val sec = cur.sumOf { it.sec }; val dist = cur.size * pool
            val stroke = cur.groupingBy { it.stroke!! }.eachCount().let { c -> if (c.size == 1 || c.values.max() >= cur.size * 0.7) c.maxBy { it.value }.key else "mixed" }
            reps += Rep(stroke, cur.size, Math.round(dist).toInt(), sec, if (cur.all { it.per100 != null }) sec / dist * 100 else null, rest)
            cur = mutableListOf()
        }
        rows.forEach { r -> if (r.stroke == null) close(r.sec) else cur += r }
        close(null)
        return Session(rows, reps, pool, yards)
    }

    /** Gleiche Serien hintereinander zusammengefasst: „8 × 100 m“ Kraul, Ø Pace und Ø Pause. */
    data class SetRow(val count: Int, val meters: Int, val stroke: String, val per100: Double?, val rest: Double?)

    fun sets(s: Session?): List<SetRow> {
        val out = mutableListOf<MutableList<Rep>>()
        s?.reps?.forEach { r ->
            val last = out.lastOrNull()?.last()
            if (last != null && last.meters == r.meters && last.stroke == r.stroke) out.last() += r else out += mutableListOf(r)
        }
        return out.map { g ->
            SetRow(g.size, g[0].meters, g[0].stroke, g.mapNotNull { it.per100 }.takeIf { it.isNotEmpty() }?.average(),
                (if (g.size > 1) g.dropLast(1) else g).mapNotNull { it.restAfter }.takeIf { it.isNotEmpty() }?.average())
        }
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
