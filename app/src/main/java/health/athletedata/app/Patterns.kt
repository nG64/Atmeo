package health.athletedata.app

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * „Was dir guttut“: Muster, die der Server über die eigene Historie rechnet (analyze_pattern, analyze_dose_response).
 * Immer nur Beobachtungen – Gruppen unter [MIN_N] werden nicht gedeutet.
 */
object Patterns {
    const val MIN_N = 5

    enum class Strength { NONE, SLIGHT, CLEAR }

    /** Zwei Gruppen im Vergleich (z. B. HRV nach spätem Zubettgehen gegen alle anderen Tage). */
    data class Compare(
        val key: String, val title: String, val metric: String, val unit: String,
        val inN: Int, val inMean: Double, val inLabel: String,
        val outN: Int, val outMean: Double, val outLabel: String,
        val pct: Double, val sentence: String,
    ) {
        val diff get() = inMean - outMean
        val strength get() = strengthOf(pct)
        val better get() = diff > 0
    }

    /** Dosis-Wirkung: drei Stufen mit Abweichung vom eigenen 14-Tage-Normalwert am Tag danach (positiv = besser). */
    data class Bin(val label: String, val from: Double?, val to: Double?, val n: Int, val delta: Double?, val phrase: String = label) {
        val usable get() = n >= MIN_N && delta != null
    }
    data class Dose(val key: String, val title: String, val metric: String, val unit: String, val bins: List<Bin>, val sentence: String)

    data class Day(val label: String, val n: Int, val value: Double?)
    data class Weekday(val title: String, val unit: String, val days: List<Day>, val lowest: String?, val highest: String?, val sentence: String)

    data class Slope(val title: String, val n: Int, val r: Double, val slope: Double, val sentence: String) {
        val strength get() = when { abs(r) < 0.1 -> Strength.NONE; abs(r) < 0.3 -> Strength.SLIGHT; else -> Strength.CLEAR }
        /** Gleiche Stufen wie im Satz. */
        val label get() = when {
            abs(r) < 0.1 -> t("kein Zusammenhang", "no link")
            abs(r) < 0.3 -> t("schwacher Zusammenhang", "weak link")
            abs(r) < 0.5 -> t("mittlerer Zusammenhang", "moderate link")
            else -> t("deutlicher Zusammenhang", "clear link")
        }
    }

    data class Result(
        val compares: List<Compare>, val doses: List<Dose>, val weekday: Weekday?, val slope: Slope?,
        /** Auswertungen mit zu wenig Daten (für den Hinweis unten). */
        val thin: List<String>,
    ) {
        val isEmpty get() = compares.isEmpty() && doses.isEmpty() && weekday == null && slope == null
    }

    fun strengthOf(pct: Double) = when { abs(pct) < 3 -> Strength.NONE; abs(pct) < 8 -> Strength.SLIGHT; else -> Strength.CLEAR }

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun one(v: Double) = if (abs(v - v.roundToInt()) < 0.05) v.roundToInt().toString() else "%.1f".format(java.util.Locale.GERMANY, v).let { if (I18n.en) it.replace(',', '.') else it }
    fun fmt(v: Double) = one(v)

    private val weekdays = mapOf(
        "Mon" to ("Mo" to "Mon"), "Tue" to ("Di" to "Tue"), "Wed" to ("Mi" to "Wed"), "Thu" to ("Do" to "Thu"),
        "Fri" to ("Fr" to "Fri"), "Sat" to ("Sa" to "Sat"), "Sun" to ("So" to "Sun"),
    )
    private val weekdayLong = mapOf(
        "Mon" to ("montags" to "on Mondays"), "Tue" to ("dienstags" to "on Tuesdays"), "Wed" to ("mittwochs" to "on Wednesdays"),
        "Thu" to ("donnerstags" to "on Thursdays"), "Fri" to ("freitags" to "on Fridays"), "Sat" to ("samstags" to "on Saturdays"), "Sun" to ("sonntags" to "on Sundays"),
    )
    private fun wd(s: String) = weekdays[s]?.let { t(it.first, it.second) } ?: s
    private fun wdLong(s: String) = weekdayLong[s]?.let { t(it.first, it.second) } ?: s

    /** [o] enthält die Antworten unter den Schlüsseln late, long, hard, strength, weekday, scatter (jede darf fehlen). */
    fun parse(o: JSONObject?): Result {
        if (o == null) return Result(emptyList(), emptyList(), null, null, emptyList())
        val thin = mutableListOf<String>()
        val compares = listOfNotNull(
            compare(o.optJSONObject("late"), "late", thin) { cut ->
                t("Spät ins Bett", "Late to bed") to t("nach $cut", "after $cut")
            },
            compare(o.optJSONObject("long"), "long", thin) { _ ->
                t("Nach langen Einheiten", "After long sessions") to t("nach 90+ min", "after 90+ min")
            },
        )
        val doses = listOfNotNull(
            dose(o.optJSONObject("hard"), "hard", t("Harte Einheiten", "Hard sessions"), t("intensiven Einheiten", "intense sessions"), thin),
            dose(o.optJSONObject("strength"), "strength", t("Krafttraining", "Strength training"), t("Krafteinheiten", "strength sessions"), thin),
        )
        return Result(compares, doses, weekday(o.optJSONObject("weekday")), slope(o.optJSONObject("scatter")), thin)
    }

    private fun compare(j: JSONObject?, key: String, thin: MutableList<String>, labels: (String) -> Pair<String, String>): Compare? {
        if (j == null || j.optString("status") != "ok") return null
        val a = j.optJSONObject("in_group") ?: return null
        val b = j.optJSONObject("others") ?: return null
        val inN = a.optInt("n"); val outN = b.optInt("n")
        val am = a.d("mean"); val bm = b.d("mean")
        val (title, inLabel) = labels(j.optJSONObject("cutoff")?.optString("threshold").orEmpty().ifBlank { "?" })
        if (!j.optBoolean("enough", true) || inN < MIN_N || outN < MIN_N || am == null || bm == null) { thin += title; return null }
        val pct = j.d("diff_pct_of_others") ?: if (bm != 0.0) (am - bm) / bm * 100 else 0.0
        val diff = am - bm
        val word = if (diff < 0) t("niedriger", "lower") else t("höher", "higher")
        val size = one(abs(diff))
        val sentence = when (key) {
            "late" -> {
                val median = j.optJSONObject("cutoff")?.optString("median").orEmpty()
                when (strengthOf(pct)) {
                    Strength.NONE -> t("Gehst du später als sonst ins Bett (Mitte: $median), ist deine HRV kaum anders – $size ms $word.",
                        "Going to bed later than usual (your median: $median) barely changes your HRV – $size ms $word.")
                    else -> t("Gehst du eine Stunde später als sonst ins Bett (Mitte: $median), ist deine HRV am Morgen im Schnitt $size ms $word.",
                        "When you go to bed an hour later than usual (your median: $median), your morning HRV is $size ms $word on average.")
                }
            }
            else -> when (strengthOf(pct)) {
                Strength.NONE -> t("Lange Einheiten ab 90 Minuten verändern deine HRV am Tag danach kaum ($size ms $word).",
                    "Long sessions of 90+ minutes barely change your HRV the next day ($size ms $word).")
                else -> t("Am Tag nach einer Einheit ab 90 Minuten ist deine HRV im Schnitt $size ms $word.",
                    "The day after a session of 90+ minutes your HRV is $size ms $word on average.")
            }
        }
        return Compare(key, title, t("HRV", "HRV"), "ms", inN, am, inLabel, outN, bm, t("übrige Tage", "other days"), pct, sentence)
    }

    private fun dose(j: JSONObject?, key: String, title: String, what: String, thin: MutableList<String>): Dose? {
        if (j == null || j.optString("status") != "ok") { if (j != null) thin += title; return null }
        val b = j.optJSONObject("bins") ?: return null
        val names = listOf(
            Triple("low", t("leichter", "lighter"), t("leichteren", "lighter")),
            Triple("med", t("mittel", "medium"), t("mittleren", "medium")),
            Triple("high", t("härter", "harder"), t("härteren", "harder")),
        )
        val bins = names.map { (k, label, phrase) ->
            val x = b.optJSONObject(k)
            val r = x?.optJSONArray("dose_range")
            Bin(label, r?.optDouble(0)?.takeIf { !it.isNaN() }, r?.optDouble(1)?.takeIf { !it.isNaN() }, x?.optInt("n") ?: 0, x?.d("median_delta"), phrase)
        }
        val ok = bins.filter { it.usable }
        if (ok.size < 2) { thin += title; return null }
        val metric = t("HRV am Folgetag", "HRV next day")
        val worst = ok.minBy { it.delta!! }
        val best = ok.maxBy { it.delta!! }
        val allDown = ok.all { it.delta!! < 0 }
        val rising = ok.zipWithNext().all { (x, y) -> y.delta!! <= x.delta!! }
        fun from(x: Bin) = x.from?.let { t("ab Last ${it.roundToInt()}", "from load ${it.roundToInt()}") }.orEmpty()
        val sentence = when {
            allDown && rising && worst == ok.last() ->
                t("Je härter, desto tiefer: Nach den härtesten $what (${from(worst)}) liegt deine HRV am Tag danach ${one(abs(worst.delta!!))} ms unter deinem Normalwert, nach leichteren nur ${one(abs(best.delta!!))} ms.",
                    "The harder, the lower: after your hardest ${what.lowercase()} (${from(worst)}) your HRV the next day is ${one(abs(worst.delta!!))} ms below normal, after lighter ones only ${one(abs(best.delta!!))} ms.")
            abs(best.delta!! - worst.delta!!) < 2 ->
                t("Egal wie hart – deine HRV reagiert am Tag danach ähnlich (${one(worst.delta!!)} bis ${one(best.delta!!)} ms).",
                    "However hard – your HRV responds similarly the next day (${one(worst.delta!!)} to ${one(best.delta!!)} ms).")
            else -> t("Am wenigsten sinkt deine HRV nach ${best.phrase} $what (${signed(best.delta!!)} ms), am stärksten nach ${worst.phrase} (${signed(worst.delta!!)} ms).",
                "Your HRV drops least after ${best.phrase} ${what.lowercase()} (${signed(best.delta!!)} ms) and most after ${worst.phrase} ones (${signed(worst.delta!!)} ms).")
        }
        return Dose(key, title, metric, "ms", bins, sentence)
    }

    fun signed(v: Double) = (if (v > 0) "+" else if (v < 0) "−" else "±") + one(abs(v))

    private fun weekday(j: JSONObject?): Weekday? {
        if (j == null || j.optString("status") != "ok") return null
        val a = j.optJSONArray("by_weekday") ?: return null
        val days = a.objects().map { Day(wd(it.optString("label")), it.optInt("n"), it.d("value")) }
        if (days.count { it.n >= MIN_N && it.value != null } < 5) return null
        val apart = !j.has("no_day_apart")
        val low = j.optJSONObject("lowest"); val high = j.optJSONObject("highest")
        val lowApart = apart && low?.optBoolean("stands_apart") == true
        val highApart = apart && high?.optBoolean("stands_apart") == true
        val sentence = when {
            lowApart -> t("${wdLong(low!!.optString("day")).replaceFirstChar { it.uppercase() }} schläfst du am kürzesten: ${one(low.d("mean") ?: 0.0)} h statt ${one(low.d("others_mean") ?: 0.0)} h.",
                "You sleep least ${wdLong(low!!.optString("day"))}: ${one(low.d("mean") ?: 0.0)} h instead of ${one(low.d("others_mean") ?: 0.0)} h.")
            highApart -> t("${wdLong(high!!.optString("day")).replaceFirstChar { it.uppercase() }} schläfst du am längsten: ${one(high.d("mean") ?: 0.0)} h statt ${one(high.d("others_mean") ?: 0.0)} h.",
                "You sleep longest ${wdLong(high!!.optString("day"))}: ${one(high.d("mean") ?: 0.0)} h instead of ${one(high.d("others_mean") ?: 0.0)} h.")
            else -> t("Kein Wochentag fällt heraus – die Unterschiede sind normales Schwanken.", "No weekday stands out – the differences are normal day-to-day noise.")
        }
        return Weekday(t("Schlaf nach Wochentag", "Sleep by weekday"), "h", days,
            if (lowApart) wd(low!!.optString("day")) else null, if (highApart) wd(high!!.optString("day")) else null, sentence)
    }

    private fun slope(j: JSONObject?): Slope? {
        if (j == null || j.optString("status") != "ok" || !j.optBoolean("enough", true)) return null
        val n = j.optInt("n"); val r = j.d("r") ?: return null; val s = j.d("slope_y_per_x") ?: return null
        if (n < 30) return null
        val word = when { abs(r) < 0.1 -> null; abs(r) < 0.3 -> t("ein schwacher", "a weak"); abs(r) < 0.5 -> t("ein mittlerer", "a moderate"); else -> t("ein deutlicher", "a clear") }
        val sentence = if (word == null) t("Zwischen Schlafdauer und HRV zeigt sich bei dir kein Zusammenhang ($n Nächte).", "Your data shows no link between sleep duration and HRV ($n nights).")
        else t("Pro Stunde mehr Schlaf ist deine HRV im Schnitt ${one(abs(s))} ms ${if (s >= 0) "höher" else "niedriger"} – $word Zusammenhang ($n Nächte).",
            "Each extra hour of sleep goes with ${one(abs(s))} ms ${if (s >= 0) "higher" else "lower"} HRV on average – $word link ($n nights).")
        return Slope(t("Schlafdauer und HRV", "Sleep duration and HRV"), n, r, s, sentence)
    }
}
