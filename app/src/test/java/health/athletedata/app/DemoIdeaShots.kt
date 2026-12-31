package health.athletedata.app

import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Die echte App im Demo-Modus: Ring zurückblättern, alle Strecken, Woche aus Ringen, 3D und Koppeltag (Bilder in build/demo/). */
@OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xhdpi")
class DemoIdeaShots {
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule val compose = createEmptyComposeRule()

    /** Die ViewModel-Fabrik merkt sich die Application des ersten Tests im Prozess; davor und danach vergessen lassen. */
    @org.junit.After fun forget() {
        val f = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory::class.java
        f.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == f }.forEach { it.isAccessible = true; it.set(null, null) }
    }
    @org.junit.Before fun work() {
        forget()
        val ctx = RuntimeEnvironment.getApplication()
        runCatching { androidx.work.WorkManager.initialize(ctx, androidx.work.Configuration.Builder().setExecutor { it.run() }.build()) }
    }

    private fun settle(n: Int = 12) = repeat(n) { ShadowLooper.idleMainLooper(); Thread.sleep(80); compose.waitForIdle() }
    private fun shot(n: String) = captureScreenRoboImage("build/demo/ideen_$n.png")
    private fun count(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().size
    /** Wartet, bis etwas da ist: Karten und Antworten entstehen im Hintergrund. */
    private fun await(what: String, m: androidx.compose.ui.test.SemanticsMatcher) {
        val end = System.nanoTime() + 45_000_000_000; while (count(m) == 0 && System.nanoTime() < end) settle(2)
        if (count(m) == 0) throw AssertionError("fehlt: $what; zu sehen: " + compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Text)).fetchSemanticsNodes().take(25).map { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text] })
    }
    private fun tap(m: androidx.compose.ui.test.SemanticsMatcher, scroll: Boolean = false) { await("$m", m); compose.onAllNodes(m).onFirst().apply { if (scroll) performScrollTo() }.performClick(); settle(6) }
    /** Ohne Fingertipp: Im Studio holt hier das Textfeld den Fokus und verschiebt die Seite. */
    private fun press(m: androidx.compose.ui.test.SemanticsMatcher) { await("$m", m); compose.onAllNodes(m).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(20) }
    private fun desc(s: String) = hasContentDescription(s, substring = true)

    /** Listen bauen nur sichtbare Zeilen auf; je nach Wochentag steht die gesuchte erst weiter unten. */
    private fun tapRow(m: androidx.compose.ui.test.SemanticsMatcher) {
        await("Liste", hasText("Morgenrunde")); var i = 0
        while (count(m) == 0 && i++ < 10) { runCatching { compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(m) }; settle(2) }
        tap(m)
    }
    /** Lange Ausfahrt mit Koppellauf danach: gibt es in der Demo jede zweite Woche, außerhalb der festen Beispieltage. */
    private fun brickRide() = java.time.LocalDate.now().minusDays(15).let { d -> generateSequence(d) { it.minusDays(1) }.first { it.dayOfWeek.value == 6 && it.toEpochDay() / 7 % 2 == 0L } }

    /** Stil in der Galerie des Studios wählen und sie wieder schließen. */
    private fun style(name: String) {
        press(hasText("Stil") and hasClickAction()); val grid = androidx.compose.ui.test.hasTestTag("stile"); await("Galerie", grid); val card = hasText(name) and hasClickAction()
        var i = 0; while (runCatching { compose.onNode(grid).performScrollToNode(card) }.isFailure && i++ < 60) settle(2)
        press(card); press(hasText("Stil") and hasClickAction())
    }
    private fun values(): Boolean { press(hasText("Inhalt") and hasClickAction()); val on = count(hasText("WERTE")) > 0; press(hasText("Inhalt") and hasClickAction()); return on }

    private fun app(block: () -> Unit) {
        val p = appPrefs(RuntimeEnvironment.getApplication())
        p.edit().clear().putString("lang", "de").putInt("tour_v", 99).putBoolean("today_ring", true).putBoolean("onboarded", true).putBoolean(Demo.PREF, true).commit()
        try { ActivityScenario.launch(MainActivity::class.java).use { settle(); block() } } finally { Demo.end(p); TodayLayout.setRing(p, false) }
    }

    @Test fun ringGoesBackAndRoutesAppear() = app {
        shot("1_ring_heute")
        val days = (1L..6L).map { java.time.LocalDate.now().minusDays(it) }
        val name = days[0].format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM", java.util.Locale.GERMANY))
        tap(desc(name), scroll = true); await("Gestern", hasText("Gestern")); settle(); shot("2_ring_gestern"); assertTrue("Training von gestern geladen", count(hasText("…")) == 0)
        // Alle Einheiten → alle Strecken
        tap(hasText("Fortschritt") and hasClickAction()); tap(hasText("Alle Einheiten")); tap(desc("Alle Strecken in einem Bild"))
        await("Bild aller Strecken", desc("Alle Strecken übereinander")); settle(4); shot("3_alle_strecken")
        assertTrue("Teilen erst, wenn alle Strecken da sind", count(hasText("Bild teilen")) == 0)
        var i = 0; while (count(hasText("Bild teilen")) == 0 && i++ < 400) settle(1)
        tap(hasText("Bild teilen"), scroll = true); await("Studio", hasText("Alle Strecken teilen")); settle(20); shot("4_strecken_teilen")
    }

    /** Fortschritt → Übersicht am Stück: Zeitraum wechseln, weitere Auswertungen aufklappen. */
    @Config(qualifiers = "w400dp-h2600dp-xhdpi")
    @Test fun progressOverview() = app {
        tap(hasText("Fortschritt") and hasClickAction()); await("Sportarten", hasText("Radfahren")); settle(20); shot("8_fortschritt"); assertTrue("Schlaf hat Werte", count(hasText("noch keine Daten", substring = true)) == 0)
        assertTrue(count(hasText("TRAININGSPLAN")) == 0); tap(hasText("12 Wochen") and hasClickAction()); await("Rückblicke bleiben stehen", hasText("Wochenrückblick")); settle(20); shot("8_fortschritt_12")
        tap(hasText("Mehr Auswertungen") and hasClickAction(), scroll = true); settle(10); shot("8_fortschritt_offen"); assertTrue("aufgeklappt", count(hasText("PULSZONEN", substring = true)) > 0)
    }

    /** Alle Bereiche am Stück: Woche und Morgen auf Heute, eine Nährwert-Karte, Trinken mit einem Tipp, Werte mit großer Kurve, gefaltete Nächte. */
    @Config(qualifiers = "w400dp-h2600dp-xhdpi")
    @Test fun calmPages() = app {
        await("Deine Woche", hasText("DEINE WOCHE")); settle(10); shot("20_heute")
        if (java.time.LocalTime.now().hour >= 18) await("Morgen", hasText("MORGEN, ", substring = true))
        tap(hasText("Plan") and hasClickAction()); await("Kacheln", hasText("Wochen-Check")); settle(10); shot("20_plan"); assertTrue("Monatsplan daneben", count(hasText("Monatsplan")) == 1)
        tap(hasText("Ernährung") and hasClickAction()); await("eine Karte", hasText("ENERGIE UND NÄHRWERTE")); settle(10); shot("20_ernaehrung")
        assertTrue(count(hasText("ENERGIEBILANZ", substring = true)) == 0); tap(hasText("So wird gerechnet")); await("Rechnung", hasText("ENERGIEBILANZ", substring = true))
        assertTrue(count(hasText("Rückgängig")) == 0); tap(hasText("+ Glas") and hasClickAction()); await("zurücknehmen", hasText("Rückgängig")); shot("20_ernaehrung_offen"); tap(hasText("Rückgängig"))
        tap(hasText(" l", substring = true) and hasClickAction() and hasContentDescription("Trinken")); await("alle Größen", hasText("Radflasche")); shot("20_trinken")
        tap(hasText("Schlaf") and hasClickAction()); await("Nächte", hasText("weitere Nächte", substring = true)); settle(10); shot("20_schlaf"); tap(hasText("weitere Nächte", substring = true)); await("alle", hasText("Weniger anzeigen"))
        tap(hasText("Fortschritt") and hasClickAction()); tap(hasText("Körper und Trends")); await("Gewicht", hasText("Gewicht")); await("Watt", hasText("Watt pro kg")); settle(20); shot("20_werte")
        tap(hasText("HRV") and hasClickAction()); await("Kurve", hasText("diese Woche", substring = true)); settle(6); shot("20_hrv"); tap(desc("Zurück"))
        tap(hasText("Schlaf") and hasText("h", substring = true) and hasClickAction()); settle(6); shot("20_schlafkurve"); tap(desc("Zurück"))
        tap(hasText("Wunschgewicht festlegen") and hasClickAction()); await("Felder", hasText("von kg")); shot("20_gewicht")
    }

    /** Verbesserungen aus 3.69.0 als ganze Seiten. */
    @Config(qualifiers = "w400dp-h2600dp-xhdpi")
    @Test fun clearPages() = app {
        await("Deine Woche", hasText("DEINE WOCHE")); await("Plan erfüllt", hasText("Plan erfüllt")); settle(10); shot("21_heute")
        assertTrue("Erledigtes nur einmal", count(hasText("Erledigt")) == 0)
        await("Wie war's", hasText("Wie war's?")); tap(hasText("fordernd") and hasClickAction()); tap(hasText("gut") and hasClickAction()); shot("21_bewerten")
        tap(hasText("Sichern") and hasClickAction()); val end = System.nanoTime() + 20_000_000_000; while (count(hasText("Wie war's?")) > 0 && System.nanoTime() < end) settle(2); assertTrue("bewertet", count(hasText("Wie war's?")) == 0)
        tap(hasText("Fortschritt") and hasClickAction()); await("Legende", hasText("Einheiten", substring = true)); settle(10); shot("21_uebersicht")
        tap(hasText("Bestwerte")); await("Bestwert", hasText("auf Bestwert", substring = true)); settle(6); shot("21_bestwerte"); tap(hasText("Laufen") and hasClickAction()); settle(4); shot("21_bestwerte_lauf")
        tap(hasText("Strecken") and hasClickAction()); await("Runde", hasText("Arbeitsweg")); shot("21_strecken"); val file = java.io.File("build/demo/ideen_21_strecken.png"); val symbols = file.readBytes()
        // Die Wartezeit vor dem Laden läuft auf der Uhr des Tests
        repeat(12) { compose.mainClock.advanceTimeBy(300); settle(3) }; shot("21_strecken")
        assertTrue("Umrisse da", !file.readBytes().contentEquals(symbols))
        tap(desc("Suchen")); await("Suchfeld", hasSetTextAction()); compose.onAllNodes(hasSetTextAction()).onLast().performTextInput("ausfahrt"); await("Runde in der Suche", hasText("RUNDE")); settle(6); shot("21_suche")
        tap(hasText("anzeigen", substring = true) and hasClickAction()); settle(4); shot("21_suche_offen"); tap(hasText("in 12 Monaten", substring = true) and hasClickAction()); await("Runde offen", hasText("MONAT FÜR MONAT", substring = true))
        tap(desc("Zurück")); tap(desc("Einstellungen")); tap(hasText("Design") and hasClickAction()); await("Vorschau", hasText("Dunkel")); settle(4); shot("21_design"); assertTrue(count(hasText("Speichern")) == 0)
        tap(desc("Zurück")); tap(hasText("Benachrichtigungen") and hasClickAction()); settle(4); shot("21_mitteilungen")
    }

    @Test fun weekHasRings() = app {
        tap(hasText("Fortschritt") and hasClickAction()); tap(hasText("Wochenrückblick"), scroll = true); await("Story", desc("Teilen")); tap(desc("Teilen"))
        style("Ringe"); await("Ringe gewählt", hasText("Ringe")); shot("5_woche_ringe")
    }

    @Test fun rideHasFilmAndRelief() = app {
        tap(hasText("Fortschritt") and hasClickAction()); tap(hasText("Alle Einheiten")); tapRow(hasText("Lange Ausfahrt") and hasText(health.athletedata.app.ui.prettyDate(brickRide().toString()))); await("Einheit", desc("Teilen")); tap(desc("Teilen"))
        // Erst die drei Vorschläge, dann das Studio
        await("Vorschläge", hasText("Alle Stile, Foto", substring = true)); press(hasText("Alle Stile, Foto", substring = true) and hasClickAction())
        await("Video", hasText("Video")); shot("6_studio"); style("3D"); await("3D gewählt", hasText("Deine Strecke im Raum", substring = true)); assertTrue("3D ohne Frage nach dem Straßennetz", count(hasText("Straßennetz hinter", substring = true)) == 0); shot("6_3d")
        style("Koppeltag"); await("Koppeltag gewählt", hasText("Beide Einheiten", substring = true)); assertTrue(!values()); shot("7_koppeltag")
        // Den Video-Baustein gibt es hier nicht: Die App muss das sauber melden statt abzustürzen
        style("Komplett"); await("Straßennetz-Frage", hasText("Straßennetz hinter", substring = true)); assertTrue(values()); press(hasText("Video") and hasClickAction()); await("Hinweis", hasText("nicht erstellen", substring = true))
        press(hasText("Schließen")); assertTrue(count(hasText("nicht erstellen", substring = true)) == 0)
    }

    @Test fun compareCanBeShared() = app {
        tap(hasText("Fortschritt") and hasClickAction()); tap(hasText("Alle Einheiten")); tapRow(hasText("Lange Ausfahrt"))
        // Ohne Fingertipp: Die Seite lädt noch nach und verschiebt den Knopf
        press(hasText("vergleichen", substring = true, ignoreCase = true) and hasClickAction()); shot("9_auswahl")
        tap(hasText("Lange Ausfahrt") and hasClickAction()); await("Teilen", desc("Vergleich teilen")); settle(10); shot("10_vergleich")
        tap(desc("Vergleich teilen")); await("Studio", hasText("Vergleich teilen")); settle(20); shot("11_vergleich_teilen")
    }

    /** Suche findet Einheiten, Seiten und Einstellungen und führt hin; Streckenbuch, Material und Formkurve sind gefüllt. */
    @Test fun searchLeadsEverywhere() = app {
        fun find(q: String) { tap(desc("Suchen")); await("Suchfeld", hasSetTextAction()); compose.onAllNodes(hasSetTextAction()).onLast().performTextInput(q); settle(4) }
        // Die Seite unter der Suche kann denselben Text enthalten: Der Treffer liegt obenauf, also zuletzt
        fun hit(title: String) { val m = hasText(title) and hasClickAction(); await(title, m); compose.onAllNodes(m).onLast().performClick(); settle(6) }
        find("ausfahrt"); await("Einheit gefunden", hasText("Lange Ausfahrt", substring = true)); shot("11_suche"); await("zusammengefasst", hasText("Zuletzt", substring = true)); tap(hasText("Zuletzt", substring = true) and hasClickAction()); await("Einheit offen", desc("Teilen"))
        await("Ein Satz", androidx.compose.ui.test.hasTestTag("satz")); compose.onNode(androidx.compose.ui.test.hasTestTag("satz")).performScrollTo(); settle(); shot("12_ein_satz"); tap(desc("Zurück")); await("wieder in der Suche", hasSetTextAction()); tap(desc("Zurück"))
        find("material"); hit("Schuhe, Kette und Rad"); await("Knopf", hasText("hinzufügen", substring = true)); Gear.save(appPrefs(RuntimeEnvironment.getApplication()), Gear.Item("x", Gear.Kind.SHOE, "Rote Trainingsschuhe", 0.0, 700, java.time.LocalDate.now().minusDays(90))); await("Kilometer gezählt", hasText("Wochen bei deinem", substring = true)); shot("13_material")
        find("streckenbuch"); hit("Strecken"); await("Runde", hasText("Arbeitsweg")); shot("14_streckenbuch"); tap(hasText("Arbeitsweg")); await("Verlauf", hasText("MONAT FÜR MONAT", substring = true)); shot("15_runde")
        find("saison"); hit("Zielrennen und Saison"); await("Formkurve", hasText("FORM ZUM RENNTAG", substring = true)); compose.onAllNodes(hasText("Am Renntag:", substring = true)).onFirst().performScrollTo(); settle(); shot("16_form")
        find("dunkel"); hit("Design"); settle(8); shot("17_einstellung"); await("Designseite", hasText("Dunkel"))
        Gear.items.value.forEach { Gear.remove(appPrefs(RuntimeEnvironment.getApplication()), it.id) }
    }
}
