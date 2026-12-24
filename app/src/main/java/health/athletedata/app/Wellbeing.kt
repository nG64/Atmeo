package health.athletedata.app

import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Schlaf-Regelmäßigkeit: wie stark Einschlaf- und Aufstehzeiten schwanken. */
object SleepRegularity {
    data class Night(val date: LocalDate, val bedMin: Int, val wakeMin: Int) {
        /** Wochenend-Nacht: Aufwachen am Samstag oder Sonntag. */
        val weekend get() = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    }
    data class Result(val nights: List<Night>, val bedDev: Int, val wakeDev: Int, val bedShiftWeekend: Int?, val wakeShiftWeekend: Int?) {
        /** Bis etwa 30 min gilt als regelmäßig. */
        val bedOk get() = bedDev <= 30
        /** Übliche Bettzeit (Median), Minuten ab 18:00. */
        val bedMid get() = median(nights.map { it.bedMin })
        val wakeOk get() = wakeDev <= 30
    }

    /** Minuten ab 18:00, damit Nächte über Mitternacht stetig bleiben (23:30 → 330, 0:30 → 390). */
    fun minutes(hhmm: String?): Int? {
        val p = hhmm?.split(":")?.mapNotNull { it.toIntOrNull() } ?: return null
        if (p.size < 2) return null
        val m = p[0] * 60 + p[1]
        return if (m >= 18 * 60) m - 18 * 60 else m + 6 * 60
    }

    fun clock(min: Int): String { val m = ((min + 18 * 60) % (24 * 60) + 24 * 60) % (24 * 60); return "${m / 60}:${"%02d".format(m % 60)}" }

    private fun median(v: List<Int>) = v.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2] }
    /** Mittlere Abweichung vom Median in Minuten. */
    private fun dev(v: List<Int>): Int { val m = median(v); return v.map { abs(it - m) }.average().roundToInt() }

    fun analyze(sleep: JSONObject?, nights: Int = 14): Result? {
        val arr = sleep?.optJSONArray("nights") ?: return null
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val d = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull() ?: return@mapNotNull null
            val b = minutes(o.optString("bedtime")); val w = minutes(o.optString("wake_time"))
            if (b == null || w == null || w <= b) null else Night(d, b, w)
        }.sortedBy { it.date }.takeLast(nights)
        if (list.size < 5) return null
        fun shift(sel: (Night) -> Int): Int? {
            val we = list.filter { it.weekend }.map(sel); val wd = list.filter { !it.weekend }.map(sel)
            return if (we.size >= 2 && wd.size >= 3) median(we) - median(wd) else null
        }
        return Result(list, dev(list.map { it.bedMin }), dev(list.map { it.wakeMin }), shift { it.bedMin }, shift { it.wakeMin })
    }

    fun hint(r: Result): String? {
        val b = r.bedShiftWeekend ?: 0; val w = r.wakeShiftWeekend ?: 0
        return when {
            w >= 60 || b >= 60 -> t("Am Wochenende gehst du ${fmt(b)} ins Bett und stehst ${fmt(w)} auf – das verschiebt deinen Rhythmus, der Montag fällt schwerer.",
                "At weekends you go to bed ${fmtEn(b)} and get up ${fmtEn(w)} – that shifts your rhythm and makes Monday harder.")
            r.bedOk && r.wakeOk -> t("Sehr regelmäßig – gut für Erholung und HRV.", "Very regular – good for recovery and HRV.")
            !r.bedOk -> t("Deine Einschlafzeit schwankt stark. Eine feste Zeit (±30 min) hilft der Erholung.", "Your bedtime varies a lot. A fixed time (±30 min) helps recovery.")
            else -> null
        }
    }
    private fun fmt(m: Int) = when { m > 5 -> "$m min später"; m < -5 -> "${-m} min früher"; else -> "etwa gleich" }
    private fun fmtEn(m: Int) = when { m > 5 -> "$m min later"; m < -5 -> "${-m} min earlier"; else -> "at about the same time" }
}

/** Infekt-Frühwarnung aus den Tageswerten (get_daily_metrics). */
object Infection {
    data class Signal(val label: String, val value: String, val strong: Boolean)
    data class Warning(val date: LocalDate, val signals: List<Signal>, val byAthletedata: Boolean)

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null

    /**
     * Warnung für den heutigen Tag (neueste Zeile, höchstens von gestern): athletedata meldet selbst ein Krankheits-Signal
     * oder mindestens zwei Werte sind deutlich auffällig (Ruhepuls hoch, HRV niedrig, Atemfrequenz hoch).
     */
    fun check(daily: JSONObject?, today: LocalDate = LocalDate.now()): Warning? {
        val rows = daily?.optJSONArray("rows")?.let { a -> a.objects() }.orEmpty()
        val r = rows.filter { it.d("hrv") != null || it.d("restingHr") != null }.maxByOrNull { it.optString("date") } ?: return null
        val date = runCatching { LocalDate.parse(r.optString("date")) }.getOrNull() ?: return null
        if (date.isBefore(today.minusDays(1))) return null
        val flag = r.opt("illnessFlag").let { it == true || (it is String && it.isNotBlank() && it != "null" && it != "false") }
        val sig = mutableListOf<Signal>()
        val rhr = r.d("restingHr"); val rb = r.d("rhrBaseline60d"); val rz = r.d("rhrZScore")
        if (rhr != null && rb != null && (rhr - rb >= 5 || (rz ?: 0.0) >= 1.5))
            sig += Signal(t("Ruhepuls", "Resting HR"), t("${rhr.roundToInt()} bpm · +${(rhr - rb).roundToInt()} über normal", "${rhr.roundToInt()} bpm · +${(rhr - rb).roundToInt()} above normal"), rhr - rb >= 7)
        val hrv = r.d("hrv"); val hb = r.d("hrvBaseline60d"); val hz = r.d("hrvZScore")
        if (hrv != null && hb != null && (hb - hrv >= 8 || (hz ?: 0.0) <= -1.5))
            sig += Signal("HRV", t("${hrv.roundToInt()} ms · −${(hb - hrv).roundToInt()} unter normal", "${hrv.roundToInt()} ms · −${(hb - hrv).roundToInt()} below normal"), hb - hrv >= 12)
        val resp = r.d("respiratoryRate"); val pz = r.d("respiratoryRateZScore")
        if (resp != null && (pz ?: 0.0) >= 1.5)
            sig += Signal(t("Atemfrequenz", "Breathing rate"), String.format(I18n.locale, t("%.1f /min · erhöht", "%.1f /min · raised"), resp), (pz ?: 0.0) >= 2.5)
        return if (flag || sig.size >= 2) Warning(date, sig, flag) else null
    }
}
