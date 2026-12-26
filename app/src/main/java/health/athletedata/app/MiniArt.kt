package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Kleines Bild einer Einheit für die Liste: Strecke gefärbt nach Anstrengung, Zifferblatt ohne GPS, Balken je Satz bei Kraft.
 * Wird einmal aus der Einheit berechnet und klein gespeichert (rund 1 kB), damit die Liste danach sofort da ist.
 */
class MiniArt(
    val kind: Kind,
    /** ROUTE: x, y, x, y … (0..1 einer Fläche im Verhältnis [RATIO]); DIAL: Strichlängen 0..1; SETS: Breiten 0..1 aller Sätze. */
    val a: List<Float>,
    /** ROUTE und DIAL: Farbton 0..1 je Stück bzw. Strich; SETS: Anzahl der Sätze je Übung. */
    val b: List<Float> = emptyList(),
) {
    enum class Kind { ROUTE, DIAL, SETS, NONE }

    fun toJson(): JSONObject = JSONObject().put("k", kind.name).put("a", pack(a)).put("b", if (kind == Kind.SETS) JSONArray(b.map { it.toInt() }) else pack(b))

    companion object {
        /** Breite zu Höhe der Zeichenfläche. */
        const val RATIO = 1.3f
        val NONE = MiniArt(Kind.NONE, emptyList())

        fun key(s: Progress.Session) = "mini1_${s.date.take(10)}_${Integer.toHexString((s.name + "|" + (s.leg ?: "")).hashCode())}"

        private fun pack(v: List<Float>) = JSONArray(v.map { Math.round(it * 999) })
        private fun unpack(j: JSONArray?, f: Float = 999f) = (0 until (j?.length() ?: 0)).map { (j!!.optDouble(it, 0.0) / f).toFloat() }

        fun parse(j: JSONObject?): MiniArt? {
            val k = Kind.entries.firstOrNull { it.name == j?.optString("k") } ?: return null
            val a = unpack(j!!.optJSONArray("a")); val b = unpack(j.optJSONArray("b"), if (k == Kind.SETS) 1f else 999f)
            return MiniArt(k, a, b).takeIf { k != Kind.ROUTE || a.size >= 4 && a.size % 2 == 0 }
        }

        /** [detail] = get_activity_detail, [stream] = get_activity_stream mit Position, Leistung, Puls, Tempo und Strecke (oder null). */
        fun of(detail: JSONObject?, stream: JSONObject?): MiniArt {
            val act = detail?.optJSONObject("activity") ?: return NONE
            val sport = WeekShareBuilder.sportKey(act.optString("sportType"))
            if (sport == "strength") sets(act)?.let { return it }
            if (sport == "swim") SwimWave.parse(act)?.lengths?.map { it.per100 }?.takeIf { it.size >= 4 }?.let { return swim(it) }
            val d = RideStream.parse(stream); val e = Effort.of(sport, d)
            route(RouteShape.parse(stream), d, e)?.let { return it }
            if (e != null) return MiniArt(Kind.DIAL, (0 until TICKS).map { 0.1f + 0.9f * e.at((it + 0.5) / TICKS) }, (0 until TICKS).map { e.at((it + 0.5) / TICKS) })
            return zones(act) ?: NONE
        }

        private const val TICKS = 44

        private fun route(all: List<RouteShape.Point>, d: RideStream.Data?, e: Effort?): MiniArt? {
            if (all.size < 8) return null
            // Erst messen, dann ausdünnen: in der ausgedünnten Strecke fällt eine Lücke nicht mehr auf
            val way = RouteShape.way(all); val some = all.indices.filter { it % ((all.size + 89) / 90) == 0 || it == all.lastIndex }
            val pts = some.map { all[it] }; val cum = DoubleArray(some.size) { way[some[it]] }
            // Laufband oder Bad mit einem einzigen GPS-Punkt ist keine Strecke
            if (cum.last() < 300) return null
            val km = d?.km?.lastOrNull { it != null }?.takeIf { it > 0 }
            val tones = (1 until pts.size).map { i -> val f = (cum[i] + cum[i - 1]) / 2 / cum.last(); if (e == null) 0.6f else if (km != null) e.byKm(f * km) else e.at(f) }
            val xy = RouteShape.project(pts, RATIO * 100, 100f, 5f)
            return MiniArt(Kind.ROUTE, xy.flatMap { (x, y) -> listOf(x / (RATIO * 100), y / 100f) }, tones)
        }

        private fun swim(p: List<Double>): MiniArt {
            val n = minOf(p.size, TICKS)
            val v = (0 until n).map { i -> p.subList(i * p.size / n, ((i + 1) * p.size / n).coerceAtLeast(i * p.size / n + 1)).average() }
            val s = v.sorted(); val fast = s.first(); val slow = s[((s.size - 1) * 0.95).toInt()]; val span = (slow - fast).coerceAtLeast(6.0)
            val f = v.map { ((slow - it) / span).toFloat().coerceIn(0f, 1f) }
            return MiniArt(Kind.DIAL, f.map { 0.2f + 0.8f * it }, f)
        }

        private fun sets(act: JSONObject): MiniArt? {
            val rows = act.optJSONArray("strengthExercises")?.objects()?.map { it.optJSONArray("sets")?.objects().orEmpty() }?.filter { it.isNotEmpty() }?.take(5)
            if (rows.isNullOrEmpty()) return null
            fun size(s: JSONObject) = s.optDouble("reps", 0.0).takeIf { !it.isNaN() && it > 0 } ?: 8.0
            val max = rows.maxOf { r -> r.maxOf { size(it) } }
            return MiniArt(Kind.SETS, rows.flatMap { r -> r.take(6).map { (0.35 + 0.65 * size(it) / max).toFloat() } }, rows.map { minOf(it.size, 6).toFloat() })
        }

        /** Nur Zonen bekannt: Strichlänge nach Zone, so viele Striche wie der Anteil der Zeit. */
        private fun zones(act: JSONObject): MiniArt? {
            val z = act.optJSONObject("hrZones")?.optJSONObject("zones")?.let { h -> (1..5).map { h.optJSONObject("z$it")?.optDouble("pct", 0.0)?.takeIf { v -> !v.isNaN() } ?: 0.0 } } ?: return null
            if (z.sum() <= 0) return null
            val ends = z.runningFold(0.0) { x, v -> x + v / z.sum() }.drop(1)
            val q = (0 until TICKS).map { i -> ends.indexOfFirst { (i + 0.5) / TICKS <= it }.coerceAtLeast(0) / 4f }
            return MiniArt(Kind.DIAL, q.map { 0.25f + 0.75f * it }, q)
        }
    }
}
