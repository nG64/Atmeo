package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InsightsTest {
    @Before fun de() { I18n.lang = "de" }

    @Test fun findsPatterns() {
        val rows = JSONArray(); val start = LocalDate.parse("2026-06-01")
        var hrvNext = 50.0
        for (i in 0 until 120) {
            val load = when { i % 7 == 0 -> 0.0; i % 7 == 3 -> 250.0; else -> 80.0 }
            val sleep = if (i % 5 == 0) 380.0 else 470.0
            val rdy = if (sleep < 420) 60.0 else 75.0
            rows.put(JSONObject().put("date", start.plusDays(i.toLong()).toString()).put("hrv", hrvNext).put("rdy", rdy).put("sleepDurationMin", sleep).put("load", load))
            // HRV am nächsten Morgen hängt vom heutigen Tag ab
            hrvNext = when (load) { 250.0 -> 42.0; 0.0 -> 56.0; else -> 50.0 }
        }
        val list = Insights.all(JSONObject().put("rows", rows))
        list.forEach { println("${it.key}: ${it.title} ${it.diff} ${it.unit} (n=${it.n})") }
        val keys = list.map { it.key }
        assertTrue(keys.containsAll(listOf("sleep", "hard", "rest")))
        assertEquals(-15.0, list.first { it.key == "sleep" }.diff, 0.01)
        assertTrue(list.first { it.key == "hard" }.diff < -5)
        assertTrue(list.first { it.key == "rest" }.better)
        assertTrue(Insights.all(JSONObject().put("rows", JSONArray())).isEmpty())
    }
}
