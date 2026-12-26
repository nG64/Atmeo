package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Höhepunkte, Fotos auf der Strecke, letztes Mal auf derselben Runde, Lieblingsstil und Videolängen. Alle Daten sind erfunden. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareTourTest {
    @Before fun de() { I18n.lang = "de" }
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

    /** 20 km in einer Stunde; Kilometer 12 bis 13 schneller, Berg bei km 8, harte Phase um Minute 45. */
    private fun ride(sport: String = "ride"): ActivityShare {
        val t = (0..3600 step 5).toList(); var km = 0.0
        val kms = t.map { s -> val v = if (km in 12.0..13.0) 40.0 else 19.4; km.also { km += v / 720 } }
        val none = List<Double?>(t.size) { null }
        val d = RideStream.Data(t = t, watts = if (sport == "ride") t.map { if (it in 2550..2850) 300.0 else 150.0 } else none, hr = none, cad = none, speed = none, km = kms, alt = kms.map { 100 + 80 * Math.exp(-(it - 8) * (it - 8) / 4) })
        return ActivityShare(sport, "", "Testrunde", "20", "km", emptyList(), emptyList(), emptyList(), null, "", route = emptyList(), routeFromM = 500.0, trace = d, startSec = 1_000_000)
    }
    private val a = ride(); private val total = SessionCompare.totalKm(a.trace!!); private val shown = total * 1000 - 1000
    private fun f(km: Double) = ((km * 1000 - 500) / shown).toFloat()

    @Test fun highlightsSitWhereTheyHappened() {
        val m = FlightMarks.of(a, shown).associateBy { it.label }; assertEquals(3, m.size)
        assertEquals(f(8.0), m.getValue("Höchster Punkt").at, 0.01f); assertEquals("180 m", m.getValue("Höchster Punkt").value)
        assertEquals(f(12.5), m.getValue("Schnellster Kilometer").at, 0.02f); assertTrue(m.getValue("Schnellster Kilometer").value.endsWith("km/h"))
        assertEquals("300 W", m.getValue("Stärkste 5 Minuten").value)
        val run = FlightMarks.of(ride("run"), shown).associateBy { it.label }; assertTrue(run.getValue("Schnellster Kilometer").value.let { it.matches(Regex("1:3[0-4] /km")) }); assertFalse("Stärkste 5 Minuten" in run)
        // Flach: kein höchster Punkt. Ohne Verlauf: nichts
        assertFalse(FlightMarks.of(a.copy(trace = a.trace!!.copy(alt = a.trace.km.map { 50.0 + it!! / 10 })), shown).any { it.label == "Höchster Punkt" })
        assertTrue(FlightMarks.of(a.copy(trace = null), shown).isEmpty())
        // Im gekürzten Stück bleibt eine Stelle weg
        assertFalse(FlightMarks.of(a.copy(trace = a.trace.copy(alt = a.trace.km.map { 100 + 80 * Math.exp(-it!! * it * 9) })), shown).any { it.label == "Höchster Punkt" })
    }

    @Test fun photosFindTheirPlaceByTime() {
        val b = android.graphics.Bitmap.createBitmap(4, 3, android.graphics.Bitmap.Config.ARGB_8888); val half = a.trace!!.km[360]!!
        val s = FlightMarks.shots(a, listOf(WayPhoto(b, 1_000_000L + 1800)), shown).single(); assertTrue(s.sure); assertEquals(f(half), s.at, 0.01f)
        // Andere Tage oder fehlende Zeit: verteilt und als unsicher gekennzeichnet
        val lost = FlightMarks.shots(a, listOf(WayPhoto(b, null), WayPhoto(b, 5_000_000)), shown); assertTrue(lost.none { it.sure }); assertEquals(listOf(1 / 3f, 2 / 3f), lost.map { it.at })
        // Sechs Fotos vom selben Fleck bekommen jedes seinen Moment und bleiben auf der Strecke
        for (at in listOf(0L, 1800L, 3600L)) { val many = FlightMarks.shots(a, List(6) { WayPhoto(b, 1_000_000 + at + it) }, shown).map { it.at }
            assertTrue("$many", many.zipWithNext().all { (x, y) -> y - x > 0.1f } && many.first() > 0f && many.last() < 1f) }
        assertTrue(FlightMarks.shots(a, emptyList(), shown).isEmpty())
    }

    @Test fun photoTimeComesFromTheFile() {
        val f = java.io.File(ctx.cacheDir, "foto.jpg"); f.outputStream().use { android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        assertNull(f.inputStream().use(FlightMarks::taken)); assertNull(FlightMarks.taken(java.io.ByteArrayInputStream(ByteArray(20))))
    }

    @Test fun profileFollowsTheTerrain() {
        val p = FlightMarks.profile(a, shown, 160)!!; assertEquals(160, p.size); assertEquals(1f, p.max(), 0.001f); assertEquals(f(8.0), p.indices.maxBy { p[it] } / 159f, 0.02f)
        val flat = FlightMarks.profile(a.copy(trace = a.trace!!.copy(alt = a.trace.km.map { 100 + it!! / 5 })), shown, 160)!!; assertTrue("flach bleibt flach", flat.max() < 0.1f)
        assertNull(FlightMarks.profile(a.copy(trace = a.trace.copy(alt = a.trace.km.map { null })), shown, 160))
    }

    private fun loop(r: Double, turn: Double = 0.0) = (0..300).map { i -> val w = i * 2 * PI / 300 + turn; RouteShape.Point(50.0 + r * sin(w) / 111.2, 8.0 + r * cos(w) / 111.2 / cos(Math.toRadians(50.0))) }

    @Test fun sameWayNeedsTheSameRoads() {
        assertTrue(SameRoute.sameWay(loop(3.0), loop(3.05, 1.0))); assertFalse(SameRoute.sameWay(loop(3.0), loop(3.6))); assertFalse(SameRoute.sameWay(loop(3.0), loop(3.0).take(150))); assertFalse(SameRoute.sameWay(loop(3.0), emptyList()))
    }

    @Test fun theWayBackIsNotTheSameLap() {
        val there = (0..200).map { RouteShape.Point(50.0 + it * 0.0005, 8.0 + 0.004 * sin(it / 20.0)) }
        assertTrue(SameRoute.sameWay(there, there.reversed())); assertFalse(SameRoute.sameLap(there, there.reversed())); assertTrue(SameRoute.sameLap(there, there.filterIndexed { i, _ -> i % 3 == 0 } + there.last()))
        assertTrue(SameRoute.sameLap(loop(3.0), loop(3.03))); assertFalse("andersherum", SameRoute.sameLap(loop(3.0), loop(3.0).reversed()))
        val out = there + there.reversed(); assertTrue("Wendestrecke", SameRoute.sameLap(out, out.map { it.copy(lng = it.lng + 0.0004) }))
    }

    @Test fun lastTimeIsTheNewestEarlierRide() {
        fun g(id: String, day: String, start: Long, km: Double, type: String = "ROAD_BIKING", lat: Double = 50.0) = JSONObject().put("summaryId", id).put("activityId", id).put("activityType", type).put("local_date", day).put("startTimeInSeconds", start)
            .put("distanceInMeters", km * 1000).put("durationInSeconds", 3600).put("startingLatitudeInDegree", lat).put("startingLongitudeInDegree", 8.0)
        val now = JSONObject("""{"date":"2026-12-20","sportType":"Ride","name":"x","distanceMeters":30000,"elapsedSec":3600,"startLat":50.0,"startLon":8.0,"startTimeSec":9000000}""")
        val list = JSONObject().put("activities", JSONArray(listOf(g("alt", "2026-11-01", 100, 30.0), g("neu", "2026-12-12", 200, 31.0), g("spaeter", "2026-12-21", 9999999, 30.0), g("abends", "2026-12-20", 9100000, 30.0), g("ich", "2026-12-20", 9000000, 30.0),
            g("kurz", "2026-12-15", 300, 20.0), g("lauf", "2026-12-16", 300, 30.0, "RUNNING"), g("woanders", "2026-12-17", 300, 30.0, lat = 50.1),
            // Archiv ohne Startpunkt: bleibt im Rennen, die Strecke entscheidet
            g("archiv", "2026-10-01", 50, 30.0).apply { remove("startingLatitudeInDegree"); remove("startingLongitudeInDegree") })))
        assertEquals(8.0, SameRoute.current(now)!!.lng!!, 0.0); assertEquals(listOf("neu", "alt", "archiv"), SameRoute.before(now, list, "ich").map { it.id }); assertTrue(SameRoute.before(now, null, null).isEmpty())
    }

    @Test fun lapHeadlineIsTheTimeDifference() {
        fun h(old: Double, now: Double) = Versus(a, a, old, now, "", "", "", lap = true).headline().let { it.value + " " + it.unit + " " + it.text }
        assertEquals("−4:30 min schneller als beim letzten Mal", h(64.5, 60.0)); assertEquals("+1:05 h länger als beim letzten Mal", h(60.0, 125.0)); assertEquals("±0:02 min genauso schnell wie beim letzten Mal", h(60.0, 60.03))
    }

    @Test fun tasteIsKeptPerSport() {
        val p = ctx.getSharedPreferences("taste", 0); assertNull(ShareStudio.taste(p, "ride").style)
        ShareStudio.saveTaste(p, "ride", OverlayStyle.CARD, "poster", ShareFormat.FEED, FilmLength.SHORT); ShareStudio.saveTaste(p, "run", OverlayStyle.STICKER, null, ShareFormat.STORY, FilmLength.LONG)
        assertEquals(ShareStudio.Taste(OverlayStyle.CARD, "poster", ShareFormat.FEED, FilmLength.SHORT), ShareStudio.taste(p, "ride")); assertEquals(OverlayStyle.STICKER, ShareStudio.taste(p, "run").style)
        // Sportart ohne eigene Wahl: der zuletzt überhaupt geteilte Stil
        assertEquals(OverlayStyle.STICKER, ShareStudio.taste(p, "swim").style); assertNull(ShareStudio.taste(p, "swim").format)
    }

    @Test fun quickShareUsesTheFavourite() {
        val c = health.athletedata.app.ui.activityShareContent(JSONObject(java.io.File("src/main/assets/demo/ride_detail.json").readText()), RouteShapeTest.loop()); val p = appPrefs(ctx); p.edit().clear().commit()
        assertFalse(health.athletedata.app.ui.canShareQuick(p, c)); assertNull(health.athletedata.app.ui.quickShare(ctx, c))
        ShareStudio.saveTaste(p, c.key, OverlayStyle.CARD, "poster_light", ShareFormat.SQUARE, FilmLength.NORMAL); val (b, text) = health.athletedata.app.ui.quickShare(ctx, c)!!
        assertEquals(1080 to 1080, b.width to b.height); assertTrue(text.isNotBlank())
        ShareStudio.saveTaste(p, c.key, OverlayStyle.CARD, "gibtsnicht", ShareFormat.STORY, FilmLength.NORMAL); assertNull(health.athletedata.app.ui.quickShare(ctx, c))
        ShareStudio.saveTaste(p, c.key, OverlayStyle.STICKER, null, ShareFormat.STORY, FilmLength.NORMAL); assertTrue(Share.hasAlpha(health.athletedata.app.ui.quickShare(ctx, c)!!.first))
    }

    @Test fun lengthsStretchTheFilm() {
        for (l in FilmLength.entries) { val p = Play(a.trace, l.f); assertEquals(Play.LENGTH * l.f, p.length, 1e-9); p.seek(p.length); assertEquals(1f, p.at); assertEquals(1f, p.whole); p.seek(p.length / 2); assertTrue(p.at in 0.4f..0.8f) }
        val s = FilmLength.entries.map { l -> FlightCard.film(ctx, a.copy(route = loop(5.0), film = FilmOpts(l)), 1920).also { f -> f.play.seek(f.seconds / 2); assertEquals(0.5f, f.play.whole, 1e-3f); f.play.seek(f.seconds); assertEquals(1f, f.play.at, 0f) }.seconds }
        assertEquals(s[1] / 1.25, s[0], 1e-6); assertEquals(s[1] / 0.75, s[2], 1e-6)
        val clip = Clip(android.net.Uri.EMPTY, 7.5, android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888), false)
        assertEquals(listOf(6.0, 7.5, 7.5), FilmLength.entries.map { OverlayFilm.seconds(clip, it) })
    }

    @Test fun overlayValuesCountUp() {
        val d = OverlayData("", null, "20", "km", "Distanz", listOf("Zeit" to "1:00", "Ø Watt" to "160", "Name" to "abc"), 0); val p = Play(a.trace)
        p.seek(3.3); val m = OverlayFilm.at(d, p); assertTrue(m.big.toInt() in 5..15); assertTrue("laufender Mittelwert ${m.stats[1]}", m.stats[1].second.toInt() in 145..165); assertEquals("abc", m.stats[2].second); assertTrue(m.way in 0.2f..0.8f)
        p.seek(8.0); assertEquals(d, OverlayFilm.at(d, p))
    }
}
