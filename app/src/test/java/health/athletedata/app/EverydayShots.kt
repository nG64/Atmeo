package health.athletedata.app

import androidx.compose.runtime.Composable
import health.athletedata.app.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

/** Bilder der Alltags-Funktionen mit erfundenen Daten. */
class EverydayShots : IdeaBase() {
    private val today = LocalDate.of(2026, 12, 16)
    private fun page(title: String, content: @Composable () -> Unit) = show { ExtraFrame(title, {}, content) }

    @Config(qualifiers = "w411dp-h1000dp-420dpi")
    @Test fun muskeln() {
        fun ex(t: String, n: Int) = JSONObject().put("title", t).put("sets", JSONArray(List(n) { JSONObject().put("type", "normal") }))
        fun w(d: Long, vararg e: JSONObject) = JSONObject().put("start_time", "${today.minusDays(d)}").put("exercises", JSONArray(e.toList()))
        val list = JSONArray(listOf(w(1, ex("Kniebeuge", 6), ex("Beinpresse", 4), ex("Kurzhantelrudern", 5)), w(3, ex("Rumänisches Kreuzheben", 4), ex("Schulterdrücken", 4), ex("Wadenheben", 3)), w(12, ex("Plank", 2), ex("Schlittenzug", 2))))
        page("Muskelkarte") { MusclesContent(list, today) }
        snap("n01_muskeln")
    }

    @Test fun einkauf() {
        ThemeState.mode = "light"
        fun s(d: Long, sport: String, title: String, min: Int) = JSONObject().put("date", today.plusDays(d).toString()).put("sport", sport).put("title", title).put("targetDurationMin", min).put("status", "planned")
        val list = Shopping.build(listOf(s(1, "Ride", "Lange Fahrt", 210), s(4, "Run", "Langer Lauf", 100)), today, listOf(Fueling.Product("Testgel", 25.0, null)), listOf("Haferflocken", "Banane"), listOf("Magerquark"))
        page("Einkaufsliste") { ShoppingContent(list, setOf("food:banane")) }
        snap("n02_einkauf")
    }

    @Config(qualifiers = "w411dp-h1150dp-420dpi")
    @Test fun einsprechen() {
        val known = listOf(Nutrition.Favorite("Brötchen mit Käse", 260.0, 11.0, 30.0, 10.0), Nutrition.Favorite("Apfel", 80.0, 0.0, 19.0, 0.0))
        page("Einfach einsprechen") { SpeakContent("Zwei Brötchen mit Käse, ein Apfel, eine Waffel und das rechte Knie zwickt ein bisschen.", {}, known, now = LocalTime.of(8, 0), today = today) }
        snap("n03_einsprechen")
    }

    @Test fun gemerkt() {
        val marks = listOf(
            Starred.Mark("2026-12-14", "Sonntagsrunde am See", true, listOf("Lieblingsrunde", "Mit Freunden"), "Rückenwind auf dem ganzen Heimweg.", "ride", 78.0, 161.0),
            Starred.Mark("2026-12-07", "Langer Lauf im Schnee", false, listOf("Winter"), sport = "running", km = 18.0, minutes = 98.0),
            Starred.Mark("2026-10-12", "Herbstmarathon Musterstadt", true, listOf("Rennen"), sport = "run", km = 42.2, minutes = 214.0))
        show { ExtraFrame("Gemerkte Einheiten", {}) { MarkRow(marks[0], marks) {}; StarredContent(marks) } }
        snap("n04_gemerkt")
    }

    @Test fun mitteilungen() {
        ThemeState.mode = "light"
        page("Mitteilungen") { InboxContent(Inbox.demo(LocalDate.now()), LocalDate.now()) }
        snap("n05_mitteilungen")
    }
}
