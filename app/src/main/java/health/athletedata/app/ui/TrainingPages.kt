package health.athletedata.app.ui

import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.CompanionLogic
import health.athletedata.app.t
import org.json.JSONObject

/** Trainings-Begleiter, Einheit nachtragen, Monatsplan, Soll und Ist, Planänderungen. */
internal val trainingPages: Map<String, ExtraPage> = mapOf(
    "companion" to { vm, arg, back -> CompanionScreen(vm, arg, back) },
    "logsession" to { vm, _, back -> LogSessionScreen(vm, back) },
    "monthplan" to { vm, arg, back -> MonthPlanScreen(vm, arg, back) },
    "planchanges" to { vm, _, back -> PlanChangesScreen(vm, back) },
)
internal fun trainingHits(): List<ExtraHit> = listOf(
    ExtraHit(t("Einheit nachtragen", "Log a session"), "nachtragen eintragen ohne uhr training log manual add workout", Icons.Filled.EditCalendar, Accent, "logsession"),
    ExtraHit(t("Monatsplan", "Month plan"), "monat plan kalender entlastung month calendar", Icons.Filled.CalendarMonth, LoadBlue, "monthplan"),
)

// ---------- Einbauplätze ----------
/** Unter dem Wochenblatt im Plan. */
@Composable internal fun TrainingPlanSlot(vm: AppViewModel?, today: java.time.LocalDate = java.time.LocalDate.now(), onCheck: (() -> Unit)? = null) {
    vm?.let { PlanChangesHint(it) }
    val next = health.athletedata.app.WeekCheck.range(today).first.isAfter(today)
    val tiles = listOfNotNull<@Composable (Modifier) -> Unit>(
        onCheck?.let { go -> { m -> EntryTile(Icons.Filled.EventAvailable, RecGreen, t("Wochen-Check", "Week check"), if (next) t("Passt die nächste Woche?", "Does next week fit?") else t("Passt es zu Terminen?", "Fits your appointments?"), m, go) } },
        vm?.let { v -> { m -> EntryTile(Icons.Filled.CalendarMonth, LoadBlue, t("Monatsplan", "Month plan"), t("Alle Wochen", "All weeks"), m) { v.openExtra("monthplan") } } })
    if (tiles.isEmpty()) return
    // Bei sehr großer Schrift untereinander statt gequetscht
    if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f) tiles.forEach { it(Modifier.fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { tiles.forEach { it(Modifier.weight(1f).fillMaxHeight()) } }
}
/** In einer geplanten Einheit [s]. */
@Composable internal fun TrainingSessionSlot(vm: AppViewModel, s: JSONObject) {
    if (!CompanionLogic.offers(s, java.time.LocalDate.now().toString())) return
    EntryRow(Icons.Filled.PlayArrow, RecGreen, t("Einheit begleiten", "Guide me through it"), t("Schritt für Schritt mit Uhr und Ansage", "Step by step with timer and voice")) {
        val kit = vm.trainingKit; kit.prepare(s); vm.loadPerf(); vm.openExtra("companion:${kit.keyOf(s)}")
    }
}
/** Oben auf „Heute“, nur bei Bedarf. */
@Composable internal fun TrainingTodaySlot(vm: AppViewModel) {
    vm.trainingKit; vm.rouvyKit
    LaunchedEffect(Unit) { vm.loadPlan() }
    PlanChangesHint(vm)
}
/** In einer erledigten Einheit; [json] = Antwort von get_activity_detail, [plan] = passende geplante Einheit. */
@Composable internal fun TrainingActivitySlot(vm: AppViewModel, json: JSONObject, plan: JSONObject?) = PlanCompareSlot(vm, json, plan)
/** Über der Liste „Alle Einheiten“. */
@Composable internal fun TrainingListSlot(vm: AppViewModel) {
    EntryRow(Icons.Filled.EditCalendar, Accent, t("Einheit nachtragen", "Log a session"), t("Training ohne Uhr eintragen", "Add training done without a watch")) { vm.openExtra("logsession") }
}

@Composable private fun PlanChangesHint(vm: AppViewModel) {
    val c by vm.trainingKit.changes.collectAsState()
    val n = c?.list?.size ?: return
    EntryRow(Icons.Filled.Update, RecYellow, changesTitle(n), t("Vorher und nachher ansehen", "See before and after")) { vm.openExtra("planchanges") }
}
internal fun changesTitle(n: Int) = if (n == 1) t("Dein Coach hat 1 Einheit geändert", "Your coach changed 1 session")
    else t("Dein Coach hat $n Einheiten geändert", "Your coach changed $n sessions")

// ---------- Kleine Bausteine dieses Pakets ----------
@Composable internal fun TrText(text: String, modifier: Modifier = Modifier, color: Color = TextSecondary) =
    Text(text, color = color, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = modifier)
@Composable internal fun TrTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp, modifier = modifier)
/** Auswahl-Chip, mindestens 44 dp hoch. */
@Composable internal fun TrChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    androidx.compose.foundation.layout.Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(Corner.Tile)).background(if (on) TextPrimary else CardBg2)
        .selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
    }
/** Zeile: Titel und Unterzeile links, Wert rechts. */
@Composable internal fun TrRow(title: String, sub: String? = null, value: String? = null, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body)
            if (!sub.isNullOrBlank()) Text(sub, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
        }
        if (value != null) { Spacer(Modifier.width(10.dp)); Text(value, color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold) }
    }
