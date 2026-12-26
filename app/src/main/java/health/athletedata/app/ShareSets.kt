package health.athletedata.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min

/** Zwei Einheiten auf einer Karte: früher und heute, mit der Aussage, was sich verbessert hat. */
class Versus(val old: ActivityShare, val now: ActivityShare, val oldMin: Double, val nowMin: Double, val apart: String, val labelThen: String, val labelNow: String,
    /** Gleiche Runde: Die Zeitdifferenz steht vorn. */ private val lap: Boolean = false) {
    class Head(val value: String, val unit: String, val text: String)
    class Curves(val label: String, val now: List<Double?>, val then: List<Double?>, val hrNow: List<Double?>, val hrThen: List<Double?>, /** Kleinste halbe Spanne der Achse. */ val least: Double)

    companion object {
        /** „nach einem Jahr“, „nach 8 Monaten“ … */
        fun apart(days: Long): String {
            val d = abs(days); val m = Math.round(d / 30.44).toInt(); val y = Math.round(d / 365.25).toInt()
            return when {
                d == 0L -> t("am selben Tag", "on the same day")
                d == 1L -> t("nach einem Tag", "a day later")
                d < 14 -> t("nach $d Tagen", "$d days later")
                d < 60 -> t("nach ${Math.round(d / 7.0)} Wochen", "${Math.round(d / 7.0)} weeks later")
                m < 12 -> t("nach $m Monaten", "$m months later")
                m in 12..13 -> t("nach einem Jahr", "a year later")
                m < 24 -> t("nach $m Monaten", "$m months later")
                else -> t("nach $y Jahren", "$y years later")
            }
        }
        /** Kurze Beschriftung beider Tage: „Nov 2025“ und „Nov 2026“, im selben Monat mit Tag. */
        fun labels(then: java.time.LocalDate, now: java.time.LocalDate): Pair<String, String> {
            val day = then.year == now.year && then.month == now.month
            fun f(d: java.time.LocalDate) = d.format(java.time.format.DateTimeFormatter.ofPattern(if (day) t("d. MMM", "d MMM") else "MMM yyyy", I18n.locale)).replace(".", if (day && !I18n.en) "." else "").trimEnd('.')
            return f(then) to f(now)
        }
    }

    private fun mean(ch: List<Double?>?) = ch?.filterNotNull()?.takeIf { it.size >= 20 }?.average()
    private val km1 = old.trace?.let { SessionCompare.totalKm(it) } ?: 0.0
    private val km2 = now.trace?.let { SessionCompare.totalKm(it) } ?: 0.0
    private val power = now.sport == "ride" && mean(now.trace?.watts) != null && mean(old.trace?.watts) != null
    private val hr = mean(now.trace?.hr)?.let { a -> mean(old.trace?.hr)?.let { b -> Math.round(a) - Math.round(b) } }
    private val run = now.sport == "run"

    /** Die erfreulichste belegbare Veränderung; ist nichts besser, steht nur die Zeitdifferenz da. */
    fun headline(): Head {
        if (lap) { val s = Math.round((nowMin - oldMin) * 60).toInt(); val m = abs(s); val how = when { s < -5 -> t("schneller als beim letzten Mal", "faster than last time"); s > 5 -> t("länger als beim letzten Mal", "longer than last time"); else -> t("genauso schnell wie beim letzten Mal", "just as fast as last time") }
            return Head((if (s < -5) "−" else if (s > 5) "+" else "±") + if (m >= 3600) "%d:%02d".format(m / 3600, m % 3600 / 60) else "%d:%02d".format(m / 60, m % 60), if (m >= 3600) "h" else "min", how) }
        val same = hr != null && abs(hr) <= 2
        val how = when { hr == null -> ""; same -> t(" bei gleichem Puls", " at the same heart rate"); hr < 0 -> t(" bei ${-hr} Schlägen weniger Puls", " with ${-hr} bpm less"); else -> "" }
        if (power) { val w = Math.round(mean(now.trace!!.watts)!!) - Math.round(mean(old.trace!!.watts)!!); if (w >= 3) return Head("+$w", t("Watt", "watts"), t("mehr Leistung$how", "more power$how")) }
        if (km1 > 0.5 && km2 > 0.5) {
            val p1 = oldMin * 60 / km1; val p2 = nowMin * 60 / km2
            if (run && p1 - p2 >= 3) return Head("${Math.round(p1 - p2)}", "s/km", t("schneller$how", "faster$how"))
            val dv = 3600 / p2 - 3600 / p1; if (!run && dv >= 0.3) return Head("+" + ShareReport.f1(dv), "km/h", t("schneller$how", "faster$how"))
        }
        if (hr != null && hr <= -3) return Head("−${-hr}", "bpm", t("weniger Puls bei gleichem Tempo", "lower heart rate at the same pace"))
        val m = Math.round(nowMin - oldMin)
        return Head((if (m > 0) "+" else if (m < 0) "−" else "") + abs(m), "min", t("auf derselben Runde", "on the same route"))
    }

    internal fun rows(): List<ShareReport.Stat> {
        val (h1, r1) = ShareReport.split(old); val (h2, r2) = ShareReport.split(now); val before = (h1 + r1).associateBy { it.label }
        val want = listOf(t("Zeit", "Time"), t("Ø Leistung", "Avg power"), t("Ø Pace", "Avg pace"), t("Ø Tempo", "Avg speed"), t("Ø Puls", "Avg HR"))
        return (h2 + r2).filter { it.label in want }.sortedBy { want.indexOf(it.label) }.map { ShareReport.Stat(it.label, it.value, it.unit, before[it.label]?.value) }
    }

    /** Beide Verläufe über dieselbe Strecke, geglättet. */
    fun curves(n: Int): Curves {
        val a = now.trace; val b = old.trace; val none = List<Double?>(n) { null }
        if (a == null || b == null) return Curves("", none, none, none, none, 1.0)
        val dist = km1 > 0.5 && km2 > 0.5; val km = min(km1, km2); val sec = min(a.duration, b.duration)
        fun s(d: RideStream.Data, ch: List<Double?>) = (if (dist) SessionCompare.byKm(d, ch, km, n) else SessionCompare.byTime(d, ch, sec, n)).let { v -> v.indices.map { i -> (i - 4..i + 4).mapNotNull { v.getOrNull(it) }.takeIf { it.isNotEmpty() }?.average() } }
        val (x, y) = if (power) a.watts to b.watts else a.speed to b.speed
        return Curves(if (power) t("Leistung", "Power") else t("Tempo", "Speed"), s(a, x), s(b, y), s(a, a.hr), s(b, b.hr), if (power) 40.0 else 1.5)
    }
}

/** Alle Strecken eines Zeitraums für ein gemeinsames Bild. */
class RouteSet internal constructor(val sport: String, val title: String, val period: String, val km: Double, private val all: List<Pair<String, List<RouteShape.Point>>>, internal val stats: List<ShareReport.Stat>, val keys: List<String> = emptyList(), /** So viele Touren liegen ganz woanders: Sie zählen bei den Zahlen mit, sind aber nicht zu sehen. */ val away: Int = 0,
    /** Je Teilstück in [all]: die wievielte Einheit nach Datum. */ private val order: List<Int> = emptyList(), /** Einheiten nach Datum: Tag und Kilometer, für den Film. */ val legs: List<Pair<java.time.LocalDate, Double>> = emptyList(), /** Dieselben Strecken als Flug durch den Zeitraum; null = zu wenige. */ val year: YearFilm.Year? = null) {
    /** Gezeigte Gegend in Grad; [k] gleicht die Breite der Längengrade aus. */
    internal class Frame(val k: Double, val x0: Double, val x1: Double, val y0: Double, val y1: Double) {
        fun sees(p: List<RouteShape.Point>) = p.any { it.lng * k in x0..x1 && it.lat in y0..y1 }
    }

    /** Auf eine Fläche gebracht. Touren, die nur zum Teil durch die Gegend führen, laufen über den Rand hinaus. */
    fun picture(w: Float, h: Float, pad: Float) = parts(w, h, pad).map { it.sport to it.xy }
    internal class Part(val sport: String, val xy: List<Pair<Float, Float>>, val leg: Int)
    internal fun parts(w: Float, h: Float, pad: Float): List<Part> {
        val f = frame(all.map { it.second }) ?: return emptyList()
        val s = min((w - 2 * pad) / (f.x1 - f.x0).coerceAtLeast(1e-6), (h - 2 * pad) / (f.y1 - f.y0).coerceAtLeast(1e-6))
        return all.withIndex().filter { f.sees(it.value.second) }.map { (i, v) -> val (sport, p) = v; Part(sport, p.map { ((it.lng * f.k - (f.x0 + f.x1) / 2) * s + w / 2).toFloat() to (((f.y0 + f.y1) / 2 - it.lat) * s + h / 2).toFloat() }, order.getOrElse(i) { 0 }) }
    }

    /** Dieselbe Sammlung mit eigenem Titel. */
    fun titled(own: String?) = if (own.isNullOrBlank() || own == title) this else RouteSet(sport, own, period, km, all, stats, keys, away, order, legs, year)

    companion object {
        /**
         * Die Gegend, in der die meisten Strecken liegen. Weit entfernte Ausflüge bestimmen den Ausschnitt nicht, damit das Bild nicht schrumpft;
         * er richtet sich nach dem dichten Teil.
         */
        internal fun frame(all: List<List<RouteShape.Point>>): Frame? {
            val mids = all.filter { it.size > 1 }.map { r -> r to RouteShape.Point(r.map { it.lat }.average(), r.map { it.lng }.average()) }
            if (mids.isEmpty()) return null
            val lat = mids.map { it.second.lat }.sorted()[mids.size / 2]; val lng = mids.map { it.second.lng }.sorted()[mids.size / 2]
            val near = mids.filter { RouteShape.meters(it.second, RouteShape.Point(lat, lng)) < 60_000 }.map { it.first }.ifEmpty { listOf(mids.first().first) }
            val k = cos(lat * PI / 180); val xs = near.flatMap { r -> r.map { it.lng * k } }.sorted(); val ys = near.flatMap { r -> r.map { it.lat } }.sorted()
            fun q(v: List<Double>, f: Double) = v[((v.size - 1) * f).toInt()]
            return Frame(k, q(xs, 0.003), q(xs, 0.997), q(ys, 0.003), q(ys, 0.997))
        }

        /**
         * Schneidet Anfang und Ende ab, bei jeder Strecke unterschiedlich weit. Übereinandergelegt bleibt bei vielen Strecken vom selben
         * Startpunkt trotzdem ein Loch. Damit dessen Mitte nicht die Wohnung verrät, liegt der Kreis um die Mitte eines festen Feldes
         * von rund 550 × 550 m, in dem sich der Startpunkt irgendwo befindet. Näher als 500 m an Start und Ziel ist nie etwas zu sehen.
         */
        fun hideHome(p: List<RouteShape.Point>, seed: Int): List<List<RouteShape.Point>> {
            if (p.size < 3) return emptyList()
            val rnd = java.util.Random(seed.toLong() * 7919 + 17); val r = 900 + rnd.nextDouble() * 600
            val ends = listOf(p.first(), p.last()).map(::field); val out = mutableListOf<List<RouteShape.Point>>(); var cur = mutableListOf<RouteShape.Point>()
            p.forEach { q -> if (ends.any { RouteShape.meters(it, q) < r }) { if (cur.size > 2) out += cur; cur = mutableListOf() } else cur += q }
            if (cur.size > 2) out += cur
            return out
        }

        /** Mitte des Feldes, in dem [q] liegt; bis zu 400 m daneben und für alle Punkte desselben Feldes gleich. */
        internal fun field(q: RouteShape.Point): RouteShape.Point {
            val h = 0.005; val lat = (Math.floor(q.lat / h) + 0.5) * h; val w = h / cos(lat * PI / 180).coerceAtLeast(0.05)
            return RouteShape.Point(lat, (Math.floor(q.lng / w) + 0.5) * w)
        }
    }
}

/** Mehrere Einheiten eines Tages hintereinander, z. B. Rad und Lauf. */
class Brick(val title: String, val date: String, val legs: List<Leg>, /** Minuten zwischen den Einheiten, nur bei echtem Koppeltraining. */ val pause: Int?,
    /** Sekunden zwischen je zwei Einheiten. */ val gaps: List<Int> = emptyList(), /** Name des Rennens an diesem Tag; null = Training. */ val event: String? = null) {
    private val kinds get() = legs.map { it.share.sport }
    val race get() = event != null || legs.size >= 3
    val kicker get() = if (!race) t("Koppeltag", "Brick day") else if (kinds == listOf("swim", "ride", "run")) "Triathlon" else if (kinds == listOf("run", "ride", "run")) "Duathlon" else t("Rennen", "Race")
    /** Gesamtzeit; im Rennen zählen die Wechsel mit. */
    val total get() = minutes + if (race) gaps.sum() / 60.0 else 0.0
    class Leg(val share: ActivityShare, val minutes: Double, val start: String, val end: String, val pace: Pair<String, String>?)
    val minutes get() = legs.sumOf { it.minutes }
}
