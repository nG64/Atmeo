package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Eigene Wochen- und Jahresziele, zum Beispiel 8 Stunden pro Woche oder 5.000 km Rad im Jahr. */
object OwnGoals {
    enum class What(val key: String) { HOURS("hours"), RIDE("ride"), RUN("run"), SWIM("swim"), SESSIONS("sessions");
        val title get() = when (this) { HOURS -> t("Stunden", "Hours"); RIDE -> t("Rad", "Bike"); RUN -> t("Laufen", "Run"); SWIM -> t("Schwimmen", "Swim"); SESSIONS -> t("Einheiten", "Sessions") }
        val unit get() = when (this) { HOURS -> "h"; SESSIONS -> ""; else -> "km" }
        /** Übliche Größen zum Antippen. */
        fun presets(year: Boolean) = when (this) { HOURS -> if (year) listOf(250, 350, 500) else listOf(5, 8, 12); RIDE -> if (year) listOf(3000, 5000, 8000) else listOf(80, 150, 200)
            RUN -> if (year) listOf(500, 1000, 1500) else listOf(15, 30, 50); SWIM -> if (year) listOf(50, 100, 200) else listOf(2, 4, 6); SESSIONS -> if (year) listOf(150, 200, 300) else listOf(3, 5, 7) }
    }
    data class Goal(val what: What, val year: Boolean, val target: Double)
    /** [due] = Soll bis heute; [left] = Tage bis zum Ende, heute mitgezählt. */
    class State(val goal: Goal, val done: Double, val due: Double, val left: Int) { val part get() = (done / goal.target).coerceIn(0.0, 1.0); val reached get() = done >= goal.target }

    const val MAX = 4
    private const val PREF = "own_goals"
    private val state = MutableStateFlow<List<Goal>>(emptyList())
    val entries: StateFlow<List<Goal>> = state

    internal fun parse(s: String?) = s.orEmpty().split(";").mapNotNull { x -> val p = x.split(":"); val w = What.entries.firstOrNull { it.key == p[0] }; val v = p.getOrNull(2)?.toDoubleOrNull(); if (w == null || v == null || v <= 0) null else Goal(w, p[1] == "y", v) }.distinctBy { it.what to it.year }.take(MAX)
    internal fun format(l: List<Goal>) = l.joinToString(";") { "${it.what.key}:${if (it.year) "y" else "w"}:${it.target}" }
    fun load(p: SharedPreferences) { state.value = parse(p.getString(PREF, null)) }
    /** Setzt oder ersetzt das Ziel derselben Art; [target] null entfernt es. */
    fun set(p: SharedPreferences, what: What, year: Boolean, target: Double?) {
        val rest = state.value.filterNot { it.what == what && it.year == year }
        state.value = if (target == null) rest else (rest + Goal(what, year, target)).take(MAX).sortedWith(compareBy({ it.year }, { it.what }))
        p.edit().putString(PREF, format(state.value)).apply()
    }

    fun from(year: Boolean, today: LocalDate): LocalDate = if (year) today.withDayOfYear(1) else today.with(DayOfWeek.MONDAY)
    fun of(g: Goal, sessions: List<Progress.Session>, today: LocalDate): State {
        val a = from(g.year, today); val days = if (g.year) today.lengthOfYear() else 7; val gone = ChronoUnit.DAYS.between(a, today).toInt()
        val sum = sessions.filter { s -> val d = runCatching { LocalDate.parse(s.date.take(10)) }.getOrNull(); d != null && d >= a && d <= today }.sumOf { s -> when (g.what) {
            What.HOURS -> (s.minutes ?: 0.0) / 60; What.SESSIONS -> 1.0; else -> if (AllSessions.group(s) == g.what.key) s.km ?: 0.0 else 0.0 } }
        // Soll nach dem abgelaufenen Teil des Zeitraums; der heutige Tag zählt noch nicht
        return State(g, sum, g.target * gone / days, days - gone)
    }
    fun show(w: What, v: Double): String = when (w) { What.HOURS -> Math.round(v * 60).let { "${ShareReport.int((it / 60).toDouble())}:%02d h".format(it % 60) }; What.SESSIONS -> ShareReport.int(v); else -> (if (v < 100 && v != Math.floor(v)) ShareReport.f1(v) else ShareReport.int(v)) + " km" }
    /** Wie es steht, in einem Satz. */
    fun line(s: State): String { val rest = s.goal.target - s.done; val w = s.goal.what
        return when {
            s.reached -> t("Geschafft", "Done")
            !s.goal.year -> t("Noch ${show(w, rest)}, ${if (s.left == 1) "letzter Tag" else "${s.left} Tage"}", "${show(w, rest)} to go, ${if (s.left == 1) "last day" else "${s.left} days"}")
            s.done >= s.due -> t("${show(w, s.done - s.due)} vor dem Soll", "${show(w, s.done - s.due)} ahead of schedule")
            else -> t("${show(w, rest / s.left * 7)} pro Woche nötig", "${show(w, rest / s.left * 7)} a week needed")
        } }
}
