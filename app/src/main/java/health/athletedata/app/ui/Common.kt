package health.athletedata.app.ui

import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Key
import health.athletedata.app.t
import androidx.compose.foundation.layout.widthIn
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.LaunchedEffect
import health.athletedata.app.Load
import org.json.JSONObject

// ---------- Farben: dunkles und helles Design ----------

/** Gewähltes Design: "auto" folgt dem Handy, sonst "light" oder "dark". */
object ThemeState {
    var mode by mutableStateOf("auto")
    var systemDark by mutableStateOf(true)
    /** Farben vom Hintergrundbild (Material You, ab Android 12). */
    var dynamic by mutableStateOf(false)
    /** Farbschemata vom Hintergrundbild – null, wenn aus oder nicht verfügbar. */
    var dynDark by mutableStateOf<androidx.compose.material3.ColorScheme?>(null)
    var dynLight by mutableStateOf<androidx.compose.material3.ColorScheme?>(null)
    val light: Boolean get() = mode == "light" || (mode == "auto" && !systemDark)
    val dyn: androidx.compose.material3.ColorScheme? get() = if (!dynamic) null else if (light) dynLight else dynDark
    val dynamicAvailable get() = android.os.Build.VERSION.SDK_INT >= 31

    fun load(p: android.content.SharedPreferences, ctx: android.content.Context? = null) {
        mode = p.getString("theme", "auto") ?: "auto"
        dynamic = p.getBoolean("theme_dynamic", false)
        ctx?.let { refreshDynamic(it) }
    }
    fun save(p: android.content.SharedPreferences, m: String) { p.edit().putString("theme", m).apply(); mode = m }
    fun saveDynamic(p: android.content.SharedPreferences, on: Boolean, ctx: android.content.Context) {
        p.edit().putBoolean("theme_dynamic", on).apply(); dynamic = on; refreshDynamic(ctx)
    }
    /** Liest die Farben des Hintergrundbilds (bei Wechsel des Hintergrunds startet Android die App ohnehin neu). */
    fun refreshDynamic(ctx: android.content.Context) {
        if (dynamic && android.os.Build.VERSION.SDK_INT >= 31) {
            dynDark = androidx.compose.material3.dynamicDarkColorScheme(ctx)
            dynLight = androidx.compose.material3.dynamicLightColorScheme(ctx)
        } else { dynDark = null; dynLight = null }
    }
}

private fun pick(dark: Long, light: Long) = if (ThemeState.light) Color(light) else Color(dark)
private inline fun dynOr(f: (androidx.compose.material3.ColorScheme) -> Color, dark: Long, light: Long): Color =
    ThemeState.dyn?.let(f) ?: pick(dark, light)

val Bg: Color get() = dynOr({ if (ThemeState.light) it.surfaceContainer else it.surfaceContainerLowest }, 0xFF000000, 0xFFF3F4F6)
val CardBg: Color get() = dynOr({ if (ThemeState.light) it.surfaceContainerLowest else it.surfaceContainer }, 0xFF121418, 0xFFFFFFFF)
val CardBg2: Color get() = dynOr({ it.surfaceContainerHigh }, 0xFF1B1E23, 0xFFECEEF2)
val Track: Color get() = dynOr({ it.surfaceContainerHighest }, 0xFF262A30, 0xFFDFE2E7)
val TextPrimary: Color get() = dynOr({ it.onSurface }, 0xFFFFFFFF, 0xFF12151A)
val TextSecondary: Color get() = dynOr({ it.onSurfaceVariant }, 0xFF8B929C, 0xFF6A717C)
/** Schrift auf einer Fläche in TextPrimary (z. B. weiße Knöpfe im dunklen Design). */
val OnText: Color get() = dynOr({ it.surface }, 0xFF000000, 0xFFFFFFFF)
/** Kleine Überschriften: grau, mit Material You in der Farbe des Hintergrundbilds. */
val CapsColor: Color get() = ThemeState.dyn?.primary ?: TextSecondary
/** Akzentfarbe für Ladebalken, Links und Auswahl: Grün oder die Farbe vom Hintergrundbild. */
val Accent: Color get() = ThemeState.dyn?.primary ?: RecGreen

val RecGreen: Color get() = pick(0xFF1ED67A, 0xFF0EA85C)
val RecYellow: Color get() = pick(0xFFFFC53D, 0xFFC98A00)
val RecRed: Color get() = pick(0xFFFF4D57, 0xFFE5383B)
val SleepPurple: Color get() = pick(0xFF8E7DFF, 0xFF6D5CE7)
val LoadBlue: Color get() = pick(0xFF3D8BFF, 0xFF2563EB)
val Teal: Color get() = pick(0xFF19C3B1, 0xFF0F9C8E)

// Alte Namen, weiter genutzt
val GoodGreen: Color get() = RecGreen
val WarnAmber: Color get() = RecYellow
val BadRed: Color get() = RecRed
val CalmBlue: Color get() = LoadBlue

fun recoveryColor(score: Double?) = when {
    score == null -> TextSecondary
    score >= 67 -> RecGreen
    score >= 34 -> RecYellow
    else -> RecRed
}

@Composable
fun AthleteTheme(content: @Composable () -> Unit) {
    val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
    androidx.compose.runtime.SideEffect { ThemeState.systemDark = sysDark }
    val light = ThemeState.light
    val scheme = ThemeState.dyn?.copy(
        background = Bg, surface = Bg, surfaceVariant = CardBg, onSurface = TextPrimary, onBackground = TextPrimary,
        onSurfaceVariant = TextSecondary, outlineVariant = Track, secondaryContainer = CardBg2,
        surfaceContainer = CardBg, surfaceContainerHigh = CardBg2,
    ) ?: if (light) androidx.compose.material3.lightColorScheme(
        primary = RecGreen, onPrimary = Color.White, secondary = LoadBlue,
        background = Bg, surface = Bg, surfaceVariant = CardBg, onSurface = TextPrimary,
        onSurfaceVariant = TextSecondary, outlineVariant = Track, secondaryContainer = CardBg2,
        surfaceContainer = CardBg, surfaceContainerHigh = CardBg2, onBackground = TextPrimary,
    ) else darkColorScheme(
        primary = RecGreen, onPrimary = Color.Black, secondary = LoadBlue,
        background = Bg, surface = Bg, surfaceVariant = CardBg, onSurface = TextPrimary,
        onSurfaceVariant = TextSecondary, outlineVariant = Track, secondaryContainer = CardBg2,
        surfaceContainer = CardBg, surfaceContainerHigh = CardBg2,
    )
    // Statusleiste: dunkle Symbole im hellen Design
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

// ---------- Bausteine ----------

/** Bereiche der App mit fester Farbe und Symbol – damit man auf einen Blick sieht, wo man ist. */
enum class Area(val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    RECOVERY(androidx.compose.material.icons.Icons.Filled.Bedtime),
    TRAINING(androidx.compose.material.icons.Icons.Filled.Bolt),
    NUTRITION(androidx.compose.material.icons.Icons.Filled.Restaurant),
    GOALS(androidx.compose.material.icons.Icons.Filled.EmojiEvents),
    ;
    val color: Color get() = when (this) {
        RECOVERY -> SleepPurple
        TRAINING -> LoadBlue
        NUTRITION -> pick(0xFFFF9F43, 0xFFE07B00)
        GOALS -> RecYellow
    }
}

/** Kleine Überschrift in Großbuchstaben mit Sperrung. */
@Composable
fun Caps(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = CapsColor,
    info: Info? = null,
    infoExtra: String? = null,
    area: Area? = null,
) {
    val style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
    if (area != null) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Icon(area.icon, null, tint = area.color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            FitText(text.uppercase(), style, area.color, Modifier.weight(1f, fill = false))
            if (info != null) InfoIcon(info, infoExtra, size = 12)
        }
    } else if (info == null) {
        // einzeilig, bei großer Systemschrift lieber kleiner als mitten im Wort umbrochen
        FitText(text.uppercase(), style, color, modifier)
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            FitText(text.uppercase(), style, color, Modifier.weight(1f, fill = false))
            InfoIcon(info, infoExtra, size = 12)
        }
    }
}

/**
 * Einzeilige Schrift, die bei großer Systemschrift schrittweise kleiner wird, statt umzubrechen
 * oder mit Nachbarn zu überlappen (höchstens bis 50 %).
 */
@Composable
fun FitText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    // Vorab messen statt nach dem ersten Zeichnen nachzuregeln: kein Flackern, kein halb abgeschnittenes Wort
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val max = constraints.maxWidth
        fun scaled(f: Float) = style.copy(
            // Nur skalieren, was gesetzt ist – sonst Absturz bei Schriften ohne Zeichenabstand
            fontSize = if (style.fontSize.isSpecified) style.fontSize * f else style.fontSize,
            letterSpacing = if (style.letterSpacing.isSpecified) style.letterSpacing * f else style.letterSpacing)
        val fitted = remember(text, style, max) {
            if (max == androidx.compose.ui.unit.Constraints.Infinity) style
            else generateSequence(1f) { it - 0.05f }.takeWhile { it >= 0.5f }
                .firstOrNull { measurer.measure(text, scaled(it), maxLines = 1, softWrap = false).size.width <= max }
                ?.let { scaled(it) } ?: scaled(0.5f)
        }
        Text(text, color = color, maxLines = 1, softWrap = false, style = fitted)
    }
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
    val anim = remember { androidx.compose.animation.core.Animatable(if (Motion.enabled) 0f else progress.coerceIn(0f, 1f)) }
    LaunchedEffect(progress) {
        if (Motion.enabled) anim.animateTo(progress.coerceIn(0f, 1f), androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        else anim.snapTo(progress.coerceIn(0f, 1f))
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(stroke / 2)) {
            val s = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
            drawArc(Track, startAngle = 135f, sweepAngle = 270f, useCenter = false, style = s)
            val p = anim.value
            if (p > 0f) drawArc(color, startAngle = 135f, sweepAngle = 270f * p, useCenter = false, style = s)
        }
        center()
    }
}

/** Ring mit großer Zahl und Beschriftung darunter. */
@Composable
fun DialStat(
    label: String, value: String, unit: String?, progress: Float, color: Color, size: Dp, modifier: Modifier = Modifier,
    info: Info? = null, infoExtra: String? = null, orb: Boolean = false,
) {
    var show by remember { mutableStateOf(false) }
    if (show && info != null) InfoDialog(info, infoExtra) { show = false }
    Column(
        // breit genug für die Beschriftung (Sperrschrift + Info-Symbol), auch wenn sie breiter ist als der Kreis
        modifier.widthIn(min = minOf(maxOf(size, (label.length * 8.6 + if (info != null) 20 else 4).dp), 132.dp))
            .then(if (info != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable { show = true } else Modifier)
            // Vorlesetext für TalkBack: Wert, Einheit und eine kurze Einordnung
            .semantics(mergeDescendants = true) {
                val u = when (unit) { "%" -> t(" Prozent", " percent"); null -> ""; else -> " $unit" }
                val rating = when {
                    progress >= 0.67f -> t("gut", "good"); progress >= 0.34f -> t("mittel", "moderate"); else -> t("niedrig", "low")
                }
                contentDescription = "$label $value$u, $rating" + if (info != null) t(". Doppeltippen für eine Erklärung.", ". Double-tap for an explanation.") else ""
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val number: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedNumber(
                    value, color = TextPrimary, fontSize = if (size > 120.dp) 50.sp else if (orb) (if (size > 100.dp) 40.sp else 32.sp) else 30.sp,
                )
                if (unit != null) Text(unit, color = if (orb) TextPrimary.copy(alpha = 0.75f) else TextSecondary, fontSize = if (size > 120.dp) 16.sp else 12.sp, modifier = Modifier.padding(bottom = 4.dp, start = 1.dp))
            }
        }
        if (orb) LiquidOrb(progress, color, size) { number() }
        else Ring(progress, color, size, stroke = if (size > 120.dp) 12.dp else 8.dp) { number() }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Kurze Beschriftung unter der Kugel: wächst mit der Systemschrift nur bis 110 %, damit sie neben die Nachbarn passt
            val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val k = if (fs > 1.1f) 1.1f / fs else 1f
            FitText(label.uppercase(), TextStyle(fontSize = 11.sp * k, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp * k), color, Modifier.weight(1f, fill = false))
            if (info != null) {
                Spacer(Modifier.width(3.dp))
                Icon(androidx.compose.material.icons.Icons.Outlined.Info, null, tint = color.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
            }
        }
    }
}

@Composable
fun Metric(
    label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, color: Color? = null, size: Int = 24,
    info: Info? = null, infoExtra: String? = null,
) {
    Column(modifier) {
        Caps(label, info = info, infoExtra = infoExtra)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = (size * 1.18f).sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold,
            color = color ?: TextPrimary, maxLines = 1, softWrap = false)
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
    if (Math.abs(d) < 0.5 * Math.pow(10.0, -decimals.toDouble())) return t("= Ø ${baseline.fmt(decimals)}", "= avg ${baseline.fmt(decimals)}") to TextSecondary
    val good = (d > 0) == higherIsBetter
    val arrow = if (d > 0) "▲" else "▼"
    return t("$arrow ${Math.abs(d).fmt(decimals)} ggü. Ø ${baseline.fmt(decimals)}", "$arrow ${Math.abs(d).fmt(decimals)} vs. avg ${baseline.fmt(decimals)}") to (if (good) RecGreen else RecRed)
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
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        modifier = modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun ChipRow(options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, l) ->
            FilterChip(
                selected = selected == v,
                onClick = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onSelect(v) },
                label = { Text(l) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = CardBg, labelColor = TextSecondary,
                    selectedContainerColor = TextPrimary, selectedLabelColor = OnText,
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
            EmptyState(androidx.compose.material.icons.Icons.Filled.Key, t("Noch nicht verbunden", "Not connected yet"),
                t("Trag deinen athletedata-API-Key in den Einstellungen (Zahnrad oben rechts) ein.", "Enter your athletedata API key in Settings (gear icon, top right)."))
        }
        Load.Loading -> Skeleton(modifier)
        is Load.Error -> Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            ErrorState(state.message, onRetry)
        }
        is Load.Ok -> PullRefresh(state.refreshing, onRetry, modifier) {
            content(state.value)
        }
    }
}

/** Fehlertext für Menschen: Art des Problems + was man tun kann; die technische Meldung nur auf Wunsch. */
object Problem {
    enum class Kind { OFFLINE, AUTH, SERVER, OTHER }
    fun kind(msg: String): Kind {
        val m = msg.lowercase()
        return when {
            listOf("unknownhost", "unable to resolve", "failed to connect", "timeout", "timed out", "network", "connection reset", "socket").any { it in m } -> Kind.OFFLINE
            listOf("401", "403", "unauthorized", "forbidden", "api key", "api-key", "invalid key").any { it in m } -> Kind.AUTH
            listOf("500", "502", "503", "504", "internal server", "bad gateway", "unavailable").any { it in m } -> Kind.SERVER
            else -> Kind.OTHER
        }
    }
    fun title(k: Kind) = when (k) {
        Kind.OFFLINE -> t("Keine Verbindung", "No connection")
        Kind.AUTH -> t("API-Key prüfen", "Check your API key")
        Kind.SERVER -> t("athletedata antwortet gerade nicht", "athletedata isn't responding")
        Kind.OTHER -> t("Das hat nicht geklappt", "That didn't work")
    }
    fun hint(k: Kind) = when (k) {
        Kind.OFFLINE -> t("Prüf WLAN oder mobile Daten und versuch es noch einmal.", "Check Wi-Fi or mobile data and try again.")
        Kind.AUTH -> t("Der Key wurde nicht angenommen. Trag ihn in den Einstellungen neu ein.", "The key was not accepted. Enter it again in Settings.")
        Kind.SERVER -> t("Meist ist das nach ein paar Minuten vorbei.", "This usually clears up within a few minutes.")
        Kind.OTHER -> t("Versuch es noch einmal. Hilft das nicht, schick uns die Details über „Feedback“ in den Einstellungen.",
            "Try again. If that doesn't help, send us the details via “Feedback” in Settings.")
    }
    fun icon(k: Kind) = when (k) {
        Kind.OFFLINE -> androidx.compose.material.icons.Icons.Filled.CloudOff
        Kind.AUTH -> androidx.compose.material.icons.Icons.Filled.Key
        Kind.SERVER -> androidx.compose.material.icons.Icons.Filled.Schedule
        Kind.OTHER -> androidx.compose.material.icons.Icons.Filled.ErrorOutline
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    val k = Problem.kind(message)
    var details by remember { mutableStateOf(false) }
    EmptyState(Problem.icon(k), Problem.title(k), Problem.hint(k), color = if (k == Problem.Kind.OTHER) RecRed else RecYellow,
        action = t("Erneut versuchen", "Try again") to onRetry) {
        Text(if (details) t("Details ausblenden", "Hide details") else t("Details", "Details"), color = TextSecondary, fontSize = 12.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { details = !details }.padding(horizontal = 10.dp, vertical = 6.dp))
        if (details) Text(message.take(600), color = TextSecondary, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/**
 * Einheitlicher leerer Zustand: Symbol im getönten Kreis, kurze Überschrift, Erklärung und optional ein Knopf.
 * Ersetzt die früheren grauen Einzelsätze.
 */
@Composable
fun EmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String,
    modifier: Modifier = Modifier, color: Color = Accent, action: Pair<String, () -> Unit>? = null,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        action?.let { (label, go) ->
            Spacer(Modifier.height(14.dp))
            Button(onClick = go, colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText)) { Text(label) }
        }
        Spacer(Modifier.height(4.dp))
        extra()
    }
}

/** Leerer Zustand als eigene Karte. */
@Composable
fun EmptyCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, action: Pair<String, () -> Unit>? = null) =
    DarkCard { EmptyState(icon, title, text, action = action) }

/** Laufende grüne Leiste statt drehendem Kreis – überall, wo die App lädt. */
@Composable
fun LoadingBar(modifier: Modifier = Modifier, color: Color = Accent, height: androidx.compose.ui.unit.Dp = 3.dp) {
    // Ohne Animationen (Bedienungshilfen, Vorschaubilder): ruhender Balken statt endloser Bewegung
    if (!Motion.enabled) {
        Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50))) {
            Box(Modifier.fillMaxWidth(0.4f).height(height).align(Alignment.Center).clip(RoundedCornerShape(50)).background(color))
        }
        return
    }
    androidx.compose.material3.LinearProgressIndicator(
        color = color, trackColor = Color.Transparent,
        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round, gapSize = 0.dp,
        modifier = modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)),
    )
}

/**
 * Zum Aktualisieren nach unten ziehen. Beim Ziehen wächst eine grüne Linie von der Mitte aus,
 * beim Laden läuft sie oben durch – kein drehender Kreis.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PullRefresh(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) { if (!refreshing) pulled = false }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val state = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = pulled && refreshing,
        onRefresh = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            pulled = true; onRefresh()
        },
        state = state,
        modifier = modifier.fillMaxSize(),
        indicator = {
            if (refreshing) LoadingBar(Modifier.align(Alignment.TopCenter))
            else {
                val f = state.distanceFraction.coerceIn(0f, 1f)
                if (f > 0f) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth(f).height(3.dp).clip(RoundedCornerShape(50))
                    .background(Accent.copy(alpha = 0.35f + 0.65f * f)))
            }
        },
    ) {
        content()
    }
}

/** Schimmernde Platzhalter-Karten während des ersten Ladens. */
@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        -1f, 2f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1300, easing = androidx.compose.animation.core.LinearEasing)),
        label = "x",
    )
    val brush = androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(CardBg, CardBg2, CardBg),
        start = androidx.compose.ui.geometry.Offset(x * 1000f, 0f),
        end = androidx.compose.ui.geometry.Offset(x * 1000f + 600f, 300f),
    )
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(190.dp, 120.dp, 220.dp, 140.dp).forEach { h ->
            Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(20.dp)).background(brush))
        }
    }
}

/** Animationen global ein-/ausschalten (für Tests aus). */
object Motion { @Volatile var enabled = true }

/** Sportliche, schmale Schrift für große Zahlen (Barlow Condensed, SIL Open Font License). */
val NumberFont = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(health.athletedata.app.R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(health.athletedata.app.R.font.barlow_condensed_bold, FontWeight.Bold),
    androidx.compose.ui.text.font.Font(health.athletedata.app.R.font.barlow_condensed_bold, FontWeight.Black),
)

/** Zahl, die beim ersten Anzeigen hochzählt ("83", "+11", "6:57" bleibt Text). */
@Composable
fun AnimatedNumber(value: String, color: Color, fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier) {
    val m = Regex("^([+−-]?)(\\d+)$").find(value)
    if (m == null || !Motion.enabled) {
        Text(value, color = color, fontSize = fontSize, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = modifier)
        return
    }
    val target = m.groupValues[2].toInt()
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) { anim.animateTo(target.toFloat(), androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    Text(m.groupValues[1] + anim.value.toInt(), color = color, fontSize = fontSize, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = modifier)
}

/** Fortschritt der Zurück-Geste (0..1), den [SlideNav] an die offene Detailseite weitergibt. */
val LocalBackProgress = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableFloatState?> { null }

/**
 * Zurück auf einer Detailseite – mit Vorschau-Geste (Android 14+): Beim Wischen vom Rand wird die Seite kleiner
 * und rundet ihre Ecken ab, loslassen schließt sie, zurückziehen bricht ab. Ältere Android-Versionen: normales Zurück.
 */
@Composable
fun DetailBack(enabled: Boolean = true, onBack: () -> Unit) {
    val progress = LocalBackProgress.current
    val current = androidx.compose.runtime.rememberUpdatedState(onBack)
    androidx.activity.compose.PredictiveBackHandler(enabled) { events ->
        try {
            events.collect { progress?.floatValue = it.progress.coerceAtLeast(0.001f) }
            current.value()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            progress?.floatValue = 0f
            throw e
        }
    }
}

/** Seite während der Zurück-Geste: etwas kleiner, mit runden Ecken. */
fun Modifier.backPreview(p: Float): Modifier = if (p <= 0f) this else graphicsLayer {
    val e = androidx.compose.animation.core.FastOutSlowInEasing.transform(p.coerceIn(0f, 1f))
    scaleX = 1f - 0.1f * e; scaleY = 1f - 0.1f * e
    shape = RoundedCornerShape((32 * e).dp); clip = true
}

/** Weicher Übergang beim Öffnen/Schließen von Detailseiten. */
@Composable
fun <K> SlideNav(key: K, content: @Composable (K) -> Unit) {
    val back = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // Nach dem Schließen per Geste: erst nach dem Ausblenden zurücksetzen, sonst springt die Seite kurz auf volle Größe
    LaunchedEffect(key) { if (back.floatValue > 0f) { kotlinx.coroutines.delay(300); back.floatValue = 0f } }
    androidx.compose.animation.AnimatedContent(
        targetState = key,
        // Während der Geste liegt hinter der verkleinerten Seite eine etwas hellere Fläche
        modifier = Modifier.background(if (back.floatValue > 0f) CardBg2 else Bg),
        transitionSpec = {
            if (!Motion.enabled) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else if (back.floatValue > 0f)
                // Geste: die verkleinerte Seite blendet aus, die Seite darunter blendet ein
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) togetherWith
                    (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)) + androidx.compose.animation.scaleOut(targetScale = 0.85f))
            else if (targetState != null && initialState == null)
                (androidx.compose.animation.slideInHorizontally { it / 3 } + androidx.compose.animation.fadeIn()) togetherWith androidx.compose.animation.fadeOut()
            else (androidx.compose.animation.slideInHorizontally { -it / 3 } + androidx.compose.animation.fadeIn()) togetherWith
                (androidx.compose.animation.slideOutHorizontally { it / 3 } + androidx.compose.animation.fadeOut())
        },
        label = "nav",
    ) { k ->
        if (k == null) content(k)
        else androidx.compose.runtime.CompositionLocalProvider(LocalBackProgress provides back) {
            Box(Modifier.fillMaxSize().backPreview(back.floatValue).background(Bg)) { content(k) }
        }
    }
}

// ---------- JSON-Helfer ----------

fun JSONObject?.num(key: String): Double? =
    this?.takeIf { it.has(key) && !it.isNull(key) }?.optDouble(key)?.takeIf { !it.isNaN() }

fun JSONObject?.str(key: String): String? =
    this?.takeIf { it.has(key) && !it.isNull(key) }?.optString(key)?.takeIf { it.isNotBlank() }

fun Double?.fmt(decimals: Int = 0): String = when {
    this == null -> "–"
    decimals == 0 -> Math.round(this).toString()
    else -> String.format(health.athletedata.app.I18n.locale, "%.${decimals}f", this)
}

fun minutesToHm(min: Double?): String {
    if (min == null) return "–"
    val m = Math.round(min).toInt()
    return "${m / 60}:${"%02d".format(m % 60)}"
}

private val weekdaysDe = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
private val weekdaysEn = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val monthsDe = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")
private val monthsEn = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val weekdays get() = if (health.athletedata.app.I18n.en) weekdaysEn else weekdaysDe
private val months get() = if (health.athletedata.app.I18n.en) monthsEn else monthsDe

/** "2026-11-27" → "Fr, 27. Nov" */
fun prettyDate(iso: String?): String {
    if (iso == null) return ""
    return runCatching {
        val d = java.time.LocalDate.parse(iso.take(10))
        if (health.athletedata.app.I18n.en) "${weekdays[d.dayOfWeek.value - 1]}, ${d.dayOfMonth} ${months[d.monthValue - 1]}"
        else "${weekdays[d.dayOfWeek.value - 1]}, ${d.dayOfMonth}. ${months[d.monthValue - 1]}"
    }.getOrDefault(iso)
}

fun shortWeekday(iso: String?): String = runCatching {
    weekdays[java.time.LocalDate.parse(iso!!.take(10)).dayOfWeek.value - 1]
}.getOrDefault("")

// ---------- Sportarten ----------

data class SportStyle(val nameDe: String, val color: Color, val icon: ImageVector, val nameEn: String = nameDe) {
    val name: String get() = health.athletedata.app.t(nameDe, nameEn)
}

private val sportStyles = mapOf(
    "ride" to SportStyle("Radfahren", nameEn = "Cycling", color = Teal, icon = Icons.Filled.DirectionsBike),
    "run" to SportStyle("Laufen", nameEn = "Running", color = Color(0xFFFF8A3D), icon = Icons.Filled.DirectionsRun),
    "swim" to SportStyle("Schwimmen", nameEn = "Swimming", color = LoadBlue, icon = Icons.Filled.Pool),
    "strength" to SportStyle("Kraft", nameEn = "Strength", color = Color(0xFFB07CFF), icon = Icons.Filled.FitnessCenter),
    "walk" to SportStyle("Gehen", nameEn = "Walking", color = Color(0xFF9BD34C), icon = Icons.Filled.DirectionsWalk),
    "hike" to SportStyle("Wandern", nameEn = "Hiking", color = Color(0xFF9BD34C), icon = Icons.Filled.DirectionsWalk),
    "row" to SportStyle("Rudern", nameEn = "Rowing", color = Color(0xFFFF5CA8), icon = Icons.Filled.Rowing),
    "rest" to SportStyle("Ruhetag", nameEn = "Rest day", color = TextSecondary, icon = Icons.Filled.Hotel),
)

fun sport(s: String): SportStyle = sportStyles[s.lowercase()] ?: SportStyle(s, TextSecondary, Icons.Filled.SportsScore)

/** "1h12m00s" → Minuten */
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
    /** Werte über den Punkten – bei vielen Punkten nur der letzte, sonst wird es unlesbar. */
    showValues: Boolean = values.size <= 16,
) {
    val present = values.filterNotNull()
    if (present.isEmpty()) {
        Text(t("Keine Werte im Zeitraum.", "No values in this period."), color = TextSecondary, fontSize = 13.sp)
        return
    }
    val all = present + listOfNotNull(reference)
    var lo = all.min(); var hi = all.max()
    if (hi - lo < 1e-6) { lo -= 1; hi += 1 }
    val pad = (hi - lo) * 0.18
    lo -= pad; hi += pad
    val n = values.size
    // Vorlesetext: Verlauf in einem Satz statt einzelner Punkte
    val desc = run {
        val first = present.first(); val last = present.last()
        t("Verlauf über ${n} Werte: von ${format(first)} auf ${format(last)}, höchster Wert ${format(present.max())}, niedrigster ${format(present.min())}.",
            "Trend over ${n} values: from ${format(first)} to ${format(last)}, highest ${format(present.max())}, lowest ${format(present.min())}.")
    }

    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = desc }) {
        // Werte über den Punkten
        Row(Modifier.fillMaxWidth()) {
            values.forEachIndexed { i, v ->
                Text(
                    if (showValues || i == n - 1) v?.let(format) ?: "" else "",
                    color = if (i == n - 1) TextPrimary else TextSecondary,
                    fontSize = 11.sp, fontWeight = if (i == n - 1) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).wrapContentWidth(unbounded = true),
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
                // Beschriftung darf breiter als die Spalte sein (bei vielen Punkten), aber nie umbrechen
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        l, color = if (i == n - 1) TextPrimary else TextSecondary, fontSize = 11.sp,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.wrapContentWidth(unbounded = true),
                    )
                }
            }
        }
        if (reference != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("- - -", color = TextSecondary, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                Text(t("Dein Durchschnitt (${format(reference)})", "Your average (${format(reference)})"), color = TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

// ---------- Uhrzeit frei wählen ----------

/** Zeigt eine Uhrzeit als antippbaren Chip; ein Tipp öffnet die Eingabe für eine frei wählbare Uhrzeit. */
@Composable
fun TimeChoice(label: String, time: java.time.LocalTime, modifier: Modifier = Modifier, onPick: (java.time.LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
        Text("${time.hour}:${"%02d".format(time.minute)}  ✎", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(CardBg2).clickable { open = true }
                .semantics { contentDescription = t("$label ${time.hour}:${"%02d".format(time.minute)}, ändern", "$label ${time.hour}:${"%02d".format(time.minute)}, change") }
                .padding(horizontal = 12.dp, vertical = 7.dp))
    }
    if (open) TimePickerDialog(label, time, { open = false }) { onPick(it); open = false }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(title: String, time: java.time.LocalTime, onDismiss: () -> Unit, onPick: (java.time.LocalTime) -> Unit) {
    val state = androidx.compose.material3.rememberTimePickerState(time.hour, time.minute, is24Hour = true)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(CardBg).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
            androidx.compose.material3.TimeInput(state, colors = androidx.compose.material3.TimePickerDefaults.colors(
                timeSelectorSelectedContainerColor = RecGreen.copy(alpha = 0.25f), timeSelectorSelectedContentColor = TextPrimary,
                timeSelectorUnselectedContainerColor = CardBg2, timeSelectorUnselectedContentColor = TextPrimary))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                androidx.compose.material3.TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
                androidx.compose.material3.TextButton(onClick = { onPick(java.time.LocalTime.of(state.hour, state.minute)) }) {
                    Text(t("Übernehmen", "Apply"), color = RecGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
