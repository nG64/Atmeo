package health.athletedata.app.ui

import androidx.compose.foundation.background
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

/** Daten und Aktionen der Notizen-Karte. */
class NotesUi(val notes: List<Notes.Note>, val onAdd: (Notes.Note, Boolean) -> Unit = { _, _ -> }, val onRemove: (Notes.Note) -> Unit = {})

private fun sevColor(s: Int) = when { s == 0 -> RecGreen; s <= 2 -> RecYellow; s <= 3 -> Color(0xFFFF8A3D); else -> RecRed }

@Composable
fun NotesCard(ui: NotesUi?, today: LocalDate = LocalDate.now()) {
    if (ui == null) return
    var edit by remember { mutableStateOf<Notes.Note?>(null) }
    var adding by remember { mutableStateOf(false) }
    val issues = Notes.issues(ui.notes, today)
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Notizen & Wehwehchen", "Notes & niggles"), Modifier.weight(1f), info = Info.NOTES)
            Text(t("+ Notiz", "+ Note"), color = RecGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { edit = null; adding = true }.padding(6.dp))
        }
        if (issues.isEmpty()) {
            Text(t("Zwickt was, erkältet, schlapp? Kurz notieren – der Coach-Plan bei athletedata kann es berücksichtigen.",
                "Something niggling, a cold, feeling flat? Jot it down – your athletedata coach plan can take it into account."), color = TextSecondary, fontSize = 12.sp)
        }
        issues.forEach { i ->
            val n = i.latest
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).clickable { edit = n; adding = true }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(n.kind.emoji, fontSize = 20.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(
                        if (i.since == today.toString()) t("heute", "today") else prettyDate(i.since).let { t("seit $it", "since $it") },
                        when (i.trend) { -1 -> t("↘ besser", "↘ better"); 1 -> t("↗ schlechter", "↗ worse"); else -> null },
                        n.text.takeIf { it.isNotBlank() }?.take(40),
                    ).joinToString(" · "), color = TextSecondary, fontSize = 12.sp, maxLines = 1)
                }
                if (n.kind != Notes.Kind.OTHER) Text(if (n.severity == 0) "✓" else "${n.severity}/5", color = sevColor(n.severity), fontSize = 16.sp,
                    fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (adding) NoteDialog(edit, ui.notes.filter { edit != null && it.topic == edit!!.topic }, { n, send -> ui.onAdd(n, send); adding = false }, { adding = false })
}

/** Notiz-Fenster. [draft]: Vorschlag für eine neue Notiz (z. B. aus der Infekt-Karte), alles noch änderbar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteDialog(base: Notes.Note?, history: List<Notes.Note>, onSave: (Notes.Note, Boolean) -> Unit, onDismiss: () -> Unit, draft: Notes.Note? = null) {
    var kind by remember { mutableStateOf(base?.kind ?: draft?.kind ?: Notes.Kind.PAIN) }
    var area by remember { mutableStateOf(base?.area ?: draft?.area) }
    var sev by remember { mutableStateOf(base?.severity?.takeIf { it > 0 } ?: draft?.severity?.takeIf { it > 0 } ?: 2) }
    var text by remember { mutableStateOf(draft?.text.orEmpty()) }
    var send by remember { mutableStateOf(true) }
    @Composable fun chip(label: String, sel: Boolean, color: Color = TextPrimary, onClick: () -> Unit) =
        Text(label, color = if (sel) OnText else TextPrimary, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (sel) color else CardBg2).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp))
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(24.dp)).background(CardBg).verticalScroll(rememberScrollState()).padding(18.dp)) {
            Text(if (base == null) t("Neue Notiz", "New note") else t("Wie geht's: ${base.label}?", "How is it: ${base.label}?"), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            if (base == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Notes.Kind.entries.forEach { k -> chip("${k.emoji} ${k.title}", kind == k) { kind = k } }
                }
                if (kind == Notes.Kind.PAIN) {
                    Spacer(Modifier.height(10.dp))
                    Text(t("Wo?", "Where?"), color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Notes.areas.forEach { (de, _) -> chip(Notes.areaName(de), area == de) { area = de } }
                    }
                }
            }
            if (kind != Notes.Kind.OTHER) {
                Spacer(Modifier.height(10.dp))
                Text(t("Wie stark?", "How bad?"), color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (if (base != null) 0..5 else 1..5).forEach { v -> chip(if (v == 0) t("wieder gut", "fine again") else "$v", sev == v, sevColor(v)) { sev = v } }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(text, { text = it }, label = { Text(t("In eigenen Worten (optional)", "In your own words (optional)")) },
                modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("An den athletedata-Coach senden", "Send to the athletedata coach"), color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(send, { send = it }, colors = SwitchDefaults.colors(checkedTrackColor = RecGreen))
            }
            if (history.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(t("VERLAUF", "HISTORY"), color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                history.take(8).forEach { h ->
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text(prettyDate(h.date), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(80.dp))
                        Text(h.text.ifBlank { "–" }, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                        if (h.kind != Notes.Kind.OTHER) Text(if (h.severity == 0) "✓" else "${h.severity}/5", color = sevColor(h.severity), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
                val ok = kind != Notes.Kind.PAIN || area != null || base != null
                TextButton(onClick = {
                    val n = Notes.Note(System.currentTimeMillis().toString(), LocalDate.now().toString(), base?.kind ?: kind, base?.area ?: area.takeIf { kind == Notes.Kind.PAIN },
                        if ((base?.kind ?: kind) == Notes.Kind.OTHER) 0 else sev, text.trim())
                    if (n.kind != Notes.Kind.OTHER || n.text.isNotBlank()) onSave(n, send)
                }, enabled = ok) { Text(t("Speichern", "Save"), color = if (ok) RecGreen else TextSecondary, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
