package health.athletedata.app

import health.athletedata.app.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Erfundene Runde um „Musterstadt“. */
internal fun rideLoop(n: Int = 200) = (0..n).map { val a = it * 2 * PI / n; val r = 1 + 0.13 * sin(3 * a) + 0.07 * cos(5 * a + 1); RouteShape.Point(50.0 + 0.045 * r * sin(a), 8.0 + 0.085 * r * cos(a)) }

/** Verlauf mit mehreren Anstiegen, wie ihn athletedata liefert. */
internal fun rideHills(): JSONObject {
    val hills = listOf(Triple(5.0, 1.2, 80.0), Triple(11.0, 0.6, 55.0), Triple(19.0, 1.9, 120.0), Triple(27.0, 0.5, 45.0), Triple(33.0, 0.7, 50.0))
    fun alt(k: Double) = 120 + hills.sumOf { (m, w, h) -> val d = (k - m) / w; h * exp(-d * d * 2) }
    return JSONObject().put("stream", JSONObject().put("samples", JSONArray((0..1200).map { i ->
        val k = i * 38.0 / 1200; val p = rideLoop(1200)[i]; val up = alt(k + 0.1) > alt(k)
        "t=${i * 4} ${if (up) 262 + i % 9 else 168}W hr${if (up) 156 else 134} 27.0km/h ${"%.3f".format(java.util.Locale.ROOT, k)}km alt${"%.1f".format(java.util.Locale.ROOT, alt(k))}m pos${p.lat},${p.lng}"
    })))
}

class RideShots : IdeaBase() {
    @Config(qualifiers = "w411dp-h860dp-420dpi")
    @Test fun anstiege() {
        val d = RideStream.parse(rideHills())!!
        show { ExtraFrame("Anstiege", {}) { ClimbsContent(Climbs.profile(d), d, Climbs.find(d, false, 74.0)) } }; snap("n06_anstiege")
    }

    @Config(qualifiers = "w411dp-h1180dp-420dpi")
    @Test fun abschnitt() {
        val pts = Segments.cut(rideLoop(), 9000.0, 12200.0)
        val s = Segments.Segment("a", "Waldweg", "ride", pts, 3.2, listOf(512, 500, 504, 485, 478, 461, 482, 469).mapIndexed { i, v -> Segments.Try("2026-%02d-14".format(i + 3), "$i", v) })
        ThemeState.mode = "light"
        show { SegmentContent(s, null, {}) }; snap("n07_abschnitt")
    }

    @Config(qualifiers = "w411dp-h1100dp-420dpi")
    @Test fun reifendruck() { show { TyreContent(TyrePressure.Setup(), 75.0, true, {}, {}) }; snap("n08_reifendruck") }

    @Config(qualifiers = "w411dp-h1080dp-420dpi")
    @Test fun wind() {
        val now = LocalDateTime.parse("2026-05-01T08:00")
        val f = JSONObject().put("current", JSONObject().put("wind_speed_10m", 22).put("wind_direction_10m", 315).put("wind_gusts_10m", 38))
            .put("hourly", JSONObject().put("time", JSONArray((0..23).map { "2026-05-01T%02d:00".format(it) })).put("wind_speed_10m", JSONArray((0..23).map { if (it in 10..11) 12 else 22 })))
        show { WindContent(listOf(WindRoute("a", "Seerunde", 42.0, false, rideLoop(), 190.0), WindRoute("b", "Hügelrunde", 61.0, false, null)), "a", {}, f, 83.0, now, null, {}) }
        snap("n09_wind")
    }

    @Config(qualifiers = "w411dp-h1100dp-420dpi")
    @Test fun testtag() {
        ThemeState.mode = "light"
        show { TestDayContent("ride", TestOld(ftp = 250), RideKit.Suggestion("2026-05-01", "Testfahrt", 272), null, { _, _ -> }, preset = listOf("272", ""), onBack = {}) }
        snap("n10_testtag")
    }

    @Config(qualifiers = "w411dp-h800dp-420dpi")
    @Test fun neuerAbschnitt() { show { NewSegmentContent(rideLoop(), {}) { _, _, _ -> } }; snap("n11_neu") }
}
