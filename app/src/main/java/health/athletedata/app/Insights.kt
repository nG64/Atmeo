package health.athletedata.app

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Zusammenhänge aus den eigenen Tageswerten: Wie unterscheiden sich HRV bzw. Bereitschaft nach bestimmten Tagen?
 * Nur Beobachtungen – mit Mindestanzahl je Gruppe, damit einzelne Ausreißer nichts behaupten.
 */
object Insights {
    data class Insight(
        val key: String, val title: String, val metric: String, val n: Int,
        val a: Double, val aLabel: String, val b: Double, val bLabel: String, val unit: String,
    ) {
        val diff get() = b - a
        /** Positiv = die beobachtete Gruppe ist besser. */
        val better get() = diff > 0
    }

    private data class Day(val date: String, val hrv: Double?, val rdy: Double?, val sleep: Double?, val load: Double?)

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null

    private fun days(rows: JSONObject?): List<Day> {
        val a = rows?.optJSONArray("rows") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }
            .map { Day(it.optString("date"), it.d("hrv"), it.d("rdy"), it.d("sleepDurationMin"), it.d("load")) }
            .sortedBy { it.date }
    }

    const val MIN_N = 8

    fun all(rows: JSONObject?): List<Insight> {
        val ds = days(rows)
        if (ds.size < 30) return emptyList()
        val byDate = ds.associateBy { it.date }
        fun next(d: Day) = runCatching { byDate[java.time.LocalDate.parse(d.date).plusDays(1).toString()] }.getOrNull()
        val out = mutableListOf<Insight>()
        fun add(key: String, title: String, metric: String, unit: String, minDiff: Double,
                base: List<Double>, baseLabel: String, obs: List<Double>, obsLabel: String) {
            if (base.size < MIN_N || obs.size < MIN_N) return
            val a = base.average(); val b = obs.average()
            if (abs(b - a) < minDiff) return
            out += Insight(key, title, metric, obs.size, a, baseLabel, b, obsLabel, unit)
        }
        // 1) Kurze Nächte → Bereitschaft am selben Morgen
        val short = ds.filter { (it.sleep ?: 0.0) in 1.0..419.0 && it.rdy != null }
        val long = ds.filter { (it.sleep ?: 0.0) >= 420 && it.rdy != null }
        add("sleep", t("Unter 7 h Schlaf", "Under 7 h of sleep"), t("Bereitschaft am Morgen", "Readiness that morning"), "%", 3.0,
            long.map { it.rdy!! }, t("ab 7 h", "7 h or more"), short.map { it.rdy!! }, t("darunter", "below"))
        // 2) Harte Tage → HRV am nächsten Morgen
        val loads = ds.mapNotNull { it.load }.filter { it > 0 }
        if (loads.size >= 20) {
            val hard = maxOf(loads.average() * 1.5, 120.0)
            val afterHard = ds.filter { (it.load ?: 0.0) >= hard }.mapNotNull { next(it)?.hrv }
            val afterNormal = ds.filter { (it.load ?: 0.0) in 1.0..(hard - 0.01) }.mapNotNull { next(it)?.hrv }
            add("hard", t("Nach einem harten Tag", "After a hard day"), t("HRV am nächsten Morgen", "HRV the next morning"), "ms", 2.0,
                afterNormal, t("nach normalen Tagen", "after normal days"), afterHard, t("nach harten", "after hard ones"))
            // 3) Ruhetage → HRV am nächsten Morgen
            val afterRest = ds.filter { (it.load ?: 0.0) < 10 }.mapNotNull { next(it)?.hrv }
            val afterTraining = ds.filter { (it.load ?: 0.0) >= 10 }.mapNotNull { next(it)?.hrv }
            add("rest", t("Nach einem Ruhetag", "After a rest day"), t("HRV am nächsten Morgen", "HRV the next morning"), "ms", 2.0,
                afterTraining, t("nach Trainingstagen", "after training days"), afterRest, t("nach Ruhetagen", "after rest days"))
        }
        // 4) Lange Nächte → HRV am selben Morgen
        val hrvLong = ds.filter { (it.sleep ?: 0.0) >= 480 }.mapNotNull { it.hrv }
        val hrvShort = ds.filter { (it.sleep ?: 0.0) in 1.0..479.0 }.mapNotNull { it.hrv }
        add("longsleep", t("Ab 8 h Schlaf", "8 h of sleep or more"), t("HRV am Morgen", "HRV that morning"), "ms", 2.0,
            hrvShort, t("unter 8 h", "under 8 h"), hrvLong, t("ab 8 h", "8 h or more"))
        return out.sortedByDescending { abs(it.diff) / (if (it.unit == "ms") 1.0 else 1.5) }
    }

    fun fmt(v: Double) = v.roundToInt().toString()
}
