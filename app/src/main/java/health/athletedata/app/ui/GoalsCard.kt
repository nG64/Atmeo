package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.OwnGoals
import health.athletedata.app.t
import java.time.LocalDate

private fun colorOf(w: OwnGoals.What) = when (w) { OwnGoals.What.HOURS, OwnGoals.What.SESSIONS -> LoadBlue; else -> sport(w.key).color }

/** Eigene Wochen- und Jahresziele mit Balken; der Strich darauf ist das Soll bis heute. */
@Composable
fun GoalsCard(states: List<OwnGoals.State>, today: LocalDate, loading: Boolean = false, onEdit: () -> Unit) {
    if (states.isEmpty()) {
        Row(Modifier.fullSpan().fillMaxWidth().card().clickable(role = Role.Button, onClick = onEdit).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Flag, null, tint = RecGreen, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
            Text(t("Eigenes Wochen- oder Jahresziel setzen", "Set your own weekly or yearly goal"), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f)); Chevron()
        }
        return
    }
    DarkCard(Modifier.fullSpan()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Deine Ziele", "Your goals"), Modifier.weight(1f))
            IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) { Icon(Sym.Tune, t("Ziele ändern", "Change goals"), tint = TextSecondary, modifier = Modifier.size(18.dp)) }
        }
        states.forEach { s ->
            val c = if (s.reached) RecGreen else colorOf(s.goal.what); val track = Track; val ink = TextPrimary
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(s.goal.what.title + if (s.goal.year) " ${today.year}" else t(" diese Woche", " this week"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).alignByBaseline())
                Text(OwnGoals.show(s.goal.what, s.done), color = TextPrimary, fontSize = 19.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
                Text(t(" von ", " of ") + OwnGoals.show(s.goal.what, s.goal.target).let { if (s.goal.what == OwnGoals.What.HOURS) it.replace(":00", "") else it }, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.alignByBaseline())
            }
            Canvas(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(12.dp)) {
                val h = 8.dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(h / 2)
                drawRoundRect(track, Offset(0f, y), Size(size.width, h), r); if (s.part > 0) drawRoundRect(c, Offset(0f, y), Size((size.width * s.part).toFloat().coerceAtLeast(h), h), r)
                val due = (s.due / s.goal.target).toFloat(); if (!s.reached && due > 0.02f) drawLine(ink, Offset(size.width * due, 0f), Offset(size.width * due, size.height), 2.dp.toPx())
            }
            Text(if (loading && s.goal.year) t("Einheiten des Jahres werden geladen …", "Loading this year's sessions …") else OwnGoals.line(s), color = if (s.reached || s.goal.year && !loading && s.done >= s.due) RecGreen else TextSecondary, fontSize = TextSize.Caption)
        }
        if (states.any { !it.reached && it.due > 0 }) Text(t("Der Strich zeigt, wo du heute stehen solltest.", "The line shows where you should be today."), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 10.dp))
    }
}

/** Was im Ziele-Dialog gerade eingestellt ist. */
class GoalsEdit(val goals: List<OwnGoals.Goal>) {
    var year by mutableStateOf(false); private set
    var what by mutableStateOf(OwnGoals.What.HOURS); private set
    var text by mutableStateOf(""); private set
    val now get() = goals.firstOrNull { it.what == what && it.year == year }
    val full get() = now == null && goals.size >= OwnGoals.MAX
    val value get() = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 100_000 }
    init { pick(what, year) }
    fun pick(w: OwnGoals.What, y: Boolean) { what = w; year = y; text = now?.target?.let { if (it == Math.floor(it)) it.toInt().toString() else it.toString() } ?: "" }
    fun type(s: String) { text = s.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(7) }
}

/** Ziele anlegen, ändern und löschen. */
@Composable
fun GoalsDialog(goals: List<OwnGoals.Goal>, onSet: (OwnGoals.What, Boolean, Double?) -> Unit, onDismiss: () -> Unit) {
    val e = remember { GoalsEdit(goals) }; val ok = e.value != null && !e.full
    AlertDialog(onDismissRequest = onDismiss, containerColor = CardBg, title = { Text(t("Deine Ziele", "Your goals"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = { GoalsFields(e, Modifier.verticalScroll(rememberScrollState())) { onSet(e.what, e.year, null); onDismiss() } },
        confirmButton = { TextButton(enabled = ok, onClick = { e.value?.let { onSet(e.what, e.year, it) }; onDismiss() }) { Text(t("Speichern", "Save"), color = if (ok) Accent else TextSecondary, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Schließen", "Close"), color = TextSecondary) } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalsFields(e: GoalsEdit, modifier: Modifier = Modifier, onDelete: () -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val what = e.what; val year = e.year
    SegmentedTabs(listOf(t("Woche", "Week"), t("Jahr", "Year")), if (year) 1 else 0, { e.pick(what, it == 1) })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OwnGoals.What.entries.forEach { w -> Choice(w.title, w == what, e.goals.any { it.what == w && it.year == year }) { e.pick(w, year) } } }
    OutlinedTextField(e.text, e::type, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(what.title + (if (year) t(" im Jahr", " per year") else t(" pro Woche", " per week"))) },
        suffix = { if (what.unit.isNotEmpty()) Text(what.unit) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { what.presets(year).forEach { p -> Choice("%,d".format(health.athletedata.app.I18n.locale, p) + if (what.unit.isEmpty()) "" else " ${what.unit}", e.value == p.toDouble()) { e.type(p.toString()) } } }
    if (e.full) Text(t("Vier Ziele sind gesetzt. Lösche erst eines.", "Four goals are set. Delete one first."), color = RecYellow, fontSize = TextSize.Footnote)
    if (e.now != null) Text(t("Ziel löschen", "Delete goal"), color = RecRed, fontSize = TextSize.Body, modifier = Modifier.clickable(role = Role.Button, onClick = onDelete).padding(vertical = 8.dp))
}

@Composable
private fun Choice(label: String, on: Boolean, dot: Boolean = false, onClick: () -> Unit) = androidx.compose.material3.FilterChip(selected = on, onClick = onClick, label = { Text(if (dot && !on) "$label •" else label) },
    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = CardBg2, labelColor = TextSecondary, selectedContainerColor = TextPrimary, selectedLabelColor = Bg), border = null)
