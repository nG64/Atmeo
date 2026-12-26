package health.athletedata.app

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        shot("150f_alle_strecken_seit", PIC) { health.athletedata.app.ui.RoutesPictureContent(s.copy(ways = ways, none = none), RouteBook.Span.YEAR, today = today, extra = { health.athletedata.app.ui.TracksRow {} }) } }
    /** Jahresfilm im Teilen-Studio und sein Schlussbild in allen Formaten, mit Rennen aus der Demo. */
    private fun racing() = book().let { s -> s.copy(races = mapOf(s.items.filter { it.sport == "ride" }.sortedBy { it.date }.let { l -> l[l.size * 3 / 5].date } to "Langdistanz Musterstadt")) }
    @Test fun yearFilmInStudio() { val s = racing(); val set = RouteBook.set(s, null, today)!!; assertNotNull(set.year)
        shot("168a_jahresfilm_studio") { health.athletedata.app.ui.ShareStudio(health.athletedata.app.ui.routesShareContent(set), initialCard = "yearfilm") }
        rule.onNodeWithText("Video").assertExists(); rule.onNodeWithText("Jahresfilm").assertExists()
        // Die Vorschau entsteht im Hintergrund
        repeat(40) { Thread.sleep(50); rule.waitForIdle() }; rule.onRoot().captureRoboImage("build/screenshots/168a_jahresfilm_studio.png") }
    @Test fun yearFilmFormats() { val set = RouteBook.set(racing(), null, today)!!; val card = health.athletedata.app.ui.routesShareContent(set).cards.first { it.key == "yearfilm" }; val sel = health.athletedata.app.ui.ShareSel(set.title, emptyList(), emptyList())
        ShareFormat.entries.forEach { f -> val film = card.film!!(ctx, sel, f); val y = set.year!!; val hot = y.marks.first { it.title.startsWith("Langdistanz") }
            // Stelle, an der das Rennen im Vordergrund steht
            var at = 0.0; while (at < film.seconds) { film.play.seek(at); if ((film.play as YearFilm.Run).focus(hot) >= 1f) break; at += 0.1 }; assertTrue(at < film.seconds)
            listOf("a" to 1.5, "b" to at + 0.8, "c" to film.seconds).forEach { (n, q) -> film.play.seek(q); val b = film.draw(film.play); assertEquals(f.h, b.height); File("build/screenshots").mkdirs(); File("build/screenshots/168b_jahresfilm_${f.name.lowercase()}_$n.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } } }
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
            card.film?.takeIf { card.key != "flight" }?.let { make -> val film = make(ctx, sel, f); listOf(0.0, 3.0, film.seconds).forEach { s -> film.play.seek(s); org.junit.Assert.assertEquals(f.h, film.draw(film.play).height) }
                if (f == ShareFormat.FEED) same(card.title, film.draw(film.play), b) } } }
        File("build/report").mkdirs()
        c.cards.filter { it.title in setOf("3D", "Koppeltag") }.forEach { card -> File("build/report/ui_${card.key}.png").outputStream().use { card.render(ctx, sel, ShareFormat.STORY).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun filmStates() {
        val c = health.athletedata.app.ui.activityShareContent(detail(book(1).items[0].id), way(book(1).items[0].id), trace = trace(book(1).items[0].id))
        val film = c.cards[0].film!!(ctx, health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList()), ShareFormat.STORY); film.play.seek(3.2); val mid = film.draw(film.play).let { it.copy(it.config!!, false) }.asImageBitmap()
        film.play.seek(8.0); val end = film.draw(film.play).asImageBitmap()
        listOf(Triple("152a_video_entsteht", health.athletedata.app.ui.FilmState.Working(0.42f), mid), Triple("152b_video_fertig", health.athletedata.app.ui.FilmState.Ready(File("x.mp4")), end), Triple("152c_video_fehler", health.athletedata.app.ui.FilmState.Failed(), null)).forEach { (n, s, i) ->
            shot(n) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { health.athletedata.app.ui.FilmContent(s, i, ShareFormat.STORY, {}, {}, {}) } } }
    }

    /** Überflug vor der Zustimmung: gezeichneter Grund, nichts aus dem Netz. */
    @Test fun studioFlight() {
        val id = book(1).items[0].id; val way = (0..300).map { i -> val a = i * 2 * Math.PI / 300; val r = 3.2 * (1 + 0.25 * Math.sin(3 * a) + 0.1 * Math.sin(5 * a)); RouteShape.Point(50.94 + r * Math.sin(a) / 111.2, 6.96 + r * Math.cos(a) / 70.0) }
        val c = health.athletedata.app.ui.activityShareContent(detail(id), way, trace = trace(id)); val card = c.cards.first { it.key == "flight" }; org.junit.Assert.assertNotNull(card.gate); org.junit.Assert.assertNotNull(card.film)
        org.junit.Assert.assertNull(health.athletedata.app.ui.activityShareContent(detail(id), way, trace = trace(id), air = true).cards.first { it.key == "flight" }.gate)
        ShareStudio.saveLastStyle(appPrefs(ctx), OverlayStyle.CARD); ShareStudio.saveLastCard(appPrefs(ctx), "flight")
        shot("154a_studio_ueberflug", "Vorschau") { health.athletedata.app.ui.ShareStudio(c, extra = { health.athletedata.app.ui.RouteOptions(way, true, 500, false, false, {}, {}, {}) }) }
        ShareFormat.entries.forEach { f -> card.render(ctx, health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList()), f).let { b -> File("build/screenshots/154b_ueberflug_${f.name.lowercase()}.png").outputStream().use { o -> b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) } } }
        shot("154c_ueberflug_laden") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { health.athletedata.app.ui.FilmContent(health.athletedata.app.ui.FilmState.Working(0.37f, true), null, ShareFormat.STORY, {}, {}, {}) } }
        shot("154d_ueberflug_fehler") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { health.athletedata.app.ui.FilmContent(health.athletedata.app.ui.FilmState.Failed("Der Luftbild-Dienst ist gerade nicht erreichbar"), null, ShareFormat.STORY, {}, {}, {}) } }
    }

    /** Überflug: Videolänge in Sekunden und Ortsnamen stehen unter „Inhalt“, der Schalter wird gemerkt. */
    @Test fun flightContentPanel() {
        fresh(); val p = appPrefs(ctx); ShareStudio.saveLastStyle(p, OverlayStyle.CARD); ShareStudio.saveLastCard(p, "flight"); val c = content(); fun there(s: String) = rule.onAllNodesWithText(s, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        studio("165a_ueberflug_inhalt", c, 2); rule.waitUntil(8000) { there("Etwa ") }; studio("165a_ueberflug_inhalt", c, 2)
        org.junit.Assert.assertTrue(there("Tempo des Videos") && there("Höhepunkte und Höhenprofil")); rule.onAllNodes(androidx.compose.ui.test.isToggleable())[1].performClick(); rule.waitForIdle(); org.junit.Assert.assertFalse(ShareStudio.places(p))
        studio("165b_ueberflug_format", c, 1); org.junit.Assert.assertTrue(there("Bildformat")); org.junit.Assert.assertFalse(there("Tempo des Videos"))
    }

    /** Galerie und die Bereiche unter der Vorschau; mit Fotos auf der Strecke und Vergleich mit dem letzten Mal. */
    private fun fresh() = appPrefs(ctx).edit().clear().commit()
    private fun loop() = (0..300).map { i -> val a = i * 2 * Math.PI / 300; val r = 3.2 * (1 + 0.25 * Math.sin(3 * a) + 0.1 * Math.sin(5 * a)); RouteShape.Point(50.94 + r * Math.sin(a) / 111.2, 6.96 + r * Math.cos(a) / 70.1) }
    private fun content(): health.athletedata.app.ui.ShareContent { val b = book(0).items.filter { it.sport == "ride" }
        return health.athletedata.app.ui.activityShareContent(detail(b[0].id), loop(), badges = listOf("Längste Radfahrt seit 4 Wochen"), trace = trace(b[0].id), last = before(b[0].id)) }
    /** Dieselbe Runde acht Tage früher, etwas langsamer und mit weniger Leistung (erfunden). */
    private fun before(id: String): Pair<JSONObject, RideStream.Data> { val o = JSONObject(detail(id).toString()); val a = o.getJSONObject("activity"); a.put("date", "2026-12-12").put("elapsedSec", 4632).put("durationDisplay", "1:17:12").put("avgPower", 176).put("avgHr", 151)
        val d = trace(id)!!; return o to d.copy(t = d.t.mapIndexed { i, s -> val x = i.toDouble() / d.t.lastIndex; s + (272 * x * x + 45 * Math.sin(x * 9) * x * (1 - x) * 3).toInt() }, watts = d.watts.mapIndexed { i, w -> w?.let { it * 0.94 + 9 * Math.sin(i / 19.0) } }, hr = d.hr.mapIndexed { i, h -> h?.let { it + 4 + 2 * Math.sin(i / 31.0) } }) }
    private fun studio(n: String, c: health.athletedata.app.ui.ShareContent, tool: Int = -1, photo: android.graphics.Bitmap? = null, style: OverlayStyle? = null) = shot(n, "Vorschau") {
        androidx.compose.runtime.key(n) { health.athletedata.app.ui.ShareStudio(c, style, previewTool = tool, previewPhoto = photo, extra = { health.athletedata.app.ui.RouteOptions(loop(), true, 500, false, false, {}, {}, {}) }) } }
    @Test fun studioPanels() { fresh(); val c = content(); studio("155a_studio_neu", c); studio("155b_studio_galerie", c, 0); Thread.sleep(4000); studio("155c_studio_galerie_fertig", c, 0)
        studio("155d_studio_format", c, 1); studio("155e_studio_inhalt", c, 2); studio("155f_studio_foto", c, 3, scene(), OverlayStyle.BAR) }
    @Test @Config(qualifiers = "w891dp-h411dp-land-420dpi") fun studioLandscape() { fresh(); val c = content(); studio("155g_studio_quer", c); studio("155h_studio_quer_galerie", c, 0) }
    @Test @Config(qualifiers = "w360dp-h640dp-320dpi") fun studioSmall() { fresh(); val c = content(); studio("155i_studio_klein", c); studio("155j_studio_klein_inhalt", c, 2); studio("155k_studio_klein_galerie", c, 0) }
    /** Gezeichnete Landschaft als erfundenes Foto. */
    private fun scene(hue: Float = 205f, w: Int = 1080, h: Int = 1440) = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { b -> val c = android.graphics.Canvas(b); val p = android.graphics.Paint(1)
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h * 0.6f, android.graphics.Color.HSVToColor(floatArrayOf(hue, .55f, .75f)), android.graphics.Color.HSVToColor(floatArrayOf(hue + 180, .25f, .95f)), android.graphics.Shader.TileMode.CLAMP); c.drawPaint(p); p.shader = null
        for (k in 0..3) { p.color = android.graphics.Color.HSVToColor(floatArrayOf(hue - 40, .35f, .55f - k * .12f)); val y = h * (.5f + k * .12f); c.drawPath(android.graphics.Path().apply { moveTo(0f, h.toFloat()); for (x in 0..w step 20) lineTo(x.toFloat(), y - 90 * Math.sin(x / 190.0 + k * 1.7).toFloat()); lineTo(w.toFloat(), h.toFloat()); close() }, p) } }

    /** Fotos und Schilder am Ende des Überflugs, Vergleichskarte, Saisonfilm und bewegte Werte über einem Foto. */
    @Test fun newPictures() {
        fun save(n: String, b: android.graphics.Bitmap) { File("build/screenshots").mkdirs(); File("build/screenshots/$n.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        val c = content(); val base = health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList())
        val start = detail(book(0).items.first { it.sport == "ride" }.id).getJSONObject("activity").getLong("startTimeSec")
        val sel = base.copy(film = FilmOpts(photos = listOf(WayPhoto(scene(), start + 900), WayPhoto(scene(20f), start + 2600))))
        ShareFormat.entries.forEach { f -> save("156a_flug_${f.name.lowercase()}", c.cards.first { it.key == "flight" }.render(ctx, sel, f)); listOf("lap", "lap_light").forEach { k -> save("156b_${k}_${f.name.lowercase()}", c.cards.first { it.key == k }.render(ctx, base, f)) } }
        val r = health.athletedata.app.ui.routesShareContent(RouteBook.set(book(), null, today)!!); val rs = health.athletedata.app.ui.ShareSel(r.title, emptyList(), emptyList())
        r.cards.forEach { card -> ShareFormat.entries.forEach { f -> val film = card.film!!(ctx, rs, f); film.play.seek(film.seconds); same("routes ${card.key} $f", film.draw(film.play), card.render(ctx, rs, f)) } }
        val film = r.cards[0].film!!(ctx, rs, ShareFormat.STORY); listOf(0.0, 1.8, 3.5, 5.0, 8.0).forEach { film.play.seek(it); save("156c_saison_$it", film.draw(film.play)) }
        val d = c.overlay!!(base.copy(stats = base.stats.take(3)))
        for (s in listOf(OverlayStyle.STICKER, OverlayStyle.BAR, OverlayStyle.STACK)) { val o = OverlayFilm.of(ctx, d, s, false, c.trace, ShareFormat.STORY, Placement.default(s, ShareFormat.STORY), scene(), null, FilmLength.NORMAL, false)
            listOf(0.0, 3.0, 8.0).forEach { o.play.seek(it); save("156d_${s.name.lowercase()}_$it", o.draw(o.play)) } }
    }

    @Test fun studioVersus() {
        val rides = book(0).items.filter { it.sport == "ride" }; val a = rides[0]; val b = rides[8]
        val c = health.athletedata.app.ui.versusShareContent(detail(b.id), trace(b.id)!!, detail(a.id), trace(a.id)!!, way(a.id))
        shot("153_studio_vergleich", "Vorschau") { health.athletedata.app.ui.ShareStudio(c, OverlayStyle.CARD, extra = { health.athletedata.app.ui.RouteOptions(way(a.id), true, 500, false, false, {}, {}, null) }) }
    }

    private fun save(n: String, b: android.graphics.Bitmap) { File("build/screenshots").mkdirs(); File("build/screenshots/$n.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }

    /** Suche, Streckenbuch, Material, Formkurve und „Heute“ nach Tageszeit. */
    @Test fun overviewIdeas() {
        I18n.lang = "de"; val today = LocalDate.now()
        fun ses(d: Long, n: String, sp: String, km: Double, min: Double) = Progress.Session(today.minusDays(d).toString(), n, km, min, sp)
        val list = listOf(ses(1, "Morgenrunde", "ride", 34.2, 74.0), ses(2, "Lockerer Dauerlauf", "run", 9.1, 52.0), ses(4, "Bahnen im Hallenbad", "swim", 2.4, 51.0), ses(6, "Lange Ausfahrt", "ride", 92.4, 198.0))
        shot("160a_suche_leer") { health.athletedata.app.ui.SearchContent(list, focus = false) }
        page = {}; shot("160b_suche_schlaf") { androidx.compose.runtime.key(1) { health.athletedata.app.ui.SearchContent(list, start = "schlaf", focus = false) } }
        page = {}; shot("160c_suche_runde") { androidx.compose.runtime.key(2) { health.athletedata.app.ui.SearchContent(list, start = "lauf", focus = false) } }
        val rides = (0..26).map { k -> val d = today.minusDays(330L - k * 12); Progress.Ride(d, "Seerunde", 32.0 + (k % 3) * 0.3, 76.0 - k * 0.28 + (k * 7 % 5), 0.0, 141.0 - k * 0.15, 172.0 + k * 0.5, null).let { it.copy(speedKmh = it.km / it.minutes * 60) } }
        val runs = (0..9).map { k -> Progress.Ride(today.minusDays(200L - k * 20), "Parkrunde", 8.2, 47.0 - k * 0.3 + k % 2, 0.0, 150.0, null, null, true).let { it.copy(speedKmh = it.km / it.minutes * 60) } }
        val routes = listOf(Progress.Route("Seerunde", 32.3, rides), Progress.Route("Parkrunde", 8.2, runs, true), Progress.Route("Weg zur Arbeit", 11.4, rides.take(12).map { it.copy(name = "Weg zur Arbeit", km = 11.4, minutes = 11.4 / it.speedKmh * 60) }))
        val art = MiniArt.of(JSONObject().put("activity", JSONObject().put("sportType", "cycling")), call("get_activity_stream", "source_activity_id" to book(0).items.first { it.sport == "ride" }.id, "channels" to "lat,lng,watts,hr,velocity,distance"))
        page = {}; shot("160d_streckenbuch") { health.athletedata.app.ui.RoutesContent(routes, favorites = setOf("8.20|Parkrunde"), onFavorite = {}) }
        page = {}; shot("160e_strecke") { androidx.compose.runtime.key(3) { health.athletedata.app.ui.RoutesContent(routes, favorites = setOf("32.30|Seerunde"), onFavorite = {}, shape = { health.athletedata.app.ui.MiniPicture(art, "ride", 60.dp) }, start = 0) } }
        val gear = listOf(Gear.Use(Gear.Item("1", Gear.Kind.SHOE, "Rote Trainingsschuhe", 0.0, 700, today.minusDays(190)), 652.0, 24.0, 60), Gear.Use(Gear.Item("2", Gear.Kind.CHAIN, "Kette Rennrad", 0.0, 3000, today.minusDays(120)), 1740.0, 105.0, 60),
            Gear.Use(Gear.Item("3", Gear.Kind.BIKE, "Rennrad", 0.0, 5000, today.minusDays(300)), 5120.0, 105.0, 90), Gear.Use(Gear.Item("4", Gear.Kind.SHOE, "Blaue Laufschuhe", 0.0, 700, today.minusDays(500), today.minusDays(190)), 731.0, 0.0, 90))
        page = {}; shot("160j_material_neu") { androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) { health.athletedata.app.ui.GearForm(null, Gear.Kind.SHOE, "Rote Trainingsschuhe", "120", "700", {}, {}, {}, {}) } }
        page = {}; shot("160f_material") { health.athletedata.app.ui.GearContent(gear) }
        val s = Season("Langdistanz Musterstadt", null, today.plusDays(218), 105.0, today.minusDays(30), 58.0, (91 downTo 0).map { k -> val v = 52 + (91 - k) * 0.1 + Math.sin(k / 6.0) * 1.5; DayPoint(today.minusDays(k.toLong()), v, if (k % 7 == 0) 0.0 else v + 12 + Math.sin(k * 1.7) * 30) }, emptyMap(),
            plannedDaily = (1L..56L).associate { today.plusDays(it) to if (it % 7 == 0L) 0.0 else 72.0 + it * 0.35 + (it % 3) * 9 })
        val curve = FormCurve.of(s, today)!!; println("KARTEN Form ${curve.race.fitness} ${curve.race.form}"); org.junit.Assert.assertTrue(curve.race.form in 0.0..40.0)
        page = {}; shot("160g_form") { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) { health.athletedata.app.ui.FormCurveCard(curve, today) } }
        fun res(f: String) = JSONObject(javaClass.classLoader!!.getResourceAsStream("demo/$f")?.bufferedReader()?.readText() ?: ctx.assets.open("demo/$f").bufferedReader().readText())
        val acts = detail(book(0).items.first { it.sport == "ride" }.id); acts.getJSONObject("activity").put("date", today.toString()); val act = acts.optJSONObject("activity"); println("KARTEN Heute ${act?.optString("name")} ${act?.optString("date")} ${act?.optString("sourceActivityId")}")
        val line = act?.optString("sourceActivityId")?.let { mapOf(it to "Ruhige Fahrt, Puls 5 Schläge niedriger als sonst bei gleicher Leistung") }.orEmpty()
        listOf(7, 14, 20).forEach { h -> page = {}; shot("160h_heute_$h") { androidx.compose.runtime.key(h) { health.athletedata.app.ui.TodayContent(TodayData(res("readiness.json").put("as_of", today.toString()), res("pmc.json"), res("sleep.json").getJSONArray("nights").getJSONObject(0).put("date", today.toString()), emptyList(), if (h == 7) null else acts, null), name = "Alex", hour = h, minute = 10, greeting = false, auto = true,
            bedtime = if (h >= 18) Bedtime.tip(today.plusDays(1), null, null, emptyMap(), 480.0, null) else null, lines = line, gear = if (h == 14) gear.take(1) else emptyList()) } } }
        act?.let { a -> page = {}; shot("160i_satz") { health.athletedata.app.ui.ActivityContent(acts, line = line.values.first(), onRate = null) } }
    }

    /** Während im Hintergrund geladen wird, springt nichts: erst leere Felder, dann drei Vorschläge am selben Platz, und die bleiben. */
    @Test fun suggestionsStandStill() {
        fresh(); val full = content(); val early = full.with(full.tips.filter { it.key != "duel" } + full.cards.first { it.key == "series" }.let { health.athletedata.app.ui.StudioTip("series", it.title, "Mehrere Bilder zum Wischen", false) })
        var c by mutableStateOf(early); var ready by mutableStateOf(false); rule.mainClock.autoAdvance = false
        rule.setContent { AthleteTheme { health.athletedata.app.ui.ShareStudio(c, tips = true, settled = ready) } }
        fun wait(ms: Long) { repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); Thread.sleep(10) } }
        fun texts(s: String) = rule.onAllNodesWithText(s).fetchSemanticsNodes().map { it.boundsInRoot }
        wait(1000); org.junit.Assert.assertTrue("noch nichts gewählt", texts("Poster").isEmpty() && texts("Komplett").isEmpty()); rule.onRoot().captureRoboImage("build/screenshots/161a_vorschlaege_warten.png")
        c = full; ready = true; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); wait(1000); val names = listOf("Duell", "Poster", "Komplett"); val first = names.map { texts(it) }
        org.junit.Assert.assertTrue("$first", first.any { it.isNotEmpty() } && full.tips.all { texts(it.title).size == 1 }); rule.onRoot().captureRoboImage("build/screenshots/161b_vorschlaege_da.png")
        // Später kommt noch etwas dazu oder fällt weg: gleiche Auswahl, gleicher Platz
        c = full.with(early.tips); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); wait(5000); org.junit.Assert.assertEquals(first, names.map { texts(it) })
    }

    /** Lädt etwas gar nicht, geht es nach vier Sekunden mit dem weiter, was da ist. */
    @Test fun suggestionsDoNotWaitForever() {
        fresh(); val c = content(); rule.mainClock.autoAdvance = false; rule.setContent { AthleteTheme { health.athletedata.app.ui.ShareStudio(c, tips = true, settled = false) } }
        fun count() = rule.onAllNodesWithText(c.tips[0].title).fetchSemanticsNodes().size
        repeat(30) { rule.mainClock.advanceTimeBy(100) }; org.junit.Assert.assertEquals(0, count()); repeat(20) { rule.mainClock.advanceTimeBy(100) }; org.junit.Assert.assertEquals(1, count())
    }

    /** Eine deutlich längere oder kürzere Runde ist kein Duell. */
    @Test fun duelNeedsTheSameLength() {
        fun of(f: Double): Boolean { val id = book(0).items.first { it.sport == "ride" }.id; val now = detail(id); val a = trace(id)!!; val b = a.copy(km = a.km.map { it?.times(f) })
            return health.athletedata.app.ui.activityShareContent(now, loop(), trace = a, last = now to b).cards.any { it.key == "duel" } }
        org.junit.Assert.assertTrue(of(1.0) && of(0.98) && of(1.02)); org.junit.Assert.assertFalse(of(0.905) || of(1.08))
    }

    /** Indoor-Fahrt ohne Koordinaten: Strecke aus einer Datei, danach gibt es Überflug, Karte und 3D. */
    @Test fun ownRouteForIndoorRide() {
        fresh(); val prefs = appPrefs(ctx); OwnRoute.load(prefs); health.athletedata.app.MapTiles.setEnabled(prefs, false)
        val id = book(0).items.first { it.sport == "ride" }.id; val json = JSONObject(detail(id).toString()); json.getJSONObject("activity").apply { remove("startLat"); remove("startLon"); put("name", "Lange Grundlage drinnen") }; val a = json.getJSONObject("activity"); val tr = trace(id)
        org.junit.Assert.assertTrue(health.athletedata.app.ui.canAddRoute(a))
        val none = health.athletedata.app.ui.activityShareContent(json, emptyList(), trace = tr); org.junit.Assert.assertTrue(none.cards.none { it.key in setOf("flight", "relief") })
        val stream = health.athletedata.app.ui.StreamUi(tr, false, 250.0)
        page = {}; shot("163a_ohne_strecke") { health.athletedata.app.ui.ActivityContent(json, trace = stream, onCompare = {}, addRoute = { health.athletedata.app.ui.OwnRouteRow(null) {} }) }
        var asked = 0
        page = { health.athletedata.app.ui.ActivityShareDialog(json, emptyList(), trace = tr, onAddRoute = { asked++ }) {} }; rule.waitForIdle(); Thread.sleep(3000); rule.waitForIdle()
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/screenshots/163b_teilen_ohne_strecke.png"); rule.onAllNodesWithText("Überflug und Karte: Strecke hinzufügen")[0].performClick(); rule.waitForIdle(); org.junit.Assert.assertEquals(1, asked)
        val km = a.optDouble("distanceMeters") / 1000; page = {}; rule.waitForIdle(); org.junit.Assert.assertTrue(OwnRoute.add(prefs, id, km, "Große Runde", loop())); val way = OwnRoute.route(id)!!
        org.junit.Assert.assertEquals(km, OwnRoute.length(way) / 1000, km * 0.1)
        page = {}; shot("163c_mit_strecke") { health.athletedata.app.ui.ActivityContent(json, trace = stream, route = health.athletedata.app.ui.RouteUi(way), onCompare = {}, addRoute = { health.athletedata.app.ui.OwnRouteRow("Große Runde") {} }) }
        val c = health.athletedata.app.ui.activityShareContent(json, way, trace = tr); org.junit.Assert.assertTrue(c.cards.map { it.key }.containsAll(listOf("flight", "relief"))); org.junit.Assert.assertTrue(c.tips.any { it.key == "flight" })
        val e = OwnRoute.of(id)!!
        page = {}; rule.waitForIdle(); page = { health.athletedata.app.ui.OwnRouteSheet(null, listOf(e), false, null, {}, {}, {}) {} }; rule.waitForIdle(); com.github.takahirom.roborazzi.captureScreenRoboImage("build/screenshots/163d_datei_waehlen.png")
        page = { health.athletedata.app.ui.OwnRouteSheet(e, emptyList(), false, "In dieser Datei steckt keine Strecke. Nimm eine GPX- oder TCX-Datei.", {}, {}, {}) {} }; rule.waitForIdle(); com.github.takahirom.roborazzi.captureScreenRoboImage("build/screenshots/163e_eigene_strecke.png")
    }

    /** Vorschläge, Bilderreihe und eigener Look. */
    @Test fun picksSeriesAndLook() {
        fresh(); MyLook.load(appPrefs(ctx)); val c = content(); println("KARTEN Tipps ${c.tips.map { it.key + ": " + it.why }}")
        org.junit.Assert.assertEquals(3, c.tips.size); org.junit.Assert.assertEquals("duel", c.tips[0].key)
        page = {}; shot("157a_vorschlaege") { health.athletedata.app.ui.ShareStudio(c, tips = true) }; Thread.sleep(5000); shot("157b_vorschlaege_fertig") { health.athletedata.app.ui.ShareStudio(c, tips = true) }
        val sel = health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList()); val series = c.cards.first { it.key == "series" }
        listOf(null, scene()).forEach { photo -> val pages = series.pages!!(ctx, sel, ShareFormat.FEED, photo); org.junit.Assert.assertEquals(if (photo == null) 3 else 4, pages.size)
            pages.forEachIndexed { i, b -> org.junit.Assert.assertEquals(ShareFormat.FEED.h, b.height); if (photo != null) save("157c_reihe_$i", b) } }
        save("157d_reihe_uebersicht", series.sheet!!(ctx, sel, ShareFormat.STORY, null))
        try {
            MyLook.setTone(appPrefs(ctx), MyLook.Tone.COPPER); MyLook.setName(appPrefs(ctx), "Alex · Tri Musterstadt")
            listOf("full", "poster", "light", "duel").forEach { k -> save("157e_look_$k", c.cards.first { it.key == k }.render(ctx, sel, ShareFormat.STORY)) }
            studio("157f_look_auswahl", c, 2)
        } finally { MyLook.setTone(appPrefs(ctx), null); MyLook.setName(appPrefs(ctx), "") }
    }

    /** Duell-Film: Abstand läuft mit, das Schlussbild ist die fertige Karte. */
    @Test fun duelFilm() {
        val c = content(); val sel = health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList())
        listOf("duel", "duel_light").forEach { k -> val card = c.cards.first { it.key == k }; ShareFormat.entries.forEach { f -> val film = card.film!!(ctx, sel, f); film.play.seek(film.seconds); same("$k $f", film.draw(film.play), card.render(ctx, sel, f)) } }
        val film = c.cards.first { it.key == "duel" }.film!!(ctx, sel, ShareFormat.STORY); listOf(0.0, 3.5, 7.5, film.seconds).forEachIndexed { i, s -> film.play.seek(s); save("158a_duell_$i", film.draw(film.play)) }
        save("158b_duell_hell", c.cards.first { it.key == "duel_light" }.render(ctx, sel, ShareFormat.FEED))
    }

    /** Rennfilm eines erfundenen Triathlons: Schwimmen, Rad und Lauf mit Wechseln. */
    @Test fun raceFilm() {
        val items = book(0).items; val ride = detail(items.first { it.sport == "ride" }.id); val run = detail(items.first { it.sport == "run" }.id); val swim = JSONObject(run.toString())
        val t0 = ride.getJSONObject("activity").getLong("startTimeSec"); val ro = Bricks.part(ride)!!
        swim.getJSONObject("activity").put("sourceActivityId", "schwimmen-1").put("sportType", "Swim").put("name", "Schwimmen").put("distanceMeters", 1500).put("distanceDisplay", "1500m").put("elapsedSec", 1710).put("durationSec", 1710).put("durationDisplay", "28:30").put("startTimeSec", t0 - 1710 - 154)
        run.getJSONObject("activity").put("startTimeSec", t0 + 60 * ro.minutes.toLong() + 98)
        val parts = listOf(swim, ride, run).mapNotNull { Bricks.part(it) }; org.junit.Assert.assertEquals(3, parts.size); val chain = Bricks.chain(parts, ro.id); org.junit.Assert.assertEquals(3, chain.size)
        val brick = health.athletedata.app.ui.BrickUi(chain, listOf(null, loop(), way(chain[2].id)), listOf(null, trace(chain[1].id), trace(chain[2].id)), "Langdistanz Musterstadt")
        val c = health.athletedata.app.ui.activityShareContent(ride, loop(), trace = trace(ro.id), brick = brick); val card = c.cards.first { it.key == "brick" }; org.junit.Assert.assertEquals("Triathlon", card.title)
        org.junit.Assert.assertEquals("brick", c.tips[0].key)
        val sel = health.athletedata.app.ui.ShareSel(c.title, c.stats.take(6), emptyList())
        ShareFormat.entries.forEach { f -> val film = card.film!!(ctx, sel, f); film.play.seek(film.seconds); same("brick $f", film.draw(film.play), card.render(ctx, sel, f)) }
        val film = card.film!!(ctx, sel, ShareFormat.STORY); println("KARTEN Rennfilm ${film.seconds} s"); (0..7).forEach { i -> film.play.seek(film.seconds * i / 7.0); save("159_rennen_$i", film.draw(film.play)) }
    }
}
