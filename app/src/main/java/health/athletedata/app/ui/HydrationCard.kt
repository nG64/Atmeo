package health.athletedata.app.ui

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

/** Trinken: Tagesziel, Fortschritt in Tropfen-Kästchen und typische Mengen zum Antippen. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HydrationCard(ui: HydrationUi) {
    var custom by remember { mutableStateOf(false) }
    val drank = ui.today.sumOf { it.ml }
    DarkCard {
        Caps(t("Trinken", "Drinks"), info = Info.HYDRATION)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Hydration.litres(drank), color = DrinkCyan, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text(ui.goal?.let { t(" / ${Hydration.litres(it.ml)} l", " / ${Hydration.litres(it.ml)} l") } ?: " l", color = TextSecondary, fontSize = TextSize.Body,
                modifier = Modifier.padding(bottom = 5.dp).weight(1f))
            ui.goal?.takeIf { it.trainingMl > 0 }?.let {
                Text(t("davon Training ${Hydration.litres(it.trainingMl)} l", "incl. training ${Hydration.litres(it.trainingMl)} l"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(bottom = 6.dp))
            }
        }
        ui.goal?.let { g ->
            // Ein Kästchen je 250 ml
            val boxes = (g.ml / 250).coerceIn(4, 20)
            val full = (drank / 250).coerceAtMost(boxes)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(boxes) { i ->
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(Corner.Bar))
                        .background(if (i < full) DrinkCyan else Track))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(g.reason, color = TextSecondary, fontSize = TextSize.Label)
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
        val last = ui.today.maxByOrNull { it.at }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(last?.let {
                val time = java.time.Instant.ofEpochMilli(it.at).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                t("Zuletzt: ${it.name} ${it.ml} ml · ${health.athletedata.app.Pool.fmt(time)}", "Last: ${it.name} ${it.ml} ml · ${health.athletedata.app.Pool.fmt(time)}")
            } ?: t("Heute noch nichts eingetragen", "Nothing logged today"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
            if (last != null) TextButton(onClick = ui.onUndo) { Text(t("Rückgängig", "Undo"), fontSize = TextSize.Caption) }
        }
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
