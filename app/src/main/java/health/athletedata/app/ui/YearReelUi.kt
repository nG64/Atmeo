package health.athletedata.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import health.athletedata.app.RecapPage
import health.athletedata.app.RouteBook
import health.athletedata.app.Share
import health.athletedata.app.ShareFilm
import health.athletedata.app.ShareFormat
import health.athletedata.app.ShareStudio
import health.athletedata.app.YearFilm
import health.athletedata.app.YearReel
import health.athletedata.app.YearShare
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val STYLE = "year_style"; private const val OFF = "year_off"

/** Jahresrückblick: die Seiten im gewählten Stil und von dort aus das Reel. */
@Composable
internal fun YearReelHost(vm: AppViewModel, share: YearShare, pages: List<RecapPage>, onClose: () -> Unit) {
    val book by vm.routeBook.collectAsState(); val hidden by Hidden.entries.collectAsState(); val today = remember { LocalDate.now() }
    // Strecken kommen nebenbei; bis dahin zeigen die Seiten Motive ohne Strecke
    LaunchedEffect(share.year) { if (book.span != RouteBook.Span.YEAR || book.items.isEmpty()) vm.collectRoutes(RouteBook.Span.YEAR) }
    val ready = book.span == RouteBook.Span.YEAR && !book.busy
    val legs by produceState(emptyList<YearFilm.Leg>(), ready, book.items.size, hidden) { value = if (!ready) emptyList() else withContext(Dispatchers.Default) {
        RouteBook.set(book, null, today) { Hidden.isHidden(it.id, it.date.toString(), it.name, hidden) }?.year?.legs.orEmpty().filter { it.date.year == share.year } } }
    val ctx = LocalContext.current
    val inside by produceState<health.athletedata.app.YearInside?>(null, ready, book.items.size, hidden) { value = if (!ready) null else withContext(Dispatchers.Default) {
        health.athletedata.app.YearInside.of(book, share.year, health.athletedata.app.World.all(ctx)) { Hidden.isHidden(it.id, it.date.toString(), it.name, hidden) } } }
    YearReelScreen(remember(share, pages, legs, inside) { YearReel.Data(share.year, share, pages, legs, inside) }, onClose, loading = !ready && book.error == null)
}

@Composable
internal fun YearReelScreen(d: YearReel.Data, onClose: () -> Unit, loading: Boolean = false, /** Gleich das Reel öffnen (Vorschaubilder). */ studio: Boolean = false) {
    val ctx = LocalContext.current; val prefs = remember { appPrefs(ctx) }
    var style by remember { mutableStateOf(YearReel.Style.of(prefs.getString(STYLE, null))) }; var making by rememberSaveable { mutableStateOf(studio) }
    val pick = { s: YearReel.Style -> style = s; prefs.edit().putString(STYLE, s.key).apply() }
    if (making) { DetailBack(onBack = { making = false }); ReelStudio(d, style, pick, loading) { making = false }; return }
    val scenes = remember(d) { YearReel.scenes(d) }
    val pages = remember(scenes) { scenes.map { RecapPage(it.kicker, it.big, it.unit, it.text, it.facts, 0xFF1ED67A, key = it.key) } }
    RecapStory(pages, onClose, title = t("Jahresrückblick ${d.year}", "Year in review ${d.year}"), year = d.share,
        view = { i, on, mod -> Box(mod.fillMaxSize(), contentAlignment = Alignment.Center) { ScenePlayer(d, style, scenes[i], on, Modifier.aspectRatio(9f / 16f).clip(RoundedCornerShape(Corner.Sheet))) } },
        content = { i -> yearContent(d, style, scenes, i) },
        bottom = { Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
            StyleRow(style, pick); Spacer(Modifier.height(8.dp))
            AppButton({ making = true }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(t("Als Reel posten", "Post as a reel"), fontWeight = FontWeight.Bold) } } })
}

@Composable private fun StyleRow(style: YearReel.Style, onPick: (YearReel.Style) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
    YearReel.Style.entries.forEach { s -> StudioChip(s.title, s == style) { onPick(s) } } }

/** Seite, Reel-Titelbild und die bisherigen Jahreskarten im Teilen-Studio. */
private fun yearContent(d: YearReel.Data, style: YearReel.Style, scenes: List<YearReel.Scene>, i: Int): ShareContent {
    val base = recapShareContent(d.pages, d.pages.first(), null, d.share, null); val s = scenes[i.coerceIn(scenes.indices)]
    return ShareContent(base.key, base.dialogTitle, null, emptyList(), cards = listOf(StudioCard(t("Diese Seite", "This page"), s.title, map = false, fixed = true) { c, _, _ -> YearReel.picture(c, d, style, s) }) + base.cards.drop(1),
        overlay = null, caption = base.caption, series = { c, _ -> scenes.map { YearReel.picture(c, d, style, it) } })
}

/** Zeichnet fortlaufend in drei wechselnde Bilder: Das gerade gezeigte wird nie überschrieben. */
@Composable
private fun Moving(vararg key: Any?, /** null = nur ein Bild. */ seconds: Double?, loop: Boolean, modifier: Modifier, spoken: String, make: () -> (Double, Bitmap) -> Unit) {
    var img by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(*key, seconds) { withContext(Dispatchers.Default) {
        val draw = make(); val sheets = List(if (seconds == null) 1 else 3) { Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888) }; val views = sheets.map { it.asImageBitmap() }
        if (seconds == null) { draw(99.0, sheets[0]); img = views[0]; return@withContext }
        var i = 0; var from = System.nanoTime()
        while (true) { val a = System.nanoTime(); var s = (a - from) / 1e9; val over = s >= seconds; if (over && loop) { from = a; s = 0.0 }
            draw(s.coerceAtMost(seconds), sheets[i]); img = views[i]; i = (i + 1) % 3; if (over && !loop) break
            delay((33 - (System.nanoTime() - a) / 1_000_000).coerceAtLeast(4)) }
    } }
    Box(modifier.background(CardBg).semantics { contentDescription = spoken }) { img?.let { Image(it, null, Modifier.fillMaxSize()) } }
}

@Composable
private fun ScenePlayer(d: YearReel.Data, style: YearReel.Style, s: YearReel.Scene, on: Boolean, modifier: Modifier) { val ctx = LocalContext.current
    Moving(d, style, s.key, on, seconds = if (Motion.enabled && on) 6.0 else null, loop = false, modifier = modifier, spoken = s.spoken) { val r = YearReel.Reel(ctx, d, style, listOf(s)); { t, b -> r.part(0, t, b) } } }

/** Stil, Szenen und Fotos wählen, dann entsteht das Video. */
@Composable
internal fun ReelStudio(d: YearReel.Data, style: YearReel.Style, onStyle: (YearReel.Style) -> Unit, loading: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val prefs = remember { appPrefs(ctx) }
    var off by remember { mutableStateOf(prefs.getStringSet(OFF, null)?.toSet() ?: YearReel.QUIET) }; var photos by remember { mutableStateOf(emptyList<Bitmap>()) }
    val all = remember(d) { YearReel.scenes(d) }; val scenes = remember(d, off, photos) { YearReel.scenes(d, photos, off) }
    var film by remember { mutableStateOf<ShareFilm?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(YearReel.PHOTOS)) { uris -> if (uris.isNotEmpty()) scope.launch {
        val got = withContext(Dispatchers.IO) { uris.take(YearReel.PHOTOS).mapNotNull { ShareStudio.loadPhoto(ctx, it, 1920) } }; if (got.isNotEmpty()) photos = got
        if (got.size < minOf(uris.size, YearReel.PHOTOS)) android.widget.Toast.makeText(ctx, t("Nicht alle Fotos ließen sich lesen", "Some photos couldn't be read"), android.widget.Toast.LENGTH_LONG).show() } }
    suspend fun cover(): Boolean = withContext(Dispatchers.Default) { runCatching { Share.saveToGallery(ctx, YearReel.picture(ctx, d, style, all.first())) }.getOrDefault(false) }
    val length = remember(scenes) { Math.round(YearReel.length(scenes)).toInt() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Dein Reel", "Your reel"), Modifier.weight(1f)); Text(t("$length Sekunden", "$length seconds"), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(end = 16.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Solange das Video entsteht, ruht die Vorschau
            Moving(d, style, scenes, film == null, seconds = if (Motion.enabled && film == null) YearReel.length(scenes) else null, loop = true, spoken = t("Vorschau", "Preview"),
                modifier = Modifier.align(Alignment.CenterHorizontally).height(400.dp).aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(Corner.Card))) { val r = YearReel.Reel(ctx, d, style, scenes); { t, b -> if (t > 90) r.still(0, b) else r.frame(t, b) } }
            if (loading) Text(t("Deine Strecken werden noch geladen und kommen dann von selbst dazu.", "Your routes are still loading and will appear on their own."), color = TextSecondary, fontSize = TextSize.Footnote)
            Caps(t("Stil", "Style")); StyleRow(style, onStyle)
            Caps(t("Szenen", "Scenes"))
            @OptIn(ExperimentalLayoutApi::class) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                all.filter { it.key != "open" && it.key != "end" }.forEach { s -> StudioChip(s.title, s.key !in off) { off = if (s.key in off) off - s.key else off + s.key; prefs.edit().putStringSet(OFF, off).apply() } } }
            Caps(t("Eigene Fotos", "Your photos"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioChip(if (photos.isEmpty()) t("Fotos wählen (bis ${YearReel.PHOTOS})", "Pick photos (up to ${YearReel.PHOTOS})") else t("${photos.size} gewählt · ändern", "${photos.size} picked · change"), photos.isNotEmpty()) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (photos.isNotEmpty()) StudioChip(t("Entfernen", "Remove"), false) { photos = emptyList() }
            }
            Text(t("Ohne Ton: Musik fügst du in Instagram beim Posten hinzu.", "No sound: add music in Instagram when you post.") + (if (d.legs.isNotEmpty()) t(" Deine Strecken erscheinen ohne Karte und Ortsnamen, Anfang und Ende fehlen.", " Your routes appear without a map or place names, with the start and end cut.") else ""), color = TextSecondary, fontSize = TextSize.Footnote)
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Share.canSave) AppOutlinedButton({ scope.launch { android.widget.Toast.makeText(ctx, if (cover()) t("Titelbild in der Galerie gespeichert", "Cover saved to gallery") else t("Speichern fehlgeschlagen", "Saving failed"), android.widget.Toast.LENGTH_SHORT).show() } }, Modifier.weight(1f)) { Text(t("Titelbild", "Cover"), maxLines = 1) }
            AppButton({ film = YearReel.film(ctx, d, style, scenes) }, Modifier.weight(1.6f), colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) { Text(t("Reel erstellen", "Create reel"), fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
    film?.let { f -> val text = t("Mein Sportjahr ${d.year}", "My year in sport ${d.year}") + "\n\n" + t("#Ausdauersport #MeinJahr", "#Endurance #MyYear")
        FilmDialog(f, ShareFormat.STORY, text, onDismiss = { film = null }) { file, save ->
            // Das Titelbild kommt beim Speichern gleich mit
            if (save) scope.launch { cover(); saveFilm(ctx, file) } else runCatching { Share.shareVideo(ctx, file, text) } } }
}
