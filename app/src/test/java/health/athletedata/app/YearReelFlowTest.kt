package health.athletedata.app

import androidx.compose.ui.test.*
import health.athletedata.app.ui.YearRecapScreen
import health.athletedata.app.ui.YearReelScreen
import org.junit.Assert.*
import org.junit.Test

/** Stil, Szenen und Reel im Jahresrückblick bedienen. */
class YearReelFlowTest : IdeaBase() {
    private fun drawn() { repeat(6) { rule.waitForIdle(); Thread.sleep(350) }; rule.waitForIdle() }
    @Test fun stilWirdGemerktUndSzenenLassenSichWaehlen() { val d = YearReelTest.data(); var closed = false
        show { YearReelScreen(d, { closed = true }) }; drawn(); snap("r10_jahr_story")
        rule.onNodeWithText("Magazin").performClick(); drawn(); snap("r11_jahr_magazin"); assertEquals("mag", appPrefs(app).getString("year_style", null))
        rule.onNodeWithText("Als Reel posten").performClick(); drawn(); snap("r12_reel_studio"); assertTrue(shows(hasText("22 Sekunden")) || shows(hasText("Sekunden", substring = true)))
        rule.onNodeWithText("Jahresuhr").performClick(); assertEquals("clock", appPrefs(app).getString("year_style", null))
        rule.onNodeWithText("Kilometer").performScrollTo().performClick(); assertTrue("km" in appPrefs(app).getStringSet("year_off", null)!!); assertTrue("sleep" in appPrefs(app).getStringSet("year_off", null)!!)
        rule.onNodeWithText("Erholung").performScrollTo().performClick(); assertFalse("sleep" in appPrefs(app).getStringSet("year_off", null)!!); drawn(); snap("r13_reel_auswahl")
        back(); assertTrue(shows(hasText("Als Reel posten"))); assertFalse(closed); assertNotNull(Backup.summary(org.json.JSONObject().put("atmeo_backup", 1).put("prefs", org.json.JSONObject().put("year_style", "mag")))!!.single()) }
    @Test fun demoZeigtDenRueckblick() { val vm = demo(); show(vm) { YearRecapScreen(vm) {} }; until("Rückblick") { shows(hasText("Als Reel posten")) }; fun ready() = vm.routeBook.value.let { it.items.isNotEmpty() && !it.busy }
        repeat(5) { if (!ready()) runCatching { until("Strecken") { ready() } } }; assertTrue(ready()); drawn(); snap("r14_demo") }
}
