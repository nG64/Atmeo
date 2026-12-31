package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** Deine Werte: bis zu vier selbst gewählte Kennzahlen ganz oben im Fortschritt. */
object Pins {
    /** [key] steht in den Einstellungen und darf sich nicht ändern. */
    enum class Key(val key: String) {
        HOURS("hours"), RIDE("ride"), RUN("run"), SWIM("swim"), FITNESS("ctl"), SLEEP("sleep"), HRV("hrv"), RHR("rhr"), WEIGHT("weight"), FTP("ftp");

        val title get() = when (this) {
            HOURS -> t("Stunden diese Woche", "Hours this week")
            RIDE -> t("Rad diese Woche", "Bike this week")
            RUN -> t("Laufen diese Woche", "Run this week")
            SWIM -> t("Schwimmen diese Woche", "Swim this week")
            FITNESS -> Detail.fitnessTitle
            SLEEP -> t("Schlaf", "Sleep")
            HRV -> "HRV"
            RHR -> t("Ruhepuls", "Resting HR")
            WEIGHT -> t("Gewicht", "Weight")
            FTP -> "FTP"
        }
    }

    /** [line] sind Wochenwerte, älteste zuerst; [good] null = weder gut noch schlecht. */
    class Value(val text: String, val unit: String, val sub: String?, val good: Boolean?, val line: List<Double>)

    const val MAX = 4
    val DEFAULT = listOf(Key.HOURS, Key.FITNESS, Key.SLEEP, Key.RHR)
    private const val PREF = "pins"
    private const val WEEKS = 12

    private val state = MutableStateFlow(DEFAULT)
    val items: StateFlow<List<Key>> = state

    internal fun parse(s: String?): List<Key> = if (s == null) DEFAULT else s.split(",").mapNotNull { k -> Key.entries.firstOrNull { it.key == k } }.distinct().take(MAX)
    fun load(p: SharedPreferences) { state.value = parse(p.getString(PREF, null)) }

    /** Wählt [k] an oder ab; sind schon [MAX] gewählt, passiert nichts. */
    internal fun toggled(list: List<Key>, k: Key) = if (k in list) list - k else if (list.size < MAX) list + k else list
    fun toggle(p: SharedPreferences, k: Key) { state.value = toggled(state.value, k); p.edit().putString(PREF, state.value.joinToString(",") { it.key }).apply() }

    fun of(k: Key, days: List<DayPoint>, sessions: List<Progress.Session>, ftp: Double?, today: LocalDate): Value? = when (k) {
        Key.HOURS -> week(sessions, today, { (it.minutes ?: 0.0) / 60 }) { hm(it) to "h" }
        Key.RIDE, Key.RUN, Key.SWIM -> week(sessions.filter { AllSessions.group(it) == k.key }, today, { it.km ?: 0.0 }) { if (k == Key.SWIM) ShareReport.int(it * 1000) to "m" else (if (it < 100) ShareReport.f1(it) else ShareReport.int(it)) to "km" }
        Key.FITNESS -> body(days, today, { it.ctl }, true, 0, "")
        Key.HRV -> body(days, today, { it.hrv }, true, 0, "ms")
        Key.RHR -> body(days, today, { it.restingHr }, false, 0, "bpm")
        Key.SLEEP -> body(days, today, { it.sleepMin?.div(60) }, true, -1, "h")
        Key.WEIGHT -> body(days, today, { it.weight }, null, 1, "kg")
        Key.FTP -> ftp?.let { f -> Value(Math.round(f).toString(), "W", days.lastOrNull { it.weight != null }?.weight?.let { w -> "${ShareReport.f1(f / w)} W/kg" }, null, emptyList()) }
    }

    private fun hm(hours: Double) = Math.round(hours * 60).let { "${it / 60}:%02d".format(it % 60) }

    /** Diese Woche bis heute, darunter der Schnitt der vier vollen Wochen davor. */
    private fun week(sessions: List<Progress.Session>, today: LocalDate, of: (Progress.Session) -> Double, show: (Double) -> Pair<String, String>): Value {
        val now = Season.monday(today)
        val sums = sessions.mapNotNull { s -> runCatching { LocalDate.parse(s.date.take(10)) }.getOrNull()?.let { Season.monday(it) to of(s) } }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val line = (WEEKS - 1 downTo 0).map { sums[now.minusWeeks(it.toLong())] ?: 0.0 }
        val mean = line.dropLast(1).takeLast(4).average(); val (v, unit) = show(line.last())
        return Value(v, unit, if (mean > 0) show(mean).let { (m, u) -> t("sonst Ø $m $u", "usually avg $m $u") } else null, null, line)
    }

    /**
     * Schnitt der laufenden Kalenderwoche, genau wie unter „Körper und Trends“, gegen die vier Wochen davor.
     * Fehlen in dieser Woche noch Werte, zählt die letzte. [digits] -1 = Stunden und Minuten.
     */
    private fun body(days: List<DayPoint>, today: LocalDate, of: (DayPoint) -> Double?, up: Boolean?, digits: Int, unit: String): Value? {
        val by = days.filter { it.date <= today }.mapNotNull { d -> of(d)?.let { Season.monday(d.date) to it } }.groupBy({ it.first }, { it.second })
        val week = by.keys.maxOrNull()?.takeIf { it >= Season.monday(today).minusWeeks(1) } ?: return null; val now = Season.mean(by.getValue(week))
        val before = (1L..4L).flatMap { by[week.minusWeeks(it)].orEmpty() }.takeIf { it.isNotEmpty() }?.average()
        fun show(v: Double) = when (digits) { -1 -> hm(v); 0 -> Math.round(v).toString(); else -> ShareReport.f1(v) }
        val d = before?.let { now - it }; val small = d != null && show(kotlin.math.abs(d)) == show(0.0)
        val line = (WEEKS - 1 downTo 0).mapNotNull { by[week.minusWeeks(it.toLong())]?.let(Season::mean) }
        return Value(show(now), unit, when { d == null -> t("Ø diese Woche", "this week's avg"); small -> t("wie im Vormonat", "same as last month"); else -> (if (d > 0) "▲ " else "▼ ") + show(kotlin.math.abs(d)) + t(" zum Vormonat", " vs last month") },
            if (d == null || small || up == null) null else (d > 0) == up, line)
    }
}
