package health.athletedata.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Load
import org.json.JSONObject

// ---------- Farben (dunkles Sport-Tracker-Design) ----------
val Bg = Color(0xFF000000)
val CardBg = Color(0xFF121418)
val CardBg2 = Color(0xFF1B1E23)
val Track = Color(0xFF262A30)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF8B929C)

val RecGreen = Color(0xFF1ED67A)
val RecYellow = Color(0xFFFFC53D)
val RecRed = Color(0xFFFF4D57)
val SleepPurple = Color(0xFF8E7DFF)
val LoadBlue = Color(0xFF3D8BFF)
val Teal = Color(0xFF19C3B1)

// Alte Namen, weiter genutzt
val GoodGreen = RecGreen
val WarnAmber = RecYellow
val BadRed = RecRed
val CalmBlue = LoadBlue

fun recoveryColor(score: Double?) = when {
    score == null -> TextSecondary
    score >= 67 -> RecGreen
    score >= 34 -> RecYellow
    else -> RecRed
}

@Composable
fun AthleteTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = RecGreen, onPrimary = Color.Black, secondary = LoadBlue,
        background = Bg, surface = Bg, surfaceVariant = CardBg, onSurface = TextPrimary,
        onSurfaceVariant = TextSecondary, outlineVariant = Track, secondaryContainer = CardBg2,
        surfaceContainer = CardBg, surfaceContainerHigh = CardBg2,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

// ---------- Bausteine ----------

/** Kleine Überschrift in Großbuchstaben mit Sperrung. */
@Composable
fun Caps(text: String, modifier: Modifier = Modifier, color: Color = TextSecondary) {
    Text(
        text.uppercase(), modifier = modifier, color = color,
        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
    )
}

@Composable
fun DarkCard(modifier: Modifier = Modifier, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardBg).padding(padding),
        content = content,
    )
}

@Composable
fun SectionCard(title: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    DarkCard(modifier) {
        if (title != null) {
            Caps(title)
            Spacer(Modifier.height(14.dp))
        }
        content()
    }
}

/** Kreisförmige Anzeige mit Wert in der Mitte. */
@Composable
fun Ring(
    progress: Float,
    color: Color,
    size: Dp,
    stroke: Dp = 10.dp,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(stroke / 2)) {
            val s = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
            drawArc(Track, startAngle = 135f, sweepAngle = 270f, useCenter = false, style = s)
            val p = progress.coerceIn(0f, 1f)
            if (p > 0f) drawArc(color, startAngle = 135f, sweepAngle = 270f * p, useCenter = false, style = s)
        }
        center()
    }
}

/** Ring mit großer Zahl und Beschriftung darunter. */
@Composable
fun DialStat(label: String, value: String, unit: String?, progress: Float, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(progress, color, size, stroke = if (size > 120.dp) 12.dp else 8.dp) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    value, color = TextPrimary, fontWeight = FontWeight.Black,
                    fontSize = if (size > 120.dp) 40.sp else 24.sp,
                )
                if (unit != null) Text(unit, color = TextSecondary, fontSize = if (size > 120.dp) 16.sp else 12.sp, modifier = Modifier.padding(bottom = 4.dp, start = 1.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Caps(label, color = color)
    }
}

@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, color: Color? = null, size: Int = 24) {
    Column(modifier) {
        Caps(label)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = size.sp, fontWeight = FontWeight.Bold, color = color ?: TextPrimary, maxLines = 1, softWrap = false)
        if (sub != null) Text(sub, fontSize = 12.sp, color = TextSecondary)
    }
}

@Composable
fun MetricRow(vararg items: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { it(Modifier.weight(1f)) }
    }
}

/** Listenzeile: Icon, Bezeichnung, Wert rechts und Vergleich zur eigenen Baseline. */
@Composable
fun StatLine(
    icon: ImageVector?,
    label: String,
    value: String,
    compare: String? = null,
    compareColor: Color = TextSecondary,
    iconColor: Color = TextSecondary,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(iconColor.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = iconColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Text(label, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (compare != null) Text(compare, color = compareColor, fontSize = 12.sp)
        }
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

/** Vergleich mit Baseline: "▲ 2 über Ø" grün/rot je nachdem ob höher besser ist. */
fun compareText(value: Double?, baseline: Double?, higherIsBetter: Boolean, decimals: Int = 0): Pair<String?, Color> {
    if (value == null || baseline == null) return null to TextSecondary
    val d = value - baseline
    if (Math.abs(d) < 0.5 * Math.pow(10.0, -decimals.toDouble())) return "= Ø ${baseline.fmt(decimals)}" to TextSecondary
    val good = (d > 0) == higherIsBetter
    val arrow = if (d > 0) "▲" else "▼"
    return "$arrow ${Math.abs(d).fmt(decimals)} ggü. Ø ${baseline.fmt(decimals)}" to (if (good) RecGreen else RecRed)
}

/** Horizontaler Balken aus mehreren gewichteten Segmenten. */
@Composable
fun StackedBar(segments: List<Pair<Float, Color>>, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val total = segments.sumOf { it.first.toDouble() }.toFloat()
    Row(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(Track)) {
        if (total > 0f) segments.filter { it.first > 0f }.forEach { (w, c) ->
            Box(Modifier.weight(w / total).fillMaxSize().background(c))
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val f = fraction.coerceIn(0f, 1f)
    Row(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(Track)) {
        if (f > 0f) Box(Modifier.weight(f).fillMaxSize().clip(RoundedCornerShape(height / 2)).background(color))
        if (f < 1f) Spacer(Modifier.weight(1f - f))
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun ChipRow(options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, l) ->
            FilterChip(
                selected = selected == v, onClick = { onSelect(v) }, label = { Text(l) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = CardBg, labelColor = TextSecondary,
                    selectedContainerColor = TextPrimary, selectedLabelColor = Color.Black,
                ),
                border = null,
            )
        }
    }
}

@Composable
fun <T> LoadContent(state: Load<T>, modifier: Modifier = Modifier, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        Load.Idle -> Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Bitte zuerst den API-Key in den Einstellungen (Zahnrad) eintragen.", color = TextSecondary)
        }
        Load.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = RecGreen) }
        is Load.Error -> Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Caps("Fehler", color = RecRed)
                Spacer(Modifier.height(8.dp))
                Text(state.message.take(600), color = TextPrimary)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = Color.Black)) {
                    Text("Erneut versuchen")
                }
            }
        }
        is Load.Ok -> Box(modifier.fillMaxSize()) {
            content(state.value)
            if (state.refreshing) {
                androidx.compose.material3.LinearProgressIndicator(
                    color = RecGreen, trackColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                )
            }
        }
    }
}

@Composable
fun SettingsDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf(current) }
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg2,
        title = { Text("athletedata verbinden") },
        text = {
            Column {
                Text("Trage deinen MCP-API-Key ein (beginnt mit sk_soma_). Du findest ihn im athletedata-Dashboard unter MCP.", color = TextSecondary)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("API-Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.athletedata.health/dashboard/mcp")))
                }) { Text("Key im Dashboard öffnen") }
            }
        },
        confirmButton = { Button(onClick = { onSave(key) }, enabled = key.isNotBlank()) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// ---------- JSON-Helfer ----------

fun JSONObject?.num(key: String): Double? =
    this?.takeIf { it.has(key) && !it.isNull(key) }?.optDouble(key)?.takeIf { !it.isNaN() }

fun JSONObject?.str(key: String): String? =
    this?.takeIf { it.has(key) && !it.isNull(key) }?.optString(key)?.takeIf { it.isNotBlank() }

fun Double?.fmt(decimals: Int = 0): String = when {
    this == null -> "–"
    decimals == 0 -> Math.round(this).toString()
    else -> String.format(java.util.Locale.GERMANY, "%.${decimals}f", this)
}

fun minutesToHm(min: Double?): String {
    if (min == null) return "–"
    val m = Math.round(min).toInt()
    return "${m / 60}:${"%02d".format(m % 60)}"
}

private val weekdays = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
private val months = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")

/** "2026-11-27" → "Fr, 27. Nov" */
fun prettyDate(iso: String?): String {
    if (iso == null) return ""
    return runCatching {
        val d = java.time.LocalDate.parse(iso.take(10))
        "${weekdays[d.dayOfWeek.value - 1]}, ${d.dayOfMonth}. ${months[d.monthValue - 1]}"
    }.getOrDefault(iso)
}

fun shortWeekday(iso: String?): String = runCatching {
    weekdays[java.time.LocalDate.parse(iso!!.take(10)).dayOfWeek.value - 1]
}.getOrDefault("")

// ---------- Sportarten ----------

data class SportStyle(val name: String, val color: Color, val icon: ImageVector)

private val sportStyles = mapOf(
    "ride" to SportStyle("Radfahren", Teal, Icons.Filled.DirectionsBike),
    "run" to SportStyle("Laufen", Color(0xFFFF8A3D), Icons.Filled.DirectionsRun),
    "swim" to SportStyle("Schwimmen", LoadBlue, Icons.Filled.Pool),
    "strength" to SportStyle("Kraft", Color(0xFFB07CFF), Icons.Filled.FitnessCenter),
    "walk" to SportStyle("Gehen", Color(0xFF9BD34C), Icons.Filled.DirectionsWalk),
    "hike" to SportStyle("Wandern", Color(0xFF9BD34C), Icons.Filled.DirectionsWalk),
    "row" to SportStyle("Rudern", Color(0xFFFF5CA8), Icons.Filled.Rowing),
    "rest" to SportStyle("Ruhetag", TextSecondary, Icons.Filled.Hotel),
)

fun sport(s: String): SportStyle = sportStyles[s.lowercase()] ?: SportStyle(s, TextSecondary, Icons.Filled.SportsScore)

/** "1h18m44s" → Minuten */
fun durationToMin(d: String?): Double? {
    if (d.isNullOrBlank()) return null
    val m = Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?").matchEntire(d.trim()) ?: return null
    val (h, mi, se) = m.destructured
    if (h.isEmpty() && mi.isEmpty() && se.isEmpty()) return null
    return (h.toIntOrNull() ?: 0) * 60.0 + (mi.toIntOrNull() ?: 0) + (se.toIntOrNull() ?: 0) / 60.0
}

/** Minuten → "1:18 h" bzw. "46 min" */
fun prettyDuration(min: Double?): String = when {
    min == null -> "–"
    min < 60 -> "${Math.round(min)} min"
    else -> minutesToHm(min) + " h"
}

// ---------- Liniendiagramm ----------

/**
 * Liniendiagramm für einige Tage. [values] darf Lücken (null) haben.
 * [reference] zeichnet eine gestrichelte Linie, z. B. deinen 60-Tage-Durchschnitt.
 */
@Composable
fun LineChart(
    values: List<Double?>,
    labels: List<String>,
    color: Color,
    format: (Double) -> String,
    modifier: Modifier = Modifier,
    reference: Double? = null,
    height: Dp = 170.dp,
) {
    val present = values.filterNotNull()
    if (present.isEmpty()) {
        Text("Keine Werte im Zeitraum.", color = TextSecondary, fontSize = 13.sp)
        return
    }
    val all = present + listOfNotNull(reference)
    var lo = all.min(); var hi = all.max()
    if (hi - lo < 1e-6) { lo -= 1; hi += 1 }
    val pad = (hi - lo) * 0.18
    lo -= pad; hi += pad
    val n = values.size

    Column(modifier.fillMaxWidth()) {
        // Werte über den Punkten
        Row(Modifier.fillMaxWidth()) {
            values.forEachIndexed { i, v ->
                Text(
                    v?.let(format) ?: "",
                    color = if (i == n - 1) TextPrimary else TextSecondary,
                    fontSize = 11.sp, fontWeight = if (i == n - 1) FontWeight.Bold else FontWeight.Normal,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val w = size.width; val h = size.height
            val step = w / n
            fun x(i: Int) = step * i + step / 2
            fun y(v: Double) = (h - ((v - lo) / (hi - lo) * h)).toFloat()

            // Hilfslinien
            for (k in 0..3) {
                val yy = h * k / 3f
                drawLine(Track, androidx.compose.ui.geometry.Offset(0f, yy), androidx.compose.ui.geometry.Offset(w, yy), strokeWidth = 1f)
            }
            // Referenzlinie
            reference?.let { r ->
                drawLine(
                    TextSecondary, androidx.compose.ui.geometry.Offset(0f, y(r)), androidx.compose.ui.geometry.Offset(w, y(r)),
                    strokeWidth = 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                )
            }
            // Linie + Fläche (Lücken werden übersprungen)
            val pts = values.mapIndexedNotNull { i, v -> v?.let { androidx.compose.ui.geometry.Offset(x(i), y(it)) } }
            if (pts.size >= 2) {
                val line = androidx.compose.ui.graphics.Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (k in 1 until pts.size) {
                        val p0 = pts[k - 1]; val p1 = pts[k]
                        val cx = (p0.x + p1.x) / 2
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }
                val fill = androidx.compose.ui.graphics.Path().apply {
                    addPath(line)
                    lineTo(pts.last().x, h); lineTo(pts.first().x, h); close()
                }
                drawPath(fill, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
                drawPath(line, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            }
            pts.forEachIndexed { k, p ->
                val last = k == pts.size - 1
                drawCircle(Bg, radius = (if (last) 7 else 5).dp.toPx(), center = p)
                drawCircle(color, radius = (if (last) 5f else 3.5f).dp.toPx(), center = p)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Text(
                    l, color = if (i == n - 1) TextPrimary else TextSecondary, fontSize = 11.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        if (reference != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("- - -", color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                Text("Dein Durchschnitt (${format(reference)})", color = TextSecondary, fontSize = 11.sp)
            }
        }
    }
}
