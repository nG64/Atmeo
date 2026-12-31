package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Trainingsphasen, rückwärts vom Renntag berechnet. */
enum class Phase(val titleDe: String, val color: Long, val titleEn: String) {
    BASE("Grundlage", 0xFF3D8BFF, "Base"),
    BUILD("Aufbau", 0xFF1ED67A, "Build"),
    PEAK("Spitze", 0xFFFFC53D, "Peak"),
    TAPER("Tapering", 0xFFFF8A3D, "Taper"),
    RACE("Rennwoche", 0xFF8B929C, "Race week");

    val title: String get() = t(titleDe, titleEn)
}

data class PhaseRange(val phase: Phase, val start: LocalDate, val end: LocalDate)

data class DayPoint(
    val date: LocalDate,
    val ctl: Double?,
    val load: Double?,
    /** Gewicht nur von einer echten Waage (nicht der selbst eingetippte WHOOP-Profilwert). */
    val weight: Double? = null,
    val restingHr: Double? = null,
    val hrv: Double? = null,
    val sleepMin: Double? = null,
)

/** Ein Rennen aus den Zielen (Priorität A = Hauptrennen, B/C = Vorbereitung). */
data class Race(val name: String, val date: LocalDate, val priority: String, val notes: String?, val targetCtl: Double? = null)

data class Season(
    val raceName: String,
    val raceType: String?,
    val raceDate: LocalDate,
    val targetCtl: Double,
    val seasonStart: LocalDate,
    val startCtl: Double,
    val history: List<DayPoint>,
    /** Geplante Belastung pro Woche (Montag → Summe). */
    val plannedWeekly: Map<LocalDate, Double>,
    /** Weitere Rennen vor dem Zielrennen (B/C-Rennen, z. B. Vorbereitungswettkämpfe). */
    val otherRaces: List<Race> = emptyList(),
    /** Zielzeit-Spanne in Stunden, z. B. 12–14. */
    val goalHours: Pair<Double, Double>? = null,
    /** Rennen der letzten 30 Tage (für Rennbericht und Erholung). */
    val recentRaces: List<Race> = emptyList(),
    /** Alle kommenden Rennen (auch nach dem Zielrennen), nach Datum. */
    val upcomingRaces: List<Race> = emptyList(),
    /** Geplante Belastung pro Tag, für die Vorschau der Form. */
    val plannedDaily: Map<LocalDate, Double> = emptyMap(),
) {
    val phases: List<PhaseRange> get() = Season.phases(raceDate, seasonStart)
    val peakEnd: LocalDate get() = raceDate.minusDays(14)

    fun phaseAt(d: LocalDate): PhaseRange? = phases.firstOrNull { !d.isBefore(it.start) && !d.isAfter(it.end) }

    /** Soll-Fitness an einem Tag: linear vom Saisonstart bis zum Ziel am Ende der Spitze, danach Tapering. */
    fun targetAt(d: LocalDate): Double {
        if (!d.isAfter(seasonStart)) return startCtl
        if (!d.isAfter(peakEnd)) {
            val total = ChronoUnit.DAYS.between(seasonStart, peakEnd).toDouble().coerceAtLeast(1.0)
            val f = ChronoUnit.DAYS.between(seasonStart, d) / total
            return startCtl + (targetCtl - startCtl) * f
        }
        // Tapering: in 14 Tagen auf etwa 88 % des Ziels
        val f = (ChronoUnit.DAYS.between(peakEnd, d) / 14.0).coerceIn(0.0, 1.0)
        return targetCtl * (1 - 0.12 * f)
    }

    val currentCtl: Double? get() = history.lastOrNull { it.ctl != null }?.ctl

    /** Nötiger CTL-Anstieg pro Woche ab heute, um das Ziel zur Spitze zu erreichen. */
    fun requiredRampPerWeek(today: LocalDate): Double? {
        val cur = currentCtl ?: return null
        val weeks = ChronoUnit.DAYS.between(today, peakEnd) / 7.0
        return if (weeks <= 0) null else (targetCtl - cur) / weeks
    }

    /** Tatsächliche Belastung pro Woche (Montag → Summe) aus der Historie. */
    fun actualWeekly(): Map<LocalDate, Double> =
        history.filter { it.load != null }.groupBy { monday(it.date) }.mapValues { (_, v) -> v.sumOf { it.load!! } }

    companion object {
        fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        fun phases(race: LocalDate, seasonStart: LocalDate): List<PhaseRange> {
            val raceWeek = race.minusDays(6)
            val taper = race.minusDays(13)
            val peak = race.minusDays(27)
            val build = race.minusDays(83)
            return listOf(
                PhaseRange(Phase.BASE, minOf(seasonStart, build.minusDays(1)), build.minusDays(1)),
                PhaseRange(Phase.BUILD, build, peak.minusDays(1)),
                PhaseRange(Phase.PEAK, peak, taper.minusDays(1)),
                PhaseRange(Phase.TAPER, taper, raceWeek.minusDays(1)),
                PhaseRange(Phase.RACE, raceWeek, race),
            )
        }

        data class Goal(val name: String?, val type: String?, val date: LocalDate?, val targetCtl: Double?, val others: List<Race> = emptyList(),
                        val goalHours: Pair<Double, Double>? = null)

        /** "Zielzeit gesamt 12-14h" → 12.0 to 14.0 */
        fun goalHours(text: String?): Pair<Double, Double>? =
            Regex("""Zielzeit[^0-9]{0,20}(\d{1,2})\s*[–-]\s*(\d{1,2})\s*(h|Std)""").find(text ?: "")?.let { m ->
                m.groupValues[1].toDouble() to m.groupValues[2].toDouble()
            }

        /**
         * Liest Zielrennen und Ziel-CTL: bevorzugt aus den strukturierten Zielen von athletedata ("goals"),
         * sonst aus dem Gedächtnis des Coaches (Freitext).
         */
        fun parseGoal(context: JSONObject?): Goal {
            val files = context?.optJSONObject("memory")?.optJSONArray("files") ?: JSONArray()
            val text = files.objects()
                .firstOrNull { it.optString("slug") == "goals" }?.optString("content").orEmpty()
            val race = Regex("""A-race:\s*([^(\n]+?)\s*\(([^)]*)\)\s*-\s*(\d{4}-\d{2}-\d{2})""").find(text)
                ?: Regex("""A-race:\s*([^\n]+?)\s*-\s*(\d{4}-\d{2}-\d{2})""").find(text)
            val ctl = Regex("""Ziel-CTL\s*(\d+(?:[.,]\d+)?)""").find(text)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
            val gh = goalHours(text)
            val memo0 = if (race == null) Goal(null, null, null, ctl) else {
                val g = race.groupValues
                if (g.size == 4) Goal(g[1].trim(), g[2].trim(), runCatching { LocalDate.parse(g[3]) }.getOrNull(), ctl)
                else Goal(g[1].trim(), null, runCatching { LocalDate.parse(g[2]) }.getOrNull(), ctl)
            }
            val memo = memo0.copy(goalHours = gh)
            // Strukturierte Ziele (Rennen mit Priorität A/B/C)
            val arr = context?.optJSONArray("goals") ?: return memo
            val races = arr.objects()
                .filter { it.optString("goal_type") == "race" }
                .mapNotNull { o ->
                    val d = runCatching { LocalDate.parse(o.optString("race_date")) }.getOrNull() ?: return@mapNotNull null
                    Race(o.optString("race_name"), d, o.optString("priority").ifBlank { "B" },
                        o.optString("notes").takeIf { it.isNotBlank() && it != "null" },
                        o.optDouble("target_ctl").takeIf { !it.isNaN() && !o.isNull("target_ctl") })
                }
            val a = races.filter { it.priority == "A" }.minByOrNull { it.date } ?: return memo.copy(others = races)
            return Goal(
                name = a.name,
                type = memo.type?.takeIf { memo.name == null || a.name.contains(memo.name, true) || memo.name.contains(a.name, true) },
                date = a.date,
                targetCtl = a.targetCtl ?: memo.targetCtl,
                others = races.filter { it != a },
                goalHours = goalHours(a.notes) ?: gh,
            )
        }

        /** Durchschnitt, auf ein Millionstel gerundet: Sonst entscheidet die Reihenfolge beim Addieren, ob aus x,5 auf- oder abgerundet wird. */
        fun mean(l: List<Double>) = Math.round(l.average() * 1e6) / 1e6

        fun dayPoints(rows: List<JSONObject>): List<DayPoint> = rows.mapNotNull { r ->
            val d = runCatching { LocalDate.parse(r.optString("date")) }.getOrNull() ?: return@mapNotNull null
            fun n(k: String) = r.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
            val w = n("weight")?.takeIf { r.optString("weightSource") != "whoop_profile" }
            // Unmögliche Werte weglassen: Sie würden Achsen und Summen sprengen
            DayPoint(d, n("ctl")?.takeIf { it in 0.0..400.0 }, n("dailyLoad")?.takeIf { it in 0.0..5000.0 }, w?.takeIf { it in 20.0..400.0 }, n("restingHr"), n("hrv"), n("sleepDurationMin")?.takeIf { it in 30.0..1200.0 })
        }.distinctBy { it.date }.sortedBy { it.date }

        fun plannedWeekly(plan: JSONObject?): Map<LocalDate, Double> = plannedDaily(plan).entries.groupBy({ monday(it.key) }, { it.value }).mapValues { it.value.sum() }

        fun plannedDaily(plan: JSONObject?): Map<LocalDate, Double> {
            val arr = plan?.optJSONArray("sessions") ?: return emptyMap()
            return arr.objects()
                .filter { it.optString("sport") != "Rest" && it.has("targetLoad") && !it.isNull("targetLoad") }
                .mapNotNull { s -> runCatching { LocalDate.parse(s.optString("date")) }.getOrNull()?.let { it to s.optDouble("targetLoad") } }
                .filter { it.second in 0.0..5000.0 }
                .groupBy { it.first }.mapValues { (_, v) -> v.sumOf { it.second } }
        }
    }
}
