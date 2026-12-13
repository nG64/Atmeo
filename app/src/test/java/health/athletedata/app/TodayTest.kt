package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TodayTest {
    private val day = "2026-12-13"
    private val plan = JSONObject("""{"sessions":[
        {"date":"2026-12-13","status":"completed","linkedActivityId":"h1","title":"Kraft B"},
        {"date":"2026-12-13","status":"planned","linkedActivityId":null,"title":"Schwimmen"},
        {"date":"2026-12-12","status":"completed","linkedActivityId":"old","title":"Gestern"}]}""")

    @Test fun missingWhenNoActivity() =
        assertEquals(listOf("h1"), Today.linkedMissing(plan, JSONObject("""{"status":"no_data"}"""), day))

    @Test fun missingWhenActivityIsYesterdays() =
        assertEquals(listOf("h1"), Today.linkedMissing(plan, JSONObject("""{"activity":{"date":"2026-12-12","sourceActivityId":"h1"}}"""), day))

    @Test fun knownAsMain() =
        assertEquals(emptyList<String>(), Today.linkedMissing(plan, JSONObject("""{"activity":{"date":"2026-12-13","sourceActivityId":"h1"}}"""), day))

    @Test fun knownAsOther() =
        assertEquals(emptyList<String>(), Today.linkedMissing(plan,
            JSONObject("""{"activity":{"date":"2026-12-13","sourceActivityId":"x"},"other_activities_on_date":[{"source_activity_id":"h1"}]}"""), day))

    @Test fun nothingWithoutPlan() = assertEquals(emptyList<String>(), Today.linkedMissing(null, null, day))
}
