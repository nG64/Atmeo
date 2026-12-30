package health.athletedata.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import health.athletedata.app.TodayLayout
import health.athletedata.app.t
import kotlin.math.roundToInt

private val RowHeight = 60.dp

private fun iconOf(c: TodayLayout.Card): Pair<ImageVector, Color> = when (c) {
    TodayLayout.Card.WEEK -> Icons.Filled.CalendarMonth to LoadBlue
    TodayLayout.Card.TOMORROW -> Icons.Filled.Bedtime to SleepPurple
    TodayLayout.Card.RACE -> Icons.Filled.EmojiEvents to RecYellow
    TodayLayout.Card.ORBS -> Icons.Filled.TrackChanges to RecGreen
    TodayLayout.Card.RECOVERY -> Icons.Filled.Favorite to RecRed
    TodayLayout.Card.SESSIONS -> Icons.Filled.FitnessCenter to LoadBlue
    TodayLayout.Card.DAY -> Icons.Filled.Schedule to Teal
    TodayLayout.Card.WEATHER -> Icons.Filled.Cloud to LoadBlue
    TodayLayout.Card.NUTRITION -> Icons.Filled.Restaurant to RecYellow
    TodayLayout.Card.NOTES -> Icons.Filled.SentimentSatisfied to RecGreen
    TodayLayout.Card.MILESTONES -> Icons.Filled.MilitaryTech to RecYellow
    TodayLayout.Card.STATUS -> Icons.Filled.Speed to LoadBlue
    TodayLayout.Card.ZONES -> Icons.Filled.Tune to SleepPurple
}

/** Eingang am Ende von „Heute“. */
@Composable
fun CustomizeRow(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onClick) {
            Icon(Icons.Filled.Tune, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(t("Heute anpassen", "Customise Today"), color = TextSecondary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Klappt die übrigen Karten auf und sagt, was dort steht. */
@Composable
fun MoreCards(cards: List<TodayLayout.Card>, open: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(CardBg).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(if (open) t("Weniger anzeigen", "Show less") else t("Mehr anzeigen", "Show more"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            if (!open) Text(moreText(cards), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 1.dp))
        }
        Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.size(24.dp))
    }
}

/** „Dein Tag, Befinden, Zielrennen und 3 weitere“. */
internal fun moreText(cards: List<TodayLayout.Card>): String {
    val names = cards.map { it.title }
    return if (names.size <= 4) names.joinToString(" · ") else names.take(3).joinToString(" · ") + t(" und ${names.size - 3} weitere", " and ${names.size - 3} more")
}

/** Karten auf „Heute“ sortieren (am Griff ziehen) und ausblenden (Schalter). Jede Änderung gilt sofort. */
@Composable
fun TodayLayoutScreen(items: List<TodayLayout.Item>, onChange: (List<TodayLayout.Item>) -> Unit, ring: Boolean = false, onRing: ((Boolean) -> Unit)? = null, auto: Boolean = false, onAuto: ((Boolean) -> Unit)? = null,
    brief: Boolean = false, onBrief: ((Boolean) -> Unit)? = null, top: Set<TodayLayout.Card> = emptySet(), onTop: (TodayLayout.Card, Boolean) -> Unit = { _, _ -> }, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    Column(Modifier.fillMaxSize().readable()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Heute anpassen", "Customise Today"), Modifier.weight(1f))
        }
        TodayLayoutList(items, onChange, ring, onRing, auto, onAuto, brief, onBrief, top, onTop)
    }
}

@Composable
fun TodayLayoutList(items: List<TodayLayout.Item>, onChange: (List<TodayLayout.Item>) -> Unit, ring: Boolean = false, onRing: ((Boolean) -> Unit)? = null, auto: Boolean = false, onAuto: ((Boolean) -> Unit)? = null,
    brief: Boolean = false, onBrief: ((Boolean) -> Unit)? = null, top: Set<TodayLayout.Card> = emptySet(), onTop: (TodayLayout.Card, Boolean) -> Unit = { _, _ -> }) {
    val haptic = LocalHapticFeedback.current
    val report by rememberUpdatedState(onChange)
    // Eigener Stand: beim Ziehen kommen Bewegungen schneller an, als die Seite neu aufgebaut wird
    val live = remember { mutableStateOf(items) }
    fun change(l: List<TodayLayout.Item>) { live.value = l; report(l) }
    androidx.compose.runtime.LaunchedEffect(items) { live.value = items }
    // Karte, die gerade gezogen wird, und wie weit sie von ihrem Platz entfernt ist
    var dragged by remember { mutableStateOf<TodayLayout.Card?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        onRing?.let { set ->
            Text(t("Schlaf, Bereitschaft und Form zeigen als", "Show sleep, readiness and form as"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 4.dp))
            SegmentedTabs(listOf(t("Kugeln", "Orbs"), t("Tagesring", "Day ring")), if (ring) 1 else 0, { set(it == 1) })
        }
        onBrief?.let { set -> LayoutSwitch(t("Kurz halten", "Keep it short"), t("Zuerst steht nur da, was eine gefüllte Stecknadel hat. Der Rest klappt unter „Mehr anzeigen“ auf.", "Only cards with a filled pin show at first. The rest opens under “Show more”."), brief, set) }
        onAuto?.let { set -> LayoutSwitch(t("Nach Tageszeit sortieren", "Sort by time of day"), t("Morgens Erholung und Plan, nach dem Training die Einheit, abends Essen und Schlaf.", "Recovery and plan in the morning, your session after training, food and sleep in the evening."), auto, set) }
        Text(if (auto) t("Was gerade nicht oben steht, folgt in deiner Reihenfolge: am Griff ziehen. Ausgeschaltete Karten erscheinen nicht mehr auf „Heute“.",
            "Everything that isn't on top right now follows in your order: drag the handle. Cards you switch off no longer appear on Today.")
            else t("Zieh die Karten am Griff in deine Reihenfolge. Ausgeschaltete Karten erscheinen nicht mehr auf „Heute“.",
            "Drag cards by the handle into your order. Cards you switch off no longer appear on Today."),
            color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp))
        DarkCard(padding = 6.dp) {
            val shown = live.value
            shown.forEachIndexed { i, item ->
                key(item.card) {
                    val active = dragged == item.card
                    val lift by animateDpAsState(if (active) 8.dp else 0.dp, label = "lift")
                    val (icon, color) = iconOf(item.card)
                    val up = t("Nach oben", "Move up"); val down = t("Nach unten", "Move down")
                    Row(
                        Modifier.zIndex(if (active) 1f else 0f).graphicsLayer { translationY = if (active) offset else 0f }
                            .shadow(lift, RoundedCornerShape(Corner.Tile)).clip(RoundedCornerShape(Corner.Tile))
                            .background(if (active) CardBg2 else Color.Transparent)
                            .fillMaxWidth().height(RowHeight).padding(start = 2.dp, end = 10.dp)
                            .semantics {
                                customActions = listOfNotNull(
                                    if (i > 0) CustomAccessibilityAction(up) { change(TodayLayout.move(live.value, i, i - 1)); true } else null,
                                    if (i < shown.lastIndex) CustomAccessibilityAction(down) { change(TodayLayout.move(live.value, i, i + 1)); true } else null)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).semantics { contentDescription = t("${item.card.title} verschieben", "Move ${item.card.title}") }
                            .pointerInput(item.card) {
                                val h = RowHeight.toPx()
                                detectDragGestures(
                                    onDragStart = { dragged = item.card; offset = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                    onDragEnd = { dragged = null; offset = 0f },
                                    onDragCancel = { dragged = null; offset = 0f },
                                ) { ev, d ->
                                    ev.consume()
                                    offset += d.y
                                    // Über die halbe Nachbarzeile gezogen → Plätze tauschen; der Versatz zählt ab dem neuen Platz
                                    val list = live.value
                                    val from = list.indexOfFirst { it.card == item.card }
                                    val steps = (offset / h).roundToInt().coerceIn(-from, list.lastIndex - from)
                                    if (steps != 0) {
                                        offset -= steps * h
                                        change(TodayLayout.move(list, from, from + steps))
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.DragHandle, null, tint = TextSecondary, modifier = Modifier.size(22.dp))
                        }
                        Row(Modifier.weight(1f).alpha(if (item.visible) 1f else 0.45f), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(icon, color, 34.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(item.card.title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 19.sp)
                                if (item.card == TodayLayout.Card.MILESTONES || item.card == TodayLayout.Card.ZONES)
                                    Text(t("Nur, wenn es welche gibt", "Only when there are any"), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1)
                            }
                        }
                        if (brief && item.visible) { val on = item.card in top
                            IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTop(item.card, !on) }) {
                                Icon(if (on) Icons.Filled.PushPin else Icons.Outlined.PushPin, if (on) t("${item.card.title}: sofort zu sehen", "${item.card.title}: shown right away") else t("${item.card.title}: unter „Mehr anzeigen“", "${item.card.title}: under “Show more”"),
                                    tint = if (on) Accent else TextSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Switch(item.visible, onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            change(TodayLayout.toggle(live.value, item.card))
                        }, Modifier.semantics { contentDescription = t("${item.card.title} anzeigen", "Show ${item.card.title}") })
                    }
                }
            }
        }
        Text(t("Warnungen, „Kurz gesagt“ und die Rennwoche stehen immer oben – sie erscheinen nur, wenn es etwas zu sagen gibt.",
            "Warnings, “In short” and race week always stay on top – they only appear when there is something to say."),
            color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (live.value != TodayLayout.DEFAULT) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AppOutlinedButton(onClick = { change(TodayLayout.DEFAULT) }) { Text(t("Standard wiederherstellen", "Restore default")) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun LayoutSwitch(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(CardBg).toggleable(on, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp)
        }
        Switch(on, null)
    }
