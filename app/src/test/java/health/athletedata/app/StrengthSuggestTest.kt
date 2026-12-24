package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StrengthSuggestTest {
    @Before fun de() { I18n.lang = "de" }
    private fun pt(d: String, vararg sets: Pair<Double?, Int>) = Progress.StrengthPoint(LocalDate.parse(d), sets.mapNotNull { it.first }.maxOrNull(), sets.maxOf { it.second }, null, 0.0, sets.toList())

    @Test fun rules() {
        val up = Progress.Exercise("Kniebeuge", listOf(pt("2026-11-20", 60.0 to 8, 60.0 to 8, 60.0 to 7), pt("2026-11-27", 60.0 to 8, 60.0 to 8, 60.0 to 8)))
        assertEquals("+2,5 kg", Progress.suggest(up)!!.badge)
        val once = Progress.Exercise("Rudern", listOf(pt("2026-11-20", 10.0 to 12), pt("2026-11-27", 12.0 to 10, 12.0 to 10)))
        assertEquals("+1 Wdh.", Progress.suggest(once)!!.badge)
        val fade = Progress.Exercise("Waden", listOf(pt("2026-11-27", 40.0 to 20, 40.0 to 20, 40.0 to 14)))
        assertEquals("halten", Progress.suggest(fade)!!.badge)
        val small = Progress.Exercise("Seitheben", listOf(pt("2026-11-20", 8.0 to 12, 8.0 to 12), pt("2026-11-27", 8.0 to 12, 8.0 to 12)))
        assertEquals("+1 kg", Progress.suggest(small)!!.badge)
        val bw = Progress.Exercise("Liegestütz", listOf(pt("2026-11-20", null to 15), pt("2026-11-27", null to 18, null to 15)))
        assertEquals("+1 Wdh.", Progress.suggest(bw)!!.badge)
        assertNull(Progress.suggest(Progress.Exercise("Leer", emptyList())))
    }

    @Test fun fromHevy() {
        val w = org.json.JSONObject(javaClass.classLoader!!.getResource("hevy.json")!!.readText()).getJSONArray("workouts")
        val s = Progress.suggestions(Progress.strength(w), LocalDate.parse("2026-11-29"))
        s.forEach { println("${it.exercise}: ${it.badge} – ${it.detail}") }
        assert(s.isNotEmpty())
    }
}
