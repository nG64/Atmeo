package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Rechnen hinter Video, 3D, Vergleich, Koppeltag, Strecken-Sammlung und Ringwoche (alles erfundene Daten). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareIdeaLogicTest {
    @Before fun de() { I18n.lang = "de" }
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    private val day: LocalDate = LocalDate.parse("2026-12-20")

    // ---------- Abspielen ----------

    private fun trace(watts: Int = 200, hr: Int = 140, kmh: Double = 30.0, n: Int = 120) = RideStream.parse(JSONObject().put("stream", JSONObject().put("samples", JSONArray((0 until n).map { i ->
        "t=${i * 10} ${watts}W hr$hr cad85 ${"%.1f".format(java.util.Locale.ROOT, kmh)}km/h ${"%.3f".format(java.util.Locale.ROOT, kmh / 360 * i)}km alt${100 + i}m" }))))!!

    @Test fun countKeepsTheFormatOfTheValue() {
        assertEquals("62,4", Count.at("62,4", 1f)); assertEquals("31,2", Count.at("62,4", 0.5f)); assertEquals("0,0", Count.at("62,4", 0f))
        assertEquals("1:00:00", Count.at("2:00:00", 0.5f)); assertEquals("0:30", Count.at("1:00", 0.5f)); assertEquals("621", Count.at("1.242", 0.5f).trimStart('0', '.'))
        assertEquals("–", Count.at("–", 0.5f)); assertEquals("Z2", Count.at("Z2", 0.3f))
    }

    @Test fun playRunsFromStartToTheFinishedCard() {
        val p = Play(trace())
        p.seek(0.0); assertEquals(0f, p.at); assertEquals(0f, p.rest); assertEquals(0f, p.whole)
        var last = 0f; var s = 0.0
        while (s <= Play.LENGTH) { p.seek(s); assertTrue("läuft nie zurück", p.at >= last); last = p.at; assertTrue(p.way in 0f..1f); s += 0.1 }
        p.seek(Play.LENGTH); assertEquals(1f, p.at); assertEquals(1f, p.rest); assertEquals("210", p.value("Ø Leistung", "210"))
        // Auch ohne Verlauf spielbar
        Play(null).let { it.seek(3.0); assertTrue(it.at in 0f..1f); assertNotNull(it.value("Zeit", "1:00:00")) }
    }

    // ---------- Video ----------

    @Test fun colorsBecomeVideoLevels() {
        val f = VideoMaker.Yuv(4, 4)
        fun one(c: Long): Triple<Int, Int, Int> { f.argb.fill(c.toInt()); f.convert(); return Triple(f.y[5].toInt() and 255, f.u[1].toInt() and 255, f.v[1].toInt() and 255) }
        assertEquals(Triple(16, 128, 128), one(0xFF000000)); assertEquals(Triple(235, 128, 128), one(0xFFFFFFFF))
        // BT.709, eingeschränkter Bereich: reine Farben
        fun near(want: Triple<Int, Int, Int>, got: Triple<Int, Int, Int>) = assertTrue("$want ≠ $got", abs(want.first - got.first) <= 1 && abs(want.second - got.second) <= 1 && abs(want.third - got.third) <= 1)
        near(Triple(63, 102, 240), one(0xFFFF0000)); near(Triple(173, 42, 26), one(0xFF00FF00)); near(Triple(32, 240, 118), one(0xFF0000FF))
    }

    @Test fun stripesGiveTheSameFrameAsOnePass() {
        val rnd = java.util.Random(1); val a = VideoMaker.Yuv(32, 36); val b = VideoMaker.Yuv(32, 36)
        for (i in a.argb.indices) { a.argb[i] = rnd.nextInt(); b.argb[i] = a.argb[i] }
        a.convert(); listOf(0 to 10, 10 to 20, 20 to 30, 30 to 36).forEach { (x, y) -> b.convert(x, y) }
        assertTrue(a.y.contentEquals(b.y)); assertTrue(a.u.contentEquals(b.u)); assertTrue(a.v.contentEquals(b.v))
    }

    /** Video-Bausteine legen Zeilen mit Rand und Farbpunkte verschränkt ab. */
    @Test fun planesRespectRowAndPixelDistance() {
        val src = byteArrayOf(1, 2, 3, 4, 5, 6)
        val rows = ByteBuffer.allocate(16); VideoMaker.plane(src, 3, 2, rows, 8, 1)
        assertEquals(listOf<Byte>(1, 2, 3, 0, 0, 0, 0, 0, 4, 5, 6), rows.array().take(11)); assertEquals(0, rows.position())
        val mixed = ByteBuffer.allocate(16); VideoMaker.plane(src, 3, 2, mixed, 8, 2)
        assertEquals(listOf<Byte>(1, 0, 2, 0, 3, 0, 0, 0, 4, 0, 5, 0, 6), mixed.array().take(13))
        // Letzte Zeile endet genau am letzten Punkt (NV12: V beginnt ein Byte nach U)
        VideoMaker.plane(src, 3, 2, ByteBuffer.allocate(8 + 5), 8, 2); VideoMaker.plane(src, 3, 2, ByteBuffer.allocate(8 + 3), 8, 1)
    }

    @Test fun videoSizesFitEveryPhone() {
        ShareFormat.entries.forEach { f ->
            val s = VideoMaker.sizes(f.w, f.h); assertEquals(f.w to f.h, s[0]); assertEquals(720, s[1].first); assertEquals(0, s[1].second % 16)
            assertTrue(abs(s[1].second / 720.0 - f.h.toDouble() / f.w) < 0.02)
            s.forEach { (w, h) -> assertTrue(VideoMaker.bitrate(w, h) in 2_000_000..12_000_000) }
        }
        assertEquals(240, VideoMaker.FRAMES)
    }

    // ---------- Früher und heute ----------

    private fun share(sport: String, d: RideStream.Data) = health.athletedata.app.ui.activityShareCard(JSONObject().put("activity", JSONObject().put("sportType", if (sport == "ride") "Ride" else "Run").put("name", "Runde").put("date", day.toString()).put("elapsedSec", d.duration))).copy(trace = d)
    private fun versus(sport: String, old: RideStream.Data, now: RideStream.Data) = Versus(share(sport, old), share(sport, now), old.duration / 60.0, now.duration / 60.0, "", "", "").headline()

    @Test fun versusSaysOnlyWhatTheDataShows() {
        versus("ride", trace(200, 140), trace(218, 141)).let { assertEquals("+18", it.value); assertTrue(it.text, "gleichem Puls" in it.text) }
        versus("ride", trace(200, 150), trace(210, 141)).let { assertTrue(it.text, "9 Schlägen weniger" in it.text) }
        // Mehr Puls wird nicht verschwiegen, aber auch nicht als Verbesserung verkauft
        versus("ride", trace(200, 140), trace(210, 150)).let { assertEquals("mehr Leistung", it.text) }
        versus("run", trace(0, 150, 11.0), trace(0, 150, 12.0)).let { assertEquals("s/km", it.unit); assertTrue(it.text.startsWith("schneller")) }
        versus("run", trace(0, 150, 11.0), trace(0, 142, 11.0)).let { assertEquals("−8", it.value); assertEquals("bpm", it.unit) }
        // Schlechter als früher: nur die Zeitdifferenz, keine erfundene Verbesserung
        versus("ride", trace(220, 140, 32.0), trace(200, 145, 30.0)).let { assertEquals("min", it.unit) }
    }

    @Test fun versusLabelsMatchTheDistanceInTime() {
        assertEquals("nach einem Jahr", Versus.apart(365)); assertEquals("nach einem Jahr", Versus.apart(371)); assertEquals("nach 8 Monaten", Versus.apart(243))
        assertEquals("nach 3 Wochen", Versus.apart(21)); assertEquals("nach 5 Tagen", Versus.apart(5)); assertEquals("nach 2 Jahren", Versus.apart(740)); assertEquals("nach einem Tag", Versus.apart(1))
        assertEquals("Nov 2025" to "Nov 2026", Versus.labels(LocalDate.parse("2025-11-22"), LocalDate.parse("2026-11-28")))
        val (a, b) = Versus.labels(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-28")); assertTrue(a, a.startsWith("2. Nov")); assertTrue(b, b.startsWith("28. Nov"))
        I18n.lang = "en"; assertEquals("a year later", Versus.apart(365)); assertEquals("2 Nov" to "28 Nov", Versus.labels(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-28")))
    }

    // ---------- Koppeltag ----------

    private fun part(id: String, sport: String, h: Int, m: Int, min: Int) = Bricks.part(JSONObject().put("activity", JSONObject().put("sourceActivityId", id).put("sportType", sport).put("name", id)
        .put("startTimeSec", day.atTime(h, m).atZone(zone).toEpochSecond()).put("elapsedSec", min * 60).put("distanceMeters", 10_000)))

    @Test fun brickNeedsTwoSportsCloseTogether() {
        val ride = part("rad", "Ride", 9, 0, 120)!!; val run = part("lauf", "Run", 11, 8, 40)!!
        val c = Bricks.chain(listOf(run, ride), "lauf"); assertEquals(listOf("rad", "lauf"), c.map { it.id })
        assertEquals(8, Bricks.pause(c)); assertEquals("Rad und direkt gelaufen", Bricks.title(c))
        // Zwei Stunden Pause, dieselbe Sportart oder eine doppelte Aufzeichnung sind kein Koppeltag
        assertTrue(Bricks.chain(listOf(ride, part("spät", "Run", 13, 30, 40)!!), "rad").isEmpty())
        assertTrue(Bricks.chain(listOf(ride, part("rad2", "Ride", 11, 10, 40)!!), "rad").isEmpty())
        assertTrue(Bricks.chain(listOf(ride, part("doppelt", "Run", 9, 1, 118)!!), "rad").isEmpty())
        assertTrue(Bricks.chain(listOf(ride, run), "fremd").isEmpty())
        // Schwimmen, Rad, Laufen: alle drei; Kraft zählt nicht
        val three = Bricks.chain(listOf(part("bad", "Swim", 8, 0, 45)!!, ride, run), "rad"); assertEquals(3, three.size); assertEquals("Schwimmen + Rad + Laufen", Bricks.title(three))
        assertNull(part("kraft", "Strength", 9, 0, 40)); assertNull(Bricks.part(null)); assertNull(Bricks.part(JSONObject()))
        val b = Bricks.build(c, listOf(share("ride", trace()), share("run", trace())), zone = zone)
        assertEquals("09:00" to "11:00", b.legs[0].start.padStart(5, '0') to b.legs[0].end.padStart(5, '0')); assertEquals("5,0" to "km/h", b.legs[0].pace); assertEquals("4:00" to "/km", b.legs[1].pace); assertEquals(160.0, b.minutes, 0.01)
    }

    // ---------- Alle Strecken ----------

    private fun loop(km: Double, n: Int = 400, at: Double = 0.0): List<RouteShape.Point> { val r = km / 2 / Math.PI / 111.2
        return (0..n).map { val a = 2 * Math.PI * it / n; RouteShape.Point(50 + r * (1 - cos(a)) + at, 8 + r * sin(a) / cos(Math.toRadians(50.0))) } }

    @Test fun homeNeverAppearsInTheCollection() {
        val home = RouteShape.Point(50.0, 8.0); val near = (0 until 60).map { seed ->
            val w = RouteBook.cut(loop(30.0), "einheit$seed"); assertTrue(w.isNotEmpty()); w.flatten().minOf { RouteShape.meters(it, home) } }
        assertTrue("mindestens 500 m Abstand: ${near.min()}", near.min() >= 500)
        assertTrue("unterschiedlich weit", near.max() - near.min() > 300)
        // Die Mitte der Aussparung ist nicht die Wohnung, sondern für die ganze Umgebung dieselbe Stelle
        val rnd = java.util.Random(2); val off = (0 until 400).map { val q = RouteShape.Point(47 + rnd.nextDouble() * 8, 6 + rnd.nextDouble() * 9); RouteShape.meters(q, RouteSet.field(q)) }
        assertTrue("höchstens 400 m daneben", off.max() <= 400); assertTrue("meist deutlich daneben", off.count { it > 100 } > 340)
        assertEquals(RouteSet.field(RouteShape.Point(50.0012, 8.0021)), RouteSet.field(RouteShape.Point(50.0013, 8.0020)))
        // Eine Strecke, die unterwegs noch einmal am Start vorbeikommt, wird auch dort unterbrochen
        assertTrue(RouteBook.cut(loop(20.0) + loop(20.0), "zweimal").size >= 2)
        assertTrue(RouteBook.cut(loop(1.0), "kurz").isEmpty()); assertTrue(RouteBook.cut(emptyList(), "leer").isEmpty())
    }

    @Test fun storedRoutesSurviveTheCache() {
        fun round(w: RouteBook.Way) = RouteBook.parse(JSONObject(RouteBook.toJson(w).toString()))
        val w = RouteBook.cut(loop(30.0), "x"); val back = round(RouteBook.Way(w))!!
        assertEquals(w.map { it.size }, back.parts.map { it.size }); assertTrue(back.recorded); assertTrue(RouteShape.meters(w[0][5], back.parts[0][5]) < 2)
        listOf(true, false).forEach { gps -> assertEquals(RouteBook.Way(emptyList(), gps), round(RouteBook.Way(emptyList(), gps))) }
        assertNull(RouteBook.parse(null)); assertNull(RouteBook.parse(JSONObject("{\"x\":1}")))
        // Stand bis 3.50.0: volle Strecken bleiben, leere werden noch einmal geladen
        assertEquals(1, RouteBook.parse(JSONObject("{\"w\":[\"50.1,8.1;50.2,8.2\"]}"))!!.parts.size)
        assertNull(RouteBook.parse(JSONObject("{\"w\":[]}"))); assertNull(RouteBook.parse(JSONObject("{\"w\":[\"kaputt;1,x;;2\"]}")))
    }

    @Test fun onlyClearAnswersCountAsWithoutGps() {
        fun answer(status: String, pts: List<RouteShape.Point>? = null) = JSONObject().put("status", status).apply { if (pts != null) put("stream", JSONObject().put("samples", JSONArray(pts.mapIndexed { i, p -> "t=$i pos${p.lat},${p.lng}" }))) }
        assertTrue(RouteBook.way(answer("ok", loop(30.0)), "a")!!.let { it.recorded && it.parts.isNotEmpty() })
        assertEquals("kurze Runde ums Haus", RouteBook.Way(emptyList(), true), RouteBook.way(answer("ok", loop(1.0)), "a"))
        listOf(answer("no_stream"), answer("no_data"), answer("ok", emptyList())).forEach { assertEquals(RouteBook.Way(emptyList(), false), RouteBook.way(it, "a")) }
        // Störung, Limit oder unbekannte Antwort: später noch einmal, nicht für immer „ohne GPS“
        listOf(answer("stream_unavailable"), answer("rate_limited"), JSONObject().put("text", "Too many requests"), JSONObject()).forEach { assertNull(RouteBook.way(it, "a")) }
    }

    // ---------- Vom Server gekürzte Listen ----------

    /** Verhält sich wie der Server: neueste zuerst, höchstens [max] Zeilen, Rest mit Hinweis weggelassen. */
    private class Cutting(val days: List<LocalDate>, val max: Int, val asc: Boolean = false, val note: Boolean = true) {
        val asked = mutableListOf<Pair<String, String>>()
        fun answer(a: JSONObject, list: String, day: String, start: String, end: String): JSONObject {
            val to = a.optString(end).ifBlank { days.max().toString() }; val from = a.optString(start).ifBlank { LocalDate.parse(to).minusDays(a.optInt("days") - 1L).toString() }; asked += from to to
            val hit = days.withIndex().filter { it.value.toString() in from..to }.let { l -> if (asc) l.sortedBy { it.value } else l.sortedByDescending { it.value } }
            return JSONObject().put(list, JSONArray(hit.take(max).map { JSONObject().put("id", it.index).put(day, it.value.toString()) })).apply {
                if (hit.size > max) if (note) put("result_truncated", "Cut from 41555 to fit 24000 chars: the last ${hit.size - max} of ${hit.size} items in `$list` were left out whole") else put("count", hit.size) else if (!note) put("count", hit.size) }
        }
    }
    private fun ids(o: JSONObject, list: String) = o.getJSONArray(list).objects().map { it.getInt("id") }
    private fun arg(vararg p: Pair<String, Any>) = JSONObject().apply { p.forEach { (k, v) -> put(k, v) } }

    @Test fun cutListsAreCompleted() = kotlinx.coroutines.runBlocking {
        val rnd = java.util.Random(5); val days = List(230) { day.minusDays(rnd.nextInt(340).toLong()) }
        val a = arg("start_date" to day.minusDays(364).toString(), "end_date" to day.toString(), "limit" to 500)
        val g = Cutting(days, 16); fun ask(x: JSONObject) = g.answer(x, "activities", "local_date", "start_date", "end_date")
        val o = Whole.complete("garmin_get_activities", a, ask(a), ::ask)
        assertEquals(days.indices.toList(), ids(o, "activities").sorted()); assertFalse(o.has("result_truncated")); assertTrue("${g.asked.size} Anfragen", g.asked.size in 14..30)
        // Einheiten-Liste: 60 Zeilen, dafür mit Gesamtzahl
        val b = arg("view" to "sessions", "start" to day.minusDays(364).toString(), "end" to day.toString()); val s = Cutting(days, 60, note = false); fun more(x: JSONObject) = s.answer(x, "sessions", "date", "start", "end")
        assertEquals(days.indices.toList(), ids(Whole.complete("analyze_pattern", b, more(b), ::more), "sessions").sorted()); assertEquals(4, s.asked.size)
        // Schlaf fragt nur nach „30 Nächten“
        val c = arg("days" to 30, "end" to day.toString()); val n = Cutting((0L..40L).map { day.minusDays(it) }, 29); fun nights(x: JSONObject) = n.answer(x, "nights", "date", "start", "end")
        assertEquals((0..29).toList(), ids(Whole.complete("get_sleep", c, nights(c), ::nights), "nights"))
        // Der Plan ist aufsteigend sortiert
        val p = arg("start_date" to day.toString(), "end_date" to day.plusDays(120).toString()); val w = Cutting((0L..60L).map { day.plusDays(it / 2) }, 13, asc = true); fun plan(x: JSONObject) = w.answer(x, "sessions", "date", "start_date", "end_date")
        assertEquals((0..60).toList(), ids(Whole.complete("get_planned_workouts", p, plan(p), ::plan), "sessions"))
    }

    @Test fun completingEndsAndLeavesOthersAlone() = kotlinx.coroutines.runBlocking {
        // Ein Tag mit mehr Zeilen, als in eine Antwort passen: kein endloses Nachladen
        val days = List(9) { day } + List(3) { day.minusDays(2) }; val g = Cutting(days, 4); fun ask(x: JSONObject) = g.answer(x, "activities", "local_date", "start_date", "end_date")
        val a = arg("start_date" to day.minusDays(9).toString(), "end_date" to day.toString())
        assertEquals(listOf(0, 1, 2, 3, 9, 10, 11), ids(Whole.complete("garmin_get_activities", a, ask(a), ::ask), "activities")); assertEquals(2, g.asked.size)
        val full = arg("activities" to JSONArray().put(JSONObject()), "count" to 1)
        assertSame(full, Whole.complete("garmin_get_activities", a, full) { error("nicht nötig") })
        assertSame(full, Whole.complete("get_readiness_today", a, full.put("result_truncated", "`activities`")) { error("andere Werkzeuge bleiben, wie sie sind") }); full.remove("result_truncated")
        // Fehler beim Nachladen: lieber eine Meldung als eine halbe Liste
        assertThrows(McpException::class.java) { kotlinx.coroutines.runBlocking { Whole.complete("garmin_get_activities", a, Cutting(List(9) { day.minusDays(it.toLong()) }, 4).answer(a, "activities", "local_date", "start_date", "end_date")) { throw McpException("Serverfehler") } } }
        Unit
    }

    /** Garmin schickt neue Einheiten und Archiv-Einheiten mit verschiedenen Feldnamen. */
    private fun fresh(id: String, d: String, type: String, km: Double) = JSONObject().put("activityId", id).put("activityName", "Abendrunde").put("activityType", type).put("local_date", d)
        .put("distanceInMeters", km * 1000).put("durationInSeconds", km * 150).put("totalElevationGainInMeters", 100)
    private fun archive(id: String, d: String, type: String, km: Double) = JSONObject().put("activityId", id).put("source_activity_id", id).put("activity_name", "Abendrunde").put("sport", type).put("local_date", d)
        .put("source_detail", "normalized_store").put("distanceInMeters", km * 1000).put("durationInSeconds", km * 150)

    @Test fun bothGarminFormatsAreRead() {
        val l = JSONObject().put("activities", JSONArray().put(fresh("1", "2026-12-18", "GRAVEL_CYCLING", 30.0)).put(archive("2", "2026-08-02", "Ride", 30.5)).put(archive("3", "2026-07-02", "Run", 9.0))
            .put(fresh("4", "2026-12-10", "INDOOR_CYCLING", 30.0)).put(fresh("5", "2026-12-11", "VIRTUAL_RIDE", 30.0)).put(fresh("6", "2026-12-12", "LAP_SWIMMING", 2.4)).put(archive("7", "2026-06-02", "Ride", 1.1)).put(archive("8", "2026-06-03", "Ride", 90.0).put("activity_name", "ROUVY - Musterrunde")).put(JSONObject()))
        val i = RouteBook.items(l); assertEquals(listOf("1", "2", "3"), i.map { it.id }); assertEquals(listOf("ride", "ride", "run"), i.map { it.sport })
        val all = RouteBook.items(l, true); assertEquals(setOf("1", "2", "3", "4", "5", "8"), all.map { it.id }.toSet()); assertEquals(setOf("4", "5", "8"), all.filter { it.indoor }.map { it.id }.toSet())
        // Dieselbe Fahrt kam schon über Garmin; neu ist nur, was dort fehlt
        fun app(id: String, d: String, km: Double) = JSONObject().put("sourceActivityId", id).put("date", d).put("sportType", "Ride").put("name", "Musterrunde").put("distanceMeters", km * 1000).put("durationSec", 9000)
        val more = RouteBook.ofApp(JSONObject().put("activities", JSONArray().put(app("r1", "2026-06-03", 90.0)).put(app("r2", "2026-06-05", 100.0)).put(app("r3", "2026-06-06", 0.3))), "rouvy", all)
        assertEquals(listOf("r2"), more.map { it.id }); assertTrue(more.single().indoor); assertEquals("rouvy", more.single().source); assertTrue(RouteBook.ofApp(JSONObject().put("message", "nicht verbunden"), "zwift", all).isEmpty())
        // Lieblingsstrecken: nur zusammen sind es drei Fahrten
        val r = Progress.routes(JSONObject().put("activities", JSONArray().put(fresh("1", "2026-12-18", "ROAD_BIKING", 30.0)).put(archive("2", "2026-08-02", "Ride", 30.5)).put(archive("3", "2026-07-02", "Ride", 29.6))))
        assertEquals("Abendrunde", r.single().name); assertEquals(3, r.single().rides.size)
        // Gleiche Runde vor einem Jahr: Archiv ohne Startpunkt, gleicher Name
        val now = JSONObject().put("date", "2026-12-18").put("sportType", "Ride").put("name", "Abendrunde").put("distanceMeters", 30_000).put("elapsedSec", 4500).put("startLat", 50.0).put("startLon", 8.0)
        assertEquals(LocalDate.parse("2025-12-14"), SameRoute.find(now, JSONObject().put("activities", JSONArray().put(archive("9", "2025-12-14", "Ride", 30.2))))?.then?.date)
        assertNull(SameRoute.find(now, JSONObject().put("activities", JSONArray().put(archive("9", "2025-12-14", "Run", 30.2)))))
    }

    @Test fun withoutGarminTheDayDetailsAreUsed() {
        val s = JSONObject().put("sessions", JSONArray().put(JSONObject().put("date", "2026-12-20").put("sport", "ride").put("distance", "42.1 km")).put(JSONObject().put("date", "2026-12-20").put("sport", "run").put("distance", "8.0 km"))
            .put(JSONObject().put("date", "2026-12-19").put("sport", "swim").put("distance", "2.0 km")).put(JSONObject().put("date", "2026-12-18").put("sport", "strength")))
        assertEquals(listOf(day), RouteBook.days(s))
        val d = JSONObject().put("activity", JSONObject().put("sourceActivityId", "a").put("source", "strava").put("sportType", "Ride").put("name", "Tour").put("distanceMeters", 42_100).put("elapsedSec", 5400).put("elevationGainM", 300))
            .put("other_activities_on_date", JSONArray().put(JSONObject().put("source_activity_id", "b").put("source", "strava").put("sport_type", "Run").put("name", "Lauf").put("distance_display", "8.0km")).put(JSONObject().put("source_activity_id", "c").put("sport_type", "Strength")))
        assertEquals(listOf("a" to 42.1, "b" to 8.0), RouteBook.ofDay(d, day).map { it.id to it.km }); assertTrue(RouteBook.ofDay(JSONObject(), day).isEmpty())
    }

    /** Rolle zählt nur mit Strecke und gilt sonst nicht als fehlend. */
    @Test fun indoorCountsOnlyWithARoute() {
        val items = listOf(RouteBook.Item("1", null, day, "ride", "A", 60.0, 7200.0, 500.0), RouteBook.Item("2", null, day, "ride", "Rolle mit", 90.0, 9000.0, 0.0, true), RouteBook.Item("3", null, day, "ride", "Rolle ohne", 30.0, 3600.0, 0.0, true))
        val s = RouteBook.State(RouteBook.Span.YEAR, items, mapOf("1" to listOf(loop(60.0)), "2" to listOf(loop(90.0)), "3" to emptyList()), setOf("3"))
        assertEquals(0, s.missing); assertEquals(0, s.close); assertFalse(s.busy); assertEquals(150.0, RouteBook.set(s, null, day)!!.km, 0.01)
    }

    @Test fun routeSetCountsEverySessionOutside() {
        val items = listOf(RouteBook.Item("1", null, day, "ride", "A", 60.0, 7200.0, 500.0), RouteBook.Item("2", null, day, "run", "B", 10.0, 3000.0, 60.0), RouteBook.Item("3", null, day, "ride", "Rolle", 30.0, 3600.0, 0.0))
        val s = RouteBook.State(RouteBook.Span.YEAR, items, mapOf("1" to listOf(loop(60.0)), "2" to listOf(loop(10.0)), "3" to emptyList()))
        assertFalse(s.busy); assertEquals(listOf("ride", "run"), RouteBook.sports(s))
        val all = RouteBook.set(s, null, day)!!; assertEquals("auch ohne Strecke", 100.0, all.km, 0.01); assertEquals("2026", all.period); assertEquals(listOf("ride", "run"), all.keys)
        assertEquals(listOf("2", "1", "560", "60"), all.stats.map { it.value }); assertEquals("Fahrten", all.stats[0].unit)
        assertEquals(10.0, RouteBook.set(s, "run", day)!!.km, 0.01); assertTrue(RouteBook.set(s, "run", day)!!.keys.isEmpty())
        assertEquals("ausgeblendet", 40.0, RouteBook.set(s, null, day) { it.id == "1" }!!.km, 0.01); assertNull(RouteBook.set(RouteBook.State(), null, day))
        assertEquals("Meine Runden", all.titled("Meine Runden").title); assertEquals(all.title, all.titled(" ").title)
        // Ohne Aufzeichnung vor September: Gezählt wird trotzdem das ganze Jahr
        val old = items + RouteBook.Item("4", null, LocalDate.parse("2026-03-01"), "ride", "Früher", 80.0, 9000.0, 0.0); val sep = items.map { if (it.id == "1") it.copy(date = LocalDate.parse("2026-09-15")) else it }
        val late = RouteBook.State(RouteBook.Span.YEAR, sep + old.last(), s.ways + ("4" to emptyList()), setOf("4")); assertEquals(1, late.missing); assertEquals(1, late.close)
        RouteBook.set(late, null, day)!!.let { assertEquals("Mein Jahr auf der Straße", it.title); assertEquals("2026", it.period); assertEquals(180.0, it.km, 0.01) }
        assertEquals("2026", RouteBook.set(late.copy(none = emptySet()), null, day)!!.period)
        // Weit weg: zählt bei den Zahlen, ist aber nicht im Bild
        val away = RouteBook.State(RouteBook.Span.YEAR, items, mapOf("1" to listOf(loop(60.0)), "2" to listOf(loop(10.0)), "3" to listOf(loop(30.0, at = 3.0))))
        RouteBook.set(away, null, day)!!.let { assertEquals(1, it.away); assertEquals(100.0, it.km, 0.01); assertEquals(2, it.picture(1080f, 900f, 40f).size) }
        // Noch nicht geladene Strecken: beschäftigt, aber das Bild wächst schon
        assertTrue(s.copy(ways = mapOf("1" to listOf(loop(60.0)))).busy)
    }

    @Test fun periodsCoverEveryDayOnce() {
        assertEquals(LocalDate.parse("2026-01-01") to day, RouteBook.range(RouteBook.Span.YEAR, day))
        // Im Januar zeigt „Jahr“ noch das abgelaufene
        assertEquals(LocalDate.parse("2026-01-01") to LocalDate.parse("2026-12-31"), RouteBook.range(RouteBook.Span.YEAR, LocalDate.parse("2027-01-09")))
        RouteBook.Span.entries.forEach { sp -> val (a, b) = RouteBook.range(sp, day); val c = RouteBook.chunks(a, b)
            val days = c.flatMap { (x, y) -> generateSequence(x) { it.plusDays(1) }.takeWhile { it <= y } }
            assertEquals("$sp", days.size, days.toSet().size); assertEquals("$sp", java.time.temporal.ChronoUnit.DAYS.between(a, b) + 1, days.size.toLong()) }
    }

    // ---------- Tagesring: vergangene Tage ----------

    @Test fun pastDaysAreKeptAndHiddenOnesLeftOut() {
        val d = JSONObject().put("activity", part("a", "Ride", 7, 10, 60)!!.json.getJSONObject("activity").put("date", day.toString()))
            .put("other_activities_on_date", JSONArray().put(JSONObject().put("source_activity_id", "b")))
        val l = RingDays.items(d, mapOf("b" to JSONObject().put("activity", part("b", "Run", 18, 0, 30)!!.json.getJSONObject("activity").put("date", day.toString()))), day, zone)
        assertEquals(listOf("a", "b"), l.map { it.id }); assertEquals(listOf(430, 1080), l.map { it.from })
        assertEquals(l, RingDays.parse(JSONObject(RingDays.toJson(l).toString())))
        assertNull(RingDays.parse(null)); assertTrue(RingDays.parse(JSONObject("{\"items\":[{\"from\":-5,\"min\":10},{\"from\":10}]}"))!!.isEmpty())
        val night = JSONObject().put("bedtime", "22:50").put("wake_time", "06:20").put("asleep_min", 430)
        val r = RingDays.day(day, l, night) { it.id == "b" }; assertEquals(60, r.trained); assertEquals(1, r.done.size); assertEquals(430.0, r.asleep!!, 0.0); assertNotNull(r.sleep)
        assertTrue(RingDays.day(day, emptyList(), null).let { it.sleep == null && it.done.isEmpty() })
    }

    @Test fun oldDaysAreNotFetchedAgain() {
        fun ms(s: String) = java.time.LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
        val now = ms("2026-12-24T09:00:00")
        assertTrue("zwei Tage später gespeichert: gilt für immer", RingDays.fresh(day, ms("2026-12-22T00:30:00"), now, zone))
        assertFalse("am selben Abend gespeichert: kann noch etwas nachkommen", RingDays.fresh(day, ms("2026-12-20T20:00:00"), now, zone))
        assertTrue("gerade erst geholt", RingDays.fresh(day, ms("2026-12-24T07:00:00"), now, zone))
    }

    // ---------- Demo ----------

    @Test fun demoHasRoutesRingsAndABrick() {
        val today = LocalDate.parse("2027-03-10"); val demo = Demo({ File("src/main/assets/demo/$it").readText() }, { today }, {})
        fun call(n: String, a: JSONObject) = JSONObject(demo.respond(n, a))
        val items = RouteBook.items(call("garmin_get_activities", JSONObject().put("start_date", "2026-12-11").put("end_date", "2027-03-10").put("limit", 500)))
        assertTrue("${items.size}", items.size > 30); assertEquals(setOf("ride", "run"), items.map { it.sport }.toSet())
        items.take(12).forEach { i -> val p = RouteShape.parse(call("get_activity_stream", JSONObject().put("source_activity_id", i.id).put("channels", "lat,lng"))); assertTrue(i.name, RouteBook.cut(p, i.id).isNotEmpty()) }
        // Vergangene Tage haben Uhrzeiten, die nicht übereinanderliegen
        var brick = false
        (1L..28L).forEach { n -> val d = today.minusDays(n); val x = call("get_activity_detail", JSONObject().put("date", d.toString()))
            val det = x.optJSONArray("other_activities_on_date").objects().associate { o -> o.getString("source_activity_id").let { it to call("get_activity_detail", JSONObject().put("source_activity_id", it)) } }
            val l = RingDays.items(x, det, d); if (x.has("activity")) assertEquals("$d", 1 + det.size, l.size)
            l.sortedBy { it.from }.zipWithNext { a, b -> assertTrue("$d ${a.name}/${b.name}", a.from + a.minutes <= b.from) }
            val parts = (listOf(x) + det.values).mapNotNull { Bricks.part(it) }; parts.firstOrNull()?.let { if (Bricks.chain(parts, it.id).size >= 2) brick = true } }
        assertTrue("Koppeltag in den letzten vier Wochen", brick)
    }

    private fun filmYear(n: Int, races: Map<LocalDate, String> = emptyMap(), of: (Int) -> LocalDate = { LocalDate.of(2026, 1, 1).plusDays(it * 360L / n) }): YearFilm.Year {
        val way = listOf(RouteShape.Point(51.0, 7.0), RouteShape.Point(51.01, 7.0), RouteShape.Point(51.01, 7.02))
        return YearFilm.Year("2026", List(n) { i -> YearFilm.Leg(of(i), if (i % 3 == 0) "run" else "ride", 20.0 + i % 90, 60.0, 100.0, way) }, races)
    }

    /** Jahresfilm: Alles kommt nur näher, das Knäuel weicht nie zurück; auch das ganze Jahr am Schluss wächst nur. */
    @Test fun yearFilmOnlyFliesForward() {
        for (n in listOf(3, 25, 132, 400)) for (f in listOf(0.75, 1.0, 4 / 3.0)) {
            val run = YearFilm.Run(filmYear(n), f); val was = DoubleArray(n) { Double.MAX_VALUE }; var goal = 0.0; var s = 0.0
            while (s <= run.total) { run.seek(s); for (i in 0 until n) { val d = run.depth(i); assertTrue("n=$n i=$i s=$s: $d > ${was[i]}", d <= was[i] + 1e-9); was[i] = d }; assertTrue("Schluss s=$s", run.goal >= goal - 1e-12); goal = run.goal; s += 1 / 30.0 }
            run.seek(0.0); assertTrue("Knäuel anfangs weit weg", run.depth(0) > 3.0)
            run.seek(run.total); assertEquals("Größe im Schlussbild", 0.74, run.goal, 1e-6); assertTrue("letzte Strecke hängt nicht mehr im Bild", run.depth(n - 1) < -0.86)
        }
    }

    /** Der Flug bleibt nie stehen und reißt nie los: Von Bild zu Bild ändert sich das Tempo nur wenig, auch vor und nach Höhepunkten. */
    @Test fun yearFilmNeverStopsOrJerks() {
        for (n in listOf(12, 40, 154, 400)) for (f in listOf(0.75, 1.0, 4 / 3.0)) {
            val run = YearFilm.Run(filmYear(n, mapOf(LocalDate.of(2026, 7, 1).let { d -> filmYear(n).legs.first { it.date >= d }.date } to "Langdistanz Musterstadt")), f); assertTrue("n=$n", run.y.marks.size >= 2)
            val z = generateSequence(3.0) { it + 1 / 30.0 }.takeWhile { it < run.end }.map { run.seek(it); run.z / run.near }.toList(); val v = z.zipWithNext { a, b -> (b - a) * 30 }; val top = v.max()
            assertTrue("n=$n f=$f steht: ${v.min()}", v.min() > 0.02); assertTrue("n=$n f=$f rast: $top statt ${run.pace}", top < run.pace * 1.5)
            val jerk = v.zipWithNext { a, b -> kotlin.math.abs(b - a) }.max(); assertTrue("n=$n f=$f ruckt: $jerk bei $top", jerk < top * 0.06)
        }
    }

    /** Am Höhepunkt fährt der Punkt die Strecke ganz ab, während sie nah ist; gezählt wird nur vorwärts, von null bis alles. */
    @Test fun yearFilmRidesItsHighlights() {
        val y = filmYear(154, mapOf(LocalDate.of(2026, 12, 26) to "Langdistanz Musterstadt")) { if (it == 153) LocalDate.of(2026, 12, 26) else LocalDate.of(2026, 1, 1).plusDays(it * 2L) }; val run = YearFilm.Run(y, 1.0); assertEquals("Rennen als letzte Einheit", 153, y.marks.last().leg)
        fun sum() = y.legs.indices.sumOf { y.legs[it].km * run.share(it) }
        run.seek(0.0); assertEquals(0.0, sum(), 1e-6); var was = 0.0; var s = 0.0; val seen = HashSet<Int>()
        while (s <= run.total) { run.seek(s); val km = sum(); assertTrue("s=$s zählt zurück", km >= was - 1e-6); was = km
            y.marks.forEachIndexed { k, m -> val l = run.lap(k); if (l > 0f && l < 1f) { seen += k; assertTrue("Punkt noch nicht da: ${run.ride(k)}", run.ride(k) > 0.99f); assertEquals("s=$s Höhepunkt $k", 0.0, run.depth(m.leg), 0.12); assertTrue(run.focus(m) > 0.6f) } }; s += 1 / 30.0 }
        assertEquals(y.marks.indices.toSet(), seen); assertEquals(y.legs.sumOf { it.km }, was, 1e-6)
    }

    /** Die Farbe der Spur geht zwischen den Sportarten weich über, statt bei jeder Einheit umzuspringen. */
    @Test fun yearFilmColorDoesNotFlicker() {
        val run = YearFilm.Run(filmYear(154), 1.0); var was = -1; var s = 0.0
        while (s <= run.total) { run.seek(s); val c = run.tone { if (it == "run") 0xFFFF0000.toInt() else 0xFF00FF00.toInt() } shr 16 and 255; if (was >= 0) assertTrue("s=$s: $was → $c", kotlin.math.abs(c - was) < 40); was = c; s += 1 / 30.0 }
    }

    private fun leg(day: String, sport: String, km: Double, min: Double = km * 3, up: Double = 50.0, seen: Boolean = true) = YearFilm.Leg(LocalDate.parse(day), sport, km, min, up, if (seen) loop(km) else emptyList())

    /** Höhepunkte: Rennen mit Namen zuerst, und „Längste“ oder „Erste“ nur, wenn keine Einheit ohne Strecke dagegen spricht. */
    @Test fun yearFilmHighlightsAreTrue() {
        val rides = List(40) { leg("2026-0${1 + it / 10}-${10 + it % 10}", "ride", 30.0 + it % 7) } + leg("2026-02-25", "ride", 113.0) + leg("2026-06-20", "ride", 140.0) + leg("2026-08-02", "ride", 90.0)
        val race = mapOf(LocalDate.parse("2026-08-02") to "Musterstadt-Triathlon")
        fun titles(unseen: List<YearFilm.Leg> = emptyList(), firsts: Boolean = true) = YearFilm.Year("2026", rides, race, unseen = unseen, firsts = firsts).marks.map { it.title }
        assertEquals(listOf("Erste 100 km", "Längste Fahrt", "Musterstadt-Triathlon"), titles())
        assertEquals("weitere Fahrt ohne Strecke", listOf("Erste 100 km", "Musterstadt-Triathlon"), titles(listOf(leg("2026-07-01", "ride", 150.0, seen = false))))
        assertEquals("frühere 100 km ohne Strecke", listOf("Längste Fahrt", "Musterstadt-Triathlon"), titles(listOf(leg("2026-01-05", "ride", 101.0, seen = false))))
        assertEquals("nicht ab Jahresanfang", listOf("Längste Fahrt", "Musterstadt-Triathlon"), titles(firsts = false))
        val y = YearFilm.Year("2026", rides, race); assertTrue(y.named); assertEquals("Rennen", y.marks.last().facts.last()); assertEquals(0, y.marks.last().tint); assertFalse(YearFilm.Year("2026", rides).named)
    }

    /** Der Film zählt dieselben Einheiten wie das Bild, auch die ohne Strecke. */
    @Test fun yearFilmMatchesThePicture() {
        val today = LocalDate.parse("2026-12-20"); val items = List(8) { RouteBook.Item("$it", null, LocalDate.parse("2026-0${it + 2}-10"), "ride", "Runde", 40.0 + it, 5400.0, 300.0) }; val ways = items.associate { it.id to listOf(loop(it.km)) }
        val s = RouteBook.State(RouteBook.Span.YEAR, items, ways, races = mapOf(LocalDate.parse("2026-06-10") to "Musterstadt-Rundfahrt"))
        val y = RouteBook.set(s, null, today)!!.year!!; assertEquals("2026", y.title); assertEquals("Mein Jahr im Sport", y.caption); assertEquals(items.sumOf { it.km }, y.legs.sumOf { it.km }, 0.01); assertEquals(90.0, y.legs[0].minutes, 0.01); assertTrue(y.named)
        val first = items.take(3).map { it.id }.toSet(); val late = s.copy(ways = ways.mapValues { (k, v) -> if (k in first) emptyList() else v }, none = first)
        RouteBook.set(late, null, today)!!.let { val y2 = it.year!!; assertEquals("Mein Jahr im Sport", y2.caption); assertEquals(items.sumOf { i -> i.km }, it.km, 0.01); assertEquals(5, y2.legs.size); assertEquals(3, y2.unseen.size); assertEquals(it.km, (y2.legs + y2.unseen).sumOf { l -> l.km }, 0.01) }
        assertEquals("Streckenfilm", RouteBook.set(s.copy(span = RouteBook.Span.QUARTER), null, today)!!.year!!.name)
        assertNull("zu wenige", RouteBook.set(s.copy(items = items.take(4)), null, today)!!.year); assertEquals("Eigener Titel", RouteBook.set(s, null, today)!!.titled("Eigener Titel").let { assertNotNull(it.year); it.title })
    }

    /** Vergangene Rennen bleiben bekannt; ein verschobenes hinterlässt keinen falschen Tag. */
    @Test fun raceNamesAreRemembered() {
        val p = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("rennen", 0); val today = LocalDate.parse("2026-06-01"); fun d(s: String) = LocalDate.parse(s)
        SeasonHistory.rememberRaces(p, listOf(Race("Sprint Musterstadt", d("2026-05-10"), "B", null), Race("Langdistanz Musterstadt", d("2026-07-05"), "A", null), Race("Volkslauf", d("2026-07-05"), "C", null), Race("", d("2026-04-01"), "C", null)), today)
        assertEquals(mapOf(d("2026-05-10") to "Sprint Musterstadt", d("2026-07-05") to "Langdistanz Musterstadt"), SeasonHistory.races(p))
        SeasonHistory.rememberRaces(p, listOf(Race("Langdistanz Musterstadt", d("2026-07-12"), "A", null)), today)
        assertEquals(setOf(d("2026-05-10"), d("2026-07-12")), SeasonHistory.races(p).keys)
        SeasonHistory.rememberRaces(p, emptyList(), d("2026-08-01")); assertEquals(setOf(d("2026-05-10"), d("2026-07-12")), SeasonHistory.races(p).keys)
        SeasonHistory.forgetRaces(p); assertTrue(SeasonHistory.races(p).isEmpty())
    }

    /** Weniger Punkte für die Ferne: Die Form bleibt, Anfang und Ende auch. */
    @Test fun thinKeepsTheShape() {
        val p = List(400) { val a = it / 399.0 * 6; (Math.cos(a) * 0.5).toFloat() to (Math.sin(a) * 0.5).toFloat() }; val q = YearFilm.thin(p, 0.0024f)
        assertTrue("${q.size}", q.size in 12..60); assertEquals(p.first(), q.first()); assertEquals(p.last(), q.last())
        val worst = p.maxOf { (x, y) -> q.zipWithNext().minOf { (a, b) -> val dx = b.first - a.first; val dy = b.second - a.second; val f = (((x - a.first) * dx + (y - a.second) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f); Math.hypot((x - a.first - f * dx).toDouble(), (y - a.second - f * dy).toDouble()) } }
        assertTrue("$worst", worst <= 0.0025); val same = List(5) { 0.1f to 0.1f }; assertEquals(2, YearFilm.thin(same, 0.001f).size)
    }
}
