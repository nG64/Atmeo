package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Rennbericht und Erholung danach.
 * Der Bericht entsteht aus den Einheiten am Renntag (analyze_pattern sessions): Schwimmen, Rad und Laufen mit Zeit und Strecke,
 * verglichen mit der Zielzeit-Schätzung und dem Verpflegungsplan.
 */
object RaceReport {
    data class Leg(val key: String, val label: String, val sec: Double, val km: Double?, val estimate: TriEstimate.Range?)
    data class Report(val race: Race, val legs: List<Leg>, val transitionsSec: Double?, val totalSec: Double, val goalHours: Pair<Double, Double>?) {
        val inGoal: Boolean? get() = goalHours?.let { (a, b) -> totalSec / 3600 in a..b + 0.0001 }
    }

    private fun sec(d: String?): Double? {
        val p = d?.split(":")?.mapNotNull { it.toIntOrNull() } ?: return null
        return when (p.size) { 3 -> p[0] * 3600.0 + p[1] * 60 + p[2]; 2 -> p[0] * 60.0 + p[1]; else -> null }
    }
    private fun km(s: String?) = s?.let { Regex("([\\d.,]+)\\s*km").find(it)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() }

    /** Baut den Bericht; null, wenn am Renntag keine passenden Einheiten aufgezeichnet sind. */
    fun build(race: Race, sessions: JSONObject?, estimate: TriEstimate.Result? = null, goalHours: Pair<Double, Double>? = null): Report? {
        val arr = sessions?.optJSONArray("sessions") ?: return null
        val list = (0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("date") == race.date.toString() }
        val multi = list.firstOrNull { it.optString("sport").lowercase() in setOf("triathlon", "multisport") }
        val names = mapOf("swim" to t("Schwimmen", "Swim"), "ride" to t("Rad", "Bike"), "run" to t("Laufen", "Run"))
        val legs = listOf("swim", "ride", "run").mapNotNull { k ->
            // Pro Disziplin die längste Einheit des Tages (Ein- und Auslaufen fallen so heraus)
            val s = list.filter { WeekShareBuilder.sportKey(it.optString("sport")) == k }.maxByOrNull { sec(it.optString("duration")) ?: 0.0 } ?: return@mapNotNull null
            val d = sec(s.optString("duration")) ?: return@mapNotNull null
            Leg(k, names[k]!!, d, km(s.optString("distance")), estimate?.leg(k)?.time)
        }
        // Triathlon braucht mindestens zwei Disziplinen; ein Lauf- oder Radrennen reicht mit einer
        // „Half Marathon“ ist kein Triathlon, auch wenn „Half“ sonst für 70.3 steht
        val marathon = race.name.contains("marathon", true) && !race.name.contains("tri", true)
        val tri = multi != null || (!marathon && RaceDistances.detect(race.name, race.notes)?.let { it.swimKm > 0 && it.bikeKm > 0 } == true)
        if (legs.isEmpty() || (legs.size < 2 && tri)) return null
        val sum = legs.sumOf { it.sec }
        val total = sec(multi?.optString("duration"))?.takeIf { it >= sum } ?: sum
        val trans = (total - sum).takeIf { multi != null && it > 30 }
        return Report(race, legs, trans, total, goalHours)
    }

    /** Zielspanne: ganze Stunden bei langen Rennen, sonst Stunden:Minuten (1:30–1:45 h). */
    fun goal(g: Pair<Double, Double>): String {
        val (a, b) = g
        return if (a % 1.0 == 0.0 && b % 1.0 == 0.0) "${a.toInt()}–${b.toInt()} h" else "${hm(a * 3600)}–${hm(b * 3600)} h"
    }

    fun hm(sec: Double): String { val m = (sec / 60).roundToInt(); return "${m / 60}:${"%02d".format(m % 60)}" }

    /** Pace bzw. Tempo je Disziplin. */
    fun pace(l: Leg): String? {
        val km = l.km ?: return null
        if (km <= 0) return null
        return when (l.key) {
            "swim" -> { val s = l.sec / (km * 10); "${(s / 60).toInt()}:${"%02d".format((s % 60).roundToInt().coerceAtMost(59))} /100 m" }
            "run" -> { val s = l.sec / km; "${(s / 60).toInt()}:${"%02d".format((s % 60).roundToInt().coerceAtMost(59))} /km" }
            else -> String.format(I18n.locale, "%.1f km/h", km / (l.sec / 3600))
        }
    }

    /** Story-Karte zum Teilen (gleicher Stil wie der Wochenrückblick). */
    fun page(r: Report): RecapPage = RecapPage(
        t("Im Ziel · ${r.race.name}", "Finished · ${r.race.name}"), hm(r.totalSec), "h",
        listOfNotNull(
            r.goalHours?.let { g -> t("Ziel ${goal(g)}", "Goal ${goal(g)}") + if (r.inGoal == true) " ✓" else "" },
            t("${r.race.date.dayOfMonth}.${r.race.date.monthValue}.${r.race.date.year}", "${r.race.date.year}-${"%02d".format(r.race.date.monthValue)}-${"%02d".format(r.race.date.dayOfMonth)}"),
        ).joinToString(" · "),
        r.legs.map { l -> (l.label + (l.km?.let { " " + Distances.fmt(it) + " km" } ?: "")) to hm(l.sec) } +
            listOfNotNull(r.transitionsSec?.let { t("Wechsel", "Transitions") to hm(it) }),
        0xFF1ED67A, key = "race")

    /** Tage nur locker nach dem Rennen: Triathlon nach Distanz, Laufrennen nach Kilometern. */
    fun easyDays(r: Report): Int {
        if (r.legs.size >= 2) return (expectedDays(r.race) / 2.0).roundToInt().coerceAtLeast(2)
        val l = r.legs.first(); val km = l.km ?: 0.0
        return when (l.key) {
            "run" -> when { km >= 40 -> 7; km >= 20 -> 3; km >= 9 -> 2; else -> 1 }
            "ride" -> when { km >= 150 -> 3; else -> 2 }
            else -> 1
        }
    }

    /** Erholungsempfehlung für die Tage nach dem Rennen. */
    fun advice(r: Report): String {
        val n = easyDays(r)
        val back = r.race.date.plusDays(n.toLong() + 1)
        val day = back.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, I18n.locale)
        return t("Erholung: $n ${if (n == 1) "Tag" else "Tage"} nur locker, keine harten Einheiten vor $day. HRV und Ruhepuls zeigen dir, wann es wieder geht.",
            "Recovery: $n easy ${if (n == 1) "day" else "days"}, no hard sessions before $day. HRV and resting HR tell you when you're ready again.")
    }

    /** Am Tag nach dem Rennen und am Tag darauf auf „Heute“ zeigen. */
    fun showOnToday(r: Race, today: LocalDate) = !r.date.isBefore(today.minusDays(2)) && r.date.isBefore(today)

    // ---------- Erholung nach dem Rennen ----------

    data class Recovery(
        val race: Race, val day: Int, val expectedDays: Int,
        val hrvDiff: Double?, val rhrDiff: Double?, val sleepMin: Double?, val recovered: Boolean,
        /** HRV der letzten Tage und Normalwert für die kleine Kurve. */
        val hrv: List<Pair<LocalDate, Double>>, val hrvBaseline: Double?,
    )

    /** Erwartete Erholungsdauer grob nach Renndistanz (Radstrecke). */
    fun expectedDays(r: Race, d: Distances? = RaceDistances.detect(r.name, r.notes)) = when (d?.sport) {
        null -> 7
        "run" -> when { d.runKm >= 40 -> 10; d.runKm >= 20 -> 5; d.runKm >= 10 -> 3; else -> 2 }
        "ride" -> if (d.bikeKm >= 150) 4 else 2
        "swim" -> 2
        else -> when { d.bikeKm >= 150 -> 14; d.bikeKm >= 80 -> 7; d.bikeKm >= 35 -> 4; else -> 2 }
    }

    /** Aus get_daily_metrics (mit hrvBaseline60d / rhrBaseline60d); null, wenn kein Rennen in den letzten 14 Tagen. */
    fun recovery(races: List<Race>, daily: JSONObject?, today: LocalDate = LocalDate.now()): Recovery? {
        val race = races.filter { it.date.isBefore(today) && !it.date.isBefore(today.minusDays(14)) }.maxByOrNull { it.date } ?: return null
        val arr = daily?.optJSONArray("rows")
        val rows = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }.sortedBy { it.optString("date") }
        fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
        val last = rows.lastOrNull { it.d("hrv") != null || it.d("restingHr") != null }
        val hrvDiff = last?.let { r -> r.d("hrv")?.let { h -> r.d("hrvBaseline60d")?.let { h - it } } }
        val rhrDiff = last?.let { r -> r.d("restingHr")?.let { h -> r.d("rhrBaseline60d")?.let { h - it } } }
        // Wieder bereit: an den letzten zwei Tagen HRV nicht mehr als 3 ms unter und Ruhepuls nicht mehr als 2 über dem Normalwert
        val two = rows.filter { it.optString("date") > race.date.toString() }.takeLast(2)
        val recovered = two.size == 2 && two.all { r ->
            val h = r.d("hrv"); val hb = r.d("hrvBaseline60d"); val p = r.d("restingHr"); val pb = r.d("rhrBaseline60d")
            (h == null || hb == null || h >= hb - 3) && (p == null || pb == null || p <= pb + 2)
        }
        val series = rows.mapNotNull { r -> r.d("hrv")?.let { v -> runCatching { LocalDate.parse(r.optString("date")) }.getOrNull()?.let { it to v } } }.takeLast(10)
        return Recovery(race, ChronoUnit.DAYS.between(race.date, today).toInt(), expectedDays(race), hrvDiff, rhrDiff,
            last?.d("sleepDurationMin"), recovered, series, last?.d("hrvBaseline60d"))
    }
}
