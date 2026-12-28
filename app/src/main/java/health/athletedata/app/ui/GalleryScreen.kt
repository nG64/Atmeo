package health.athletedata.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Gallery
import health.athletedata.app.Gallery.Look
import health.athletedata.app.Hidden
import health.athletedata.app.MiniArt
import health.athletedata.app.OverlayStyle
import health.athletedata.app.PosterCards
import health.athletedata.app.Progress
import health.athletedata.app.RouteBook
import health.athletedata.app.ShareFormat
import health.athletedata.app.YearFilm
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Galerie: alle Filme, Karten und Rückblicke mit kleiner Vorschau. [onPage] öffnet eigene Seiten, [onSession] eine Einheit im Studio. */
@Composable
fun GalleryScreen(vm: AppViewModel, onBack: () -> Unit, onPage: (Look) -> Unit, onSession: (Progress.Session) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val look = chosen?.let { c -> Look.entries.firstOrNull { it.name == c } }
    LaunchedEffect(Unit) { vm.loadGallery() }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    if (look != null) {
        DetailBack { chosen = null }
        LaunchedEffect(Unit) { vm.loadAllSessions() }
        val st by vm.allSessions.collectAsState(); val hidden by Hidden.entries.collectAsState(); val minis by vm.minis.collectAsState()
        val list = remember(st.list, hidden, look, minis) { Gallery.sessions(look, st.list.filterNot { Hidden.isHidden(null, it.date, it.name, hidden) }) { s -> minis[MiniArt.key(s)]?.let { it.kind != MiniArt.Kind.ROUTE } == true } }
        GalleryPick(look, list, st.loading, minis, vm::mini, if (st.done) null else ({ vm.loadAllSessions(more = true) }), { chosen = null }) { s ->
            vm.autoCard.value = look.card?.takeIf { it != "photo" }
            vm.autoShare.value = if (look == Look.PHOTO) OverlayStyle.STICKER else OverlayStyle.CARD
            onSession(s)
        }
        return
    }
    DetailBack(onBack = onBack)
    val sample by vm.gallery.collectAsState(); val book by vm.routeBook.collectAsState(); val hidden by Hidden.entries.collectAsState()
    val ctx = LocalContext.current; val prefs = remember { health.athletedata.app.appPrefs(ctx) }
    // Kleine Bilder aus den eigenen Daten; solange nichts da ist, steht eine Zeichnung an ihrer Stelle
    val content = remember(sample) { sample.main?.let { m ->
        val brick = if (sample.race.size >= 2) BrickUi(sample.race.map { it.first }, sample.race.map { it.second.route }, sample.race.map { it.second.trace }, sample.event) else null
        runCatching { activityShareContent(m.json, m.route, trace = m.trace, air = health.athletedata.app.FlightTiles.enabled(prefs), last = sample.last, brick = brick) }.getOrNull()
    } }
    val year = remember(book, hidden) { if (book.busy) null else RouteBook.set(book, null, java.time.LocalDate.now()) { Hidden.isHidden(it.id, it.date.toString(), it.name, hidden) } }
    val draw: (Look) -> ((Context) -> Bitmap)? = { l ->
        val f = ShareFormat.FEED; val sel = content?.let { ShareSel(it.title, it.stats.take(it.cardStats), it.badges) }
        when (l) {
            Look.YEARFILM -> year?.year?.let { y -> { c: Context -> YearFilm.picture(c, y, f.h) } }
            Look.ROUTES -> year?.let { r -> { c: Context -> PosterCards.routes(c, r, false, f.h) } }
            else -> l.card?.let { k -> content?.cards?.firstOrNull { it.key == k } }?.let { card -> { c: Context -> (card.thumb ?: card.render)(c, sel!!, f) } }
        }
    }
    pages.SaveableStateProvider("start") { GalleryContent(draw, listOf(content, year), sample.done, onBack) { l -> if (l.card != null) chosen = l.name else onPage(l) } }
}

/** Übersicht; [key] löst neue Bilder aus. */
@Composable
fun GalleryContent(draw: (Look) -> ((Context) -> Bitmap)?, key: Any?, done: Boolean, onBack: () -> Unit = {}, onPick: (Look) -> Unit = {}) {
    val ctx = LocalContext.current; val pics = remember { mutableStateMapOf<Look, ImageBitmap>() }; val gate = remember { Semaphore(2) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Galerie", "Gallery"), Modifier.weight(1f))
        }
        LazyVerticalGrid(GridCells.Adaptive(158.dp), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Gallery.Group.entries.forEach { g ->
                item(key = g.name, span = { GridItemSpan(maxLineSpan) }) { Text(g.title, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = if (g.ordinal == 0) 4.dp else 14.dp)) }
                items(Look.entries.filter { it.group == g }, key = { it.name }) { l ->
                    LaunchedEffect(key, l) { draw(l)?.let { d -> gate.withPermit { withContext(Dispatchers.Default) { runCatching { d(ctx).let { b -> Bitmap.createScaledBitmap(b, 420, 525, true).asImageBitmap() } }.getOrNull() } }?.let { pics[l] = it } } }
                    Column(Modifier.clickable(role = Role.Button) { onPick(l) }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(ShareFormat.FEED.ratio).clip(RoundedCornerShape(Corner.Card)).background(CardBg), contentAlignment = Alignment.Center) {
                            val p = pics[l]
                            if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else LookArt(l, Modifier.fillMaxSize())
                        }
                        Row(Modifier.padding(top = 8.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (l.film) Icon(Icons.Filled.PlayArrow, t("Auch als Video", "Also as a video"), tint = TextSecondary, modifier = Modifier.size(20.dp).clip(CircleShape).background(CardBg2).padding(3.dp))
                        }
                        Text(l.sub, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp))
                    }
                }
            }
            if (!done) item(key = "busy", span = { GridItemSpan(maxLineSpan) }) { Text(t("Bilder aus deinen Einheiten werden gezeichnet …", "Drawing pictures from your sessions …"), color = TextSecondary, fontSize = TextSize.Caption) }
        }
    }
}

/** Zweiter Schritt: die passende Einheit. */
@Composable
fun GalleryPick(look: Look, list: List<Progress.Session>, loading: Boolean, minis: Map<String, MiniArt> = emptyMap(), onMini: suspend (Progress.Session) -> Unit = {}, onMore: (() -> Unit)? = null, onBack: () -> Unit = {}, onPick: (Progress.Session) -> Unit = {}) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Galerie", "Gallery"), Modifier.weight(1f))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
            item(key = "head") { Column(Modifier.padding(horizontal = 4.dp).padding(bottom = 8.dp)) {
                Text(t("${look.title}: Welche Einheit?", "${look.title}: which session?"), color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
                Text(look.needs, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
            } }
            if (list.isEmpty() && !loading) item(key = "none") { EmptyCard(Icons.Filled.Route, t("Nichts Passendes dabei", "Nothing suitable"), t("In den geladenen Monaten gibt es keine Einheit dafür.", "There is no session for this in the loaded months.")) }
            items(list, key = { "${it.date}|${it.name}|${it.leg}|${it.km}" }) { s ->
                LaunchedEffect(MiniArt.key(s)) { onMini(s) }
                PictureRow(s, minis[MiniArt.key(s)]) { onPick(s) }
            }
            item(key = "more") { Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) {
                if (loading) LoadingBar(Modifier.fillMaxWidth(0.5f)) else onMore?.let { AppOutlinedButton(onClick = it) { Text(t("Ältere laden", "Load older")) } }
            } }
        }
    }
}

/** Ruhige Zeichnung, solange es kein eigenes Bild gibt. */
@Composable
private fun LookArt(l: Look, modifier: Modifier) {
    val ink = TextSecondary; val main = when (l.group) { Gallery.Group.FILMS -> LoadBlue; Gallery.Group.CARDS -> Teal; Gallery.Group.LOOKBACK -> SleepPurple }
    Canvas(modifier) {
        val w = size.width; val h = size.height; val s = 2.5.dp.toPx(); val line = Stroke(s, cap = StrokeCap.Round)
        fun way(pts: List<Pair<Float, Float>>, c: Color, stroke: Stroke = line) { val p = androidx.compose.ui.graphics.Path().apply { moveTo(pts[0].first * w, pts[0].second * h)
            for (i in 1 until pts.size) { val (a, b) = pts[i - 1] to pts[i]; quadraticTo(a.first * w, a.second * h, (a.first + b.first) / 2 * w, (a.second + b.second) / 2 * h) }; lineTo(pts.last().first * w, pts.last().second * h) }; drawPath(p, c, style = stroke) }
        val loop = listOf(0.24f to 0.66f, 0.20f to 0.48f, 0.34f to 0.36f, 0.50f to 0.42f, 0.62f to 0.30f, 0.78f to 0.40f, 0.74f to 0.58f, 0.56f to 0.62f, 0.46f to 0.72f)
        when (l) {
            Look.WEEK -> listOf(0.35f, 0.6f, 0.2f, 0.75f, 0.45f, 1f, 0.65f).forEachIndexed { i, v -> val x = w * (0.2f + 0.1f * i); drawLine(main.copy(alpha = 0.35f + 0.6f * v), Offset(x, h * 0.66f), Offset(x, h * (0.66f - 0.32f * v)), w * 0.055f, StrokeCap.Round) }
            Look.MONTH -> for (r in 0..4) for (c in 0..6) { val v = ((r * 7 + c) * 37 % 11) / 10f; drawCircle(main.copy(alpha = 0.2f + 0.75f * v), w * (0.012f + 0.028f * v), Offset(w * (0.2f + 0.1f * c), h * (0.34f + 0.08f * r))) }
            Look.YEAR -> { val r = w * 0.28f; for (i in 0 until 12) { val v = ((i * 5 + 3) % 12) / 12f; drawArc(main.copy(alpha = 0.3f + 0.65f * v), -90f + i * 30f + 3f, 24f, false, Offset(w / 2 - r, h / 2 - r), Size(2 * r, 2 * r), style = Stroke(w * (0.03f + 0.05f * v), cap = StrokeCap.Butt)) } }
            Look.YEARFILM, Look.ROUTES -> for (k in 0..4) way(loop.map { (x, y) -> (0.5f + (x - 0.5f) * (0.55f + 0.16f * k) + 0.05f * (k % 3 - 1)) to (0.5f + (y - 0.5f) * (0.6f + 0.2f * ((k * 2) % 5) / 2f)) }, (if (k % 2 == 0) main else Teal).copy(alpha = 0.35f + 0.12f * k))
            Look.DUEL, Look.LAP -> { way(loop, ink.copy(alpha = 0.5f)); way(loop.take(6), main); drawCircle(main, s * 2.2f, Offset(loop[5].first * w, loop[5].second * h)); drawCircle(ink, s * 2.2f, Offset(loop[3].first * w, loop[3].second * h)) }
            Look.RACE -> listOf(sport("swim").color to 0.18f, sport("ride").color to 0.44f, sport("run").color to 0.3f).fold(0.2f) { x, (c, len) -> drawLine(c, Offset(w * x, h / 2), Offset(w * (x + len * 0.6f), h / 2), w * 0.06f, StrokeCap.Round); x + len * 0.6f + 0.06f }
            Look.PHOTO -> { val r = androidx.compose.ui.geometry.CornerRadius(w * 0.05f); drawRoundRect(main, Offset(w * 0.2f, h * 0.3f), Size(w * 0.6f, h * 0.38f), r, line); drawCircle(ink.copy(alpha = 0.6f), w * 0.045f, Offset(w * 0.64f, h * 0.4f), style = line)
                val p = androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.24f, h * 0.63f); lineTo(w * 0.4f, h * 0.45f); lineTo(w * 0.52f, h * 0.58f); lineTo(w * 0.6f, h * 0.51f); lineTo(w * 0.76f, h * 0.63f) }; drawPath(p, main, style = Stroke(s, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)) }
            Look.SERIES -> { val r = androidx.compose.ui.geometry.CornerRadius(w * 0.05f); drawRoundRect(ink.copy(alpha = 0.35f), Offset(w * 0.32f, h * 0.26f), Size(w * 0.46f, h * 0.44f), r, line); drawRoundRect(main, Offset(w * 0.22f, h * 0.32f), Size(w * 0.46f, h * 0.44f), r, line) }
            else -> { way(loop, main); drawCircle(main, s * 2.2f, Offset(loop.last().first * w, loop.last().second * h)) }
        }
    }
}
