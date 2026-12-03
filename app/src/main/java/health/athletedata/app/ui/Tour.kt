package health.athletedata.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.t
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Positionen der Elemente, die die Tour erklärt (in Fenster-Koordinaten). */
object TourTargets { val rects = mutableStateMapOf<String, Rect>() }

/** Markiert ein Element für die Tour auf „Heute“. */
fun Modifier.tourTarget(key: String) = onGloballyPositioned { TourTargets.rects[key] = it.boundsInRoot() }

/** Drei Hinweise auf „Heute“ nach der Einrichtung: Zielrennen, Kugeln, das ⓘ. Fehlt ein Element, wird es übersprungen. */
@Composable
fun TourOverlay(startDelayMs: Long = 700, onlyNew: Boolean = false, onDone: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val all = listOf(
        Triple("race", t("Dein Zielrennen", "Your goal race"), t("Countdown, Fitness und Phase – antippen öffnet die Saison mit Zielzeit und Verpflegung.", "Countdown, fitness and phase – tap to open the season with finish time and fueling.")),
        Triple("orbs", t("Die Kugeln", "The orbs"), t("Schlaf, Bereitschaft und Form. Je voller, desto besser – sie füllen sich jeden Morgen neu.", "Sleep, readiness and form. The fuller, the better – they refill every morning.")),
        Triple("info", t("Das ⓘ", "The ⓘ"), t("Steht an jedem Wert. Antippen erklärt, was er bedeutet und wie er berechnet wird.", "Next to every value. Tap it to learn what it means and how it is calculated.")),
        Triple("nutrition", t("Ernährung im eigenen Tab", "Nutrition in its own tab"), t("Kalorien, Makros und Trinken für heute, deine Woche und der Trend. Mahlzeiten trägst du mit einem Tipp über Favoriten ein, Getränke mit typischen Mengen.",
            "Calories, macros and drinks for today, your week and the trend. Log meals with one tap via favourites, drinks with typical amounts.")),
        Triple("", t("Karten nur bei Bedarf", "Cards only when needed"), t("Manche Karten erscheinen nur, wenn es etwas zu sagen gibt: Warnungen, Infekt-Anzeichen, Rennwoche, Rückblick nach dem Rennen oder ein Vorschlag zum Tauschen der Einheit. Warnungen blendest du mit ✕ für den Tag aus.",
            "Some cards only appear when there is something to say: warnings, signs of infection, race week, a review after a race or a suggestion to swap your session. Dismiss warnings for the day with ✕.")),
    )
    val tips = if (onlyNew) all.takeLast(2) else all
    var i by remember { mutableStateOf(0) }
    // Kurz warten, bis „Heute“ geladen ist und die Elemente ihre Position haben
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(startDelayMs); ready = true }
    val visible = tips.filter { it.first.isEmpty() || TourTargets.rects[it.first] != null }
    if (!ready || visible.isEmpty()) return
    val idx = i.coerceAtMost(visible.size - 1)
    val (key, title, body) = visible[idx]
    // Hinweis ohne Element: mittig, ohne Ausschnitt
    val r = TourTargets.rects[key] ?: with(density) { Rect(0f, 260.dp.toPx(), 0f, 260.dp.toPx()) }
    val a by animateFloatAsState(1f, tween(350), label = "a")
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = a }) {
            drawRect(Color.Black.copy(alpha = 0.76f))
            val pad = 6.dp.toPx()
            if (r.width > 0f) drawRoundRect(Color.Transparent, r.topLeft.copy(r.left - pad, r.top - pad), r.size.copy(r.width + 2 * pad, r.height + 2 * pad),
                CornerRadius(18.dp.toPx()), blendMode = BlendMode.Clear)
        }
        val below = r.bottom < with(density) { 520.dp.toPx() }
        val y = if (below) r.bottom + with(density) { 14.dp.toPx() } else r.top - with(density) { 170.dp.toPx() }
        AnimatedContent(idx, Modifier.offset { IntOffset(0, y.roundToInt()) }.padding(horizontal = 16.dp),
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "tip") { shown ->
            // Beim Überblenden den Text der jeweiligen Seite zeigen, nicht zweimal den neuen
            val (_, title, body) = visible[shown.coerceAtMost(visible.size - 1)]
            val idx = shown
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TextPrimary).padding(14.dp)) {
                Text("$title · ${idx + 1}/${visible.size}", color = OnText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(body, color = OnText, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Button(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (idx < visible.size - 1) i = idx + 1 else onDone()
                    }, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = OnText, contentColor = TextPrimary)) {
                        Text(if (idx < visible.size - 1) t("Weiter", "Next") else t("Verstanden", "Got it"), fontWeight = FontWeight.SemiBold)
                    }
                    if (idx < visible.size - 1) androidx.compose.material3.TextButton(onClick = onDone) {
                        Text(t("Überspringen", "Skip"), color = OnText.copy(alpha = 0.7f))
                    }
                }
            }
        }
    }
}
