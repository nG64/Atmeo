package health.athletedata.app

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Lange Garmin-Listen kommen in einer Kurzform mit anderen Feldnamen; keine Einheit darf deshalb verschwinden. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class ShortListTest {
    private val to = LocalDate.of(2026, 12, 30); private val from = to.minusDays(364)
    /** 240 erfundene Einheiten, an manchen Tagen mehrere. */
    private val days = List(240) { from.plusDays((it * 364L) / 239) }
    private fun long(i: Int) = JSONObject().put("activityId", 1000 + i).put("activity_name", "Runde $i").put("sport", "Ride").put("local_date", days[i].toString()).put("distanceInMeters", 30_345.0)
        .put("durationInSeconds", 4321).put("totalElevationGainInMeters", 120).put("startTimeInSeconds", 1_700_000_000L + i)
    private fun short(i: Int) = JSONObject().put("activityId", 1000 + i).put("name", "Runde $i").put("sport", "Ride").put("local_date", days[i].toString()).put("min", 72).put("distance", "30.3km").put("ascent_m", 120).put("avg_hr", 131).put("watts", 170)
    private var asked = 0
    private fun server(q: JSONObject, room: Int): JSONObject { asked++
        val a = LocalDate.parse(q.getString("start_date")); val b = LocalDate.parse(q.getString("end_date")); val hit = days.indices.filter { days[it] in a..b }.reversed()
        return JSONObject().put("activities", JSONArray(hit.map { if (hit.size > room) short(it) else long(it) })).apply { if (hit.size > room) put("shape", "garmin_activities_compact") } }
    private fun args(a: LocalDate = from) = JSONObject().put("start_date", a.toString()).put("end_date", to.toString()).put("limit", 500)

    @Test fun alleEinheitenKommenAusfuehrlich() = runBlocking {
        for (room in listOf(25, 8, 3)) { asked = 0
            val o = Whole.complete("garmin_get_activities", args(), server(args(), room)) { server(it, room) }; val i = RouteBook.items(o)
            assertEquals("$room", 240, i.size); assertEquals(30.345, i[0].km, 1e-6); assertEquals(4321.0, i[0].seconds, 0.0); assertFalse(Whole.isShort(o)); assertFalse(o.has("shape"))
            assertTrue(o.getJSONArray("activities").let { l -> (0 until l.length()).all { l.getJSONObject(it).has("startTimeInSeconds") } })
            if (room == 25) assertEquals(1 + 18, asked) }
    }

    /** Fällt ein Stück aus oder bleibt es immer kurz, zählt die Kurzform: Kilometer, Zeit und Anstieg stimmen auch dort. */
    @Test fun kurzformReichtZurNot() = runBlocking {
        val broken = Whole.complete("garmin_get_activities", args(), server(args(), 25)) { q -> if (LocalDate.parse(q.getString("start_date")).monthValue == 6) error("Netz") else server(q, 25) }
        assertEquals(240, RouteBook.items(broken).size)
        val stuck = RouteBook.items(Whole.complete("garmin_get_activities", args(), server(args(), 0)) { server(it, 0) })
        assertEquals(240, stuck.size); assertEquals(30.3, stuck[0].km, 1e-6); assertEquals(4320.0, stuck[0].seconds, 0.0); assertEquals(120.0, stuck[0].up, 0.0); assertEquals("Runde 239", stuck[0].name)
        val f = GarminRow.full(short(1)); assertEquals(170, f.getJSONObject("power").getInt("avg_watts")); assertEquals(131, f.getInt("averageHeartRateInBeatsPerMinute"))
        assertEquals(1609.344, GarminRow.full(JSONObject().put("distance", "1.0mi")).getDouble("distanceInMeters"), 1e-6)
    }

    @Test fun ausfuehrlicheListenBleibenWieSieSind() = runBlocking {
        val a = args(to.minusDays(9)); val o = server(a, 25); assertSame(o, Whole.complete("garmin_get_activities", a, o) { error("nicht nötig") })
        assertTrue(ChronoUnit.DAYS.between(from, to) > 300)
    }
}
