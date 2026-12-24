package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewFeaturesTest {
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()
    private fun sessions() = JSONObject(res("plan_weeks.json")).getJSONArray("sessions").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    @Test fun swimWorkoutSteps() {
        val swim = sessions().first { it.optString("title").startsWith("Technik im Wasser – 1.600") }
        val steps = Workout.steps(swim)
        steps.forEach { println(" ".repeat(if (it.indent) 4 else 0) + it.text) }
        assertEquals("400 m · Einwärmen · RPE 2–3", steps[0].text)
        assertEquals("6× wiederholen", steps[1].text)
        assertEquals("50 m · Technik: Abschlag / Faustschwimmen im Wechsel", steps[2].text)
        assertEquals("20 s · Pause", steps[3].text)
        // 400 + 6×(50 + Pause) + 5×(150 + Pause) + 150 = 1 + 12 + 10 + 1 Abschnitte
        assertEquals(24, Workout.segments(swim).size)
    }

    @Test fun strengthExercises() {
        val s = sessions().first { it.optString("title") == "Kraft – Beine & Rumpf" }
        val ex = Workout.exercises(s)
        ex.forEach { println("${it.name}: ${it.sets}") }
        assertEquals("12 × 40 kg, 3×10 × 85 kg", ex[0].sets)
        assertTrue(ex[0].warmup)
        assertEquals("3×40 s", ex[2].sets)
    }

    @Test fun disciplines() {
        val d = Progress.disciplines(JSONObject(res("training.json")))
        d.forEach { println("${it.sport}: ${it.hours} h, längster Tag ${it.longestKm} km, ${it.kmPerWeek} km/Woche") }
        assertEquals(listOf("ride", "swim", "run", "strength"), d.map { it.key })
        assertEquals(118.4, d[0].longestKm!!, 0.01)
        assertEquals(353.1 / 2, d[0].kmPerWeek!!, 0.01)
        assertNull(d[3].totalKm)
    }

    @Test fun raceTargetsByType() {
        assertEquals(180.0, Progress.raceTargets("Langdistanz Musterstadt", "Langdistanz-Triathlon")["ride"]!!.raceKm, 0.01)
        assertEquals(30.0, Progress.raceTargets("Langdistanz Musterstadt", "Langdistanz-Triathlon")["run"]!!.longestTargetKm, 0.01)
        assertEquals(90.0, Progress.raceTargets("IRONMAN 70.3 Musterstadt", null)["ride"]!!.raceKm, 0.01)
        assertEquals(setOf("run"), Progress.raceTargets("Berlin-Marathon", null).keys)
        assertTrue(Progress.raceTargets("Stadtlauf", null).isEmpty())
    }

    @Test fun swimSessions() {
        val s = Progress.sessions(JSONObject(res("swim_sessions.json")))
        assertEquals(6, s.size)
        assertEquals(3.60, s[0].km!!, 0.001)
        assertEquals(72 + 30 / 60.0, s[0].minutes!!, 0.01)
        assertEquals(38 + 55 / 60.0, s[4].minutes!!, 0.01)
    }

    @Test fun strengthProgress() {
        val ex = Progress.strength(JSONObject(res("hevy.json")).getJSONArray("workouts"))
        ex.forEach { e -> println("${e.name}: ${e.points.size}× letzte ${e.metric(e.points.last())}") }
        val leg = ex.first { it.name.startsWith("Beinpresse") }
        assertTrue(leg.weighted)
        assertTrue(leg.metric(leg.points.last())!! > leg.metric(leg.points.first())!!)
        assertTrue(!ex.first { it.name == "Liegestütze" }.weighted)
    }

    @Test fun routesGrouping() {
        val r = Progress.routes(JSONObject(res("routes.json")))
        assertEquals(2, r.size)
        assertEquals(14, r[0].rides.size)
    }

    @Test fun commuteWeather() {
        val c = Weather.commute(JSONObject(res("weather.json")), "2026-11-29")!!
        c.windows.forEach { println(it) }
        println(c.hints)
        assertEquals("Morgens", c.windows[0].label)
        assertEquals(3, c.windows[0].rainProb)
        assertEquals(82, c.windows[1].rainProb)
        assertTrue(c.hints.contains("Regenjacke einpacken"))
        println(health.athletedata.app.notify.NotificationPlanner.weather(c).let { "${it.title}\n${it.text}" })
    }

    @Test fun placeFromMemory() {
        val ctx = JSONObject().put("memory", JSONObject().put("files", JSONArray().put(
            JSONObject().put("slug", "location").put("content", "- City: Musterstadt\n- Timezone: Europe/Berlin"))))
        assertEquals("Musterstadt", Weather.place(ctx)!!.city)
    }

    @Test fun earlyWarning() {
        val a = JSONObject(res("anomalies.json"))
        assertNull(Weather.warning(a, "2026-11-28"))           // 16.11. ist zu alt
        val w = Weather.warning(a, "2026-11-17")
        assertNotNull(w)
        println("${w!!.title}: ${w.text}")
        assertEquals("Ruhepuls auffällig", w.title)
        // HRV nach oben ist gut → keine Warnung
        val good = JSONObject().put("anomalies", JSONArray().put(JSONObject().put("metric", "hrv").put("zScore", 2.5).put("direction", "up").put("date", "2026-11-28")))
        assertNull(Weather.warning(good, "2026-11-28"))
    }
}
