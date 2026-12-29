package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Starred
import health.athletedata.app.Units
import health.athletedata.app.t
import org.json.JSONObject

/** Kopfdaten der Einheit aus get_activity_detail; ohne Datum und Namen lässt sie sich nicht merken. */
internal fun markOf(json: JSONObject): Starred.Mark? {
    val a = json.optJSONObject("activity") ?: return null
    val date = a.optString("date"); val name = a.optString("name")
    if (date.isBlank() || name.isBlank()) return null
    return Starred.Mark(date, name, sport = a.optString("sportType"), km = a.optDouble("distanceMeters").takeIf { it > 0 }?.div(1000),
        minutes = Units.seconds(a)?.div(60))
}

private fun style(type: String): SportStyle {
    val s = type.lowercase()
    return sport(when { "run" in s -> "run"; "rid" in s || "cycl" in s || "bik" in s -> "ride"; "swim" in s -> "swim"; "strength" in s -> "strength"; else -> s })
}

/** Schmale Zeile in der Einheit: Stern, Schlagworte, Notiz. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarkRow(mark: Starred.Mark, all: Collection<Starred.Mark>, onChange: (Starred.Mark) -> Unit) {
    var adding by rememberSaveable(mark.key) { mutableStateOf(false) }
    var writing by rememberSaveable(mark.key) { mutableStateOf(false) }
    DarkCard(padding = 10.dp) {
        Row(verticalAlignment = Alignment.Top) {
            EvIcon(if (mark.star) Icons.Filled.Star else Icons.Filled.StarBorder, if (mark.star) t("Nicht mehr merken", "Remove star") else t("Einheit merken", "Star session"),
                if (mark.star) RecYellow else TextSecondary) { onChange(mark.copy(star = !mark.star)) }
            FlowRow(Modifier.weight(1f).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                mark.tags.forEach { tag -> EvChip("$tag  ×", false, label = t("Schlagwort $tag entfernen", "Remove tag $tag")) { onChange(mark.copy(tags = mark.tags - tag)) } }
                if (mark.tags.size < Starred.MAX_TAGS) EvChip(t("+ Schlagwort", "+ Tag"), false) { adding = true }
            }
            EvIcon(Icons.Filled.Edit, if (mark.note.isBlank()) t("Notiz schreiben", "Write a note") else t("Notiz ändern", "Edit note"), if (mark.note.isBlank()) TextSecondary else TextPrimary) { writing = true }
        }
        // Eingaben klappen direkt in der Zeile auf
        if (adding) Column(Modifier.padding(8.dp)) {
            var text by rememberSaveable { mutableStateOf("") }
            fun add(tag: String) { onChange(Starred.addTag(mark, tag)); adding = false }
            EvField(text, { text = it.take(Starred.TAG_LEN) }, t("Eigenes Schlagwort", "Your own tag"))
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Starred.suggestions(mark, all).forEach { s -> EvChip(s, false) { add(s) } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { adding = false }) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
                TextButton(onClick = { add(text) }, enabled = text.isNotBlank()) { Text(t("Hinzufügen", "Add")) }
            }
        }
        if (writing) Column(Modifier.padding(8.dp)) {
            var text by rememberSaveable { mutableStateOf(mark.note) }
            EvField(text, { text = it.take(Starred.NOTE_LEN) }, t("Deine Notiz", "Your note"), single = false)
            Spacer(Modifier.height(6.dp)); EvText(t("Bleibt nur auf diesem Handy.", "Stays on this phone only."))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { writing = false }) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
                TextButton(onClick = { onChange(Starred.note(mark, text)); writing = false }) { Text(t("Speichern", "Save")) }
            }
        } else if (mark.note.isNotBlank()) Text(mark.note, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 19.sp,
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { writing = true }.padding(start = 12.dp, top = 8.dp, bottom = 4.dp))
    }
}

@Composable
fun StarredScreen(vm: AppViewModel, onBack: () -> Unit) {
    val marks by vm.everydayKit.marks.collectAsState()
    ExtraFrame(t("Gemerkte Einheiten", "Saved sessions"), onBack) {
        StarredContent(marks.values.toList()) { vm.openExtra("session:${it.key}") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StarredContent(marks: List<Starred.Mark>, onOpen: (Starred.Mark) -> Unit = {}) {
    if (marks.isEmpty()) {
        DarkCard { EvText(t("Noch nichts gemerkt. Öffne eine Einheit und tippe auf den Stern oder gib ihr ein Schlagwort.", "Nothing saved yet. Open a session and tap the star or add a tag.")) }
        return
    }
    var chosen by rememberSaveable { mutableStateOf("") }
    val tags = Starred.tags(marks)
    val filter = chosen.takeIf { it.isEmpty() || it == "★" || it in tags }.orEmpty()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EvChip(t("Alle", "All"), filter.isEmpty()) { chosen = "" }
        EvChip(t("★ Gemerkt", "★ Starred"), filter == "★") { chosen = "★" }
        tags.forEach { tag -> EvChip(tag, filter == tag) { chosen = tag } }
    }
    val list = Starred.filter(marks, filter)
    DarkCard {
        Caps(if (list.size == 1) t("1 Einheit", "1 session") else t("${list.size} Einheiten", "${list.size} sessions"))
        if (list.isEmpty()) { Spacer(Modifier.height(8.dp)); EvText(t("Noch keine Einheit mit Stern.", "No starred session yet.")) }
        list.forEach { m ->
            val st = style(m.sport)
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(m) }.padding(vertical = 10.dp)) {
                IconBadge(st.icon, st.color); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.name, color = TextPrimary, fontSize = TextSize.Body)
                    Text(listOfNotNull(dayMonth(m.date).takeIf { it.isNotEmpty() }?.let { prettyDate(m.date) },
                        m.km?.let { "${it.fmt(if (it < 10) 1 else 0)} km" }, m.minutes?.let { "${minutesToHm(it)} h" }).joinToString(" · "),
                        color = TextSecondary, fontSize = TextSize.Caption)
                    if (m.tags.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        m.tags.forEach { Pill(it, TextSecondary) }
                    }
                    if (m.note.isNotBlank()) Text("„${m.note}“", color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 19.sp, maxLines = 3,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                }
                if (m.star) Icon(Icons.Filled.Star, t("gemerkt", "starred"), tint = RecYellow, modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
        }
    }
}
