package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Schwimm-Bestzeiten aus den einzelnen Bahnen (poolLengths aus get_activity_detail):
 * nur Kraul-Bahnen am Stück, ohne Pause dazwischen; unplausible Bahnen (Fehlmessungen der Uhr) unterbrechen.
 */
object SwimBests {
    /** Eine Schwimmeinheit: Beckenlänge und Bahnen (Lage, Sekunden; "x" = Pause oder ungültig). */
    data class Swim(val date: String, val name: String, val poolM: Double, val distM: Double, val lengths: List<Pair<String, Double>>) {
        fun toJson(): JSONObject = JSONObject().put("date", date).put("name", name).put("pool", poolM).put("dist", distM)
            .put("l", JSONArray().apply { lengths.forEach { put(JSONArray().put(it.first).put(it.second)) } })

        companion object {
            fun fromJson(o: JSONObject) = Swim(o.optString("date"), o.optString("name"), o.optDouble("pool"), o.optDouble("dist"),
                o.optJSONArray("l")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getString(0) to p.getDouble(1) } } }.orEmpty())
        }
    }

    data class Best(val distM: Int, val sec: Double, val date: String, val name: String) {
        val pacePer100 get() = sec / distM * 100
    }

    data class Summary(
        val best90: Map<Int, Best>, val best365: Map<Int, Best>,
        val longest90: Best?, val longest365: Best?,
        val longestSession: Best?,
        val swims: Int, val loaded: Int, val total: Int,
    ) {
        /** Critical Swim Speed aus den besten 200 m und 400 m (s/100 m). */
        val css: Double? get() = (best90[400] ?: best365[400])?.let { b4 -> (best90[200] ?: best365[200])?.let { b2 -> css(b2.sec, b4.sec) } }
    }

    val distances = listOf(100, 200, 400, 800, 1500)

    fun css(t200: Double, t400: Double) = ((t400 - t200) / 2).takeIf { it in 50.0..240.0 }

    private val lineRe = Regex("""#\d+\s+(\w+)\s+([\d.]+)s(?:\s+(\d+):(\d+)/100(m|yd))?""")

    /** Liest eine Schwimmeinheit aus get_activity_detail; null, wenn es kein Becken-Schwimmen in Metern ist. */
    fun parse(detail: JSONObject?): Swim? {
        val a = detail?.optJSONObject("activity") ?: return null
        if (!a.optString("sportType").equals("Swim", true)) return null
        val pool = a.optDouble("poolLengthMeters").takeIf { !it.isNaN() } ?: detail.optJSONObject("activity")?.optDouble("poolLengthMeters")
            ?.takeIf { !it.isNaN() } ?: return null
        val arr = a.optJSONArray("poolLengths") ?: return null
        val lines = (0 until arr.length()).map { arr.optString(it) }
        if (lines.any { it.contains("/100yd") }) return null
        val raw = lines.map { line ->
            val m = lineRe.find(line)
            when {
                m == null -> "x" to 0.0
                line.contains("false-turn?") || line.contains("no distance") -> "x" to (m.groupValues[2].toDoubleOrNull() ?: 0.0)
                m.groupValues[1] == "rest" -> "x" to (m.groupValues[2].toDoubleOrNull() ?: 0.0)
                m.groupValues[3].isEmpty() -> "x" to 0.0     // ohne Pace = Fehlmessung
                else -> m.groupValues[1] to m.groupValues[2].toDouble()
            }
        }
        // Unplausible Bahnen: schneller als 0:55/100 m oder deutlich schneller als der Rest der Einheit
        val free = raw.filter { it.first == "freestyle" }.map { it.second }.sorted()
        val median = free.getOrNull(free.size / 2) ?: return Swim(a.optString("date"), a.optString("name"), pool, a.optDouble("distanceMeters", 0.0), emptyList())
        val lengths = raw.map { (s, sec) ->
            val per100 = sec / pool * 100
            if (s == "freestyle" && (per100 < 55 || per100 > 300 || sec < median * 0.7)) "x" to sec else s to sec
        }
        return Swim(a.optString("date"), a.optString("name"), pool, a.optDouble("distanceMeters", 0.0), lengths)
    }

    /** Zusammenhängende Kraul-Blöcke einer Einheit als Liste der Bahnzeiten. */
    private fun blocks(s: Swim): List<List<Double>> {
        val out = mutableListOf<List<Double>>(); var cur = mutableListOf<Double>()
        s.lengths.forEach { (stroke, sec) ->
            if (stroke == "freestyle") cur += sec else { if (cur.isNotEmpty()) out += cur; cur = mutableListOf() }
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    /** Beste Zeit über [dist] Meter am Stück in einer Einheit. */
    fun bestIn(s: Swim, dist: Int): Double? {
        if (s.poolM <= 0 || dist % s.poolM.toInt() != 0) return null
        val n = (dist / s.poolM).toInt()
        return blocks(s).filter { it.size >= n }.mapNotNull { b -> (0..b.size - n).minOfOrNull { i -> b.subList(i, i + n).sum() } }.minOrNull()
    }

    fun bests(swims: List<Swim>): Map<Int, Best> = distances.mapNotNull { d ->
        swims.mapNotNull { s -> bestIn(s, d)?.let { Best(d, it, s.date, s.name) } }.minByOrNull { it.sec }?.let { d to it }
    }.toMap()

    /** Längste Strecke am Stück (Kraul ohne Pause). */
    fun longest(swims: List<Swim>): Best? = swims.flatMap { s -> blocks(s).map { b -> Best((b.size * s.poolM).toInt(), b.sum(), s.date, s.name) } }
        .maxWithOrNull(compareBy<Best> { it.distM }.thenByDescending { it.sec })

    fun summary(swims: List<Swim>, today: java.time.LocalDate, loaded: Int = 0, total: Int = 0): Summary {
        val cut = today.minusDays(89).toString()
        val recent = swims.filter { it.date >= cut }
        val longestSession = swims.maxByOrNull { it.distM }?.let { Best(it.distM.toInt(), it.lengths.sumOf { l -> l.second }, it.date, it.name) }
        return Summary(bests(recent), bests(swims), longest(recent), longest(swims), longestSession, swims.size, loaded, total)
    }
}
