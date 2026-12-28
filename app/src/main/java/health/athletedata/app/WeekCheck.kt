package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

/** Passt die Trainingswoche zwischen die Termine? Sucht für jede Einheit eine Uhrzeit und sonst einen besseren Tag. */
object WeekCheck {
    /** [start] = Minute des Tages, null = kein Platz, [why] sagt dann, woran es liegt. */
    class Slot(val session: JSONObject, val date: LocalDate, val title: String, val sport: String, val minutes: Int, val start: Int?, val why: String?, /** Steht schon im Kalender. */ val entered: Boolean) {
        val time get() = start?.let { "${clock(it)}–${clock(it + minutes)}" } }
    class Day(val date: LocalDate, val slots: List<Slot>, val events: Int)
    /** [slot] zieht auf [to] um; mit [swap] tauschen beide den Tag. [at] = passende Uhrzeit am neuen Tag. */
    class Move(val slot: Slot, val to: LocalDate, val at: Int, val swap: Slot?)
    class Result(val from: LocalDate, val to: LocalDate, val days: List<Day>, val moves: List<Move>, /** Gab es Termine zum Vergleichen? */ val calendar: Boolean) {
        val slots get() = days.flatMap { it.slots }; val stuck get() = slots.filter { it.start == null }; val minutes get() = slots.sumOf { it.minutes } }

    fun clock(m: Int) = Pool.fmt(java.time.LocalTime.of((m / 60).coerceIn(0, 23), m % 60))

    /** Ab Freitag geht es um die nächste Woche, vorher um den Rest der laufenden. */
    fun range(today: LocalDate): Pair<LocalDate, LocalDate> { val mon = Season.monday(today); return if (today.dayOfWeek >= DayOfWeek.FRIDAY) mon.plusDays(7) to mon.plusDays(13) else today to mon.plusDays(6) }

    private fun open(sessions: List<JSONObject>, calendar: JSONObject?, pool: Map<Int, Pool.Day>, d: LocalDate, now: Int) = DayRing.open(JSONObject().put("sessions", JSONArray(sessions)), calendar, pool, d, now)
    private fun moved(s: JSONObject, d: LocalDate) = JSONObject(s.toString()).put("date", d.toString())
    private fun same(a: JSONObject, b: JSONObject) = a.optString("title") == b.optString("title") && a.optString("date") == b.optString("date")

    fun check(plan: List<JSONObject>, calendar: JSONObject?, pool: Map<Int, Pool.Day>, from: LocalDate, to: LocalDate, today: LocalDate, now: Int): Result {
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.toList(); fun at(d: LocalDate) = if (d == today) now else 0
        var sessions = plan.filter { it.optString("status") == "planned" && it.optString("sport") != "Rest" && it.optString("date").take(10) in days.map(LocalDate::toString) }
        fun on(l: List<JSONObject>, d: LocalDate) = l.filter { it.optString("date").take(10) == d.toString() }
        val out = days.map { d ->
            val list = on(sessions, d); val fit = open(list, calendar, pool, d, at(d)); val busy = DayCheck.events(calendar, d).count { !it.plan }
            Day(d, list.mapIndexed { i, s -> val o = fit[i]; Slot(s, d, o.title, o.sport, o.minutes, o.start, if (o.start != null) null else why(s, pool, d, busy), CalendarPlan.of(s) != null || CalendarPlan.mirrored(calendar, s) != null) }, busy)
        }
        val moves = mutableListOf<Move>()
        out.flatMap { it.slots }.filter { it.start == null }.forEach { slot ->
            val rest = sessions.filterNot { same(it, slot.session) }; val hard = SessionSwap.isDemanding(slot.session)
            fun load(l: List<JSONObject>, d: LocalDate) = on(l, d).sumOf { CalendarPlan.minutes(it) }
            // Harte Einheiten nicht an aufeinanderfolgenden Tagen
            fun clash(l: List<JSONObject>, s: JSONObject, d: LocalDate) = if (SessionSwap.isDemanding(s) && l.any { x -> SessionSwap.isDemanding(x) && kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(x.optString("date").take(10)), d)) <= 1 }) 240 else 0
            fun far(d: LocalDate) = kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(slot.date, d)).toInt() * 15
            val best = days.filter { it != slot.date }.flatMap { d ->
                val there = on(rest, d); val here = moved(slot.session, d); val opts = mutableListOf<Pair<Int, Pair<Move, List<JSONObject>>>>()
                if (there.none { WeekShareBuilder.sportKey(it.optString("sport")) == WeekShareBuilder.sportKey(slot.sport) }) {
                    val fit = open(there + here, calendar, pool, d, at(d)); if (fit.all { it.start != null }) opts += load(rest, d) + clash(rest, here, d) + far(d) to (Move(slot, d, fit.last().start!!, null) to rest + here)
                }
                there.forEach { o -> val left = rest.filterNot { same(it, o) }; val back = moved(o, slot.date); val a = open(on(left, d) + here, calendar, pool, d, at(d)); val b = open(on(left, slot.date) + back, calendar, pool, slot.date, at(slot.date))
                    if (a.all { it.start != null } && b.all { it.start != null }) out.flatMap { it.slots }.firstOrNull { same(it.session, o) }?.let { other -> opts += 45 + load(left, d) + clash(left, here, d) + clash(left + here, back, slot.date) + far(d) to (Move(slot, d, a.last().start!!, other) to left + here + back) } }
                opts
            }.filter { it.first < 480 }.minByOrNull { it.first }?.second
            if (best != null && moves.none { m -> m.swap === best.first.swap && m.swap != null }) { moves += best.first; sessions = best.second }
        }
        return Result(from, to, out, moves, calendar != null)
    }

    private fun why(s: JSONObject, pool: Map<Int, Pool.Day>, d: LocalDate, busy: Int) = when {
        Units.isSwim(s.optString("sport")) && pool.values.any { it.on } && Pool.slotsOn(pool, d).isEmpty() -> t("An dem Tag kannst du laut deinen Bad-Zeiten nicht schwimmen", "Your pool times have no swimming that day")
        Units.isSwim(s.optString("sport")) && pool.values.any { it.on } -> t("Zwischen deinen Terminen passt es nicht zu den Bad-Zeiten", "Your appointments leave no gap during pool hours")
        busy == 0 -> t("Heute ist dafür nicht mehr genug Zeit", "There is not enough time left today")
        else -> t("Zwischen deinen Terminen ist keine Lücke von ${CalendarPlan.minutes(s)} min", "There is no ${CalendarPlan.minutes(s)}-minute gap between your appointments")
    }

    fun day(d: LocalDate, full: Boolean = false): String = d.dayOfWeek.getDisplayName(if (full) TextStyle.FULL else TextStyle.SHORT, I18n.locale).removeSuffix(".")
    fun headline(r: Result) = when { r.slots.isEmpty() -> t("Nichts geplant", "Nothing planned"); r.stuck.isEmpty() -> t("Alles passt", "Everything fits")
        r.stuck.size == 1 -> t("Eine Einheit findet keinen Platz", "One session has no room"); else -> t("${r.stuck.size} Einheiten finden keinen Platz", "${r.stuck.size} sessions have no room") }
    fun line(m: Move): String = if (m.swap == null) t("„${m.slot.title}“ passt am ${day(m.to, true)} um ${clock(m.at)}", "“${m.slot.title}” fits on ${day(m.to, true)} at ${clock(m.at)}")
        else t("„${m.slot.title}“ (${day(m.slot.date)}) mit „${m.swap.title}“ (${day(m.to)}) tauschen", "Swap “${m.slot.title}” (${day(m.slot.date)}) with “${m.swap.title}” (${day(m.to)})")

    /** Vorschlag für den Coach (coaching_note_create). Der Plan ändert sich erst, wenn der Coach ihn anpasst. */
    fun coachArgs(m: Move): JSONObject {
        val what = if (m.swap == null) "„${m.slot.title}“ von ${m.slot.date} auf ${m.to} verschieben" else "„${m.slot.title}“ (${m.slot.date}) und „${m.swap.title}“ (${m.to}) tauschen"
        return JSONObject().put("category", "concern").put("content", "Athlet bittet in der App atmeo darum, den Plan anzupassen: $what. Grund: ${m.slot.why ?: "passt nicht zu den Terminen"}.").put("evidence_type", "athlete_report").put("evidence_reference", what).put("data_range", "${m.slot.date}")
    }
}
