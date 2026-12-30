package health.athletedata.app.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Hydration
import health.athletedata.app.t

val DrinkCyan = Color(0xFF38C6E0)

class HydrationUi(
    val goal: Hydration.Goal?,
    val today: List<Hydration.Entry>,
    val custom: List<Hydration.Size> = emptyList(),
    val tip: String? = null,
    val onAdd: (Hydration.Size) -> Unit = {},
    val onUndo: () -> Unit = {},
    val onAddSize: (String, Int) -> Unit = { _, _ -> },
    val onRemoveSize: (Hydration.Size) -> Unit = {},
)

/** Trinken als eine Zeile: Stand, zwei Mengen zum Antippen, Balken. Ein Tipp auf den Stand zeigt alle Größen. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HydrationCard(ui: HydrationUi, startOpen: Boolean = false) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(startOpen) }
    // Nach einem schnellen Tipp lässt er sich gleich hier zurücknehmen
    var tapped by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    val drank = ui.today.sumOf { it.ml }
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (open) t("Zuklappen", "Collapse") else t("Alle Größen", "All sizes")) { open = !open }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(Sym.Drop, t("Trinken", "Drinks"), tint = DrinkCyan, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                Text(Hydration.litres(drank), color = TextPrimary, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Text(ui.goal?.let { " / ${Hydration.litres(it.ml)} l" } ?: " l", color = TextSecondary, fontSize = TextSize.Footnote, maxLines = 1, softWrap = false)
            }
            if (!open) listOf("glass", "bottle").mapNotNull { k -> Hydration.sizes.firstOrNull { it.key == k } }.forEach { s ->
                Column(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(Corner.Tile)).background(DrinkCyan.copy(alpha = 0.14f)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = t("${s.name} eintragen", "Log ${s.name}")) { ui.onAdd(s); tapped = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("+ ${s.name}", color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    Text("${s.ml} ml", color = TextSecondary, fontSize = TextSize.Label, maxLines = 1, softWrap = false)
                }
            } else androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp, null, tint = TextSecondary)
        }
        ui.goal?.let { g ->
            ProgressBar((drank / g.ml.toFloat().coerceAtLeast(1f)), DrinkCyan, Modifier.padding(top = 8.dp), height = 8.dp)
        }
        val last = ui.today.maxByOrNull { it.at }
        @Composable fun lastRow() = Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(last?.let {
                val time = java.time.Instant.ofEpochMilli(it.at).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                t("Zuletzt: ${it.name} ${it.ml} ml · ${health.athletedata.app.Pool.fmt(time)}", "Last: ${it.name} ${it.ml} ml · ${health.athletedata.app.Pool.fmt(time)}")
            } ?: t("Heute noch nichts eingetragen", "Nothing logged today"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
            if (last != null) TextButton(onClick = ui.onUndo) { Text(t("Rückgängig", "Undo"), fontSize = TextSize.Caption) }
        }
        if (!open) { if (tapped && last != null) lastRow(); return@DarkCard }
        ui.goal?.let { g ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(listOfNotNull(g.reason, g.trainingMl.takeIf { it > 0 }?.let { t("davon Training ${Hydration.litres(it)} l", "incl. training ${Hydration.litres(it)} l") }).joinToString(" · "), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f, fill = false))
                InfoIcon(Info.HYDRATION)
            }
        }
        Spacer(Modifier.height(12.dp))
        val all = Hydration.sizes + ui.custom
        all.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { s ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).border(1.dp, Track, RoundedCornerShape(Corner.Tile))
                            .combinedClickable(onClick = { ui.onAdd(s) }, onLongClick = { if (s.key.startsWith("c_")) ui.onRemoveSize(s) },
                                onClickLabel = t("${s.name} eintragen", "Log ${s.name}"))
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(s.emoji, fontSize = TextSize.Title)
                        Text(s.name, color = TextPrimary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
                        Text("${s.ml} ml", color = TextSecondary, fontSize = TextSize.Label)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        lastRow()
        TextButton(onClick = { custom = true }) { Text(t("＋ Eigene Menge", "＋ Custom amount")) }
        ui.tip?.let { Spacer(Modifier.height(4.dp)); Text(it, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp) }
    }
    if (custom) CustomDrinkDialog({ custom = false }) { name, ml, save ->
        custom = false
        if (save && name.isNotBlank()) ui.onAddSize(name, ml)
        ui.onAdd(Hydration.Size("once", "💧", name.ifBlank { t("Eigene Menge", "Custom") }, name.ifBlank { "Custom" }, ml))
    }
}

@Composable
private fun CustomDrinkDialog(onDismiss: () -> Unit, onOk: (String, Int, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var ml by remember { mutableStateOf("") }
    var save by remember { mutableStateOf(true) }
    val value = ml.toIntOrNull()?.takeIf { it in 50..3000 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Eigene Menge", "Custom amount")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(ml, { ml = it.filter(Char::isDigit).take(4) }, label = { Text("ml") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(name, { name = it.take(24) }, label = { Text(t("Name (z. B. Lieblingsflasche)", "Name (e.g. favourite bottle)")) }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { save = !save }) {
                    Checkbox(save, { save = it })
                    Text(t("Als eigene Größe speichern", "Save as own size"), fontSize = TextSize.Body)
                }
            }
        },
        confirmButton = { TextButton(onClick = { value?.let { onOk(name.trim(), it, save) } }, enabled = value != null) { Text(t("Eintragen", "Log")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel")) } },
    )
}
