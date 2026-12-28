package health.athletedata.app

import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Der Tag als Ring: 24 Stunden mit Schlaf, erledigtem und geplantem Training. */
object DayRing {
    const val DAY = 1440
    enum class Kind { SLEEP, DONE, PLANNED }

    /** Bogen ab Minute [from] des Tages; er darf über Mitternacht laufen. */
    data class Arc(val from: Int, val minutes: Int, val kind: Kind, val sport: String? = null, val title: String = "") {
        val to get() = (from + minutes) % DAY
        fun covers(m: Int) = Math.floorMod(m - from, DAY) < minutes
    }
    /** Offene Einheit; [start] = vorgeschlagener Beginn, null = heute passt kein Fenster mehr. */
    data class Open(val title: String, val sport: String, val minutes: Int, val start: Int?, val id: String = "", /** Warum gerade dann, wenn das Wetter mitgeredet hat. */ val note: String? = null)

    /** Ein ganzer Tag für Widget und Wochenansicht. [now] = Minute von heute; null = der Tag ist vorbei. [asleep] = geschlafene Minuten. */
    data class Day(val date: LocalDate, val sleep: Arc?, val done: List<Arc>, val open: List<Arc> = emptyList(), val now: Int? = null, val asleep: Double? = null) {
        /** Minuten Training; Einheiten ohne bekannte Dauer zählen nicht mit. */
        val trained get() = done.filter { it.minutes >= 2 }.sumOf { it.minutes }
        fun strokeAt(m: Int, half: Int): Arc? {
            fun hit(a: Arc) = a.covers(m) || a.minutes < 2 * half && Math.abs(Math.floorMod(a.from + a.minutes / 2 - m + DAY / 2, DAY) - DAY / 2) <= half
            return done.firstOrNull(::hit) ?: open.firstOrNull(::hit) ?: sleep?.takeIf { it.covers(m) }
        }
    }

    fun clock(min: Int): String { val m = Math.floorMod(min, DAY); return "${m / 60}:${"%02d".format(m % 60)}" }

    private fun minuteOf(hhmm: String?): Int? {
        val p = hhmm?.split(":")?.map { it.trim().toIntOrNull() ?: return null } ?: return null
        return if (p.size >= 2 && p[0] in 0..23 && p[1] in 0..59) p[0] * 60 + p[1] else null
    }

    fun sleep(night: JSONObject?): Arc? {
        val bed = minuteOf(night?.optString("bedtime")) ?: return null; val wake = minuteOf(night?.optString("wake_time")) ?: return null
        val len = Math.floorMod(wake - bed, DAY)
        return Arc(bed, len, Kind.SLEEP).takeIf { len in 20..1080 }
    }

    /** Erledigte Einheiten von [date]. Startzeiten stehen nur in den Einzelheiten, deshalb kommen weitere Einheiten aus [details]. */
    fun done(activities: JSONObject?, details: Map<String, JSONObject>, date: LocalDate, hidden: (String?, String) -> Boolean = { _, _ -> false }, zone: ZoneId = ZoneId.systemDefault()): List<Arc> {
        val main = activities?.optJSONObject("activity") ?: return emptyList()
        if (main.optString("date").take(10).let { it.isNotBlank() && it != date.toString() }) return emptyList()
        val rest = activities.optJSONArray("other_activities_on_date").objects().mapNotNull { details[it.optString("source_activity_id")]?.optJSONObject("activity") }
        return (listOf(main) + rest).mapNotNull { a ->
            val sec = a.optDouble("startTimeSec").takeIf { !it.isNaN() && it > 0 } ?: return@mapNotNull null
            val at = Instant.ofEpochSecond(sec.toLong()).atZone(zone); val name = a.optString("name")
            if (at.toLocalDate() != date || hidden(a.optString("sourceActivityId").takeIf { it.isNotBlank() }, name)) return@mapNotNull null
            // Ohne bekannte Dauer nur ein Strich, keine erfundene Länge
            val min = Units.seconds(a)?.div(60) ?: 1.0
            Arc(at.hour * 60 + at.minute, min.toInt().coerceIn(1, 1080), Kind.DONE, a.optString("sportType"), name)
        }.sortedBy { it.from }
    }

    /**
     * Offene Einheiten von [date] mit einem Vorschlag, wann sie passen: ein freies Fenster zwischen den Terminen, beim Schwimmen
     * nur zu den Bad-Zeiten, möglichst nah an 17 Uhr (am Wochenende an 10 Uhr) und mit Abstand zur nächsten Einheit. Draußen
     * weicht er Regen und Sturm aus ([wet]).
     */
    fun open(plan: JSONObject?, calendar: JSONObject?, pool: Map<Int, Pool.Day>, date: LocalDate, now: Int, wet: Weather.Wet? = null): List<Open> {
        val list = plan?.optJSONArray("sessions").objects().filter { it.optString("date") == date.toString() && it.optString("status") == "planned" && it.optString("sport") != "Rest" }
        if (list.isEmpty()) return emptyList()
        val busy = DayCheck.events(calendar, date).filterNot { it.plan }.toMutableList()
        val wish = if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) 10 * 60 else 17 * 60
        val after = time(((now + 14) / 15) * 15)
        return list.map { s ->
            val sport = s.optString("sport"); val min = s.optDouble("targetDurationMin").takeIf { !it.isNaN() && it > 0 }?.toInt()?.coerceIn(10, 900) ?: 45
            // Steht die Einheit mit Uhrzeit im Kalender, gilt die
            CalendarPlan.of(s)?.takeIf { it.start.toLocalDate() == date }?.let { e -> busy += DayCheck.Event("", time(e.from - 45), time(e.from + min + 45), false); return@map Open(s.optString("title"), sport, min, e.from, s.optString("session_id"), null) }
            var free = DayCheck.free(busy, min.toLong(), after = after)
            if (Units.isSwim(sport) && pool.values.any { it.on }) free = DayCheck.intersect(free, Pool.slotsOn(pool, date), min.toLong())
            val room = free.map { w -> w.from.toSecondOfDay() / 60 to w.to.toSecondOfDay() / 60 - min }.filter { (a, b) -> b >= a }
            val usual = room.map { (a, b) -> wish.coerceIn(a, b).let { x -> if (x == a) x else x / 5 * 5 }.coerceAtLeast(a) }.minByOrNull { Math.abs(it - wish) }
            // Eine nasse Viertelstunde wiegt so viel wie eine Stunde abseits der Wunschzeit
            val rain = wet?.takeIf { it.any && usual != null && outside(s) && it.minutes(usual, usual + min) >= 15 }
            val dry = rain?.let { w -> room.flatMap { (a, b) -> (listOf(a) + ((a + 14) / 15 * 15..b step 15) + b).distinct() }.minByOrNull { x -> Math.abs(x - wish) + 4 * w.minutes(x, x + min) } }
            val start = dry ?: usual
            val note = if (rain == null || start == null) null else rain.minutes(start, start + min).let { left -> when {
                left >= min * 0.5 -> t("Regen wahrscheinlich, drinnen ist heute besser", "Rain is likely, indoors is better today")
                start == usual -> null
                left < 15 -> t("dann bleibt es wahrscheinlich trocken", "it will probably stay dry then")
                else -> t("dann regnet es am wenigsten", "that's when it rains least") } }
            if (start != null) busy += DayCheck.Event("", time(start - 45), time(start + min + 45), false)
            Open(s.optString("title"), sport, min, start, s.optString("session_id"), note)
        }
    }

    private val INDOOR = Regex("rolle|indoor|zwift|rouvy|laufband|treadmill|trainer|studio|halle|spinning", RegexOption.IGNORE_CASE)
    /** Rad und Laufen, solange im Titel nichts von Rolle oder Laufband steht. */
    private fun outside(s: JSONObject) = WeekShareBuilder.sportKey(s.optString("sport")).let { it == "ride" || it == "run" } && !INDOOR.containsMatchIn(s.optString("title") + " " + s.optString("description").take(200))

    /** Rückt Schilder auf der Uhr auseinander, bis zwischen Nachbarn mindestens [gap] Minuten liegen; die Reihenfolge bleibt. */
    fun spread(at: List<Int>, gap: Int): List<Int> {
        if (at.size < 2) return at
        val g = minOf(gap, DAY / at.size).toDouble(); val order = at.indices.sortedBy { at[it] }; val pos = DoubleArray(at.size) { at[order[it]].toDouble() }
        repeat(300) {
            for (i in pos.indices) {
                val j = (i + 1) % pos.size; val d = pos[j] - pos[i] + if (j == 0) DAY else 0
                if (d < g) { pos[i] -= (g - d) / 2; pos[j] += (g - d) / 2 }
            }
        }
        val out = IntArray(at.size); order.forEachIndexed { i, k -> out[k] = Math.floorMod(Math.round(pos[i]).toInt(), DAY) }
        return out.toList()
    }

    /**
     * Welcher Bogen liegt unter dem Finger? Kurze Einheiten sind mit [slack] Minuten Spielraum zu treffen. Training geht vor Schlaf,
     * weil sich ein Mittagsschlaf oder eine frühe Einheit überschneiden kann.
     */
    fun at(min: Int, arcs: List<Arc>, slack: Int = 25): Arc? {
        fun away(a: Arc) = if (a.covers(min)) 0 else minOf(Math.floorMod(min - a.to, DAY), Math.floorMod(a.from - min, DAY))
        return arcs.map { it to away(it) }.filter { it.second <= slack }.minWithOrNull(compareBy({ it.second }, { it.first.kind == Kind.SLEEP }))?.first
    }

    /** Beim Aufbau ist erst [build] (0..1) des Tages gezeichnet, ab Minute [start] im Uhrzeigersinn. Ergibt 0..1 für den Strich bei [min]. */
    fun grown(build: Float, min: Int, start: Int, soft: Float = 0.16f): Float =
        ((build * (1 + soft) - Math.floorMod(min - start, DAY) / DAY.toFloat()) / soft).coerceIn(0f, 1f)

    private fun time(min: Int): LocalTime = LocalTime.ofSecondOfDay(min.coerceIn(0, DAY - 1) * 60L)
}
