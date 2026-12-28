package health.athletedata.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import health.athletedata.app.AllSessions
import health.athletedata.app.AppViewModel
import health.athletedata.app.Hidden
import health.athletedata.app.Progress
import health.athletedata.app.t
import kotlinx.coroutines.launch
import kotlin.math.abs

// ---------- Sprungleiste ----------

/** Abschnitte einer langen Seite und wo sie beginnen. */
class JumpMarks {
    internal val at = mutableStateMapOf<String, Float>()
    /** Oben zuerst; der Überblick steht immer am Anfang. */
    val order: List<String> get() = listOf(TOP) + at.toList().sortedBy { it.second }.map { it.first }
    fun y(key: String) = if (key == TOP) 0f else at[key] ?: 0f

    /** Abschnitt, in dem man gerade liest: der letzte, dessen Anfang schon oben angekommen ist. */
    fun current(scroll: Float, slack: Float): String = order.lastOrNull { y(it) <= scroll + slack } ?: TOP

    companion object {
        const val TOP = "top"
        fun title(key: String) = when (key) {
            TOP -> t("Überblick", "Overview")
            "charts" -> t("Verlauf", "Charts")
            "laps" -> t("Runden", "Laps")
            "splits" -> t("Kilometer", "Kilometres")
            "values" -> t("Werte", "Values")
            "zones" -> t("Zonen", "Zones")
            "sets" -> t("Übungen", "Exercises")
            else -> t("Wetter", "Weather")
        }
    }
}

val LocalJump = staticCompositionLocalOf<JumpMarks?> { null }

/** Unsichtbarer Anfang eines Abschnitts in einer Kartenseite. */
@Composable
fun Jump(key: String) {
    val marks = LocalJump.current ?: return
    DisposableEffect(key) { onDispose { marks.at.remove(key) } }
    Box(Modifier.onGloballyPositioned { val y = it.positionInParent().y; if (marks.at[key] != y) marks.at[key] = y })
}

/** Reiter über der Seite: Tippen springt zum Abschnitt, beim Scrollen wandert die Markierung mit. */
@Composable
fun JumpBar(marks: JumpMarks, scroll: ScrollState) {
    val keys = marks.order
    if (keys.size < 3) return
    val scope = rememberCoroutineScope(); val slack = with(LocalDensity.current) { 96.dp.toPx() }; val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    // Kurze letzte Abschnitte erreichen den oberen Rand nie: Dann bleibt markiert, was angetippt wurde
    var tapped by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val reading by remember(marks) { derivedStateOf { marks.current(scroll.value.toFloat(), slack) } }
    val now = tapped?.takeIf { scroll.isScrollInProgress || it.second == scroll.value }?.first ?: reading
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        keys.forEach { k ->
            val on = k == now
            Column(Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable(role = Role.Tab) {
                val to = (marks.y(k).toInt() - gap).coerceIn(0, scroll.maxValue)
                tapped = k to to
                scope.launch { if (Motion.enabled) scroll.animateScrollTo(to) else scroll.scrollTo(to) }
            }.semantics { selected = on }.padding(horizontal = 10.dp, vertical = 8.dp).width(IntrinsicSize.Max), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(JumpMarks.title(k), color = if (on) TextPrimary else TextSecondary, fontSize = TextSize.Body, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(Corner.Bar)).background(if (on) Accent else Color.Transparent))
            }
        }
    }
}

// ---------- Vorige und nächste Einheit ----------

/** Nachbarn einer Einheit in „Alle Einheiten“ (neuer, älter); lädt am Ende der Liste weiter. */
@Composable
fun rememberNeighbours(vm: AppViewModel, date: String?, name: String?, sport: String? = null): Pair<Progress.Session?, Progress.Session?> {
    LaunchedEffect(Unit) { vm.loadAllSessions() }
    val st by vm.allSessions.collectAsState(); val hidden by Hidden.entries.collectAsState()
    if (date == null || name == null) return null to null
    val list = remember(st.list, hidden) { st.list.filterNot { Hidden.isHidden(null, it.date, it.name, hidden) } }
    val both = remember(list, date, name, sport) { AllSessions.neighbours(list, date, name, sport) }
    val last = both.first != null && both.second == null
    LaunchedEffect(last, st.loading) { if (last && !st.loading && !st.done && st.error == null) vm.loadAllSessions(more = true) }
    return both
}

/** Zeile am Ende der Seite: links die neuere, rechts die ältere Einheit. */
@Composable
fun NeighbourRow(newer: Progress.Session?, older: Progress.Session?, onGo: (Progress.Session) -> Unit) {
    if (newer == null && older == null) return
    @Composable fun side(s: Progress.Session?, title: String, left: Boolean, m: Modifier) {
        if (s == null) { Spacer(m); return }
        Row(m.fillMaxHeight().clip(RoundedCornerShape(Corner.Card)).background(CardBg).clickable(role = Role.Button) { onGo(s) }.padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (left) Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = TextSecondary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(horizontal = 6.dp), horizontalAlignment = if (left) Alignment.Start else Alignment.End) {
                Text(title, color = TextSecondary, fontSize = TextSize.Label)
                Text(s.name.ifBlank { sport(s.sport ?: "").name }, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(prettyDate(s.date), color = TextSecondary, fontSize = TextSize.Caption, textAlign = if (left) TextAlign.Start else TextAlign.End)
            }
            if (!left) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(22.dp))
        }
    }
    Row(Modifier.fullSpan().fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        side(newer, t("Neuer", "Newer"), true, Modifier.weight(1f)); side(older, t("Älter", "Older"), false, Modifier.weight(1f))
    }
}

/** Seitlich wischen: nach links zur älteren, nach rechts zur neueren Einheit. Diagramme und Strecke behalten ihre eigene Geste. */
@Composable
fun SwipeFrame(newer: Progress.Session?, older: Progress.Session?, onGo: (Progress.Session) -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val x = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val sides by rememberUpdatedState(newer to older); val go by rememberUpdatedState(onGo)
    Box(modifier.fillMaxSize().pointerInput(Unit) {
        val speed = VelocityTracker(); val fast = 700.dp.toPx(); var moved = 0f
        fun release() {
            val w = size.width.toFloat(); val v = speed.calculateVelocity().x
            val to = if (moved > 0) sides.first else sides.second
            // Weit genug gezogen oder kräftig in dieselbe Richtung gewischt
            val leave = to != null && (abs(moved) > w * 0.32f || abs(v) > fast && v * moved > 0 && abs(moved) > w * 0.06f)
            val dir = if (moved > 0) 1f else -1f
            scope.launch {
                if (!leave) { x.animateTo(0f, tween(180)); return@launch }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (Motion.enabled) x.animateTo(dir * w, tween(150))
                go(to!!)
                if (Motion.enabled) { x.snapTo(-dir * w * 0.35f); x.animateTo(0f, tween(200)) } else x.snapTo(0f)
            }
        }
        detectHorizontalDragGestures(onDragStart = { moved = 0f; speed.resetTracking() }, onDragEnd = { release() }, onDragCancel = { scope.launch { x.animateTo(0f, tween(150)) } }) { ev, d ->
            ev.consume(); moved += d; speed.addPosition(ev.uptimeMillis, ev.position)
            // Ohne Nachbarn auf dieser Seite gibt die Seite nur ein wenig nach
            val free = if (moved > 0) sides.first != null else sides.second != null
            scope.launch { x.snapTo(if (free) moved else moved * 0.15f) }
        }
    }.graphicsLayer { translationX = x.value; alpha = 1f - 0.5f * (abs(x.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f) }) { content() }
}
