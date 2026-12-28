package health.athletedata.app

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.exp

/** Fitness und Form bis zum Renntag, wenn der Plan so umgesetzt wird. */
object FormCurve {
    class Point(val date: LocalDate, val fitness: Double, val fatigue: Double, /** false = Vorschau. */ val real: Boolean) { val form get() = fitness - fatigue }
    /** [planned] = letzter Tag mit geplanter Einheit; danach nimmt die Rechnung den Weg der Soll-Kurve an. */
    class Curve(val points: List<Point>, val race: Point, val planned: LocalDate?, val target: Double) {
        /** Zwischen +5 und +25 gilt man als frisch genug, ohne Form zu verlieren. */
        val verdict get() = when { race.form < 0 -> t("noch müde", "still tired"); race.form < 5 -> t("noch nicht ganz frisch", "not quite fresh yet"); race.form <= 25 -> t("frisch und bereit", "fresh and ready"); else -> t("sehr ausgeruht, Fitness geht schon zurück", "very rested, fitness already fading") }
    }

    /** Was wäre, wenn: ändert die geplanten Belastungen ab morgen. */
    enum class What { PLAN, SICK, MORE, LESS, HOLIDAY;
        val title get() = when (this) { PLAN -> t("Nach Plan", "As planned"); SICK -> t("1 Woche krank", "1 week ill"); MORE -> t("2 h mehr", "2 h more"); LESS -> t("2 h weniger", "2 h less"); HOLIDAY -> t("2 Wochen Urlaub", "2 weeks off") }
        /** Was genau gerechnet wird. */
        val note get() = when (this) { PLAN -> ""
            SICK -> t("Gerechnet: eine Woche ohne Training ab morgen, danach eine Woche mit halber Belastung.", "Assumes: one week without training from tomorrow, then one week at half load.")
            MORE -> t("Gerechnet: jede Woche zwei lockere Stunden zusätzlich, bis das Tapering beginnt.", "Assumes: two extra easy hours every week until the taper begins.")
            LESS -> t("Gerechnet: jede Woche zwei lockere Stunden weniger, bis das Tapering beginnt.", "Assumes: two easy hours less every week until the taper begins.")
            HOLIDAY -> t("Gerechnet: zwei Wochen ab morgen mit einem Drittel der Belastung.", "Assumes: two weeks from tomorrow at a third of the load.") }
        /** Belastung am [day]-ten Tag ab heute (1 = morgen); [taper] = im Tapering. */
        internal fun load(planned: Double, day: Long, taper: Boolean) = when (this) { PLAN -> planned
            SICK -> if (day <= 7) 0.0 else if (day <= 14) planned / 2 else planned
            MORE -> if (taper) planned else planned + EASY_HOUR * 2 / 7; LESS -> if (taper) planned else (planned - EASY_HOUR * 2 / 7).coerceAtLeast(0.0)
            HOLIDAY -> if (day <= 14) planned / 3 else planned }
    }
    /** Belastung einer lockeren Stunde. */
    private const val EASY_HOUR = 50.0

    private val kFit = 1 - exp(-1 / 42.0); private val kTired = 1 - exp(-1 / 7.0)
    /** Mehr als so viel Fitness pro Woche nimmt die Vorschau nicht an, auch wenn die Soll-Kurve weit weg ist. */
    private const val MAX_RAMP = 5.0

    /** Rennen und Weg dorthin mit Änderung [what]; gerechnet wird mit denselben Tagen wie im Plan, nicht mit einer neuen Aufholjagd. */
    fun whatIf(s: Season, today: LocalDate, what: What): Curve? {
        val plan = of(s, today) ?: return null; if (what == What.PLAN) return plan
        val real = plan.points.filter { it.real }; var fit = real.last().fitness; var tired = real.last().fatigue; var date = real.last().date; val pts = real.toMutableList()
        plan.points.filter { !it.real }.dropLast(1).forEach { p ->
            // Belastung des Tages aus der Plan-Kurve zurückrechnen
            val before = plan.points.last { it.date < p.date }; val load = ((p.fitness - before.fitness) / kFit + before.fitness).coerceAtLeast(0.0)
            val x = what.load(load, ChronoUnit.DAYS.between(today, p.date), p.date > s.peakEnd); fit += (x - fit) * kFit; tired += (x - tired) * kTired; date = p.date; pts += Point(date, fit, tired, false)
        }
        val race = Point(s.raceDate, fit, tired, false); return Curve(pts + race, race, plan.planned, plan.target)
    }
    /** Größter Anstieg der Fitness je Woche in der Vorschau. */
    fun ramp(c: Curve): Double { val p = c.points.filter { !it.real }; return (7 until p.size).maxOfOrNull { p[it].fitness - p[it - 7].fitness } ?: 0.0 }
    /** Ein Satz zum Unterschied am Renntag. */
    fun compare(plan: Curve, other: Curve): String { val d = Math.round(other.race.fitness - plan.race.fitness).toInt(); val r = ramp(other)
        return when {
            d == 0 -> t("Am Renntag macht das praktisch keinen Unterschied.", "It makes practically no difference on race day.")
            d < 0 -> t("Am Renntag fehlen dir ${-d} Punkte Fitness.", "You'd be ${-d} fitness points short on race day.") + if (d >= -2) t(" Das ist kaum zu spüren.", " You'd hardly notice.") else ""
            else -> t("Am Renntag hast du $d Punkte mehr Fitness.", "You'd have $d more fitness points on race day.") + if (r > 7) t(" In der Spitze sind es ${Math.round(r)} Punkte pro Woche, das ist viel.", " At its peak that's ${Math.round(r)} points a week, which is a lot.") else ""
        } }

    fun of(s: Season, today: LocalDate): Curve? {
        if (s.raceDate <= today) return null
        val hist = s.history.filter { it.date <= today }; val last = hist.lastOrNull { it.ctl != null } ?: return null
        if (ChronoUnit.DAYS.between(last.date, today) > 7) return null
        // Ermüdung aus den Belastungen der letzten Wochen nachrechnen; der Anfangswert ist nach drei Wochen vergessen
        var tired = hist.first { it.ctl != null }.ctl!!; var fit = tired
        val pts = hist.filter { it.date <= last.date }.map { d -> d.ctl?.let { fit = it }; tired += ((d.load ?: 0.0) - tired) * kTired; Point(d.date, fit, tired, true) }.drop(21).toMutableList()
        if (pts.isEmpty()) return null
        val plannedTo = s.plannedDaily.keys.filter { it > last.date && it < s.raceDate }.maxOrNull()
        var d = last.date.plusDays(1); var before = pts.last(); val peak = s.peakEnd
        while (d <= s.raceDate) {
            // Form am Renntag heißt: am Morgen, also ohne die Belastung des Rennens
            if (d == s.raceDate) break
            val load = if (plannedTo != null && d <= plannedTo) s.plannedDaily[d] ?: 0.0 else if (d <= peak) {
                val days = ChronoUnit.DAYS.between(d, peak).coerceAtLeast(0) + 1.0; val ramp = ((s.targetAt(peak) - fit) / days).coerceIn(-0.3, MAX_RAMP / 7)
                fit + ramp / kFit
            } else fit * (if (ChronoUnit.DAYS.between(d, s.raceDate) > 7) 0.75 else 0.65)
            fit += (load - fit) * kFit; tired += (load - tired) * kTired
            before = Point(d, fit, tired, false); pts += before; d = d.plusDays(1)
        }
        val race = Point(s.raceDate, before.fitness, before.fatigue, false)
        return Curve(pts + race, race, plannedTo, s.targetCtl)
    }
}
