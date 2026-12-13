package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StrengthCompareTest {
    private fun json(name: String) = JSONObject(javaClass.classLoader!!.getResource(name)!!.readText())
    private val done get() = json("strength_hevy_detail.json").getJSONObject("activity").getJSONArray("strengthExercises")

    @Test fun pairsByOrderWhenNamesAreTranslated() {
        val c = Workout.strengthCompare(json("strength_hevy_plan.json"), done)!!
        assertEquals(19, c.plannedSets)
        assertEquals(16, c.doneSets)
        assertEquals("3×8–12 × 16 kg", c.rows[1].plan)       // Rumänisches Kreuzheben ↔ Romanian Deadlift
        assertEquals(3, c.rows[3].plannedSets); assertEquals(2, c.rows[3].doneSets)
        assertEquals("3×45 s", c.rows[5].plan)               // Plank gleich benannt
    }

    @Test fun namesWinOverOrder() {
        val plan = JSONObject("""{"workoutBlocks":{"blocks":[
            {"kind":"strength","sets":3,"reps":10,"exerciseName":"Plank"},
            {"kind":"strength","sets":2,"reps":5,"exerciseName":"Goblet Squat"}]}}""")
        val c = Workout.strengthCompare(plan, done)!!
        assertEquals(2, c.rows[0].plannedSets)               // Goblet Squat über den Namen
        assertNull(c.rows[1].plan)                           // andere Anzahl: keine Paarung nach Reihenfolge
    }

    @Test fun noPlanNoCompare() = assertNull(Workout.strengthCompare(null, done))
}
