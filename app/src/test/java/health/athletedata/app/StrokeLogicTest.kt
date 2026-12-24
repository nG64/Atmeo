package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Rechnen hinter den gezeichneten Seiten: Tagesring, Nachtverlauf, Tagebuch, kleine Bilder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StrokeLogicTest {
    @Before fun setUp() { I18n.lang = "de" }
    private val day: LocalDate = LocalDate.parse("2026-12-23") // Mittwoch
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")

    // ---------- Tagesring ----------

    @Test fun sleepArcRunsOverMidnight() {
        val a = DayRing.sleep(JSONObject().put("bedtime", "23:20").put("wake_time", "06:10"))!!
        assertEquals(410, a.minutes); assertEquals(370, a.to)
        assertTrue(a.covers(23 * 60 + 30)); assertTrue(a.covers(0)); assertTrue(a.covers(6 * 60)); assertFalse(a.covers(6 * 60 + 10)); assertFalse(a.covers(12 * 60))
        // Bettzeit nach Mitternacht, unvollständige und unsinnige Nächte
        assertEquals(60, DayRing.sleep(JSONObject().put("bedtime", "01:00").put("wake_time", "07:30"))!!.from)
        assertNull(DayRing.sleep(null)); assertNull(DayRing.sleep(JSONObject().put("bedtime", "23:20")))
        assertNull(DayRing.sleep(JSONObject().put("bedtime", "25:99").put("wake_time", "x"))); assertNull(DayRing.sleep(JSONObject().put("bedtime", "7:00").put("wake_time", "7:00")))
    }

    private fun act(id: String, h: Int, min: Int, d: LocalDate = day) = JSONObject().put("sourceActivityId", id).put("name", "Einheit $id").put("date", d.toString())
        .put("sportType", "Run").put("startTimeSec", d.atTime(h, 0).atZone(zone).toEpochSecond()).put("elapsedSec", min * 60)

    @Test fun doneSessionsComeFromDetails() {
        val j = JSONObject().put("activity", act("b", 17, 60)).put("other_activities_on_date", JSONArray()
            .put(JSONObject().put("source_activity_id", "a")).put(JSONObject().put("source_activity_id", "fehlt")))
        val details = mapOf("a" to JSONObject().put("activity", act("a", 7, 30)))
        val l = DayRing.done(j, details, day, zone = zone)
        assertEquals(listOf(420, 1020), l.map { it.from }); assertEquals(listOf(30, 60), l.map { it.minutes })
        // Ausgeblendete Einheiten und Einheiten von gestern erscheinen nicht
        assertEquals(listOf("Einheit b"), DayRing.done(j, details, day, { id, _ -> id == "a" }, zone).map { it.title })
        assertTrue(DayRing.done(JSONObject().put("activity", act("c", 9, 30, day.minusDays(1))), emptyMap(), day, zone = zone).isEmpty())
        assertTrue(DayRing.done(null, emptyMap(), day, zone = zone).isEmpty())
        // Rouvy und Hevy: „elapsedSec“ ist leer, die Dauer steht nur als Text da
        fun rouvy(text: String?) = JSONObject().put("activity", act("d", 9, 30, day).put("elapsedSec", JSONObject.NULL).put("durationDisplay", text ?: JSONObject.NULL))
        assertEquals(125, DayRing.done(rouvy("2h05m10s"), emptyMap(), day, zone = zone).single().minutes)
        assertEquals("unbekannt: nur ein Strich", 1, DayRing.done(rouvy(null), emptyMap(), day, zone = zone).single().minutes)
    }

    private fun plan(vararg s: Triple<String, Int, String>, status: String = "planned") = JSONObject().put("sessions", JSONArray().apply {
        s.forEach { (sport, min, title) -> put(JSONObject().put("date", day.toString()).put("status", status).put("sport", sport).put("targetDurationMin", min).put("title", title)) } })
    private fun event(from: String, to: String, plan: Boolean = false) = JSONObject().put("summary", "Termin").put("planMirror", plan)
        .put("start", JSONObject().put("dateTime", "${day}T$from:00+01:00")).put("end", JSONObject().put("dateTime", "${day}T$to:00+01:00"))
    private fun cal(vararg e: JSONObject) = JSONObject().put("items", JSONArray(e.toList()))

    @Test fun suggestionAvoidsAppointments() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
        val p = plan(Triple("Run", 50, "Lauf"))
        assertEquals(17 * 60, DayRing.open(p, null, emptyMap(), day, 8 * 60).single().start)
        // Termin von 16:30 bis 18:15: danach ist näher an 17 Uhr als davor? 15:40 (80 min davor) gegen 18:15 (75 min danach)
        assertEquals(18 * 60 + 15, DayRing.open(p, cal(event("16:30", "18:15")), emptyMap(), day, 8 * 60).single().start)
        // Der gespiegelte Plan-Eintrag blockiert nicht
        assertEquals(17 * 60, DayRing.open(p, cal(event("16:30", "18:15", plan = true)), emptyMap(), day, 8 * 60).single().start)
        // Abends gilt die Uhrzeit, spät am Tag passt nichts mehr
        assertEquals(19 * 60 + 15, DayRing.open(p, null, emptyMap(), day, 19 * 60 + 3).single().start)
        assertNull(DayRing.open(p, null, emptyMap(), day, 21 * 60).single().start)
        assertNull(DayRing.open(p, null, emptyMap(), day, 23 * 60 + 58).single().start)
        // Erledigtes und Ruhetage sind nicht offen
        assertTrue(DayRing.open(plan(Triple("Run", 50, "Lauf"), status = "completed"), null, emptyMap(), day, 480).isEmpty())
        assertTrue(DayRing.open(plan(Triple("Rest", 0, "Ruhetag")), null, emptyMap(), day, 480).isEmpty())
    }

    @Test fun twoSessionsDoNotOverlap() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
        val l = DayRing.open(plan(Triple("Bike", 90, "Rad"), Triple("Strength", 45, "Kraft")), null, emptyMap(), day, 8 * 60)
        val (a, b) = l.map { it.start!! to it.start!! + it.minutes }.sortedBy { it.first }
        assertTrue("$a $b", b.first - a.second >= 45)
    }

    @Test fun swimNeedsPoolTimes() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
        val p = plan(Triple("Swim", 45, "Schwimmen")); val pool = mapOf(3 to Pool.Day(true, "6:30-8:30, 19:00-21:00"), 4 to Pool.Day(true, "6:30-8:30"))
        assertEquals(19 * 60, DayRing.open(p, null, pool, day, 5 * 60).single().start)
        assertNull(DayRing.open(p, null, mapOf(4 to Pool.Day(true, "6:30-8:30")), day, 5 * 60).single().start)
    }

    // ---------- Nacht ----------

    private fun rec(vararg s: Triple<String, Long, Long>) = JSONObject().put("sleepLevelsMap", JSONObject().apply {
        s.groupBy { it.first }.forEach { (k, l) -> put(k, JSONArray(l.map { JSONObject().put("startTimeInSeconds", it.second).put("endTimeInSeconds", it.third) })) } })

    @Test fun nightCurve() {
        val t0 = 1_790_000_000L
        val n = NightCurve.parse(rec(Triple("light", t0, t0 + 3600), Triple("deep", t0 + 3600, t0 + 7200), Triple("awake", t0 + 7200, t0 + 7440), Triple("rem", t0 + 9000, t0 + 10800)), 60)!!
        assertEquals(NightCurve.LIGHT, n.stage(0.1f)); assertEquals(NightCurve.DEEP, n.stage(0.5f)); assertEquals(NightCurve.AWAKE, n.stage(0.675f)); assertEquals(NightCurve.REM, n.stage(0.95f))
        assertEquals(-1, n.stage(0.75f)); assertNull(n.depthAt(t0 + 8000)); assertNull(n.depthAt(t0 - 1)); assertNull(n.depthAt(t0 + 10800))
        assertTrue(n.depthAt(t0 + 5400)!! > n.depthAt(t0 + 1800)!!); assertEquals(1f, n.depthAt(t0 + 5400)!!, 0.001f); assertEquals(t0, n.time(0f))
        assertNull(NightCurve.parse(null)); assertNull(NightCurve.parse(JSONObject())); assertNull(NightCurve.parse(rec(Triple("deep", t0, t0)))); assertNull(NightCurve.parse(rec(Triple("deep", t0, t0 + 200_000))))
    }

    // ---------- Tagebuch ----------

    private fun s(date: String, sport: String, min: Double?, name: String = "x") = Progress.Session(date, name, null, min, sport)

    @Test fun diaryMonths() {
        val m = Diary.months(listOf(s("2026-12-05", "ride", 120.0), s("2026-12-05", "strength", 40.0), s("2026-10-31", "run", null), s("2026-12-24", "run", 30.0)), LocalDate.parse("2026-10-01"), day)
        assertEquals(listOf(12, 11, 10), m.map { it.ym.monthValue }) // auch der leere November
        val dec = m[0]; assertEquals(1, dec.days.size); assertEquals(2, dec.count); assertEquals(160.0, dec.minutes, 0.01); assertEquals(1, dec.lead); assertEquals(5, dec.weeks)
        assertEquals(listOf("ride", "strength"), dec.days[5]!!.parts.map { it.first }); assertEquals(1f, dec.days[5]!!.parts.map { it.second }.sum(), 0.001f)
        assertEquals(30.0, m[2].days[31]!!.minutes, 0.01) // ohne Dauer: halbe Stunde
        assertEquals(listOf(YearMonth.of(2026, 12)), Diary.months(emptyList(), null, day).map { it.ym })
    }

    @Test fun diarySizes() {
        assertEquals(1f, Diary.size(240.0, 120.0), 0f); assertEquals(0.5f, Diary.size(30.0, 120.0), 0.001f); assertEquals(0.30f, Diary.size(0.0, 120.0), 0f)
        assertEquals(60.0, Diary.longDay(emptyList()), 0.0)
    }

    // ---------- Kleine Bilder ----------

    @Test fun miniRoundTrip() {
        val demo = Demo({ java.io.File("src/main/assets/demo/$it").readText() }, { day })
        fun call(name: String, vararg a: Pair<String, Any>) = JSONObject(demo.respond(name, JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }))
        val ride = call("get_activity_detail", "source_activity_id" to "x-ride"); val st = call("get_activity_stream", "source_activity_id" to "x-ride", "channels" to "lat,lng,watts,hr,velocity,distance")
        val m = MiniArt.of(ride, st); assertEquals(MiniArt.Kind.ROUTE, m.kind); assertEquals(m.a.size / 2 - 1, m.b.size); assertTrue(m.a.all { it in 0f..1f } && m.b.all { it in 0f..1f })
        val json = m.toJson().toString(); assertTrue("${json.length} Zeichen", json.length < 2000)
        val back = MiniArt.parse(JSONObject(json))!!; assertEquals(m.a.size, back.a.size); m.a.zip(back.a).forEach { (x, y) -> assertEquals(x, y, 0.001f) }
        // Ohne GPS: Zifferblatt aus der Anstrengung, ohne Aufzeichnung aus den Zonen
        assertEquals(MiniArt.Kind.DIAL, MiniArt.of(ride, call("get_activity_stream", "source_activity_id" to "x-ride")).kind)
        assertEquals(MiniArt.Kind.DIAL, MiniArt.of(ride, null).kind)
        val strength = MiniArt.of(call("get_activity_detail", "source_activity_id" to "a1b2c3d4"), null); assertEquals(MiniArt.Kind.SETS, strength.kind); assertEquals(strength.a.size, strength.b.sum().toInt())
        assertEquals(strength.b, MiniArt.parse(strength.toJson())!!.b)
        assertEquals(MiniArt.Kind.DIAL, MiniArt.of(call("get_activity_detail", "source_activity_id" to "x-swim"), null).kind)
        assertEquals(MiniArt.Kind.NONE, MiniArt.of(JSONObject(), null).kind); assertEquals(MiniArt.Kind.NONE, MiniArt.parse(MiniArt.NONE.toJson())!!.kind)
        assertNull(MiniArt.parse(JSONObject().put("k", "ROUTE").put("a", JSONArray(listOf(1, 2, 3))))); assertNull(MiniArt.parse(JSONObject("{}"))); assertNull(MiniArt.parse(null))
        assertFalse(MiniArt.key(s("2026-12-05", "ride", 1.0, "A")) == MiniArt.key(s("2026-12-05", "ride", 1.0, "B")))
    }

    // ---------- Saison ----------

    @Test fun fieldGrid() {
        listOf(0L, 3, 40, 192, 365, 700).forEach { n -> listOf(280f, 360f, 640f).forEach { w ->
            val g = health.athletedata.app.ui.FieldGrid.of(day, day.plusDays(n), day.minusDays(400), w)
            assertEquals(1, g.first.dayOfWeek.value); assertEquals(0, g.cols % 7); assertTrue(g.index(day.plusDays(n)) < g.cols * g.rows); assertEquals(day, g.date(g.index(day)))
        } }
    }

    @Test fun rampsAreOrdered() {
        fun lum(c: Int) = 0.3 * ((c shr 16) and 255) + 0.59 * ((c shr 8) and 255) + 0.11 * (c and 255)
        listOf("ride", "run", "swim", "strength", "row", "walk", "unbekannt").forEach { k ->
            val d = Ramps.of(k, false).map { lum(it) }; assertEquals(k, d.sorted(), d); val l = Ramps.of(k, true).map { lum(it) }; assertEquals(k, l.sortedDescending(), l)
        }
        val r = Ramps.of("run", false); assertEquals(r[0], Ramps.tone(r, -1f)); assertEquals(r[3], Ramps.tone(r, 2f)); assertNotNull(Ramps.base("ride", true)); assertNull(Ramps.base("unbekannt", true))
    }

    @Test fun ringLabelsKeepTheirDistance() {
        assertEquals(listOf(600), DayRing.spread(listOf(600), 70)); assertEquals(listOf(100, 600), DayRing.spread(listOf(100, 600), 70))
        // zu nah beieinander: beide weichen gleich weit aus, die Reihenfolge der Eingabe bleibt
        assertEquals(listOf(645, 575), DayRing.spread(listOf(620, 600), 70))
        // auch über Mitternacht hinweg
        assertEquals(listOf(1400, 30), DayRing.spread(listOf(1430, 0), 70))
        val many = DayRing.spread(List(8) { 600 + it }, 70).sorted(); assertTrue(many.zipWithNext().all { (a, b) -> b - a >= 69 })
        assertEquals("mehr Schilder als Platz", 30, DayRing.spread(List(30) { 5 }, 70).size)
    }
    @Test fun ringArcUnderTheFinger() {
        val sleep = DayRing.Arc(23 * 60, 480, DayRing.Kind.SLEEP); val run = DayRing.Arc(420, 5, DayRing.Kind.DONE, "Run"); val all = listOf(sleep, run)
        assertEquals(sleep, DayRing.at(10, all)); assertEquals(run, DayRing.at(422, all)); assertEquals("kurze Einheit mit Spielraum", run, DayRing.at(440, all))
        assertEquals("Spielraum über Mitternacht", sleep, DayRing.at(22 * 60 + 50, all)); assertNull(DayRing.at(900, all))
        assertEquals(1f, DayRing.grown(1f, 1379, 1380)); assertEquals(0f, DayRing.grown(0f, 1380, 1380)); assertTrue(DayRing.grown(0.5f, 0, 1380) > DayRing.grown(0.5f, 900, 1380))
    }
    @Test fun nightCurveOnlyForItsOwnNight() {
        val z = java.time.ZoneId.of("UTC"); val d = LocalDate.of(2026, 11, 26); val t0 = d.atTime(23, 0).atZone(z).toEpochSecond()
        val n = NightCurve.Night(t0, t0 + 7 * 3600, IntArray(10) { NightCurve.DEEP }, FloatArray(10) { 0.9f }); val s = DayRing.Arc(23 * 60, 420, DayRing.Kind.SLEEP)
        fun ring(date: LocalDate, sleep: DayRing.Arc? = s) = health.athletedata.app.ui.DayRingData(sleep, emptyList(), emptyList(), 600, n, date, z)
        assertTrue(ring(d.plusDays(1)).hasDepth); assertEquals(0.9f, ring(d.plusDays(1)).depth(23 * 60 + 30)); assertEquals(0.9f, ring(d.plusDays(1)).depth(120)); assertNull(ring(d.plusDays(1)).depth(900))
        // Verlauf von gestern oder ganz ohne Schlafzeiten: alle Striche gleich lang
        assertTrue(!ring(d.plusDays(2)).hasDepth); assertNull(ring(d.plusDays(2)).depth(120)); assertTrue(!ring(d, null).hasDepth)
    }
}
