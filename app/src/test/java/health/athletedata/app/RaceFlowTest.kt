package health.athletedata.app

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import health.athletedata.app.ui.*
import org.junit.Assert.*
import org.junit.Test

class RaceFlowTest : IdeaBase() {
    private fun click(text: String) { val n = rule.onAllNodes(hasText(text, substring = true)).onFirst(); runCatching { n.performScrollTo() }; n.performClick(); rule.waitForIdle() }
    private fun sees(text: String) = shows(hasText(text, substring = true))
    private fun described(text: String) = shows(hasContentDescription(text, substring = true))

    private fun season(vm: AppViewModel): Season {
        vm.loadSeason()
        until("Saison") { vm.season.value is Load.Ok }
        return (vm.season.value as Load.Ok).value
    }

    @Test fun spickzettelUndFans() {
        val vm = demo(); show(vm) { androidx.compose.foundation.layout.Column { RaceSeasonSlot(vm) } }
        season(vm)
        until("Eingang") { sees("Spickzettel") }
        click("Spickzettel")
        until("Zettel") { described("km 0:") }
        click("Breit")
        assertTrue(described("km 0:"))
        back()
        until("zurück") { sees("Für deine Fans") }
        click("Für deine Fans")
        until("Startzeit fehlt") { sees("Startzeit wählen") || sees("Startzeit ändern") }
        if (sees("Startzeit wählen")) { click("Startzeit wählen"); click("Übernehmen") }
        until("Karte") { described("Geschätzte Zeiten") }
        click("Orte eintragen")
        assertTrue(sees("Startnummer"))
        back()
        until("zurück") { sees("Spickzettel") }
    }

    @Test fun vergleichOeffnet() {
        val vm = demo(); show(vm) { androidx.compose.foundation.layout.Column { RaceSeasonSlot(vm) } }
        val s = season(vm)
        until("Eingang") { sees("Vorbereitung im Vergleich") }
        vm.raceKit.choosePast(s.raceDate.minusWeeks(52))
        click("Vorbereitung im Vergleich")
        until("Vergleich") { sees("HEUTE IM VERGLEICH") || sees("Heute im Vergleich") }
        back()
        until("zurück") { sees("Spickzettel") }
    }

    @Test fun jahrUndZeiten() {
        val vm = demo(); show(vm) { androidx.compose.foundation.layout.Column { RaceProgressSlot(vm) } }
        click("Dein Jahr als Kurve")
        until("Kurve") { sees("in diesem Jahr") }
        click("Rad")
        until("km") { sees("km in diesem Jahr") }
        back()
        click("Wann du trainierst")
        until("Zeiten") { sees("Uhrzeit") || sees("Am liebsten") }
        back()
        until("zurück") { sees("Dein Jahr als Kurve") }
    }
}
