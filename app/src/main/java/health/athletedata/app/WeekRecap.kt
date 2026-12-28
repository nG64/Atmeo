package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

/** Wochenrückblick als Folge von Story-Karten. */
data class RecapPage(val kicker: String, val big: String, val unit: String, val text: String, val lines: List<Pair<String, String>> = emptyList(), val color: Long,
    /** Stabiler Schlüssel (week, days, sports, intensity, highlight, plan, sleep, fitness, badges, yearago, outlook) – unabhängig von der Sprache. */
    val key: String = "",
    /** Vergleich, z. B. „+2:10 h zur Vorwoche“; [deltaGood] färbt ihn grün oder orange (null = neutral). */
    val delta: String? = null, val deltaGood: Boolean? = null,
    val chart: RecapChart? = null,
    /** Große Eröffnungskarte mit Enthüllungs-Animation (erste Seite von Woche und Jahr). */
    val hero: RecapHero? = null)

/** Eröffnungskarte: Titel in zwei Zeilen, leuchtender Hauptwert mit Platz-Plakette, Treppe und kleine Kacheln. */
data class RecapHero(
    val line1: String, val line2: String, val label: String,
    val rank: String? = null, val tiles: List<Pair<String, String>> = emptyList(), val stairs: RecapStairs? = null,
)

/** Treppe von oben (bestes Viertel) nach unten; [you] = Stufe der gezeigten Woche. */
data class RecapStairs(val steps: List<String>, val you: Int, val caption: String, val sub: String? = null)

object WeekRecap {
    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
    private fun f1(d: Double) = String.format(I18n.locale, "%.1f", d)
    private fun hm(h: Double): String { val m = Math.round(h * 60).toInt(); return "${m / 60}:${"%02d".format(m % 60)}" }

    private val sportDe get() = mapOf("Ride" to t("Rad", "Bike"), "Run" to t("Laufen", "Run"), "Swim" to t("Schwimmen", "Swim"), "Strength" to t("Kraft", "Strength"), "Walk" to t("Gehen", "Walk"), "Hike" to t("Wandern", "Hike"))

    /** Montag der Woche, auf die zurückgeblickt wird (ab Sonntag die laufende, sonst die vergangene). */
    fun weekStart(today: LocalDate): LocalDate {
        val monday = today.with(java.time.DayOfWeek.MONDAY)
        return if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY) monday else monday.minusWeeks(1)
    }

    /**
     * [ctx] = Zusammenfassung der letzten ~12 Wochen bis Ende dieser Woche (Vergleiche, Abzeichen),
     * [sessions] = Einheitenliste der Woche, [daily] = get_daily_metrics der Woche, [next] = Plan der Folgewoche.
     */
    fun pages(
        summary: JSONObject?, sleep: JSONObject?, pmc: JSONObject?, start: LocalDate,
        ctx: JSONObject? = null, sessions: JSONObject? = null, daily: JSONObject? = null, next: JSONObject? = null,
        raceName: String? = null, raceDate: LocalDate? = null, today: LocalDate = LocalDate.now(), monthMode: Boolean = false,
    ): List<RecapPage> {
        val t = summary?.optJSONObject("range_totals") ?: return emptyList()
        val end = start.plusDays(6)
        val range = "${start.dayOfMonth}.${start.monthValue}. – ${end.dayOfMonth}.${end.monthValue}."
        val pages = mutableListOf<RecapPage>()
        val hours = t.d("hours") ?: 0.0
        val prev = WeekStory.prevHours(ctx, start)
        val avg4 = WeekStory.avg4(ctx, start)
        val hist = WeekStory.weeks(ctx).filter { it.first <= start }.takeLast(8)
        pages += RecapPage(t("Deine Woche · $range", "Your week · $range"), hm(hours), "h",
            t("${t.optInt("sessions")} Einheiten · Belastung ${t.optInt("load")}", "${t.optInt("sessions")} sessions · load ${t.optInt("load")}"),
            listOfNotNull(avg4?.let { t("Ø der 4 Wochen davor", "Avg of the 4 weeks before") to hm(it) + " h" }),
            color = 0xFF1ED67A, key = "week",
            hero = if (monthMode) null else WeekStory.hero(t, ctx, start, hours, WeekStory.activeDays(WeekStory.days(sessions, start)).takeIf { sessions != null }),
            delta = WeekStory.deltaText(ctx, start, hours), deltaGood = prev?.let { hours >= it },
            chart = hist.takeIf { it.size >= 3 && it.last().first == start }?.let { h ->
                RecapChart.Bars(h.map { "${it.first.dayOfMonth}.${it.first.monthValue}." }, h.map { it.second })
            })

        val days = WeekStory.days(sessions, start)
        val active = WeekStory.activeDays(days)
        if (!monthMode && sessions != null && active > 0) {
            val longestDay = days.maxBy { it.second.values.sum() }
            pages += RecapPage(t("Tag für Tag", "Day by day"), "$active", t("von 7 Tagen aktiv", "of 7 days active"), when {
                active == 7 -> t("Jeden Tag in Bewegung – stark!", "Moving every single day – strong!")
                active <= 2 -> t("Wenige Tage, dafür gezielt.", "Few days, but focused.")
                else -> t("Am meisten los war am ${longestDay.first}.", "${longestDay.first} was your biggest day.")
            }, listOf(t("Längster Tag", "Biggest day") to "${longestDay.first} · ${hm(longestDay.second.values.sum() / 60)} h"), 0xFF3D8BFF, key = "days",
                chart = RecapChart.Days(days))
        }

        val by = t.optJSONObject("by_sport")
        val dist = t.optJSONObject("by_sport_distance_display")
        if (by != null && by.length() > 0) {
            val lines = by.keys().asSequence().map { it to (by.d(it) ?: 0.0) }.sortedByDescending { it.second }.map { (s, h) ->
                (sportDe[s] ?: s) to (hm(h) + " h" + (dist?.optString(s)?.takeIf { it.isNotBlank() }?.let { " · " + (Units.display(it, s) ?: it) } ?: ""))
            }.toList()
            pages += RecapPage(t("Sportarten", "Sports"), lines.size.toString(), if (lines.size == 1) t("Sportart", "Sport") else t("Sportarten", "Sports"), t("So hast du deine Zeit verteilt.", "How you spent your time."), lines, 0xFF3D8BFF, key = "sports")
        }

        if (!monthMode) WeekStory.intensityPage(summary, ctx)?.let { pages += it }

        val best = summary.optJSONObject("daily_records")?.optJSONObject("by_sport")
        val highlight = listOf("ride" to "Längste Radfahrt", "run" to "Längster Lauf", "swim" to "Längstes Schwimmen").mapNotNull { (k, l0) ->
            val l = when (k) { "ride" -> t(l0, "Longest ride"); "run" -> t(l0, "Longest run"); else -> t(l0, "Longest swim") }
            val b = best?.optJSONObject(k)?.optJSONObject("best_day") ?: return@mapNotNull null
            val km = Units.km(b.optString("distance_display")) ?: return@mapNotNull null
            Triple(l, km, b.optString("date")) to k
        }.maxByOrNull { (tr, k) -> if (k == "ride") tr.second / 4 else if (k == "swim") tr.second * 4 else tr.second }
        val highlightSport = highlight?.second
        if (highlight != null) {
            val (lbl, km, date) = highlight.first
            val d = runCatching { LocalDate.parse(date) }.getOrNull()
            val (hlBig, hlUnit) = if (highlightSport == "swim") Units.bigUnit(km, "swim") else f1(km).removeSuffix(",0").removeSuffix(".0") to "km"
            val since = if (monthMode) null else WeekStory.badges(summary, ctx, null, start).firstOrNull { it.startsWith(lbl) }
            pages += RecapPage("Highlight", hlBig, hlUnit,
                lbl + (d?.let { if (monthMode) t(" am ${it.dayOfMonth}.${it.monthValue}.", " on ${it.dayOfMonth}/${it.monthValue}") else t(" am ${weekday(it)}", " on ${weekday(it)}") } ?: ""),
                color = 0xFFFFC53D, key = "highlight", delta = since?.let { "★ $it" }, deltaGood = since?.let { true })
        }

        summary.optJSONObject("plan_adherence")?.takeIf { it.optInt("planned_graded") > 0 }?.let { a ->
            val pct = a.optInt("completion_pct")
            pages += RecapPage("Plan", "$pct", "%", when {
                pct >= 90 -> t("Fast alles umgesetzt – top!", "Almost everything done – great!")
                pct >= 70 -> t("Solide Woche, ein paar Einheiten sind ausgefallen.", "Solid week, a few sessions were missed.")
                else -> t("Diese Woche lief anders als geplant – passiert.", "This week didn't go to plan – it happens.")
            }, listOfNotNull(t("Erledigt", "Done") to t("${a.optInt("completed")} von ${a.optInt("planned_graded")}", "${a.optInt("completed")} of ${a.optInt("planned_graded")}"),
                a.optJSONObject("key_sessions")?.takeIf { it.optInt("completed") + it.optInt("missed") > 0 }?.let { k ->
                    t("Schlüsseleinheiten", "Key sessions") to t("${k.optInt("completed")} von ${k.optInt("completed") + k.optInt("missed")}", "${k.optInt("completed")} of ${k.optInt("completed") + k.optInt("missed")}")
                }), 0xFFFF8A3D, key = "plan")
        }

        val nights = sleep?.optJSONArray("nights")?.let { arr -> arr.objects() }.orEmpty()
            .filter { n -> runCatching { LocalDate.parse(n.optString("date")) }.getOrNull()?.let { !it.isBefore(start) && !it.isAfter(end) } == true }
        val rec = WeekStory.recovery(daily, start)
        if (nights.isNotEmpty() || rec != null) {
            fun avg(k: String) = nights.mapNotNull { it.d(k) }.takeIf { it.isNotEmpty() }?.average()
            val asleep = avg("asleep_min") ?: daily?.optJSONArray("rows").objects().filter { r -> r.optString("date").let { it >= start.toString() && it <= end.toString() } }
                .mapNotNull { it.d("sleepDurationMin") }.takeIf { it.isNotEmpty() }?.average()
            val hrv = avg("hrv_ms") ?: rec?.hrvAvg
            val rhr = avg("resting_hr") ?: rec?.rhrAvg
            val dHrv = hrv?.let { h -> rec?.hrvBase?.let { Math.round(h - it).toInt() } }
            val n = nights.size.takeIf { it > 0 } ?: rec?.hrv?.count { it != null } ?: 0
            pages += RecapPage(t("Schlaf & Erholung", "Sleep & recovery"), asleep?.let { hm(it / 60) } ?: hrv?.let { "${Math.round(it)}" } ?: "–",
                if (asleep != null) t("h pro Nacht", "h per night") else "ms HRV",
                when {
                    dHrv != null && dHrv >= 3 -> t("HRV über deinem Schnitt – dein Körper steckt das Training gut weg.", "HRV above your average – your body is handling the training well.")
                    dHrv != null && dHrv <= -5 -> t("HRV unter deinem Schnitt – gönn dir etwas mehr Ruhe.", "HRV below your average – allow yourself a bit more rest.")
                    else -> t("Durchschnitt aus $n Nächten", "Average of $n nights")
                },
                listOfNotNull(avg("score")?.let { t("Schlaf-Score", "Sleep score") to "${Math.round(it)} %" }, hrv?.let { "HRV" to "${Math.round(it)} ms" },
                    rhr?.let { r -> t("Ruhepuls", "Resting HR") to "${Math.round(r)}" + (rec?.rhrBase?.let { b -> Math.round(r - b).toInt().let { d -> " (" + (if (d > 0) "+" else if (d < 0) "−" else "±") + kotlin.math.abs(d) + ")" } } ?: "") }),
                0xFF9D92FF, key = "sleep",
                delta = dHrv?.let { t("HRV ${if (it >= 0) "+" else "−"}${kotlin.math.abs(it)} ms zum 60-Tage-Schnitt", "HRV ${if (it >= 0) "+" else "−"}${kotlin.math.abs(it)} ms vs 60-day avg") },
                deltaGood = dHrv?.let { it >= -2 },
                chart = rec?.takeIf { r -> r.hrv.count { it != null } >= 3 }?.let { RecapChart.Line(it.hrv, WeekStory.dayNames, it.hrvBase) })
        }

        pmc?.d("ctl")?.let { ctl ->
            val ramp = pmc.d("ramp_rate")
            pages += RecapPage("Fitness", Math.round(ctl).toString(), Detail.fitnessUnit, when {
                ramp == null -> t("Deine aktuelle Fitness.", "Your current fitness.")
                ramp > 0.3 -> t("Steigend (+${f1(ramp)} pro Woche) – du wirst fitter.", "Rising (+${f1(ramp)} per week) – you're getting fitter.")
                ramp < -0.3 -> t("Leicht fallend (${f1(ramp)} pro Woche) – Erholung zahlt sich aus.", "Slightly falling (${f1(ramp)} per week) – recovery pays off.")
                else -> t("Stabil – gute Basis für die nächste Woche.", "Stable – a good base for next week.")
            }, listOfNotNull(pmc.d("tsb")?.let { "Form" to (if (it > 0) "+" else "") + Math.round(it) }), 0xFF3FC1E8, key = "fitness",
                delta = ramp?.let { t("${if (it >= 0) "+" else "−"}${f1(kotlin.math.abs(it))} zur Vorwoche", "${if (it >= 0) "+" else "−"}${f1(kotlin.math.abs(it))} vs last week") }, deltaGood = ramp?.let { it >= -0.3 },
                chart = rec?.ctl?.takeIf { c -> c.count { it != null } >= 3 }?.let { RecapChart.Line(it, WeekStory.dayNames, color = 0xFF3FC1E8) })
        }
        if (!monthMode) {
            WeekStory.badgesPage(WeekStory.badges(summary, ctx, sessions, start))?.let { pages += it }
            WeekStory.outlookPage(next, raceName, raceDate, start.plusWeeks(1), today)?.let { pages += it }
        }
        return pages
    }

    private fun weekday(d: LocalDate) = (if (I18n.en) listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        else listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag"))[d.dayOfWeek.value - 1]
}

/** Alles, was die Teilen-Karten der Woche brauchen. */
data class WeekShare(
    val range: String,
    val weekNo: Int,
    val hours: Double,
    val sessions: Int,
    /** Mo..So: Minuten je Sportart. */
    val days: List<Pair<String, Map<String, Double>>>,
    /** Sportart → Stunden, absteigend. */
    val sports: List<Pair<String, Double>>,
    val planDone: Int?, val planTotal: Int?, val planPct: Int?,
    val highlightLabel: String?, val highlightKm: Double?, val highlightSport: String?,
    val sleepAvgMin: Double?,
    val ctl: Double?, val ramp: Double?,
    val raceName: String?, val daysToRace: Long?,
    /** Auszeichnungen (ohne Emoji), z. B. „Meiste Stunden seit 8 Wochen“. */
    val badges: List<String> = emptyList(),
    /** Vergleich zur Vorwoche, z. B. „+2:10 h zur Vorwoche“. */
    val delta: String? = null,
) {
    val motto: String get() = when {
        hours >= 10 -> t("VOLLGAS-\nWOCHE.", "FULL-GAS\nWEEK.")
        (planPct ?: 0) >= 90 && (planTotal ?: 0) >= 4 -> t("PLAN\nDURCHGEZOGEN.", "PLAN\nNAILED.")
        highlightSport == "ride" && (highlightKm ?: 0.0) >= 50 -> t("KILOMETER\nSAMMELN.", "COLLECTING\nKILOMETRES.")
        highlightSport == "run" && (highlightKm ?: 0.0) >= 15 -> t("LANGER\nATEM.", "IN IT FOR\nTHE LONG RUN.")
        (sleepAvgMin ?: 0.0) >= 450 -> t("GUT\nERHOLT.", "WELL\nRECOVERED.")
        hours < 3 -> t("KRAFT\nTANKEN.", "RECHARGE\nTIME.")
        else -> t("WEITER\nGEHT'S.", "ON WE\nGO.")
    }
}

object WeekShareBuilder {
    private val dayNames get() = if (I18n.en) listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") else listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    fun sportKey(s: String?) = when (s?.lowercase()) {
        "ride", "cycling", "bike", "virtualride" -> "ride"
        "run", "running" -> "run"
        "swim", "swimming" -> "swim"
        "strength", "weighttraining" -> "strength"
        else -> "other"
    }

    private fun minutes(d: String?): Double? {
        val p = d?.split(":")?.mapNotNull { it.toIntOrNull() } ?: return null
        return when (p.size) { 3 -> p[0] * 60 + p[1] + p[2] / 60.0; 2 -> p[0] + p[1] / 60.0; else -> null }
    }

    fun build(
        summary: JSONObject?, sessions: JSONObject?, sleep: JSONObject?, pmc: JSONObject?, start: LocalDate,
        raceName: String? = null, raceDate: LocalDate? = null, ctx: JSONObject? = null,
    ): WeekShare? {
        val t = summary?.optJSONObject("range_totals") ?: return null
        val end = start.plusDays(6)
        val arr = sessions?.optJSONArray("sessions")
        val list = arr.objects()
        val days = (0..6).map { i ->
            val d = start.plusDays(i.toLong()).toString()
            dayNames[i] to list.filter { it.optString("date") == d }
                .groupBy { sportKey(it.optString("sport")) }
                .mapValues { (_, v) -> v.sumOf { minutes(it.optString("duration")) ?: 0.0 } }
        }
        val by = t.optJSONObject("by_sport")
        val sports = by?.keys()?.asSequence()?.map { sportKey(it) to (by.optDouble(it).takeIf { v -> !v.isNaN() } ?: 0.0) }
            ?.groupBy({ it.first }, { it.second })?.map { (k, v) -> k to v.sum() }?.sortedByDescending { it.second }.orEmpty()
        val plan = summary.optJSONObject("plan_adherence")?.takeIf { it.optInt("planned_graded") > 0 }
        val best = summary.optJSONObject("daily_records")?.optJSONObject("by_sport")
        val hl = listOf("ride", "run", "swim").mapNotNull { k ->
            val b = best?.optJSONObject(k)?.optJSONObject("best_day") ?: return@mapNotNull null
            val km = Units.km(b.optString("distance_display")) ?: return@mapNotNull null
            Triple(k, km, if (k == "ride") km / 4 else if (k == "swim") km * 4 else km)
        }.maxByOrNull { it.third }
        val labels = mapOf("ride" to "Längste Radfahrt", "run" to "Längster Lauf", "swim" to "Längstes Schwimmen")
        val nights = sleep?.optJSONArray("nights")?.let { a -> a.objects() }.orEmpty()
            .filter { n -> runCatching { LocalDate.parse(n.optString("date")) }.getOrNull()?.let { !it.isBefore(start) && !it.isAfter(end) } == true }
        val sleepAvg = nights.mapNotNull { it.optDouble("asleep_min").takeIf { v -> !v.isNaN() } }.takeIf { it.isNotEmpty() }?.average()
        val today = LocalDate.now()
        return WeekShare(
            range = "${start.dayOfMonth}.${start.monthValue}.–${end.dayOfMonth}.${end.monthValue}.",
            weekNo = start.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR),
            hours = t.optDouble("hours").takeIf { !it.isNaN() } ?: 0.0,
            sessions = t.optInt("sessions"),
            days = days, sports = sports,
            planDone = plan?.optInt("completed"), planTotal = plan?.optInt("planned_graded"), planPct = plan?.optInt("completion_pct"),
            highlightLabel = hl?.let { labels[it.first] }, highlightKm = hl?.second, highlightSport = hl?.first,
            sleepAvgMin = sleepAvg,
            ctl = pmc?.optDouble("ctl")?.takeIf { !it.isNaN() }, ramp = pmc?.optDouble("ramp_rate")?.takeIf { !it.isNaN() },
            raceName = raceName, daysToRace = raceDate?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }?.takeIf { it >= 0 },
            badges = WeekStory.badges(summary, ctx, sessions, start),
            delta = WeekStory.deltaText(ctx, start, t.optDouble("hours").takeIf { !it.isNaN() } ?: 0.0),
        )
    }
}
