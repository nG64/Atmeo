package health.athletedata.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Bedienung rund um Video, 3D, Vergleich, Koppeltag, Strecken-Sammlung und Ringwoche; Daten aus der Demo (erfunden). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class ShareIdeaUiShots {
    @Before fun setUp() { I18n.lang = System.getenv("ATMEO_LANG") ?: "de"; health.athletedata.app.ui.ThemeState.mode = "dark"; health.athletedata.app.ui.ThemeState.dynamic = false; health.athletedata.app.ui.Motion.enabled = false }
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private val today = LocalDate.parse("2026-12-20")
    private val demo by lazy { Demo({ File("src/main/assets/demo/$it").readText() }, { today }, {}) }
    private fun call(n: String, vararg a: Pair<String, Any>) = JSONObject(demo.respond(n, JSONObject().apply { a.forEach { (k, v) -> put(k, v) } }))
    // Die leere Test-Activity steckt nur im Debug-Manifest; so laufen die Bilder auch in der Release-Variante
    @get:Rule(order = -1) val freshCompose = FreshCompose()
    @get:Rule(order = 0) val testActivity = object : org.junit.rules.ExternalResource() {
        override fun before() {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
            val cn = android.content.ComponentName(app, androidx.activity.ComponentActivity::class.java)
            val pm = org.robolectric.Shadows.shadowOf(app.packageManager)
            pm.addActivityIfNotPresent(cn)
            pm.addIntentFilterForActivity(cn, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
        }
    }
    @get:Rule(order = 1) val rule = createComposeRule()
    private var page by mutableStateOf<@Composable () -> Unit>({})
    private var set = false
    /** Karten entstehen im Hintergrund: warten, bis die Vorschau da ist ([ready] = ihre Beschreibung). */
    private fun shot(file: String, ready: String? = null, content: @Composable () -> Unit) {
        page = content
        if (!set) { set = true; rule.setContent { AthleteTheme { Column(Modifier.fillMaxSize().background(Bg)) { page() } } } }
        rule.waitForIdle()
        if (ready != null) { rule.waitUntil(30_000) { rule.onAllNodesWithContentDescription(ready).fetchSemanticsNodes().isNotEmpty() } }
        repeat(5) { Thread.sleep(60); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/screenshots/$file.png")
    }

    private val PIC = "Alle Strecken übereinander"
    private fun book(part: Int = Int.MAX_VALUE, span: RouteBook.Span = RouteBook.Span.YEAR): RouteBook.State {
        val (a, b) = RouteBook.range(span, today)
        val items = RouteBook.chunks(a, b).flatMap { (x, y) -> RouteBook.items(call("garmin_get_activities", "start_date" to x.toString(), "end_date" to y.toString(), "limit" to 500)) }
        return RouteBook.State(span, items, items.take(part).associate { it.id to RouteBook.cut(RouteShape.parse(call("get_activity_stream", "source_activity_id" to it.id, "channels" to "lat,lng")), it.id) })
    }

    @Test fun routesLoading() { val s = book(24); shot("150a_alle_strecken_laden", PIC) { health.athletedata.app.ui.RoutesPictureContent(s, RouteBook.Span.YEAR, today = today) } }
    @Test fun routesDone() { val s = book(); shot("150b_alle_strecken", PIC) { health.athletedata.app.ui.RoutesPictureContent(s, RouteBook.Span.YEAR, today = today) } }
    @Test fun routesDoneLight() { val s = book(span = RouteBook.Span.QUARTER); health.athletedata.app.ui.ThemeState.mode = "light"
        try { shot("150c_alle_strecken_hell", PIC) { health.athletedata.app.ui.RoutesPictureContent(s, RouteBook.Span.QUARTER, today = today) } } finally { health.athletedata.app.ui.ThemeState.mode = "dark" } }
    /** Wie bei echten Konten: Aufzeichnungen erst seit September, kurze Runden ums Haus, eine Tour ganz woanders. */
    @Test fun routesSinceSeptember() { val s = book(); val from = java.time.LocalDate.of(RouteBook.year(today), 9, 15); val late = s.items.filter { it.date >= from }; val far = late.first { it.sport == "ride" }
        val none = s.items.filter { it.date < from }.map { it.id }.toSet(); val short = late.filter { it.sport == "run" }.take(3).map { it.id }.toSet()
        val ways = s.ways.mapValues { (id, w) -> when (id) { in none, in short -> emptyList(); far.id -> w.map { p -> p.map { RouteShape.Point(it.lat + 2, it.lng + 1) } }; else -> w } }
        shot("150f_alle_strecken_seit", PIC) { health.athletedata.app.ui.RoutesPictureContent(s.copy(ways = ways, none = none), RouteBook.Span.YEAR, today = today) } }
    @Test fun routesEmpty() = shot("150d_alle_strecken_leer") { health.athletedata.app.ui.RoutesPictureContent(RouteBook.State(RouteBook.Span.YEAR), RouteBook.Span.YEAR, today = today) }
    @Test fun routesRow() = shot("150e_strecken_reiter") { health.athletedata.app.ui.RoutesContent(Progress.routes(call("garmin_get_activities")), onPicture = {}) }

    private fun detail(id: String) = call("get_activity_detail", "source_activity_id" to id)
    private fun way(id: String) = RouteShape.parse(call("get_activity_stream", "source_activity_id" to id, "channels" to "lat,lng"))
    private fun trace(id: String) = RideStream.parse(call("get_activity_stream", "source_activity_id" to id, "channels" to "power,hr"))

    /** Gleiches Bild bis auf die Ziffern: Im Film sind sie gleich breit, damit die Zahlen beim Hochzählen nicht zittern. */
    private fun same(name: String, a: android.graphics.Bitmap, b: android.graphics.Bitmap) {
        val n = a.width * a.height; val p = IntArray(n); val q = IntArray(n); a.getPixels(p, 0, a.width, 0, 0, a.width, a.height); b.getPixels(q, 0, b.width, 0, 0, b.width, b.height)
        val off = (0 until n).count { i -> listOf(0, 8, 16).any { s -> kotlin.math.abs((p[i] shr s and 255) - (q[i] shr s and 255)) > 12 } }
        println("KARTEN $name: $off abweichende Punkte")
        if (off > n / 25) { File("build/report").mkdirs(); listOf("film" to a, "karte" to b).forEach { (k, x) -> File("build/report/abweichung_$k.png").outputStream().use { x.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
        org.junit.Assert.assertTrue("$name: Schlussbild weicht an $off Punkten ab", off <= n / 25)
    }

    /** Studio einer Fahrt mit Strecke, Verlauf und anschließendem Lauf: 3D, Koppeltag und Video sind da. */
    @Test fun studioWithFilm() {
        val rides = book(3).items.filter { it.sport == "ride" }; val ride = detail(rides[0].id); val run = detail(book(3).items.first { it.sport == "run" }.id)
        val t0 = ride.getJSONObject("activity").getLong("startTimeSec"); run.getJSONObject("activity").put("startTimeSec", t0 + 60 * Bricks.part(ride)!!.minutes.toLong() + 500)
        val chain = Bricks.chain(listOf(Bricks.part(ride)!!, Bricks.part(run)!!), Bricks.part(ride)!!.id); org.junit.Assert.assertEquals(2, chain.size)
        val brick = health.athletedata.app.ui.BrickUi(chain, chain.map { way(it.id) }, chain.map { trace(it.id) })
        val c = health.athletedata.app.ui.activityShareContent(ride, way(rides[0].id), trace = trace(rides[0].id), brick = brick)
        val names = c.cards.map { it.title }; println("KARTEN $names")
        org.junit.Assert.assertEquals(names.size, names.toSet().size)
        listOf("Komplett", "Komplett hell", "Poster", "Papier").forEach { n -> org.junit.Assert.assertNotNull(n, c.cards.first { it.title == n }.film) }
        org.junit.Assert.assertTrue(names.containsAll(listOf("Koppeltag", "Koppeltag hell")))
        shot("151a_studio_video", "Vorschau") { health.athletedata.app.ui.ShareStudio(c, OverlayStyle.CARD) }
        // Jede Karte lässt sich in jedem Format zeichnen; das Schlussbild des Films ist die fertige Karte
        val sel = health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList())
        c.cards.forEach { card -> ShareFormat.entries.forEach { f -> val b = card.render(ctx, sel, f); org.junit.Assert.assertEquals(card.title, f.h, b.height)
            // Der Überflug braucht Grafikkarte und Netz: eigener Test unten und auf dem Emulator
            card.film?.takeIf { card.key != "flight" }?.let { make -> val film = make(ctx, sel, f); listOf(0.0, 3.0, Play.LENGTH).forEach { s -> film.play.seek(s); org.junit.Assert.assertEquals(f.h, film.draw(film.play).height) }
                if (f == ShareFormat.FEED) same(card.title, film.draw(film.play), b) } } }
        File("build/report").mkdirs()
        c.cards.filter { it.title in setOf("3D", "Koppeltag") }.forEach { card -> File("build/report/ui_${card.key}.png").outputStream().use { card.render(ctx, sel, ShareFormat.STORY).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun filmStates() {
        val c = health.athletedata.app.ui.activityShareContent(detail(book(1).items[0].id), way(book(1).items[0].id), trace = trace(book(1).items[0].id))
        val film = c.cards[0].film!!(ctx, health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList()), ShareFormat.STORY); film.play.seek(3.2); val mid = film.draw(film.play).let { it.copy(it.config!!, false) }.asImageBitmap()
        film.play.seek(8.0); val end = film.draw(film.play).asImageBitmap()
        listOf(Triple("152a_video_entsteht", health.athletedata.app.ui.FilmState.Working(0.42f), mid), Triple("152b_video_fertig", health.athletedata.app.ui.FilmState.Ready(File("x.mp4")), end), Triple("152c_video_fehler", health.athletedata.app.ui.FilmState.Failed(), null)).forEach { (n, s, i) ->
            shot(n) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { health.athletedata.app.ui.FilmContent(s, i, ShareFormat.STORY, {}, {}) } } }
    }

    /** Überflug vor der Zustimmung: gezeichneter Grund, nichts aus dem Netz. */
    @Test fun studioFlight() {
        val id = book(1).items[0].id; val way = (0..300).map { i -> val a = i * 2 * Math.PI / 300; val r = 3.2 * (1 + 0.25 * Math.sin(3 * a) + 0.1 * Math.sin(5 * a)); RouteShape.Point(50.94 + r * Math.sin(a) / 111.2, 6.96 + r * Math.cos(a) / 70.0) }
        val c = health.athletedata.app.ui.activityShareContent(detail(id), way, trace = trace(id)); val card = c.cards.first { it.key == "flight" }; org.junit.Assert.assertNotNull(card.gate); org.junit.Assert.assertNotNull(card.film)
        org.junit.Assert.assertNull(health.athletedata.app.ui.activityShareContent(detail(id), way, trace = trace(id), air = true).cards.first { it.key == "flight" }.gate)
        ShareStudio.saveLastStyle(appPrefs(ctx), OverlayStyle.CARD); ShareStudio.saveLastCard(appPrefs(ctx), "flight")
        shot("154a_studio_ueberflug", "Vorschau") { health.athletedata.app.ui.ShareStudio(c, extra = { health.athletedata.app.ui.RouteOptions(way, true, 500, false, false, {}, {}, {}) }) }
        ShareFormat.entries.forEach { f -> card.render(ctx, health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList()), f).let { b -> File("build/screenshots/154b_ueberflug_${f.name.lowercase()}.png").outputStream().use { o -> b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) } } }
        shot("154c_ueberflug_laden") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { health.athletedata.app.ui.FilmContent(health.athletedata.app.ui.FilmState.Working(0.37f, true), null, ShareFormat.STORY, {}, {}) } }
        shot("154d_ueberflug_fehler") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { health.athletedata.app.ui.FilmContent(health.athletedata.app.ui.FilmState.Failed("Der Luftbild-Dienst ist gerade nicht erreichbar"), null, ShareFormat.STORY, {}, {}) } }
    }

    @Test fun studioVersus() {
        val rides = book(0).items.filter { it.sport == "ride" }; val a = rides[0]; val b = rides[8]
        val c = health.athletedata.app.ui.versusShareContent(detail(b.id), trace(b.id)!!, detail(a.id), trace(a.id)!!, way(a.id))
        shot("153_studio_vergleich", "Vorschau") { health.athletedata.app.ui.ShareStudio(c, OverlayStyle.CARD, extra = { health.athletedata.app.ui.RouteOptions(way(a.id), true, 500, false, false, {}, {}, null) }) }
    }
}
