package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Notes
import health.athletedata.app.t
import java.time.LocalDate

/** Daten und Aktionen der Befinden-Karte. */
class NotesUi(val notes: List<Notes.Note>, val onAdd: (Notes.Note, Boolean) -> Unit = { _, _ -> }, val onRemove: (Notes.Note) -> Unit = {}, /** Körperkarte öffnen. */ val onBody: (() -> Unit)? = null)

internal fun sevColor(s: Int) = when { s == 0 -> RecGreen; s <= 2 -> RecYellow; s <= 3 -> Color(0xFFFF8A3D); else -> RecRed }

@Composable
private fun Pill(text: String, color: Color) =
    Text(text, color = color, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f)).padding(horizontal = 9.dp, vertical = 3.dp))

/** Kleine Balken: ein Tag pro Balken, hoch und orange = stark, flach und grün = gut. */
@Composable
private fun SevBars(days: List<Notes.Note>) {
    Row(Modifier.padding(start = 30.dp, top = 6.dp).height(26.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        days.forEach { d -> Spacer(Modifier.width(12.dp).height((6 + d.severity.coerceIn(0, 5) * 4).dp).clip(RoundedCornerShape(Corner.Bar)).background(sevColor(d.severity))) }
    }
}

@Composable
fun NotesCard(ui: NotesUi?, today: LocalDate = LocalDate.now()) {
    if (ui == null) return
    var edit by remember { mutableStateOf<Notes.Note?>(null) }
    var adding by remember { mutableStateOf(false) }
    val issues = Notes.issues(ui.notes, today)
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Befinden", "How you feel"), Modifier.weight(1f), info = Info.NOTES)
            Text(t("+ Eintragen", "+ Add"), color = RecGreen, fontSize = TextSize.Body, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable { edit = null; adding = true }.padding(6.dp))
        }
        if (issues.isEmpty()) {
            Text(t("Zwickt was, erkältet, schlapp? Kurz eintragen – der Coach-Plan bei athletedata kann es berücksichtigen.",
                "Something niggling, a cold, feeling flat? Jot it down – your athletedata coach plan can take it into account."), color = TextSecondary, fontSize = TextSize.Caption)
        }
        issues.forEach { i ->
            val n = i.latest
            Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(Corner.Tile)).clickable { edit = n; adding = true }.padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val (icon, color) = Sym.note(n.kind)
                    IconBadge(icon, color)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(n.label, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                        val sub = if (i.resolved && n.kind != Notes.Kind.OTHER) listOf(
                            if (i.since == n.date) prettyDate(n.date) else "${prettyDate(i.since)} – ${prettyDate(n.date)}",
                            if (i.days == 1) t("1 Tag", "1 day") else t("${i.days} Tage", "${i.days} days"))
                        else listOfNotNull(
                            if (i.since == today.toString()) t("heute", "today") else prettyDate(i.since).let { t("seit $it", "since $it") },
                            when (i.trend) { -1 -> t("↘ besser", "↘ better"); 1 -> t("↗ schlechter", "↗ worse"); else -> null },
                            n.text.takeIf { it.isNotBlank() }?.take(40))
                        Text(sub.joinToString(" · "), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1)
                    }
                    if (n.kind != Notes.Kind.OTHER) {
                        Spacer(Modifier.width(8.dp))
                        if (n.severity == 0) Pill(t("✓ wieder gut", "✓ fine again"), RecGreen)
                        else Pill("${n.severity} · ${Notes.sevWord(n.severity)}", sevColor(n.severity))
                    }
                }
                val recent = i.recent()
                if (n.kind != Notes.Kind.OTHER && recent.size > 1) SevBars(recent)
            }
        }
        if (ui.onBody != null && ui.notes.any { it.kind == Notes.Kind.PAIN && it.area != null }) Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(Corner.Tile)).clickable(onClick = ui.onBody).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Körperkarte: was wie oft gezwickt hat", "Body map: what niggled how often"), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f)); Chevron()
        }
    }
    if (adding) NoteDialog(edit, ui.notes.filter { edit != null && it.topic == edit!!.topic }, { n, send -> ui.onAdd(n, send); adding = false }, { adding = false }, today = today)
}

/**
 * Befinden-Fenster: eine Frage, eine Skala, ein Eintrag pro Thema und Tag. [base]: bestehendes Thema (sonst neue Notiz),
 * [history]: alle Einträge des Themas, [draft]: Vorschlag für eine neue Notiz (z. B. aus der Infekt-Karte), alles noch änderbar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDialog(base: Notes.Note?, history: List<Notes.Note>, onSave: (Notes.Note, Boolean) -> Unit, onDismiss: () -> Unit,
               draft: Notes.Note? = null, today: LocalDate = LocalDate.now()) {
    val days = Notes.dedupe(history)
    val todays = if (base != null) days.firstOrNull { it.date == today.toString() } else null
    var kind by remember { mutableStateOf(base?.kind ?: draft?.kind ?: Notes.Kind.PAIN) }
    var area by remember { mutableStateOf(base?.area ?: draft?.area) }
    var side by remember { mutableStateOf(base?.side ?: draft?.side.orEmpty()) }
    var sev by remember { mutableStateOf(todays?.severity ?: draft?.severity?.takeIf { it > 0 } ?: base?.severity?.takeIf { it > 0 } ?: 2) }
    var text by remember { mutableStateOf(todays?.text ?: draft?.text.orEmpty()) }
    var send by remember { mutableStateOf(true) }
    @Composable fun chip(label: String, sel: Boolean, color: Color = TextPrimary, outline: Boolean = false, onClick: () -> Unit) =
        Text(label, color = if (sel) OnText else if (outline) color else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (sel) color else CardBg2)
                .then(if (outline && !sel) Modifier.border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(Corner.Tile)) else Modifier)
                .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp))
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.card().verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text(if (base == null) t("Neue Notiz", "New note") else t("${base.label} – wie geht's heute?", "${base.label} – how is it today?"),
                color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            if (base == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Notes.Kind.entries.forEach { k -> chip(k.title, kind == k) { kind = k } }
                }
                if (kind == Notes.Kind.PAIN) {
                    Spacer(Modifier.height(10.dp))
                    Text(t("Wo? Tipp auf die Figur oder in die Liste.", "Where? Tap the figure or the list."), color = TextSecondary, fontSize = TextSize.Caption)
                    BodyPicker(area, side, sevColor(sev), Modifier.padding(vertical = 8.dp)) { a, s -> area = a; side = s }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Notes.areas.forEach { (de, _) -> chip(Notes.areaName(de), area == de) { if (area != de) side = ""; area = de } }
                    }
                    if (Notes.paired(area)) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("L" to t("Links", "Left"), "R" to t("Rechts", "Right"), "" to t("Beide", "Both")).forEach { (k, l) -> chip(l, side == k) { side = k } }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (kind != Notes.Kind.OTHER) {
                if (base != null) {
                    chip(t("✓ Wieder gut", "✓ Fine again"), sev == 0, RecGreen, outline = true) { sev = 0 }
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { v -> chip("$v", sev == v, sevColor(v)) { sev = v } }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(t("1 kaum spürbar", "1 barely noticeable"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
                    Text(t("5 stark", "5 severe"), color = TextSecondary, fontSize = TextSize.Label)
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(text, { text = it }, placeholder = { Text(t("Notiz, z. B. „Halskratzen, kein Fieber“ (optional)", "Note, e.g. “scratchy throat, no fever” (optional)"), fontSize = TextSize.Footnote) },
                modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("An den Coach senden", "Send to the coach"), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                Switch(send, { send = it }, colors = SwitchDefaults.colors(checkedTrackColor = RecGreen))
            }
            if (days.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(t("VERLAUF · EIN EINTRAG PRO TAG", "HISTORY · ONE ENTRY PER DAY"), color = TextSecondary, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                days.take(10).reversed().forEach { h ->
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text(prettyDate(h.date), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.width(84.dp))
                        Text(h.text, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f), maxLines = 1)
                        if (h.kind != Notes.Kind.OTHER) Text(if (h.severity == 0) "✓" else "${h.severity}", color = sevColor(h.severity), fontSize = TextSize.Caption, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (todays != null) {
                Spacer(Modifier.height(8.dp))
                Text(t("Heute schon eingetragen – Speichern ändert den Eintrag von heute.", "Already entered today – saving updates today’s entry."), color = TextSecondary, fontSize = TextSize.Caption)
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
                Spacer(Modifier.width(6.dp))
                val ok = kind != Notes.Kind.PAIN || area != null || base != null
                Text(t("Speichern", "Save"), color = if (ok) Color(0xFF03170C) else TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (ok) RecGreen else CardBg2).clickable(enabled = ok) {
                        val k = base?.kind ?: kind
                        val n = Notes.Note(System.currentTimeMillis().toString(), today.toString(), k, base?.area ?: area.takeIf { kind == Notes.Kind.PAIN },
                            if (k == Notes.Kind.OTHER) 0 else sev, text.trim(), side = if (k == Notes.Kind.PAIN) side else "")
                        if (n.kind != Notes.Kind.OTHER || n.text.isNotBlank()) onSave(n, send)
                    }.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}
