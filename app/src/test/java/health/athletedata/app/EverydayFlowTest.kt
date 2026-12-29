package health.athletedata.app

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import health.athletedata.app.ui.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EverydayFlowTest : IdeaBase() {
    @Test fun muskelkarte() {
        val vm = demo(); show(vm) { EverydayStrengthSlot(vm) }
        rule.onNodeWithText("Muskelkarte").performClick()
        until("Sätze") { shows(hasText("28 Tage")) }
        rule.onNodeWithText("28 Tage").performClick()
        until("28") { shows(hasText("SÄTZE IN 28 TAGEN")) }
        back(); assertTrue(vm.extra.value.isEmpty())
    }

    @Test fun einkaufsliste() {
        val vm = demo(); show(vm) { EverydayFoodWeekSlot(vm) }
        rule.onNodeWithText("Einkaufsliste").performClick()
        until("Eingabe") { shows(hasSetTextAction()) }
        rule.onNode(hasSetTextAction()).performScrollTo().performTextInput("Kaffee")
        rule.onNodeWithText("Dazu").performScrollTo().performClick()
        until("Eintrag") { shows(hasText("Kaffee")) }
        rule.onNodeWithText("Kaffee").performScrollTo().performClick()
        assertTrue("own:kaffee" in vm.everydayKit.done.value)
        rule.onNodeWithContentDescription("Kaffee löschen").performClick()
        assertTrue(vm.everydayKit.own.value.isEmpty())
        back(); assertTrue(vm.extra.value.isEmpty())
    }

    @Test fun einsprechen() {
        val vm = demo(); show(vm) { EverydayFoodSlot(vm) }
        rule.onNodeWithText("Einfach einsprechen").performClick()
        until("Feld") { shows(hasSetTextAction()) }
        rule.onNode(hasSetTextAction()).performTextInput("500 ml Wasser und das linke Knie zwickt")
        until("Vorschau") { shows(hasText("500 ml")) }
        assertTrue(vm.drinks.value.isEmpty())
        rule.onNodeWithText("Eintragen").performScrollTo().performClick()
        until("fertig") { shows(hasText("Eingetragen.")) }
        assertEquals(500, vm.drinks.value.single().ml)
        assertEquals("Knie" to "L", vm.notes.value.first().let { it.area to it.side })
        back(); assertTrue(vm.extra.value.isEmpty())
    }

    @Test fun gemerkt() {
        val vm = demo()
        val json = JSONObject().put("activity", JSONObject().put("date", "2026-12-14").put("name", "Testrunde").put("sportType", "cycling").put("distanceMeters", 40000))
        show(vm) { EverydayActivitySlot(vm, json); EverydayListSlot(vm) }
        assertTrue(!shows(hasText("Gemerkte Einheiten")))
        rule.onNodeWithContentDescription("Einheit merken").performClick()
        rule.onNodeWithText("+ Schlagwort").performClick()
        rule.onNodeWithText("Rennen").performClick()
        until("Eingang") { shows(hasText("Gemerkte Einheiten")) }
        rule.onNodeWithText("Gemerkte Einheiten").performClick()
        until("Liste") { shows(hasText("Testrunde")) }
        assertEquals(listOf("Rennen"), Starred.load(appPrefs(app).getString("session_marks", null)).values.single().tags)
        rule.onNodeWithText("Testrunde").performClick()
        assertEquals("session:2026-12-14|Testrunde", vm.extra.value.last())
        back(); back(); assertTrue(vm.extra.value.isEmpty())
    }

    @Test fun mitteilungen() {
        val vm = demo(); show(vm) { EverydayTodaySlot(vm) }
        rule.onNodeWithContentDescription("Mitteilungen, 2 neu").performClick()
        until("Liste") { shows(hasText("Dein Plan für heute")) }
        back(); assertTrue(vm.extra.value.isEmpty())
        until("gelesen") { shows(hasContentDescription("Mitteilungen")) }
        rule.onNodeWithContentDescription("Mitteilungen").performClick()
        rule.onNodeWithText("Dein Plan für heute").performClick()
        rule.waitForIdle()
        assertEquals(1, vm.tabNav.value); assertTrue(vm.extra.value.isEmpty())
        rule.onNodeWithContentDescription("Mitteilungen").performClick()
        until("Löschen") { shows(hasText("Alle löschen")) }
        rule.onNodeWithText("Alle löschen").performScrollTo().performClick()
        rule.onNodeWithText("Löschen").performClick()
        assertTrue(vm.everydayKit.inbox.value.isEmpty())
    }
}
