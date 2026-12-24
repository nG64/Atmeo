package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import health.athletedata.app.ui.activityShareCard

/** Vorschaubilder der Bericht-Karten (erfundene Daten) → build/report/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReportShots {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private fun save(name: String, b: android.graphics.Bitmap) {
        val f = java.io.File("build/report/$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Erfundene Runde mit natürlichem Verlauf, genau [km] lang. */
    private fun track(seed: Long, km: Double): List<RouteShape.Point> {
        val raw = shape(seed, 0.03)
        val f = km * 1000 / raw.zipWithNext().sumOf { (a, b) -> RouteShape.meters(a, b) }
        return raw.map { RouteShape.Point(50 + (it.lat - 50) * f, 8 + (it.lng - 8) * f) }
    }

    private fun shape(seed: Long, scale: Double): List<RouteShape.Point> {
        val rnd = java.util.Random(seed)
        val n = 14
        val knots = (0 until n).map { i -> val a = i * 2 * Math.PI / n; val r = scale * (0.75 + rnd.nextDouble() * 0.5)
            doubleArrayOf(r * Math.cos(a) * 1.9 + rnd.nextGaussian() * scale * 0.05, r * Math.sin(a) * 0.75 + rnd.nextGaussian() * scale * 0.05) }
        return (0 until n * 30).map { q ->
            val i = q / 30; val f = q % 30 / 30.0
            fun k(j: Int) = knots[(j + n) % n]
            fun cr(c: Int) = 0.5 * (2 * k(i)[c] + (k(i + 1)[c] - k(i - 1)[c]) * f + (2 * k(i - 1)[c] - 5 * k(i)[c] + 4 * k(i + 1)[c] - k(i + 2)[c]) * f * f + (3 * k(i)[c] - k(i - 1)[c] - 3 * k(i + 1)[c] + k(i + 2)[c]) * f * f * f)
            RouteShape.Point(50 + cr(1), 8 + cr(0))
        }
    }

    /** Becken-Einheit: Einschwimmen, 8 × 100 m Kraul, Lagen, Ausschwimmen. */
    private fun swim(): ActivityShare {
        val rnd = java.util.Random(5); val lines = mutableListOf<String>(); var t = 0.0; val hr = mutableListOf<Double>()
        fun len(stroke: String, sec: Double) { val s = sec + rnd.nextGaussian() * 0.6; t += s; hr += List((s / 5).toInt()) { if (stroke == "freestyle" && s < 28.5) 146.0 else 128.0 }
            lines += "#${lines.size + 1} $stroke ${"%.1f".format(java.util.Locale.ROOT, s)}s ${(s * 4).toInt() / 60}:${"%02d".format((s * 4).toInt() % 60)}/100m 18str swolf${(s + 18).toInt()} cad30" }
        fun rest(sec: Double) { t += sec; hr += List((sec / 5).toInt()) { 112.0 }; lines += "#${lines.size + 1} rest ${sec}s" }
        repeat(12) { len("freestyle", 31.0) }; rest(30.0)
        repeat(4) { len("backstroke", 34.0) }; rest(20.0); repeat(4) { len("breaststroke", 36.0) }; rest(30.0)
        for (i in 0 until 8) { repeat(4) { len("freestyle", 27.6 - i * 0.3) }; rest(20.0) }
        repeat(2) { len("butterfly", 29.5) }; rest(30.0); repeat(16) { len("freestyle", 30.4) }
        var h = 95.0
        val samples = hr.mapIndexed { i, x -> h += (x - h) * 0.12; "t=${i * 5} hr${(h + rnd.nextGaussian()).toInt()}" }
        val d = json("swim_detail.json"); d.getJSONObject("activity").put("name", "Intervalle im Hallenbad").put("distanceMeters", 1750).put("distanceDisplay", "1.75km")
            .put("durationDisplay", "%dm%02ds".format((t / 60).toInt(), (t % 60).toInt())).put("elapsedSec", t).put("poolLengthMeters", 25).put("poolLengths", JSONArray(lines)).put("avgHr", 131)
        return activityShareCard(d).copy(trace = RideStream.parse(JSONObject().put("stream", JSONObject().put("samples", JSONArray(samples)))))
    }

    private fun ride() = activityShareCard(json("ride_detail.json")).copy(route = RouteShape.trim(track(2, 30.1)), routeFromM = 500.0, routeMarkers = false,
        trace = RideStream.parse(RideStream.demo()), ftp = 230.0)

    private fun run() = activityShareCard(json("run_detail.json")).copy(route = track(8, 10.0),
        trace = RideStream.parse(RideStream.demoRun()))

    /** 6 × 400 m mit Trabpause, dazwischen automatische Kilometer-Runden beim Ein- und Auslaufen. */
    private fun intervals(): ActivityShare {
        val laps = JSONArray(); var t = 0.0
        fun lap(sec: Double, m: Int, hr: Int) { laps.put(JSONObject().put("startSec", t).put("durationSec", sec).put("distanceMeters", m).put("avgHr", hr)); t += sec }
        lap(342.0, 1000, 128); lap(335.0, 1000, 134)
        listOf(98.0, 96.5, 97.0, 95.8, 95.0, 93.4).forEachIndexed { i, s -> lap(s, 400, 158 + i * 2); lap(90.0, 190 + i, 141 + i) }
        lap(350.0, 1000, 137); lap(356.0, 1000, 133)
        val rnd = java.util.Random(4); var hr = 96.0; var km = 0.0
        val samples = (0..(t / 3).toInt()).map { i ->
            val s = i * 3.0
            val l = (0 until laps.length()).map { laps.getJSONObject(it) }.last { it.getDouble("startSec") <= s }
            val v = l.getInt("distanceMeters") / l.getDouble("durationSec") * 3.6 + rnd.nextGaussian() * 0.25
            hr += (l.getInt("avgHr") + 3 - hr) * 0.09; km += v / 3600 * 3
            "t=${s.toInt()} hr${hr.toInt()} ${"%.1f".format(java.util.Locale.ROOT, v)}km/h ${"%.3f".format(java.util.Locale.ROOT, km)}km alt${"%.1f".format(java.util.Locale.ROOT, 60 + 9 * kotlin.math.sin(i / 90.0))}m"
        }
        val d = json("run_detail.json"); d.getJSONObject("activity").put("name", "Bahntraining 6 × 400 m").put("laps", laps).put("distanceDisplay", "%.2fkm".format(java.util.Locale.ROOT, km))
            .put("durationDisplay", "%dm%02ds".format((t / 60).toInt(), (t % 60).toInt())).put("avgHr", 146)
        val trace = RideStream.parse(JSONObject().put("stream", JSONObject().put("samples", JSONArray(samples))))
        return activityShareCard(d).copy(trace = trace, reps = LapReps.find(d, trace),
            route = track(11, 7.55))
    }

    /** Stil „Komplett“: Motiv groß mit Straßennetz, darunter die Details in Zonenfarben, in jedem Format und für jede Sportart. */
    @Test fun full() {
        val swim = swim(); val map = FakeTiles(); val i = intervals().copy(badges = listOf("Längster Lauf seit 4 Wochen: 7,6 km")); val indoor = ride().copy(route = null, title = "Rolle: 3 × 12 min Schwelle")
        val long = run().let { r -> r.copy(title = "Langer Lauf am Sonntag mit den Freunden vom Verein", trace = null) }
        for ((x, paper, h) in listOf(Triple("dunkel", false, 1920), Triple("hell", true, 1920), Triple("feed", false, 1350), Triple("quadrat", true, 1080))) {
            fun p(n: String, a: ActivityShare, tiles: MapTiles.Source? = null) = save("komplett_${n}_$x", SharePoster.full(ctx, a, paper, h, tiles))
            p("intervalle", i, map); p("rad", ride(), map); p("lauf", run()); p("indoor", indoor); p("schwimmen", swim); p("kraft", activityShareCard(json("strength_detail.json"))); p("ohne_verlauf", long, map)
        }
    }

    @Test fun cards() {
        val swim = swim()
        val strength = activityShareCard(json("strength_detail.json"))
        for (dark in listOf(false, true)) {
            val x = if (dark) "dunkel" else "hell"
            save("rad_$x", ShareReport.activity(ctx, ride(), dark)); save("lauf_$x", ShareReport.activity(ctx, run(), dark))
            save("intervalle_$x", ShareReport.activity(ctx, intervals(), dark))
            save("schwimmen_$x", ShareReport.activity(ctx, swim, dark)); save("kraft_$x", ShareReport.activity(ctx, strength, dark))
        }
        val w = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"),
            java.time.LocalDate.parse("2026-11-16"), "Langdistanz Musterstadt", java.time.LocalDate.now().plusDays(217))!!
        save("woche_hell", ShareReport.week(ctx, w)); save("woche_dunkel", ShareReport.week(ctx, w, true)); save("feed_woche", ShareReport.week(ctx, w, false, 1350))
        save("quadrat_woche", ShareReport.week(ctx, w, false, 1080))
        save("feed_rad", ShareReport.activity(ctx, ride(), false, 1350)); save("feed_intervalle", ShareReport.activity(ctx, intervals(), true, 1350))
        // Erfundenes Jahr mit ruhigem Winter und Höhepunkt im Sommer
        val months = List(12) { m -> val f = 0.6 + 0.5 * kotlin.math.sin((m - 2) / 11.0 * Math.PI).coerceAtLeast(0.0)
            mapOf("ride" to 17.0 * f + m % 3, "run" to 9.5 * f + m % 2, "swim" to 5.0 * f, "strength" to 3.4 - f) }
        val sums = months.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }.toList().sortedByDescending { it.second }
        val y = YearShare(2026, sums.sumOf { it.second }, 318, sums.sumOf { it.second } / 52, sums, listOf("ride" to 5940.0, "run" to 1184.0, "swim" to 142.5), months,
            "ride", 164.0, 13.6, 41.0, 72.0, 248.0, 441.0, 54.0)
        save("jahr_hell", ShareReport.year(ctx, y)); save("jahr_dunkel", ShareReport.year(ctx, y, true)); save("feed_jahr", ShareReport.year(ctx, y, false, 1350)); save("quadrat_jahr", ShareReport.year(ctx, y, false, 1080))
        val r = Analysis.results(Demo({ javaClass.classLoader!!.getResource(it)!!.readText() }).respond("race_results_lookup", JSONObject().put("athlete_name", "Alex Muster"))).first()
        val race = java.time.LocalDate.of(2027, 8, 1); val ctl = (0 until 120).map { 34 + it * 0.24 + 3 * kotlin.math.sin(it / 6.0) }
        val stats = listOf("Fitness" to "${Math.round(ctl.last())}", "Ziel-Fitness" to "85", "Phase" to "Grundlage")
        for ((x, h) in listOf("hell" to 1920, "dunkel" to 1920, "feed" to 1350, "quadrat" to 1080)) {
            save("ergebnis_$x", ShareReport.result(ctx, r, "Langdistanz Musterstadt", 2026, x == "dunkel", h))
            save("countdown_$x", ShareReport.countdown(ctx, "Langdistanz Musterstadt", race, 193, stats, ctl, 85.0, x == "dunkel", h))
        }
        for ((x, paper, h) in listOf(Triple("dunkel", false, 1920), Triple("papier", true, 1920), Triple("feed", false, 1350), Triple("quadrat", true, 1080))) {
            fun p(n: String, b: android.graphics.Bitmap) = save("poster_${n}_$x", b)
            p("rad", SharePoster.activity(ctx, ride(), paper, h)); p("lauf", SharePoster.activity(ctx, run(), paper, h)); p("schwimmen", SharePoster.activity(ctx, swim, paper, h))
            p("indoor", SharePoster.activity(ctx, ride().copy(route = null, title = "Rolle: 3 × 12 min Schwelle"), paper, h)); p("kraft", SharePoster.activity(ctx, strength, paper, h))
            p("woche", SharePoster.week(ctx, w, paper, h)); p("jahr", SharePoster.year(ctx, y, paper, h)); p("ergebnis", SharePoster.result(ctx, r, "Langdistanz Musterstadt", 2026, paper, h))
            p("countdown", SharePoster.countdown(ctx, "Langdistanz Musterstadt", race, 193, stats, paper, h)); p("karte", SharePoster.activity(ctx, ride(), paper, h, FakeTiles()))
        }
        val map = FakeTiles()
        save("karte_rad_hell", ShareReport.activity(ctx, ride(), tiles = map)); save("karte_rad_dunkel", ShareReport.activity(ctx, ride(), true, tiles = map))
        save("karte_lauf_hell", ShareReport.activity(ctx, run(), tiles = map)); save("quadrat_karte", ShareReport.activity(ctx, ride(), false, 1080, map))
        save("quadrat_rad", ShareReport.activity(ctx, ride(), false, 1080)); save("quadrat_kraft", ShareReport.activity(ctx, strength, false, 1080))
    }
}
