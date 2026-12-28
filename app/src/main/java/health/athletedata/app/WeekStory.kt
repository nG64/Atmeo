package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/** Kleine Grafik auf einer Story-Seite (wächst beim Einblenden). */
sealed interface RecapChart {
    /** Balken, z. B. Stunden der letzten Wochen; [highlight] ist hervorgehoben. */
    data class Bars(val labels: List<String>, val values: List<Double>, val highlight: Int = values.lastIndex, val color: Long = 0xFF1ED67A) : RecapChart
    /** Mo–So, gestapelt nach Sportart (Minuten). */
    data class Days(val days: List<Pair<String, Map<String, Double>>>) : RecapChart
    /** Anteile als Band (Name, Anteil 0..1, Farbe). */
    data class Split(val parts: List<Triple<String, Double, Long>>) : RecapChart
    /** Verlauf über die Tage; [baseline] als gestrichelte Linie. */
    data class Line(val values: List<Double?>, val labels: List<String>, val baseline: Double? = null, val color: Long = 0xFF9D92FF) : RecapChart
}

/** Vergleiche, Abzeichen und zusätzliche Seiten für Wochen- und Monatsrückblick. */
object WeekStory {
    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
    fun hm(h: Double): String { val m = Math.round(abs(h) * 60).toInt(); return "${m / 60}:${"%02d".format(m % 60)}" }
    /** „+2:10 h“ / „−0:45 h“. */
    fun signedH(h: Double) = (if (h >= 0) "+" else "−") + hm(h) + " h"
    private fun signed(v: Int) = (if (v > 0) "+" else if (v < 0) "−" else "±") + abs(v)

    val dayNames get() = if (I18n.en) listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") else listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    private val sportLong get() = mapOf("ride" to t("Radfahrt", "ride"), "run" to t("Lauf", "run"), "swim" to t("Schwimmen", "swim"))
    private fun longest(k: String) = when (k) {
        "ride" -> t("Längste Radfahrt", "Longest ride"); "run" -> t("Längster Lauf", "Longest run"); else -> t("Längstes Schwimmen", "Longest swim")
    }

    /** Wochen (Montag → Stunden) aus weekly_volume, aufsteigend. */
    fun weeks(ctx: JSONObject?): List<Pair<LocalDate, Double>> = ctx?.optJSONArray("weekly_volume").objects().mapNotNull { w ->
        val d = runCatching { LocalDate.parse(w.optString("week")) }.getOrNull() ?: return@mapNotNull null
        d to (w.d("hours") ?: 0.0)
    }.sortedBy { it.first }

    /** Platz dieser Woche unter den letzten (bis zu) 12 Wochen; null bei weniger als 6 Wochen. */
    fun rank(ctx: JSONObject?, start: LocalDate, hours: Double): Pair<Int, List<Double>>? {
        val vals = weeks(ctx).filter { it.first <= start }.takeLast(12).map { if (it.first == start) hours else it.second }
            .let { if (weeks(ctx).none { it.first == start }) (it + hours).takeLast(12) else it }
        if (vals.size < 6) return null
        return (1 + vals.count { it > hours + 1e-9 }) to vals
    }

    /** Treppe: in welchem Teil deiner letzten Wochen diese Woche liegt. */
    fun stairs(rank: Int, n: Int): RecapStairs {
        val f = rank.toDouble() / n
        val you = when { rank == 1 || f <= 0.1 -> 0; f <= 0.25 -> 1; f <= 0.5 -> 2; else -> 3 }
        return RecapStairs(
            listOf(t("Top 10 %", "Top 10 %"), t("Top 25 %", "Top 25 %"), t("Top 50 %", "Top 50 %"), t("Rest", "Rest")), you,
            t("Platz $rank von $n Wochen", "Rank $rank of $n weeks"),
            if (rank < n) t("Mehr als in ${n - rank} deiner letzten Wochen", "More than ${n - rank} of your recent weeks") else null,
        )
    }

    fun hero(totals: JSONObject, ctx: JSONObject?, start: LocalDate, hours: Double, active: Int?): RecapHero {
        val end = start.plusDays(6)
        val r = rank(ctx, start, hours)
        return RecapHero(
            t("Deine Woche", "Your week"), "${start.dayOfMonth}.${start.monthValue}. – ${end.dayOfMonth}.${end.monthValue}.",
            t("Trainingszeit", "Training time"),
            rank = r?.let { (k, v) -> if (k == 1) t("Beste von ${v.size}", "Best of ${v.size}") else t("Platz $k / ${v.size}", "#$k of ${v.size}") },
            tiles = listOfNotNull(
                t("Einheiten", "Sessions") to "${totals.optInt("sessions")}",
                active?.let { t("Aktive Tage", "Active days") to "$it / 7" },
                t("Belastung", "Load") to "${totals.optInt("load")}",
            ).take(3),
            stairs = r?.let { (k, v) -> stairs(k, v.size) },
        )
    }

    fun prevHours(ctx: JSONObject?, start: LocalDate) = weeks(ctx).firstOrNull { it.first == start.minusWeeks(1) }?.second

    /** Schnitt der vier Wochen davor (mindestens zwei vorhanden). */
    fun avg4(ctx: JSONObject?, start: LocalDate) = weeks(ctx).filter { it.first < start && it.first >= start.minusWeeks(4) }
        .takeIf { it.size >= 2 }?.map { it.second }?.average()

    /** Wie viele Wochen direkt davor weniger Stunden hatten. */
    fun beaten(ctx: JSONObject?, start: LocalDate, hours: Double) =
        weeks(ctx).filter { it.first < start }.reversed().takeWhile { it.second < hours }.size

    fun deltaText(ctx: JSONObject?, start: LocalDate, hours: Double): String? =
        prevHours(ctx, start)?.let { t("${signedH(hours - it)} zur Vorwoche", "${signedH(hours - it)} vs last week") }

    /** Längster Tag je Sportart, wenn er in diese Woche fällt (über das ganze Fenster von [ctx]). */
    private fun longestInWeek(ctx: JSONObject?, start: LocalDate): List<String> {
        val n = weeks(ctx).size.takeIf { it >= 6 } ?: return emptyList()
        val by = ctx?.optJSONObject("daily_records")?.optJSONObject("by_sport") ?: return emptyList()
        return listOf("ride", "run", "swim").mapNotNull { k ->
            val d = by.optJSONObject(k)?.optJSONObject("best_day")?.optString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
            if (d < start || d > start.plusDays(6)) null else t("${longest(k)} seit $n Wochen", "${longest(k)} in $n weeks")
        }
    }

    /** Auszeichnungen der Woche (ohne Emoji), wichtigste zuerst. */
    fun badges(summary: JSONObject?, ctx: JSONObject?, sessions: JSONObject?, start: LocalDate): List<String> = buildList {
        val tot = summary?.optJSONObject("range_totals") ?: return@buildList
        val hours = tot.d("hours") ?: 0.0
        val n = beaten(ctx, start, hours)
        if (n >= 4 && hours >= 1) add(t("Meiste Stunden seit $n Wochen", "Most hours in $n weeks"))
        val plan = summary.optJSONObject("plan_adherence")
        if (plan != null && plan.optInt("planned_graded") >= 3 && plan.optInt("completion_pct") >= 100) add(t("Plan 100 %", "Plan 100 %"))
        addAll(longestInWeek(ctx, start))
        val key = plan?.optJSONObject("key_sessions")
        if (key != null && key.optInt("completed") >= 2 && key.optInt("missed") == 0 && plan.optInt("completion_pct") < 100)
            add(t("Alle Schlüsseleinheiten", "Every key session"))
        val active = activeDays(days(sessions, start))
        if (active == 7) add(t("Jeden Tag aktiv", "Active every day"))
        val sports = tot.optJSONObject("by_sport")?.let { b -> b.keys().asSequence().count { (b.d(it) ?: 0.0) >= 0.3 && WeekShareBuilder.sportKey(it) in setOf("ride", "run", "swim") } } ?: 0
        if (sports == 3) add(t("Swim · Bike · Run", "Swim · Bike · Run"))
    }

    private fun minutes(d: String?): Double? {
        val p = d?.split(":")?.mapNotNull { it.toIntOrNull() } ?: return null
        return when (p.size) { 3 -> p[0] * 60 + p[1] + p[2] / 60.0; 2 -> p[0] + p[1] / 60.0; else -> null }
    }

    /** Mo..So: Minuten je Sportart aus der Einheitenliste. */
    fun days(sessions: JSONObject?, start: LocalDate): List<Pair<String, Map<String, Double>>> {
        val list = sessions?.optJSONArray("sessions").objects()
        return (0..6).map { i ->
            val d = start.plusDays(i.toLong()).toString()
            dayNames[i] to list.filter { it.optString("date") == d }
                .groupBy { WeekShareBuilder.sportKey(it.optString("sport")) }
                .mapValues { (_, v) -> v.sumOf { minutes(it.optString("duration")) ?: 0.0 } }
        }
    }

    fun activeDays(days: List<Pair<String, Map<String, Double>>>) = days.count { it.second.values.sum() > 0 }

    /** Locker (Z1+Z2), mittel (Z3), hart (Z4+Z5) als Anteile. */
    fun intensity(summary: JSONObject?): Triple<Double, Double, Double>? {
        val hz = summary?.optJSONObject("hr_zones") ?: return null
        if ((hz.d("total_hours") ?: 0.0) < 0.5) return null
        val z = hz.optJSONObject("zones") ?: return null
        fun h(k: String) = z.optJSONObject(k).d("hours") ?: 0.0
        val easy = h("z1") + h("z2"); val mid = h("z3"); val hard = h("z4") + h("z5")
        val sum = easy + mid + hard
        if (sum <= 0) return null
        return Triple(easy / sum, mid / sum, hard / sum)
    }

    fun intensityPage(summary: JSONObject?, ctx: JSONObject?): RecapPage? {
        val (e, m, h) = intensity(summary) ?: return null
        val pe = (e * 100).roundToInt()
        val before = intensity(ctx)?.first?.let { (it * 100).roundToInt() }
        return RecapPage(t("Locker vs. hart", "Easy vs hard"), "$pe", t("% locker", "% easy"), when {
            pe >= 75 && h >= 0.05 -> t("Viel locker, gezielt hart – genau so baut man Ausdauer auf.", "Mostly easy, a little hard – that's how endurance is built.")
            pe >= 75 -> t("Fast alles locker – gute Grundlage, Tempo darf auch mal sein.", "Almost all easy – a good base, some speed is fine too.")
            m >= 0.3 -> t("Viel im mittleren Bereich – nicht ganz locker, nicht ganz hart.", "A lot in the middle – not quite easy, not quite hard.")
            else -> t("Eine harte Woche – plane genug lockere Einheiten ein.", "A hard week – keep enough easy sessions in.")
        }, listOf(t("Locker · Z1–2", "Easy · Z1–2") to "$pe %", t("Mittel · Z3", "Moderate · Z3") to "${(m * 100).roundToInt()} %",
            t("Hart · Z4–5", "Hard · Z4–5") to "${(h * 100).roundToInt()} %"), 0xFF1ED67A, key = "intensity",
            delta = before?.let { t("${signed(pe - it)} Punkte zum Schnitt", "${signed(pe - it)} pts vs average") }, deltaGood = before?.let { pe >= it },
            chart = RecapChart.Split(listOf(Triple(t("Locker", "Easy"), e, 0xFF1ED67A), Triple(t("Mittel", "Moderate"), m, 0xFFFFC53D), Triple(t("Hart", "Hard"), h, 0xFFFF5A5F))))
    }

    /** HRV und Ruhepuls der Woche aus get_daily_metrics (Zeilen mit date). */
    fun recovery(daily: JSONObject?, start: LocalDate): Recovery? {
        val rows = daily?.optJSONArray("rows").objects().associateBy { it.optString("date") }
        if (rows.isEmpty()) return null
        val days = (0..6).map { rows[start.plusDays(it.toLong()).toString()] }
        val hrv = days.map { it.d("hrv") }
        val rhr = days.map { it.d("restingHr") }
        if (hrv.all { it == null } && rhr.all { it == null }) return null
        val last = days.lastOrNull { it != null }
        val ctl = days.map { it.d("ctl") }
        return Recovery(hrv, rhr, last.d("hrvBaseline60d"), last.d("rhrBaseline60d"), ctl)
    }

    data class Recovery(val hrv: List<Double?>, val rhr: List<Double?>, val hrvBase: Double?, val rhrBase: Double?, val ctl: List<Double?>) {
        val hrvAvg get() = hrv.filterNotNull().takeIf { it.isNotEmpty() }?.average()
        val rhrAvg get() = rhr.filterNotNull().takeIf { it.isNotEmpty() }?.average()
    }

    /** Ausblick: die geplante nächste Woche. */
    fun outlookPage(next: JSONObject?, raceName: String?, raceDate: LocalDate?, nextStart: LocalDate, today: LocalDate): RecapPage? {
        val list = next?.optJSONArray("sessions").objects().filter { s ->
            s.optString("sport") != "Rest" && runCatching { LocalDate.parse(s.optString("date").take(10)) }.getOrNull()?.let { it >= nextStart && it <= nextStart.plusDays(6) } == true
        }
        val days = raceDate?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }?.takeIf { it >= 0 }
        if (list.isEmpty() && days == null) return null
        val min = list.sumOf { it.d("targetDurationMin") ?: 0.0 }
        val key = list.filter { (it.d("targetDurationMin") ?: 0.0) >= 30 }.sortedByDescending { it.d("targetLoad") ?: 0.0 }.take(3).sortedBy { it.optString("date") }
        val lines = buildList {
            key.forEach { s ->
                val d = runCatching { LocalDate.parse(s.optString("date").take(10)) }.getOrNull()
                add((d?.let { dayNames[it.dayOfWeek.value - 1] + " · " } ?: "") + s.optString("title").substringBefore(" – ").take(30) to hm((s.d("targetDurationMin") ?: 0.0) / 60) + " h")
            }
            if (days != null && raceName != null) add("🏁 $raceName" to t("in $days Tagen", "in $days days"))
        }
        return if (list.isNotEmpty()) RecapPage(t("Ausblick · nächste Woche", "Up next · next week"), hm(min / 60), t("h geplant", "h planned"),
            t("${list.size} Einheiten stehen an. Die wichtigsten:", "${list.size} sessions coming up. The key ones:"), lines, 0xFF3D8BFF, key = "outlook")
        else RecapPage(t("Ausblick", "Up next"), "$days", t("Tage", "days"), t("bis $raceName.", "to $raceName."), emptyList(), 0xFF3D8BFF, key = "outlook")
    }

    /** Erfolge der Woche als eigene Seite. */
    fun badgesPage(badges: List<String>): RecapPage? = badges.takeIf { it.isNotEmpty() }?.let {
        RecapPage(t("Erfolge der Woche", "This week's wins"), "${it.size}", if (it.size == 1) t("Erfolg", "win") else t("Erfolge", "wins"),
            t("Darauf kannst du stolz sein.", "Something to be proud of."), it.take(5).map { b -> "★" to b }, 0xFFFFC53D, key = "badges")
    }

    // ---------- Monat ----------

    private val months get() = if (I18n.en) listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        else listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")
    fun monthName(m: YearMonth) = "${months[m.monthValue - 1]} ${m.year}"

    /** Monat, auf den zurückgeblickt wird: in den ersten Tagen der vergangene. */
    fun defaultMonth(today: LocalDate): YearMonth = YearMonth.from(today).let { if (today.dayOfMonth <= 7) it.minusMonths(1) else it }

    fun monthPages(summary: JSONObject?, prev: JSONObject?, month: YearMonth): List<RecapPage> {
        val tot = summary?.optJSONObject("range_totals") ?: return emptyList()
        val hours = tot.d("hours") ?: 0.0
        if (hours <= 0 && tot.optInt("sessions") == 0) return emptyList()
        val ph = prev?.optJSONObject("range_totals").d("hours")
        val pages = mutableListOf<RecapPage>()
        val wk = weeks(summary).filter { YearMonth.from(it.first.plusDays(3)) == month }
        pages += RecapPage(t("Dein ${monthName(month)}", "Your ${monthName(month)}"), hm(hours), "h",
            t("${tot.optInt("sessions")} Einheiten · Belastung ${tot.optInt("load")}", "${tot.optInt("sessions")} sessions · load ${tot.optInt("load")}"),
            color = 0xFF1ED67A, key = "month",
            delta = ph?.let { t("${signedH(hours - it)} zum Vormonat", "${signedH(hours - it)} vs last month") }, deltaGood = ph?.let { hours >= it },
            chart = wk.takeIf { it.size >= 2 }?.let { w -> RecapChart.Bars(w.map { t("KW", "W") + it.first.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear()) }, w.map { it.second }, w.indices.maxBy { w[it].second }) })
        val base = WeekRecap.pages(summary, null, null, month.atDay(1), monthMode = true).filter { it.key in setOf("sports", "highlight", "plan") }
        pages += base
        intensityPage(summary, prev)?.let { pages += it.copy(delta = it.delta?.replace(t("zum Schnitt", "vs average"), t("zum Vormonat", "vs last month"))) }
        val w = summary.optJSONObject("wellness"); val pw = prev?.optJSONObject("wellness")
        val hrv = w.d("hrv_avg"); val rhr = w.d("rhr_avg"); val sl = w.d("sleep_avg_hours")
        if (hrv != null || sl != null) {
            val dh = hrv?.let { a -> pw.d("hrv_avg")?.let { (a - it).roundToInt() } }
            pages += RecapPage(t("Erholung", "Recovery"), sl?.let { hm(it) } ?: "${hrv?.roundToInt()}", if (sl != null) t("h Schlaf", "h sleep") else "ms HRV",
                t("Durchschnitt im ${monthName(month).substringBefore(" ")}", "Average in ${monthName(month).substringBefore(" ")}"),
                listOfNotNull(hrv?.let { "HRV" to "${it.roundToInt()} ms" }, rhr?.let { t("Ruhepuls", "Resting HR") to "${it.roundToInt()}" }),
                0xFF9D92FF, key = "sleep", delta = dh?.let { t("HRV ${signed(it)} ms zum Vormonat", "HRV ${signed(it)} ms vs last month") }, deltaGood = dh?.let { it >= 0 })
        }
        summary.optJSONObject("pmc")?.optJSONObject("window")?.let { win ->
            val end = win.optJSONObject("end").d("ctl") ?: return@let
            val ch = win.d("ctl_change") ?: (win.optJSONObject("start").d("ctl")?.let { end - it })
            pages += RecapPage("Fitness", end.roundToInt().toString(), Detail.fitnessUnit, when {
                ch == null -> t("Deine Fitness am Monatsende.", "Your fitness at month end.")
                ch >= 2 -> t("Deutlich fitter als zu Monatsbeginn.", "Clearly fitter than at the start of the month.")
                ch <= -2 -> t("Etwas weniger als zu Monatsbeginn – Erholung gehört dazu.", "A bit lower than at the start – recovery is part of it.")
                else -> t("Stabil über den Monat.", "Stable across the month.")
            }, color = 0xFF3FC1E8, key = "fitness", delta = ch?.let { t("${signed(it.roundToInt())} im Monat", "${signed(it.roundToInt())} this month") }, deltaGood = ch?.let { it >= 0 })
        }
        return pages
    }
}
