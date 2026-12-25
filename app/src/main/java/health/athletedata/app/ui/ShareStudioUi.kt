package health.athletedata.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
data class ShareSel(val title: String?, val stats: List<Pair<String, String>>, val badges: List<String>)

/** Eine deckende Karte im Studio (z. B. „Diese Seite“, „Hell“). Mit [key] merkt sich das Studio die Wahl fürs nächste Mal. */
class StudioCard(val title: String, val sub: String = "", val key: String? = null, /** Karte als Film; null = nur als Bild. */ val film: ((Context, ShareSel, ShareFormat) -> ShareFilm)? = null,
    /** false: Diese Karte zeigt nie ein Straßennetz. */ val map: Boolean = true, /** true: Werte, Titel und Auszeichnung gelten hier nicht, die Karte bringt alles selbst mit. */ val fixed: Boolean = false,
    /** Frage, die vor dem Video einmal beantwortet sein muss. */ val gate: StudioGate? = null,
    val render: (Context, ShareSel, ShareFormat) -> Bitmap)

/** Vor dem ersten Laden aus dem Netz: Frage mit Erklärung; [onYes] merkt sich die Zustimmung. */
class StudioGate(val title: String, val text: String, val onYes: () -> Unit)

/** Poster dunkel und auf hellem Papier; [draw] bekommt „Papier?“ und die Bildhöhe. */
fun posterCards(prefix: String = "", draw: (Context, ShareSel, Boolean, Int) -> Bitmap): List<StudioCard> = listOf(
    StudioCard(prefix + "Poster", t("Deine Daten als Bild, dunkel", "Your data as artwork, dark"), "poster") { c, sel, f -> draw(c, sel, false, f.h) },
    StudioCard(prefix + t("Papier", "Paper"), t("Deine Daten als Bild, wie auf Papier gedruckt", "Your data as artwork, like a paper print"), "paper") { c, sel, f -> draw(c, sel, true, f.h) },
)

/** Ein Motiv dunkel und auf Papier, das sich auch als Film abspielen lässt; [trace] gibt den Takt vor. */
fun filmCards(title: String, sub: String, key: String, trace: health.athletedata.app.RideStream.Data?, light: String = "$title ${t("hell", "light")}", map: Boolean = true,
    draw: (Context, ShareSel, Boolean, Int, health.athletedata.app.Play?) -> Bitmap): List<StudioCard> = listOf(false, true).map { paper ->
    StudioCard(if (paper) light else title, sub, if (paper) "${key}_light" else key, map = map,
        film = { c, sel, f -> ShareFilm(health.athletedata.app.Play(trace)) { p -> draw(c, sel, paper, f.h, p) } }) { c, sel, f -> draw(c, sel, paper, f.h, null) }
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
)

/** Ein Platz zum Durchwischen im Studio: eine Karte oder ein durchsichtiger Stil. */
private data class Slot(val title: String, val sub: String, val card: StudioCard?, val style: OverlayStyle)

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
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    FullWindow(onDismiss) { ShareStudio(content, initialStyle, extraKey, onDismiss, notice, extra) }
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
    previewFormat: ShareFormat = ShareFormat.STORY,
) {
    val ctx = LocalContext.current
    val prefs = remember { appPrefs(ctx) }
    val scope = rememberCoroutineScope()
    val slots = remember(content) {
        content.cards.map { Slot(it.title, it.sub, it, OverlayStyle.CARD) } +
            (if (content.overlay != null) OverlayStyle.entries.filter { it.transparent }.map { Slot(it.title, it.sub, null, it) } else emptyList())
    }
    // Zuletzt geteilter Stil zuerst; eine Karte ohne Schlüssel („Diese Seite“) bleibt immer vorn
    val start = when (val want = initialStyle ?: if (slots.first().card.let { it == null || it.key != null }) ShareStudio.lastStyle(prefs) else null) {
        null -> 0
        OverlayStyle.CARD -> ShareStudio.lastCard(prefs)?.let { k -> slots.indexOfFirst { it.card?.key == k } } ?: 0
        else -> slots.indexOfFirst { it.style == want }
    }.coerceAtLeast(0)
    val pager = rememberPagerState(start) { slots.size }
    val slot = slots[pager.currentPage.coerceIn(0, slots.lastIndex)]
    // Kommen Karten dazu (Verlauf oder zweite Einheit fertig geladen), bleibt die gewählte Karte stehen
    val names = slots.map { it.title }
    var shownName by remember { mutableStateOf(slot.title) }
    LaunchedEffect(names) { names.indexOf(shownName).takeIf { it >= 0 && it != pager.currentPage }?.let { pager.scrollToPage(it) } }
    LaunchedEffect(pager.settledPage) { names.getOrNull(pager.settledPage)?.let { shownName = it } }
    val style = slot.style
    var format by remember { mutableStateOf(previewFormat) }
    var photo by remember { mutableStateOf(previewPhoto) }
    val places = remember { mutableStateMapOf<OverlayStyle, Placement>() }
    var dark by remember { mutableStateOf(false) }
    // Eigene Eingaben bleiben, auch wenn die Karte neu entsteht (Verlauf geladen, Strecke oder Karte umgeschaltet)
    var title by remember(content.key, content.title) { mutableStateOf(content.title.orEmpty()) }
    val chosen = remember(content.key, content.stats) {
        mutableStateListOf<String>().apply { addAll(ShareStudio.pick(content.stats, ShareStudio.savedStats(prefs, content.key), content.cardStats)) }
    }
    val badgeOn = remember(content.key, content.badges) { mutableStateListOf<String>().apply { addAll(content.badges) } }
    val sel = ShareSel(content.title?.let { title.ifBlank { it } }, chosen.mapNotNull { l -> content.stats.firstOrNull { it.first == l } }, content.badges.filter { it in badgeOn })
    var captionEdited by remember(content.key, content.title) { mutableStateOf<String?>(null) }
    val caption = captionEdited ?: content.caption(sel.copy(stats = sel.stats.take(3)))
    var copyCaption by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var filming by remember { mutableStateOf<ShareFilm?>(null) }
    var gate by remember { mutableStateOf<StudioGate?>(null) }

    fun place(s: OverlayStyle) = places[s] ?: Placement.default(s, format)
    fun base(c: Context, sl: Slot): Bitmap =
        sl.card?.render?.invoke(c, sel.copy(stats = sel.stats.take(content.cardStats)), format)
            ?: Share.overlay(c, content.overlay!!(sel.copy(stats = sel.stats.take(3))).copy(badge = sel.badges.firstOrNull()), sl.style, dark)
    fun render(c: Context, sl: Slot): Bitmap = ShareStudio.compose(base(c, sl), sl.style.transparent, format, if (sl.style.transparent) photo else null, place(sl.style))

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { scope.launch { photo = withContext(Dispatchers.IO) { ShareStudio.loadPhoto(ctx, it) } ?: photo } }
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

    fun finish(save: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            val bmp = withContext(Dispatchers.Default) { runCatching { render(ctx, slot) }.getOrNull() }
            busy = false
            if (bmp == null) { android.widget.Toast.makeText(ctx, t("Bild konnte nicht erstellt werden", "Couldn't create the image"), android.widget.Toast.LENGTH_SHORT).show(); return@launch }
            ShareStudio.saveLastStyle(prefs, style)
            slot.card?.key?.let { ShareStudio.saveLastCard(prefs, it) }
            if (copyCaption && caption.isNotBlank()) {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("atmeo", caption))
            }
            if (save) {
                val ok = withContext(Dispatchers.IO) { runCatching { Share.saveToGallery(ctx, bmp) }.getOrDefault(false) }
                android.widget.Toast.makeText(ctx, when {
                    !ok -> t("Speichern fehlgeschlagen", "Saving failed")
                    copyCaption -> t("Gespeichert (Bilder/atmeo) · Bildtext kopiert", "Saved (Pictures/atmeo) · caption copied")
                    else -> t("In der Galerie gespeichert (Bilder/atmeo)", "Saved to gallery (Pictures/atmeo)")
                }, android.widget.Toast.LENGTH_SHORT).show()
                if (ok) onDismiss()
            } else {
                if (copyCaption) android.widget.Toast.makeText(ctx, t("Bildtext kopiert – beim Posten einfügen", "Caption copied – paste it when posting"), android.widget.Toast.LENGTH_SHORT).show()
                runCatching { Share.share(ctx, bmp, if (copyCaption) caption else null) }
                onDismiss()
            }
        }
    }

    fun copy() {
        if (copyCaption && caption.isNotBlank()) (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("atmeo", caption))
    }
    fun film(make: (Context, ShareSel, ShareFormat) -> ShareFilm) { filming = make(ctx, sel.copy(stats = sel.stats.take(content.cardStats)), format) }
    gate?.let { q ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { gate = null }, containerColor = CardBg,
            title = { Text(q.title, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold) },
            text = { Text(q.text, color = TextSecondary, fontSize = TextSize.Body) },
            confirmButton = { TextButton(onClick = { gate = null; q.onYes(); slot.card?.film?.let(::film) }) { Text(t("Laden", "Load"), color = RecGreen, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { gate = null }) { Text(t("Nicht jetzt", "Not now"), color = TextSecondary) } })
    }
    filming?.let { film ->
        FilmDialog(film, format, onDismiss = { filming = null }) { file, save ->
            slot.card?.key?.let { ShareStudio.saveLastStyle(prefs, style); ShareStudio.saveLastCard(prefs, it) }
            copy()
            if (save) scope.launch {
                val ok = withContext(Dispatchers.IO) { runCatching { Share.saveVideo(ctx, file) }.getOrDefault(false) }
                android.widget.Toast.makeText(ctx, if (ok) t("In der Galerie gespeichert (Filme/atmeo)", "Saved to gallery (Movies/atmeo)") else t("Speichern fehlgeschlagen", "Saving failed"), android.widget.Toast.LENGTH_SHORT).show()
            } else { runCatching { Share.shareVideo(ctx, file, if (copyCaption) caption else null) }; filming = null }
        }
    }

    // Abstand zu Statusleiste, Gestenleiste und Kamera-Aussparung: Das Fenster reicht bis unter sie. Mit Tastatur rutscht die Leiste darüber.
    Column(Modifier.fillMaxSize().background(Bg).safeDrawingPadding().readable()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) }
            Text(content.dialogTitle, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
            // Teilen auch oben – immer sichtbar, egal wie das Fenster unten abschneidet
            AppButton(onClick = { finish(false) }, enabled = !busy,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText),
                contentPadding = PaddingValues(horizontal = 14.dp)) {
                Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (busy) "…" else t("Teilen", "Share"), fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // Vorschau: Stile zum Durchwischen (mit Foto stattdessen Overlay verschieben)
            HorizontalPager(pager, Modifier.fillMaxWidth().height(400.dp), contentPadding = PaddingValues(horizontal = 56.dp),
                pageSpacing = 14.dp, userScrollEnabled = photo == null || !style.transparent) { i ->
                val sl = slots[i]; val s = sl.style
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    StudioPreview(s, format, if (s.transparent) photo else null, place(s), listOf(sel, dark, format, extraKey, captionEdited == null, i),
                        { c -> base(c, sl) }, { c -> render(c, sl) }) { places[s] = it }
                }
            }
            // Bis fünf kurze Namen passen nebeneinander, bei großer Schrift nur vier
            val few = slots.size <= 4 || slots.size == 5 && slots.all { it.title.length <= 7 } && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.1f
            // Der gewählte Stil bleibt in der Leiste sichtbar, auch nach dem Wischen
            val chips = rememberScrollState()
            LaunchedEffect(pager.currentPage, chips.maxValue) { if (slots.size > 1 && chips.maxValue in 1 until Int.MAX_VALUE) chips.animateScrollTo(chips.maxValue * pager.currentPage / (slots.size - 1)) }
            Row(Modifier.fillMaxWidth().then(if (few) Modifier else Modifier.horizontalScroll(chips))
                .padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                slots.forEachIndexed { i, s ->
                    val on = i == pager.currentPage
                    Text(s.title, color = if (on) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1,
                        modifier = Modifier.then(if (few) Modifier.weight(1f) else Modifier).clip(RoundedCornerShape(Corner.Tile)).background(if (on) RecGreen else CardBg2)
                            .clickable { scope.launch { pager.animateScrollToPage(i) } }.padding(vertical = 8.dp, horizontal = if (few) 0.dp else 14.dp))
                }
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(when {
                    photo != null && style.transparent -> t("Overlay mit einem Finger verschieben, mit zwei Fingern vergrößern.", "Drag the overlay with one finger, pinch to resize.")
                    photo != null -> t("Die Karte hat ihren eigenen Hintergrund – für dein Foto Overlay, Leiste oder Sticker wählen.", "The card has its own background – choose overlay, bar or sticker for your photo.")
                    style.transparent -> slot.sub + t(" · durchsichtig – Foto wählen oder später in Instagram & Co. darüberlegen.", " · transparent – pick a photo or place it over one later in Instagram & co.")
                    slot.sub.isNotBlank() && content.cards.isNotEmpty() -> slot.sub + t(" · zum Durchwischen der Stile links oder rechts wischen.", " · swipe left or right to switch styles.")
                    else -> t("Zum Durchwischen der Stile links oder rechts wischen.", "Swipe left or right to switch styles.")
                }, color = TextSecondary, fontSize = TextSize.Caption)
                if (!style.transparent && slot.card?.map != false) notice()

                StudioCaps(t("Format", "Format"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShareFormat.entries.forEach { f -> StudioChip(f.title, format == f) { format = f; places.clear() } }
                }
                StudioCaps(t("Foto", "Photo"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioChip(if (photo == null) t("Foto wählen", "Pick photo") else t("Anderes Foto", "Other photo"), false) {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    if (photo != null) StudioChip(t("Foto entfernen", "Remove photo"), false) { photo = null; places.clear() }
                    if (photo != null && style.transparent) StudioChip(t("Zurücksetzen", "Reset"), false) { places.remove(style) }
                }
                if (style.transparent && style != OverlayStyle.STICKER) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Dunkle Schrift", "Dark text"), color = TextPrimary, fontSize = TextSize.Body)
                        Text(t("Für helle Fotos, z. B. Schnee oder Strand", "For bright photos, e.g. snow or beach"), color = TextSecondary, fontSize = TextSize.Label)
                    }
                    androidx.compose.material3.Switch(dark, { dark = it }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = RecGreen))
                }

                val fixed = slot.card?.fixed == true
                if (content.stats.size > 1 && !fixed) {
                    StudioCaps(t("Werte", "Values"))
                    Text(t("Antippen zum Auswählen – die Reihenfolge zählt. Overlays zeigen die ersten 3.", "Tap to choose – order matters. Overlays show the first 3."),
                        color = TextSecondary, fontSize = TextSize.Label)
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

                StudioCaps(t("Bildtext", "Caption"))
                OutlinedTextField(caption, { captionEdited = it }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = TextSize.Body, color = TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Beim Teilen und Speichern kopieren", "Copy when sharing or saving"), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(copyCaption, { copyCaption = it }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = RecGreen))
                }
                if (captionEdited != null) TextButton(onClick = { captionEdited = null }, contentPadding = PaddingValues(0.dp)) {
                    Text(t("Vorschlag wiederherstellen", "Restore suggestion"), color = TextSecondary, fontSize = TextSize.Footnote)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        Row(Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Share.canSave) AppOutlinedButton(onClick = { finish(true) }, enabled = !busy, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(t("Speichern", "Save"), color = TextPrimary, maxLines = 1)
            }
            if (content.series != null) AppOutlinedButton(onClick = { shareSeries() }, enabled = !busy, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(t("Als Serie", "As series"), color = TextPrimary, maxLines = 1)
            }
            slot.card?.film?.let { make -> AppOutlinedButton(onClick = { gate = slot.card.gate; if (gate == null) film(make) }, enabled = !busy, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Filled.PlayArrow, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Video", color = TextPrimary, maxLines = 1)
            } }
            AppButton(onClick = { finish(false) }, enabled = !busy, modifier = Modifier.weight(1f),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) {
                Text(if (busy) "…" else t("Teilen", "Share"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StudioCaps(s: String) = Caps(s, Modifier.padding(top = 10.dp))

@Composable
private fun StudioChip(label: String, on: Boolean, onClick: () -> Unit) = FilterChip(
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
                    scaled(cut, 600.coerceAtMost(cut.width))
                } else scaled(full(ctx), 420)
            }.getOrNull()
        }
    }
    val photoImg = remember(photo) { photo?.let { scaled(it, 900.coerceAtMost(it.width)) } }
    val current = rememberUpdatedPlace(place)
    BoxWithConstraints(Modifier.fillMaxHeight().aspectRatio(format.ratio).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)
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
