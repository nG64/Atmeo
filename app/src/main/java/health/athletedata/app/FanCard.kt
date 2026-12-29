package health.athletedata.app

import org.json.JSONObject
import kotlin.math.roundToInt

/** „Für deine Fans“: wann man wen wo sehen kann – aus den geschätzten Zeiten. */
object FanCard {
    /** [sec] = Sekunden nach dem Start, [plusMinus] = Unsicherheit in Minuten. */
    class Point(val key: String, val title: String, val sec: Double, val plusMinus: Int)

    private fun quarter(km: Double, f: Double) = (km * f).roundToInt()

    /** [legs]: (Schlüssel aus TriEstimate, Sekunden) in Reihenfolge. [bikeLaps] ≥ 2: ein Punkt je Runde. */
    fun points(legs: List<Pair<String, Double>>, bikeKm: Double, runKm: Double, bikeLaps: Int = 1): List<Point> {
        if (legs.isEmpty()) return emptyList()
        val total = legs.sumOf { it.second }
        val multi = legs.size > 1
        // Unsicherheit wächst mit der Zeit; bei kurzen Rennen kleiner
        val (lo, hi) = if (total < 2 * 3600) 5 to 10 else 10 to 25
        fun pm(sec: Double) = (((lo + (hi - lo) * sec / total) / 5).roundToInt() * 5).coerceIn(lo, hi)
        val out = mutableListOf<Point>()
        fun add(key: String, title: String, sec: Double) { out += Point(key, title, sec, pm(sec)) }
        var at = 0.0
        legs.forEachIndexed { i, (key, sec) ->
            val last = i == legs.lastIndex
            when (key) {
                "swim" -> if (!last) add("swim", t("Aus dem Wasser", "Out of the water"), at + sec)
                "ride" -> {
                    val n = if (bikeLaps in 2..4) bikeLaps else 4
                    for (q in 1 until n) add("ride$q", if (bikeLaps in 2..4) t("Rad, Ende Runde $q", "Bike, end of lap $q") else t("Rad, km ${quarter(bikeKm, q / 4.0)}", "Bike, km ${quarter(bikeKm, q / 4.0)}"), at + sec * q / n)
                    if (!last) add("t2", t("Wechsel zum Laufen", "Transition to the run"), at + sec)
                }
                "run" -> for (q in 1..3) add("run$q", t("Laufen, km ${quarter(runKm, q / 4.0)}", "Run, km ${quarter(runKm, q / 4.0)}"), at + sec * q / 4)
            }
            at += sec
        }
        add("finish", t("Ziel", "Finish"), total)
        return if (multi) out else out.filter { it.key != "t2" }
    }

    data class Setup(val places: Map<String, String> = emptyMap(), val showName: Boolean = true, val number: String = "") {
        fun format(): String = JSONObject().put("places", JSONObject(places.filterValues { it.isNotBlank() })).put("name", showName).put("number", number).toString()

        companion object {
            fun parse(s: String?) = runCatching {
                val o = JSONObject(s!!); val p = o.optJSONObject("places") ?: JSONObject()
                Setup(p.keys().asSequence().associateWith { p.optString(it) }, o.optBoolean("name", true), o.optString("number"))
            }.getOrDefault(Setup())
        }
    }
}
