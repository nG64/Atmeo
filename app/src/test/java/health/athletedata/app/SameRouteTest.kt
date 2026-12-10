package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class SameRouteTest {
    companion object {
        fun now() = JSONObject().put("date", "2026-11-28").put("sportType", "Ride").put("name", "Morgenrunde")
            .put("distanceMeters", 30089.0).put("elapsedSec", 4727).put("avgHr", 139).put("avgPower", 155)
            .put("startLat", 50.0).put("startLng", 8.0)

        fun row(date: String, km: Double, sec: Int, lat: Double?, lng: Double?, name: String = "Runde", type: String = "ROAD_BIKING") =
            JSONObject().put("local_date", date).put("activityType", type).put("activityName", name)
                .put("distanceInMeters", km * 1000).put("durationInSeconds", sec).put("averageHeartRateInBeatsPerMinute", 146)
                .put("power", JSONObject().put("avg_watts", 148))
                .apply { if (lat != null) put("startingLatitudeInDegree", lat).put("startingLongitudeInDegree", lng) }

        fun list() = JSONObject().put("activities", JSONArray()
            .put(row("2025-11-20", 30.4, 5100, 50.003, 8.002))          // passt
            .put(row("2025-11-29", 30.0, 4900, 50.3, 8.4))              // zu weit weg
            .put(row("2025-11-27", 52.0, 7000, 50.0, 8.0))              // zu lang
            .put(row("2025-11-28", 30.0, 2900, 50.0, 8.0, type = "RUNNING"))) // andere Sportart
    }

    @Test fun findsNearbyRouteOfSameLength() {
        val c = SameRoute.find(now(), list())
        assertNotNull(c)
        assertEquals("2025-11-20", c!!.then.date.toString())
        assertEquals(-7.0, c.hrDelta!!, 0.01)
        assertEquals(7.0, c.wattsDelta!!, 0.01)
        assert(c.minutesDelta < 0)
    }

    @Test fun archiveRowsWithoutCoordinatesMatchByName() {
        val l = JSONObject().put("items", JSONArray().put(row("2025-12-05", 29.0, 4800, null, null, name = "morgenrunde")))
        assertNotNull(SameRoute.find(now(), l))
        val other = JSONObject().put("items", JSONArray().put(row("2025-12-05", 29.0, 4800, null, null, name = "Andere")))
        assertNull(SameRoute.find(now(), other))
    }

    @Test fun ignoresSwimAndGarbage() {
        assertNull(SameRoute.find(now().put("sportType", "Swim"), list()))
        assertNull(SameRoute.find(JSONObject(), list()))
        assertNull(SameRoute.find(now(), "kaputt"))
    }
}

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class LastActivityTest {
    @Test fun storesAndReadsLastActivity() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val day = JSONObject().put("activity", SameRouteTest.now().put("sourceActivityId", "42").put("source", "garmin")
            .put("distanceDisplay", "30.09km").put("durationDisplay", "1h18m44s"))
        val a = health.athletedata.app.widget.LastActivity.of(day)!!
        kotlinx.coroutines.runBlocking { health.athletedata.app.widget.LastActivity.save(ctx, a) }
        assertEquals(a, health.athletedata.app.widget.LastActivity.read(ctx))
        assertNull(health.athletedata.app.widget.LastActivity.of(JSONObject().put("activity", JSONObject())))
    }
}
