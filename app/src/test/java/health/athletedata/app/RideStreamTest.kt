package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Rad-Verlauf: Zeilen lesen, Zonen-Balken, Leistungskurve, Achsen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RideStreamTest {
    private fun stream(lines: List<String>) = JSONObject().put("stream", JSONObject().put("samples", JSONArray(lines)))

    @Test fun liestAlleKanaeleUndVerwechseltKmNichtMitKmh() {
        val lines = (0 until 30).map { "t=${it * 10} ${150 + it}W hr${120 + it} cad88 ${"%.1f".format(java.util.Locale.ROOT, 25.0 + it / 10.0)}km/h ${"%.2f".format(java.util.Locale.ROOT, it * 0.07)}km alt${40 + it}.5m" }
        val d = RideStream.parse(stream(lines))!!
        assertEquals(30, d.t.size)
        assertEquals(150.0, d.watts[0]!!, 0.01)
        assertEquals(120.0, d.hr[0]!!, 0.01)
        assertEquals(88.0, d.cad[5]!!, 0.01)
        assertEquals(25.0, d.speed[0]!!, 0.01)
        assertEquals(0.07, d.km[1]!!, 0.001)
        assertEquals(40.5, d.alt[0]!!, 0.01)
    }

    @Test fun fehlenderWertIstNullNichtNull() {
        val lines = (0 until 25).map { if (it == 3) "t=${it * 5} hr130" else "t=${it * 5} 200W hr130" }
        val d = RideStream.parse(stream(lines))!!
        assertNull(d.watts[3])
        assertNull(d.cad[0])
        assertNull(RideStream.parse(stream(lines.take(10))))
    }

    @Test fun zonenBalkenFassenGleicheNachbarnZusammen() {
        // 10 min Z2 (160 W), 5 min Z4 (248 W), 10 min Z2 bei FTP 248
        val lines = (0 until 1500 step 5).map { t -> "t=$t ${if (t in 600 until 900) 248 else 160}W" }
        val b = RideStream.blocks(RideStream.parse(stream(lines))!!, 248.0, n = 60)
        assertEquals(listOf(2, 4, 2), b.map { it.zone })
        assertEquals(0.4f, b[0].to, 0.02f)
        assertEquals(248.0, b[1].watts, 1.0)
    }

    @Test fun zonenNachFtp() {
        assertEquals(1, RideStream.zone(100.0, 248.0))
        assertEquals(2, RideStream.zone(160.0, 248.0))
        assertEquals(4, RideStream.zone(248.0, 248.0))
        assertEquals(7, RideStream.zone(400.0, 248.0))
    }

    @Test fun leistungskurveAusBestwertenUndPeaksFallendSortiert() {
        val detail = JSONObject()
            .put("stream_analysis", JSONObject().put("best_efforts", JSONObject().put("metric", "power").put("efforts", JSONArray()
                .put(JSONObject().put("duration_sec", 5).put("value", 700)).put(JSONObject().put("duration_sec", 60).put("value", 318)))))
            .put("mean_max_peaks", JSONObject().put("power", JSONArray()
                .put(JSONObject().put("durationSec", 60).put("bestValue", 331.0)).put(JSONObject().put("durationSec", 300).put("bestValue", 249.0))
                .put(JSONObject().put("durationSec", 1200).put("bestValue", 261.4))))
        val c = RideStream.curve(detail)
        assertEquals(listOf(5, 60, 300, 1200), c.map { it.first })
        assertEquals(331.0, c[1].second, 0.01)   // der höhere der beiden 1-min-Werte
        assertEquals(249.0, c[3].second, 0.01)   // 20 min kann nicht über 5 min liegen
    }

    @Test fun achseInKilometernSonstInZeit() {
        val withKm = RideStream.parse(stream((0..600).map { "t=${it * 10} 150W ${"%.2f".format(java.util.Locale.ROOT, it * 0.05)}km" }))!!
        assertEquals(listOf("10 km", "20 km"), RideStream.marks(withKm).map { it.second })
        val indoor = RideStream.parse(stream((0..360).map { "t=${it * 10} 150W hr120" }))!!
        assertEquals(listOf("15:00", "30:00", "45:00"), RideStream.marks(indoor).map { it.second })
    }

    @Test fun echterMesswertUndStelleMitZeit() {
        // alle 5 s ein Punkt, 30 km/h, Leistung steigt je Punkt um 1 W, bei t=50 fehlt die Leistung
        val lines = (0..120).map { i -> "t=${i * 5} ${if (i == 10) "" else "${100 + i}W "}hr130 ${"%.3f".format(java.util.Locale.ROOT, i * 5 / 120.0)}km" }
        val d = RideStream.parse(stream(lines))!!
        assertEquals(160.0, RideStream.at(d, d.watts, 0.5f)!!, 0.01)          // genau der Punkt bei 300 s
        assertEquals(161.0, RideStream.at(d, d.watts, 303f / 600)!!, 0.01)   // näher an 305 s
        assertEquals(109.0, RideStream.at(d, d.watts, 50f / 600)!!, 0.01)    // fehlt: Nachbar
        assertEquals(120, RideStream.index(d, 1f))
        assertEquals(0, RideStream.index(d, 0f))
        assertEquals("2,5 km · 5:00", RideStream.where(d, 0.5f).replace('.', ','))
    }

    @Test fun demoFahrtHatAlleKanaele() {
        val d = RideStream.parse(RideStream.demo())!!
        assertTrue(d.has(d.watts) && d.has(d.hr) && d.has(d.cad) && d.has(d.speed) && d.has(d.km) && d.has(d.alt))
    }
}
