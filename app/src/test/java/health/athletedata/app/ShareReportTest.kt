package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShareReportTest {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())

    private fun laps(vararg l: Triple<Double, Double, Double?>) = JSONObject().put("activity", JSONObject().put("laps", JSONArray().apply {
        var t = 0.0; l.forEach { (sec, m, w) -> put(JSONObject().put("startSec", t).put("durationSec", sec).put("distanceMeters", m).put("avgWatts", w ?: JSONObject.NULL)); t += sec }
    }))

    @Test fun repsByTime() {
        val r = LapReps.find(laps(Triple(600.0, 2000.0, 150.0), *Array(6) { if (it % 2 == 0) Triple(20.0, 120.0 + it, 400.0) else Triple(100.0, 300.0, 120.0) }, Triple(20.0, 121.0, 410.0), Triple(500.0, 1700.0, 140.0)))!!
        assertEquals("4 × 20 s", r.label); assertFalse(r.byDistance)
        assertEquals(600.0, r.reps.first().start, 0.0)
    }

    @Test fun repsByDistance() {
        val r = LapReps.find(laps(Triple(700.0, 2000.0, null), *Array(9) { if (it % 2 == 0) Triple(92.0 + it, 400.0, null) else Triple(85.0 + it, 200.0, null) }, Triple(600.0, 1700.0, null)))!!
        assertEquals("5 × 400 m", r.label); assertTrue(r.byDistance)
    }

    @Test fun kilometreLapsAreNoIntervals() {
        assertNull(LapReps.find(laps(*Array(9) { Triple(330.0 + it * 3, 1000.0, null) })))
        assertNull(LapReps.find(laps(Triple(20.0, 100.0, 300.0))))
        assertNull(LapReps.find(JSONObject())); assertNull(LapReps.find(null))
        // Pause genauso schnell wie die Belastung: kein Intervall
        assertNull(LapReps.find(laps(*Array(8) { if (it % 2 == 0) Triple(60.0, 200.0, null) else Triple(90.0, 300.0, null) })))
    }

    /** Gekürzte Rundenliste vom Server: die längere Liste mit den Lauf-Werten zählt. */
    @Test fun longerLapListWins() {
        val d = laps(Triple(20.0, 90.0, null))
        val dyn = JSONArray(); var t = 0.0
        repeat(8) { i -> val s = if (i % 2 == 0) 60.0 else 40.0; dyn.put(JSONObject().put("start_s", t).put("duration_s", s).put("distance_m", if (i % 2 == 0) 300.0 else 90.0)); t += s }
        assertEquals("4 × 1 min", LapReps.find(d.put("lap_dynamics", JSONObject().put("laps", dyn)))!!.label)
    }

    @Test fun swimSetsAreGrouped() {
        val lines = (1..8).flatMap { i -> List(4) { "freestyle 28.0s 1:52/100m" } + "rest 20.0s" } + List(4) { "backstroke 34.0s 2:16/100m" }
        val a = JSONObject().put("poolLengthMeters", 25).put("distanceMeters", 900).put("poolLengths", JSONArray(lines.mapIndexed { i, s -> "#${i + 1} $s" }))
        val sets = SwimWave.sets(SwimWave.session(a))
        assertEquals(2, sets.size)
        assertEquals(8, sets[0].count); assertEquals(100, sets[0].meters); assertEquals(20.0, sets[0].rest!!, 0.5); assertEquals(112.0, sets[0].per100!!, 1.0)
        assertEquals("backstroke", sets[1].stroke)
        assertTrue(SwimWave.sets(null).isEmpty())
    }

    /** Jede Karte in jedem Format: richtige Größe, deckend, auch ohne Verlauf, Strecke, Zonen oder Werte. */
    @Test fun everyFormatWithAndWithoutData() {
        val full = health.athletedata.app.ui.activityShareCard(json("ride_detail.json")).copy(route = RouteShapeTest.loop(), trace = RideStream.parse(RideStream.demo()), ftp = 248.0)
        val bare = ActivityShare("other", "", "", "–", "", emptyList(), emptyList(), emptyList(), null, "")
        val long = full.copy(title = "Sehr lange Bezeichnung für eine wirklich ausgedehnte Einheit mit vielen Wörtern im Namen", badges = List(4) { "Auszeichnung Nummer $it mit langem Text" })
        val week = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"), java.time.LocalDate.parse("2026-11-16"), null, null)!!
        val year = YearRecap.share(json("year.json"), json("year_older.json"), 2026, null)!!
        val result = Analysis.RaceResult("", null, false, null, emptyList(), emptyList(), null)
        ShareFormat.entries.forEach { f -> listOf(false, true).forEach { dark ->
            listOf(full, bare, long, full.copy(route = null, hrZones = emptyList(), powerZones = emptyList()), full.copy(stats = full.stats.take(1), trace = null)).map { ShareReport.activity(ctx, it, dark, f.h) }
                .plus(ShareReport.week(ctx, week, dark, f.h)).plus(ShareReport.week(ctx, week.copy(days = emptyList(), sports = emptyList(), highlightLabel = null, planPct = null, sleepAvgMin = null, ctl = null), dark, f.h))
                .plus(ShareReport.year(ctx, year, dark, f.h)).plus(ShareReport.year(ctx, year.copy(sports = emptyList(), km = emptyList(), months = emptyList(), longestKm = null, bestWeekHours = null, ctlStart = null, sleepAvgMin = null), dark, f.h))
                .plus(ShareReport.result(ctx, result, "", 2026, dark, f.h))
                .plus(ShareReport.countdown(ctx, "", java.time.LocalDate.of(2027, 8, 1), 1, emptyList(), listOf(5.0, 5.0), null, dark, f.h))
                .forEach { b -> assertEquals(1080, b.width); assertEquals(f.h, b.height); assertFalse(Share.hasAlpha(b)); b.recycle() }
        } }
    }

    /** Poster in jedem Format, auch mit schwierigen Daten: kurze oder gerade Strecke, ein Tag bis zum Rennen, nichts als ein Titel. */
    @Test fun posterInEveryFormat() {
        val ride = health.athletedata.app.ui.activityShareCard(json("ride_detail.json")).copy(route = RouteShapeTest.loop(), trace = RideStream.parse(RideStream.demo()), ftp = 248.0)
        val strength = health.athletedata.app.ui.activityShareCard(json("strength_detail.json"))
        assertTrue(strength.exercises.isNotEmpty() && strength.exercises.all { it.sets.isNotEmpty() })
        val line = List(40) { RouteShape.Point(50 + it * 0.001, 8.0) }; val dot = List(5) { RouteShape.Point(50.0, 8.0) }
        val swim = SwimWave.Trace(List(6) { SwimWave.Length("freestyle", 100.0) }, emptyList(), null, false)
        val cards = listOf(ride, ride.copy(route = line, badges = List(3) { "Auszeichnung $it mit ziemlich langem Text" }), ride.copy(route = dot), ride.copy(route = line, trace = null),
            ride.copy(route = null, title = "Sehr lange Bezeichnung für eine wirklich ausgedehnte Einheit mit vielen Wörtern im Namen"), ride.copy(route = null, trace = null),
            ActivityShare("other", "", "", "–", "", emptyList(), emptyList(), emptyList(), null, ""), strength,
            strength.copy(exercises = List(14) { ActivityShare.Exercise("Übung $it", List(1 + it % 7) { n -> ActivityShare.Lift(1 + n * 9, null) }) }),
            ActivityShare("swim", "", "", "150", "m", emptyList(), emptyList(), emptyList(), null, "", swim = swim))
        val week = WeekShareBuilder.build(json("training.json"), json("recap_sessions.json"), json("sleep.json"), json("pmc.json"), java.time.LocalDate.parse("2026-11-16"), null, null)!!
        val year = YearRecap.share(json("year.json"), json("year_older.json"), 2026, null)!!
        val result = Analysis.RaceResult("", null, false, null, emptyList(), emptyList(), null)
        ShareFormat.entries.forEach { f -> listOf(false, true).forEach { paper ->
            val images = cards.asSequence().map { SharePoster.activity(ctx, it, paper, f.h) } + cards.asSequence().map { SharePoster.full(ctx, it, paper, f.h) } +
                sequenceOf(week, week.copy(days = emptyList(), sports = emptyList())).map { SharePoster.week(ctx, it, paper, f.h) } +
                sequenceOf(year, year.copy(sports = emptyList(), months = emptyList())).map { SharePoster.year(ctx, it, paper, f.h) } +
                sequenceOf(SharePoster.result(ctx, result, "", 2026, paper, f.h)) +
                sequenceOf(0L, 1L, 30L, 193L, 900L).map { SharePoster.countdown(ctx, "", java.time.LocalDate.of(2027, 8, 1), it, emptyList(), paper, f.h) }
            images.forEach { b -> assertEquals(1080, b.width); assertEquals(f.h, b.height); assertFalse(Share.hasAlpha(b)); b.recycle() }
        } }
    }

    /** Die Karte füllt das Format selbst: das Studio verkleinert sie nicht mehr und legt keinen Rand an. */
    @Test fun studioKeepsNativeFormat() {
        val c = health.athletedata.app.ui.activityShareContent(json("ride_detail.json"), RouteShapeTest.loop())
        assertEquals(listOf("Komplett", "Komplett hell", "Überflug", "Poster", "Papier", "Hell", "Dunkel"), c.cards.map { it.title }); assertEquals(7, c.cards.mapNotNull { it.key }.toSet().size)
        val sel = health.athletedata.app.ui.ShareSel(c.title, c.stats, emptyList())
        ShareFormat.entries.forEach { f -> c.cards.forEach { card ->
            val b = card.render(ctx, sel, f)
            assertTrue(b === ShareStudio.compose(b, false, f, null, Placement(0.5f, 0.5f, 1f)))
        } }
        val all = c.cards.map { it.render(ctx, sel, ShareFormat.FEED) }
        for (i in all.indices) for (j in 0 until i) assertFalse(all[i].sameAs(all[j]))
    }

    /** Selbst umsortierte Werte bestimmen, was groß neben der Distanz steht. */
    @Test fun ownOrderChangesTheCard() {
        val c = health.athletedata.app.ui.activityShareContent(json("ride_detail.json"), null)
        fun render(stats: List<Pair<String, String>>) = c.cards[0].render(ctx, health.athletedata.app.ui.ShareSel(c.title, stats, emptyList()), ShareFormat.SQUARE)
        assertFalse(render(c.stats).sameAs(render(c.stats.reversed())))
        assertNotNull(render(emptyList()))
    }

    @Test fun lastCardIsRemembered() {
        val p = ctx.getSharedPreferences("card", 0)
        assertNull(ShareStudio.lastCard(p)); ShareStudio.saveLastCard(p, "dark"); assertEquals("dark", ShareStudio.lastCard(p))
    }
}
