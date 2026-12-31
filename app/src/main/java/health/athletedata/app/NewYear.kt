package health.athletedata.app

import android.content.SharedPreferences
import java.time.LocalDate
import kotlin.math.ceil

/** Anfang Januar auf „Heute“: das alte Jahr in drei Zahlen und Ziele, die dazu passen. */
object NewYear {
    private const val SEEN = "newyear_seen"
    private const val DAYS = 14
    fun open(today: LocalDate) = today.monthValue == 1 && today.dayOfMonth <= DAYS
    fun show(today: LocalDate, p: SharedPreferences) = open(today) && p.getInt(SEEN, 0) != today.year
    fun seen(today: LocalDate, p: SharedPreferences) = p.edit().putInt(SEEN, today.year).apply()

    /** Ein Vorschlag: [last] = Wert im alten Jahr. */
    class Idea(val what: OwnGoals.What, val last: Double, val target: Double)
    /** Etwa fünf bis fünfzehn Prozent mehr, auf eine glatte Zahl. */
    internal fun next(v: Double): Double { val step = when { v < 20 -> 1; v < 50 -> 5; v < 500 -> 10; v < 1000 -> 50; v < 3000 -> 100; else -> 500 }; return ceil(v * 1.05 / step - 1e-9) * step }
    /** Vorgeschlagen wird nur, was es im alten Jahr auch gab. */
    fun ideas(s: YearShare): List<Idea> { val km = s.km.toMap()
        return listOf(OwnGoals.What.HOURS to s.hours, OwnGoals.What.RIDE to (km["ride"] ?: 0.0), OwnGoals.What.RUN to (km["run"] ?: 0.0), OwnGoals.What.SWIM to (km["swim"] ?: 0.0), OwnGoals.What.SESSIONS to s.sessions.toDouble())
            .filter { (w, v) -> v >= (if (w == OwnGoals.What.SWIM) 3.0 else 20.0) }.map { (w, v) -> Idea(w, v, next(v)) } }
}
