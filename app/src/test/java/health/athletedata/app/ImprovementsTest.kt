package health.athletedata.app

import health.athletedata.app.notify.NotificationPlanner
import health.athletedata.app.ui.staleLabel
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImprovementsTest {
    @Before fun de() { I18n.lang = "de" }

    private fun session(sport: String, vararg blocks: JSONObject) =
        JSONObject().put("sport", sport).put("workoutBlocks", JSONObject().put("blocks", JSONArray(blocks.toList())))

    @Test fun swimPaceIsPer100m() {
        val s = session("swim", JSONObject().put("kind", "steady").put("distanceMeters", 400).put("targetPaceSecPerKm", JSONArray(listOf(1000, 1100))))
        assertEquals("400 m · Gleichmäßig · 1:40–1:50 /100 m", Workout.steps(s)[0].text)
    }

    @Test fun cadenceIsShown() {
        val bike = session("bike", JSONObject().put("kind", "steady").put("durationSec", 600).put("targetCadence", JSONArray(listOf(85, 95))))
        assertTrue(Workout.steps(bike)[0].text, Workout.steps(bike)[0].text.endsWith("85–95 rpm"))
        val run = session("run", JSONObject().put("kind", "steady").put("durationSec", 600).put("targetCadence", 175))
        assertTrue(Workout.steps(run)[0].text.endsWith("175 spm"))
    }

    @Test fun drillGetsLabel() {
        val s = session("swim", JSONObject().put("kind", "steady").put("distanceMeters", 50).put("swimStroke", "drill").put("label", "Abschlagschwimmen"))
        assertEquals("50 m · Technik: Abschlagschwimmen", Workout.steps(s)[0].text)
    }

    @Test fun repRangeAndWarmup() {
        val s = session("strength",
            JSONObject().put("kind", "strength").put("exerciseName", "Kniebeuge").put("sets", 1).put("reps", 10).put("isWarmup", true),
            JSONObject().put("kind", "strength").put("exerciseName", "Kniebeuge").put("sets", 3).put("reps", 8).put("repRange", JSONArray(listOf(8, 12))).put("weightKg", 60))
        val ex = Workout.exercises(s).single()
        assertEquals("10, 3×8–12 × 60 kg", ex.sets)
        assertTrue(ex.warmup)
    }

    private val today = LocalDate.parse("2026-12-08")
    private fun n(id: String, date: String, kind: Notes.Kind, sev: Int, area: String? = null) = Notes.Note(id, date, kind, area, sev, "")

    @Test fun adviceForOpenIllness() {
        val notes = listOf(n("a", "2026-12-07", Notes.Kind.ILL, 2), n("b", "2026-12-07", Notes.Kind.TIRED, 4))
        val a = Notes.advice(notes, today)!!
        assertTrue(a, a.startsWith("🤒 Du hast „Krank“ eingetragen (2 · leicht)"))
        assertTrue(a.contains("ohne Fieber"))
        assertNull(Notes.advice(listOf(n("c", "2026-12-08", Notes.Kind.ILL, 0)), today))
    }

    @Test fun comebackAfterIllness() {
        val notes = listOf(n("a", "2026-12-03", Notes.Kind.ILL, 3), n("b", "2026-12-05", Notes.Kind.ILL, 2), n("c", "2026-12-07", Notes.Kind.ILL, 0))
        val c = Notes.comeback(notes, today)!!
        assertEquals(2, c.day)
        assertEquals(4, c.sickDays)
        assertEquals(6, c.of)
        assertEquals(1, c.phase)
        assertNull(Notes.comeback(notes, today.plusDays(6)))
        assertNull(Notes.comeback(listOf(n("x", "2026-12-07", Notes.Kind.ILL, 2)), today))
    }

    @Test fun eveningReminderOnlyForStaleTopics() {
        val notes = listOf(n("a", "2026-12-07", Notes.Kind.ILL, 2), n("b", "2026-12-08", Notes.Kind.PAIN, 2, "knee"))
        val open = Notes.reminder(notes, today)
        assertEquals(listOf("ILL"), open.map { it.topic })
        val m = NotificationPlanner.notes(open)!!
        assertTrue(m.text, m.text.startsWith("🤒 Krank"))
        assertNull(NotificationPlanner.notes(emptyList()))
    }

    @Test fun staleLabelText() {
        val z = ZoneId.of("Europe/Berlin")
        val at = today.atTime(7, 12).atZone(z).toInstant().toEpochMilli()
        assertEquals("Stand: heute 07:12", staleLabel(at, today, z))
        assertEquals("Stand: gestern 07:12", staleLabel(at, today.plusDays(1), z))
        assertEquals("Stand: 08.12. 07:12", staleLabel(at, today.plusDays(3), z))
        assertNotNull(staleLabel(at, today, z))
    }
}
