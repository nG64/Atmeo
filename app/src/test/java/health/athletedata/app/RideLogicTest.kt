package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class RideLogicTest {
    private fun p(lat: Double, lng: Double) = RouteShape.Point(lat, lng)
    /** Gerade nach Osten: ein Punkt alle 50 m, 10 s Abstand. */
    private val straight = (0..100).map { p(50.0, 8.0 + it * 50 / 71_500.0) }
    private fun fixes(l: List<RouteShape.Point>) = l.mapIndexed { i, x -> Segments.Fix(i * 10.0, x) }

    private fun data(alt: (Double) -> Double, km: Double = 10.0) = RideStream.Data((0..400).map { it * 5 }, List(401) { 200.0 }, List(401) { 140.0 }, List(401) { 90.0 }, List(401) { 18.0 },
        List(401) { it * km / 400 }, (0..400).map { alt(it * km / 400) })

    @Test fun anstiegWirdGefunden() {
        val d = data({ k -> 100 + if (k < 2) 0.0 else if (k < 4) (k - 2) * 60 else 120.0 })
        val c = Climbs.find(d, run = false, weightKg = 80.0)
        assertEquals(1, c.size)
        assertEquals(2.0, c[0].km, 0.25); assertEquals(6.0, c[0].avg, 0.7); assertEquals(120.0, c[0].gain, 6.0)
        assertEquals(2.5, c[0].wkg!!, 0.01); assertEquals(400.0, c[0].seconds.toDouble(), 40.0)
        assertNull(Climbs.find(d, false, null)[0].wkg)
    }

    @Test fun flachOderZuKurzZaehltNicht() {
        assertTrue(Climbs.find(data({ 100.0 }), false, null).isEmpty())
        assertTrue(Climbs.find(data({ k -> 100 + k * 10 }), false, null).isEmpty()) // nur 1 %
        val short = data({ k -> 100 + ((k - 2).coerceIn(0.0, 0.4)) * 60 }) // 400 m, 24 hm
        assertTrue(Climbs.find(short, false, null).isEmpty())
        assertEquals(1, Climbs.find(short, true, null).size)
        assertTrue(Climbs.profile(RideStream.Data(listOf(0), listOf(null), listOf(null), listOf(null), listOf(null), listOf(null), listOf(null))).isEmpty())
    }

    @Test fun kurzeSenkeWirdUeberbrueckt() {
        val d = data({ k -> 100 + when { k < 2 -> 0.0; k < 3 -> (k - 2) * 60; k < 3.2 -> 60 - (k - 3) * 30; k < 4.2 -> 54 + (k - 3.2) * 60; else -> 114.0 } })
        assertEquals(1, Climbs.find(d, false, null).size)
    }

    @Test fun abschnittZeitMitInterpolationUndRichtung() {
        val seg = Segments.cut(straight, 1000.0, 2000.0)
        assertEquals(200.0, Segments.time(fixes(straight), seg)!!, 3.0)
        assertNull(Segments.time(fixes(straight.reversed()), seg))
        assertNull(Segments.time(fixes(straight.map { p(it.lat + 0.01, it.lng) }), seg))
        assertNull(Segments.time(fixes(straight.take(30)), seg))
        assertNull(Segments.time(emptyList(), seg))
    }

    @Test fun mehrereDurchfahrtenBesteZaehlt() {
        val back = straight.reversed()
        val track = fixes(straight).let { a -> a + back.mapIndexed { i, x -> Segments.Fix(a.last().t + 10 + i * 10, x) } }
            .let { a -> a + straight.mapIndexed { i, x -> Segments.Fix(a.last().t + 8 + i * 8, x) } }
        assertEquals(160.0, Segments.time(track, Segments.cut(straight, 1000.0, 2000.0))!!, 3.0)
    }

    @Test fun abschnitteSpeichern() {
        val s = Segments.Segment("a", "Waldweg", "ride", Segments.cut(straight, 0.0, 900.0), 0.9, listOf(Segments.Try("2026-05-01", "1", 200)))
        val back = Segments.parse(Segments.toJson(listOf(s.with(Segments.Try("2026-05-02", "1", 190)))))
        assertEquals(1, back[0].tries.size); assertEquals(190, back[0].best!!.seconds); assertEquals(60, back[0].points.size)
        assertTrue(Segments.parse("kaputt").isEmpty()); assertTrue(Segments.parse(null).isEmpty())
        assertEquals("+0:08", Segments.diff(8)); assertEquals("7:41", Segments.clock(461))
        assertEquals(1, Segments.fixes(JSONObject().put("stream", JSONObject().put("samples", JSONArray(listOf("t=1 pos50.0,8.0", "t=2 hr100"))))).size)
    }

    @Test fun reifendruck() {
        fun of(s: TyrePressure.Setup) = TyrePressure.of(s)!!
        val base = TyrePressure.Setup(riderKg = 75.0, widthMm = 28)
        assertTrue(of(base).rear in 4.3..5.0); assertTrue(of(base).front in 4.0..of(base).rear)
        assertTrue(of(base.copy(widthMm = 40)).rear in 2.4..3.0)
        assertTrue(of(base.copy(riderKg = 90.0)).rear > of(base).rear)
        assertTrue(of(base.copy(wet = true)).rear < of(base).rear)
        assertTrue(of(base.copy(surface = TyrePressure.Surface.ROUGH)).rear < of(base).rear)
        assertTrue(of(base.copy(tubeless = false)).rear > of(base).rear)
        assertTrue(of(base.copy(riderKg = 200.0, widthMm = 23)).rear <= 8.0)
        assertNull(TyrePressure.of(TyrePressure.Setup()))
        assertEquals(base.copy(wet = true), TyrePressure.parse(TyrePressure.toJson(base.copy(wet = true))))
        assertEquals(TyrePressure.Setup(), TyrePressure.parse("x"))
    }

    private fun forecast(rain: Int, hour: Int) = JSONObject().put("hourly", JSONObject()
        .put("time", JSONArray((0..23).map { "2026-05-01T%02d:00".format(it) }))
        .put("precipitation_probability", JSONArray((0..23).map { if (it == hour) rain else 0 }))
        .put("wind_speed_10m", JSONArray((0..23).map { if (it in 10..11) 5 else 20 })))

    @Test fun regenUndRuhigsteStunden() {
        val now = LocalDateTime.parse("2026-05-01T08:00")
        assertTrue(TyrePressure.rainSoon(forecast(60, 12), now)); assertFalse(TyrePressure.rainSoon(forecast(40, 12), now)); assertFalse(TyrePressure.rainSoon(forecast(90, 3), now))
        assertEquals(10, WindLoop.calmest(forecast(0, 0), now)!!.first.hour)
        assertNull(WindLoop.calmest(null, now)); assertNull(WindLoop.current(forecast(0, 0)))
    }

    @Test fun windRichtungen() {
        // Quadrat, Start unten links: Osten, Norden, Westen, Süden (gegen den Uhrzeigersinn)
        fun leg(a: Pair<Int, Int>, b: Pair<Int, Int>) = (0 until 10).map { p(50.0 + (a.second + (b.second - a.second) * it / 10.0) * 0.009, 8.0 + (a.first + (b.first - a.first) * it / 10.0) * 0.014) }
        val loop = leg(0 to 0, 1 to 0) + leg(1 to 0, 1 to 1) + leg(1 to 1, 0 to 1) + leg(0 to 1, 0 to 0) + p(50.0, 8.0)
        assertTrue(WindLoop.closed(loop)); assertFalse(WindLoop.closed(straight))
        assertEquals(true, WindLoop.leftward(loop)); assertEquals(false, WindLoop.leftward(loop.reversed())); assertNull(WindLoop.leftward(straight))
        assertEquals(1, WindLoop.better(loop, 0.0)); assertEquals(-1, WindLoop.better(loop.reversed(), 0.0))
        assertEquals(WindLoop.Kind.HEAD, WindLoop.kinds(straight, 90.0).first()); assertEquals(WindLoop.Kind.TAIL, WindLoop.kinds(straight, 270.0).first())
        assertEquals(WindLoop.Kind.SIDE, WindLoop.kinds(straight, 0.0).first())
        assertTrue(WindLoop.seconds(straight, 200.0, 80.0, 25.0, 90.0) > WindLoop.seconds(straight, 200.0, 80.0, 0.0, 90.0))
    }

    @Test fun testtag() {
        assertEquals(258, TestDay.ftp(272.0)); assertNull(TestDay.ftp(20.0)); assertNull(TestDay.ftp(900.0))
        assertEquals(100, TestDay.css(380, 180)); assertNull(TestDay.css(180, 380))
        assertEquals(425, TestDay.seconds("7:05")); assertNull(TestDay.seconds("7:75")); assertNull(TestDay.seconds("")); assertNull(TestDay.pace(100.0)); assertNull(TestDay.lthr(90.0))
        // Zonengrenzen wie in RideStream.zone
        for (f in listOf(200, 248, 258, 300)) TestDay.zones(f).let { z ->
            val low = Regex("\\d+").find(z[2].second)!!.value.toInt()
            assertEquals(3, RideStream.zone(low.toDouble(), f.toDouble())); assertEquals(2, RideStream.zone(low - 1.0, f.toDouble()))
        }
        val t = (0..600).map { it * 5 }
        val d = RideStream.Data(t, t.map { if (it in 600..1800) 270.0 else 150.0 }, t.map { null }, t.map { null }, t.map { null }, t.map { null }, t.map { null })
        assertEquals(270.0, TestDay.best20(d)!!, 1.0)
        assertNull(TestDay.best20(d.copy(t = d.t.take(100), watts = d.watts.take(100))))
    }

    @Test fun refusedAnswersAreNotSaved() {
        listOf("Error: out of range", "Not saved: 300 sec/km is far slower than what you have held.", "FTP unchanged, 250 W is athlete-confirmed.").forEach { assertTrue(it, RideKit.refused(it)) }
        listOf("FTP set to 258 W.", "{\"ok\":true,\"ftp_watts\":258}", "Saved: run threshold pace 4:30/km.").forEach { assertFalse(it, RideKit.refused(it)) }
    }
}
