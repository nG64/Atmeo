package health.athletedata.app.ui

import androidx.compose.ui.platform.testTag
import health.athletedata.app.objects
import health.athletedata.app.strings
import health.athletedata.app.range

import health.athletedata.app.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONArray
import androidx.compose.foundation.combinedClickable
import org.json.JSONObject

@Composable
fun ActivityScreen(vm: AppViewModel, id: String, source: String?, planTitle: String?, onBack: () -> Unit) {
    // Zur Nachbar-Einheit gewischt: "datum|name"; Zurück führt trotzdem dahin, wo die erste geöffnet wurde
    var other by androidx.compose.runtime.saveable.rememberSaveable(id) { androidx.compose.runtime.mutableStateOf<String?>(null) }
    other?.split("|", limit = 2)?.let { (d, n) -> ActivityByDateScreen(vm, d, n, onBack = onBack); return }
    DetailBack(onBack = onBack)
    LaunchedEffect(id) { vm.loadActivity(id, source) }
    SessionPage(vm, id, source, planTitle, t("Einheit", "Session"), null, null, { vm.loadActivity(id, source) }, { vm.loadActivityByDate(it.date, it.name); other = "${it.date}|${it.name}" }, onBack)
}

/** Einheit-Details, gesucht über Datum und Namen; [within] hält das Wischen in einer Sportart. */
@Composable
fun ActivityByDateScreen(vm: AppViewModel, date: String, name: String, within: String? = null, onBack: () -> Unit) {
    var at by androidx.compose.runtime.saveable.rememberSaveable(date, name) { androidx.compose.runtime.mutableStateOf("$date|$name") }
    val (d, n) = at.split("|", limit = 2)
    DetailBack(onBack = onBack)
    LaunchedEffect(at) { vm.loadActivityByDate(d, n) }
    // Jede Einheit beginnt oben und merkt sich ihren eigenen Vergleich
    androidx.compose.runtime.key(at) {
        SessionPage(vm, null, null, null, t("Einheiten", "Sessions"), d to n, within, { vm.loadActivityByDate(d, n) }, { vm.loadActivityByDate(it.date, it.name); at = "${it.date}|${it.name}" }, onBack)
    }
}

/** Eine Einheit mit allem, was dazugehört. [idArg] fehlt, wenn sie über Datum und Namen gesucht wurde. */
@Composable
private fun SessionPage(vm: AppViewModel, idArg: String?, source: String?, planTitle: String?, title: String, day: Pair<String, String>?, within: String?, onRetry: () -> Unit, onGo: (health.athletedata.app.Progress.Session) -> Unit, onBack: () -> Unit) {
    val state by vm.activity.collectAsState()
    // "" = Vergleich auswählen, "datum|name" = direkt mit dieser Einheit
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var comparing by androidx.compose.runtime.saveable.rememberSaveable(idArg, day) { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val open = (state as? health.athletedata.app.Load.Ok)?.value
    open?.takeIf { comparing != null }?.let { base ->
        CompareScreen(vm, base, idArg ?: base.optJSONObject("activity")?.str("sourceActivityId"), source, direct = comparing?.ifEmpty { null }) { comparing = null }
        return
    }
    val a0 = open?.optJSONObject("activity")
    val (newer, older) = rememberNeighbours(vm, day?.first ?: a0?.str("date"), day?.second ?: a0?.str("name"), within)
    pages.SaveableStateProvider("session") { Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(title, Modifier.weight(1f))
            ActivityActions(vm, state, idArg, source, onBack)
        }
        val fb by vm.feedback.collectAsState()
        LaunchedEffect(idArg, day) { vm.resetFeedback() }
        SwipeFrame(newer, older, onGo) { LoadContent(state, Modifier, onRetry = onRetry) {
            val act = it.optJSONObject("activity")
            val id = idArg ?: act?.str("sourceActivityId")
            val plan = remember(it) { vm.planFor(act) }
            LaunchedEffect(it) {
                act?.optString("date")?.takeIf { d -> d.isNotBlank() }?.let { d -> vm.loadSessionFood(d) }
                if (id != null) vm.loadSameRoute(id, act)
                if (plan != null) vm.loadPerf()
                vm.loadSessionWeather(act)
            }
            val weathers by vm.sessionWeather.collectAsState(); val season by vm.season.collectAsState()
            val weather = remember(it, weathers, id, season) { weathers[act?.str("sourceActivityId")]?.let { w -> val share = it.optJSONObject("stream_analysis")?.optJSONObject("wind")?.optJSONObject("distance_share")
                val kg = (season as? health.athletedata.app.Load.Ok)?.value?.history?.lastOrNull { d -> d.weight != null }?.weight ?: 75.0
                w to health.athletedata.app.SessionWeather.line(w, health.athletedata.app.WeekShareBuilder.sportKey(act?.str("sportType")), act?.num("distanceMeters")?.div(1000), health.athletedata.app.Units.seconds(act), act?.num("avgPower"), kg + 10, share.num("head"), share.num("tail")) } }
            val food by vm.sessionFood.collectAsState()
            val streams by vm.intervalStreams.collectAsState()
            val perf by vm.perf.collectAsState()
            val fuel = remember(it, food) { health.athletedata.app.TrainingFuel.eval(act, food[act?.optString("date")]) }
            val guts by health.athletedata.app.Gut.entries.collectAsState(); val prefs = health.athletedata.app.appPrefs(androidx.compose.ui.platform.LocalContext.current)
            val gut = act?.let { a -> val sp = health.athletedata.app.WeekShareBuilder.sportKey(a.str("sportType")); val min = health.athletedata.app.Units.seconds(a)?.div(60); val day = runCatching { java.time.LocalDate.parse(a.optString("date").take(10)) }.getOrNull()
                if (day == null || min == null || !health.athletedata.app.Gut.asks(sp, min)) null else { val key = "$day|${a.optString("name")}"
                    GutUi(key, day, sp, min.toInt(), guts.firstOrNull { it.id == key }, health.athletedata.app.Gut.rate(fuel), health.athletedata.app.Gut.summary(guts, sp), { health.athletedata.app.Gut.put(prefs, it) }, { health.athletedata.app.Gut.remove(prefs, key) }) } }
            val intervals = remember(it, streams, perf, plan) { plan?.let { p -> health.athletedata.app.Intervals.compare(p, streams[id], vm.ftp(), health.athletedata.app.Units.seconds(act)) } }
            val same by vm.sameRoute.collectAsState()
            val trace = rememberStreamUi(vm, it, id, source)
            ActivityContent(it, planTitle, feedback = fb, fuel = fuel, intervals = intervals, sameRoute = id?.let { k -> same[k] }, plan = plan, sharedKey = idArg?.let { k -> "act-$k" }, trace = trace, route = rememberRouteUi(vm, it, id, source), line = oneLine(vm, it),
                onCompare = { c -> comparing = c }, addRoute = { CourseCompareSlot(vm, act, id) { c -> comparing = c }; OwnRouteEntry(vm, act, id) }, neighbours = { NeighbourRow(newer, older, onGo) }, export = { if (act != null && id != null) GpxEntry(vm, act, id, source) }, weather = weather, gut = gut) { rpe, feel ->
                act?.str("id")?.let { aid -> vm.saveFeedback(aid, idArg, rpe, feel) }
            }
        } }
    } }
}

/** Nur bei Einheiten mit eigener GPS-Aufzeichnung; eine zugeordnete Datei gehört nicht dazu. */
@Composable
private fun GpxEntry(vm: AppViewModel, a: JSONObject, id: String, source: String?) {
    val routes by vm.routeShapes.collectAsState(); if (routes[id].orEmpty().size < 2 || health.athletedata.app.OwnRoute.route(id) != null) return
    GpxRow(health.athletedata.app.Export.file(a.optString("date"), a.optString("name"), "gpx")) { vm.gpx(id, source ?: a.str("source"), a) }
}

/** Teilen-Studio für eine Einheit; Strecke zeigen, Start/Ziel kürzen (Schutz der Wohnadresse) und Karte dahinter. */
@Composable
fun ActivityShareDialog(json: JSONObject, route: List<health.athletedata.app.RouteShape.Point>?,
    initialStyle: health.athletedata.app.OverlayStyle? = null, badges: List<String> = emptyList(), triathlete: Boolean = false,
    trace: health.athletedata.app.RideStream.Data? = null, ftp: Double? = null, brick: BrickUi? = null,
    last: Pair<JSONObject, health.athletedata.app.RideStream.Data>? = null, /** Ist alles geladen, wonach sich die Vorschläge richten? */ settled: Boolean = true, /** Einheit ohne GPS: Strecke aus einer Datei hinzufügen. */ onAddRoute: (() -> Unit)? = null, /** Karte, mit der das Studio aufgeht. */ initialCard: String? = null, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { health.athletedata.app.appPrefs(ctx) }
    var show by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(prefs.getBoolean(SHOW_ROUTE, true)) }
    var trimM by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(500) }
    var map by remember { androidx.compose.runtime.mutableStateOf(health.athletedata.app.MapTiles.enabled(prefs)) }
    // Beim ersten Mal fragen: Das Straßennetz gehört zum Bild, wird aber nie ungefragt geladen
    var ask by remember { androidx.compose.runtime.mutableStateOf(!health.athletedata.app.MapTiles.decided(prefs)) }
    fun choose(on: Boolean) { map = on; ask = false; health.athletedata.app.MapTiles.setEnabled(prefs, on) }
    val mapFailed by health.athletedata.app.MapTiles.failed.collectAsState()
    var air by remember { androidx.compose.runtime.mutableStateOf(health.athletedata.app.FlightTiles.enabled(prefs)) }
    fun fly(on: Boolean) { air = on; health.athletedata.app.FlightTiles.setEnabled(prefs, on) }
    val airFailed by health.athletedata.app.FlightTiles.failed.collectAsState()
    val taste = remember { health.athletedata.app.ShareStudio.taste(prefs, health.athletedata.app.WeekShareBuilder.sportKey(json.optJSONObject("activity")?.str("sportType"))).card }
    val content = remember(json, route, show, trimM, badges, trace, ftp, map, brick, air, last) {
        activityShareContent(json, route, show, trimM, badges, triathlete, trace, ftp, if (map) health.athletedata.app.MapTiles.online(ctx) else null, brick, air, last, taste) { fly(true) }
    }
    ShareStudioDialog(content, initialStyle, extraKey = listOf(show, trimM, route?.size, trace?.t?.size, ftp, map, brick, air, last != null), onDismiss = onDismiss, settled = settled, initialCard = initialCard,
        notice = { if (ask && show && !route.isNullOrEmpty()) MapQuestion(::choose) else if (onAddRoute != null && route?.isEmpty() == true) OwnRouteHint(onAddRoute) }) {
        if (onAddRoute != null && route?.isEmpty() == true) OwnRouteHint(onAddRoute)
        RouteOptions(route, show, trimM, map, map && mapFailed, { show = it; prefs.edit().putBoolean(SHOW_ROUTE, it).apply() }, { trimM = it }, ::choose)
        if (show && content.cards.any { it.key == "flight" }) {
            ShareSwitch(t("Luftbilder für den Überflug", "Aerial images for the flyover"), airNote, air, ::fly)
            if (air && trimM == 0 && !map) Text(t("Ohne Kürzen zeigt das Luftbild genau, wo du gestartet bist.", "Without trimming, the aerial image shows exactly where you started."), color = RecYellow, fontSize = TextSize.Footnote)
            if (air && airFailed) Text(t("Die Luftbilder sind gerade nicht erreichbar. Die Vorschau zeigt die Strecke ohne Bild.", "The aerial images can't be reached right now. The preview shows the route without them."), color = RecYellow, fontSize = TextSize.Footnote)
        }
    }
}

/** Merkt sich, ob geteilte Bilder die Strecke zeigen. */
internal const val SHOW_ROUTE = "share_show_route"

/** Woher die Luftbilder kommen und was die Dienste dabei sehen. */
private val airNote get() = t("Die Bilder kommen von den Vermessungsämtern der Bundesländer, durch die deine Strecke führt oder die daneben liegen, Lücken füllt ein Satellitenbild von EOX (Österreich). Die Höhen kommen von Amazon Web Services (USA). Diese Server sehen deine IP-Adresse und die ungefähre Gegend. Ein Video lädt etwa 10 bis 30 MB, selten mehr.",
    "The images come from the survey offices of the German states your route runs through or that are next to it, gaps are filled by a satellite image from EOX (Austria). The elevation comes from Amazon Web Services (USA). These servers see your IP address and the rough area. A video loads about 10 to 30 MB, rarely more.")

/** Koppeltag: die Einheiten der Kette mit Strecke und Verlauf in derselben Reihenfolge. */
data class BrickUi(val chain: List<health.athletedata.app.Bricks.Part>, val routes: List<List<health.athletedata.app.RouteShape.Point>?>, val traces: List<health.athletedata.app.RideStream.Data?>, /** Name des Rennens an diesem Tag. */ val event: String? = null)

/** Karte einer Einheit mit gekürzter Strecke und Verlauf. */
internal fun sharedActivity(json: JSONObject, route: List<health.athletedata.app.RouteShape.Point>?, show: Boolean, trimM: Int, trace: health.athletedata.app.RideStream.Data?): health.athletedata.app.ActivityShare {
    val pts = route?.let { if (trimM > 0) health.athletedata.app.RouteShape.trim(it, trimM.toDouble()) else it }?.takeIf { show && it.size >= 2 }
    return activityShareCard(json).copy(route = pts, routeMarkers = trimM == 0, routeFromM = trimM.toDouble(), trace = trace,
        startSec = json.optJSONObject("activity")?.num("startTimeSec")?.toLong()?.takeIf { it > 0 })
}

/** Inhalt des Teilen-Studios für eine Einheit; [tiles] = Karte hinter der Strecke. */
fun activityShareContent(json: JSONObject, route: List<health.athletedata.app.RouteShape.Point>?, show: Boolean = true, trimM: Int = 500,
    badges: List<String> = emptyList(), triathlete: Boolean = false, trace: health.athletedata.app.RideStream.Data? = null, ftp: Double? = null,
    tiles: health.athletedata.app.MapTiles.Source? = null, brick: BrickUi? = null, /** Luftbilder laden erlaubt? */ air: Boolean = false,
    /** Das letzte Mal auf derselben Strecke, für die Karte „Vergleich“. */ last: Pair<JSONObject, health.athletedata.app.RideStream.Data>? = null, /** Zuletzt geteilte Karte, für die Vorschläge. */ taste: String? = null, onAir: () -> Unit = {}): ShareContent {
    val card = sharedActivity(json, route, show, trimM, trace).copy(badges = badges, ftp = ftp, reps = health.athletedata.app.LapReps.find(json, trace))
    fun with(sel: ShareSel) = card.copy(title = sel.title ?: card.title, stats = sel.stats, badges = sel.badges,
        ownOrder = sel.stats != card.stats.filter { it in sel.stats }, every = card.stats, film = sel.film)
    return ShareContent(
        key = card.sport, dialogTitle = t("Einheit teilen", "Share session"), title = card.title,
        stats = card.stats, badges = badges,
        cards = filmCards(t("Komplett", "Complete"), t("Strecke, Verlauf, Zonen und Intervalle in einem Bild", "Route, effort, zones and intervals in one picture"), "full", trace) { c, sel, paper, h, play ->
            health.athletedata.app.SharePoster.full(c, with(sel), paper, h, tiles, play) } +
            (if (health.athletedata.app.FlightTiles.covers(card.route)) listOf(StudioCard(t("Überflug", "Flyover"), t("Als Video: Flug über deine Strecke mit Luftbildern", "As a video: a flight over your route with aerial images"), "flight", map = false, group = StudioGroup.ROUTE, tour = true, placed = { sel -> health.athletedata.app.FlightCard.placed(with(sel)) },
                thumb = { c, sel, f -> health.athletedata.app.FlightCard.still(c, with(sel), f.h, air, keptOnly = true) },
                film = { c, sel, f -> health.athletedata.app.FlightCard.film(c, with(sel), f.h) },
                gate = if (air) null else StudioGate(t("Luftbilder laden?", "Load aerial images?"), airNote + t(" Start und Ziel bleiben gekürzt, wenn du das unter „Inhalt“ eingestellt hast.", " Start and finish stay trimmed if you set that under “Content”."), onAir)) { c, sel, f ->
                health.athletedata.app.FlightCard.still(c, with(sel), f.h, air) }) else emptyList()) +
            filmCards("Poster", t("Deine Daten als Bild", "Your data as artwork"), "poster", trace, light = t("Papier", "Paper")) { c, sel, paper, h, play -> health.athletedata.app.SharePoster.activity(c, with(sel), paper, h, tiles, play) } +
            (if (health.athletedata.app.PosterCards.hasRelief(card)) filmCards("3D", t("Deine Strecke im Raum, gefärbt nach Steigung", "Your route in 3D, coloured by gradient"), "relief", trace, map = false, group = StudioGroup.ROUTE) { c, sel, paper, h, play ->
                health.athletedata.app.PosterCards.relief(c, with(sel), paper, h, play) } else emptyList()) +
            (if (trace != null) lapCards(last, json, ::with) + duelCards(last, json, ::with) else emptyList()) +
            brickCards(brick, show, trimM) +
            (if (trace != null) listOf(StudioCard(t("Bilderreihe", "Image series"), t("Mehrere Bilder zum Wischen, das letzte mit deinem Foto", "Several images to swipe, the last with your photo"), "series", map = false,
                pages = { c, sel, f, photo -> health.athletedata.app.SeriesCards.pages(c, with(sel), f.h, photo) }, sheet = { c, sel, f, photo -> health.athletedata.app.SeriesCards.sheet(c, with(sel), f, photo) }) { c, sel, f -> health.athletedata.app.SeriesCards.sheet(c, with(sel), f, null) }) else emptyList()) +
            reportCards { c, sel, dark, h -> health.athletedata.app.ShareReport.activity(c, with(sel), dark, h, tiles) },
        overlay = { sel -> health.athletedata.app.OverlayData.of(with(sel)) },
        caption = { sel -> health.athletedata.app.ShareStudio.captionActivity(with(sel), sel.stats, sel.title?.takeIf { it != card.title }, triathlete) },
        trace = trace, quick = true,
    ).let { c -> val a = json.optJSONObject("activity"); val sec = health.athletedata.app.Units.seconds(a); val old = last?.first?.optJSONObject("activity")
        val facts = health.athletedata.app.ShareTips.Facts(card.sport, a?.num("distanceMeters")?.div(1000), a?.num("elevationGainM"), card.reps?.label, badges.firstOrNull(),
            gain = if (last != null && trace != null) last.second.duration - trace.duration else null, lastDay = old?.str("date")?.let { prettyDate(it.take(10)).substringAfter(", ") }, legs = brick?.chain?.size ?: 1, taste = taste)
        val keys = c.cards.mapNotNull { it.key }.toSet(); if (sec == null) c else c.with(health.athletedata.app.ShareTips.of(facts, keys).map { x -> val k = c.cards.first { it.key == x.key }; StudioTip(x.key, k.title, x.why, x.film && k.film != null) }) }
}

/** Karte „Koppeltag“ dunkel und hell; leer, wenn die Einheit allein stand. */
private fun brickCards(b: BrickUi?, show: Boolean, trimM: Int): List<StudioCard> {
    if (b == null || b.chain.size < 2) return emptyList()
    val day = health.athletedata.app.Bricks.build(b.chain, b.chain.indices.map { sharedActivity(b.chain[it].json, b.routes[it], show, trimM, b.traces[it]) }, event = b.event)
    val name = day.kicker
    return listOf(false, true).map { paper -> StudioCard(if (paper) t("$name hell", "$name light") else name, if (day.race) t("Dein ganzes Rennen, als Video mit Wechseln und Gesamtzeit", "Your whole race, as a video with transitions and total time") else t("Beide Einheiten des Tages, als Bild oder Video", "Both sessions of the day, as an image or video"), if (paper) "brick_light" else "brick", map = false, fixed = true,
        film = { c, sel, f -> health.athletedata.app.RaceFilm.film(c, day, paper, f.h, sel.film.length) }) { c, _, f ->
        health.athletedata.app.PosterCards.brick(c, day, paper, f.h) } }
}

/** Einmalige Frage im Teilen-Studio: Straßennetz hinter der Strecke laden? */
@Composable
internal fun MapQuestion(onChoose: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
        Text(t("Straßennetz hinter der Strecke?", "Street map behind the route?"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
        Text(t("Es kommt von OpenStreetMap; der Server sieht deine IP-Adresse und die ungefähre Gegend. Start und Ziel bleiben gekürzt. Ändern kannst du das jederzeit unter „Inhalt“.",
            "It comes from OpenStreetMap; its server sees your IP address and the rough area. Start and finish stay trimmed. You can change this any time under “Content”."),
            color = TextSecondary, fontSize = TextSize.Caption)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            androidx.compose.material3.TextButton(onClick = { onChoose(false) }) { Text(t("Ohne Karte", "No map"), color = TextSecondary) }
            androidx.compose.material3.TextButton(onClick = { onChoose(true) }) { Text(t("Einschalten", "Turn on"), color = RecGreen, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
internal fun RouteOptions(route: List<health.athletedata.app.RouteShape.Point>?, show: Boolean, trimM: Int, map: Boolean, mapFailed: Boolean,
    onShow: (Boolean) -> Unit, onTrim: (Int) -> Unit, /** null = diese Karte zeigt nie ein Straßennetz. */ onMap: ((Boolean) -> Unit)?) {
    when {
        route == null -> SkeletonLines(1, Modifier.padding(vertical = 6.dp))
        route.isEmpty() -> {}
        else -> {
            ShareSwitch(t("Strecke zeigen", "Show route"), null, show, onShow)
            if (show) {
                Text(t("Start und Ziel kürzen", "Trim start and finish"), color = TextPrimary, fontSize = TextSize.Body)
                Text(t("Damit niemand deine Adresse sieht", "So nobody sees your address"), color = TextSecondary, fontSize = TextSize.Label)
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to t("Aus", "Off"), 200 to "200 m", 500 to "500 m", 1000 to "1 km").forEach { (m, l) ->
                        androidx.compose.material3.FilterChip(selected = trimM == m, onClick = { onTrim(m) }, label = { Text(l) }, border = null,
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = CardBg2, labelColor = TextPrimary,
                                selectedContainerColor = TextPrimary, selectedLabelColor = OnText))
                    }
                }
                if (onMap != null) ShareSwitch(t("Karte im Hintergrund", "Map in the background"),
                    t("Für Komplett, Poster, Papier, Hell und Dunkel. Das Kartenbild kommt von OpenStreetMap; der Server sieht deine IP-Adresse und die ungefähre Gegend.",
                        "For Complete, Poster, Paper, Light and Dark. The map image comes from OpenStreetMap; its server sees your IP address and the rough area."), map, onMap)
                if (map && trimM == 0) Text(t("Ohne Kürzen zeigt die Karte genau, wo du gestartet bist.", "Without trimming, the map shows exactly where you started."),
                    color = RecYellow, fontSize = TextSize.Footnote)
                if (mapFailed) Text(t("Die Karte ist gerade nicht erreichbar. Die Strecke erscheint ohne Karte.", "The map can't be reached right now. The route is shown without it."),
                    color = RecYellow, fontSize = TextSize.Footnote)
            }
        }
    }
}

/** Vorschau eines Teilen-Bildes; durchsichtige Bilder auf Schachbrett, Seitenverhältnis bleibt erhalten. */
@Composable
fun SharePreview(key: Any, transparent: Boolean, modifier: Modifier, render: (android.content.Context) -> android.graphics.Bitmap) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val preview = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(key) {
        preview.value = null
        preview.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching {
                val full = render(ctx)
                val w = 360; val h = full.height * w / full.width
                android.graphics.Bitmap.createScaledBitmap(full, w, h, true).also { full.recycle() }.asImageBitmap()
            }.getOrNull()
        }
    }
    androidx.compose.foundation.layout.Box(modifier.aspectRatio(9f / 16f).clip(androidx.compose.foundation.shape.RoundedCornerShape(Corner.Tile))
        .background(CardBg2).then(if (transparent) Modifier.checker() else Modifier), contentAlignment = Alignment.Center) {
        preview.value?.let { androidx.compose.foundation.Image(it, t("Vorschau", "Preview"), Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
            ?: LoadingBar(Modifier.fillMaxWidth(0.4f))
    }
}

/** Schachbrett-Muster als Zeichen für „durchsichtig“. */
fun Modifier.checker(): Modifier = drawBehind {
    val s = 10.dp.toPx()
    val a = androidx.compose.ui.graphics.Color(0xFF3A3F47); val b = androidx.compose.ui.graphics.Color(0xFF2A2E34)
    var y = 0f; var row = 0
    while (y < size.height) {
        var x = 0f; var col = 0
        while (x < size.width) {
            drawRect(if ((row + col) % 2 == 0) a else b, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(s, s))
            x += s; col++
        }
        y += s; row++
    }
}

/** Abbrechen · In Galerie speichern · Teilen. */
@Composable
fun ShareActions(render: (android.content.Context) -> android.graphics.Bitmap, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
        if (health.athletedata.app.Share.canSave) androidx.compose.material3.TextButton(onClick = {
            val ok = runCatching { health.athletedata.app.Share.saveToGallery(ctx, render(ctx)) }.getOrDefault(false)
            android.widget.Toast.makeText(ctx, if (ok) t("In der Galerie gespeichert (Bilder/atmeo)", "Saved to gallery (Pictures/atmeo)")
                else t("Speichern fehlgeschlagen", "Saving failed"), android.widget.Toast.LENGTH_SHORT).show()
            if (ok) onDismiss()
        }) { Text(t("Speichern", "Save"), color = TextPrimary) }
        androidx.compose.material3.TextButton(onClick = {
            runCatching { health.athletedata.app.Share.share(ctx, render(ctx)) }; onDismiss()
        }) { Text(t("Teilen", "Share"), color = RecGreen, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun ShareSwitch(label: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = TextPrimary, fontSize = TextSize.Body)
            sub?.let { Text(it, color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp) }
        }
        androidx.compose.material3.Switch(checked, onChange, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = RecGreen))
    }
}

/** Teilen-Karte für eine Einheit. */
fun activityShareCard(json: JSONObject): health.athletedata.app.ActivityShare {
    val a = json.optJSONObject("activity") ?: JSONObject()
    val st = sport(a.str("sportType") ?: "")
    val key = health.athletedata.app.WeekShareBuilder.sportKey(a.str("sportType"))
    val min = durationToMin(a.str("durationDisplay")) ?: a.num("elapsedSec")?.div(60)
    val swim = health.athletedata.app.Units.isSwim(a.str("sportType")) || key == "swim"
    val km = if (swim) health.athletedata.app.Units.km(a.str("distanceDisplay"))
        else a.str("distanceDisplay")?.let { Regex("([\\d.,]+)\\s*km").find(it)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() }
    val (big, unit) = when {
        // Schwimmen in Metern: „1.850 m“
        swim && km != null && km > 0 -> health.athletedata.app.Units.bigUnit(km, "swim")
        km != null && km >= 0.1 -> (if (km >= 100) km.fmt() else km.fmt(if (km < 10) 2 else 1)) to "km"
        min != null -> prettyDuration(min).removeSuffix(" h").removeSuffix(" min") to (if (min >= 60) "h" else "min")
        else -> "–" to ""
    }
    val stats = buildList {
        if (km != null) add(t("Zeit", "Time") to prettyDuration(min).removeSuffix(" h"))
        a.num("avgPower")?.let { add(t("Ø Watt", "Avg watts") to it.fmt()) }
        a.num("normalizedPower")?.let { add("NP" to it.fmt()) }
        a.num("avgHr")?.let { add(t("Ø Puls", "Avg HR") to it.fmt()) }
        if (key == "ride" && km != null && min != null && min > 0) add(t("Schnitt", "Speed") to (km / (min / 60)).fmt(1))
        if (swim && km != null && min != null && km > 0) {
            val p = min * 60 / (km * 10); add(t("Pace /100 m", "Pace /100 m") to "%d:%02d".format((p / 60).toInt(), Math.round(p % 60).toInt().coerceAtMost(59)))
        }
        if (key == "run" && km != null && min != null && km > 0) {
            val p = min / km; add("Pace" to "%d:%02d".format(p.toInt(), Math.round((p - p.toInt()) * 60).toInt()))
        }
        a.num("elevationGainM")?.takeIf { it >= 20 }?.let { add(t("Höhenm.", "Elev.") to it.fmt()) }
        a.num("trainingLoad")?.let { add(t("Last", "Load") to it.fmt()) }
        json.num("energy_kcal")?.let { add("kcal" to it.fmt()) }
        a.num("totalSets")?.let { add(t("Sätze", "Sets") to it.fmt()) }
        a.str("total_volume_display")?.let { add(t("Volumen", "Volume") to it.replace(",", ".")) }
    }
    val hr = a.optJSONObject("hrZones")?.optJSONObject("zones")?.let { z -> (1..5).map { z.optJSONObject("z$it")?.num("pct") ?: 0.0 } }.orEmpty()
    val pw = a.optJSONObject("powerZones")?.let { z -> (1..7).map { z.num("z$it") ?: 0.0 } }.orEmpty()
    val feel = listOfNotNull(
        a.num("feel")?.toInt()?.let { f -> feelLabels.getOrNull(f - 1)?.let { "${it.first} ${it.second}" } },
        a.num("rpe")?.let { t("Anstrengung ${it.toInt()}/10", "Effort ${it.toInt()}/10") },
    ).joinToString(" · ").ifBlank { null }
    return health.athletedata.app.ActivityShare(
        sport = key,
        kicker = listOf(st.name, prettyDate(a.str("date"))).joinToString(" · ").uppercase(),
        sportName = st.name, dateLine = prettyDate(a.str("date")),
        sets = if (key == "swim") health.athletedata.app.SwimWave.sets(health.athletedata.app.SwimWave.session(a)) else emptyList(),
        title = a.str("name") ?: st.name, big = big, unit = unit, stats = stats.take(6),
        hrZones = hr, powerZones = pw, feel = feel,
        swim = if (key == "swim") health.athletedata.app.SwimWave.parse(a) else null,
        footer = t("getrackt mit atmeo", "tracked with atmeo") + (sourceLabel(a.str("source"))?.let { " · $it" } ?: ""),
        extras = a.optJSONArray("strengthExercises")?.let { arr ->
            arr.objects().mapNotNull { e ->
                val sets = e.optJSONArray("sets")?.let { s -> s.objects() }.orEmpty()
                    .filter { it.optString("type") != "warmup" }
                if (sets.isEmpty()) return@mapNotNull null
                val reps = sets.map { it.optInt("reps") }.filter { it > 0 }
                val kg = sets.mapNotNull { it.num("weightKg") }.maxOrNull()
                // Halteübungen (Plank): Sekunden statt Wiederholungen
                val secs = sets.mapNotNull { it.num("durationSec")?.toInt() }.filter { it > 0 }
                val inMin = secs.isNotEmpty() && secs.max() >= 120   // bis 2 min in Sekunden („45–60 s“)
                fun sec(x: Int) = if (inMin) "${x / 60}:${"%02d".format(x % 60)}" else "$x"
                val r = when {
                    reps.isNotEmpty() -> if (reps.min() == reps.max()) "${reps.min()}" else "${reps.min()}–${reps.max()}"
                    secs.isNotEmpty() -> (if (secs.min() == secs.max()) sec(secs.min()) else "${sec(secs.min())}–${sec(secs.max())}") +
                        (if (inMin) " min" else " s")
                    else -> ""
                }
                e.optString("name") to ("${sets.size} × $r" + (kg?.takeIf { it > 0 }?.let { " · ${it.fmt()} kg" } ?: ""))
            }
        }.orEmpty(),
        exercises = a.optJSONArray("strengthExercises")?.objects().orEmpty().mapNotNull { e ->
            val sets = e.optJSONArray("sets")?.objects().orEmpty().filter { it.optString("type") != "warmup" }.mapNotNull { s ->
                (s.optInt("reps").takeIf { it > 0 } ?: s.num("durationSec")?.toInt()?.takeIf { it > 0 })?.let { health.athletedata.app.ActivityShare.Lift(it, s.num("weightKg")) }
            }
            if (sets.isEmpty()) null else health.athletedata.app.ActivityShare.Exercise(e.optString("name"), sets)
        },
    )
}

private val compassDe get() = mapOf("N" to t("Nord", "north"), "NE" to t("Nordost", "north-east"), "E" to t("Ost", "east"), "SE" to t("Südost", "south-east"), "S" to t("Süd", "south"), "SW" to t("Südwest", "south-west"), "W" to t("West", "west"), "NW" to t("Nordwest", "north-west"),
    "NNE" to t("Nordnordost", "north-north-east"), "ENE" to t("Ostnordost", "east-north-east"), "ESE" to t("Ostsüdost", "east-south-east"), "SSE" to t("Südsüdost", "south-south-east"), "SSW" to t("Südsüdwest", "south-south-west"), "WSW" to t("Westsüdwest", "west-south-west"), "WNW" to t("Westnordwest", "west-north-west"), "NNW" to t("Nordnordwest", "north-north-west"))

private fun durLabel(sec: Int) = when {
    sec < 60 -> "${sec} s"
    sec < 3600 -> "${sec / 60} min"
    else -> "${sec / 3600} h" + if (sec % 3600 != 0) " ${sec % 3600 / 60} min" else ""
}

private fun secToHms(sec: Double): String {
    val s = Math.round(sec).toInt()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Lädt den Satz zur Einheit; null, solange er fehlt oder es nichts zu sagen gibt. */
@Composable
internal fun oneLine(vm: AppViewModel, json: JSONObject): String? {
    LaunchedEffect(json) { vm.loadOneLine(json) }
    val lines by vm.oneLines.collectAsState()
    return lines[json.optJSONObject("activity")?.str("sourceActivityId")]
}

/** Die Sätze zu allen Einheiten von heute. */
@Composable
internal fun oneLines(vm: AppViewModel, day: JSONObject?): Map<String, String> {
    val more by vm.sessionDetails.collectAsState()
    LaunchedEffect(day, more) { day?.takeIf { it.optJSONObject("activity") != null }?.let(vm::loadOneLine); more.values.forEach(vm::loadOneLine) }
    return vm.oneLines.collectAsState().value
}

/** Ein Satz, groß und ohne Drumherum; der Strich trägt die Farbe der Sportart. */
@Composable
internal fun OneLineCard(line: String, color: Color) {
    Row(Modifier.fullSpan().testTag("satz").padding(horizontal = 4.dp, vertical = 2.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(CircleShape).background(color))
        Text(line, color = TextPrimary, fontSize = TextSize.Headline, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp))
    }
}

/** Kennzahlen, die nur unter „Ausführlich“ erscheinen. */
private val expertStats = setOf("np", "if", "maxP")

@Composable
fun ActivityContent(
    json: JSONObject,
    planTitle: String? = null,
    feedback: health.athletedata.app.Load<String> = health.athletedata.app.Load.Idle,
    fuel: health.athletedata.app.TrainingFuel.Eval? = null,
    intervals: health.athletedata.app.Intervals.Result? = null,
    sameRoute: health.athletedata.app.SameRoute.Compare? = null,
    plan: JSONObject? = null,
    /** Schlüssel des Symbols aus der Liste, damit es in den Kopf gleitet. */
    sharedKey: String? = null,
    /** Verlauf, FTP und Pulszonen für die Balken im Kopf und die Diagramme. */
    trace: StreamUi? = null,
    /** GPS-Strecke: dann beginnt die Seite mit der Strecke statt mit der Kopfkarte. */
    route: RouteUi? = null,
    /** Vergleichen: „“ = erst auswählen, „datum|name“ = direkt mit dieser Einheit. */
    onCompare: ((String) -> Unit)? = null,
    /** Das Wichtigste in einem Satz. */
    line: String? = null,
    /** Strecke aus einer Datei zuordnen, bei Einheiten ohne GPS. */
    addRoute: @Composable () -> Unit = {},
    /** Vorige und nächste Einheit am Ende der Seite. */
    neighbours: @Composable () -> Unit = {},
    /** Strecke als GPX sichern, wenn es eine Aufzeichnung gibt. */
    export: @Composable () -> Unit = {},
    /** Wetter während der Einheit und ein Satz, was es ausgemacht hat. */
    weather: Pair<health.athletedata.app.SessionWeather.At, String?>? = null,
    /** Magen-Frage nach langen Einheiten. */
    gut: GutUi? = null,
    onRate: ((Int?, Int?) -> Unit)? = null,
) {
    val a = json.optJSONObject("activity") ?: JSONObject()
    val st = sport(a.str("sportType") ?: "")
    val dm = json.optJSONObject("derived_metrics")
    val kind = health.athletedata.app.WeekShareBuilder.sportKey(a.str("sportType"))
    val isRide = kind == "ride"; val isRun = kind == "run"; val isSwim = kind == "swim"
    val swim = remember(json) { if (isSwim) health.athletedata.app.SwimWave.session(a) else null }
    val curve = remember(json) { if (isRide) health.athletedata.app.RideStream.curve(json) else emptyList() }
    val stream = trace?.stream
    val ftp = trace?.ftp
    val blocks = remember(stream, ftp) { if (isRide && stream != null && ftp != null) health.athletedata.app.RideStream.blocks(stream, ftp) else emptyList() }
    // Eine Stelle für alles: Strecke, Höhenprofil und die Diagramme darunter zeigen denselben Moment
    val sel = remember(stream) { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    val hero = route?.takeIf { it.show }
    val wide = twoColumns()
    val marks = remember(json) { JumpMarks() }; val scroll = androidx.compose.foundation.rememberScrollState()
    androidx.compose.runtime.CompositionLocalProvider(LocalJump provides marks) { Column(Modifier.fillMaxSize()) {
    JumpBar(marks, scroll)
    CardScroll(state = scroll) {
        // Kopf
        if (hero != null) {
            Box(Modifier.fullSpan()) { RouteHero(a, hero, stream, sel, planTitle, bleed = !wide, line = line) }
            if (blocks.isNotEmpty() && stream != null && ftp != null) DarkCard { Caps(t("Leistungszonen", "Power zones"), info = Info.POWER_ZONES); Spacer(Modifier.height(12.dp)); ZoneBars(blocks, stream.duration, ftp) }
            if (isRun && stream != null && stream.has(stream.speed)) DarkCard { Caps(t("Pace und Pulszone", "Pace and HR zone")); RunHeadBars(stream, trace.hrBounds) }
        } else DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.shared(sharedKey).size(52.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(a.str("name") ?: st.name, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
                    val start = a.num("startTimeSec")?.let {
                        java.time.Instant.ofEpochSecond(it.toLong()).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                            .let { t -> t("%02d:%02d Uhr", "%02d:%02d").format(t.hour, t.minute) }
                    }
                    Text(listOfNotNull(st.name, prettyDate(a.str("date")), start, sourceLabel(a.str("source"))).joinToString(" · "),
                        color = TextSecondary, fontSize = TextSize.Footnote)
                }
            }
            if (planTitle != null) {
                Spacer(Modifier.height(12.dp))
                Pill(t("✓ Geplant: $planTitle", "✓ Planned: $planTitle"), RecGreen)
            }
            if (isRide || isRun || isSwim) {
                // Balken über die Zeit: Rad Leistungszonen, Laufen Pace, Schwimmen jede Bahn; darunter die wichtigsten Werte
                if (blocks.isNotEmpty() && stream != null && ftp != null) {
                    Spacer(Modifier.height(14.dp))
                    ZoneBars(blocks, stream.duration, ftp)
                }
                if (isRun && stream != null && stream.has(stream.speed)) RunHeadBars(stream, trace.hrBounds)
                swim?.let { SwimHeadBars(it) }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Metric(t("Dauer", "Duration"), prettyDuration(durationToMin(a.str("durationDisplay")) ?: a.num("elapsedSec")?.div(60)), Modifier.weight(1f), size = 16)
                    Metric(t("Distanz", "Distance"), health.athletedata.app.Units.display(a.str("distanceDisplay"), a.str("sportType")) ?: "–", Modifier.weight(1f), size = 16)
                    val pace = if (isRide) null else paceText(a, isSwim)
                    when {
                        pace != null -> Metric(if (isSwim) "Pace /100" else "Pace /km", pace.substringBefore(" "), Modifier.weight(1f), size = 16)
                        isRide && a.num("avgPower") != null -> Metric(t("Ø Leistung", "Avg power"), "${a.num("avgPower").fmt()} W", Modifier.weight(1f), size = 16)
                        else -> Metric(t("Ø Puls", "Avg HR"), a.num("avgHr")?.let { "${it.fmt()} bpm" } ?: "–", Modifier.weight(1f), size = 16)
                    }
                    Metric(t("Belastung", "Load"), a.num("trainingLoad")?.fmt() ?: "–", Modifier.weight(1f), size = 16)
                }
            }
        }

        if (hero == null) line?.let { OneLineCard(it, st.color) }
        LocalVm.current?.let { EverydayActivitySlot(it, json) }
        if (onRate != null && a.str("id") != null) RatingCard(a.num("rpe")?.toInt(), a.num("feel")?.toInt(), feedback, onRate)
        if (onCompare != null && (isRide || isRun || isSwim)) CompareRow { onCompare("") }
        addRoute()
        intervals?.let { IntervalCard(it) }
        LocalVm.current?.let { TrainingActivitySlot(it, json, plan); RideActivitySlot(it, json) }
        sameRoute?.let { c -> SameRouteCard(c, onCompare?.let { go -> { go("${c.then.date}|${c.then.name}") } }) }
        fuel?.let { TrainingFuelCard(it) }
        gut?.let { GutCard(it) }

        // Verläufe je Sportart; sonst (Kraft, Gehen …) der Puls
        val ui = trace ?: StreamUi(null, false)
        if (ui.loading || stream != null || isRide && curve.size >= 2 || swim != null) Jump("charts")
        when {
            isRide -> RideCharts(a, json, ui, curve, sel.takeIf { hero != null })
            isRun -> RunCharts(a, json, ui, sel.takeIf { hero != null })
            isSwim -> SwimCharts(a, ui, swim)
            stream != null -> {
                var sel by remember(stream) { androidx.compose.runtime.mutableStateOf<Float?>(null) }
                HrCard(a, stream, remember(stream) { health.athletedata.app.RideStream.marks(stream) }, { f -> health.athletedata.app.RideStream.where(stream, f) }, null, sel) { sel = it }
            }
        }

        // Kennzahlen: nur, was Kopf und Diagramme nicht schon zeigen
        val shown = buildSet {
            val charted = when {
                // Während der Verlauf lädt, schon so tun, als käme er – sonst springen die Werte beim Laden weg
                stream == null -> if (trace?.loading == true && (isRide || isRun)) listOf("avgP", "hr", "cad") else emptyList()
                else -> listOfNotNull("avgP".takeIf { isRide && stream.has(stream.watts) }, "hr".takeIf { stream.has(stream.hr) }, "cad".takeIf { (isRide || isRun) && stream.has(stream.cad) })
            }
            if (isRide || isRun || isSwim) addAll(listOf("dur", "dist", "load"))
            if (isRide) add(if (a.num("avgPower") != null) "avgP" else "avgHr")
            if ("avgP" in charted) addAll(listOf("avgP", "np", "maxP"))
            if ("hr" in charted) addAll(listOf("avgHr", "maxHr"))
            if ("cad" in charted) add("cad")
            if (isRun && stream != null && stream.has(stream.alt)) add("elev")
            if (hero != null) { add("avgHr"); add(if (a.num("elevationGainM") != null) "elev" else "load"); if (a.num("elevationGainM") != null) remove("load") }
        }
        val stats = buildList {
            add(Triple("dur", t("Dauer", "Duration"), prettyDuration(durationToMin(a.str("durationDisplay")) ?: a.num("elapsedSec")?.div(60))))
            health.athletedata.app.Units.display(a.str("distanceDisplay"), a.str("sportType"))?.let { add(Triple("dist", t("Distanz", "Distance"), it)) }
            a.num("trainingLoad")?.let { add(Triple("load", t("Belastung", "Load"), it.fmt())) }
            a.num("avgHr")?.let { add(Triple("avgHr", t("Ø Puls", "Avg HR"), "${it.fmt()} bpm")) }
            a.num("maxHr")?.let { add(Triple("maxHr", t("Max. Puls", "Max HR"), "${it.fmt()} bpm")) }
            a.num("avgPower")?.let { add(Triple("avgP", t("Ø Leistung", "Avg power"), "${it.fmt()} W")) }
            a.num("normalizedPower")?.let { add(Triple("np", "NP", "${it.fmt()} W")) }
            a.num("maxPower")?.let { add(Triple("maxP", t("Max. Leistung", "Max power"), "${it.fmt()} W")) }
            dm.num("intensity_factor")?.let { add(Triple("if", t("Intensität (IF)", "Intensity (IF)"), it.fmt(2))) }
            a.num("elevationGainM")?.let { add(Triple("elev", t("Höhenmeter", "Elevation"), "${it.fmt()} m")) }
            a.num("avgCadence")?.let { add(Triple("cad", if (isSwim) t("Züge /min", "Strokes /min") else t("Ø Kadenz", "Avg cadence"), it.fmt())) }
            swim?.strokesPerLength?.let { add(Triple("str", t("Züge je Bahn", "Strokes per length"), it.fmt())) }
            json.num("energy_kcal")?.let { add(Triple("kcal", t("Kalorien", "Calories"), "${it.fmt()} kcal")) }
            a.str("total_volume_display")?.let { add(Triple("vol", t("Volumen", "Volume"), it.replace(",", "."))) }
            a.num("totalSets")?.let { add(Triple("sets", t("Sätze", "Sets"), it.fmt())) }
        }.filter { it.first !in shown && !(health.athletedata.app.Detail.simple && it.first in expertStats) }.map { it.second to it.third }
        if (stats.isNotEmpty()) Jump("values")
        if (stats.isNotEmpty()) DarkCard {
            Caps(t("Kennzahlen", "Key figures"), info = Info.ACTIVITY_METRICS)
            Spacer(Modifier.height(6.dp))
            stats.chunked(3).forEach { row ->
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (l, v) -> Metric(l, v, Modifier.weight(1f), size = 19) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        // Pulszonen
        if (a.optJSONObject("hrZones")?.optJSONObject("zones") != null || a.optJSONObject("powerZones") != null) Jump("zones")
        a.optJSONObject("hrZones")?.optJSONObject("zones")?.let { z ->
            val colors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, RecRed)
            val names = listOf(t("Regeneration", "Recovery"), t("Grundlage", "Endurance"), "Tempo", t("Schwelle", "Threshold"), "Maximal")
            DarkCard {
                Caps(t("Pulszonen", "HR zones"), info = Info.HR_ZONES)
                Spacer(Modifier.height(8.dp))
                (1..5).forEach { i ->
                    val zo = z.optJSONObject("z$i") ?: return@forEach
                    ZoneRow("Zone $i", names[i - 1], (zo.num("pct") ?: 0.0), zo.str("time")?.let(::prettyZoneTime) ?: "", colors[i - 1])
                }
            }
        }

        // Leistungszonen
        a.optJSONObject("powerZones")?.let { z ->
            val secs = (1..7).map { z.num("z$it") ?: 0.0 }
            val total = secs.sum()
            if (total > 0) {
                val colors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, Color(0xFFFF8A3D), RecRed, Color(0xFFB04DFF))
                val names = listOf(t("Regeneration", "Recovery"), t("Grundlage", "Endurance"), "Tempo", t("Schwelle", "Threshold"), "VO₂max", t("Anaerob", "Anaerobic"), t("Neuromuskulär", "Neuromuscular"))
                DarkCard {
                    Caps(t("Leistungszonen", "Power zones"), info = Info.POWER_ZONES)
                    Spacer(Modifier.height(8.dp))
                    secs.forEachIndexed { i, s ->
                        ZoneRow("Zone ${i + 1}", names[i], s / total * 100, prettyZoneTime(secToHms(s)), colors[i])
                    }
                }
            }
        }

        // Bestwerte (beim Rad steckt das in der Leistungskurve, beim Laufen zählt die Pace)
        if (!isRun && (!isRide || curve.size < 2)) json.optJSONObject("mean_max_peaks")?.optJSONArray("power")?.takeIf { it.length() > 0 }?.let { arr ->
            DarkCard {
                Caps(t("Beste Leistung", "Best power"), info = Info.BEST_POWER)
                Spacer(Modifier.height(10.dp))
                val items = arr.objects()
                items.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        row.forEach { p ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${p.num("bestValue").fmt()} W", color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                                Text(durLabel(p.optInt("durationSec")), color = TextSecondary, fontSize = TextSize.Caption)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // Wind
        val wind = json.optJSONObject("stream_analysis")?.optJSONObject("wind")
        if (weather != null || wind != null) Jump("wind")
        weather?.let { (w, l) -> WeatherCard(w, l) }
        wind?.let { WindCard(it) }

        // Krafttraining
        a.optJSONArray("strengthExercises")?.takeIf { it.length() > 0 }?.let { ex -> Jump("sets"); StrengthCard(ex, health.athletedata.app.Workout.strengthCompare(plan, ex)) }

        export()
        neighbours()
        Spacer(Modifier.height(16.dp))
    }
    } }
}

/** "45m30s" → "45:30" */
private fun prettyZoneTime(t: String): String {
    val m = durationToMin(t) ?: return t
    return secToHms(m * 60)
}

@Composable
private fun ZoneRow(title: String, name: String, pct: Double, time: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(104.dp)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(name, color = TextSecondary, fontSize = TextSize.Label)
        }
        ProgressBar((pct / 100).toFloat(), color, Modifier.weight(1f), height = 10.dp)
        Column(Modifier.width(64.dp), horizontalAlignment = Alignment.End) {
            Text("${pct.fmt()} %", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
            Text(time, color = TextSecondary, fontSize = TextSize.Label)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun StrengthCard(ex: JSONArray, cmp: health.athletedata.app.Workout.StrengthCompare? = null) {
    DarkCard {
        Caps(t("Übungen", "Exercises"))
        // Plan gegen gemacht: Sätze gesamt
        if (cmp != null && cmp.plannedSets > 0) {
            val ratio = (cmp.doneSets.toFloat() / cmp.plannedSets).coerceIn(0f, 1f)
            val col = if (cmp.doneSets >= cmp.plannedSets) RecGreen else RecYellow
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("${cmp.doneSets} von ${cmp.plannedSets} geplanten Sätzen", "${cmp.doneSets} of ${cmp.plannedSets} planned sets"),
                    color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${(ratio * 100).toInt()} %", color = col, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
                Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().clip(RoundedCornerShape(Corner.Bar)).background(col))
            }
        }
        for (i in 0 until ex.length()) {
            val e = ex.optJSONObject(i) ?: continue
            val row = cmp?.rows?.getOrNull(i)
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.str("name") ?: "", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                e.num("volumeKg")?.takeIf { it > 0 }?.let { Text("${it.fmt()} kg", color = TextSecondary, fontSize = TextSize.Caption) }
                row?.plannedSets?.let { ps ->
                    val ok = row.doneSets >= ps
                    Text("${row.doneSets}/$ps", color = if (ok) RecGreen else RecYellow, fontSize = TextSize.Caption, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(Corner.Tile))
                            .background((if (ok) RecGreen else RecYellow).copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 3.dp))
                }
            }
            row?.plan?.let { Text(t("Plan: $it", "Plan: $it"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp)) }
            val sets = e.optJSONArray("sets") ?: JSONArray()
            Spacer(Modifier.height(8.dp))
            SetTable(sets)
        }
        Spacer(Modifier.height(10.dp))
        Text(t("A = Aufwärmsatz", "W = warm-up set"), color = TextSecondary, fontSize = TextSize.Label)
    }
}

/** Sätze einer Übung als Tabelle: Satz, Wiederholungen bzw. Dauer, Gewicht – Zahlen rechtsbündig untereinander. */
@Composable
private fun SetTable(sets: JSONArray) {
    val list = (0 until sets.length()).mapNotNull { sets.optJSONObject(it) }
    if (list.isEmpty()) return
    val hasWeight = list.any { (it.num("weightKg") ?: 0.0) > 0 }
    val timed = list.all { it.num("reps") == null && it.num("durationSec") != null }
    val head = androidx.compose.ui.text.TextStyle(fontSize = TextSize.Label, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TextSecondary)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)) {
            Text(t("SATZ", "SET"), style = head, modifier = Modifier.width(48.dp))
            Text(if (timed) t("DAUER", "TIME") else t("WDH.", "REPS"), style = head, modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End)
            if (hasWeight) Text(t("GEWICHT", "WEIGHT"), style = head, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        var n = 0
        list.forEach { s ->
            val warm = s.str("type") == "warmup"
            val w = s.num("weightKg")
            // Halten (Plank) in Sekunden, sonst Wiederholungen
            val amount = s.num("reps")?.fmt() ?: s.num("durationSec")?.let { d -> val x = d.toInt(); if (x >= 60) "${x / 60}:${"%02d".format(x % 60)} min" else "$x s" } ?: "–"
            val col = if (warm) TextSecondary else TextPrimary
            HorizontalDivider(color = Track, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (warm) t("A", "W") else "${++n}", color = if (warm) RecYellow else TextSecondary, fontSize = TextSize.Footnote,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.width(48.dp))
                Text(amount, color = col, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
                if (hasWeight) Text(w?.takeIf { it > 0 }?.let { "${it.fmt(if (it % 1.0 == 0.0) 0 else 1)} kg" } ?: "–", color = col, fontSize = TextSize.Body,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
}

private val sourceLabels = mapOf(
    "garmin" to "Garmin", "rouvy" to "Rouvy", "hevy" to "Hevy", "whoop" to "WHOOP", "withings" to "Withings",
    "google_health" to "Google Health", "apple_health" to "Apple Health", "oura" to "Oura", "wahoo" to "Wahoo",
    "intervals" to "Intervals.icu", "strava" to "Strava", "zwift" to "Zwift", "peloton" to "Peloton",
    "concept2" to "Concept2", "trainingpeaks" to "TrainingPeaks", "polar" to "Polar", "coros" to "COROS", "suunto" to "Suunto",
)

fun sourceLabel(s: String?) = s?.let { sourceLabels[it] ?: it.replaceFirstChar { c -> c.uppercase() } }

/** Wetter während der Einheit; [line] = was es ungefähr ausgemacht hat. */
@Composable
private fun WeatherCard(w: health.athletedata.app.SessionWeather.At, line: String?) = DarkCard {
    Caps(t("Wetter", "Weather"))
    line?.let { Text(it, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp, modifier = Modifier.padding(top = 8.dp)) }
    Spacer(Modifier.height(12.dp))
    MetricRow(
        { m -> Metric(t("Temperatur", "Temperature"), "${w.temp.fmt()} °C".replace('-', '−'), m, size = 20, sub = if (Math.round(w.feels) != Math.round(w.temp)) t("gefühlt ${w.feels.fmt()} °C", "feels like ${w.feels.fmt()} °C").replace('-', '−') else null) },
        { m -> Metric("Wind", "${w.wind.fmt()} km/h", m, size = 20) },
        { m -> if (w.rain >= 0.1) Metric(t("Regen", "Rain"), "${w.rain.fmt(1)} mm", m, size = 20) else Metric(t("Himmel", "Sky"), health.athletedata.app.SessionWeather.sky(w.code) ?: t("trocken", "dry"), m, size = 20) },
    )
}

@Composable
private fun WindCard(w: JSONObject) {
    val share = w.optJSONObject("distance_share")
    val head = share.num("head")
    val tail = share.num("tail")
    val cross = share.num("cross") ?: if (head != null && tail != null) (1 - head - tail).coerceAtLeast(0.0) else null
    val parts = listOfNotNull(
        head?.let { Triple(t("Gegenwind", "Headwind"), it, RecRed) to t("von vorne", "from the front") },
        cross?.let { Triple(t("Seitenwind", "Crosswind"), it, TextSecondary) to t("von der Seite", "from the side") },
        tail?.let { Triple(t("Rückenwind", "Tailwind"), it, RecGreen) to t("von hinten", "from behind") },
    )
    val main = parts.maxByOrNull { it.first.second }?.first

    DarkCard {
        Caps("Wind", info = Info.WIND)
        Spacer(Modifier.height(10.dp))
        if (main != null) {
            Caps(t("Vorwiegend", "Mostly"))
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(main.first, color = main.third, fontSize = TextSize.Title1, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text(t("${(main.second * 100).fmt()} % der Strecke", "${(main.second * 100).fmt()} % of the route"), color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(bottom = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
        }
        MetricRow(
            { m -> Metric(t("Ø Wind", "Avg wind"), "${w.num("mean_speed_kph").fmt()} km/h", m, size = 20, sub = w.str("from_compass")?.let { t("aus ${compassDe[it] ?: it}", "from the ${compassDe[it] ?: it}") }) },
            { m -> Metric(t("Böen", "Gusts"), w.num("max_gust_kph")?.let { "${it.fmt()} km/h" } ?: "–", m, size = 20) },
        )
        if (parts.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            StackedBar(parts.map { it.first.second.toFloat() to it.first.third }, height = 12.dp)
            Spacer(Modifier.height(8.dp))
            parts.forEach { (p, sub) ->
                val (label, v, color) = p
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(10.dp))
                    Text(label, color = TextPrimary, fontSize = TextSize.Body, fontWeight = if (p == main) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.width(6.dp))
                    Text(sub, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
                    Text("${(v * 100).fmt()} %", color = if (p == main) color else TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(t("Anteil der Strecke – aus den Winddaten am Ort und deiner Fahrtrichtung laut GPS.", "Share of the route – from local wind data and your GPS heading."), color = TextSecondary, fontSize = TextSize.Label)
        }
    }
}

private val feelLabels get() = listOf("😫" to t("erschöpft", "exhausted"), "😓" to t("müde", "tired"), "😐" to "okay", "🙂" to t("gut", "good"), "😄" to t("super", "great"))

/** „Wie war's?“ – Anstrengung (RPE 1–10) und Gefühl (1–5), wird bei athletedata gespeichert. */
@Composable
private fun RatingCard(rpe0: Int?, feel0: Int?, state: health.athletedata.app.Load<String>, onSave: (Int?, Int?) -> Unit) {
    var rpe by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(rpe0) }
    var feel by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(feel0) }
    val changed = rpe != rpe0 || feel != feel0
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    DarkCard {
        Caps(t("Wie war's?", "How was it?"), info = Info.RATING)
        Spacer(Modifier.height(10.dp))
        Text(t("Anstrengung", "Effort"), color = TextSecondary, fontSize = TextSize.Caption)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (1..10).forEach { v ->
                val sel = rpe == v
                val c = when { v <= 3 -> RecGreen; v <= 6 -> RecYellow; v <= 8 -> Color(0xFFFF8A3D); else -> RecRed }
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(Corner.Tile))
                        .background(if (sel) c else CardBg2)
                        .androidx_click { rpe = if (sel) null else v },
                    contentAlignment = Alignment.Center,
                ) { Text("$v", color = if (sel) OnText else TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(t("sehr leicht", "very easy"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
            Text(t("maximal", "all out"), color = TextSecondary, fontSize = TextSize.Label)
        }
        Spacer(Modifier.height(12.dp))
        Text(t("Gefühl danach", "How it felt"), color = TextSecondary, fontSize = TextSize.Caption)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            feelLabels.forEachIndexed { i, (emoji, label) ->
                val v = i + 1
                val sel = feel == v
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(if (sel) CardBg2 else Color.Transparent)
                        .androidx_click { feel = if (sel) null else v }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(emoji, fontSize = TextSize.Title1, modifier = Modifier.alpha(if (sel || feel == null) 1f else 0.45f))
                    Text(label, color = if (sel) TextPrimary else TextSecondary, fontSize = TextSize.Label)
                }
            }
        }
        if (changed || state !is health.athletedata.app.Load.Idle) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (state) {
                    is health.athletedata.app.Load.Ok -> if (!changed) Text(t("✓ Bei athletedata gespeichert", "✓ Saved to athletedata"), color = RecGreen, fontSize = TextSize.Footnote)
                    is health.athletedata.app.Load.Error -> Text(state.message.take(120), color = RecRed, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
                    health.athletedata.app.Load.Loading -> Text(t("Speichere …", "Saving …"), color = TextSecondary, fontSize = TextSize.Footnote)
                    else -> {}
                }
                Spacer(Modifier.weight(1f, fill = state !is health.athletedata.app.Load.Error))
                if (changed && state !is health.athletedata.app.Load.Loading) {
                    AppButton(
                        onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onSave(rpe, feel) },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText),
                    ) { Text(t("Speichern", "Save"), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun Modifier.androidx_click(onClick: () -> Unit): Modifier {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    return this.clickable { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onClick() }
}

/** Rückfrage vor dem Ausblenden: was passiert und was nicht. */
@Composable
internal fun HideDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        title = { Text(t("Einheit ausblenden?", "Hide this session?"), color = TextPrimary) },
        text = {
            Text(t("Die Einheit verschwindet aus den Listen in atmeo. Bei athletedata und deiner Uhr bleibt sie erhalten und zählt weiter in Belastung und Statistik. Unter Einstellungen → Ausgeblendete Einheiten holst du sie zurück.",
                "The session disappears from the lists in atmeo. It stays at athletedata and on your watch and still counts towards load and statistics. Bring it back under Settings → Hidden sessions."),
                color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp)
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onConfirm) { Text(t("Ausblenden", "Hide"), color = RecRed, fontWeight = FontWeight.Bold) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) } },
    )
}

/** Gleiche Runde vor einem Jahr: Zeit, Tempo, Puls und Watt im Vergleich. */
@Composable
fun SameRouteCard(c: health.athletedata.app.SameRoute.Compare, onOpen: (() -> Unit)? = null) {
    DarkCard {
        Caps(t("Gleiche Runde vor einem Jahr", "Same route a year ago"))
        Text("${prettyDate(c.then.date.toString())} · ${c.then.name.ifBlank { t("Einheit", "Session") }} · ${c.then.km.fmt(1)} km",
            color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        @Composable
        fun row(label: String, then: String, now: String, delta: String?, better: Boolean?) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1.1f))
                Text(then, color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Text(now, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Text(delta ?: "", color = when (better) { true -> RecGreen; false -> RecYellow; null -> TextSecondary }, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1.1f))
            listOf(c.then.date.year.toString(), c.now.date.year.toString(), "Δ").forEach {
                Text(it, color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        fun sign(v: Double, digits: Int = 0) = (if (v > 0) "+" else if (v < 0) "−" else "±") + kotlin.math.abs(v).fmt(digits)
        fun pace(m: Double) = "%d:%02d".format(m.toInt(), kotlin.math.round((m - m.toInt()) * 60).toInt().coerceAtMost(59))
        row(t("Zeit", "Time"), prettyDuration(c.then.minutes), prettyDuration(c.now.minutes),
            sign(c.minutesDelta) + " min", if (kotlin.math.abs(c.minutesDelta) < 0.5) null else c.minutesDelta < 0)
        if (c.run) {
            val d = (c.now.paceMinKm - c.then.paceMinKm) * 60
            row(t("Pace", "Pace"), pace(c.then.paceMinKm), pace(c.now.paceMinKm), sign(d) + " s", if (kotlin.math.abs(d) < 1) null else d < 0)
        } else row(t("Tempo", "Speed"), c.then.speedKmh.fmt(1), c.now.speedKmh.fmt(1), sign(c.speedDelta, 1) + " km/h",
            if (kotlin.math.abs(c.speedDelta) < 0.1) null else c.speedDelta > 0)
        c.hrDelta?.let { row(t("Ø Puls", "Avg HR"), c.then.avgHr!!.fmt(), c.now.avgHr!!.fmt(), sign(it), null) }
        c.wattsDelta?.let { row(t("Ø Watt", "Avg watts"), c.then.avgWatts!!.fmt(), c.now.avgWatts!!.fmt(), sign(it), null) }
        val verdict = when {
            c.hrDelta != null && c.hrDelta!! <= -3 && (if (c.run) c.now.paceMinKm <= c.then.paceMinKm * 1.01 else c.now.speedKmh >= c.then.speedKmh * 0.99) ->
                t("Gleiches Tempo oder schneller bei niedrigerem Puls – du bist fitter als vor einem Jahr.", "Same pace or faster at a lower heart rate – you're fitter than a year ago.")
            c.minutesDelta < -1 -> t("Schneller als vor einem Jahr.", "Faster than a year ago.")
            c.minutesDelta > 1 -> t("Langsamer als vor einem Jahr – Wetter, Wind und Tagesform spielen mit.", "Slower than a year ago – weather, wind and how you felt all play a part.")
            else -> t("Fast genau wie vor einem Jahr.", "Almost exactly like a year ago.")
        }
        Text(verdict, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
        onOpen?.let { AppOutlinedButton(onClick = it, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text(t("Übereinanderlegen und teilen", "Overlay and share"), color = TextPrimary, maxLines = 1) } }
    }
}

/** Knöpfe oben in den Einheiten-Details: Teilen und in atmeo ausblenden. [id] = Aktivitäts-ID (null: aus der Antwort). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun androidx.compose.foundation.layout.RowScope.ActivityActions(
    vm: AppViewModel, state: health.athletedata.app.Load<JSONObject>, idArg: String?, source: String?, onBack: () -> Unit,
) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            var sharing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            // Langer Druck: sofort im Lieblingsstil teilen, ohne das Studio
            var quick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            (state as? health.athletedata.app.Load.Ok)?.value?.let { json ->
                val id = idArg ?: json.optJSONObject("activity")?.str("sourceActivityId") ?: return@let
                val a = json.optJSONObject("activity")
                val gps = hasRoute(a, id); val own = a?.num("startLat") == null && gps
                val sportKey = health.athletedata.app.WeekShareBuilder.sportKey(a?.str("sportType"))
                // Strecke und Verlauf (Leistung, Pace, Puls, Höhe) für die Karte holen; die FTP gilt nur fürs Rad
                fun open(now: Boolean = false) {
                    if (gps) vm.loadRoute(id, source ?: a?.str("source"), health.athletedata.app.Units.seconds(a))
                    if (sportKey == "ride") vm.loadPerf()
                    if (sportKey != "strength") vm.loadIntervalStream(id, source ?: a?.str("source"), health.athletedata.app.Units.seconds(a))
                    if (now) quick = true else sharing = true
                }
                val hap = androidx.compose.ui.platform.LocalHapticFeedback.current
                androidx.compose.foundation.layout.Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).combinedClickable(role = androidx.compose.ui.semantics.Role.Button, enabled = !quick,
                    onLongClickLabel = t("Sofort im letzten Stil teilen", "Share right away in the last style"), onLongClick = { hap.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); open(now = true) }) { open() }, contentAlignment = Alignment.Center) {
                    if (quick) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), color = RecGreen, strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Share, t("Teilen", "Share"), tint = TextPrimary)
                }
                val auto by vm.autoShare.collectAsState()
                var firstCard by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
                var initial by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<health.athletedata.app.OverlayStyle?>(null) }
                LaunchedEffect(auto) {
                    auto?.let { style ->
                        vm.autoShare.value = null; firstCard = vm.autoCard.value; vm.autoCard.value = null
                        initial = style; open()
                    }
                }
                if (sharing || quick) {
                    val routes by vm.routeShapes.collectAsState()
                    val milestones by vm.milestones.collectAsState()
                    val season = (vm.season.collectAsState().value as? health.athletedata.app.Load.Ok)?.value
                    val same by vm.sameRoute.collectAsState()
                    val date = a?.str("date")?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
                    val races = season?.let { s -> listOf(s.raceName to s.raceDate) + (s.recentRaces + s.upcomingRaces).map { it.name to it.date } }.orEmpty()
                    val badges = androidx.compose.runtime.remember(milestones, season, same, id) {
                        health.athletedata.app.ShareStudio.badges(sportKey, date, milestones, races.firstOrNull { it.second == date }, same[id])
                    }
                    val tri = season?.let { s -> health.athletedata.app.RaceDistances.detect(s.raceName, null)?.let { it.swimKm > 0 && it.bikeKm > 0 } } == true
                    val streams by vm.intervalStreams.collectAsState()
                    val perf by vm.perf.collectAsState()
                    val trace = remember(streams[id]) { health.athletedata.app.RideStream.parse(streams[id]) }
                    val ftp = remember(json, perf) { if (sportKey == "ride") json.optJSONObject("derived_metrics")?.optJSONObject("basis")?.num("ftp_watts") ?: vm.ftp() else null }
                    // Koppeltag: folgt direkt eine Einheit einer anderen Sportart, gibt es beide auch auf einer Karte
                    var chain by remember(id) { androidx.compose.runtime.mutableStateOf<List<health.athletedata.app.Bricks.Part>>(emptyList()) }
                    var chained by remember(id) { androidx.compose.runtime.mutableStateOf(false) }
                    LaunchedEffect(id) {
                        chain = vm.brickChain(json); chained = true
                        chain.filter { it.id != id }.forEach { p -> val x = p.json.optJSONObject("activity")
                            if (x?.num("startLat") != null || health.athletedata.app.OwnRoute.of(p.id) != null) vm.loadRoute(p.id, x?.str("source"), p.minutes * 60)
                            vm.loadIntervalStream(p.id, x?.str("source"), p.minutes * 60) }
                    }
                    val brick = remember(chain, routes, streams, season) {
                        fun gpsOf(p: health.athletedata.app.Bricks.Part) = p.json.optJSONObject("activity")?.num("startLat") != null || health.athletedata.app.OwnRoute.of(p.id) != null
                        chain.takeIf { c -> c.size >= 2 && c.all { streams.containsKey(it.id) && (!gpsOf(it) || routes.containsKey(it.id)) } }
                            ?.let { c -> BrickUi(c, c.map { p -> if (gpsOf(p)) routes[p.id] else null }, c.map { health.athletedata.app.RideStream.parse(streams[it.id]) }, races.firstOrNull { it.second == date }?.first) }
                    }
                    // Das letzte Mal auf derselben Strecke, erst gesucht, wenn die eigene Strecke da ist
                    val way = if (gps) routes[id] else null
                    var last by remember(id) { androidx.compose.runtime.mutableStateOf<Pair<JSONObject, health.athletedata.app.RideStream.Data>?>(null) }
                    var searched by remember(id) { androidx.compose.runtime.mutableStateOf(false) }
                    LaunchedEffect(id, way) {
                        if (last == null && !own && !way.isNullOrEmpty() && (sportKey == "ride" || sportKey == "run")) last = vm.lastSameWay(json, way)
                        if (!gps || way != null) searched = true
                    }
                    val settled = searched && chained && (chain.size < 2 || brick != null) && (sportKey == "strength" || streams.containsKey(id))
                    var adding by remember(id) { androidx.compose.runtime.mutableStateOf(false) }
                    // Mit einer neuen Strecke gibt es neue Karten: Auswahl und Vorschläge beginnen von vorn
                    if (sharing) androidx.compose.runtime.key(own) { ActivityShareDialog(json, if (gps) way else emptyList(), initial, badges, tri, trace, ftp, brick, last, settled, if (canAddRoute(a)) { { adding = true } } else null, firstCard) { sharing = false; firstCard = null; initial = null } }
                    if (adding) OwnRouteDialog(vm, a, id) { adding = false }
                    if (quick) {
                        val ready = (!gps || routes.containsKey(id)) && (sportKey == "strength" || streams.containsKey(id))
                        var late by remember { androidx.compose.runtime.mutableStateOf(false) }
                        LaunchedEffect(Unit) { kotlinx.coroutines.delay(15_000); late = true }
                        val prefs = remember { health.athletedata.app.appPrefs(ctx) }
                        if (ready || late) {
                            // Vergleich und Koppeltag brauchen eine zweite Einheit: kurz darauf warten, sonst öffnet das Studio
                            val card = health.athletedata.app.ShareStudio.taste(prefs, sportKey).card.orEmpty(); val wait = !late && (card.startsWith("lap") && last == null || card.startsWith("brick") && brick == null)
                            LaunchedEffect(wait) {
                                if (wait) return@LaunchedEffect
                                val content = activityShareContent(json, way, prefs.getBoolean(SHOW_ROUTE, true), 500, badges, tri, trace, ftp, if (health.athletedata.app.MapTiles.enabled(prefs)) health.athletedata.app.MapTiles.online(ctx) else null, brick, health.athletedata.app.FlightTiles.enabled(prefs), last)
                                val got = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { quickShare(ctx, content) }.getOrNull() }
                                val ok = got != null && runCatching { health.athletedata.app.Share.share(ctx, got.first, if (health.athletedata.app.ShareStudio.copyCaption(prefs)) got.second else null) }.isSuccess
                                // Noch kein Lieblingsstil: Das Studio zeigt die Auswahl
                                if (!ok) sharing = true
                                quick = false
                            }
                        }
                    }
                }
                var hiding by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                IconButton(onClick = { hiding = true }) {
                    Icon(Icons.Filled.VisibilityOff, t("In atmeo ausblenden", "Hide in atmeo"), tint = TextPrimary)
                }
                if (hiding) HideDialog(onDismiss = { hiding = false }) {
                    health.athletedata.app.Hidden.hide(health.athletedata.app.appPrefs(ctx),
                        health.athletedata.app.Hidden.Entry(id, a?.str("date"), a?.str("name") ?: ""))
                    hiding = false
                    android.widget.Toast.makeText(ctx, t("Ausgeblendet – in den Einstellungen wieder einblendbar", "Hidden – you can show it again in Settings"), android.widget.Toast.LENGTH_LONG).show()
                    onBack()
                }
            }
}
