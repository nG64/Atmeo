package health.athletedata.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.onSizeChanged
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
@OptIn(ExperimentalFoundationApi::class)
object TourTargets {
    val rects = mutableStateMapOf<String, Rect>()
    val scrollers = mutableMapOf<String, BringIntoViewRequester>()
}

/** Markiert ein Element für die Tour auf „Heute“. Die Tour scrollt es bei Bedarf ins Bild. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tourTarget(key: String): Modifier {
    val req = remember { BringIntoViewRequester() }
    DisposableEffect(key) {
        TourTargets.scrollers[key] = req
        onDispose { TourTargets.scrollers.remove(key); TourTargets.rects.remove(key) }
    }
    return this.bringIntoViewRequester(req).onGloballyPositioned { TourTargets.rects[key] = it.boundsInRoot() }
}

/** Hinweise auf „Heute“ nach der Einrichtung. Fehlt ein Element, wird es übersprungen; das Element wird ins Bild gescrollt. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun TourOverlay(startDelayMs: Long = 700, onlyNew: Boolean = false, startAt: Int = 0, onDone: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val all = listOf(
        Triple("race", t("Dein Zielrennen", "Your goal race"), t("Countdown, Fitness und Phase – antippen öffnet die Saison mit Zielzeit und Verpflegung.", "Countdown, fitness and phase – tap to open the season with finish time and fueling.")),
        Triple("orbs", t("Die Kugeln", "The orbs"), t("Schlaf, Bereitschaft und Form. Je voller, desto besser – sie füllen sich jeden Morgen neu. Das kleine Symbol oben rechts zeigt stattdessen den Tagesring.", "Sleep, readiness and form. The fuller, the better – they refill every morning. The small icon at the top right shows the day ring instead.")),
        Triple("info", t("Das ⓘ", "The ⓘ"), t("Steht an jedem Wert. Antippen erklärt, was er bedeutet und wie er berechnet wird.", "Next to every value. Tap it to learn what it means and how it is calculated.")),
        Triple("nutrition", t("Ernährung im eigenen Tab", "Nutrition in its own tab"), t("In diesem Tab: Kalorien, Makros und Trinken für heute, deine Woche und der Trend. Mahlzeiten trägst du mit einem Tipp über Favoriten ein, Getränke mit typischen Mengen.",
            "In this tab: calories, macros and drinks for today, your week and the trend. Log meals with one tap via favourites, drinks with typical amounts.")),
        Triple("extra", t("Karten nur bei Bedarf", "Cards only when needed"), t("Manche Karten erscheinen nur, wenn es etwas zu sagen gibt: Warnungen, Infekt-Anzeichen, Rennwoche, Rückblick nach dem Rennen oder ein Vorschlag zum Tauschen der Einheit. Warnungen blendest du mit ✕ für den Tag aus.",
            "Some cards only appear when there is something to say: warnings, signs of infection, race week, a review after a race or a suggestion to swap your session. Dismiss warnings for the day with ✕.")),
    )
    val tips = if (onlyNew) all.takeLast(2) else all
    var i by remember { mutableStateOf(startAt) }
    // Kurz warten, bis „Heute“ geladen ist und die Elemente ihre Position haben
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(startDelayMs); ready = true }
    // „extra“ (Karten nur bei Bedarf) kommt immer – markiert, wenn gerade eine solche Karte da ist
    val visible = tips.filter { it.first == "extra" || TourTargets.rects[it.first] != null }
    if (!ready || visible.isEmpty()) return
    val idx = i.coerceAtMost(visible.size - 1)
    val (key, _, _) = visible[idx]
    // Element ins Bild scrollen (z. B. Ernährung weiter unten)
    LaunchedEffect(key) { TourTargets.scrollers[key]?.bringIntoView() }
    var tipH by remember { mutableStateOf(0) }
    val a by animateFloatAsState(1f, tween(350), label = "a")
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) {
        val screenH = constraints.maxHeight.toFloat()
        val r = TourTargets.rects[key]
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = a }) {
            drawRect(Color.Black.copy(alpha = 0.76f))
            val pad = 6.dp.toPx()
            if (r != null) drawRoundRect(Color.Transparent, r.topLeft.copy(r.left - pad, r.top - pad), r.size.copy(r.width + 2 * pad, r.height + 2 * pad),
                CornerRadius(18.dp.toPx()), blendMode = BlendMode.Clear)
        }
        // Hinweis unter oder über dem Element – je nachdem, wo Platz ist; ohne Element mittig
        val gap = with(density) { 14.dp.toPx() }
        val top = with(density) { 48.dp.toPx() }
        val bottom = screenH - with(density) { 96.dp.toPx() }
        val h = if (tipH > 0) tipH.toFloat() else with(density) { 190.dp.toPx() }
        val y = when {
            r == null -> (screenH - h) / 2f
            r.bottom + gap + h <= bottom -> r.bottom + gap
            r.top - gap - h >= top -> r.top - gap - h
            else -> bottom - h
        }.coerceIn(top, (bottom - h).coerceAtLeast(top))
        AnimatedContent(idx, Modifier.offset { IntOffset(0, y.roundToInt()) }.padding(horizontal = 16.dp).onSizeChanged { tipH = it.height },
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "tip") { shown ->
            // Beim Überblenden den Text der jeweiligen Seite zeigen, nicht zweimal den neuen
            val (_, title, body) = visible[shown.coerceAtMost(visible.size - 1)]
            val idx = shown
            Column(Modifier.readable(560.dp).fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(TextPrimary).padding(14.dp)) {
                Text("$title · ${idx + 1}/${visible.size}", color = OnText, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
                Text(body, color = OnText, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    AppButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (idx < visible.size - 1) i = idx + 1 else onDone()
                    }, shape = RoundedCornerShape(Corner.Tile), colors = ButtonDefaults.buttonColors(containerColor = OnText, contentColor = TextPrimary)) {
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
