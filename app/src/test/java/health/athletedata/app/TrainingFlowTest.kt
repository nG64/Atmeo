package health.athletedata.app

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import health.athletedata.app.ui.*
import org.json.JSONObject
import org.junit.Test
import java.time.LocalDate

class TrainingFlowTest : IdeaBase() {
    private fun tap(text: String) = rule.onAllNodes(hasText(text)).onFirst().performClick()
    private fun session() = JSONObject("""{"sport":"Ride","title":"Probefahrt","session_id":"x1","workoutBlocks":{"blocks":[
        {"kind":"warmup","durationSec":600},{"kind":"steady","durationSec":900,"targetHrZone":2}]}}""").put("date", LocalDate.now().toString())

    @Test fun begleiter() {
        val vm = demo(); show(vm) { TrainingSessionSlot(vm, session()) }
        tap("Einheit begleiten"); until("Seite") { shows(hasText("Schritt 1 von 2")) }
        tap("Start"); until("läuft") { shows(hasText("Pause")) }
        back(); until("Nachfrage") { shows(hasText("Beenden?")) }
        tap("Beenden"); until("zurück") { shows(hasText("Einheit begleiten")) && !shows(hasText("Schritt 1 von 2")) }
    }

    @Test fun nachtragen() {
        val vm = demo(); show(vm) { TrainingListSlot(vm) }
        tap("Einheit nachtragen"); until("Seite") { shows(hasText("Was hast du gemacht?")) }
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("40")
        rule.onAllNodes(hasText("Eintragen")).onFirst().performScrollTo().performClick()
        until("gespeichert") { shows(hasText("Eingetragen")) }
        back(); until("zurück") { !shows(hasText("Eingetragen")) }
    }

    @Test fun monatsplan() {
        val vm = demo(); show(vm) { TrainingPlanSlot(vm) }
        tap("Monatsplan"); until("Raster") { shows(hasText("Einheiten in diesem Monat", substring = true)) }
        rule.onAllNodes(hasContentDescription("Monat vor")).onFirst().performClick(); rule.waitForIdle()
        back(); until("zurück") { !shows(hasContentDescription("Monat vor")) }
    }

    @Test fun sollUndIst() {
        val vm = demo()
        val plan = JSONObject("""{"sport":"Ride","title":"Intervalle 3 × 8 min","workoutBlocks":{"blocks":[{"kind":"warmup","durationSec":720},
            {"kind":"interval","repeats":3,"work":{"durationSec":480,"targetPowerWatts":[235,260]},"rest":{"durationSec":360,"targetPowerWatts":[140,175]}},
            {"kind":"cooldown","durationSec":1080}]}}""")
        val json = JSONObject().put("activity", JSONObject().put("sourceActivityId", "demo-ride-0001").put("elapsedSec", 4320))
        show(vm) { TrainingActivitySlot(vm, json, plan) }
        until("Karte") { shows(hasText("Schritte im Zielbereich")) }
    }

    @Test fun planaenderungen() {
        val vm = demo(); val kit = vm.trainingKit
        show(vm) { TrainingPlanSlot(vm) }
        vm.loadPlan(); until("Plan") { (vm.plan.value as? Load.Ok)?.value?.sessions?.isNotEmpty() == true && !(vm.plan.value as Load.Ok).refreshing }
        val changed = (vm.plan.value as Load.Ok).value.sessions.map { JSONObject(it.toString()) }
        val s = changed.first { it.optString("date") > LocalDate.now().toString() && it.optString("sport") != "Rest" && it.optString("status") == "planned" }
        s.put("targetDurationMin", s.optInt("targetDurationMin") + 30)
        rule.runOnUiThread { kit.observe(changed) }
        until("Hinweis") { shows(hasText("Dein Coach hat 1 Einheit geändert")) }
        tap("Dein Coach hat 1 Einheit geändert"); until("Seite") { shows(hasText("länger")) }
        rule.onAllNodes(hasText("Verstanden")).onFirst().performScrollTo().performClick()
        until("weg") { !shows(hasText("Dein Coach hat 1 Einheit geändert")) }
    }
}
