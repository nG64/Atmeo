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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Rennstrecke, Tempoplan, Was-wäre-wenn, Schlüsseleinheiten, Ziele, Wetter: Rechnungen mit erfundenen Daten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrainingIdeaTest {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefs get() = appPrefs(ctx)
    @Before fun de() { I18n.lang = "de"; prefs.edit().clear().commit(); Course.load(prefs); OwnGoals.load(prefs) }

    companion object {
        /** Erfundene Rundstrecke von etwa 45 km: flach, ein Anstieg (rund 170 m), oben wellig, Abfahrt, flach. */
        fun gpx(ele: Boolean = true, n: Int = 1500): String {
            val pts = (0..n).map { i -> val a = i.toDouble() / n; val w = a * 2 * PI; val r = 0.0585 * (1 + 0.22 * sin(3 * w) + 0.1 * cos(5 * w + 1))
                val up = when { a < 0.35 -> 80 + 4 * sin(a * 40); a < 0.47 -> 80 + 170 * (a - 0.35) / 0.12; a < 0.62 -> 250 + 14 * sin((a - 0.47) * 80); a < 0.72 -> 250 - 170 * (a - 0.62) / 0.10; else -> 80.0 + 5 * sin(a * 30) }
                Triple(50.0 + r * sin(w), 8.0 + r * cos(w) * 1.45, up + (i % 3 - 1) * 0.8) }
            return "<gpx xmlns=\"http://www.topografix.com/GPX/1/1\"><trk><name>Radstrecke Musterstadt</name><trkseg>" + pts.joinToString("") { (a, b, h) -> "<trkpt lat=\"$a\" lon=\"$b\">" + (if (ele) "<ele>$h</ele>" else "") + "</trkpt>" } + "</trkseg></trk></gpx>"
        }
        fun course() = Course.read(gpx().byteInputStream(), "x")!!
        val race = Race("Langdistanz Musterstadt", LocalDate.parse("2027-08-01"), "A", null)
    }

    @Test fun strecktMitHoehenLesenUndMerken() {
        val c = course(); assertEquals("Radstrecke Musterstadt", c.name); assertTrue("${c.km}", c.km in 40.0..52.0); assertTrue("${c.climb}", c.climb!! in 165.0..330.0); assertTrue(c.round)
        assertEquals(c.points.size, c.alt!!.size); assertEquals(2, Course.laps(c, c.km * 2.03)); assertEquals(1, Course.laps(c, c.km * 1.5)); assertEquals(1, Course.laps(c, null))
        assertNull(Course.read(gpx(ele = false).byteInputStream(), "x")!!.alt); assertNull(Course.read("Hallo".byteInputStream(), "x"))
        Course.put(prefs, Course.key(race, "ride"), c); Course.load(prefs); val back = Course.entries.value.getValue(Course.key(race, "ride"))
        assertEquals(c.km, back.km, 0.05); assertEquals(c.climb!!, back.climb!!, 25.0); assertTrue(Backup.summary(Backup.export(prefs))!!.contains("Rennstrecken"))
        Course.put(prefs, Course.key(race, "ride"), null); assertTrue(Course.entries.value.isEmpty()); assertTrue(Course.parse("kaputt").isEmpty())
    }

    @Test fun hoehenLueckenWerdenUeberbrueckt() {
        val p = (0..100).map { RouteShape.Point(50.0 + it * 0.001, 8.0) }; val c = Course.of("x", p, p.indices.map { if (it % 5 == 0) 100.0 + it else Double.NaN })
        assertEquals(150.0, c.alt!![c.alt!!.size / 2], 3.0); assertNull(Course.of("x", p, p.map { Double.NaN }).alt); assertEquals(0.0, Course.gain(List(50) { 100.0 + it % 3 }), 0.01)
    }

    @Test fun tempoplanTrifftDieZielleistung() {
        val c = course(); val p = CoursePlan.ride(c, c.km * 4, 180.0, 250.0, 85.0, 75); assertEquals(4, p.laps)
        assertEquals(0.0, p.parts.first().from, 1e-6); assertEquals(c.km, p.parts.last().to, 1e-6); p.parts.zipWithNext().forEach { (a, b) -> assertEquals(a.to, b.from, 1e-6); assertTrue("Nachbarn verschieden", a.kind != b.kind) }
        assertTrue("${p.parts.size}", p.parts.size in 3..18)
        val up = p.parts.filter { it.kind == CoursePlan.Kind.UP }; val flat = p.parts.filter { it.kind == CoursePlan.Kind.FLAT }; val down = p.parts.filter { it.kind == CoursePlan.Kind.DOWN }
        assertTrue(up.isNotEmpty() && down.isNotEmpty()); assertTrue(up.all { it.watts!! > flat.minOf { f -> f.watts!! } && it.watts!! <= 250 * 0.88 + 3 }); assertTrue(down.all { it.watts!! < flat.minOf { f -> f.watts!! } }); assertTrue(down.all { it.kmh <= 61.5 })
        // Normalisierte Leistung = Ziel
        val np = (p.parts.sumOf { it.sec * it.watts!!.toDouble().pow(4) } / p.parts.sumOf { it.sec }).pow(0.25); assertEquals(180.0, np, 5.0); assertEquals(p.sec / 4, p.parts.sumOf { it.sec }, 1.0)
        assertTrue("${p.sec / 3600}", p.sec / 3600 in 4.5..7.5)
        val t = p.trace(c.alt); assertEquals(c.points.size, t.t.size); assertTrue(t.t.zipWithNext().all { (a, b) -> b >= a }); assertEquals(c.km, t.km.last()!!, 1e-6)
    }

    @Test fun gegessenWirdAufFlachenStuecken() {
        val c = course(); val p = CoursePlan.ride(c, c.km * 2, 180.0, 250.0, 85.0, 75); assertEquals(25, p.feeds[0].grams); assertTrue(p.feeds.size >= 6)
        p.feeds.zipWithNext().forEach { (a, b) -> assertTrue("Abstand ${(b.sec - a.sec) / 60}", (b.sec - a.sec) / 60 in 8.0..35.0) }
        val hits = p.feeds.count { f -> val at = f.km % c.km; p.parts.any { it.kind == CoursePlan.Kind.FLAT && at >= it.from - 0.06 && at <= it.to + 0.06 } }; assertTrue("$hits von ${p.feeds.size}", hits >= p.feeds.size - 1)
        assertTrue(CoursePlan.ride(c, c.km, 180.0, 250.0, 85.0, 0).feeds.isEmpty())
    }

    @Test fun laufenMitGleicherAnstrengung() {
        val c = course(); val p = CoursePlan.run(c, 42.2, 330.0); assertEquals(330.0 * c.km, p.sec, 1.0); val up = p.parts.filter { it.kind == CoursePlan.Kind.UP }.minOf { it.pace!! }; val down = p.parts.filter { it.kind == CoursePlan.Kind.DOWN }.maxOf { it.pace!! }
        assertTrue("$up $down", up > 335 && down < 325)
    }

    @Test fun flacheDateiErgibtEinStueck() {
        val c = Course.read(gpx(ele = false).byteInputStream(), "x")!!; val p = CoursePlan.ride(c, null, 180.0, 250.0, 85.0, 60); assertEquals(1, p.parts.size); assertEquals(180, p.parts[0].watts); assertNull(p.climb)
        assertEquals(TriEstimate.speed(180.0, 85.0) * 3.6, p.parts[0].kmh, 0.3)
    }

    @Test fun radTempoMitSteigungUndWind() {
        val flat = TriEstimate.ride(200.0, 85.0); assertEquals(TriEstimate.speed(200.0, 85.0), flat, 0.01)
        assertTrue(TriEstimate.ride(200.0, 85.0, 0.05) < flat / 1.8); assertTrue(TriEstimate.ride(200.0, 85.0, wind = 5.0) < flat - 1.5); assertTrue(TriEstimate.ride(200.0, 85.0, wind = -5.0) > flat + 1.5); assertEquals(17.0, TriEstimate.ride(100.0, 85.0, -0.08), 1e-6)
    }

    // ---------- Was wäre, wenn ----------
    private val day = LocalDate.parse("2026-12-20")
    private fun season(days: Long) = Season("Langdistanz Musterstadt", null, day.plusDays(days), 90.0, day.minusDays(30), 60.0, (90 downTo 0).map { DayPoint(day.minusDays(it.toLong()), 60.0, 60.0) }, emptyMap())
    @Test fun krankKostetWeitVorDemRennenWenig() {
        val s = season(150); val plan = FormCurve.of(s, day)!!; assertEquals(plan.race.fitness, FormCurve.whatIf(s, day, FormCurve.What.PLAN)!!.race.fitness, 1e-9)
        val ill = FormCurve.whatIf(s, day, FormCurve.What.SICK)!!; assertTrue(ill.points.first { it.date == day.plusDays(7) }.fitness < 55); assertTrue("${plan.race.fitness - ill.race.fitness}", plan.race.fitness - ill.race.fitness in 0.0..2.0)
        val near = season(35); val a = FormCurve.of(near, day)!!; val b = FormCurve.whatIf(near, day, FormCurve.What.SICK)!!; assertTrue("${a.race.fitness - b.race.fitness}", a.race.fitness - b.race.fitness > 3)
        assertEquals(plan.points.size, ill.points.size); assertTrue(FormCurve.compare(a, b).contains("fehlen dir"))
        val more = FormCurve.whatIf(s, day, FormCurve.What.MORE)!!; assertTrue(more.race.fitness > plan.race.fitness + 5); assertTrue(FormCurve.compare(plan, more).contains("mehr Fitness")); assertTrue(FormCurve.whatIf(s, day, FormCurve.What.LESS)!!.race.fitness < plan.race.fitness - 5)
        assertTrue(FormCurve.compare(plan, plan).contains("keinen Unterschied"))
    }

    // ---------- Ziele ----------
    private fun se(date: String, sport: String, km: Double?, min: Double) = Progress.Session(date, "x", km, min, sport)
    @Test fun zieleZaehlenWocheUndJahr() {
        val today = LocalDate.parse("2026-12-23"); val l = listOf(se("2026-12-22", "ride", 40.0, 90.0), se("2026-12-21", "run", 8.0, 45.0), se("2026-12-20", "ride", 100.0, 240.0), se("2025-12-31", "ride", 900.0, 900.0))
        val w = OwnGoals.of(OwnGoals.Goal(OwnGoals.What.HOURS, false, 7.0), l, today); assertEquals(2.25, w.done, 1e-6); assertEquals(2.0, w.due, 1e-6); assertEquals(5, w.left); assertEquals("Noch 4:45 h, 5 Tage", OwnGoals.line(w))
        val y = OwnGoals.of(OwnGoals.Goal(OwnGoals.What.RIDE, true, 5000.0), l, today); assertEquals(140.0, y.done, 1e-6); assertEquals(9, y.left); assertTrue(OwnGoals.line(y), OwnGoals.line(y).endsWith("pro Woche nötig"))
        assertTrue(OwnGoals.of(OwnGoals.Goal(OwnGoals.What.SESSIONS, false, 2.0), l, today).reached)
    }
    @Test fun zieleBleibenGespeichert() {
        OwnGoals.set(prefs, OwnGoals.What.RIDE, true, 5000.0); OwnGoals.set(prefs, OwnGoals.What.HOURS, false, 8.0); OwnGoals.set(prefs, OwnGoals.What.RIDE, true, 6000.0); OwnGoals.load(prefs)
        assertEquals(listOf(OwnGoals.Goal(OwnGoals.What.HOURS, false, 8.0), OwnGoals.Goal(OwnGoals.What.RIDE, true, 6000.0)), OwnGoals.entries.value)
        OwnGoals.set(prefs, OwnGoals.What.HOURS, false, null); assertEquals(1, OwnGoals.entries.value.size); assertTrue(OwnGoals.parse("quatsch;hours:w:x;ride").isEmpty())
    }

    // ---------- Schlüsseleinheiten ----------
    private fun e(d: String, w: Double, hr: Double?, len: Int = 480, n: Int = 4) = KeySessions.Entry(LocalDate.parse(d), "x", "ride", n, len, false, w, 35.0, hr)
    @Test fun gleichePulseVergleichen() {
        val g = KeySessions.groups(listOf(e("2026-12-10", 250.0, 160.0), e("2026-09-10", 240.0, 165.0), e("2026-10-10", 200.0, 150.0, len = 1200)))
        assertEquals(1, g.size); assertEquals("8 min", g[0].title); assertEquals(LocalDate.parse("2026-09-10"), g[0].entries[0].date); assertEquals(165.0, g[0].pulse!!, 1e-6)
        assertEquals((250.0 * 165 / 160 / 240 - 1) * 100, g[0].change, 1e-6); assertEquals("18 W mehr bei gleichem Puls", KeySessions.line(g[0]))
        assertTrue(KeySessions.line(KeySessions.groups(listOf(e("2026-12-10", 250.0, null), e("2026-09-10", 240.0, 165.0)))[0]).contains("ohne Pulsvergleich"))
    }
    @Test fun intervalleAusDenRunden() {
        val laps = JSONArray(); var at = 0.0
        fun lap(sec: Double, w: Double, hr: Double) { laps.put(JSONObject().put("startSec", at).put("durationSec", sec).put("distanceMeters", sec * 9).put("avgWatts", w).put("avgHr", hr)); at += sec }
        lap(900.0, 140.0, 120.0); repeat(4) { lap(481.0, 245.0 + it, 160.0); lap(180.0, 110.0, 130.0) }; lap(600.0, 120.0, 118.0)
        val x = KeySessions.of(JSONObject().put("activity", JSONObject().put("sportType", "Ride").put("date", "2026-12-10").put("name", "Rolle").put("laps", laps)))!!
        assertEquals(480, x.len); assertEquals(4, x.reps); assertEquals(246.5, x.watts!!, 0.1); assertNull(KeySessions.of(JSONObject().put("activity", JSONObject().put("sportType", "Ride").put("date", "2026-12-10"))))
        val m = mapOf("a" to x, "b" to null); assertEquals(m, KeySessions.read(JSONObject(KeySessions.save(m)))); assertTrue(KeySessions.read(null).isEmpty())
    }
    @Test fun kandidatenMitIntervallenImNamenZuerst() {
        val l = listOf(se("2026-12-10", "ride", 40.0, 90.0), se("2026-12-09", "run", 10.0, 50.0).copy(name = "5 x 1000 m"), se("2026-12-08", "run", 4.0, 20.0), se("2026-01-08", "ride", 40.0, 90.0), se("2026-12-07", "swim", 2.0, 50.0))
        assertEquals(listOf("2026-12-09", "2026-12-10"), KeySessions.candidates(l, day).map { it.date }); assertFalse(KeySessions.named("Runde 2026"))
    }

    // ---------- Wetter ----------
    private fun hours(temp: (Int) -> Double, wind: Double = 10.0, rain: (Int) -> Double = { 0.0 }) = JSONObject().put("timezone", "Europe/Berlin").put("hourly", JSONObject().put("time", JSONArray((0..23).map { "2026-12-10T%02d:00".format(it) }))
        .put("temperature_2m", JSONArray((0..23).map(temp))).put("apparent_temperature", JSONArray((0..23).map { temp(it) - 3 })).put("wind_speed_10m", JSONArray((0..23).map { wind })).put("precipitation", JSONArray((0..23).map(rain))).put("weather_code", JSONArray((0..23).map { 3 })))
    private val nine = java.time.ZonedDateTime.of(2026, 12, 10, 9, 20, 0, 0, java.time.ZoneId.of("Europe/Berlin")).toEpochSecond()
    @Test fun wetterDerPassendenStunden() {
        val w = SessionWeather.of(hours({ it.toDouble() }, rain = { if (it == 10) 1.2 else 0.0 }), nine, 5400.0)!!
        assertEquals(9.5, w.temp, 1e-6); assertEquals(1.2, w.rain, 1e-6); assertEquals(6.5, w.feels, 1e-6); assertNull(SessionWeather.of(hours({ 5.0 }), nine + 86400 * 3, 3600.0)); assertNull(SessionWeather.of(null, nine, 1.0))
    }
    @Test fun windUndKaelteKostenZeit() {
        fun at(t: Double, wind: Double, rain: Double = 0.0) = SessionWeather.At(t, t, wind, rain, null, 0)
        assertEquals("Das Wetter hat dich kaum gebremst.", SessionWeather.line(at(20.0, 4.0), "ride", 60.0, 7200.0, 180.0, 85.0, 0.4, 0.4))
        val cold = SessionWeather.bikeCost(at(0.0, 25.0), 180.0, 85.0, 60.0, 0.6, 0.2); assertTrue("$cold", cold in 6.0..30.0); assertTrue(SessionWeather.line(at(0.0, 25.0), "ride", 60.0, 7200.0, 180.0, 85.0, 0.6, 0.2)!!.startsWith("Wind und kalte Luft haben dich etwa"))
        assertTrue(SessionWeather.bikeCost(at(20.0, 25.0), 180.0, 85.0, 60.0, 0.1, 0.8) < -2); assertTrue(SessionWeather.line(at(30.0, 5.0), "run", 10.0, 3000.0, null, 75.0, null, null)!!.contains("Sekunden pro Kilometer")); assertNull(SessionWeather.line(at(20.0, 5.0), "swim", 2.0, 3000.0, null, 75.0, null, null))
        assertTrue(SessionWeather.line(at(12.0, 5.0, 3.0), "run", 10.0, 3000.0, null, 75.0, null, null)!!.contains("nass"))
    }

    // ---------- Zeitfenster ----------
    private fun rain(vararg h: Int) = JSONObject().put("hourly", JSONObject().put("time", JSONArray((0..23).map { "2026-12-22T%02d:00".format(it) })).put("precipitation_probability", JSONArray((0..23).map { if (it in h) 80 else 10 })).put("precipitation", JSONArray((0..23).map { if (it in h) 1.0 else 0.0 })))
    private fun plan(sport: String, title: String, min: Int = 60) = JSONObject().put("sessions", JSONArray().put(JSONObject().put("date", "2026-12-22").put("sport", sport).put("title", title).put("targetDurationMin", min).put("status", "planned").put("session_id", "s1")))
    @Test fun vorschlagWeichtDemRegenAus() {
        val d = LocalDate.parse("2026-12-22"); val wet = Weather.wet(rain(16, 17, 18), d)!!; assertEquals(60, wet.minutes(17 * 60, 18 * 60)); assertNull(Weather.wet(rain(1), d.plusDays(1)))
        fun open(p: JSONObject, w: Weather.Wet?) = DayRing.open(p, null, emptyMap(), d, 8 * 60, w).single()
        val o = open(plan("Run", "Dauerlauf"), wet); assertTrue("${o.start}", o.start == 15 * 60 || o.start == 19 * 60); assertEquals("dann bleibt es wahrscheinlich trocken", o.note)
        assertEquals(17 * 60, open(plan("Run", "Laufband locker"), wet).start); assertEquals(17 * 60, open(plan("Strength", "Kraft"), wet).start); assertNull(open(plan("Run", "Dauerlauf"), Weather.wet(rain(6), d)).note); assertEquals(17 * 60, open(plan("Run", "Dauerlauf"), null).start)
        val all = open(plan("Ride", "Ausfahrt", 90), Weather.wet(rain(*(6..22).toList().toIntArray()), d)); assertNotNull(all.start); assertTrue(all.note!!.contains("drinnen"))
    }
}
