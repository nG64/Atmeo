package health.athletedata.app

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.hypot

/** Wo es zwickt: Körperstellen auf einer Figur, wie oft sie gemeldet wurden und was davor anders war. */
object BodyMap {
    /** Punkt auf der Figur (0..1 breit, 0..1 hoch). [back] = Rückseite. */
    class Spot(val area: String, val x: Float, val y: Float, val back: Boolean) {
        /** L oder R aus Sicht der Person: von vorn ist ihre rechte Seite links im Bild. */
        val side get() = if (x == 0.5f) "" else if ((x < 0.5f) == back) "L" else "R"
    }
    val spots = listOf(
        Spot("Schulter", 0.30f, 0.215f, false), Spot("Schulter", 0.70f, 0.215f, false), Spot("Hüfte", 0.37f, 0.475f, false), Spot("Hüfte", 0.63f, 0.475f, false),
        Spot("Oberschenkel", 0.40f, 0.60f, false), Spot("Oberschenkel", 0.60f, 0.60f, false), Spot("Knie", 0.41f, 0.71f, false), Spot("Knie", 0.59f, 0.71f, false),
        Spot("Schienbein", 0.42f, 0.82f, false), Spot("Schienbein", 0.58f, 0.82f, false), Spot("Fuß", 0.40f, 0.955f, false), Spot("Fuß", 0.60f, 0.955f, false),
        Spot("Nacken", 0.50f, 0.15f, true), Spot("Schulter", 0.31f, 0.215f, true), Spot("Schulter", 0.69f, 0.215f, true), Spot("Rücken", 0.50f, 0.27f, true), Spot("Rücken", 0.50f, 0.38f, true),
        Spot("Hüfte", 0.41f, 0.485f, true), Spot("Hüfte", 0.59f, 0.485f, true), Spot("Oberschenkel", 0.40f, 0.61f, true), Spot("Oberschenkel", 0.60f, 0.61f, true),
        Spot("Wade", 0.42f, 0.79f, true), Spot("Wade", 0.58f, 0.79f, true), Spot("Achillessehne", 0.425f, 0.90f, true), Spot("Achillessehne", 0.575f, 0.90f, true), Spot("Fuß", 0.42f, 0.965f, true), Spot("Fuß", 0.58f, 0.965f, true),
    )
    /** Angetippte Stelle; [aspect] = Breite durch Höhe der Figur. null = daneben. */
    fun hit(x: Float, y: Float, back: Boolean, aspect: Float): Spot? = spots.filter { it.back == back }.minByOrNull { hypot((it.x - x) * aspect, it.y - y) }?.takeIf { hypot((it.x - x) * aspect, it.y - y) < 0.085f }

    /** Eine Phase mit Beschwerden an derselben Stelle: Einträge mit höchstens zwei Wochen Abstand. */
    class Episode(val area: String, val from: LocalDate, val to: LocalDate, val worst: Int)
    class Area(val area: String, val episodes: List<Episode>, /** Tage mit Eintrag. */ val days: Int, val worst: Int, /** Heute noch offen. */ val open: Boolean, /** Betroffene Seiten: L, R oder leer = nicht angegeben. */ val sides: Set<String> = setOf("")) {
        val label get() = Notes.areaName(area, sides.singleOrNull().orEmpty())
        fun on(s: Spot) = s.area == area && (s.side.isEmpty() || "" in sides || s.side in sides)
    }

    fun areas(notes: List<Notes.Note>, today: LocalDate, months: Long = 12): List<Area> =
        Notes.dedupe(notes).filter { it.kind == Notes.Kind.PAIN && it.area != null }.mapNotNull { n -> runCatching { LocalDate.parse(n.date) }.getOrNull()?.let { it to n } }.filter { it.first >= today.minusMonths(months) && it.first <= today }.groupBy { it.second.area!! }
            .mapNotNull { (a, l) ->
                val out = mutableListOf<Episode>(); var cur = mutableListOf<Pair<LocalDate, Notes.Note>>()
                fun close() { val hurt = cur.filter { it.second.severity > 0 }; if (hurt.isNotEmpty()) out += Episode(a, hurt.first().first, cur.last().first, hurt.maxOf { it.second.severity }); cur = mutableListOf() }
                l.groupBy { it.second.side }.values.forEach { one -> one.sortedBy { it.first }.forEach { x -> val p = cur.lastOrNull(); if (p != null && (p.second.severity == 0 || ChronoUnit.DAYS.between(p.first, x.first) > 14)) close(); cur += x }; close() }
                val hurt = l.filter { it.second.severity > 0 }; val open = l.groupBy { it.second.side }.values.any { one -> val last = one.maxBy { it.first }; last.second.severity > 0 && ChronoUnit.DAYS.between(last.first, today) <= 21 }
                if (out.isEmpty()) null else Area(a, out.sortedBy { it.from }, hurt.distinctBy { it.first }.size, out.maxOf { it.worst }, open, hurt.map { it.second.side }.toSet())
            }.sortedWith(compareByDescending<Area> { it.open }.thenByDescending { it.days })

    /** Sportart, die eine Stelle vor allem belastet. */
    private fun sports(area: String) = when (area) { "Achillessehne", "Wade", "Schienbein", "Fuß" -> listOf("run"); "Knie", "Oberschenkel", "Hüfte" -> listOf("run", "ride"); "Schulter" -> listOf("swim"); "Nacken", "Rücken" -> listOf("ride"); else -> emptyList() }

    /** Was vor den Beschwerden anders war als sonst; [jump] in Prozent gegenüber den vier Wochen davor. */
    class Clue(val sport: String, val times: Int, val of: Int, val jump: Int)
    /** Umfang der sieben Tage vor jedem Beginn gegen den Schnitt der vier Wochen davor (km pro Woche). */
    fun clue(a: Area, sessions: List<Progress.Session>, oldest: LocalDate?): Clue? {
        val best = sports(a.area).mapNotNull { sp ->
            val s = sessions.filter { AllSessions.group(it) == sp }.mapNotNull { x -> val d = runCatching { LocalDate.parse(x.date.take(10)) }.getOrNull(); if (d == null || x.km == null) null else d to x.km }
            fun km(from: LocalDate, to: LocalDate) = s.filter { it.first >= from && it.first < to }.sumOf { it.second }
            val jumps = a.episodes.filter { oldest != null && it.from.minusDays(35) >= oldest }.mapNotNull { e -> val week = km(e.from.minusDays(6), e.from.plusDays(1)); val base = km(e.from.minusDays(34), e.from.minusDays(6)) / 4; if (base < 5 && sp != "swim" || base < 0.8) null else ((week / base - 1) * 100).toInt() }
            val high = jumps.filter { it >= 25 }; if (jumps.isEmpty() || high.isEmpty() || high.size * 2 < jumps.size) null else Clue(sp, high.size, jumps.size, high.average().toInt())
        }
        return best.maxByOrNull { it.times * 1000 + it.jump }
    }
    fun line(c: Clue): String {
        val what = when (c.sport) { "run" -> t("Laufkilometer", "running kilometres"); "ride" -> t("Radkilometer", "cycling kilometres"); else -> t("Schwimmkilometer", "swimming kilometres") }
        return if (c.of == 1) t("In der Woche davor waren es ${c.jump} % mehr $what als sonst.", "The week before had ${c.jump} % more $what than usual.")
            else t("In ${c.times} von ${c.of} Fällen lagen in der Woche davor im Schnitt ${c.jump} % mehr $what als sonst.", "In ${c.times} of ${c.of} cases the week before had ${c.jump} % more $what than usual on average.")
    }

    /** Schuhe, die zu Beginn schon viel gelaufen waren (ab 80 % der Grenze), nur bei Stellen, die Laufen belastet. */
    fun shoes(a: Area, items: List<Gear.Item>, trips: List<Gear.Trip>): String? {
        if ("run" !in sports(a.area)) return null
        val worn = a.episodes.mapNotNull { e -> Gear.use(items.filter { it.kind == Gear.Kind.SHOE && it.active(e.from) }, trips.filter { it.date <= e.from }, e.from).filter { it.item.limit > 0 && it.km >= it.item.limit * 0.8 }.maxByOrNull { it.km } }
        val u = worn.firstOrNull() ?: return null; val km = ShareReport.int(u.km)
        return t("„${u.item.name}“ hatte zu Beginn schon $km km.", "“${u.item.name}” already had $km km at the start.")
    }
}
