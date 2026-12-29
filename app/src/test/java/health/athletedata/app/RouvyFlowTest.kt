package health.athletedata.app

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import health.athletedata.app.ui.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDate

@Config(qualifiers = "w411dp-h1500dp-420dpi")
class RouvyFlowTest : IdeaBase() {
    private val today = LocalDate.parse("2027-02-01")
    private fun ride(id: String, date: String, title: String) = JSONObject().put("session_id", id).put("date", date).put("sport", "Ride").put("title", title).put("status", "planned").put("targetDurationMin", 65)
        .put("workoutBlocks", JSONObject().put("blocks", JSONArray("""[{"kind":"warmup","durationSec":900,"targetFtpPct":[50,60]},{"kind":"interval","repeats":3,"work":{"kind":"steady","durationSec":600,"targetFtpPct":[94,100]},"rest":{"kind":"rest","durationSec":300,"targetFtpPct":[48,54]}},{"kind":"cooldown","durationSec":300,"targetFtpPct":[50,58]}]""")))
    private val rides = listOf(ride("a", "2027-02-01", "Schwelle 3 × 10 min"), ride("b", "2027-02-04", "Tempo"), ride("c", "2027-02-06", "Lange Fahrt"))
    private fun shot(name: String, state: RouvyKit.State) { show { ExtraFrame(t("Für Rouvy", "For ROUVY"), {}) { RouvyContent(rides, "a", {}, 250.0, state, false, today) } }; snap(name) }

    @Test fun bildDatei() = shot("r01_rouvy", RouvyKit.State())
    @Test fun bildVerbinden() = shot("r02_verbinden", RouvyKit.State(missing = true))
    @Test fun bildAutomatik() { ThemeState.mode = "light"; shot("r03_automatik", RouvyKit.State(on = true, there = setOf("a", "b", "c"), at = 1L)) }

    @Test fun vonDerEinheitZurAutomatik() {
        val vm = demo(); vm.loadPlan(); until("Plan") { vm.plan.value is Load.Ok }
        val s = (vm.plan.value as Load.Ok).value.sessions.first { Rouvy.offers(it, LocalDate.now(), null) }
        show(vm) { ExtraFrame("Einheit", {}) { RideSessionSlot(vm, s) } }
        rule.onNode(hasText("Für Rouvy")).performClick()
        until("Seite") { shows(hasText("Datei speichern")) }
        rule.onAllNodes(hasContentDescription("Automatisch über Intervals.icu")).onFirst().performScrollTo().performClick()
        until("eingetragen") { shows(hasText("im Kalender", substring = true) and hasText("✓", substring = true)) }
        assertTrue(vm.rouvyKit.state.value.on); assertTrue(appPrefs(app).getBoolean("rouvy_auto", false)); assertTrue(Rouvy.key(s) in vm.rouvyKit.state.value.there)
        val n = Rouvy.parseOwn(appPrefs(app).getString("rouvy_events", null)).size; assertTrue(n >= 1)
        // Zweiter Abgleich legt nichts doppelt an
        vm.rouvyKit.retry(); until("fertig") { !vm.rouvyKit.state.value.busy }
        assertEquals(n, Rouvy.parseOwn(appPrefs(app).getString("rouvy_events", null)).size)
        rule.onAllNodes(hasContentDescription("Automatisch über Intervals.icu")).onFirst().performScrollTo().performClick()
        until("aus") { !vm.rouvyKit.state.value.on }; assertFalse(appPrefs(app).getBoolean("rouvy_auto", true))
        back(); until("zurück") { shows(hasText("Als Workout-Datei oder automatisch")) }
    }
}
