package health.athletedata.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.*

/** Auswahl-Chips dieser Seiten (mind. 44 dp hoch). */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun RaceChips(names: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, n ->
            val on = i == selected
            Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(Corner.Tile)).background(if (on) TextPrimary else CardBg2)
                .clickable(role = Role.Tab) { onSelect(i) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(n, color = if (on) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }

@Composable internal fun RaceNote(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) =
    Text(text, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, textAlign = align, modifier = modifier.fillMaxWidth())

/** Eine Zeichnung in Punkten – Bildschirm, Bild und PDF nutzen dieselbe. */
internal class Drawing(val width: Float, val height: Float, val words: String, val draw: (android.graphics.Canvas) -> Unit) {
    fun bitmap(scale: Float): Bitmap = Bitmap.createBitmap((width * scale).toInt(), (height * scale).toInt(), Bitmap.Config.ARGB_8888)
        .also { b -> android.graphics.Canvas(b).apply { scale(scale, scale); draw(this) } }
}

@Composable internal fun DrawingImage(d: Drawing, maxWidth: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
    val w = minOf(maxWidth, this.maxWidth)
    val px = with(LocalDensity.current) { w.toPx() }
    val bmp = remember(d, px) { d.bitmap(px / d.width).asImageBitmap() }
    Image(bmp, d.words, Modifier.width(w).height(w * (d.height / d.width)))
}

internal fun paint(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
}

/** Zeichnet Text, zu langer endet mit „…“. */
internal fun android.graphics.Canvas.line(s: String, x: Float, y: Float, max: Float, p: Paint) {
    var x2 = s
    if (p.measureText(x2) > max) { while (x2.isNotEmpty() && p.measureText("$x2…") > max) x2 = x2.dropLast(1); x2 = "$x2…" }
    drawText(x2, x, y, p)
}

/** Zettel in Originalgröße: 60 mm = 170 Punkt, 90 mm = 255 Punkt; rundherum die Schnittlinie. */
internal fun sheetDrawing(slips: List<CheatSheet.Slip>, wide: Boolean): Drawing {
    val w = if (wide) 255f else 170f
    val k = if (wide) 1.25f else 1f
    val m = 8f; val pad = 7f * k; val row = 15f * k; val gap = 14f
    fun high(s: CheatSheet.Slip) = (34f + 14f + 6f) * k + s.rows.size * row + if (s.foot != null) 18f * k else 4f
    val total = m * 2 + slips.sumOf { high(it).toDouble() }.toFloat() + gap * (slips.size - 1).coerceAtLeast(0)
    val words = slips.joinToString(" ") { s -> "${s.head}. ${s.sub}. " + s.rows.joinToString("; ") { "km ${it.km}: ${it.value}, ${it.food}" } + ". " + (s.foot ?: "") }
    return Drawing(w + 2 * m, total, words) { c ->
        val ink = 0xFF111111.toInt(); val grey = 0xFF4A4A4A.toInt()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        var top = m
        slips.forEach { s ->
            val h = high(s)
            fill.style = Paint.Style.FILL; fill.color = android.graphics.Color.WHITE; c.drawRect(m, top, m + w, top + h, fill)
            fill.style = Paint.Style.STROKE; fill.strokeWidth = 0.7f; fill.color = 0xFF808080.toInt()
            fill.pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 3f), 0f); c.drawRect(m - 3, top - 3, m + w + 3, top + h + 3, fill)
            fill.pathEffect = null; fill.style = Paint.Style.FILL
            val x = m + pad; val inner = w - 2 * pad
            var y = top + 14f * k
            c.line(s.head.uppercase(I18n.locale), x, y, inner, paint(10f * k, ink, true)); y += 12f * k
            c.line(s.sub, x, y, inner, paint(8f * k, grey)); y += 6f * k
            fill.color = ink; c.drawRect(x, y, x + inner, y + 1.5f, fill); y += 2f
            val c2 = x + 30f * k; val c3 = x + 66f * k
            val hp = paint(7.5f * k, grey, true)
            c.drawText(t("ab km", "from"), x, y + 10f * k, hp); c.drawText(s.unit, c2, y + 10f * k, hp); c.drawText(t("Essen", "Food"), c3, y + 10f * k, hp); y += 14f * k
            s.rows.forEachIndexed { i, r ->
                if (i % 2 == 0) { fill.color = 0xFFEBEBEB.toInt(); c.drawRect(m, y, m + w, y + row, fill) }
                val by = y + row - 4.2f * k
                c.drawText("${r.km}", x, by, paint(10f * k, ink, true))
                c.drawText(r.value, c2, by, paint(10f * k, ink, true))
                c.line(r.food, c3, by, x + inner - c3, paint(8.5f * k, ink))
                y += row
            }
            fill.color = ink; c.drawRect(x, y + 1, x + inner, y + 2.5f, fill)
            s.foot?.let { c.line(it, x, y + 14f * k, inner, paint(8f * k, ink, true)) }
            top += h + gap
        }
    }
}

/** Speichert den Zettel als PDF in Originalgröße und öffnet „Teilen“. */
internal fun sharePdf(ctx: android.content.Context, d: Drawing) {
    val doc = android.graphics.pdf.PdfDocument()
    val dir = java.io.File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = java.io.File(dir, "atmeo-spickzettel.pdf")
    try {
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(d.width.toInt() + 1, d.height.toInt() + 1, 1).create())
        d.draw(page.canvas); doc.finishPage(page)
        f.outputStream().use { doc.writeTo(it) }
    } finally { doc.close() }
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/pdf").putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(android.content.Intent.createChooser(send, t("Spickzettel teilen", "Share cheat sheet")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** [ride], [run] = fertige Zettel; null, wenn die Sportart fehlt. */
@Composable internal fun CheatSheetContent(ride: CheatSheet.Slip?, run: CheatSheet.Slip?) {
    if (ride == null && run == null) { DarkCard { RaceNote(t("Für den Spickzettel fehlen noch die geschätzten Zeiten fürs Rad oder Laufen.", "The cheat sheet needs estimated bike or run times first.")) }; return }
    val ctx = LocalContext.current
    val kinds = listOfNotNull(ride?.let { t("Rad", "Bike") to listOf(it) }, run?.let { t("Laufen", "Run") to listOf(it) },
        if (ride != null && run != null) t("Beides", "Both") to listOf(ride, run) else null)
    var kind by rememberSaveable { mutableStateOf(0) }
    var wide by rememberSaveable { mutableStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val slips = kinds[kind.coerceIn(kinds.indices)].second
    val drawing = remember(ride, run, kind, wide, I18n.lang) { sheetDrawing(slips, wide == 1) }
    RaceNote(t("Zum Ausdrucken (in Originalgröße), Ausschneiden und Aufkleben.", "Print at actual size, cut out and stick it on."), align = TextAlign.Center)
    DrawingImage(drawing, if (wide == 1) 340.dp else 270.dp)
    if (kinds.size > 1) RaceChips(kinds.map { it.first }, kind, { kind = it })
    RaceChips(listOf(t("Schmal (60 mm)", "Narrow (60 mm)"), t("Breit (90 mm)", "Wide (90 mm)")), wide, { wide = it })
    AppButton({ failed = runCatching { sharePdf(ctx, drawing) }.isFailure }, Modifier.fillMaxWidth()) { Text(t("Als PDF teilen", "Share as PDF")) }
    if (failed) RaceNote(t("Das PDF ließ sich nicht erstellen.", "Could not create the PDF."))
}
