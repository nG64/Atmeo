package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import health.athletedata.app.ui.activityShareCard
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Vorschaubilder der neuen Karten und Einzelbilder der Videos (erfundene Daten) → build/report/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class ShareIdeaShots {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private fun save(name: String, b: Bitmap) { val f = java.io.File("build/report/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    /** Einzelbilder eines Videos nach $ATMEO_FRAMES/<name>/, sonst nur Anfang, Mitte und Ende. */
    private fun film(name: String, d: RideStream.Data?, fps: Int = 30, draw: (Play) -> Bitmap) {
        val out = System.getenv("ATMEO_FRAMES"); val play = Play(d)
        if (out == null) { listOf(0.0, 2.0, 4.0, Play.LENGTH).forEach { play.seek(it); save("film_${name}_${it.toInt()}", draw(play)) }; return }
        val dir = java.io.File(out, name).apply { mkdirs() }; val n = (Play.LENGTH * fps).toInt(); val t0 = System.nanoTime(); var ms = 0L
        for (i in 0 until n) { play.seek(i / fps.toDouble()); val a = System.nanoTime(); val b = draw(play); ms += System.nanoTime() - a
            java.io.File(dir, "f%03d.jpg".format(i)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 96, it) } }
        println("FILM $name: $n Bilder, ${ms / 1_000_000 / n} ms je Bild gezeichnet, ${(System.nanoTime() - t0) / 1_000_000_000} s gesamt")
    }

    /** Runde mit natürlichem Verlauf, genau [km] lang. */
    private fun track(seed: Long, km: Double, wide: Double = 1.5): List<RouteShape.Point> {
        val rnd = java.util.Random(seed); val n = 16; val scale = 0.03
        val knots = (0 until n).map { i -> val a = i * 2 * PI / n; val r = scale * (0.62 + rnd.nextDouble() * 0.7); doubleArrayOf(r * cos(a) * wide + rnd.nextGaussian() * scale * 0.07, r * sin(a) * 0.9 + rnd.nextGaussian() * scale * 0.07) }
        val raw = (0 until n * 30).map { q -> val i = q / 30; val f = q % 30 / 30.0; fun k(j: Int) = knots[(j + n) % n]
            fun cr(c: Int) = 0.5 * (2 * k(i)[c] + (k(i + 1)[c] - k(i - 1)[c]) * f + (2 * k(i - 1)[c] - 5 * k(i)[c] + 4 * k(i + 1)[c] - k(i + 2)[c]) * f * f + (3 * k(i)[c] - k(i - 1)[c] - 3 * k(i + 1)[c] + k(i + 2)[c]) * f * f * f)
            RouteShape.Point(50 + cr(1), 8 + cr(0)) }
        val f = km * 1000 / raw.zipWithNext().sumOf { (a, b) -> RouteShape.meters(a, b) }
        return raw.map { RouteShape.Point(50 + (it.lat - 50) * f, 8 + (it.lng - 8) * f) }
    }

    private fun f(v: Double, d: Int) = String.format(Locale.ROOT, "%.${d}f", v)

    /** Hügelige Ausfahrt: Höhen aus Kuppen, Tempo und Leistung passend zur Steigung. */
    private fun hills(km: Double, tops: List<Triple<Double, Double, Double>>, base: Double = 95.0, ftp: Double = 240.0, form: Double = 1.0, seed: Long = 4, step: Int = 10): RideStream.Data {
        fun alt(x: Double) = base + tops.sumOf { (at, h, w) -> h * exp(-((x - at) / w) * ((x - at) / w)) } + 4 * sin(x * 1.3)
        val rnd = java.util.Random(seed); var x = 0.0; var t = 0; var hr = 98.0; val out = mutableListOf<String>()
        while (x < km) {
            val s = (alt(x + 0.1) - alt(x - 0.1)) / 200
            val w = (ftp * form * (0.70 + (s * 7).coerceIn(-0.5, 0.42)) * (if (x < 4) 0.8 else 1.0) + rnd.nextGaussian() * 14).coerceAtLeast(0.0)
            val v = (31.0 - s * 260 + (w - 170) * 0.03).coerceIn(9.0, 58.0)
            hr += (95 + w / form * 0.30 + (if (form < 1) 5 * sin(x / 5) else 0.0) - hr) * 0.10; x += v / 3600 * step
            out += "t=$t ${w.toInt()}W hr${(hr + rnd.nextGaussian()).toInt()} cad86 ${f(v, 1)}km/h ${f(minOf(x, km), 3)}km alt${f(alt(x), 1)}m"; t += step
        }
        return RideStream.parse(JSONObject().put("stream", JSONObject().put("samples", JSONArray(out))))!!
    }

    private fun card(sport: String, name: String, d: RideStream.Data, date: String = "2026-11-28"): ActivityShare {
        val km = d.km.filterNotNull().last(); val a = d.alt.filterNotNull(); val s = d.duration
        val ride = sport == "Ride"; val w = d.watts.filterNotNull()
        val o = JSONObject().put("date", date).put("sportType", sport).put("name", name).put("elapsedSec", s).put("distanceDisplay", f(km, 2) + "km").put("durationDisplay", "${s / 3600}h${"%02d".format(s % 3600 / 60)}m${"%02d".format(s % 60)}s")
            .put("elevationGainM", Math.round(a.zipWithNext().sumOf { (p, q) -> (q - p).coerceAtLeast(0.0) })).put("avgHr", Math.round(d.hr.filterNotNull().average()))
        if (ride) o.put("avgPower", Math.round(w.average())).put("normalizedPower", Math.round(w.average() * 1.09))
        return activityShareCard(JSONObject().put("activity", o)).copy(trace = d, ftp = if (ride) 240.0 else null)
    }

    private val alps = listOf(Triple(11.0, 210.0, 3.6), Triple(24.0, 330.0, 4.2), Triple(38.5, 150.0, 2.6), Triple(48.0, 255.0, 3.4))
    private fun hilly() = card("Ride", "Drei-Türme-Runde", hills(62.4, alps)).copy(route = RouteShape.trim(track(12, 62.4)), routeFromM = 500.0, routeMarkers = false)

    @Test fun relief() {
        val a = hilly()
        save("relief_dunkel", PosterCards.relief(ctx, a)); save("relief_papier", PosterCards.relief(ctx, a, true)); save("relief_feed", PosterCards.relief(ctx, a, false, 1350)); save("relief_quadrat", PosterCards.relief(ctx, a, true, 1080))
    }
    @Test fun filmRelief() { val a = hilly(); film("relief", a.trace) { PosterCards.relief(ctx, a, play = it) } }
    /** Halle ohne Strecke: der Verlauf wächst im Kreis. */
    @Test fun filmIndoor() { val a = card("Ride", "Rolle: 3 × 12 min Schwelle", RideStream.parse(RideStream.demo())!!); film("indoor", a.trace) { SharePoster.activity(ctx, a, play = it) } }
    @Test fun filmFull() { val a = hilly().copy(powerZones = listOf(14.0, 27.0, 26.0, 17.0, 11.0, 4.0, 1.0)); val map = FakeTiles(); film("komplett", a.trace) { SharePoster.full(ctx, a, tiles = map, play = it) } }
    @Test fun filmPoster() { val a = hilly(); film("poster", a.trace) { SharePoster.activity(ctx, a, play = it) } }

    private fun shots(name: String, draw: (Boolean, Int) -> Bitmap) { save("${name}_dunkel", draw(false, 1920)); save("${name}_papier", draw(true, 1920)); save("${name}_feed", draw(false, 1350)); save("${name}_quadrat", draw(true, 1080)) }

    @Test fun versus() {
        val loop = track(12, 62.4); val way = RouteShape.trim(loop)
        fun ride(form: Double, seed: Long, date: String) = card("Ride", "Drei-Türme-Runde", hills(62.4, alps, form = form, seed = seed), date).copy(route = way, routeFromM = 500.0, routeMarkers = false)
        val a = ride(0.91, 8, "2025-11-22"); val b = ride(1.0, 4, "2026-11-28")
        val v = Versus(a, b, a.trace!!.duration / 60.0, b.trace!!.duration / 60.0, "nach einem Jahr", "Nov 2025", "Nov 2026")
        shots("versus") { p, h -> PosterCards.versus(ctx, v, p, h) }
        val r1 = card("Run", "Hausrunde am Fluss", RideStream.parse(RideStream.demoRun(3080, 10.04, seed = 7))!!, "2026-03-14"); val r2 = card("Run", "Hausrunde am Fluss", RideStream.parse(RideStream.demoRun(2900, 10.04))!!)
        save("versus_lauf", PosterCards.versus(ctx, Versus(r1.copy(route = track(8, 10.0)), r2.copy(route = track(8, 10.0)), 3080 / 60.0, 2900 / 60.0, "nach acht Monaten", "Mrz 2026", "Nov 2026")))
    }

    /** Erfundenes Wegenetz mit Haupt- und Nebenstraßen; Strecken sind kürzeste Wege über zufällige Ziele und liegen deshalb oft übereinander. */
    private class Roads(seed: Long) {
        val n = 34; val rnd = java.util.Random(seed)
        val at = Array(n * n) { i -> doubleArrayOf((i % n - n / 2 + rnd.nextGaussian() * 0.26) * 1.7, (i / n - n / 2 + rnd.nextGaussian() * 0.26) * 1.7) }
        val links = Array(n * n) { mutableListOf<Pair<Int, Double>>() }
        init {
            fun link(a: Int, b: Int, k: Double) { val d = kotlin.math.hypot(at[a][0] - at[b][0], at[a][1] - at[b][1]) * k; links[a] += b to d; links[b] += a to d }
            val mainX = setOf(5, 11, 17, 22, 28); val mainY = setOf(4, 10, 16, 23, 29)
            for (y in 0 until n) for (x in 0 until n) { val i = y * n + x
                if (x < n - 1 && rnd.nextDouble() < 0.80) link(i, i + 1, if (y in mainY) 0.6 else 1.0 + rnd.nextDouble() * 0.7)
                if (y < n - 1 && rnd.nextDouble() < 0.80) link(i, i + n, if (x in mainX) 0.6 else 1.0 + rnd.nextDouble() * 0.7)
                if (x < n - 1 && y < n - 1 && rnd.nextDouble() < 0.13) link(i, i + n + 1, 0.8) }
        }
        fun way(a: Int, b: Int): List<Int> {
            val d = DoubleArray(n * n) { 1e9 }; val from = IntArray(n * n) { -1 }; d[a] = 0.0; val q = java.util.PriorityQueue<Pair<Int, Double>>(compareBy { it.second }); q += a to 0.0
            while (q.isNotEmpty()) { val (i, v) = q.poll()!!; if (i == b) break; if (v > d[i]) continue; links[i].forEach { (j, w) -> if (v + w < d[j]) { d[j] = v + w; from[j] = i; q += j to v + w } } }
            val out = mutableListOf(b); while (out.last() != a) { val f = from[out.last()]; if (f < 0) return emptyList(); out += f }; return out.reversed()
        }
        fun tour(home: Int, r: Double): List<RouteShape.Point> {
            val a0 = rnd.nextDouble() * 2 * PI; val stops = (0 until 3).map { q -> val a = a0 + q * 0.75; val l = r * (0.7 + rnd.nextDouble() * 0.5); val x = (at[home][0] + cos(a) * l * 1.0) / 1.7 + n / 2; val y = (at[home][1] + sin(a) * l) / 1.7 + n / 2
                y.toInt().coerceIn(0, n - 1) * n + x.toInt().coerceIn(0, n - 1) }
            val ids = (listOf(home) + stops + home).zipWithNext().flatMap { (a, b) -> way(a, b).drop(1) }
            var p = (listOf(home) + ids).map { at[it][0] to at[it][1] }
            repeat(3) { p = listOf(p.first()) + p.zipWithNext().flatMap { (a, b) -> listOf(a.first * .75 + b.first * .25 to a.second * .75 + b.second * .25, a.first * .25 + b.first * .75 to a.second * .25 + b.second * .75) } + p.last() }
            return p.map { (x, y) -> RouteShape.Point(50 + y / 111.2, 8 + x / 71.5) }
        }
    }

    @Test fun routes() {
        val net = Roads(6); val home = 16 * 34 + 17; val rnd = java.util.Random(3)
        val rides = List(74) { "ride" to net.tour(home, 7 + rnd.nextDouble() * rnd.nextDouble() * 21) }; val runs = List(58) { "run" to net.tour(home, 1.6 + rnd.nextDouble() * 2.6) }
        val all = (rides + runs).flatMapIndexed { i, (s, p) -> RouteSet.hideHome(p, i).map { s to it } }
        val set = RouteSet("ride", "Mein Jahr auf der Straße", "2026", 5124.0, all, listOf(ShareReport.Stat("Radfahren", "74", "Fahrten"), ShareReport.Stat("Laufen", "58", "Läufe"), ShareReport.Stat("Anstieg", "41.200", "m"), ShareReport.Stat("Längste", "142", "km")), listOf("ride", "run"))
        shots("strecken") { p, h -> PosterCards.routes(ctx, set, p, h) }
    }

    /** Jahresfilm mit erfundenem Wegenetz; Einzelbilder nach $ATMEO_FRAMES/jahr. */
    @Test fun yearFilm() {
        val net = Roads(6); val home = 16 * 34 + 17; val rnd = java.util.Random(3); val race = java.time.LocalDate.of(2026, 7, 5)
        val legs = List(132) { i -> val day = java.time.LocalDate.of(2026, 1, 3).plusDays((i * 2.68).toLong()); val run = i % 9 in setOf(1, 3, 6, 8); val r = if (run) 1.6 + rnd.nextDouble() * 2.8 else 7 + rnd.nextDouble() * rnd.nextDouble() * 21
            val p = net.tour(home, r); val km = OwnRoute.length(p) / 1000; YearFilm.Leg(day, if (run) "run" else "ride", km, if (run) km * (5.1 + rnd.nextDouble() * 0.9) else km / (26 + rnd.nextDouble() * 5) * 60, km * (3 + rnd.nextDouble() * 9), RouteSet.hideHome(p, i).maxByOrNull { it.size }.orEmpty()) }
        val near = legs.minByOrNull { Math.abs(it.date.toEpochDay() - race.toEpochDay()) + (if (it.sport == "ride") 0 else 9) }!!
        val all = legs.map { if (it === near) YearFilm.Leg(race, "ride", 180.2, 338.0, 1480.0, it.way) else it }
        val y = YearFilm.Year("2026", all, mapOf(race to "Langdistanz Musterstadt")); println("MARKS " + y.marks.joinToString { "${it.leg} ${it.title} ${it.facts}" })
        val f = YearFilm.film(ctx, y, 1920); val out = System.getenv("ATMEO_FRAMES"); println("LEN ${f.seconds}")
        if (out == null) { for (i in 0..11) { f.play.seek(f.seconds * i / 11.0); save("jahr_%02d".format(i), f.draw(f.play)) }; return }
        val dir = java.io.File(out, "jahr").apply { mkdirs() }; val ms = java.util.concurrent.atomic.AtomicLong()
        List(3) { part -> kotlin.concurrent.thread { val own = YearFilm.film(ctx, y, 1920)
            for (i in part until own.frames step 3) { own.play.seek(i / VideoMaker.FPS.toDouble()); val a = System.nanoTime(); val b = own.draw(own.play); ms.addAndGet(System.nanoTime() - a); java.io.File(dir, "f%04d.jpg".format(i)).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 94, it) } } } }.forEach { it.join() }
        println("FILM ${f.frames} Bilder ${ms.get() / 1_000_000 / f.frames} ms")
    }

    @Test fun brick() {
        val bike = card("Ride", "Radfahrt", hills(52.6, alps.map { Triple(it.first, it.second * 0.5, it.third) }, seed = 3)).copy(route = RouteShape.trim(track(21, 52.6)), routeFromM = 500.0, routeMarkers = false)
        val run = card("Run", "Lauf", RideStream.parse(RideStream.demoRun(1720, 6.02, seed = 6))!!).copy(route = track(8, 6.0))
        val b = Brick("Rad und direkt gelaufen", "Sa, 28. Nov", listOf(Brick.Leg(bike, bike.trace!!.duration / 60.0, "9:05", "10:52", "29,4" to "km/h"), Brick.Leg(run, 1720 / 60.0, "10:59", "11:28", "4:46" to "/km")), 7)
        shots("koppeltag") { p, h -> PosterCards.brick(ctx, b, p, h) }
    }

    /** Erfundene Woche mit Nächten und Uhrzeiten. */
    private fun week(): List<DayRing.Day> {
        fun at(h: Int, m: Int = 0) = h * 60 + m
        fun s(from: Int, min: Int) = DayRing.Arc(from, min, DayRing.Kind.SLEEP)
        fun e(from: Int, min: Int, sport: String) = DayRing.Arc(from, min, DayRing.Kind.DONE, sport)
        val mon = java.time.LocalDate.parse("2026-11-16")
        return listOf(
            DayRing.Day(mon, s(at(22, 40), 455), listOf(e(at(7, 10), 62, "Ride"), e(at(17, 30), 65, "Ride")), asleep = 441.0),
            DayRing.Day(mon.plusDays(1), s(at(22, 55), 440), listOf(e(at(18), 51, "Run")), asleep = 428.0),
            DayRing.Day(mon.plusDays(2), s(at(23, 5), 425), listOf(e(at(6, 40), 48, "Swim"), e(at(17, 15), 55, "Strength")), asleep = 415.0),
            DayRing.Day(mon.plusDays(3), s(at(22, 30), 470), listOf(e(at(17, 45), 52, "Run")), asleep = 452.0),
            DayRing.Day(mon.plusDays(4), s(at(22, 50), 450), emptyList(), asleep = 436.0),
            DayRing.Day(mon.plusDays(5), s(at(23, 30), 495), listOf(e(at(9, 30), 278, "Ride")), asleep = 474.0),
            DayRing.Day(mon.plusDays(6), s(at(22, 45), 510), listOf(e(at(9, 15), 96, "Run"), e(at(16), 40, "Swim")), asleep = 497.0),
        )
    }
    @Test fun weekRings() {
        val w = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"), java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(217))!!
        val days = week(); fun h(vararg s: String) = days.sumOf { d -> d.done.filter { it.sport in s }.sumOf { it.minutes } } / 60.0
        val own = w.copy(hours = days.sumOf { it.trained } / 60.0, sports = listOf("ride" to h("Ride"), "run" to h("Run"), "swim" to h("Swim"), "strength" to h("Strength")), badges = emptyList())
        shots("wochenringe") { p, h -> PosterCards.weekRings(ctx, own, days, p, h) }
    }

    @OptIn(androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi::class)
    @Test fun weekWidget() {
        val today = java.time.LocalDate.parse("2026-12-23"); val mon = Season.monday(today)
        fun s(d: Long, sport: String, min: Int, status: String = "planned") = JSONObject().put("date", "${mon.plusDays(d)}").put("sport", sport).put("targetDurationMin", min).put("status", status)
        val w = PlanGlance.week(listOf(s(1, "Swim", 40, "completed"), s(1, "Run", 30, "skipped"), s(2, "Ride", 75, "completed"), s(3, "Strength", 40), s(3, "Swim", 33), s(4, "Run", 45), s(5, "Ride", 180), s(6, "Run", 60)), today)
        val density = ctx.resources.displayMetrics.density; val bars = health.athletedata.app.widget.WeekWidgetSource.bars(w, today)
        for ((name, wd, h, full) in listOf(listOf("voll", 330, 160, true), listOf("schmal", 200, 130, true), listOf("leer", 330, 120, false))) {
            val views = kotlinx.coroutines.runBlocking { androidx.glance.appwidget.GlanceRemoteViews().compose(ctx, androidx.compose.ui.unit.DpSize(androidx.compose.ui.unit.Dp((wd as Int).toFloat()), androidx.compose.ui.unit.Dp((h as Int).toFloat()))) { health.athletedata.app.widget.WeekContent(if (full as Boolean) w else null, if (full) bars else null) } }.remoteViews
            val parent = android.widget.FrameLayout(ctx); parent.addView(views.apply(ctx, parent)); val pw = ((wd as Int) * density).toInt(); val ph = ((h as Int) * density).toInt()
            parent.measure(android.view.View.MeasureSpec.makeMeasureSpec(pw, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(ph, android.view.View.MeasureSpec.EXACTLY)); parent.layout(0, 0, pw, ph)
            save("widget_woche_$name", Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { parent.draw(android.graphics.Canvas(it)) })
        }
    }

    /** Das echte Widget (Glance), gezeichnet wie auf dem Startbildschirm. */
    @OptIn(androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi::class)
    @Test fun ringWidget() {
        fun at(h: Int, m: Int) = h * 60 + m
        val today = java.time.LocalDate.parse("2026-11-28")
        val day = DayRing.Day(today, DayRing.Arc(at(22, 52), 459, DayRing.Kind.SLEEP), listOf(DayRing.Arc(at(7, 5), 72, DayRing.Kind.DONE, "Ride", "Morgenrunde")), listOf(DayRing.Arc(at(17, 0), 50, DayRing.Kind.PLANNED, "Run", "Lockerer Dauerlauf")), at(12, 40), 432.0)
        val density = ctx.resources.displayMetrics.density; val data = health.athletedata.app.widget.RingWidgetSource.Data(day, 78)
        for ((name, w, h) in listOf(Triple("klein", 150, 150), Triple("breit", 320, 150))) {
            val ring = RingArt.widget(ctx, day, 78, 560); save("widget_ring_bild", ring)
            val views = kotlinx.coroutines.runBlocking { androidx.glance.appwidget.GlanceRemoteViews().compose(ctx, androidx.compose.ui.unit.DpSize(androidx.compose.ui.unit.Dp(w.toFloat()), androidx.compose.ui.unit.Dp(h.toFloat()))) { health.athletedata.app.widget.RingContent(data, ring) }.remoteViews }
            val parent = android.widget.FrameLayout(ctx); val v = views.apply(ctx, parent); parent.addView(v)
            val pw = (w * density).toInt(); val ph = (h * density).toInt()
            parent.measure(android.view.View.MeasureSpec.makeMeasureSpec(pw, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(ph, android.view.View.MeasureSpec.EXACTLY)); parent.layout(0, 0, pw, ph)
            save("widget_$name", Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { parent.draw(android.graphics.Canvas(it)) })
        }
    }
}
