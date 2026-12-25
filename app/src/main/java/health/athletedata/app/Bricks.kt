package health.athletedata.app

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** Koppeltage: Einheiten verschiedener Sportarten, die an einem Tag direkt aufeinander folgen. */
object Bricks {
    /** Eine Einheit des Tages mit Beginn und Dauer; [json] ist die Antwort von get_activity_detail. */
    class Part(val json: JSONObject, val id: String, val sport: String, val start: Long, val minutes: Double) { val end get() = start + (minutes * 60).toLong() }

    /** Längste Pause, bei der zwei Einheiten noch zusammengehören (Umziehen, kurz essen). */
    const val MAX_GAP_MIN = 90

    fun part(detail: JSONObject?): Part? {
        val a = detail?.optJSONObject("activity") ?: return null
        val sport = WeekShareBuilder.sportKey(a.optString("sportType")).takeIf { it in setOf("ride", "run", "swim") } ?: return null
        val start = a.optDouble("startTimeSec").takeIf { !it.isNaN() && it > 0 }?.toLong() ?: return null
        val min = Units.seconds(a)?.div(60)?.takeIf { it >= 5 } ?: return null
        val id = a.optString("sourceActivityId").takeIf { it.isNotBlank() } ?: return null
        return Part(detail, id, sport, start, min)
    }

    /**
     * Die Kette um die Einheit [id]: jede beginnt höchstens [MAX_GAP_MIN] Minuten nach dem Ende der vorigen, und es sind mindestens zwei
     * Sportarten dabei. Zwei Aufzeichnungen derselben Einheit überlappen sich und zählen nicht.
     */
    fun chain(parts: List<Part>, id: String): List<Part> {
        val all = parts.distinctBy { it.id }.sortedBy { it.start }; val at = all.indexOfFirst { it.id == id }
        if (at < 0) return emptyList()
        fun near(a: Part, b: Part) = (b.start - a.end) in -120..MAX_GAP_MIN * 60L
        var lo = at; while (lo > 0 && near(all[lo - 1], all[lo])) lo--
        var hi = at; while (hi < all.lastIndex && near(all[hi], all[hi + 1])) hi++
        return all.subList(lo, hi + 1).takeIf { c -> c.size >= 2 && c.map { it.sport }.distinct().size >= 2 }?.take(3).orEmpty()
    }

    fun pause(chain: List<Part>): Int? = chain.zipWithNext { a, b -> (b.start - a.end).coerceAtLeast(0) }.sum().let { Math.round(it / 60.0).toInt() }.takeIf { it >= 1 }

    fun title(chain: List<Part>): String {
        val s = chain.map { it.sport }
        return if (s == listOf("ride", "run") && (pause(chain) ?: 0) <= 20) t("Rad und direkt gelaufen", "Bike, straight into the run")
        else s.map { Share.sportNames[it] ?: it }.joinToString(" + ")
    }

    /** [shares] = die Karten der einzelnen Einheiten (mit gekürzter Strecke und Verlauf), in der Reihenfolge der Kette. */
    fun build(chain: List<Part>, shares: List<ActivityShare>, title: String = title(chain), zone: ZoneId = ZoneId.systemDefault(), /** Rennen an diesem Tag. */ event: String? = null): Brick {
        fun clock(sec: Long) = Instant.ofEpochSecond(sec).atZone(zone).let { DayRing.clock(it.hour * 60 + it.minute) }
        return Brick(event ?: title, shares.first().dateLine, chain.zip(shares).map { (p, a) ->
            val m = p.json.optJSONObject("activity")?.optDouble("distanceMeters")?.takeIf { !it.isNaN() && it > 0 }; val sec = p.minutes * 60
            val pace = m?.let { when (p.sport) {
                "ride" -> ShareReport.f1(it / sec * 3.6) to "km/h"
                "run" -> RideStream.clock(sec / it * 1000) to "/km"
                else -> RideStream.clock(sec / it * 100) to "/100 m" } }
            Brick.Leg(a, p.minutes, clock(p.start), clock(p.end), pace)
        }, pause(chain), chain.zipWithNext { a, b -> (b.start - a.end).coerceAtLeast(0).toInt() }, event)
    }
}
