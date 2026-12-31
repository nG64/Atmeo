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
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config

class RideFlowTest : IdeaBase() {
    private fun tap(text: String) { rule.onAllNodes(hasText(text)).onFirst().performScrollTo().performClick(); rule.waitForIdle() }
    private fun sees(text: String) = until(text) { shows(hasText(text, substring = true)) }

    @Test fun anstiegeInDerEinheit() {
        val vm = demo(); vm.rideKit.put("77", rideHills())
        val json = JSONObject().put("activity", JSONObject().put("sourceActivityId", "77").put("sportType", "Ride").put("name", "Testrunde").put("date", "2026-05-01"))
        show(vm) { androidx.compose.foundation.layout.Column { ExtraFrame("Einheit", {}) { RideActivitySlot(vm, json) } } }
        sees("alle 5 anzeigen"); tap("alle 5 anzeigen"); sees("weniger anzeigen")
        tap("Abschnitt markieren"); sees("Name des Abschnitts")
    }

    @Test fun abschnittAnlegenSuchenLoeschen() {
        val vm = demo(); vm.rideKit.put("77", rideHills())
        show(vm) { ExtraFrame("Strecken", {}) { RouteTools(null, vm) } }
        tap("Eigene Abschnitte"); sees("Noch keine Abschnitte")
        vm.openExtra("newsegment:77|garmin"); sees("Name des Abschnitts")
        rule.onAllNodes(hasSetTextAction()).onFirst().performScrollTo().performTextInput("Waldweg"); tap("Abschnitt speichern")
        sees("DEINE ZEITEN")
        assertEquals(1, vm.rideKit.segments.value.single().tries.size)
        tap("Frühere Einheiten durchsuchen")
        // 40 Einheiten brauchen länger als die übliche Wartezeit
        repeat(600) { rule.waitForIdle(); if (vm.rideKit.search.value?.running == true) Thread.sleep(100) }
        sees("Einheiten geprüft")
        tap("Löschen"); tap2("Ja, löschen")
        until("gelöscht") { vm.rideKit.segments.value.isEmpty() }
        back(); sees("Eigene Abschnitte")
    }

    private fun tap2(text: String) { rule.onAllNodes(hasText(text)).onFirst().performClick(); rule.waitForIdle() }

    @Test fun reifendruckMerktSich() {
        val vm = demo()
        show(vm) { ExtraFrame("Material", {}) { RideGearSlot(vm) } }
        tap("Reifendruck"); sees("Reifenbreite")
        tap("Nass"); assertTrue(vm.rideKit.tyres.value.wet)
        assertTrue(appPrefs(app).getString("tyre_setup", "")!!.contains("\"wet\":true"))
        back(); sees("Startwert für vorne und hinten")
    }

    @Test fun windSeite() {
        val vm = demo()
        show(vm) { ExtraFrame("Strecken", {}) { RouteTools(null, vm) } }
        tap("Wind auf der Runde"); sees("Gerade aus Nordwesten")
        back(); sees("Eigene Abschnitte")
    }

    @Config(qualifiers = "w411dp-h1400dp-420dpi")
    @Test fun testtagSpeichert() {
        val vm = demo()
        show(vm) { ExtraFrame("Bestwerte", {}) { RideBestsSlot(vm) } }
        tap("Testtag"); sees("20-Minuten-Test")
        rule.onAllNodes(hasSetTextAction()).onFirst().performScrollTo().performTextInput("272")
        sees("neue Schwelle"); tap("Zonen übernehmen"); tap2("Ja, speichern")
        sees("Gespeichert bei athletedata")
        back(); sees("Schwellen messen")
    }
}
