package health.athletedata.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import health.athletedata.app.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Indoor-Strecken, wiedererkannte Kurse, Weltkarte, Vergleich, Neujahr und Funktionen in der Suche. Alles erfunden. */
class IndoorTest : IdeaBase() {
    private val day = LocalDate.parse("2026-10-10")
    private fun ride(id: String, name: String, km: Double, d: LocalDate = day, indoor: Boolean = true, sport: String = "ride") = RouteBook.Item(id, if (indoor) "rouvy" else "garmin", d, sport, name, km, km * 120, 0.0, indoor)
    private fun at(seed: Int, km: Double, lat: Double, lng: Double) = YearReelTest.loop(seed, km).map { RouteShape.Point(it.lat - 50 + lat, it.lng - 10 + lng) }
    private val coast = at(5, 90.0, 43.8, 7.2); private val cape = at(9, 45.0, -33.9, 18.7); private val island = at(14, 60.0, 19.7, -155.6); private val alps = at(21, 40.0, 46.6, 8.4)

    // ---------- Weltkarte ----------
    @Test fun worldKnowsItsCountries() { val w = World.all(app); assertTrue("${w.size}", w.size > 200)
        fun of(lat: Double, lng: Double) = World.spot(lat, lng, w)
        assertEquals("DE", of(51.0, 10.0)?.code); assertEquals("CH", of(46.8, 8.2)?.code); assertEquals("Lesotho ist ausgespart", "LS", of(-29.5, 28.2)?.code); assertEquals("ZA", of(-33.5, 20.0)?.code); assertEquals("AU", of(-25.0, 134.0)?.code)
        assertEquals("Hawaii" to "US", of(19.7, -155.6)?.let { it.name to it.code }); assertEquals("Balearen", of(39.6, 2.9)?.name); assertEquals("knapp vor der Küste", "FR", of(43.65, 7.3)?.code)
        assertNull("mitten im Meer", of(30.0, -40.0)); assertNull(of(-11.65, 166.95)?.code); assertEquals("Watopia", of(-11.65, 166.95)?.name)
        w.forEach { c -> c.rings.forEach { r -> assertTrue(c.code, r.size >= 6 && (0 until r.size step 2).all { r[it] in -200f..200f && r[it + 1] in -91f..91f }) } } }

    private val items = listOf(ride("a", "Küstenrunde", 90.0, day.minusMonths(6)), ride("b", "Kap-Rundfahrt", 45.0, day.minusMonths(1)), ride("c", "Inselkurs", 60.0), ride("d", "Alpenpass", 40.0, day.plusMonths(1)), ride("e", "Küstenrunde", 30.0, day.plusMonths(1)), ride("f", "1 h Easy", 35.0, day.plusMonths(2)),
        ride("g", "Laufband", 9.0, sport = "run"), ride("h", "Vorjahr", 80.0, day.minusYears(1))) + (1..9).map { ride("o$it", "Hausrunde", 60.0 + it * 12, LocalDate.of(2026, it, 12), indoor = false) }
    private val ways = mapOf("a" to coast, "b" to cape, "c" to island, "d" to alps, "e" to coast).mapValues { listOf(it.value) }
    private fun inside() = YearInside.of(RouteBook.State(RouteBook.Span.YEAR, items, ways), 2026, World.all(app))
    @Test fun yearInsideCounts() { val x = inside()
        assertEquals(300.0, x.inKm, 0.01); assertEquals(1080.0, x.outKm, 0.01); assertEquals(22, x.percent); assertEquals("April: 90 km an einem Tag", 3, x.top)
        assertEquals("in der Reihenfolge des ersten Besuchs", listOf("FR", "ZA", "US", "CH"), x.places.map { it.code }); assertEquals("beide Fahrten am selben Ort", 120.0, x.places[0].km, 0.01); assertEquals(4, x.countries); assertEquals("Frankreich", x.groups[0].name)
        val none = YearInside.of(RouteBook.State(RouteBook.Span.YEAR, items.filter { !it.indoor }), 2026, World.all(app)); assertNull(none.percent); assertTrue(none.places.isEmpty())
        assertTrue("ausgeblendet zählt nicht", YearInside.of(RouteBook.State(RouteBook.Span.YEAR, items, ways), 2026, World.all(app)) { it.indoor }.let { it.inKm == 0.0 && it.places.isEmpty() }) }
    @Test fun scenesInEveryStyle() { val base = YearReelTest.data(); val d = YearReel.Data(2026, base.share, base.pages, base.legs, inside()); val one = YearReel.Data(2026, base.share, base.pages, base.legs, YearInside(List(12) { 100.0 }, List(12) { 0.0 }, inside().places.take(1)))
        val s = YearReel.scenes(d).associateBy { it.key }; assertTrue("Vier Länder", "4 Ländern" in s.getValue("world").text); assertEquals("April", s.getValue("inout").facts[2].second)
        YearReel.Style.entries.forEach { st -> listOf("world", "inout").forEach { k -> save("171_${k}_${st.key}", YearReel.picture(app, d, st, s.getValue(k))) } }
        val few = YearReel.scenes(one); assertTrue(few.none { it.key == "inout" }); assertEquals("Ort", few.first { it.key == "world" }.unit); save("171_world_einer", YearReel.picture(app, one, YearReel.Style.GLOW, few.first { it.key == "world" }))
        assertTrue(YearReel.scenes(base).none { it.key == "world" || it.key == "inout" }) }
    private fun save(n: String, b: android.graphics.Bitmap) = java.io.File("build/screenshots/$n.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    // ---------- Kurse ----------
    @Test fun coursesNeedARealName() {
        assertTrue(GpxMatch.course("Challenge Musterstadt", "ROUVY - Challenge Musterstadt | Germany")); assertTrue(GpxMatch.course("Küstenrunde", "Küstenrunde 2"))
        assertFalse("nur der Veranstalter", GpxMatch.course("Challenge", "Challenge Musterstadt")); assertFalse(GpxMatch.course("Challenge Musterstadt", "Challenge Beispielort"))
        assertFalse(GpxMatch.course("Indoor Cycling", "Rouvy Indoor Cycling")); assertFalse(GpxMatch.course("activity", "Morning Ride Activity")); assertFalse(GpxMatch.course("1 h Easy", "1 h Easy")); assertFalse(GpxMatch.course("", ""))
        val e = OwnRoute.Entry("activity_1234567", coast, mapOf("a" to 90.0), setOf("Küstenrunde")); val other = OwnRoute.Entry("Küstenrunde lang", coast.reversed(), mapOf("z" to 90.0))
        assertSame("Name der früheren Einheit zählt", e, Courses.match(ride("n", "ROUVY - Küstenrunde", 30.0), listOf(e))); assertNull("zwei Strecken kommen in Frage", Courses.match(ride("n", "Küstenrunde lang", 30.0), listOf(e, other)))
        assertNull("viel länger als der Kurs", Courses.match(ride("n", "Küstenrunde", 900.0 * 90), listOf(e))); assertSame(e, Courses.match(ride("n", "Küstenrunde", 30.0), listOf(OwnRoute.Entry("x", coast, mapOf("a" to 1.0)).let { e })))
    }
    @Test fun titlesSurviveSaving() { val p = appPrefs(app); OwnRoute.load(p); assertTrue(OwnRoute.add(p, "a", 90.0, "Datei", coast, "Küstenrunde")); assertTrue(OwnRoute.add(p, "b", 30.0, "Datei", coast, "Küstenrunde kurz")); OwnRoute.load(p)
        val e = OwnRoute.entries.value.single(); assertEquals(setOf("a", "b"), e.ids.keys); assertEquals(setOf("Küstenrunde", "Küstenrunde kurz"), e.titles); OwnRoute.remove(p, "a"); OwnRoute.remove(p, "b"); assertTrue(OwnRoute.entries.value.isEmpty())
        val f = Courses.Fresh("a", null, day, "Küstenrunde", "Datei", 30.0, true); Courses.save(p, listOf(f, f.copy(id = "b", twin = "c"))); assertEquals(listOf(f, f.copy(id = "b", twin = "c")), Courses.fresh(p)); Courses.refuse(p, "q"); assertEquals(setOf("q"), Courses.refused(p)) }
    @Test fun courseCard() { var ok = 0; val undone = mutableListOf<String>(); val f = Courses.Fresh("a", null, day, "ROUVY - Küstenrunde", "Küstenrunde", 48.2, true)
        show { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { CourseCard(listOf(f), { ok++ }, { undone += it.id }, { coast }, {}); CourseCard(listOf(f.copy(id = "b"), f.copy(id = "c", course = "Kap-Rundfahrt")), {}, { undone += it.id }, { if (it.id == "b") coast else cape }, {}) } }
        snap("172_kurs"); rule.onAllNodesWithText("Passt")[0].performClick(); assertEquals(1, ok); rule.onAllNodesWithText("Rückgängig")[0].performClick(); rule.onAllNodesWithText("Rückgängig")[2].performClick(); assertEquals(listOf("a", "c"), undone) }

    // ---------- Seite ----------
    @Test fun indoorPage() { var add = ""; var open = ""; val list = items.filter { it.indoor }
        val s = IndoorKit.State(items = list, ways = list.associate { it.id to ways[it.id]?.first().orEmpty() }, done = true)
        show { CardScroll(spacing = 12.dp) { IndoorContent(s, listOf(OwnRoute.Entry("Küstenrunde", coast, mapOf("a" to 90.0, "e" to 30.0)), OwnRoute.Entry("Inselkurs", island, mapOf("c" to 60.0))), gpx = { GpxContent(null) }, onAdd = { add = it.id }) { open = it.id } } }
        rule.onNodeWithText("5 von 8").assertExists(); snap("173_indoor"); rule.onAllNodesWithText("GPX wählen")[0].performClick(); assertEquals("f", add); rule.onNodeWithText("2 Einheiten", substring = true).assertExists(); rule.onNodeWithText("1 h Easy").performClick(); assertEquals("f", open) }
    @Test fun pagesOpenInTheDemo() { val vm = demo(); show(vm) {}
        vm.openExtra(INDOOR); until("Liste") { vm.indoorKit.state.value.let { it.done || it.error != null } }; assertNull(vm.indoorKit.state.value.error); snap("173_indoor_demo"); back()
        vm.openExtra(GPX); rule.waitForIdle(); rule.onNodeWithText("Im Demo-Modus geht das nicht").assertExists(); back()
        vm.openExtra(NEWYEAR); until("Ziele") { shows(hasText("Übernehmen")) }; snap("175_ziele_demo"); rule.onNodeWithText("Übernehmen").performClick(); rule.waitForIdle(); assertTrue(OwnGoals.entries.value.count { it.year } >= 2); assertTrue(vm.extra.value.isEmpty()); OwnGoals.load(appPrefs(app).also { it.edit().remove("own_goals").commit() }) }

    // ---------- Vergleich ----------
    private fun trace(kmh: Double, km: Double, w: Double, hr: Double): RideStream.Data { val n = (km / kmh * 360).toInt(); fun wave(b: Double, a: Double) = (0..n).map <Int, Double?> { b + a * kotlin.math.sin(it * kmh / 900) }
        return RideStream.Data((0..n).map { it * 10 }, wave(w, 25.0), wave(hr, 5.0), List(n + 1) { null }, List(n + 1) { null }, (0..n).map { it * kmh / 360 }, List(n + 1) { null }) }
    @Test fun compareStopsWhereBothAre() { val c = CourseCompare.of("Küstenrunde", day, "Küstenrunde", trace(30.0, 90.0, 150.0, 140.0), trace(33.0, 45.0, 170.0, 136.0))!!
        assertEquals(45.0, c.km, 0.2); assertFalse(c.whole); assertEquals("90 gegen 81,8 Minuten", 491.0, c.gain, 15.0); assertEquals(150.0, c.watts!!.first, 8.0); assertEquals(170.0, c.watts!!.second, 8.0); assertEquals(-4.0, c.hr!!.second - c.hr!!.first, 2.0); assertEquals(60, c.lines!!.first.size)
        assertNull("ohne Strecke im Verlauf", CourseCompare.of("x", day, "x", trace(30.0, 1.0, 1.0, 1.0), trace(30.0, 40.0, 1.0, 1.0)))
        var over = 0; val slow = CourseCompare.of("Kap-Rundfahrt", day, "x", trace(30.0, 45.0, 150.0, 140.0), trace(29.6, 45.0, 146.0, 145.0))!!; assertTrue(slow.whole)
        show { CardScroll(spacing = 12.dp) { CourseCompareCard(c) { over++ }; CourseCompareCard(slow) } }; snap("174_vergleich"); rule.onNodeWithText("min schneller", substring = true).assertExists(); rule.onNodeWithText("Übereinanderlegen und teilen").performClick(); assertEquals(1, over) }

    // ---------- Neujahr ----------
    @Test fun newYearSuggestsALittleMore() { val p = appPrefs(app); val first = LocalDate.of(2027, 1, 1)
        assertTrue(NewYear.show(first, p)); assertFalse(NewYear.show(LocalDate.of(2026, 12, 31), p)); assertFalse(NewYear.show(LocalDate.of(2027, 1, 15), p)); NewYear.seen(first, p); assertFalse(NewYear.show(first.plusDays(3), p)); assertTrue(NewYear.show(first.plusYears(1), p))
        assertEquals(340.0, NewYear.next(320.0), 0.0); assertEquals(6500.0, NewYear.next(5900.0), 0.0); assertEquals(30.0, NewYear.next(25.0), 0.0); assertEquals(5.0, NewYear.next(4.0), 0.0); (3..9000 step 7).forEach { assertTrue("$it", NewYear.next(it.toDouble()) > it) }
        val s = YearReelTest.data().share; val ideas = NewYear.ideas(s); assertEquals(OwnGoals.What.HOURS, ideas[0].what); assertTrue(ideas.size >= 4)
        var taken = emptyList<NewYear.Idea>(); var closed = 0
        show { CardScroll(spacing = 12.dp) { NewYearCard(s) { closed++ }; NewYearGoals(s, onTake = { taken = it }) } }; snap("175_neujahr")
        rule.onNodeWithContentDescription("Schließen").performClick(); assertEquals(1, closed); rule.onAllNodes(isToggleable())[2].performClick(); rule.onAllNodes(isToggleable())[0].performClick(); rule.onNodeWithText("Übernehmen").performScrollTo().performClick(); assertEquals(listOf(ideas[1].what, ideas[2].what), taken.map { it.what }) }
    @Test fun neverMoreThanFourGoals() { val s = YearReelTest.data().share; var taken = emptyList<NewYear.Idea>(); val had = listOf(OwnGoals.Goal(OwnGoals.What.HOURS, false, 8.0), OwnGoals.Goal(OwnGoals.What.RUN, false, 20.0), OwnGoals.Goal(OwnGoals.What.RIDE, true, 3000.0))
        show { CardScroll { NewYearGoals(s, had, onTake = { taken = it }) } }; val n = rule.onAllNodes(isToggleable()).fetchSemanticsNodes().size
        (0 until n).forEach { i -> val x = rule.onAllNodes(isToggleable())[i]; if (runCatching { x.assertIsOff() }.isSuccess) x.performClick() }; rule.onNodeWithText("Übernehmen").performScrollTo().performClick(); assertEquals(2, taken.size); assertTrue(taken.any { it.what == OwnGoals.What.RIDE }) }

    // ---------- Suche ----------
    @Test fun searchFindsFeatures() { val gone = mutableListOf<SearchGo>()
        show { SearchContent(emptyList(), start = "widget", focus = false) { gone += it } }
        rule.onNodeWithText("Funktionen", ignoreCase = true).assertExists(); snap("176_suche_widget"); rule.onNodeWithText("Widget „Deine Woche“").performClick(); rule.onNodeWithText("Hinzufügen").assertExists(); rule.onNodeWithText("Schließen").performClick()
        val i = searchIndex(emptyList()); fun top(q: String) = Finder.find(q, i).first()
        assertEquals("x:$GPX", (top("gpx").value.go as SearchGo.Page).key); assertEquals("Wecker stellen", top("wecker").title); assertEquals("Indoor-Strecken", top("ohne strecke").title); assertTrue(Finder.find("widget", i).size >= 6); assertEquals(8, features().count { it.widget != null })
        features().forEach { f -> assertTrue(f.title, f.page != null || f.how != null); f.page?.takeIf { it.startsWith("settings:") }?.let { p -> assertTrue(p, settingsPages().any { it.first == p.removePrefix("settings:") }) } } }
    @Test fun searchForGpx() { var go: SearchGo? = null; show { SearchContent(emptyList(), start = "gpx", focus = false) { go = it } }; snap("176_suche_gpx"); rule.onNodeWithText("Indoor-Strecken").performClick(); assertEquals("x:$INDOOR", (go as SearchGo.Page).key) }

    // ---------- Teilen aus anderen Apps ----------
    @Test fun sharedFilesOnlyFromOtherApps() { val me = app.packageName; val a = Uri.parse("content://dateien/1"); val b = Uri.parse("content://dateien/2"); val own = Uri.parse("content://$me.share/x"); val path = Uri.parse("file:///data/data/$me/shared_prefs/x.xml")
        assertEquals(listOf(a), GpxShareActivity.files(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, a), me)); assertEquals(listOf(a, b), GpxShareActivity.files(Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(a, own, b, path, a)), me))
        assertEquals(listOf(b), GpxShareActivity.files(Intent(Intent.ACTION_VIEW, b), me)); assertTrue(GpxShareActivity.files(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, path), me).isEmpty()); assertTrue(GpxShareActivity.files(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "Hallo"), me).isEmpty())
        val c = org.robolectric.Robolectric.buildActivity(GpxShareActivity::class.java, Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, a)).create().get(); assertTrue(c.isFinishing)
        val next = org.robolectric.Shadows.shadowOf(c).nextStartedActivity; assertEquals(MainActivity::class.java.name, next.component?.className); assertEquals(listOf(a), GpxShareActivity.passed(next, me)); assertTrue(GpxShareActivity.passed(Intent(), me).isEmpty())
        // Beide Wege stehen im Manifest
        listOf("application/gpx+xml", "application/octet-stream", "text/xml").forEach { m -> assertTrue(m, app.packageManager.queryIntentActivities(Intent(Intent.ACTION_SEND).setType(m).addCategory(Intent.CATEGORY_DEFAULT), 0).any { it.activityInfo.name == GpxShareActivity::class.java.name }) }
        assertTrue(app.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW).setDataAndType(a, "application/gpx+xml").addCategory(Intent.CATEGORY_DEFAULT), 0).any { it.activityInfo.name == GpxShareActivity::class.java.name }) }

    /** Eine falsche Zuordnung lässt sich auf eine andere Einheit verschieben. */
    @Test fun changeToAnotherSession() = runBlocking { val vm = demo(); val list = listOf(ride("x", "Küstenrunde", 90.0), ride("y", "Rolle", 40.0, day.plusDays(1)), ride("z", "Hausrunde", 60.0, indoor = false)); val f = OwnRoute.File("Küste", coast)
        assertEquals(listOf("y", "z"), GpxMatch.others(f, list, "x").map { it.id })
        OwnRoute.add(appPrefs(app), "x", 90.0, "Küste", coast); vm.twins["x"] = "x2"; OwnRoute.add(appPrefs(app), "x2", 90.0, "Küste", coast); vm.unassign("x"); assertTrue("auch die zweite Kennung", OwnRoute.of("x") == null && OwnRoute.of("x2") == null) }
}
