package health.athletedata.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Tune
import health.athletedata.app.FilmLength
import kotlinx.coroutines.sync.withPermit
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import health.athletedata.app.OverlayData
import health.athletedata.app.OverlayStyle
import health.athletedata.app.Placement
import health.athletedata.app.Share
import health.athletedata.app.ShareFilm
import health.athletedata.app.ShareFormat
import health.athletedata.app.ShareStudio
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Was im Teilen-Studio gerade gewählt ist. */
data class ShareSel(val title: String?, val stats: List<Pair<String, String>>, val badges: List<String>, val film: health.athletedata.app.FilmOpts = health.athletedata.app.FilmOpts())

/** Eine deckende Karte im Studio (z. B. „Diese Seite“, „Hell“). Mit [key] merkt sich das Studio die Wahl fürs nächste Mal. */
class StudioCard(val title: String, val sub: String = "", val key: String? = null, /** Karte als Film; null = nur als Bild. */ val film: ((Context, ShareSel, ShareFormat) -> ShareFilm)? = null,
    /** false: Diese Karte zeigt nie ein Straßennetz. */ val map: Boolean = true, /** true: Werte, Titel und Auszeichnung gelten hier nicht, die Karte bringt alles selbst mit. */ val fixed: Boolean = false,
    /** Frage, die vor dem Video einmal beantwortet sein muss. */ val gate: StudioGate? = null,
    val group: StudioGroup = StudioGroup.CARDS, /** Schilder, Höhenprofil und eigene Fotos an der Strecke sind möglich. */ val tour: Boolean = false,
    /** Wo die gewählten Fotos liegen, als Satz. */ val placed: ((ShareSel) -> String?)? = null,
    /** Kleines Bild für die Galerie, wenn das große erst aus dem Netz käme. */ val thumb: ((Context, ShareSel, ShareFormat) -> Bitmap)? = null,
    /** Mehrere Seiten zum Wischen, mit eigenem Foto als letzter; [render] zeigt dann die Übersicht. */
    val pages: ((Context, ShareSel, ShareFormat, Bitmap?) -> List<Bitmap>)? = null, /** Übersicht mit eigenem Foto. */ val sheet: ((Context, ShareSel, ShareFormat, Bitmap?) -> Bitmap)? = null,
    val render: (Context, ShareSel, ShareFormat) -> Bitmap)

/** Ein fertiger Vorschlag: Karte [key] und warum sie gerade passt; [film] = als Video. */
class StudioTip(val key: String, val title: String, val why: String, val film: Boolean = false)

/** Gruppen der Stil-Galerie. */
enum class StudioGroup { CARDS, ROUTE, PHOTO;
    val title get() = when (this) { CARDS -> t("Karten", "Cards"); ROUTE -> t("Strecke", "Route"); PHOTO -> t("Für dein Foto oder Video", "For your photo or video") }
}

/** Vor dem ersten Laden aus dem Netz: Frage mit Erklärung; [onYes] merkt sich die Zustimmung. */
class StudioGate(val title: String, val text: String, val onYes: () -> Unit)

/** Poster dunkel und auf hellem Papier; [draw] bekommt „Papier?“ und die Bildhöhe. */
fun posterCards(prefix: String = "", draw: (Context, ShareSel, Boolean, Int) -> Bitmap): List<StudioCard> = listOf(
    StudioCard(prefix + "Poster", t("Deine Daten als Bild, dunkel", "Your data as artwork, dark"), "poster") { c, sel, f -> draw(c, sel, false, f.h) },
    StudioCard(prefix + t("Papier", "Paper"), t("Deine Daten als Bild, wie auf Papier gedruckt", "Your data as artwork, like a paper print"), "paper") { c, sel, f -> draw(c, sel, true, f.h) },
)

/** Ein Motiv dunkel und auf Papier, das sich auch als Film abspielen lässt; [trace] gibt den Takt vor. */
fun filmCards(title: String, sub: String, key: String, trace: health.athletedata.app.RideStream.Data?, light: String = "$title ${t("hell", "light")}", map: Boolean = true, group: StudioGroup = StudioGroup.CARDS,
    draw: (Context, ShareSel, Boolean, Int, health.athletedata.app.Play?) -> Bitmap): List<StudioCard> = listOf(false, true).map { paper ->
    StudioCard(if (paper) light else title, sub, if (paper) "${key}_light" else key, map = map, group = group,
        film = { c, sel, f -> ShareFilm(health.athletedata.app.Play(trace, sel.film.length.f)) { p -> draw(c, sel, paper, f.h, p) } }) { c, sel, f -> draw(c, sel, paper, f.h, null) }
}

/** Dieselbe Karte hell und dunkel; [draw] bekommt „dunkel?“ und die Bildhöhe, damit sie jedes Format selbst füllt. */
fun reportCards(prefix: String = "", draw: (Context, ShareSel, Boolean, Int) -> Bitmap): List<StudioCard> = listOf(
    StudioCard(prefix + t("Hell", "Light"), t("Ausführlicher Bericht, hell", "Detailed report, light"), "light") { c, sel, f -> draw(c, sel, false, f.h) },
    StudioCard(prefix + t("Dunkel", "Dark"), t("Ausführlicher Bericht, dunkel", "Detailed report, dark"), "dark") { c, sel, f -> draw(c, sel, true, f.h) },
)

/** Inhalt für das Teilen-Studio (Einheit, Woche, Rennergebnis, Countdown). */
class ShareContent(
    /** Schlüssel, unter dem die gewählten Werte gemerkt werden (z. B. Sportart). */
    val key: String,
    val dialogTitle: String,
    /** Bearbeitbarer Titel; null = kein Titel. */
    val title: String?,
    /** Alle verfügbaren Werte (Name → Wert). */
    val stats: List<Pair<String, String>>,
    val badges: List<String> = emptyList(),
    /** Wie viele Werte die Karte zeigt (Overlays zeigen immer höchstens 3). */
    val cardStats: Int = 6,
    /** Deckende Karten zum Durchwischen. */
    val cards: List<StudioCard>,
    /** Durchsichtige Stile; null = keine. */
    val overlay: ((ShareSel) -> OverlayData)?,
    val caption: (ShareSel) -> String,
    /** Alle Seiten auf einmal (Karussell); null = kein „Als Serie teilen“. */
    val series: ((Context, ShareSel) -> List<Bitmap>)? = null,
    /** Verlauf der Einheit: Danach zählen die Werte über einem eigenen Video hoch. */
    val trace: health.athletedata.app.RideStream.Data? = null,
    /** Der Lieblingsstil lässt sich ohne Studio teilen (langer Druck auf „Teilen“). */ val quick: Boolean = false,
    /** Passende Vorschläge für genau diese Einheit, bester zuerst. */ val tips: List<StudioTip> = emptyList(),
) {
    /** Dieselben Karten mit Vorschlägen. */
    fun with(tips: List<StudioTip>) = ShareContent(key, dialogTitle, title, stats, badges, cardStats, cards, overlay, caption, series, trace, quick, tips)
}

/** Ein Platz zum Durchwischen im Studio: eine Karte oder ein durchsichtiger Stil. */
private data class Slot(val title: String, val sub: String, val card: StudioCard?, val style: OverlayStyle) {
    val group get() = card?.group ?: StudioGroup.PHOTO
}

private fun slots(content: ShareContent) = content.cards.map { Slot(it.title, it.sub, it, OverlayStyle.CARD) } +
    (if (content.overlay != null) OverlayStyle.entries.filter { it.transparent }.map { Slot(it.title, it.sub, null, it) } else emptyList())

/** Der zuletzt für diese Sportart geteilte Stil; -1, wenn es ihn hier nicht gibt. */
private fun favourite(slots: List<Slot>, taste: ShareStudio.Taste): Int = when (val want = taste.style) {
    null -> -1
    OverlayStyle.CARD -> taste.card?.let { k -> slots.indexOfFirst { it.card?.key == k } } ?: -1
    else -> slots.indexOfFirst { it.style == want }
}

private fun draw(c: Context, content: ShareContent, sl: Slot, sel: ShareSel, format: ShareFormat, dark: Boolean, small: Boolean = false): Bitmap =
    sl.card?.let { k -> (if (small) k.thumb ?: k.render else k.render)(c, sel.copy(stats = sel.stats.take(content.cardStats)), format) }
        ?: Share.overlay(c, health.athletedata.app.MyLook.dress(content.overlay!!(sel.copy(stats = sel.stats.take(3))).copy(badge = sel.badges.firstOrNull())), sl.style, dark)

/** Ist der Lieblingsstil für diesen Inhalt schon bekannt und hier möglich? */
fun canShareQuick(p: android.content.SharedPreferences, content: ShareContent) = favourite(slots(content), ShareStudio.taste(p, content.key)) >= 0

/** Fertiges Bild im Lieblingsstil mit den gemerkten Werten, dazu der Bildtext; null, wenn noch nie geteilt wurde. */
fun quickShare(ctx: Context, content: ShareContent): Pair<Bitmap, String>? {
    val p = appPrefs(ctx); val taste = ShareStudio.taste(p, content.key); val all = slots(content); val sl = all.getOrNull(favourite(all, taste)) ?: return null
    val picked = ShareStudio.pick(content.stats, ShareStudio.savedStats(p, content.key), content.cardStats).mapNotNull { l -> content.stats.firstOrNull { it.first == l } }
    val sel = ShareSel(content.title, picked, content.badges, health.athletedata.app.FilmOpts(marks = ShareStudio.marks(p), places = ShareStudio.places(p))); val f = taste.format ?: ShareFormat.STORY
    return ShareStudio.compose(draw(ctx, content, sl, sel, f, false), sl.style.transparent, f, null, Placement.default(sl.style, f)) to content.caption(sel.copy(stats = picked.take(3)))
}

/** Warum die in der Galerie gewählte Karte hier fehlt. */
private fun missingNote(key: String): String? = when (key) {
    "duel", "lap" -> t("Diese Strecke bist du noch kein zweites Mal gefahren oder gelaufen.", "You haven't ridden or run this route a second time yet.")
    "flight", "relief" -> t("Diese Einheit hat keine passende Strecke.", "This session has no suitable route.")
    "brick" -> t("Hier folgte keine zweite Sportart direkt danach.", "No second sport followed directly here.")
    else -> null
}

/** Die vier Bereiche unter der Vorschau. */
private enum class Tool(val icon: androidx.compose.ui.graphics.vector.ImageVector) { STYLE(Icons.Filled.GridView), FORMAT(Icons.Filled.AspectRatio), CONTENT(Icons.Filled.Tune), PHOTO(Icons.Filled.Image);
    val title get() = when (this) { STYLE -> t("Stil", "Style"); FORMAT -> "Format"; CONTENT -> t("Inhalt", "Content"); PHOTO -> t("Foto", "Photo") }
}

private fun scaled(b: Bitmap, w: Int): ImageBitmap = Bitmap.createScaledBitmap(b, w, (b.height.toLong() * w / b.width).toInt().coerceAtLeast(1), true).asImageBitmap()

/**
 * Teilen-Studio im Vollbild: Stil wischen, Format, eigenes Foto (Overlay verschieben und mit zwei Fingern vergrößern),
 * Werte und Titel wählen, Abzeichen, Bildtext zum Kopieren.
 * [extra] erscheint unter den Einstellungen (z. B. Strecke); [extraKey] löst eine neue Vorschau aus.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareStudioDialog(
    content: ShareContent,
    initialStyle: OverlayStyle? = null,
    extraKey: Any? = null,
    onDismiss: () -> Unit,
    notice: @Composable () -> Unit = {},
    /** Ist alles geladen, wonach sich die Vorschläge richten? */
    settled: Boolean = true,
    /** Schlüssel der Karte, die zuerst zu sehen ist; null = der Lieblingsstil. */
    initialCard: String? = null,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    FullWindow(onDismiss) { ShareStudio(content, initialStyle, extraKey, onDismiss, notice, extra, tips = true, settled = settled, initialCard = initialCard) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareStudio(
    content: ShareContent,
    initialStyle: OverlayStyle? = null,
    extraKey: Any? = null,
    onDismiss: () -> Unit = {},
    /** Direkt unter der Vorschau, z. B. eine einmalige Frage. */
    notice: @Composable () -> Unit = {},
    extra: @Composable ColumnScope.() -> Unit = {},
    /** Nur für Vorschaubilder: Foto vorgeben. */
    previewPhoto: Bitmap? = null,
    previewFormat: ShareFormat? = null,
    previewTool: Int = -1,
    /** Zuerst die Vorschläge zeigen, falls es welche gibt. */
    tips: Boolean = false,
    settled: Boolean = true,
    initialCard: String? = null,
) {
    val ctx = LocalContext.current
    val prefs = remember { appPrefs(ctx) }
    val scope = rememberCoroutineScope()
    val slots = remember(content) { slots(content) }
    val taste = remember(content.key) { ShareStudio.taste(prefs, content.key) }
    // Lieblingsstil zuerst; eine Karte ohne Schlüssel („Diese Seite“) bleibt immer vorn
    val start = (if (initialCard != null) slots.indexOfFirst { it.card?.key == initialCard } else if (initialStyle != null) favourite(slots, taste.copy(style = initialStyle)) else if (slots.first().card.let { it == null || it.key != null }) favourite(slots, taste) else 0).coerceAtLeast(0)
    val pager = rememberPagerState(start) { slots.size }
    val slot = slots[pager.currentPage.coerceIn(0, slots.lastIndex)]
    // Kommen Karten dazu (Verlauf oder zweite Einheit fertig geladen), bleibt die gewählte Karte stehen
    val names = slots.map { it.title }
    var shownName by remember { mutableStateOf(slot.title) }
    // Aus der Galerie gewünschte Karte: Sie kommt oft erst dazu, wenn Strecke oder zweite Einheit geladen sind
    var want by remember { mutableStateOf(initialCard?.takeIf { k -> slots.none { it.card?.key == k } }) }
    LaunchedEffect(names, settled) { want?.let { k -> val at = slots.indexOfFirst { it.card?.key == k }
        if (at >= 0) { want = null; shownName = names[at]; pager.scrollToPage(at) }
        else if (settled) { want = null; missingNote(k)?.let { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_LONG).show() } } } }
    LaunchedEffect(names) { names.indexOf(shownName).takeIf { it >= 0 && it != pager.currentPage }?.let { pager.scrollToPage(it) } }
    LaunchedEffect(pager.settledPage) { names.getOrNull(pager.settledPage)?.let { shownName = it } }
    val style = slot.style
    var format by remember { mutableStateOf(previewFormat ?: taste.format ?: ShareFormat.STORY) }
    var photo by remember { mutableStateOf(previewPhoto) }
    var clip by remember { mutableStateOf<health.athletedata.app.Clip?>(null) }
    var sound by remember { mutableStateOf(true) }
    var length by remember { mutableStateOf(taste.length ?: FilmLength.NORMAL) }
    var marks by remember { mutableStateOf(ShareStudio.marks(prefs)) }
    var towns by remember { mutableStateOf(ShareStudio.places(prefs)) }
    val tour = remember { mutableStateListOf<health.athletedata.app.WayPhoto>() }
    var tool by remember { mutableStateOf(Tool.entries.getOrNull(previewTool)) }
    val places = remember { mutableStateMapOf<OverlayStyle, Placement>() }
    var dark by remember { mutableStateOf(false) }
    // Eigene Eingaben bleiben, auch wenn die Karte neu entsteht (Verlauf geladen, Strecke oder Karte umgeschaltet)
    var title by remember(content.key, content.title) { mutableStateOf(content.title.orEmpty()) }
    val chosen = remember(content.key, content.stats) {
        mutableStateListOf<String>().apply { addAll(ShareStudio.pick(content.stats, ShareStudio.savedStats(prefs, content.key), content.cardStats)) }
    }
    val badgeOn = remember(content.key, content.badges) { mutableStateListOf<String>().apply { addAll(content.badges) } }
    val sel = ShareSel(content.title?.let { title.ifBlank { it } }, chosen.mapNotNull { l -> content.stats.firstOrNull { it.first == l } }, content.badges.filter { it in badgeOn },
        health.athletedata.app.FilmOpts(marks = marks, places = towns, photos = tour.toList()))
    var captionEdited by remember(content.key, content.title) { mutableStateOf<String?>(null) }
    val caption = captionEdited ?: content.caption(sel.copy(stats = sel.stats.take(3)))
    var copyCaption by remember { mutableStateOf(ShareStudio.copyCaption(prefs)) }
    var busy by remember { mutableStateOf(false) }
    var filming by remember { mutableStateOf<ShareFilm?>(null) }
    /** Karte, für die gerade ein Film entsteht oder gefragt wird. */
    var filmSlot by remember { mutableStateOf<Slot?>(null) }
    var gate by remember { mutableStateOf<StudioGate?>(null) }
    var picking by remember { mutableStateOf(tips && initialStyle == null && initialCard == null && content.tips.isNotEmpty()) }
    // Einmal gewählt, bleiben die Vorschläge stehen: Was später noch lädt, ändert nur die Bilder, nie die Anordnung
    var fixed by remember { mutableStateOf<List<StudioTip>?>(null) }
    var late by remember { mutableStateOf(false) }
    if (picking) LaunchedEffect(Unit) { kotlinx.coroutines.delay(TIPS_WAIT); late = true }
    LaunchedEffect(settled, late, content.tips) { if (fixed == null && (settled || late) && content.tips.isNotEmpty()) fixed = content.tips }
    var look by remember { mutableStateOf(health.athletedata.app.MyLook.tone to health.athletedata.app.MyLook.name) }

    fun place(s: OverlayStyle) = places[s] ?: Placement.default(s, format)
    fun base(c: Context, sl: Slot): Bitmap = sl.card?.sheet?.invoke(c, sel, format, photo) ?: draw(c, content, sl, sel, format, dark)
    fun render(c: Context, sl: Slot): Bitmap = ShareStudio.compose(base(c, sl), sl.style.transparent, format, if (sl.style.transparent) photo else null, place(sl.style))

    fun keep(sl: Slot) = ShareStudio.saveTaste(prefs, content.key, sl.style, sl.card?.key, format, length)
    fun note(text: String) = android.widget.Toast.makeText(ctx, text, android.widget.Toast.LENGTH_LONG).show()
    var opening by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { opening = true; scope.launch {
            val film = ctx.contentResolver.getType(it)?.startsWith("video/") == true
            val (pic, video) = withContext(Dispatchers.IO) { if (film) health.athletedata.app.Clip.open(ctx, it).let { c -> c?.still to c } else ShareStudio.loadPhoto(ctx, it) to null }
            opening = false
            if (pic == null) note(if (film) t("Dieses Video lässt sich nicht lesen", "This video can't be read") else t("Dieses Foto lässt sich nicht lesen", "This photo can't be read")) else {
                photo = pic; clip = video; places.clear()
                // Eine Karte hat ihren eigenen Hintergrund: gleich zu einem Stil wechseln, der auf dem Foto liegt
                if (!slot.style.transparent && slot.card?.pages == null) slots.indexOfFirst { s -> s.style.transparent }.takeIf { i -> i >= 0 }?.let { i -> pager.scrollToPage(i) }
            }
        } }
    }
    val tourPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        if (uris.isNotEmpty()) { opening = true; scope.launch {
            val got = withContext(Dispatchers.IO) { uris.take(6).mapNotNull { u -> ShareStudio.loadPhoto(ctx, u, 900)?.let { b -> health.athletedata.app.WayPhoto(b, runCatching { ctx.contentResolver.openInputStream(u)?.use(health.athletedata.app.FlightMarks::taken) }.getOrNull()) } } }
            opening = false; tour.clear(); tour.addAll(got)
            if (got.size < uris.size) note(t("Nicht alle Fotos ließen sich lesen", "Some photos couldn't be read"))
        } }
    }

    fun shareSeries() {
        val series = content.series ?: return
        if (busy) return
        busy = true
        scope.launch {
            val list = withContext(Dispatchers.Default) {
                runCatching { series(ctx, sel).map { ShareStudio.compose(it, false, format, null, place(OverlayStyle.CARD)) } }.getOrNull()
            }
            busy = false
            if (list.isNullOrEmpty()) { android.widget.Toast.makeText(ctx, t("Bilder konnten nicht erstellt werden", "Couldn't create the images"), android.widget.Toast.LENGTH_SHORT).show(); return@launch }
            if (copyCaption && caption.isNotBlank()) {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("atmeo", caption))
            }
            runCatching { Share.shareMany(ctx, list, if (copyCaption) caption else null) }
            onDismiss()
        }
    }

    fun finish(save: Boolean, sl: Slot = slot) {
        if (busy) return
        busy = true
        scope.launch {
            // Eine Reihe besteht aus mehreren Bildern, sonst ist es genau eines
            val all = withContext(Dispatchers.Default) { runCatching { sl.card?.pages?.invoke(ctx, sel, format, photo) ?: listOf(render(ctx, sl)) }.onFailure { android.util.Log.w("atmeo", "share", it) }.getOrNull() }
            busy = false
            if (all.isNullOrEmpty()) { android.widget.Toast.makeText(ctx, t("Bild konnte nicht erstellt werden", "Couldn't create the image"), android.widget.Toast.LENGTH_SHORT).show(); return@launch }
            keep(sl)
            if (copyCaption && caption.isNotBlank()) {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("atmeo", caption))
            }
            if (save) {
                val ok = withContext(Dispatchers.IO) { all.all { b -> runCatching { Share.saveToGallery(ctx, b) }.getOrDefault(false) } }
                android.widget.Toast.makeText(ctx, when {
                    !ok -> t("Speichern fehlgeschlagen", "Saving failed")
                    copyCaption -> t("Gespeichert (Bilder/atmeo) · Bildtext kopiert", "Saved (Pictures/atmeo) · caption copied")
                    else -> t("In der Galerie gespeichert (Bilder/atmeo)", "Saved to gallery (Pictures/atmeo)")
                }, android.widget.Toast.LENGTH_SHORT).show()
                if (ok) onDismiss()
            } else {
                if (copyCaption) android.widget.Toast.makeText(ctx, t("Bildtext kopiert – beim Posten einfügen", "Caption copied – paste it when posting"), android.widget.Toast.LENGTH_SHORT).show()
                runCatching { if (all.size == 1) Share.share(ctx, all[0], if (copyCaption) caption else null) else Share.shareMany(ctx, all, if (copyCaption) caption else null) }
                onDismiss()
            }
        }
    }

    fun copy() {
        if (copyCaption && caption.isNotBlank()) (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("atmeo", caption))
    }
    fun film(make: (Context, ShareSel, ShareFormat) -> ShareFilm) { filming = make(ctx.applicationContext, sel.copy(stats = sel.stats.take(content.cardStats), film = sel.film.copy(length = length)), format) }
    /** Werte über dem eigenen Foto oder Video, bewegt. */
    val moving: ((Context, ShareSel, ShareFormat) -> ShareFilm)? = if (style.transparent && content.overlay != null && photo != null) ({ c, x, f ->
        health.athletedata.app.OverlayFilm.of(c, health.athletedata.app.MyLook.dress(content.overlay.invoke(x.copy(stats = x.stats.take(3))).copy(badge = x.badges.firstOrNull())), style, dark, content.trace, f, place(style), photo, clip, length, sound) }) else null
    val make = slot.card?.film ?: moving
    fun ask(sl: Slot, m: (Context, ShareSel, ShareFormat) -> ShareFilm) { filmSlot = sl; gate = sl.card?.gate; if (gate == null) film(m) }
    gate?.let { q ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { gate = null }, containerColor = CardBg,
            title = { Text(q.title, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold) },
            text = { Text(q.text, color = TextSecondary, fontSize = TextSize.Body) },
            confirmButton = { TextButton(onClick = { gate = null; q.onYes(); (filmSlot ?: slot).card?.film?.let(::film) }) { Text(t("Laden", "Load"), color = RecGreen, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { gate = null }) { Text(t("Nicht jetzt", "Not now"), color = TextSecondary) } })
    }
    filming?.let { film ->
        FilmDialog(film, format, if (copyCaption) caption else null, onDismiss = { filming = null }) { file, save ->
            keep(filmSlot ?: slot)
            copy()
            if (save) scope.launch { saveFilm(ctx, file) }
            else { runCatching { Share.shareVideo(ctx, file, if (copyCaption) caption else null) }; health.athletedata.app.FilmJob.keepFile(); filming = null }
        }
    }

    androidx.activity.compose.BackHandler(tool != null) { tool = null }
    val screen = androidx.compose.ui.platform.LocalConfiguration.current
    val typing = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    // Handy quer: Vorschau links, Bedienung rechts
    val beside = screen.screenWidthDp > screen.screenHeightDp && screen.screenHeightDp < 520

    val head = @Composable {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) }
            Text(content.dialogTitle, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
        }
    }
    // Vorschau: Stile zum Durchwischen (mit Foto stattdessen Overlay verschieben)
    val preview: @Composable (Modifier) -> Unit = { m ->
        HorizontalPager(pager, m.fillMaxWidth(), contentPadding = PaddingValues(horizontal = if (beside) 28.dp else 48.dp),
            pageSpacing = 14.dp, userScrollEnabled = photo == null || !style.transparent) { i ->
            val sl = slots[i]; val s = sl.style
            Box(Modifier.fillMaxSize().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                StudioPreview(s, format, if (s.transparent) photo else null, place(s), listOf(sel, dark, format, extraKey, captionEdited == null, i, look, if (s.transparent || sl.card?.sheet != null) photo else null),
                    { c -> base(c, sl) }, { c -> render(c, sl) }) { places[s] = it }
            }
        }
    }
    val hint = when {
        opening -> t("Wird geladen …", "Loading…")
        photo != null && style.transparent -> t("Mit einem Finger verschieben, mit zwei Fingern vergrößern", "Drag with one finger, pinch to resize")
        style.transparent -> slot.sub + t(" · durchsichtig", " · transparent")
        else -> slot.sub
    }
    val label = @Composable {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(slot.title, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, maxLines = 1)
            if (hint.isNotBlank()) Text(hint, color = TextSecondary, fontSize = TextSize.Caption, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            if (!style.transparent && slot.card?.map != false && tool == null) notice()
        }
    }
    val bars = @Composable {
        if (!typing) Row(Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Tool.entries.filter { it != Tool.PHOTO || content.overlay != null || slots.any { s -> s.card?.tour == true } }.filter { it != Tool.STYLE || slots.size > 1 }.forEach { x ->
                val on = x == tool
                Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(if (on) CardBg2 else androidx.compose.ui.graphics.Color.Transparent)
                    .selectable(on, role = androidx.compose.ui.semantics.Role.Tab) { tool = if (on) null else x }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(x.icon, null, tint = if (on) RecGreen else TextSecondary, modifier = Modifier.size(22.dp))
                    Text(x.title, color = if (on) TextPrimary else TextSecondary, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 16.dp).padding(top = if (typing) 8.dp else 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(if (beside) 8.dp else 12.dp)) {
            if (Share.canSave) AppOutlinedButton(onClick = { finish(true) }, enabled = !busy, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(t("Speichern", "Save"), color = TextPrimary, maxLines = 1)
            }
            if (content.series != null) AppOutlinedButton(onClick = { shareSeries() }, enabled = !busy, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(t("Als Serie", "As series"), color = TextPrimary, maxLines = 1)
            }
            make?.let { m -> AppOutlinedButton(onClick = { ask(slot, m) }, enabled = !busy, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp)) {
                Icon(Icons.Filled.PlayArrow, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Video", color = TextPrimary, maxLines = 1)
            } }
            AppButton(onClick = { finish(false) }, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) {
                Text(if (busy) "…" else t("Teilen", "Share"), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
    val panel: @Composable (Modifier) -> Unit = { m -> tool?.let { x ->
        Column(m.fillMaxWidth().clip(RoundedCornerShape(topStart = Corner.Card, topEnd = Corner.Card)).background(CardBg)) {
            if (x == Tool.STYLE) StudioGallery(slots, pager.currentPage, format, photo != null, listOf(sel, dark, format, extraKey, photo, look), content.quick,
                { c, sl -> if (sl.card?.sheet != null) base(c, sl) else if (sl.style.transparent) ShareStudio.compose(draw(c, content, sl, sel, format, dark, true), true, format, photo, Placement.default(sl.style, format)) else draw(c, content, sl, sel, format, dark, true) }) { i -> scope.launch { pager.scrollToPage(i) } }
            else Column(Modifier.verticalScroll(androidx.compose.runtime.key(x) { rememberScrollState() }).padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (x) {
                    Tool.FORMAT -> {
                        StudioCaps(t("Bildformat", "Image format"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ShareFormat.entries.forEach { f -> StudioChip(f.title, format == f) { format = f; places.clear() } } }
                    }
                    Tool.PHOTO -> {
                        if (content.overlay != null) {
                            StudioCaps(t("Hintergrund", "Background"))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioChip(if (photo == null) t("Foto oder Video wählen", "Pick photo or video") else t("Anderes wählen", "Pick another"), false) {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                }
                                if (photo != null) StudioChip(t("Entfernen", "Remove"), false) { photo = null; clip = null; places.clear() }
                                if (photo != null && style.transparent) StudioChip(t("Zurücksetzen", "Reset"), false) { places.remove(style) }
                            }
                            Text(if (slot.card?.pages != null) t("Das Foto wird die letzte Seite der Reihe. Alles bleibt auf deinem Handy.", "The photo becomes the last page of the series. Everything stays on your phone.") else if (clip != null) t("Mit „Video“ zählen die Werte über deinem Video hoch. Speichern und Teilen nehmen ein Standbild.", "“Video” counts the values up over your clip. Save and Share use a still image.")
                                else t("Deine Werte liegen dann darüber, als Overlay, Leiste oder Sticker. Alles bleibt auf deinem Handy.", "Your values then sit on top as overlay, bar or sticker. Everything stays on your phone."), color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp)
                            if (clip?.sound == true) StudioSwitch(t("Ton behalten", "Keep sound"), t("Der Originalton deines Videos", "The original sound of your clip"), sound) { sound = it }
                            if (style.transparent && style != OverlayStyle.STICKER) StudioSwitch(t("Dunkle Schrift", "Dark text"), t("Für helle Fotos, z. B. Schnee oder Strand", "For bright photos, e.g. snow or beach"), dark) { dark = it }
                        }
                        if (slot.card?.tour == true) {
                            StudioCaps(t("Fotos auf der Strecke", "Photos along the route"))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioChip(if (tour.isEmpty()) t("Fotos wählen (bis 6)", "Pick photos (up to 6)") else t("${tour.size} gewählt · ändern", "${tour.size} picked · change"), false) { tourPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                if (tour.isNotEmpty()) StudioChip(t("Entfernen", "Remove"), false) { tour.clear() }
                            }
                            Text(slot.card.placed?.invoke(sel) ?: t("Sie erscheinen im Überflug dort, wo du sie aufgenommen hast. atmeo erkennt das an der Uhrzeit des Fotos.", "They appear in the flyover where you took them. atmeo works that out from the time of the photo."), color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp)
                        }
                    }
                    else -> {
                        val fixed = slot.card?.fixed == true
                        if (make != null) {
                            // Ein eigenes Video wird gekürzt, alles andere läuft schneller oder langsamer
                            val cut = slot.card?.film == null && clip != null
                            StudioCaps(if (cut) t("Länge des Videos", "Video length") else t("Tempo des Videos", "Video speed"))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilmLength.entries.forEach { l -> StudioChip(if (cut) l.title else l.tempo, length == l) { length = l } } }
                            // Nur die Laufzeit ausrechnen; geladen und gezeichnet wird dabei nichts
                            val secs by androidx.compose.runtime.produceState<Int?>(null, slot.title, length, format, extraKey, clip) { value = withContext(Dispatchers.Default) { runCatching {
                                Math.round(if (slot.card?.film == null) health.athletedata.app.OverlayFilm.seconds(clip, length) else make(ctx.applicationContext, sel.copy(film = sel.film.copy(length = length)), format).seconds).toInt() }.getOrNull() } }
                            Text((secs?.let { t("Etwa $it Sekunden. ", "About $it seconds. ") } ?: "") + if (cut) t("Kurz passt gut für WhatsApp, lang für Reels und YouTube.", "Short works well for WhatsApp, long for reels and YouTube.") else t("Schnell läuft mit 1,25-fachem Tempo, langsam mit 0,75-fachem.", "Fast plays at 1.25×, slow at 0.75×."), color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp)
                        }
                        if (slot.card?.tour == true) StudioSwitch(t("Höhepunkte und Höhenprofil", "Highlights and elevation profile"), t("Schilder an der Strecke, z. B. höchster Punkt", "Signs along the route, e.g. highest point"), marks) { marks = it; ShareStudio.setMarks(prefs, it) }
                        if (slot.card?.tour == true) StudioSwitch(t("Ortsnamen", "Place names"), t("Städte und größere Orte in der Nähe der Strecke", "Towns and larger places near the route"), towns) { towns = it; ShareStudio.setPlaces(prefs, it) }
                        if (content.stats.size > 1 && !fixed) {
                            StudioCaps(t("Werte", "Values"))
                            Text(t("Antippen zum Auswählen, die Reihenfolge zählt. Overlays zeigen die ersten 3.", "Tap to choose, order matters. Overlays show the first 3."),
                                color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                content.stats.forEach { (l, v) ->
                                    val idx = chosen.indexOf(l)
                                    StudioChip((if (idx >= 0) "${idx + 1} · " else "") + "$l $v", idx >= 0) {
                                        if (idx >= 0) { if (chosen.size > 1) chosen.remove(l) } else if (chosen.size < content.cardStats) chosen.add(l)
                                        ShareStudio.saveStats(prefs, content.key, chosen.toList())
                                    }
                                }
                            }
                        }
                        if (content.title != null && !fixed) {
                            StudioCaps(t("Titel", "Title"))
                            OutlinedTextField(title, { title = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
                        }
                        if (content.badges.isNotEmpty() && !fixed) {
                            StudioCaps(t("Auszeichnung", "Badge"))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                content.badges.forEach { b -> StudioChip("★ $b", b in badgeOn) { if (b in badgeOn) badgeOn.remove(b) else badgeOn.add(b) } }
                            }
                        }
                        extra()
                        LookOptions(prefs) { look = health.athletedata.app.MyLook.tone to health.athletedata.app.MyLook.name }

                        StudioCaps(t("Bildtext", "Caption"))
                        OutlinedTextField(caption, { captionEdited = it }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = TextSize.Body, color = TextPrimary),
                            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
                        StudioSwitch(t("Beim Teilen und Speichern kopieren", "Copy when sharing or saving"), null, copyCaption) { copyCaption = it; ShareStudio.setCopyCaption(prefs, it) }
                        if (captionEdited != null) TextButton(onClick = { captionEdited = null }, contentPadding = PaddingValues(0.dp)) {
                            Text(t("Vorschlag wiederherstellen", "Restore suggestion"), color = TextSecondary, fontSize = TextSize.Footnote)
                        }
                    }
                }
            }
        }
    } }

    if (picking) {
        SharePicks(content.dialogTitle, fixed?.mapNotNull { x -> slots.firstOrNull { it.card?.key == x.key }?.let { x to it } }, format, busy, listOf(sel, format, extraKey, look),
            { c, sl -> if (sl.card?.sheet != null) base(c, sl) else draw(c, content, sl, sel, format, false, true) }, onDismiss, notice = notice, onMore = { picking = false }) { x, sl ->
            val m = sl.card?.film?.takeIf { x.film }; if (m != null) ask(sl, m) else finish(false, sl)
        }
        return
    }

    // Abstand zu Statusleiste, Gestenleiste und Kamera-Aussparung: Das Fenster reicht bis unter sie. Mit Tastatur rutscht die Leiste darüber.
    if (beside) Row(Modifier.fillMaxSize().background(Bg).safeDrawingPadding()) {
        if (!typing) preview(Modifier.weight(0.8f).fillMaxHeight())
        Column(Modifier.weight(1f)) {
            if (!typing) head()
            if (tool == null) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) { label() } else panel(Modifier.weight(1f))
            bars()
        }
    } else Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().readable()) {
        head()
        // Beim Tippen gehört der Platz dem Textfeld
        if (!typing || tool == null) preview(Modifier.weight(1f))
        if (tool == null || tool == Tool.STYLE && !typing) label()
        panel(if (typing) Modifier.weight(1f) else Modifier.heightIn(max = (screen.screenHeightDp * if (tool == Tool.STYLE) 0.40f else 0.44f).dp))
        bars()
    }
}

/** So lange (ms) wartet die Auswahl höchstens auf Strecke, Verlauf und das letzte Mal. */
private const val TIPS_WAIT = 4_000L

/** Drei fertige Vorschläge: Antippen teilt sofort, das Studio liegt dahinter. */
@Composable
private fun SharePicks(title: String, /** null = wird noch ausgewählt: leere Felder am selben Platz. */ tips: List<Pair<StudioTip, Slot>>?, format: ShareFormat, busy: Boolean, key: Any, draw: (Context, Slot) -> Bitmap, onDismiss: () -> Unit, notice: @Composable () -> Unit, onMore: () -> Unit, onPick: (StudioTip, Slot) -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf<String?>(null) }
    val done = remember { mutableStateMapOf<String, ImageBitmap>() }
    val ids = tips?.map { it.second.title }.orEmpty()
    LaunchedEffect(key, ids) { tips?.forEach { (_, sl) -> withContext(Dispatchers.Default) { runCatching { scaled(draw(ctx, sl), 540) }.getOrNull() }?.let { done[sl.title] = it } } }
    val tile: @Composable (Pair<StudioTip, Slot>?, Modifier, Boolean) -> Unit = { p, m, big -> val x = p?.first; val sl = p?.second
        Column(m.clip(RoundedCornerShape(Corner.Tile)).clickable(enabled = !busy && p != null, onClickLabel = if (x?.film == true) t("Video erstellen", "Create video") else t("Teilen", "Share")) { if (x != null && sl != null) { chosen = x.key; onPick(x, sl) } }) {
            Box(Modifier.weight(1f, fill = false).aspectRatio(format.ratio).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2), contentAlignment = Alignment.Center) {
                sl?.let { done[it.title] }?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: LoadingBar(Modifier.fillMaxWidth(0.4f))
                if (busy && x != null && chosen == x.key) androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp), color = RecGreen, strokeWidth = 3.dp)
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (x?.film == true) Icon(Icons.Filled.PlayArrow, "Video", tint = RecGreen, modifier = Modifier.size(20.dp).padding(end = 2.dp))
                Text(x?.title.orEmpty(), color = TextPrimary, fontSize = if (big) TextSize.Headline else TextSize.Body, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Text(x?.why.orEmpty(), color = TextSecondary, fontSize = if (big) TextSize.Footnote else TextSize.Label, lineHeight = 16.sp, minLines = 2, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
    val screen = androidx.compose.ui.platform.LocalConfiguration.current; val wide = screen.screenWidthDp > screen.screenHeightDp
    val places = tips ?: listOf(null, null, null)
    Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().readable()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) }
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(t("Passt zu dieser Einheit. Antippen und teilen.", "Made for this session. Tap to share."), color = TextSecondary, fontSize = TextSize.Footnote)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            if (wide || places.size < 3) Row(Modifier.fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { places.forEach { tile(it, Modifier.weight(1f, fill = false).width(androidx.compose.foundation.layout.IntrinsicSize.Min), true) } }
            else Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                tile(places[0], Modifier.weight(1.5f), true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { places.drop(1).forEach { tile(it, Modifier, false) } }
            }
        }
        if (tips != null) Box(Modifier.padding(horizontal = 16.dp)) { notice() }
        AppOutlinedButton(onClick = onMore, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Icon(Icons.Filled.Tune, null, tint = TextPrimary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(t("Alle Stile, Foto und Anpassen", "All styles, photo and editing"), color = TextPrimary, maxLines = 1) }
    }
}

/** „Dein Look“: eigene Farbe und Name oder Verein, gilt für alle Karten. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LookOptions(prefs: android.content.SharedPreferences, onChange: () -> Unit) {
    val look = health.athletedata.app.MyLook
    var tone by remember { mutableStateOf(look.tone) }; var name by remember { mutableStateOf(look.name) }
    StudioCaps(t("Dein Look", "Your look"))
    Text(t("Gilt für alle Karten. Farben für Sportarten und Zonen bleiben erkennbar.", "Applies to all cards. Sport and zone colours stay recognisable."), color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp)
    FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        (listOf<health.athletedata.app.MyLook.Tone?>(null) + health.athletedata.app.MyLook.Tone.entries).forEach { x -> val on = x == tone; val label = x?.title ?: t("Farbe der Sportart", "Sport colour")
            Box(Modifier.size(44.dp).clip(CircleShape).selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { tone = x; look.setTone(prefs, x); onChange() }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                if (on) Box(Modifier.size(36.dp).border(2.dp, TextPrimary, CircleShape))
                if (x != null) Box(Modifier.size(26.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(x.dark)))
                else Box(Modifier.size(26.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF56BD93), androidx.compose.ui.graphics.Color(0xFF5BA8CF), androidx.compose.ui.graphics.Color(0xFFE58A5A)))))
            } }
    }
    OutlinedTextField(name, { name = it.take(health.athletedata.app.MyLook.MAX); look.setName(prefs, name); onChange() }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        label = { Text(t("Name oder Verein", "Name or club")) }, colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
}

/** Alle Stile auf einen Blick, mit den eigenen Werten gezeichnet. */
@Composable
private fun StudioGallery(slots: List<Slot>, current: Int, format: ShareFormat, photo: Boolean, key: Any, quick: Boolean, draw: (Context, Slot) -> Bitmap, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val done = remember(key) { mutableStateMapOf<String, ImageBitmap>() }
    // Nur zwei auf einmal zeichnen, damit das Handy flüssig bleibt
    val gate = remember { kotlinx.coroutines.sync.Semaphore(2) }
    LazyVerticalGrid(GridCells.Adaptive(92.dp), Modifier.testTag("stile"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StudioGroup.entries.let { if (photo) it.sortedByDescending { g -> g == StudioGroup.PHOTO } else it }.forEach { g ->
            val list = slots.withIndex().filter { it.value.group == g }; if (list.isEmpty()) return@forEach
            item(key = g.name, span = { GridItemSpan(maxLineSpan) }) { StudioCaps(g.title) }
            items(list, key = { it.value.title }) { (i, sl) ->
                val on = i == current; val id = sl.title
                LaunchedEffect(key, id) { if (id !in done) gate.withPermit { withContext(Dispatchers.Default) { runCatching { scaled(draw(ctx, sl), 240) }.getOrNull() }?.let { done[id] = it } } }
                Column(Modifier.selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(format.ratio).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).then(if (sl.style.transparent && !photo) Modifier.checker() else Modifier)
                        .then(if (on) Modifier.border(2.5.dp, RecGreen, RoundedCornerShape(Corner.Tile)) else Modifier), contentAlignment = Alignment.Center) {
                        done[id]?.let { Image(it, null, Modifier.fillMaxSize().then(if (on) Modifier.padding(2.5.dp).clip(RoundedCornerShape(Corner.Tile)) else Modifier), contentScale = ContentScale.Fit) }
                            ?: LoadingBar(Modifier.fillMaxWidth(0.4f))
                        if (sl.card?.film != null) Icon(Icons.Filled.PlayArrow, t("Auch als Video", "Also as a video"), tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(0x99000000)).padding(2.dp))
                    }
                    Text(sl.title, color = if (on) TextPrimary else TextSecondary, fontSize = TextSize.Label, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        if (quick) item(key = "tipp", span = { GridItemSpan(maxLineSpan) }) {
            Text(t("Tipp: In der Einheit lange auf Teilen drücken, dann geht es sofort mit deinem letzten Stil.", "Tip: long-press Share in the session to share right away in your last style."), color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp) }
    }
}

@Composable
private fun StudioSwitch(label: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(label, color = TextPrimary, fontSize = TextSize.Body)
        sub?.let { Text(it, color = TextSecondary, fontSize = TextSize.Label, lineHeight = 16.sp) }
    }
    androidx.compose.material3.Switch(on, onChange, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = RecGreen))
}

@Composable
private fun StudioCaps(s: String) = Caps(s, Modifier.padding(top = 10.dp))

@Composable
internal fun StudioChip(label: String, on: Boolean, onClick: () -> Unit) = FilterChip(
    selected = on, onClick = onClick, label = { Text(label, maxLines = 1) },
    colors = FilterChipDefaults.filterChipColors(containerColor = CardBg2, labelColor = TextPrimary, selectedContainerColor = TextPrimary, selectedLabelColor = OnText),
    border = null,
)

/**
 * Vorschau einer Seite. Durchsichtige Stile mit eigener Lage (Foto oder anderes Format) werden in Ebenen gezeigt –
 * Foto unten, Overlay darüber –, damit Verschieben und Zoomen flüssig bleiben.
 */
@Composable
private fun StudioPreview(
    style: OverlayStyle, format: ShareFormat, photo: Bitmap?, place: Placement, key: Any,
    base: (Context) -> Bitmap, full: (Context) -> Bitmap, onPlace: (Placement) -> Unit,
) {
    val ctx = LocalContext.current
    val layered = style.transparent && (photo != null || format != ShareFormat.STORY)
    var img by remember { mutableStateOf<ImageBitmap?>(null) }
    var aspect by remember { mutableStateOf(1f) }
    LaunchedEffect(key, style, layered) {
        img = null
        img = withContext(Dispatchers.Default) {
            runCatching {
                if (layered) {
                    val b = base(ctx); val r = ShareStudio.opaqueBounds(b)
                    val cut = Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height())
                    aspect = r.width().toFloat() / r.height()
                    scaled(cut, 800.coerceAtMost(cut.width))
                } else scaled(full(ctx), 720)
            }.getOrNull()
        }
    }
    val photoImg = remember(photo) { photo?.let { scaled(it, 900.coerceAtMost(it.width)) } }
    val current = rememberUpdatedPlace(place)
    BoxWithConstraints(Modifier.aspectRatio(format.ratio).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)
        .then(if (style.transparent && photo == null) Modifier.checker() else Modifier)
        .then(if (layered && photo != null) Modifier.pointerInput(format) {
            detectTransformGestures { _, pan, zoom, _ ->
                val p = current.value
                onPlace(Placement((p.cx + pan.x / size.width).coerceIn(0f, 1f), (p.cy + pan.y / size.height).coerceIn(0f, 1f), (p.width * zoom).coerceIn(0.2f, 1.4f)))
            }
        } else Modifier)) {
        val w = maxWidth; val h = maxHeight
        if (layered) {
            photoImg?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            img?.let {
                val fp = ShareStudio.fit(place, aspect, format)
                val ow = w * fp.width; val oh = ow / aspect
                Image(it, t("Vorschau", "Preview"), Modifier.offset(w * fp.cx - ow / 2, h * fp.cy - oh / 2).size(ow, oh))
            } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingBar(Modifier.fillMaxWidth(0.4f)) }
        } else {
            img?.let { Image(it, t("Vorschau", "Preview"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingBar(Modifier.fillMaxWidth(0.4f)) }
        }
    }
}

@Composable
private fun rememberUpdatedPlace(p: Placement) = androidx.compose.runtime.rememberUpdatedState(p)
