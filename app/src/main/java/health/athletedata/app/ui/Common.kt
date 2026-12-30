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
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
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
    MaterialTheme(colorScheme = scheme) {
        // Ziffern mit fester Breite: Zahlen springen beim Hochzählen nicht, Spalten stehen bündig
        androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.LocalTextStyle.current.copy(fontFeatureSettings = "tnum"), content)
    }
}

// ---------- Design-Regeln ----------

/**
 * Feste Schriftstufen. Jede Schriftgröße der App kommt von hier – so wirken alle Seiten wie aus einem Guss.
 * Ausnahme: sehr große Zahlen in Ringen und Rückblicken.
 */
object TextSize {
    /** Achsen, Kleingedrucktes, Überschriften in Großbuchstaben */
    val Label = 11.sp
    /** Zweite Zeilen, Quellen, Hinweise */
    val Caption = 12.sp
    /** Text in Karten */
    val Footnote = 13.sp
    /** Listentitel, Fließtext, Knöpfe */
    val Body = 15.sp
    /** Hervorgehobene Zeilen */
    val Headline = 17.sp
    /** Kartentitel, Werte */
    val Title = 20.sp
    /** Große Titel und Werte */
    val Title1 = 26.sp
    /** Seitentitel, große Zahlen */
    val Display = 34.sp
}

/** Feste Eckenrundungen: Balken, Kacheln und Knöpfe, Karten, Blätter. */
object Corner {
    val Bar = 4.dp
    val Tile = 12.dp
    val Card = 20.dp
    val Sheet = 28.dp
}

/**
 * Kartenfläche mit Tiefe: im Dunkeln eine hauchdünne helle Kante und ein leichter Verlauf von oben,
 * im Hellen ein weicher Schatten – statt flach auf dem Hintergrund zu liegen.
 */
fun Modifier.card(color: Color = CardBg, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(Corner.Card)): Modifier =
    if (ThemeState.light) this
        .shadow(3.dp, shape, clip = false, ambientColor = Color(0x14000000), spotColor = Color(0x22000000))
        .clip(shape).background(color)
        .border(1.dp, Color(0x0A000000), shape)
    else this.clip(shape)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(color, Color.White, 0.035f), color)))
        .border(1.dp, Color.White.copy(alpha = 0.07f), shape)

// ---------- Knöpfe: genau zwei Sorten, überall gleich ----------

/** Hauptknopf: gefüllt, 48 dp hoch, Kachel-Rundung. Farben nur ändern, wenn es etwas bedeutet. */
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") shape: androidx.compose.ui.graphics.Shape? = null,
    colors: androidx.compose.material3.ButtonColors? = null,
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) = Button(
    onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(Corner.Tile),
    colors = colors ?: ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText, disabledContainerColor = Track, disabledContentColor = TextSecondary),
    contentPadding = contentPadding,
) { androidx.compose.material3.ProvideTextStyle(ButtonText) { content() } }

/** Nebenknopf: dünner Rand, Schrift in Textfarbe, sonst wie [AppButton]. */
@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") shape: androidx.compose.ui.graphics.Shape? = null,
    colors: androidx.compose.material3.ButtonColors? = null,
    border: androidx.compose.foundation.BorderStroke? = null,
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) = androidx.compose.material3.OutlinedButton(
    onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(Corner.Tile),
    colors = colors ?: ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary, disabledContentColor = TextSecondary),
    border = border ?: androidx.compose.foundation.BorderStroke(1.dp, if (enabled) TextSecondary.copy(alpha = 0.45f) else Track),
    contentPadding = contentPadding,
) { androidx.compose.material3.ProvideTextStyle(ButtonText) { content() } }

private val ButtonText get() = TextStyle(fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")

// ---------- Symbole statt Emojis ----------

/** Alle Symbole, die früher Emojis waren – an einer Stelle, damit sie überall gleich aussehen. */
object Sym {
    val Warning get() = Icons.Filled.WarningAmber
    val Night get() = Icons.Filled.Bedtime
    val Watch get() = Icons.Filled.Watch
    val Holiday get() = Icons.Filled.BeachAccess
    val Report get() = Icons.Filled.Description
    val Calendar get() = Icons.Filled.CalendarMonth
    val Chart get() = Icons.Filled.BarChart
    val Sparkle get() = Icons.Filled.AutoAwesome
    val Drop get() = Icons.Filled.WaterDrop
    val Wind get() = Icons.Filled.Air
    val Clothes get() = Icons.Filled.Checkroom
    val Pool get() = Icons.Filled.Pool
    val Lab get() = Icons.Filled.Science
    val Fuel get() = Icons.Filled.Restaurant
    val Bug get() = Icons.Filled.BugReport
    val Idea get() = Icons.Filled.Lightbulb
    val Coffee get() = Icons.Filled.LocalCafe
    val Lock get() = Icons.Filled.Lock
    val Edit get() = Icons.Filled.Edit
    val Finish get() = Icons.Filled.SportsScore
    val Ride get() = Icons.Filled.DirectionsBike
    val Run get() = Icons.Filled.DirectionsRun
    val Language get() = Icons.Filled.Language
    val Palette get() = Icons.Filled.Palette
    val Tune get() = Icons.Filled.Tune
    val Gallery get() = Icons.Filled.PhotoLibrary
    val Simple get() = Icons.Filled.Visibility
    val Bell get() = Icons.Filled.Notifications
    val Key get() = Icons.Filled.Key
    val Sources get() = Icons.Filled.Sync
    val Backup get() = Icons.Filled.Backup
    val Hidden get() = Icons.Filled.VisibilityOff
    val Goal get() = Icons.Filled.EmojiEvents
    val Widget get() = Icons.Filled.Widgets
    val Tools get() = Icons.Filled.Build
    val Feedback get() = Icons.Filled.Feedback
    val Info get() = Icons.Filled.Info

    /** Meilensteine: Symbol und Farbe statt Emoji. */
    fun milestone(emoji: String): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> = when (emoji) {
        "⚡" -> Icons.Filled.Bolt to LoadBlue
        "🏅" -> Icons.Filled.MilitaryTech to RecYellow
        "🎯" -> Icons.Filled.TrackChanges to RecGreen
        "⏳" -> Icons.Filled.HourglassTop to SleepPurple
        else -> Icons.Filled.EmojiEvents to RecYellow
    }

    /** Notizen: Symbol und Farbe je Art. */
    fun note(kind: health.athletedata.app.Notes.Kind): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> = when (kind) {
        health.athletedata.app.Notes.Kind.PAIN -> Icons.Filled.Healing to RecRed
        health.athletedata.app.Notes.Kind.ILL -> Icons.Filled.Sick to RecYellow
        health.athletedata.app.Notes.Kind.TIRED -> Icons.Filled.BatteryAlert to SleepPurple
        health.athletedata.app.Notes.Kind.OTHER -> Icons.Filled.EditNote to TextSecondary
    }
}

/** Symbol in einem getönten Kreis – das Kartensymbol der App. */
@Composable
fun IconBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

/** Textzeile mit kleinem Symbol davor. */
@Composable
fun IconLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, color: Color,
    modifier: Modifier = Modifier, fontSize: androidx.compose.ui.unit.TextUnit = TextSize.Footnote,
    iconColor: Color = color, fontWeight: FontWeight? = null, lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
) {
    Row(modifier, verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = iconColor, modifier = Modifier.padding(top = 1.dp, end = 6.dp).size((fontSize.value + 3).dp))
        Text(text, color = color, fontSize = fontSize, fontWeight = fontWeight, lineHeight = lineHeight)
    }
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
    val style = TextStyle(fontSize = TextSize.Label, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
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
        modifier.fillMaxWidth().card().padding(padding),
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
            // runde Welle ohne Zuschneiden, sonst fehlen der Beschriftung die Ecken
            .then(if (info != null) Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(bounded = false, radius = size * 0.62f)) { show = true } else Modifier)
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
        // Das Glas der Kugel ist auch im hellen Design dunkel, die Zahl darin deshalb immer weiß
        val ink = if (orb) Color.White else TextPrimary
        val number: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedNumber(
                    value, color = ink, fontSize = if (size > 120.dp) 50.sp else if (orb) (if (size > 100.dp) 40.sp else 32.sp) else 30.sp,
                )
                if (unit != null) Text(unit, color = if (orb) ink.copy(alpha = 0.8f) else TextSecondary, fontSize = if (size > 120.dp) 16.sp else 12.sp, modifier = Modifier.padding(bottom = 4.dp, start = 1.dp))
            }
        }
        if (orb) LiquidOrb(progress, color, size) { number() }
        else Ring(progress, color, size, stroke = if (size > 120.dp) 12.dp else 8.dp) { number() }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Kurze Beschriftung unter der Kugel: wächst mit der Systemschrift nur bis 110 %, damit sie neben die Nachbarn passt
            val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val k = if (fs > 1.1f) 1.1f / fs else 1f
            FitText(label.uppercase(), TextStyle(fontSize = TextSize.Label * k, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp * k), color, Modifier.weight(1f, fill = false))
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
        if (sub != null) Text(sub, fontSize = TextSize.Caption, color = TextSecondary)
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
        Text(label, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
            if (compare != null) Text(compare, color = compareColor, fontSize = TextSize.Caption)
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
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Row(modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.padding(end = 4.dp).size(13.dp))
        Text(text, color = color, fontSize = TextSize.Caption, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Der eine Pfeil für „hier geht es weiter“. */
@Composable
fun Chevron(modifier: Modifier = Modifier) =
    Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = modifier.size(20.dp))

/**
 * Runde Leiste für Seiten: wechselt immer, was darunter steht (Fortschritt, Ernährung).
 * Zeitraum und Filter wählt man dagegen mit [ChipRow].
 */
@Composable
fun SegmentedTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(50)).background(CardBg).padding(4.dp)) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (sel) TextPrimary else Color.Transparent)
                .selectable(selected = sel, role = androidx.compose.ui.semantics.Role.Tab) {
                    if (!sel) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onSelect(i) }
                }
                .padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                FitText(label, TextStyle(fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold), if (sel) OnText else TextSecondary)
            }
        }
    }
}

/** Kleine Chips: wählen immer einen Zeitraum oder Filter. [inset] = 0, wenn die Seite schon einen Rand hat. */
@Composable
fun ChipRow(options: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, inset: Dp = 16.dp) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(modifier.padding(horizontal = inset, vertical = if (inset > 0.dp) 8.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        Text(if (details) t("Details ausblenden", "Hide details") else t("Details", "Details"), color = TextSecondary, fontSize = TextSize.Caption,
            modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable { details = !details }.padding(horizontal = 10.dp, vertical = 6.dp))
        if (details) Text(message.take(600), color = TextSecondary, fontSize = TextSize.Label, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
        Text(title, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        action?.let { (label, go) ->
            Spacer(Modifier.height(14.dp))
            AppButton(onClick = go, colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText)) { Text(label) }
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
        // Erst den großen Titel aufklappen, dann neu laden
        val header = LocalHeaderScroll.current
        if (header == null) content()
        else Box(Modifier.fillMaxSize().nestedScroll(header)) { content() }
    }
}

/** Schimmer-Verlauf für Platzhalter; ohne Animationen (Tests, „Bewegung reduzieren“) eine ruhige Fläche. */
@Composable
fun shimmerBrush(): androidx.compose.ui.graphics.Brush {
    val base = Track.copy(alpha = 0.55f)
    if (!Motion.enabled) return androidx.compose.ui.graphics.SolidColor(base)
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        -1f, 2f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1300, easing = androidx.compose.animation.core.LinearEasing)),
        label = "x",
    )
    return androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(base, Track, base),
        start = androidx.compose.ui.geometry.Offset(x * 1000f, 0f),
        end = androidx.compose.ui.geometry.Offset(x * 1000f + 600f, 300f),
    )
}

/** Platzhalter-Zeilen in der Form von Text, solange Inhalte laden – statt „wird geladen …“. */
@Composable
fun SkeletonLines(lines: Int = 2, modifier: Modifier = Modifier, brush: androidx.compose.ui.graphics.Brush = shimmerBrush()) {
    val label = t("Wird geladen", "Loading")
    Column(modifier.fillMaxWidth().semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        repeat(lines) { i ->
            Box(Modifier.fillMaxWidth(if (i == lines - 1 && lines > 1) 0.55f else 0.9f).height(12.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
        }
    }
}

/** Platzhalter für eine Zeile mit Symbol links (z. B. Einheit): Kreis, Titel, Untertitel. */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier, brush: androidx.compose.ui.graphics.Brush = shimmerBrush()) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(brush))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.fillMaxWidth(0.6f).height(13.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
            Box(Modifier.fillMaxWidth(0.4f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
        }
    }
}

/** Platzhalter-Karten während des ersten Ladens – in der Form echter Karten: Überschrift, große Zahl, Zeilen. */
@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val brush = shimmerBrush()
    val label = t("Wird geladen", "Loading")
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp).semantics { contentDescription = label },
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Karte 1: Ring links, Zahlen rechts (wie die Tagesantwort)
        Row(Modifier.fillMaxWidth().card().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(brush))
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth(0.35f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
                Box(Modifier.fillMaxWidth(0.7f).height(22.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
                Box(Modifier.fillMaxWidth(0.9f).height(12.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
            }
        }
        // Karte 2: drei Kennzahlen nebeneinander
        Column(Modifier.fillMaxWidth().card().padding(18.dp)) {
            Box(Modifier.fillMaxWidth(0.3f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(3) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth(0.8f).height(26.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
                        Box(Modifier.fillMaxWidth(0.5f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
                    }
                }
            }
        }
        // Karte 3: Liste mit Einheiten
        Column(Modifier.fillMaxWidth().card().padding(horizontal = 18.dp, vertical = 12.dp)) {
            Box(Modifier.padding(top = 6.dp, bottom = 4.dp).fillMaxWidth(0.4f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
            repeat(3) { SkeletonRow(brush = brush) }
        }
        // Karte 4: Diagramm
        Column(Modifier.fillMaxWidth().card().padding(18.dp)) {
            Box(Modifier.fillMaxWidth(0.3f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(brush))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().height(90.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                listOf(0.5f, 0.8f, 0.35f, 0.9f, 0.6f, 0.7f, 0.45f).forEach { f ->
                    Box(Modifier.weight(1f).fillMaxHeight(f).clip(RoundedCornerShape(Corner.Bar)).background(brush))
                }
            }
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

/** Bühne für gemeinsame Elemente (Symbol gleitet von der Liste in die Detailseite) – von [SlideNav] bereitgestellt. */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
val LocalSharedScope = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.animation.SharedTransitionScope?> { null }
val LocalNavScope = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.animation.AnimatedVisibilityScope?> { null }

/** Markiert ein Element, das beim Öffnen einer Detailseite an seine neue Stelle gleitet (gleicher [key] auf beiden Seiten). */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.shared(key: String?): Modifier {
    val s = LocalSharedScope.current
    val a = LocalNavScope.current
    if (key == null || s == null || a == null || !Motion.enabled) return this
    return with(s) { this@shared.sharedElement(rememberSharedContentState(key), a) }
}

/** Weg durch die Detailseiten: Tiefer hängt an, eine schon besuchte Seite wirft alles darüber weg. */
internal fun trail(old: List<String>, key: String): List<String> = old.indexOf(key).let { if (it >= 0) old.take(it + 1) else old + key }

/**
 * Weicher Übergang beim Öffnen/Schließen von Detailseiten. Die Seite darunter behält Scroll-Stelle, Suchtext und Filter;
 * erst wer sie selbst schließt, fängt dort beim nächsten Mal wieder oben an.
 */
@Composable
fun <K> SlideNav(key: K, open: Boolean = key != null, content: @Composable (K) -> Unit) {
    val back = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // Der App melden, ob eine Detailseite offen ist (dann ohne großen Titel)
    val detail = LocalDetailOpen.current
    androidx.compose.runtime.DisposableEffect(open, detail) { detail?.value = open; onDispose { detail?.value = false } }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    var path by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(listOf(key.toString())) }
    androidx.compose.runtime.SideEffect { trail(path, key.toString()).let { if (it != path) path = it } }
    // Nach dem Schließen per Geste: erst nach dem Ausblenden zurücksetzen, sonst springt die Seite kurz auf volle Größe
    LaunchedEffect(key) { if (back.floatValue > 0f) { kotlinx.coroutines.delay(300); back.floatValue = 0f } }
    @OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
    androidx.compose.animation.SharedTransitionLayout {
    val stage = this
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
        val id = k.toString()
        // Erst nach dem Ausblenden vergessen, und nur, wenn die Seite wirklich geschlossen ist
        androidx.compose.runtime.DisposableEffect(id) { onDispose { if (id !in path) pages.removeState(id) } }
        androidx.compose.runtime.CompositionLocalProvider(LocalSharedScope provides stage, LocalNavScope provides this) {
            pages.SaveableStateProvider(id) {
                if (k == null) content(k)
                else androidx.compose.runtime.CompositionLocalProvider(LocalBackProgress provides back) {
                    Box(Modifier.fillMaxSize().backPreview(back.floatValue).background(Bg)) { content(k) }
                }
            }
        }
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

/** „2026-12-05“ → „5.12.“ (mit [zeros] „05.12.“); leer bei allem, was kein Datum ist. */
fun dayMonth(date: String?, zeros: Boolean = false): String {
    val d = runCatching { java.time.LocalDate.parse(date.orEmpty().take(10)) }.getOrNull() ?: return ""
    return if (zeros) "%02d.%02d.".format(d.dayOfMonth, d.monthValue) else "${d.dayOfMonth}.${d.monthValue}."
}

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

/** Name, Zeichen und Farbe einer Sportart; die Farben sind dieselben gedeckten Töne wie auf den Postern. */
fun sport(s: String): SportStyle {
    val key = s.lowercase()
    val st = sportStyles[key] ?: return SportStyle(s, TextSecondary, Icons.Filled.SportsScore)
    return health.athletedata.app.Ramps.base(key, ThemeState.light)?.let { st.copy(color = Color(it)) } ?: st
}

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

/** Zahlen über den Punkten. Passen nicht alle nebeneinander, steht nur jede dritte (oder weniger) da, die hervorgehobene [strong] immer. */
@Composable
private fun PointValues(texts: List<String>, strong: Int) = androidx.compose.ui.layout.Layout({
    texts.forEachIndexed { i, x -> Text(x, color = if (i == strong) TextPrimary else TextSecondary, fontSize = TextSize.Label, fontWeight = if (i == strong) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false) }
}, Modifier.fillMaxWidth()) { ms, c ->
    val ps = ms.map { it.measure(androidx.compose.ui.unit.Constraints()) }; val gap = 5.dp.roundToPx(); val n = ps.size
    val col = c.maxWidth / n.coerceAtLeast(1).toFloat(); val need = (ps.maxOfOrNull { it.width } ?: 0) + gap
    val step = if (need <= col) 1 else maxOf(3, kotlin.math.ceil(need / col).toInt())
    layout(c.maxWidth, ps.maxOfOrNull { it.height } ?: 0) {
        fun x(i: Int) = (col * i + col / 2 - ps[i].width / 2).toInt()
        ps.indices.filter { it == strong || (n - 1 - it) % step == 0 && (step == 1 || strong !in ps.indices || x(it) + ps[it].width + gap <= x(strong) || x(strong) + ps[strong].width + gap <= x(it)) }
            .forEach { ps[it].place(x(it), 0) }
    }
}

/**
 * Liniendiagramm für einige Tage. [values] darf Lücken (null) haben.
 * [reference] zeichnet eine gestrichelte Linie, z. B. deinen 60-Tage-Durchschnitt.
 */
/**
 * Diagramm antippen oder mit dem Finger seitlich darüberfahren: meldet die Spalte (0 bis [n]−1).
 * Senkrechtes Wischen bleibt Scrollen der Seite. Nochmal auf dieselbe Spalte tippen hebt die Auswahl auf.
 */
fun Modifier.chartTouch(n: Int, selected: Int?, onSelect: (Int?) -> Unit): Modifier = if (n <= 0) this else this
    .pointerInput(n, selected) {
        detectTapGestures { o ->
            val i = (o.x / (size.width.toFloat() / n)).toInt().coerceIn(0, n - 1)
            onSelect(if (i == selected) null else i)
        }
    }
    .pointerInput(n) {
        fun idx(x: Float) = (x / (size.width.toFloat() / n)).toInt().coerceIn(0, n - 1)
        detectHorizontalDragGestures(
            onDragStart = { onSelect(idx(it.x)) },
        ) { change, _ -> change.consume(); onSelect(idx(change.position.x)) }
    }

/** Wert-Blase über einem Punkt: dunkle Pille mit Text, bleibt innerhalb des Diagramms. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.chartTip(
    layout: androidx.compose.ui.text.TextLayoutResult, x: Float, y: Float, bg: Color,
    /** Linker Rand, den die Blase nicht überdecken soll (z. B. die Achsenbeschriftung). */
    minLeft: Float = 0f,
) {
    val padX = 8.dp.toPx(); val padY = 4.dp.toPx()
    val w = layout.size.width + 2 * padX; val h = layout.size.height + 2 * padY
    val left = (x - w / 2).coerceIn(minLeft.coerceAtMost((size.width - w).coerceAtLeast(0f)), (size.width - w).coerceAtLeast(0f))
    val top = (y - h - 10.dp.toPx()).let { if (it < 0f) y + 10.dp.toPx() else it }
    drawRoundRect(bg, androidx.compose.ui.geometry.Offset(left, top), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(h / 2))
    drawText(layout, topLeft = androidx.compose.ui.geometry.Offset(left + padX, top + padY))
}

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
    /** Wunschbereich als blasses Band. */ band: Pair<Double, Double>? = null,
) {
    val present = values.filterNotNull()
    if (present.isEmpty()) {
        Text(t("Keine Werte im Zeitraum.", "No values in this period."), color = TextSecondary, fontSize = TextSize.Footnote)
        return
    }
    val all = present + listOfNotNull(reference, band?.first, band?.second)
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

    var sel by remember(values) { mutableStateOf<Int?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val tipStyle = TextStyle(color = OnText, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val tipBg = TextPrimary
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = desc }) {
        // Werte über den Punkten; ohne Wertezeile übernimmt beim Antippen die Blase
        PointValues(values.mapIndexed { i, v -> if (showValues || (sel == null && i == n - 1)) v?.let(format) ?: "" else "" }, sel ?: (n - 1))
        Spacer(Modifier.height(4.dp))
        Canvas(Modifier.fillMaxWidth().height(height).chartTouch(n, sel) { i ->
            if (i != sel && i != null) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            sel = i
        }) {
            val w = size.width; val h = size.height
            val step = w / n
            fun x(i: Int) = step * i + step / 2
            fun y(v: Double) = (h - ((v - lo) / (hi - lo) * h)).toFloat()

            band?.let { (a, b) -> drawRect(RecGreen.copy(alpha = 0.13f), androidx.compose.ui.geometry.Offset(0f, y(b)), androidx.compose.ui.geometry.Size(w, y(a) - y(b))) }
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
            // Angetippter Punkt: Linie, großer Punkt und Wert-Blase
            sel?.let { i -> values.getOrNull(i)?.let { v ->
                val p = androidx.compose.ui.geometry.Offset(x(i), y(v))
                drawLine(TextSecondary.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(p.x, 0f), androidx.compose.ui.geometry.Offset(p.x, h), strokeWidth = 1.dp.toPx())
                drawCircle(Bg, radius = 9.dp.toPx(), center = p)
                drawCircle(color, radius = 6.dp.toPx(), center = p)
                val text = listOfNotNull(labels.getOrNull(i)?.takeIf { it.isNotBlank() }, format(v)).joinToString(" · ")
                chartTip(measurer.measure(text, tipStyle), p.x, p.y, tipBg)
            } }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                // Beschriftung darf breiter als die Spalte sein (bei vielen Punkten), aber nie umbrechen
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        l, color = if (i == n - 1) TextPrimary else TextSecondary, fontSize = TextSize.Label,
                        maxLines = 1, softWrap = false,
                        modifier = Modifier.wrapContentWidth(unbounded = true),
                    )
                }
            }
        }
        if (reference != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("- - -", color = TextSecondary, fontSize = TextSize.Label)
                Spacer(Modifier.width(6.dp))
                Text(t("Dein Durchschnitt (${format(reference)})", "Your average (${format(reference)})"), color = TextSecondary, fontSize = TextSize.Label)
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
        Text(label, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(end = 8.dp))
        Row(Modifier.clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).clickable { open = true }
                .semantics(mergeDescendants = true) { contentDescription = t("$label ${time.hour}:${"%02d".format(time.minute)}, ändern", "$label ${time.hour}:${"%02d".format(time.minute)}, change") }
                .padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${time.hour}:${"%02d".format(time.minute)}", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Icon(Sym.Edit, null, tint = TextSecondary, modifier = Modifier.padding(start = 8.dp).size(14.dp))
        }
    }
    if (open) TimePickerDialog(label, time, { open = false }) { onPick(it); open = false }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(title: String, time: java.time.LocalTime, onDismiss: () -> Unit, onPick: (java.time.LocalTime) -> Unit) {
    val state = androidx.compose.material3.rememberTimePickerState(time.hour, time.minute, is24Hour = true)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(Corner.Sheet)).background(CardBg).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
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
