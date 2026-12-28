package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import health.athletedata.app.RideStream
import health.athletedata.app.t
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Was die Detailseite zusätzlich zur Einheit braucht: Verlauf (null = keiner), lädt noch, FTP (Rad) und Pulszonen-Grenzen (Laufen). */
data class StreamUi(val stream: RideStream.Data?, val loading: Boolean, val ftp: Double? = null, val hrBounds: List<Double>? = null)

/** Farben der 7 Leistungszonen (Regeneration bis Neuromuskulär). */
val PowerZoneColors: List<Color> get() = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, Color(0xFFFF8A3D), RecRed, Color(0xFFB04DFF))

val PowerColor: Color get() = Color(0xFFA78BFA)
val CadenceColor: Color get() = Color(0xFF38BDF8)

/**
 * Mit dem Finger durch ein Diagramm fahren: meldet die Stelle als Anteil der Breite rechts von [leftInset] (0..1).
 * - Seitlich wischen fährt sofort los; senkrecht wischen bleibt Scrollen.
 * - Finger kurz halten fährt auch los, dann darf der Finger in jede Richtung wandern, ohne dass die Seite scrollt.
 * - Antippen wählt die Stelle; Antippen, während etwas gewählt ist, hebt die Auswahl auf.
 * Nach dem Loslassen bleibt die Stelle stehen, damit man die Werte in Ruhe lesen kann.
 */
fun Modifier.scrub(selected: Boolean, leftInset: Dp = 0.dp, onSelect: (Float?) -> Unit): Modifier = composed {
    val isSel by rememberUpdatedState(selected)
    val cb by rememberUpdatedState(onSelect)
    val haptic = LocalHapticFeedback.current
    pointerInput(leftInset) {
        val inset = leftInset.toPx()
        fun frac(x: Float) = ((x - inset) / (size.width - inset).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var mode = 0 // 0 offen, 1 Tippen, 2 Fahren, 3 Scrollen/abgebrochen
            var last = down.position
            val waited = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (mode == 0) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (c == null) { mode = 3; continue }
                    last = c.position
                    val dx = c.position.x - down.position.x; val dy = c.position.y - down.position.y
                    when {
                        !c.pressed -> mode = 1
                        c.isConsumed -> mode = 3
                        abs(dx) > slop && abs(dx) > abs(dy) -> { mode = 2; c.consume() }
                        abs(dy) > slop -> mode = 3
                    }
                }
            }
            if (waited == null && mode == 0) { mode = 2; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            else if (mode == 2 || mode == 1 && !isSel) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            when (mode) {
                1 -> cb(if (isSel) null else frac(down.position.x))
                2 -> {
                    cb(frac(last.x))
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        if (!c.pressed) break
                        cb(frac(c.position.x))
                    }
                }
            }
        }
    }
}

private fun niceFloor(v: Double, step: Double) = floor(v / step) * step
private fun niceCeil(v: Double, step: Double) = ceil(v / step) * step

/** Balken im Kopf einer Einheit: [from]/[to] als Anteil der Dauer, [height] 0..1, [tip] erscheint beim Antippen. */
data class HeadBar(val from: Float, val to: Float, val height: Float, val color: Color, val tip: String)

/** Balken über die Zeit; antippen oder darüberfahren zeigt den Wert. */
@Composable
fun HeadBars(bars: List<HeadBar>, desc: String, height: Dp = 92.dp) {
    if (bars.isEmpty()) return
    var sel by remember(bars) { mutableStateOf<Float?>(null) }
    val measurer = rememberTextMeasurer()
    val tip = TextStyle(color = OnText, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val tipBg = TextPrimary
    Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = desc }.scrub(sel != null) { sel = it }) {
        val w = size.width; val h = size.height
        val top = 26.dp.toPx()
        val gap = 2.dp.toPx()
        // In einer Lücke (Pause) gilt der nächste Balken
        val picked = sel?.let { f -> bars.firstOrNull { f >= it.from && f <= it.to } ?: bars.minByOrNull { minOf(abs(it.from - f), abs(it.to - f)) } }
        fun tall(b: HeadBar) = (b.height * (h - top)).coerceAtLeast(5.dp.toPx())
        bars.forEach { b ->
            val x0 = b.from * w + gap / 2; val x1 = b.to * w - gap / 2
            if (x1 - x0 < 0.5f) return@forEach
            drawRoundRect(if (picked == null || picked == b) b.color else b.color.copy(alpha = 0.35f), Offset(x0, h - tall(b)), Size(x1 - x0, tall(b)),
                CornerRadius(minOf(4.dp.toPx(), (x1 - x0) / 2)))
        }
        picked?.let { b -> chartTip(measurer.measure(b.tip, tip), (b.from + b.to) / 2 * w, h - tall(b), tipBg) }
    }
}

/** Zonen-Balken im Kopf: Leistung über die Zeit, jeder Abschnitt in der Farbe seiner Zone. */
@Composable
fun ZoneBars(blocks: List<RideStream.Block>, durationSec: Int, ftp: Double, height: Dp = 92.dp) {
    if (blocks.isEmpty()) return
    val colors = PowerZoneColors
    val maxW = blocks.maxOf { it.watts }.coerceAtLeast(1.0)
    HeadBars(blocks.map { b ->
        val sec = ((b.to - b.from) * durationSec).toInt()
        val dur = if (sec >= 60) "${sec / 60}:${"%02d".format(sec % 60)} min" else "$sec s"
        HeadBar(b.from, b.to, (b.watts / maxW).toFloat(), colors[(b.zone - 1).coerceIn(0, 6)], "Z${b.zone} · ${b.watts.toInt()} W · $dur")
    }, t("Leistung nach Zonen über die Einheit, FTP ${ftp.toInt()} W", "Power by zone over the session, FTP ${ftp.toInt()} W"), height)
}

/**
 * Verlaufsdiagramm einer Einheit (Leistung, Puls, Frequenz, Tempo, Pace): Linie mit Fläche, gestrichelter Durchschnitt,
 * das Höhenprofil blass dahinter, Achsen links und unten. Antippen oder darüberfahren zeigt Wert und Stelle.
 */
@Composable
fun StreamChart(
    values: List<Double?>,
    color: Color,
    unit: String,
    marks: List<Pair<Float, String>>,
    where: (Float) -> String,
    avg: Double? = null,
    alt: List<Double?>? = null,
    fromZero: Boolean = true,
    format: (Double) -> String = { it.toInt().toString() },
    height: Dp = 170.dp,
    desc: String = "",
    /** Gemeinsame Stelle (Anteil der Dauer) für mehrere Diagramme; ohne [onSelect] merkt sich das Diagramm sie selbst. */
    selected: Float? = null,
    onSelect: ((Float?) -> Unit)? = null,
    /** Echter Messwert an einer Stelle; ohne: der gezeichnete Wert. */
    exact: ((Float) -> Double?)? = null,
    /** Eigene Achse (Pace, Schrittfrequenz); ohne: runde Schritte über den Wertebereich. */
    axis: RideStream.Axis? = null,
) {
    val vals = values.filterNotNull()
    if (vals.size < 2) return
    var local by remember(values) { mutableStateOf<Float?>(null) }
    val sel = if (onSelect != null) selected else local
    val setSel: (Float?) -> Unit = onSelect ?: { local = it }
    val measurer = rememberTextMeasurer()
    val small = TextStyle(color = TextSecondary, fontSize = TextSize.Label, fontFeatureSettings = "tnum")
    val tip = TextStyle(color = OnText, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val tipBg = TextPrimary; val grid = Track; val altC = TextSecondary.copy(alpha = 0.16f); val avgC = TextSecondary.copy(alpha = 0.8f); val bg = CardBg
    // Achse: oben etwas Luft, Schritte 1/2/2,5/5 × 10^k
    val hiRaw = vals.max(); val loRaw = if (fromZero) 0.0 else vals.min()
    val step = RideStream.niceStep((hiRaw - loRaw).coerceAtLeast(1.0) / 3)
    val lo = axis?.lo ?: if (fromZero) 0.0 else niceFloor(loRaw - step * 0.2, step)
    val hi = axis?.hi ?: niceCeil(hiRaw + step * 0.1, step).coerceAtLeast(lo + step)
    val ticks = axis?.ticks ?: generateSequence(lo) { it + step }.takeWhile { it <= hi + 1e-6 }.map { it to it.toInt().toString() }.toList()
    val altVals = alt?.filterNotNull()?.takeIf { it.size >= 2 }
    Canvas(Modifier.fillMaxWidth().height(height).semantics { if (desc.isNotBlank()) contentDescription = desc }
        .scrub(sel != null, leftInset = 34.dp, onSelect = setSel)) {
        val w = size.width; val h = size.height
        val left = 34.dp.toPx(); val top = 26.dp.toPx(); val bottom = 20.dp.toPx()
        val pw = w - left; val ph = h - top - bottom
        val n = values.size
        fun x(i: Int) = left + pw * (i + 0.5f) / n
        fun y(v: Double) = top + ph * (1 - ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f))
        // Einheit oben links, Gitter mit Beschriftung
        drawText(measurer.measure(unit, small), topLeft = Offset(0f, 0f))
        ticks.forEach { (g, label) ->
            val yy = y(g)
            drawLine(grid, Offset(left, yy), Offset(w, yy), strokeWidth = 1f)
            val l = measurer.measure(label, small)
            drawText(l, topLeft = Offset(left - 6.dp.toPx() - l.size.width, yy - l.size.height / 2))
        }
        // Höhenprofil blass im unteren Teil
        if (altVals != null && alt != null) {
            val aLo = altVals.min(); val aHi = altVals.max().coerceAtLeast(aLo + 10)
            val base = top + ph
            fun ay(v: Double) = base - ph * 0.55f * ((v - aLo) / (aHi - aLo)).toFloat()
            val p = Path(); var open = false
            alt.forEachIndexed { i, v ->
                if (v == null) return@forEachIndexed
                if (!open) { p.moveTo(x(i), base); p.lineTo(x(i), ay(v)); open = true } else p.lineTo(x(i), ay(v))
            }
            val lastI = alt.indexOfLast { it != null }
            if (open) { p.lineTo(x(lastI), base); p.close(); drawPath(p, altC) }
        }
        // Linie und Fläche; Lücken (kein Messwert) unterbrechen die Linie
        val segs = mutableListOf<MutableList<Int>>()
        var cur: MutableList<Int>? = null
        values.forEachIndexed { i, v ->
            if (v == null) cur = null
            else { val c = cur ?: mutableListOf<Int>().also { segs += it; cur = it }; c += i }
        }
        val fill = Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0.03f)), startY = top, endY = top + ph)
        segs.filter { it.size >= 2 }.forEach { s ->
            val line = Path(); val area = Path()
            s.forEachIndexed { k, i ->
                val px = x(i); val py = y(values[i]!!)
                if (k == 0) { line.moveTo(px, py); area.moveTo(px, top + ph); area.lineTo(px, py) } else { line.lineTo(px, py); area.lineTo(px, py) }
            }
            area.lineTo(x(s.last()), top + ph); area.close()
            drawPath(area, fill)
            drawPath(line, color, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // Durchschnitt gestrichelt
        avg?.takeIf { it in lo..hi }?.let { a ->
            drawLine(avgC, Offset(left, y(a)), Offset(w, y(a)), strokeWidth = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        // x-Achse
        marks.forEach { (f, label) ->
            val l = measurer.measure(label, small)
            val px = (left + pw * f - l.size.width / 2).coerceIn(left, w - l.size.width)
            drawText(l, topLeft = Offset(px, h - bottom + 5.dp.toPx()))
        }
        // Auswahl
        sel?.let { f ->
            val pf = f.coerceIn(0f, 0.9999f)
            val i = (pf * n).toInt()
            val v = exact?.invoke(pf) ?: values.getOrNull(i)
                ?: values.indices.filter { values[it] != null }.minByOrNull { kotlin.math.abs(it - i) }?.let { values[it] } ?: return@let
            val px = left + pw * pf
            drawLine(TextSecondary.copy(alpha = 0.6f), Offset(px, top), Offset(px, top + ph), strokeWidth = 1.dp.toPx())
            drawCircle(bg, 6.dp.toPx(), Offset(px, y(v)))
            drawCircle(color, 4.dp.toPx(), Offset(px, y(v)))
            chartTip(measurer.measure("${format(v)} $unit · ${where(pf)}", tip), px, y(v), tipBg, minLeft = left)
        }
    }
}

/** Zeile unter einem Diagramm: Ø, Max., NP … nebeneinander, mittig. */
@Composable
fun ChartFooter(items: List<Pair<String, String>>) {
    if (items.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        items.forEach { (l, v) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(l, color = TextSecondary, fontSize = TextSize.Caption)
                Text(v, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, fontFamily = NumberFont)
            }
        }
    }
}

/** Karte mit Überschrift, Diagramm und Fußzeile. */
@Composable
fun StreamCard(title: String, area: Area? = Area.TRAINING, footer: List<Pair<String, String>>, chart: @Composable () -> Unit) {
    DarkCard {
        Caps(title, area = area)
        Spacer(Modifier.height(10.dp))
        chart()
        ChartFooter(footer)
    }
}

/**
 * Leistungskurve dieser Einheit: beste Durchschnittsleistung je Dauer auf logarithmischer Zeitachse,
 * FTP gestrichelt, darunter Kacheln für 5 s bis 1 h.
 */
@Composable
fun PowerCurveCard(curve: List<Pair<Int, Double>>, ftp: Double?) {
    if (curve.size < 2) return
    var sel by remember(curve) { mutableStateOf<Float?>(null) }
    val measurer = rememberTextMeasurer()
    val axis = TextStyle(color = TextSecondary, fontSize = TextSize.Label, fontFeatureSettings = "tnum")
    val tip = TextStyle(color = OnText, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val tipBg = TextPrimary; val grid = Track; val color = PowerColor; val bg = CardBg; val ftpC = TextSecondary.copy(alpha = 0.8f)
    val minS = curve.first().first; val maxS = curve.last().first
    val hiRaw = curve.maxOf { it.second }; val loRaw = curve.minOf { it.second }.let { if (ftp != null) minOf(it, ftp) else it }
    val step = RideStream.niceStep((hiRaw - loRaw).coerceAtLeast(20.0) / 3)
    val lo = niceFloor(loRaw - step * 0.3, step).coerceAtLeast(0.0); val hi = niceCeil(hiRaw + step * 0.1, step)
    val desc = t("Leistungskurve: ", "Power curve: ") + curve.joinToString { "${RideStream.durLabel(it.first)} ${it.second.toInt()} W" }
    DarkCard {
        Caps(t("Leistungskurve", "Power curve"), area = Area.TRAINING, info = Info.BEST_POWER)
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = desc }.scrub(sel != null) { sel = it }) {
            val w = size.width; val h = size.height
            val left = 34.dp.toPx(); val top = 26.dp.toPx(); val bottom = 20.dp.toPx(); val right = 8.dp.toPx()
            val pw = w - left - right; val ph = h - top - bottom
            fun x(s: Int) = left + pw * RideStream.logX(s, minS, maxS)
            fun y(v: Double) = top + ph * (1 - ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f))
            drawText(measurer.measure("W", axis), topLeft = Offset(0f, 0f))
            var g = lo
            while (g <= hi + 1e-6) {
                drawLine(grid, Offset(left, y(g)), Offset(w - right, y(g)), strokeWidth = 1f)
                val l = measurer.measure(g.toInt().toString(), axis)
                drawText(l, topLeft = Offset(left - 6.dp.toPx() - l.size.width, y(g) - l.size.height / 2))
                g += step
            }
            listOf(5, 60, 300, 1200, 3600, 7200).filter { it in minS..maxS }.forEach { s ->
                val l = measurer.measure(RideStream.durLabel(s).replace(" ", ""), axis)
                drawText(l, topLeft = Offset((x(s) - l.size.width / 2).coerceIn(left - 6.dp.toPx(), w - l.size.width), h - bottom + 5.dp.toPx()))
            }
            // Kurve weich zwischen den Punkten (monoton, ohne Überschwinger)
            val pts = curve.map { Offset(x(it.first), y(it.second)) }
            val line = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (k in 1 until pts.size) { val a = pts[k - 1]; val b = pts[k]; val mx = (a.x + b.x) / 2; cubicTo(mx, a.y, mx, b.y, b.x, b.y) }
            }
            val area = Path().apply { addPath(line); lineTo(pts.last().x, top + ph); lineTo(pts[0].x, top + ph); close() }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.04f)), startY = top, endY = top + ph))
            drawPath(line, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            ftp?.takeIf { it in lo..hi }?.let { f ->
                drawLine(ftpC, Offset(left, y(f)), Offset(w - right, y(f)), strokeWidth = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                val l = measurer.measure("FTP ${f.toInt()}", axis)
                drawText(l, topLeft = Offset(w - right - l.size.width, y(f) - l.size.height - 2.dp.toPx()))
            }
            sel?.let { f ->
                val px = f * w
                val k = pts.indices.minByOrNull { kotlin.math.abs(pts[it].x - px) } ?: return@let
                val p = pts[k]
                drawLine(TextSecondary.copy(alpha = 0.6f), Offset(p.x, top), Offset(p.x, top + ph), strokeWidth = 1.dp.toPx())
                drawCircle(bg, 6.dp.toPx(), p); drawCircle(color, 4.dp.toPx(), p)
                chartTip(measurer.measure("${RideStream.durLabel(curve[k].first)} · ${curve[k].second.toInt()} W", tip), p.x, p.y, tipBg)
            }
        }
        // Kacheln
        val tiles = listOf(5, 60, 300, 600, 1200, 3600).mapNotNull { s -> curve.firstOrNull { it.first == s } }
        if (tiles.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            TileGrid(tiles.map { (s, v) -> RideStream.durLabel(s) to "${v.toInt()} W" })
        }
    }
}

/** Kleine Wert-Kacheln, drei je Zeile. */
@Composable
fun TileGrid(items: List<Pair<String, String>>) {
    items.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (l, v) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(l, color = TextSecondary, fontSize = TextSize.Caption)
                    Text(v, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, fontFamily = NumberFont)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Platzhalter, solange der Verlauf lädt: Karte in Diagramm-Form. */
@Composable
fun StreamPlaceholder() {
    val brush = shimmerBrush()
    DarkCard {
        Box(Modifier.fillMaxWidth(0.3f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(Corner.Tile)).background(brush))
        Spacer(Modifier.height(12.dp))
        SkeletonLines(1, brush = brush)
    }
}

/** Alle Verlaufs-Karten einer Radeinheit in der Reihenfolge Leistung, Leistungskurve, Puls, Trittfrequenz, Tempo. */
@Composable
fun RideCharts(a: org.json.JSONObject, json: org.json.JSONObject, ride: StreamUi, curve: List<Pair<Int, Double>>,
    shared: androidx.compose.runtime.MutableState<Float?>? = null) {
    val d = ride.stream
    // Linie ruhig (240 Abschnitte), beim Durchfahren zeigen Punkt und Blase den echten Messwert an der Stelle
    val n = 240
    // Eine Stelle für alle Verläufe: fährst du in Leistung durch, zeigen Puls, Trittfrequenz und Tempo denselben Moment
    var sel by shared ?: remember(d) { mutableStateOf<Float?>(null) }
    val pick: (Float?) -> Unit = { sel = it }
    val marks = remember(d) { d?.let { RideStream.marks(it) }.orEmpty() }
    val alt = remember(d) { d?.takeIf { it.has(it.alt) }?.let { RideStream.buckets(it, it.alt, n) } }
    val where: (Float) -> String = { f -> d?.let { RideStream.where(it, f) } ?: "" }
    fun w(v: Double?) = v?.let { "${it.fmt()} W" }

    if (d == null && ride.loading) StreamPlaceholder()
    if (d != null && d.has(d.watts)) {
        val watts = remember(d) { RideStream.buckets(d, d.watts, n) }
        val footer = listOfNotNull(w(a.num("avgPower"))?.let { t("Durchschn.", "Average") to it },
            w(a.num("maxPower") ?: RideStream.peak(d.watts))?.let { t("Max.", "Max") to it }, w(a.num("normalizedPower")).takeUnless { health.athletedata.app.Detail.simple }?.let { "NP" to it })
        StreamCard(t("Leistung", "Power"), footer = footer) {
            StreamChart(watts, PowerColor, "W", marks, where, avg = a.num("avgPower"), alt = alt, selected = sel, onSelect = pick,
                exact = { RideStream.at(d, d.watts, it) },
                desc = t("Leistungsverlauf", "Power over time") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
        }
    }
    if (!health.athletedata.app.Detail.simple) PowerCurveCard(curve, ride.ftp)
    if (d != null) HrCard(a, d, marks, where, alt, sel, pick)
    if (d != null && d.has(d.cad)) {
        val cad = remember(d) { RideStream.buckets(d, d.cad, n) }
        val avgCad = a.num("avgCadence") ?: d.cad.filterNotNull().filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()
        val footer = listOfNotNull(avgCad?.let { t("Durchschn.", "Average") to "${it.fmt()} rpm" })
        StreamCard(t("Trittfrequenz", "Cadence"), footer = footer) {
            StreamChart(cad, CadenceColor, "rpm", marks, where, avg = avgCad, alt = alt, selected = sel, onSelect = pick,
                exact = { RideStream.at(d, d.cad, it) },
                desc = t("Trittfrequenz", "Cadence") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
        }
    }
    if (d != null && d.has(d.speed) && (d.speed.filterNotNull().maxOrNull() ?: 0.0) > 3) {
        val speed = remember(d) { RideStream.buckets(d, d.speed, n) }
        val avgV = a.num("distanceMeters")?.let { m -> health.athletedata.app.Units.seconds(a)?.let { s -> m / s * 3.6 } }
        val footer = listOfNotNull(avgV?.let { t("Durchschn.", "Average") to "${it.fmt(1)} km/h" },
            RideStream.peak(d.speed)?.let { t("Max.", "Max") to "${it.fmt(1)} km/h" })
        StreamCard(t("Geschwindigkeit", "Speed"), footer = footer) {
            StreamChart(speed, LoadBlue, "km/h", marks, where, avg = avgV, alt = alt, format = { it.fmt(1) }, selected = sel, onSelect = pick,
                exact = { RideStream.at(d, d.speed, it) },
                desc = t("Geschwindigkeit", "Speed") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
        }
    }
}

/** Pulsverlauf – für alle Sportarten gleich. */
@Composable
fun HrCard(a: org.json.JSONObject, d: RideStream.Data, marks: List<Pair<Float, String>>, where: (Float) -> String, alt: List<Double?>?,
    selected: Float?, onSelect: (Float?) -> Unit) {
    if (!d.has(d.hr)) return
    val hr = remember(d) { RideStream.buckets(d, d.hr, 240) }
    val footer = listOfNotNull(a.num("avgHr")?.let { t("Durchschn.", "Average") to "${it.fmt()} bpm" },
        (a.num("maxHr") ?: RideStream.peak(d.hr))?.let { t("Max.", "Max") to "${it.fmt()} bpm" })
    StreamCard(t("Puls", "Heart rate"), footer = footer) {
        StreamChart(hr, RecRed, "bpm", marks, where, avg = a.num("avgHr"), alt = alt, fromZero = false, selected = selected, onSelect = onSelect,
            exact = { RideStream.at(d, d.hr, it) },
            desc = t("Pulsverlauf", "Heart rate over time") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
    }
}
