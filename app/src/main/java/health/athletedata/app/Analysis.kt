package health.athletedata.app

import health.athletedata.app.ui.fmt
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Auswertungen aus athletedata, die die App selbst einordnet:
 * Intensitätsverteilung (80/20), Belastungsbalance, Effizienz-Trend, Ziel-Check und offizielle Rennergebnisse.
 */
object Analysis {
    enum class Tone { GOOD, OK, WARN }
    data class Verdict(val tone: Tone, val text: String)

    private fun JSONObject.d(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun date(s: String?) = s?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    // ---------- Intensitätsverteilung ----------

    data class IntensityWeek(val start: LocalDate, val easy: Int, val moderate: Int, val hard: Int, val hours: Double)
    data class Intensity(
        val easy: Int?, val moderate: Int?, val hard: Int?,
        val weeks: List<IntensityWeek>,
        /** Einheiten mit Pulszonen / alle Ausdauereinheiten im Zeitraum. */
        val measured: Int, val total: Int,
        val verdict: Verdict?,
    ) {
        val lowCoverage get() = total > 0 && measured * 2 < total
    }

    fun verdict(easy: Int, moderate: Int, hard: Int): Verdict = when {
        moderate >= 25 -> Verdict(Tone.WARN, t(
            "Viel Zeit im mittleren Bereich ($moderate %). Lockeres lockerer und Hartes härter fahren bzw. laufen.",
            "A lot of time in the middle zone ($moderate %). Keep easy sessions easier and hard ones harder."))
        easy < 75 -> Verdict(Tone.WARN, t(
            "Nur $easy % locker – üblich sind rund 80 %. Ein paar ruhige Einheiten mehr helfen.",
            "Only $easy % easy – around 80 % is typical. A few more easy sessions help."))
        hard < 5 -> Verdict(Tone.OK, t(
            "Fast alles locker – gut für die Grundlage. Für mehr Tempo fehlen harte Reize.",
            "Almost everything easy – good for the base. For more speed, hard sessions are missing."))
        else -> Verdict(Tone.GOOD, t(
            "Gut verteilt: überwiegend locker, dazu gezielt harte Einheiten.",
            "Well balanced: mostly easy, plus targeted hard sessions."))
    }

    fun intensity(o: JSONObject?): Intensity? {
        o ?: return null
        val weeks = o.optJSONArray("weekly")?.objects()?.mapNotNull { w ->
            val d = date(w.optString("week_start")) ?: return@mapNotNull null
            IntensityWeek(d, w.optInt("easy_pct"), w.optInt("moderate_pct"), w.optInt("hard_pct"), w.d("hours") ?: 0.0)
        }.orEmpty()
        val overall = o.optJSONObject("overall")
        val measured = overall?.optInt("eligible_sessions", -1)?.takeIf { it >= 0 }
            ?: o.optJSONArray("weekly")?.objects()?.sumOf { it.optInt("eligible_sessions") } ?: 0
        val missing = o.optJSONObject("excluded")?.optInt("endurance_sessions_without_zone_data") ?: 0
        if (overall == null && weeks.isEmpty()) return null
        val e = overall?.d("easy_pct")?.roundToInt(); val m = overall?.d("moderate_pct")?.roundToInt(); val h = overall?.d("hard_pct")?.roundToInt()
        val v = if (e != null && m != null && h != null) verdict(e, m, h) else null
        return Intensity(e, m, h, weeks, measured, measured + missing, v)
    }

    // ---------- Belastungsbalance ----------

    data class Balance(
        val acwr: Double?, val monotony: Double?, val ramp: Double?,
        /** Anteil der Belastung je Sportart (0–1), größter zuerst. */
        val split: List<Pair<String, Double>>,
        val daily: List<Pair<LocalDate, Double>>,
        val verdict: Verdict?,
    ) {
        val mixed get() = split.count { it.second >= 0.1 } >= 2
    }

    /** 0 = wenig, 1 = gut, 2 = hoch, 3 = sehr hoch. */
    fun acwrZone(a: Double) = when { a < 0.8 -> 0; a <= 1.3 -> 1; a <= 1.5 -> 2; else -> 3 }

    fun balance(o: JSONObject?): Balance? {
        val c = o?.optJSONObject("current") ?: return null
        val acwr = c.d("acwr"); val mono = c.d("monotony")
        val split = c.optJSONObject("sport_load_split")?.let { s -> s.keys().asSequence().mapNotNull { k -> s.d(k)?.let { k to it } }.toList() }
            .orEmpty().sortedByDescending { it.second }
        val daily = o.optJSONArray("daily_loads")?.objects()?.mapNotNull { r -> date(r.optString("date"))?.let { it to (r.d("load") ?: 0.0) } }.orEmpty()
        if (acwr == null && daily.isEmpty()) return null
        val v = acwr?.let { a ->
            val z = acwrZone(a)
            when {
                z == 3 -> Verdict(Tone.WARN, t("Die letzte Woche war deutlich mehr als du gewohnt bist. Ein paar ruhigere Tage einplanen.",
                    "Last week was well above what you're used to. Plan a few easier days."))
                z == 2 -> Verdict(Tone.WARN, t("Die Belastung steigt gerade schnell – im Blick behalten.", "Load is rising quickly – keep an eye on it."))
                mono != null && mono > 2 -> Verdict(Tone.WARN, t("Die Tage sind sehr gleichförmig. Mehr Wechsel zwischen leichten und harten Tagen hilft der Erholung.",
                    "Your days are very uniform. More variation between easy and hard days helps recovery."))
                z == 0 -> Verdict(Tone.OK, t("Weniger als sonst – gut zur Erholung, auf Dauer sinkt die Fitness.",
                    "Less than usual – good for recovery, but fitness drops if it lasts."))
                else -> Verdict(Tone.GOOD, t("Passt zu dem, was du gewohnt bist.", "In line with what you're used to."))
            }
        }
        return Balance(acwr, mono, c.d("ramp_rate"), split, daily, v)
    }

    fun sportName(k: String) = when (k.lowercase()) {
        "ride" -> t("Rad", "Bike"); "run" -> t("Laufen", "Run"); "swim" -> t("Schwimmen", "Swim")
        "strength" -> t("Kraft", "Strength"); "walk", "hike" -> t("Gehen", "Walk"); else -> t("Sonstiges", "Other")
    }

    // ---------- Effizienz-Trend ----------

    data class EfSport(
        val sport: String, val weeks: List<Pair<LocalDate, Double>>, val sessions: Int,
        val label: String, val changePct: Double?, val hrShift: Double?,
    ) {
        val unit get() = if (sport == "run") t("m/min pro Schlag", "m/min per beat") else t("Watt pro Schlag", "watts per beat")
    }

    fun efficiency(o: JSONObject?): List<EfSport> = o?.optJSONArray("sports")?.objects()?.mapNotNull { s ->
        val sport = s.optString("sport").takeIf { it == "ride" || it == "run" } ?: return@mapNotNull null
        val weeks = s.optJSONArray("weekly")?.objects()?.mapNotNull { w -> date(w.optString("week_start"))?.let { d -> w.d("ef_median")?.let { d to it } } }.orEmpty()
        if (weeks.size < 2) return@mapNotNull null
        val tr = s.optJSONObject("trend")
        EfSport(sport, weeks, s.optInt("sessions_used"), tr?.optString("label").orEmpty().ifEmpty { "insufficient_data" }, tr?.d("ef_change_pct"), tr?.d("hr_shift_bpm"))
    }.orEmpty()

    fun efVerdict(e: EfSport): Verdict {
        val pct = e.changePct?.let { (if (it > 0) "+" else "") + it.fmt(1) + " %" }.orEmpty()
        val base = when (e.label) {
            "improving" -> Verdict(Tone.GOOD, t("Mehr Leistung pro Herzschlag als vor einigen Wochen ($pct).", "More output per heartbeat than a few weeks ago ($pct)."))
            "declining" -> Verdict(Tone.WARN, t("Weniger Leistung pro Herzschlag als vor einigen Wochen ($pct).", "Less output per heartbeat than a few weeks ago ($pct)."))
            "stable" -> Verdict(Tone.OK, t("Etwa gleich wie vor einigen Wochen.", "About the same as a few weeks ago."))
            else -> Verdict(Tone.OK, t("Noch zu wenige ruhige Einheiten für einen Vergleich.", "Not enough steady sessions for a comparison yet."))
        }
        val hr = e.hrShift?.takeIf { abs(it) >= 4 && e.label != "insufficient_data" } ?: return base
        val n = abs(hr).roundToInt()
        val extra = if (hr < 0) t(" Zuletzt warst du im Schnitt $n Schläge ruhiger unterwegs – das drückt den Wert etwas, ohne dass die Form schlechter ist.",
            " Recently you trained $n beats easier on average – that lowers the value without meaning worse form.")
        else t(" Zuletzt warst du im Schnitt $n Schläge intensiver unterwegs – das hebt den Wert etwas.",
            " Recently you trained $n beats harder on average – that lifts the value somewhat.")
        return base.copy(text = base.text + extra, tone = if (hr < 0 && base.tone == Tone.WARN) Tone.OK else base.tone)
    }

    // ---------- Ziel-Check ----------

    enum class GoalMetric(val tool: String, val de: String, val en: String, val perfKey: String?, val km: Double?) {
        FTP("FTP", "FTP", "FTP", null, null),
        K5("5K time", "5 km", "5K", "5k", 5.0),
        K10("10K time", "10 km", "10K", "10k", 10.0),
        HALF("half marathon time", "Halbmarathon", "Half marathon", "half_marathon", 21.0975),
        MARA("marathon time", "Marathon", "Marathon", "marathon", 42.195);
        val label get() = t(de, en)
        val isTime get() = this != FTP
    }

    /** Watt ("250", "250W") oder Zeit ("22:30", "1:45:00", "24m03s"); null wenn unlesbar. */
    fun parseGoalValue(m: GoalMetric, s: String): Double? {
        val x = s.trim().lowercase().removePrefix("sub").removePrefix("unter").trim()
        if (!m.isTime) return Regex("^(\\d+(?:[.,]\\d+)?)\\s*w?$").find(x)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }
        TriEstimate.parseHms(x)?.let { return it }
        val p = x.removeSuffix("h").trim().split(":").map { it.toIntOrNull() ?: return null }
        return when (p.size) { 2 -> if (m == GoalMetric.HALF || m == GoalMetric.MARA) p[0] * 3600.0 + p[1] * 60 else p[0] * 60.0 + p[1]; 3 -> p[0] * 3600.0 + p[1] * 60 + p[2]; else -> null }
    }

    fun formatGoalValue(m: GoalMetric, v: Double): String = if (!m.isTime) "${v.roundToInt()} W" else {
        val s = v.roundToInt(); if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    /** Aktueller Wert aus den Leistungsschätzungen (get_performance_estimates). */
    fun currentFromPerf(m: GoalMetric, perf: JSONObject?): Double? = if (m == GoalMetric.FTP) TriEstimate.ftp(perf)
        else perf?.optJSONObject("running")?.optJSONObject("raceEquivalents")?.optString(m.perfKey!!)?.takeIf { it.isNotBlank() }?.let { TriEstimate.parseHms(it) }

    enum class Realism { DONE, REALISTIC, AMBITIOUS, UNLIKELY }
    data class GoalResult(
        val metric: GoalMetric, val current: Double, val target: Double, val weeks: Int,
        /** Nötige Verbesserung in % insgesamt und pro Woche. */
        val totalPct: Double, val perWeekPct: Double,
        val realism: Realism, val verdict: Verdict,
        val hoursPerWeek: Double?, val ctl: Double?, val trend: String?,
        val evidence: List<String>,
    )

    /** Richtwerte pro Woche (realistisch, ehrgeizig) für trainierte Freizeitsportler. */
    private fun bands(m: GoalMetric) = if (m == GoalMetric.FTP) 1.0 to 2.0 else 0.25 to 0.5

    fun goalCheck(m: GoalMetric, current: Double, target: Double, weeks: Int, o: JSONObject?): GoalResult {
        val w = weeks.coerceAtLeast(1)
        val total = if (m.isTime) (current - target) / current * 100 else (target - current) / current * 100
        val per = total / w
        val (ok, hard) = bands(m)
        val realism = when { total <= 0 -> Realism.DONE; per <= ok -> Realism.REALISTIC; per <= hard -> Realism.AMBITIOUS; else -> Realism.UNLIKELY }
        val need = t("${total.fmt(1)} % in $w Wochen (${per.fmt(2)} % pro Woche)", "${total.fmt(1)} % in $w weeks (${per.fmt(2)} % per week)")
        val ref = if (m == GoalMetric.FTP) t("üblich sind 1–2 % pro Woche in einem gezielten Block", "1–2 % per week is typical in a focused block")
            else t("üblich sind etwa 0,25–0,5 % pro Woche", "about 0.25–0.5 % per week is typical")
        val verdict = when (realism) {
            Realism.DONE -> Verdict(Tone.GOOD, t("Das hast du laut deinen Daten schon erreicht.", "According to your data you're already there."))
            Realism.REALISTIC -> Verdict(Tone.GOOD, t("Nötig: $need – $ref.", "Needed: $need – $ref."))
            Realism.AMBITIOUS -> Verdict(Tone.OK, t("Möglich, aber nur mit konsequentem Training. Nötig: $need – $ref.", "Possible, but only with consistent training. Needed: $need – $ref."))
            Realism.UNLIKELY -> Verdict(Tone.WARN, t("Nötig: $need – $ref. Mehr Zeit oder ein Zwischenziel einplanen.", "Needed: $need – $ref. Allow more time or set a stepping stone."))
        }
        val tr = o?.optJSONObject("training_trends_28d")?.optJSONObject("training")
        val hours = tr?.d("total_duration_minutes")?.let { it / 60 / 4 }
        val pmc = o?.optJSONObject("pmc_status")
        val chk = o?.optJSONObject("current_value_check")
        val ev = mutableListOf<String>()
        if (m == GoalMetric.FTP) chk?.optJSONObject("ride")?.let { r ->
            r.d("ftp_watts")?.let { ev += t("Gespeicherte FTP: ${it.roundToInt()} W", "Stored FTP: ${it.roundToInt()} W") }
            r.d("best_20min_power_watts")?.let { ev += t("Beste 20 min: ${it.roundToInt()} W (≈ FTP ${(it * 0.95).roundToInt()} W)", "Best 20 min: ${it.roundToInt()} W (≈ FTP ${(it * 0.95).roundToInt()} W)") }
        } else chk?.optJSONObject("run")?.let { r ->
            r.optJSONObject("our_race_estimates")?.optString(m.perfKey!!)?.takeIf { it.isNotBlank() }?.let { s ->
                TriEstimate.parseHms(s)?.let { ev += t("Schätzung aus deinen Läufen: ${formatGoalValue(m, it)}", "Estimate from your runs: ${formatGoalValue(m, it)}") }
            }
            r.optJSONObject("proven_no_slower_than")?.optString(m.perfKey)?.takeIf { it.isNotBlank() && it != "null" }?.let { s ->
                TriEstimate.parseHms(s)?.let { ev += t("Schon gelaufen: ${formatGoalValue(m, it)} oder schneller", "Already run: ${formatGoalValue(m, it)} or faster") }
            }
            if (r.optJSONArray("not_covered_in_stored_history")?.let { a -> (0 until a.length()).any { a.optString(it) == m.perfKey } } == true)
                ev += t("Diese Distanz ist in deinen Daten noch nicht gelaufen – der aktuelle Wert ist hochgerechnet.",
                    "No run over this distance in your data yet – the current value is extrapolated.")
        }
        return GoalResult(m, current, target, w, total, per, realism, verdict, hours, pmc?.d("ctl"), pmc?.optString("fitness_trend")?.takeIf { it.isNotBlank() }, ev)
    }

    // ---------- Offizielle Rennergebnisse ----------

    data class Split(val name: String, val time: String, val pos: Int?)
    data class RaceResult(
        val name: String, val provider: String?, val otherAthlete: Boolean,
        val finish: String?, val placement: List<Pair<String, String>>, val splits: List<Split>, val source: String?,
    )

    /** Nur diese Rennen haben eine Ergebnis-Datenbank dahinter. */
    fun resultsCovered(event: String): Boolean {
        val e = event.lowercase()
        return "ironman" in e || "70.3" in e || "hyrox" in e ||
            ("marathon" in e && listOf("berlin", "boston", "chicago", "london", "new york", "nyc").any { it in e })
    }

    /** Liest die Textantwort von race_results_lookup (ein Block je Teilnehmer). */
    fun results(text: String): List<RaceResult> {
        val out = mutableListOf<RaceResult>()
        var cur: RaceResult? = null
        var inSplits = false
        val head = Regex("^(\\S.*?) — (.+?)(?:\\s*\\[(.+)])?$")
        for (raw in text.lines()) {
            val line = raw.trimEnd()
            val h = head.find(line)
            if (h != null && !line.startsWith(" ")) {
                cur?.let { out += it }
                val prov = Regex("\\(([^)]+)\\)").find(h.groupValues[2])?.groupValues?.get(1) ?: h.groupValues[2].trim()
                cur = RaceResult(h.groupValues[1].trim(), prov, h.groupValues[3].contains("NOT", true), null, emptyList(), emptyList(), null)
                inSplits = false; continue
            }
            val c = cur ?: continue
            when {
                line.startsWith("Finish:") -> cur = c.copy(finish = line.substringAfter(":").trim()).also { inSplits = false }
                line.startsWith("Placement:") -> {
                    val pl = line.substringAfter(":").split(",").mapNotNull { p ->
                        val w = p.trim().split(" "); if (w.size >= 2) w.dropLast(1).joinToString(" ") to w.last() else null
                    }
                    cur = c.copy(placement = pl); inSplits = false
                }
                line.startsWith("Splits:") -> inSplits = true
                line.startsWith("Source:") -> { cur = c.copy(source = line.substringAfter(":").trim()); inSplits = false }
                inSplits && raw.startsWith(" ") -> Regex("^\\s+(.+?):\\s+(\\S+)(?:.*?\\(pos (\\d+)\\))?").find(raw)?.let { m ->
                    cur = c.copy(splits = c.splits + Split(m.groupValues[1], m.groupValues[2], m.groupValues[3].toIntOrNull()))
                }
            }
        }
        cur?.let { out += it }
        return out
    }

    fun placementLabel(k: String) = when (k.lowercase()) {
        "overall" -> t("Gesamt", "Overall"); "gender" -> t("Geschlecht", "Gender"); else -> k
    }

    fun splitLabel(k: String) = when (k.lowercase()) {
        "swim" -> t("Schwimmen", "Swim"); "bike" -> t("Rad", "Bike"); "run" -> t("Laufen", "Run"); else -> k
    }
}
