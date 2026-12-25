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

    private val kFit = 1 - exp(-1 / 42.0); private val kTired = 1 - exp(-1 / 7.0)
    /** Mehr als so viel Fitness pro Woche nimmt die Vorschau nicht an, auch wenn die Soll-Kurve weit weg ist. */
    private const val MAX_RAMP = 5.0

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
