package health.athletedata.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Hidden
import health.athletedata.app.PosterCards
import health.athletedata.app.RouteBook
import health.athletedata.app.RouteSet
import health.athletedata.app.ShareFormat
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** „Alle Strecken“: sammelt die eigenen Strecken eines Zeitraums und zeichnet sie übereinander. */
@Composable
fun RoutesPictureScreen(vm: AppViewModel, film: Boolean = false, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    var span by rememberSaveable { mutableStateOf(RouteBook.Span.YEAR) }
    var again by remember { mutableIntStateOf(0) }
    val tracks by health.athletedata.app.Tracks.entries.collectAsState(); val reading by vm.trackImport.collectAsState()
    // Nach dem Einlesen des Garmin-Exports noch einmal sammeln
    LaunchedEffect(span, again, tracks.size, reading?.running == true) { if (reading?.running != true) vm.collectRoutes(span) }
    val state by vm.routeBook.collectAsState()
    RoutesPictureContent(state, span, onSpan = { span = it }, onRetry = { again++ }, onBack = onBack, film = film,
        extra = { if (!vm.demo.collectAsState().value) TracksEntry(vm, state.missing) })
}

@Composable
fun RoutesPictureContent(state: RouteBook.State, span: RouteBook.Span, onSpan: (RouteBook.Span) -> Unit = {}, onRetry: () -> Unit = {}, onBack: () -> Unit = {}, today: LocalDate = LocalDate.now(), /** Den Jahresfilm öffnen, sobald alles geladen ist. */ film: Boolean = false, extra: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    var sport by rememberSaveable { mutableStateOf<String?>(null) }
    val hidden by Hidden.entries.collectAsState()
    val sports = remember(state) { RouteBook.sports(state) }
    val want = sport?.takeIf { it in sports }
    var share by remember { mutableStateOf<RouteSet?>(null) }
    /** Karte, mit der das Studio aufgeht; null = der Lieblingsstil. */
    var card by remember { mutableStateOf<String?>(null) }
    var set by remember { mutableStateOf<RouteSet?>(null) }
    var img by remember { mutableStateOf<ImageBitmap?>(null) }
    // Erst teilen, wenn alles da ist: Sonst stünde „Mein Jahr“ mit zu wenig Kilometern im Bild
    val ready = set != null && !state.busy
    var opened by rememberSaveable { mutableStateOf(!film) }
    LaunchedEffect(ready) { if (ready && !opened && set?.year != null) { opened = true; card = YEAR_FILM; share = set } }
    // Neue Strecken kommen im Sekundentakt dazu: höchstens gut drei Bilder je Sekunde zeichnen
    val input by rememberUpdatedState(Triple(state, want, hidden))
    val paper = ThemeState.light
    LaunchedEffect(paper) {
        snapshotFlow { input }.conflate().collect { (s, k, h) ->
            val made = withContext(Dispatchers.Default) {
                RouteBook.set(s, k, today) { Hidden.isHidden(it.id, it.date.toString(), it.name, h) }?.let { r -> r to PosterCards.routes(ctx, r, paper, ShareFormat.FEED.h).asImageBitmap() }
            }
            set = made?.first; img = made?.second
            delay(300)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Alle Strecken", "All routes"), Modifier.weight(1f), info = Info.ROUTE_PICTURE)
            if (ready) IconButton(onClick = { card = null; share = set }) { Icon(Icons.Filled.Share, t("Teilen", "Share"), tint = TextPrimary) }
        }
        ChipRow(listOf(0 to t("3 Monate", "3 months"), 1 to "${RouteBook.year(today)}", 2 to t("12 Monate", "12 months")), RouteBook.Span.entries.indexOf(span), { onSpan(RouteBook.Span.entries[it]) })
        Scroll {
            if (state.error != null && state.items.isEmpty()) ErrorState(state.error, onRetry)
            else if (!state.busy && set == null && state.span != null) EmptyCard(Icons.Filled.Route, t("Noch keine Strecken", "No routes yet"),
                if (state.failed > 0) t("Die Strecken ließen sich gerade nicht laden.", "The routes couldn't be loaded right now.")
                else if (state.missing > 0) t("athletedata hat zu deinen Einheiten noch keine GPS-Aufzeichnung. Neue Einheiten erscheinen hier von selbst.", "athletedata has no GPS recording for your sessions yet. New sessions will appear here by themselves.")
                else t("Sobald du draußen mit GPS fährst oder läufst, entsteht hier dein Bild.", "Once you ride or run outside with GPS, your picture appears here.")).also { extra() }
            else {
                Box(Modifier.fillMaxWidth().aspectRatio(ShareFormat.FEED.ratio).clip(RoundedCornerShape(Corner.Card)).background(CardBg)
                    .then(if (ready) Modifier.clickable(onClickLabel = t("Teilen", "Share")) { card = null; share = set } else Modifier), contentAlignment = Alignment.Center) {
                    img?.let { Image(it, t("Alle Strecken übereinander", "All routes on top of each other"), Modifier.fillMaxSize()) }
                        ?: Text(t("Strecken werden gesucht …", "Looking for routes …"), color = TextSecondary, fontSize = TextSize.Body)
                }
                RoutesProgress(state, onRetry, set?.away ?: 0)
                set?.year?.takeIf { ready }?.let { y -> YearFilmRow(y) { card = YEAR_FILM; share = set } }
                extra()
                if (sports.size > 1) ChipRow(listOf(0 to t("Alle", "All"), 1 to t("Rad", "Bike"), 2 to t("Laufen", "Running")), when (want) { "ride" -> 1; "run" -> 2; else -> 0 },
                    { sport = listOf(null, "ride", "run")[it] }, inset = 0.dp)
                Text(t("Ohne Straßen und Ortsnamen. Anfang und Ende jeder Strecke fehlen, damit niemand sieht, wo du wohnst.",
                    "No streets or place names. The start and end of every route are cut so nobody can see where you live.") +
                    (if (state.missing > 0) t(" Die Zahlen zählen alle Einheiten draußen, gezeichnet sind die mit GPS.", " The numbers count every outdoor session; those with GPS are drawn.") else "") +
                    (if (ready && set?.year?.named == true) t(" Im Film stehen die Namen deiner Rennen.", " The film shows the names of your races.") else ""), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp))
                if (ready) AppButton(onClick = { card = null; share = set }, modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) {
                    Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(t("Bild teilen", "Share picture"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    share?.let { s -> ShareStudioDialog(remember(s) { routesShareContent(s) }, onDismiss = { share = null }, initialCard = card) }
}

/** „42 von 130 Strecken“ mit Balken; am Ende, wie viele Strecken im Bild sind. */
@Composable
private fun RoutesProgress(state: RouteBook.State, onRetry: () -> Unit, away: Int) {
    val n = state.items.size; val drawn = state.items.count { !state.ways[it.id].isNullOrEmpty() }; val at = state.done + state.failed
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(when {
            state.listing || n == 0 -> t("Einheiten werden gesucht …", "Looking for sessions …")
            state.busy -> t("$at von $n Strecken geladen", "$at of $n routes loaded")
            state.failed > 0 -> t("$drawn Strecken, ${state.failed} ließen sich nicht laden", "$drawn routes, ${state.failed} couldn't be loaded")
            else -> if (drawn == 1) t("1 Strecke", "1 route") else t("$drawn Strecken", "$drawn routes")
        }, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
        if (state.busy && n > 0) {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track).semantics { contentDescription = "$at / $n" }) {
                Box(Modifier.fillMaxWidth((at.toFloat() / n).coerceIn(0f, 1f)).height(4.dp).background(RecGreen)) }
            Text(t("Beim ersten Mal dauert es etwas, danach sind sie gespeichert.", "The first time takes a moment, after that they are stored."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
        } else if (!state.busy && state.failed > 0) Text(t("Noch einmal versuchen", "Try again"), color = Accent, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable(onClick = onRetry).padding(vertical = 8.dp))
        val why = if (state.busy) emptyList() else listOfNotNull(
            state.missing.takeIf { it > 0 }?.let { if (it == 1) t("Zu 1 weiteren Einheit hat athletedata keine GPS-Aufzeichnung.", "athletedata has no GPS recording for 1 more session.")
                else t("Zu $it weiteren Einheiten hat athletedata keine GPS-Aufzeichnung.", "athletedata has no GPS recording for $it more sessions.") +
                    (state.since?.let { d -> prettyDate(d.toString()).let { t(" Die meisten stammen aus der Zeit vor deiner ersten gespeicherten Strecke ($it).", " Most of them are from before your first stored route ($it).") } } ?: "") },
            state.close.takeIf { it > 0 }?.let { if (it == 1) t("1 kurze Runde liegt ganz im ausgeblendeten Bereich um den Start.", "1 short route lies entirely in the hidden area around the start.")
                else t("$it kurze Runden liegen ganz im ausgeblendeten Bereich um den Start.", "$it short routes lie entirely in the hidden area around the start.") },
            away.takeIf { it > 0 }?.let { if (it == 1) t("1 Tour liegt weiter weg und zählt nur bei den Zahlen mit.", "1 tour is further away and only counts towards the numbers.")
                else t("$it Touren liegen weiter weg und zählen nur bei den Zahlen mit.", "$it tours are further away and only count towards the numbers.") })
        if (why.isNotEmpty()) Text(why.joinToString(" "), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp), modifier = Modifier.padding(top = 4.dp))
    }
}

/** Zeile, die das Teilen-Studio beim Film öffnet. */
@Composable
private fun YearFilmRow(y: health.athletedata.app.YearFilm.Year, onClick: () -> Unit) = DarkCard(Modifier.clip(RoundedCornerShape(Corner.Card)).clickable(onClickLabel = t("Öffnen", "Open"), onClick = onClick)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.PlayArrow, null, tint = Accent, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(y.name, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(t("Flug durch deine Strecken, als Video zum Teilen", "A flight through your routes, as a video to share"), color = TextSecondary, fontSize = TextSize.Caption)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

/** Zeile, die zum gemeinsamen Bild führt. */
@Composable
fun RoutesPictureRow(onClick: () -> Unit) = DarkCard(Modifier.clip(RoundedCornerShape(Corner.Card)).clickable(onClick = onClick)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Route, null, tint = Accent, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Alle Strecken in einem Bild", "All routes in one picture"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(t("Dein Jahr als Zeichnung, zum Teilen", "Your year as a drawing, ready to share"), color = TextSecondary, fontSize = TextSize.Caption)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

private const val YEAR_FILM = "yearfilm"

/** Inhalt des Teilen-Studios für „Alle Strecken“. */
fun routesShareContent(s: RouteSet): ShareContent = ShareContent(
    key = "routes", dialogTitle = t("Alle Strecken teilen", "Share all routes"), title = s.title, stats = emptyList(),
    cards = filmCards("Poster", t("Alle Strecken als Bild, als Video nacheinander gezeichnet", "All routes as artwork, drawn one after another as a video"), "poster", null, light = t("Papier", "Paper")) { c, sel, paper, h, play -> PosterCards.routes(c, s.titled(sel.title), paper, h, play) } + listOfNotNull(s.year?.let { y ->
        // Ein eigener Titel gilt auch hier, sonst steht „Mein Jahr im Sport“ über den Kilometern
        fun own(sel: ShareSel) = sel.title?.takeIf { it != s.title }
        StudioCard(y.name, t("Flug durch deine Strecken, mit Halt an den Höhepunkten", "A flight through your routes, pausing at the highlights"), YEAR_FILM, map = false,
            film = { c, sel, f -> health.athletedata.app.YearFilm.film(c, y, f.h, sel.film.length, own(sel)) }) { c, sel, f -> health.athletedata.app.YearFilm.picture(c, y, f.h, own(sel)) } }), overlay = null,
    caption = { sel -> listOfNotNull(sel.title, s.period).joinToString(" · ") + "\n" + (listOf("${health.athletedata.app.ShareReport.int(s.km)} km") + s.stats.map { "${it.label}: ${it.value} ${it.unit}" }).joinToString("\n") +
        "\n\n" + t("#Ausdauersport #MeinJahr", "#Endurance #MyYear") },
)
