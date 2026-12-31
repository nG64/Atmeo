package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Jahresrückblick als Story – gleiche Karten wie der Wochenrückblick, nur fürs ganze Jahr. */
object YearRecap {
    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
    private fun f1(d: Double) = String.format(I18n.locale, "%.1f", d)
    private fun int(d: Double) = String.format(I18n.locale, "%,d", Math.round(d))
    private fun km(s: String?) = Units.km(s)
    private fun date(s: String?) = runCatching { LocalDate.parse(s) }.getOrNull()
    private fun day(d: LocalDate) = if (I18n.en) "${d.dayOfMonth} ${months[d.monthValue - 1]}" else "${d.dayOfMonth}. ${months[d.monthValue - 1]}"
    private val months get() = if (I18n.en) listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        else listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")

    /** Welches Jahr gezeigt wird: im Januar das vergangene, sonst das laufende. */
    fun year(today: LocalDate) = if (today.monthValue == 1) today.year - 1 else today.year

    /** Ab Mitte November bis Ende Januar wird der Rückblick angeboten. */
    fun visible(today: LocalDate) = (today.monthValue == 11 && today.dayOfMonth >= 15) || today.monthValue == 12 || today.monthValue == 1

    private val sportName get() = mapOf("Ride" to t("Rad", "Bike"), "Run" to t("Laufen", "Run"), "Swim" to t("Schwimmen", "Swim"),
        "Strength" to t("Kraft", "Strength"), "Walk" to t("Gehen", "Walk"), "Hike" to t("Wandern", "Hike"), "Yoga" to "Yoga", "Row" to t("Rudern", "Row"))

    /** Alle Wochen des Jahres. Fehlen welche, lieber gar keine: Lücken sähen aus wie Wochen ohne Training. */
    private fun all(summary: JSONObject?, older: JSONObject?) = if (summary?.has("_volume_coverage") == true && older == null) emptyList() else weeks(summary, older)

    /**
     * Holt die Wochen von [from] bis [to] in Abschnitten zu acht Wochen. athletedata kürzt lange Antworten auf die neuesten Wochen,
     * und wie viele das sind, schwankt: Dann wird der Rest davor nachgefragt, bis alles da ist. null, wenn etwas fehlt.
     */
    suspend fun collect(from: LocalDate, to: LocalDate, load: suspend (LocalDate, LocalDate) -> JSONObject): JSONObject? = coroutineScope {
        val gate = Semaphore(3); val parts = mutableListOf<Pair<LocalDate, LocalDate>>(); var a = from
        while (a <= to) { val b = minOf(to, a.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(8).minusDays(1)); parts += a to b; a = b.plusDays(1) }
        suspend fun ask(x: LocalDate, y: LocalDate): JSONObject? { repeat(2) { try { return gate.withPermit { load(x, y) } } catch (e: CancellationException) { throw e } catch (_: Exception) {} }; return null }
        suspend fun part(x: LocalDate, y: LocalDate): List<JSONObject>? { val out = mutableListOf<JSONObject>(); var end = y
            while (end >= x) { val r = ask(x, end) ?: return null; val rows = weeks(r); out += rows
                if (!r.has("_volume_coverage")) break
                val first = rows.firstOrNull()?.let { date(it.optString("week")) }?.takeIf { it <= end } ?: return null; end = first.minusDays(1) }
            return out }
        val got = parts.map { (x, y) -> async { part(x, y) } }.awaitAll()
        if (got.any { it == null }) null else weeksJson(got.flatMap { it!! })
    }

    /** Wochen aus beiden Abfragen (das Jahr passt nicht in eine Antwort), ohne Doppelte. */
    fun weeks(vararg summaries: JSONObject?): List<JSONObject> = summaries.flatMap { s ->
        s?.optJSONArray("weekly_volume")?.let { a -> a.objects() }.orEmpty()
    }.distinctBy { it.optString("week") }.sortedBy { it.optString("week") }

    /** Treppe fürs Jahr: die stärkste Woche oben, darunter wie viele Wochen über 75 / 50 / 25 % davon lagen. */
    fun yearStairs(hours: List<Double>): RecapStairs? {
        val best = hours.maxOrNull()?.takeIf { it > 0 && hours.size >= 6 } ?: return null
        fun n(f: Double) = hours.count { it >= best * f }
        val wk = t("Wo.", "wks")
        return RecapStairs(
            listOf("${Share.hm(best * 60)} h", "${n(0.75)} $wk", "${n(0.5)} $wk", "${n(0.25)} $wk"), 0,
            t("Stärkste Woche: ${Share.hm(best * 60)} h", "Biggest week: ${Share.hm(best * 60)} h"),
            t("Stufen: Wochen mit mehr als ¾, ½ und ¼ davon", "Steps: weeks above ¾, ½ and ¼ of it"),
        )
    }

    fun pages(
        summary: JSONObject?, older: JSONObject?, year: Int,
        curves: JSONObject? = null, swim: SwimBests.Summary? = null,
        raceName: String? = null, raceDate: LocalDate? = null, today: LocalDate = LocalDate.now(),
    ): List<RecapPage> {
        val t = summary?.optJSONObject("range_totals") ?: return emptyList()
        val pages = mutableListOf<RecapPage>()
        val hours = t.d("hours") ?: 0.0
        pages += RecapPage(t("Dein Jahr $year", "Your $year"), int(hours), "h",
            t("${t.optInt("sessions")} Einheiten · ${Share.hm((t.d("hours_per_week") ?: 0.0) * 60)} h pro Woche", "${t.optInt("sessions")} sessions · ${Share.hm((t.d("hours_per_week") ?: 0.0) * 60)} h per week"),
            listOfNotNull(t.d("load")?.let { t("Belastung", "Load") to int(it) }), 0xFFFFC53D, key = "year",
            hero = RecapHero(t("Dein Jahr", "Your year"), "$year", t("Trainingszeit", "Training time"),
                rank = t.d("hours_per_week")?.let { t("Ø ${Share.hm(it * 60)} h / Woche", "Avg ${Share.hm(it * 60)} h / week") },
                tiles = listOfNotNull(
                    t("Einheiten", "Sessions") to "${t.optInt("sessions")}",
                    listOf("Ride", "Run", "Swim").mapNotNull { km(t.optJSONObject("by_sport_distance_display")?.optString(it)) }.sum()
                        .takeIf { it > 0 }?.let { t("Kilometer", "Kilometres") to int(it) },
                    t.d("load")?.let { t("Belastung", "Load") to int(it) },
                ),
                stairs = yearStairs(all(summary, older).map { it.d("hours") ?: 0.0 }),
            ))

        // Kilometer pro Sportart, dazu „um die Erde“
        val dist = t.optJSONObject("by_sport_distance_display")
        val by = t.optJSONObject("by_sport")
        val main = listOf("Ride", "Run", "Swim")
        val kms = main.mapNotNull { s -> km(dist?.optString(s))?.let { s to it } }
        if (kms.isNotEmpty()) {
            val total = kms.sumOf { it.second }
            pages += RecapPage(t("Kilometer", "Kilometres"), int(total), "km",
                t("Das sind ${f1(total / 40075 * 100)} % einmal um die Erde.", "That's ${f1(total / 40075 * 100)} % of the way around the Earth."),
                kms.map { (s, k) -> (sportName[s] ?: s) to "${if (s == "Swim") Units.meters(k) else int(k) + " km"} · ${int(by.d(s) ?: 0.0)} h" } +
                    listOfNotNull(by.d("Strength")?.takeIf { it >= 1 }?.let { t("Kraft", "Strength") to "${int(it)} h" }),
                0xFF3D8BFF, key = "km")
        }

        // Längste Tage
        val rec = summary.optJSONObject("daily_records")?.optJSONObject("by_sport")
        var swimLabel: String? = null
        val longest = listOf("ride" to t("Rad", "Bike"), "run" to t("Laufen", "Run"), "swim" to t("Schwimmen", "Swim")).mapNotNull { (k, label) ->
            val b = rec?.optJSONObject(k)?.optJSONObject("best_day") ?: return@mapNotNull null
            val v = km(b.optString("distance_display")) ?: return@mapNotNull null
            Triple(label, v, date(b.optString("date"))) to k
        }.let { l -> l.map { it.first }.also { swimLabel = l.firstOrNull { it.second == "swim" }?.first?.first } }
        fun dist(label: String, v: Double) = if (label == swimLabel) Units.meters(v) else f1(v).removeSuffix(",0").removeSuffix(".0") + " km"
        longest.firstOrNull()?.let { top ->
            val (big, unit) = if (top.first == swimLabel) Units.bigUnit(top.second, "swim") else f1(top.second).removeSuffix(",0").removeSuffix(".0") to "km"
            pages += RecapPage(t("Längster Tag", "Longest day"), big, unit,
                t("${top.first}" + (top.third?.let { " am ${day(it)}" } ?: ""), top.first + (top.third?.let { " on ${day(it)}" } ?: "")),
                longest.drop(1).map { (l, v, d) -> l to (dist(l, v) + (d?.let { " · ${day(it)}" } ?: "")) },
                0xFFFFC53D, key = "longest")
        }

        // Beste Woche
        all(summary, older).maxByOrNull { it.d("hours") ?: 0.0 }?.let { w ->
            val start = date(w.optString("week"))
            val bs = w.optJSONObject("by_sport")
            pages += RecapPage(t("Stärkste Woche", "Biggest week"), Share.hm((w.d("hours") ?: 0.0) * 60), "h",
                start?.let { t("Woche ab ${day(it)} · ${w.optInt("sessions")} Einheiten", "Week of ${day(it)} · ${w.optInt("sessions")} sessions") } ?: "",
                bs?.keys()?.asSequence()?.map { it to (bs.d(it) ?: 0.0) }?.filter { it.second >= 0.1 }?.sortedByDescending { it.second }
                    ?.map { (s, h) -> (sportName[s] ?: s) to "${Share.hm(h * 60)} h" }?.toList().orEmpty(),
                0xFFFF8A3D, key = "bestweek")
        }

        // Fitness über das Jahr
        summary.optJSONObject("pmc")?.optJSONObject("window")?.let { win ->
            val a = win.optJSONObject("start").d("ctl"); val b = win.optJSONObject("end").d("ctl")
            if (a != null && b != null) {
                val high = summary.optJSONObject("pmc")?.optJSONObject("ctl_frame")?.optJSONObject("high")
                pages += RecapPage("Fitness", (if (b - a >= 0) "+" else "") + Math.round(b - a), Detail.fitnessUnit,
                    t("Von ${Math.round(a)} im Januar auf ${Math.round(b)} heute.", "From ${Math.round(a)} in January to ${Math.round(b)} today."),
                    listOfNotNull(high?.d("ctl")?.let { h -> t("Höchster Wert", "Peak") to (Math.round(h).toString() + (date(high.optString("date"))?.let { " · ${day(it)}" } ?: "")) }),
                    0xFF3FC1E8, key = "fitness")
            }
        }

        // Bestwerte aus Rad-, Lauf- und Schwimmkurven
        fun point(o: JSONObject?, sec: Int) = o?.optJSONArray("points")?.let { a -> a.objects() }
            ?.firstOrNull { it.optInt("durationSec") == sec }?.d("bestValue")
        val p20 = point(curves?.optJSONObject("power365"), 1200)
        val p60 = point(curves?.optJSONObject("power365"), 3600)
        val run20 = point(curves?.optJSONObject("pace365"), 1200)
        val s400 = swim?.best365?.get(400)
        fun pace(sec: Double, unit: String) = "${sec.toInt() / 60}:${"%02d".format(Math.round(sec % 60).toInt().coerceAtMost(59))} $unit"
        val bestLines = listOfNotNull(
            p60?.let { t("Rad 1 h", "Bike 1 h") to "${Math.round(it)} W" },
            run20?.let { t("Laufen 20 min", "Run 20 min") to pace(it, "/km") },
            s400?.let { t("Schwimmen 400 m", "Swim 400 m") to pace(it.sec, "").trim() },
        )
        if (p20 != null || bestLines.isNotEmpty()) {
            pages += RecapPage(t("Bestwerte", "Bests"), p20?.let { Math.round(it).toString() } ?: "★", if (p20 != null) "W" else "",
                if (p20 != null) t("Deine beste 20-Minuten-Leistung auf dem Rad.", "Your best 20-minute power on the bike.") else t("Deine besten Werte des Jahres.", "Your best values of the year."),
                bestLines, 0xFFFF5C8A, key = "bests")
        }

        // Erholung
        summary.optJSONObject("wellness")?.let { w ->
            w.d("sleep_avg_hours")?.let { sl ->
                val m = Math.round(sl * 60).toInt()
                pages += RecapPage(t("Erholung", "Recovery"), "${m / 60}:${"%02d".format(m % 60)}", t("h pro Nacht", "h per night"),
                    t("Im Schnitt über ${w.optInt("days_tracked")} Tage.", "Average over ${w.optInt("days_tracked")} days."),
                    listOfNotNull(w.d("hrv_avg")?.let { "HRV" to "${Math.round(it)} ms" }, w.d("rhr_avg")?.let { t("Ruhepuls", "Resting HR") to "${Math.round(it)}" }),
                    0xFF9D92FF, key = "sleep")
            }
        }

        // Plan
        summary.optJSONObject("plan_adherence")?.takeIf { it.optInt("planned_graded") >= 5 }?.let { a ->
            val k = a.optJSONObject("key_sessions")
            pages += RecapPage("Plan", "${a.optInt("completion_pct")}", "%",
                t("${a.optInt("completed")} von ${a.optInt("planned_graded")} geplanten Einheiten erledigt.", "${a.optInt("completed")} of ${a.optInt("planned_graded")} planned sessions done."),
                listOfNotNull(k?.let { t("Schlüsseleinheiten", "Key sessions") to "${it.optInt("completed")} / ${it.optInt("completed") + it.optInt("missed")}" }),
                0xFF1ED67A, key = "plan")
        }

        // Ausblick aufs Zielrennen
        if (raceName != null && raceDate != null && raceDate.isAfter(today)) {
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, raceDate)
            pages += RecapPage(t("Ausblick ${raceDate.year}", "Looking ahead to ${raceDate.year}"), "$days", t("Tage", "days"),
                t("bis $raceName. Auf geht's!", "to $raceName. Let's go!"), color = 0xFFFFC53D, key = "ahead")
        }
        return pages
    }

    /** Kennzahlen für die drei Jahres-Teilen-Karten (Dashboard, Poster, Kompakt). */
    fun share(summary: JSONObject?, older: JSONObject?, year: Int, curves: JSONObject? = null): YearShare? {
        val tot = summary?.optJSONObject("range_totals") ?: return null
        val by = tot.optJSONObject("by_sport")
        val dist = tot.optJSONObject("by_sport_distance_display")
        val sports = by?.keys()?.asSequence()?.map { WeekShareBuilder.sportKey(it) to (by.d(it) ?: 0.0) }?.toList().orEmpty()
            .groupBy({ it.first }, { it.second }).map { (k, v) -> k to v.sum() }.filter { it.second >= 0.5 }
            // Schwimmen, Rad und Laufen zuerst, dann der Rest
            .sortedWith(compareBy<Pair<String, Double>> { if (it.first in setOf("ride", "run", "swim")) 0 else 1 }.thenByDescending { it.second })
        val km = listOf("Ride", "Run", "Swim").mapNotNull { s -> km(dist?.optString(s))?.let { WeekShareBuilder.sportKey(s) to it } }
        // Monate: Wochenstunden dem Monat des Wochenbeginns zuordnen
        val months = List(12) { mutableMapOf<String, Double>() }
        all(summary, older).forEach { w ->
            val d = date(w.optString("week")) ?: return@forEach
            if (d.year != year) return@forEach
            val bs = w.optJSONObject("by_sport") ?: return@forEach
            bs.keys().forEach { k -> val key = WeekShareBuilder.sportKey(k); months[d.monthValue - 1][key] = (months[d.monthValue - 1][key] ?: 0.0) + (bs.d(k) ?: 0.0) }
        }
        val rec = summary.optJSONObject("daily_records")?.optJSONObject("by_sport")
        val longest = listOf("ride", "run", "swim").mapNotNull { k ->
            val b = rec?.optJSONObject(k)?.optJSONObject("best_day") ?: return@mapNotNull null
            km(b.optString("distance_display"))?.let { k to it }
        }.firstOrNull()
        val best = all(summary, older).maxByOrNull { it.d("hours") ?: 0.0 }?.d("hours")
        val win = summary.optJSONObject("pmc")?.optJSONObject("window")
        val p20 = curves?.optJSONObject("power365")?.optJSONArray("points")?.let { a -> a.objects() }
            ?.firstOrNull { it.optInt("durationSec") == 1200 }?.d("bestValue")
        val w = summary.optJSONObject("wellness")
        return YearShare(year, tot.d("hours") ?: 0.0, tot.optInt("sessions"), tot.d("hours_per_week"), sports, km, months,
            longest?.first, longest?.second, best, win?.optJSONObject("start").d("ctl"), win?.optJSONObject("end").d("ctl"), p20,
            w.d("sleep_avg_hours")?.times(60), w.d("hrv_avg"), byWeek(all(summary, older), year))
    }

    /** Stunden je Sportart für jede Woche des Jahres, ab der Woche mit dem 1. Januar; Wochen ohne Training bleiben leer. */
    internal fun byWeek(weeks: List<JSONObject>, year: Int): List<Map<String, Double>> {
        val first = LocalDate.of(year, 1, 1).with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)); val out = List(53) { mutableMapOf<String, Double>() }; var last = -1
        weeks.forEach { w -> val i = date(w.optString("week"))?.let { (java.time.temporal.ChronoUnit.DAYS.between(first, it) / 7).toInt() }?.takeIf { it in 0..52 } ?: return@forEach
            val by = w.optJSONObject("by_sport"); by?.keys()?.forEach { k -> val h = by.d(k) ?: 0.0; if (h > 0) out[i].merge(WeekShareBuilder.sportKey(k), h, Double::plus) }
            if (out[i].isEmpty()) w.d("hours")?.takeIf { it > 0 }?.let { out[i]["other"] = it }
            last = maxOf(last, i) }
        return if (last < 0) emptyList() else out.take(maxOf(52, last + 1))
    }

    /** Liste der Wochen für Tests/Cache. */
    fun weeksJson(list: List<JSONObject>) = JSONObject().put("weekly_volume", JSONArray(list))
}

/** Inhalt der Jahres-Teilen-Karten. */
data class YearShare(
    val year: Int, val hours: Double, val sessions: Int, val hoursPerWeek: Double?,
    /** Sportart → Stunden, absteigend. */
    val sports: List<Pair<String, Double>>,
    /** Sportart → km (Rad, Laufen, Schwimmen). */
    val km: List<Pair<String, Double>>,
    /** Jan..Dez: Stunden je Sportart. */
    val months: List<Map<String, Double>>,
    val longestSport: String?, val longestKm: Double?,
    val bestWeekHours: Double?,
    val ctlStart: Double?, val ctlEnd: Double?,
    val best20W: Double?,
    val sleepAvgMin: Double?, val hrvAvg: Double?,
    /** Stunden je Sportart, Woche für Woche. */ val weeks: List<Map<String, Double>> = emptyList(),
) {
    val totalKm get() = km.sumOf { it.second }
}
