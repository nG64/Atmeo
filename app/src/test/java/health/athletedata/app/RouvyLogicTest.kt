package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Workout-Datei und Abgleich mit Intervals.icu; alle Einheiten erfunden. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class RouvyLogicTest {
    private val today = LocalDate.parse("2027-02-01")
    private fun ride(id: String, date: String, title: String = "Schwelle 2 × 10 min", blocks: String = """[{"kind":"warmup","durationSec":600,"targetFtpPct":[50,60]},
        {"kind":"ramp","durationSec":150,"targetFtpPct":[60,90]},
        {"kind":"interval","repeats":2,"work":{"kind":"steady","durationSec":600,"targetFtpPct":[95,99],"targetCadence":90},"rest":{"kind":"rest","durationSec":240}},
        {"kind":"cooldown","durationSec":480,"targetPowerWatts":[100,120]}]""") =
        JSONObject().put("session_id", id).put("date", date).put("sport", "Ride").put("title", title).put("status", "planned").put("targetDurationMin", 48).put("workoutBlocks", JSONObject().put("blocks", JSONArray(blocks)))
    private fun event(id: String, date: String, type: String = "Ride") = JSONObject().put("id", id).put("start_date_local", "${date}T00:00:00").put("type", type).put("category", "WORKOUT")
    private fun events(vararg e: JSONObject) = Rouvy.events(JSONObject().put("events", JSONArray(e.toList())))!!

    @Test fun stepsKeepTimeAndTargets() {
        val st = Rouvy.steps(ride("a", "2027-02-01"), 220.0)
        assertEquals(600 + 150 + 2 * 840 + 480, st.sumOf { it.seconds })
        assertEquals(0.55, st[0].power!!, 1e-9)
        // Rampe 60 → 90 % in drei steigenden Stufen, Mitte bei 75 %
        assertEquals(listOf(0.65, 0.75, 0.85), st.subList(1, 4).map { Math.round(it.power!! * 100) / 100.0 }); assertTrue(st.subList(1, 4).all { it.seconds == 50 })
        assertEquals(90, st[4].cadence); assertNull(st[5].power); assertEquals(0.5, st.last().power!!, 1e-9)
        // Watt-Ziele ohne bekannte FTP bleiben offen statt geraten
        assertNull(Rouvy.steps(ride("a", "2027-02-01"), null).last().power)
    }

    @Test fun zwoIsValidXml() {
        val s = ride("a", "2027-02-01", "Über & unter <Schwelle> – 2 × 10 „min“").put("description", "Zeile 1\nmit \"Zitat\" & Ä\u0007")
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(Rouvy.zwo(s, 220.0).byteInputStream())
        assertEquals("workout_file", doc.documentElement.tagName); assertEquals("Über & unter <Schwelle> – 2 × 10 „min“", doc.getElementsByTagName("name").item(0).textContent)
        assertEquals("bike", doc.getElementsByTagName("sportType").item(0).textContent)
        val w = doc.getElementsByTagName("workout").item(0).childNodes.let { n -> (0 until n.length).map { n.item(it) }.filterIsInstance<org.w3c.dom.Element>() }
        assertEquals(2910, w.sumOf { it.getAttribute("Duration").toInt() })
        assertEquals("0.550", w[0].getAttribute("Power")); assertEquals("FreeRide", w[5].tagName); assertEquals("90", w[4].getAttribute("Cadence"))
        assertEquals("atmeo-2027-02-01-ueber-unter-schwelle-2-10-min.zwo", Rouvy.fileName(s))
    }

    @Test fun numbersStayEnglishInGermanLocale() {
        val old = java.util.Locale.getDefault(); java.util.Locale.setDefault(java.util.Locale.GERMANY)
        try { assertTrue(Rouvy.zwo(ride("a", "2027-02-01"), 220.0).contains("Power=\"0.550\"")) } finally { java.util.Locale.setDefault(old) }
    }

    @Test fun offersOnlyOpenRidesWithPower() {
        assertTrue(Rouvy.offers(ride("a", "2027-02-01"), today, null))
        assertFalse(Rouvy.offers(ride("a", "2027-01-31"), today, null)); assertFalse(Rouvy.offers(ride("a", "2027-02-02").put("status", "completed"), today, null))
        assertFalse(Rouvy.offers(ride("a", "2027-02-02").put("sport", "Run"), today, null))
        assertFalse(Rouvy.offers(ride("a", "2027-02-02", blocks = """[{"kind":"steady","durationSec":3600,"targetHrZone":2}]"""), today, 220.0))
    }

    @Test fun calendarGetsEachRideOnce() {
        val a = ride("a", "2027-02-01"); val b = ride("b", "2027-02-03"); val c = ride("c", "2027-02-05"); val plan = listOf(a, b, c); val until = LocalDate.parse("2027-02-14")
        // b steht schon drin (von athletedata gespiegelt), ein Lauf am 5. stört nicht
        val t1 = Rouvy.todo(plan, plan, events(event("900", "2027-02-03"), event("901", "2027-02-05", "Run")), emptyMap(), today, until)
        assertEquals(listOf("a", "c"), t1.create.map { it.getString("session_id") }); assertEquals(setOf("b"), t1.there); assertTrue(t1.update.isEmpty() && t1.delete.isEmpty())
        val own = mapOf("a" to Rouvy.Own("1", "2027-02-01", Rouvy.hash(a)), "c" to Rouvy.Own("3", "2027-02-05", Rouvy.hash(c)))
        val cal = events(event("1", "2027-02-01"), event("900", "2027-02-03"), event("3", "2027-02-05"))
        Rouvy.todo(plan, plan, cal, own, today, until).let { assertTrue(it.create.isEmpty() && it.update.isEmpty() && it.delete.isEmpty()); assertEquals(setOf("a", "b", "c"), it.there) }
        // verschoben: derselbe Eintrag wird geändert
        val moved = ride("c", "2027-02-06"); val p2 = listOf(a, b, moved)
        assertEquals("3", Rouvy.todo(p2, p2, cal, own, today, until).update.single().second)
        // aus dem Plan gefallen: nur der eigene Eintrag geht, der fremde bleibt
        assertEquals(listOf("a", "c"), Rouvy.todo(listOf(b), listOf(b), cal, own, today, until).delete.sorted())
        // von Hand gelöscht: bleibt weg, bis sich die Einheit ändert
        val gone = events(event("900", "2027-02-03"), event("3", "2027-02-05"))
        assertTrue(Rouvy.todo(plan, plan, gone, own, today, until).create.isEmpty())
        // liefert der Kalender eine andere Kennung, entsteht trotzdem nichts doppelt
        val other = events(event("x1", "2027-02-01"), event("900", "2027-02-03"), event("x3", "2027-02-05"))
        assertTrue(Rouvy.todo(plan, plan, other, own, today, until).let { it.create.isEmpty() && it.update.isEmpty() && it.delete.isEmpty() })
    }

    @Test fun answers() {
        assertNull(Rouvy.events(JSONObject().put("text", "Something unexpected"))); assertEquals(0, Rouvy.events(JSONObject().put("text", "No events in this range."))!!.size)
        assertEquals(0, Rouvy.events(JSONObject().put("events", JSONArray()))!!.size)
        assertEquals("abc-1", Rouvy.savedId("Created intervals.icu workout (id=abc-1)\nSteps: 5")); assertEquals("77", Rouvy.savedId("Updated intervals.icu workout (id=77)")); assertNull(Rouvy.savedId("Error: refused (id=5)"))
        val m = mapOf("a" to Rouvy.Own("1", "2027-02-01", -5)); assertEquals(m, Rouvy.parseOwn(Rouvy.ownJson(m))); assertTrue(Rouvy.parseOwn("kaputt").isEmpty())
    }
}
