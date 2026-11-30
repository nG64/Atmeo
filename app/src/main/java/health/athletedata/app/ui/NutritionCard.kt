package health.athletedata.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.I18n
import health.athletedata.app.Nutrition
import health.athletedata.app.t
import kotlin.math.roundToInt

/** Daten und Aktionen der Ernährungskarte. */
class NutritionUi(
    val day: Nutrition.Day?,
    val recent: List<Pair<java.time.LocalDate, Nutrition.Favorite>> = emptyList(),
    val favorites: List<Nutrition.Favorite> = emptyList(),
    val onLog: (Nutrition.Favorite, String, Boolean, (Boolean) -> Unit) -> Unit = { _, _, _, _ -> },
    val onRemoveFavorite: (Nutrition.Favorite) -> Unit = {},
    /** Blatt sofort öffnen (z. B. aus der Eiweiß-Erinnerung). */
    val openSheet: Boolean = false,
    val onSheetOpened: () -> Unit = {},
)

private val ProteinColor = Color(0xFFB07CFF)
private val FatColor = Color(0xFFFF8A3D)
private fun kcal(d: Double) = String.format(I18n.locale, "%,d", d.roundToInt())
private fun g(d: Double) = d.roundToInt().toString()

@Composable
fun NutritionCard(ui: NutritionUi?, startExpanded: Boolean = false, today: java.time.LocalDate = java.time.LocalDate.now()) {
    val d = ui?.day ?: return
    var open by rememberSaveable { mutableStateOf(startExpanded) }
    var sheet by remember { mutableStateOf(false) }
    LaunchedEffect(ui.openSheet) { if (ui.openSheet) { sheet = true; ui.onSheetOpened() } }
    val rot by animateFloatAsState(if (open) 180f else 0f, label = "chev")
    DarkCard {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { open = !open }
            .semantics { contentDescription = if (open) t("Ernährung einklappen", "Collapse nutrition") else t("Ernährung aufklappen", "Expand nutrition") },
            verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Ernährung", "Nutrition"), Modifier.weight(1f), info = Info.NUTRITION)
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.rotate(rot))
        }
        Spacer(Modifier.height(10.dp))
        val need = d.need
        Row(verticalAlignment = Alignment.Bottom) {
            Text(kcal(d.eatenKcal), color = TextPrimary, fontSize = 32.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text(need?.let { t("von ${kcal(it)} kcal", "of ${kcal(it)} kcal") } ?: "kcal", color = TextSecondary, fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 5.dp).weight(1f))
            d.open?.let { o ->
                Text(if (o >= 0) t("noch ${kcal(o)}", "${kcal(o)} left") else t("${kcal(-o)} drüber", "${kcal(-o)} over"),
                    color = if (o >= 0) TextSecondary else RecYellow, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
            }
        }
        if (need != null) { Spacer(Modifier.height(8.dp)); Bar((d.eatenKcal / need).toFloat(), RecGreen) }
        if (!d.hasMeals) {
            Spacer(Modifier.height(8.dp))
            Text(t("Noch keine Mahlzeiten eingetragen. Trag sie hier ein, über den WhatsApp-Coach oder eine verbundene Ernährungs-App.",
                "No meals logged yet. Log them here, via the WhatsApp coach or a connected nutrition app."), color = TextSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        MacroChips(d)

        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Balance(d)
                Macros(d)
                if (d.meals.isNotEmpty()) Meals(d.meals)
                AddButton { sheet = true }
                d.tip?.let { Tip(it) }
                Text(
                    t("Grundumsatz und Aktivität kommen von deiner Uhr, die Mahlzeiten aus deinem Ernährungsprotokoll.", "Resting energy and activity come from your watch, meals from your food log.") +
                        if (d.ownTargets) t(" Es gelten deine Ziele aus athletedata.", " Your targets from athletedata apply.")
                        else t(" Solange keine eigenen Ziele hinterlegt sind, rechnet atmeo mit Richtwerten aus Gewicht und Training.", " Until you set your own targets, atmeo uses guide values from weight and training."),
                    color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp,
                )
            }
        }
        if (!open) { Spacer(Modifier.height(10.dp)); AddButton { sheet = true } }
    }
    if (sheet) FoodSheet(ui, today) { sheet = false }
}

@Composable
private fun Bar(f: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Track)) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacroChips(d: Nutrition.Day) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple(t("Eiweiß", "Protein"), d.eatenProtein, d.protein), Triple(t("KH", "Carbs"), d.eatenCarbs, d.carbs), Triple(t("Fett", "Fat"), d.eatenFat, d.fat))
            .forEach { (l, v, tg) ->
                Text("$l ${g(v)}" + (tg?.let { " / ${g(it.grams)} g" } ?: " g"), color = TextPrimary, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(CardBg2).padding(horizontal = 10.dp, vertical = 5.dp))
            }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    Text(t("＋ Mahlzeit eintragen", "＋ Log a meal"), color = OnText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TextPrimary).clickable(onClick = onClick).padding(10.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun Tip(text: String) {
    Text(text, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RecYellow.copy(alpha = 0.14f)).padding(12.dp))
}

/** Energiebilanz als kleine Wasserfall-Balken: Grundumsatz + Training + Alltag = Verbrauch, darunter gegessen und offen. */
@Composable
private fun Balance(d: Nutrition.Day) {
    val burn = d.burn ?: return
    val bmr = d.bmr ?: 0.0
    val tr = d.training ?: 0.0
    val ev = d.everyday ?: 0.0
    val scale = maxOf(burn, d.eatenKcal, d.need ?: 0.0).coerceAtLeast(1.0)
    Column {
        Caps(t("Energiebilanz heute", "Energy balance today"))
        Spacer(Modifier.height(8.dp))
        @Composable fun line(label: String, start: Double, len: Double, color: Color, value: String, bold: Boolean = false, valueColor: Color = TextPrimary) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = TextPrimary, fontSize = 13.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.width(96.dp))
                Box(Modifier.weight(1f).height(14.dp)) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                        val x = (start / scale).toFloat() * size.width
                        val w = (len / scale).toFloat() * size.width
                        drawRoundRect(color, topLeft = androidx.compose.ui.geometry.Offset(x, 0f), size = androidx.compose.ui.geometry.Size(w.coerceAtLeast(2f), size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
                    }
                }
                Text(value, color = valueColor, fontSize = 16.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.widthIn(min = 62.dp))
            }
        }
        line(t("Grundumsatz", "Resting"), 0.0, bmr, Track, kcal(bmr))
        line(t("+ Training", "+ Training"), bmr, tr, LoadBlue, "+" + kcal(tr))
        line(t("+ Alltag", "+ Everyday"), bmr + tr, ev, Teal, "+" + kcal(ev))
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Track))
        line(t("Verbrauch", "Burn"), 0.0, burn, TextSecondary.copy(alpha = 0.5f), kcal(burn), bold = true)
        if (d.kcalGoal != null) line(t("Dein Ziel", "Your target"), 0.0, d.kcalGoal, TextSecondary.copy(alpha = 0.3f), kcal(d.kcalGoal), bold = true)
        line(t("Gegessen", "Eaten"), 0.0, d.eatenKcal, RecGreen, kcal(d.eatenKcal), bold = true, valueColor = RecGreen)
        d.open?.takeIf { it > 0 }?.let { line(t("Offen", "Left"), d.eatenKcal, it, RecYellow.copy(alpha = 0.6f), kcal(it), valueColor = RecYellow) }
        Spacer(Modifier.height(4.dp))
        Text(listOfNotNull(
            d.trainingLabel?.let { t("Training: $it.", "Training: $it.") },
            if (d.partial) t("Der Alltag zählt bis Mitternacht weiter.", "Everyday activity keeps counting until midnight.") else null,
        ).joinToString(" "), color = TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun Macros(d: Nutrition.Day) {
    if (d.protein == null && d.carbs == null && d.fat == null) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Caps(t("Makros: Bedarf und Aufnahme", "Macros: need and intake"))
        listOf(Triple(t("Eiweiß", "Protein"), d.eatenProtein to d.protein, ProteinColor), Triple(t("Kohlenhydrate", "Carbohydrates"), d.eatenCarbs to d.carbs, RecYellow),
            Triple(t("Fett", "Fat"), d.eatenFat to d.fat, FatColor)).forEach { (label, pair, color) ->
            val (eaten, target) = pair
            target ?: return@forEach
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(label, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(g(eaten), color = TextPrimary, fontSize = 18.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(" / ${g(target.grams)} g", color = TextSecondary, fontSize = 13.sp)
                }
                Spacer(Modifier.height(5.dp))
                Bar((eaten / target.grams).toFloat(), color)
                Text(target.reason, color = TextSecondary, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Meals(meals: List<Nutrition.Meal>) {
    Column {
        Caps(t("Mahlzeiten", "Meals"))
        Spacer(Modifier.height(4.dp))
        meals.forEachIndexed { i, m ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Track))
            var full by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(m.time?.let { "%d:%02d".format(it.hour, it.minute) } ?: "–", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.width(48.dp))
                    Column(Modifier.weight(1f)) {
                        // Lange Beschreibungen auf zwei Zeilen kürzen, Tipp zeigt alles
                        Text(m.description, color = TextPrimary, fontSize = 13.sp, maxLines = if (full) Int.MAX_VALUE else 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.clickable { full = !full })
                        Text(Nutrition.mealLabel(m.mealType), color = TextSecondary, fontSize = 11.5.sp)
                    }
                    Text(m.kcal?.let { "${kcal(it)} kcal" } ?: "", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 8.dp))
                }
                if (m.protein != null || m.carbs != null || m.fat != null) Row(Modifier.padding(start = 48.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MacroChip(t("E", "P"), m.protein, ProteinColor)
                    MacroChip(t("KH", "C"), m.carbs, RecYellow)
                    MacroChip(t("F", "F"), m.fat, FatColor)
                }
            }
        }
    }
}

/** Kleiner farbiger Chip „E 23 g“ in der Farbe des Makro-Balkens. */
@Composable
private fun MacroChip(label: String, grams: Double?, color: Color) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Text(" ${grams?.let { g(it) } ?: "–"} g", color = TextPrimary, fontSize = 11.5.sp)
    }
}

// ---------- Mahlzeit eintragen ----------

@Composable
fun FoodSheet(ui: NutritionUi, today: java.time.LocalDate = java.time.LocalDate.now(), onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        FoodSheetContent(ui, today, onClose)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodSheetContent(ui: NutritionUi, today: java.time.LocalDate = java.time.LocalDate.now(), onClose: () -> Unit = {}) {
    var desc by remember { mutableStateOf("") }
    var k by remember { mutableStateOf("") }
    var p by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var f by remember { mutableStateOf("") }
    var meal by remember { mutableStateOf(Nutrition.mealFor(java.time.LocalTime.now())) }
    var fav by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun log(item: Nutrition.Favorite, saveFav: Boolean) {
        busy = true
        status = t("Wird eingetragen …", "Logging …")
        ui.onLog(item, meal, saveFav) { ok ->
            busy = false
            status = if (ok) t("✓ Eingetragen: ${item.name} · ${kcal(item.kcal)} kcal · ${g(item.protein)} g Eiweiß",
                "✓ Logged: ${item.name} · ${kcal(item.kcal)} kcal · ${g(item.protein)} g protein")
            else t("Nicht gespeichert. Bitte Verbindung prüfen.", "Not saved. Please check your connection.")
        }
    }
    run {
        Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardBg).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Mahlzeit eintragen", "Log a meal"), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextSecondary) }
            }
            // Mahlzeit
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("breakfast", "lunch", "dinner", "snack").forEach { m ->
                    Chip(Nutrition.mealLabel(m), m == meal) { meal = m }
                }
            }
            if (ui.favorites.isNotEmpty()) Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Star, null, tint = RecYellow, modifier = Modifier.padding(end = 4.dp).height(14.dp))
                    Caps(t("Favoriten", "Favourites"))
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ui.favorites.forEach { fv -> Chip("${fv.name} · ${kcal(fv.kcal)}", false, onLong = { ui.onRemoveFavorite(fv) }) { if (!busy) log(fv, false) } }
                }
                Text(t("Lange drücken zum Entfernen", "Long-press to remove"), color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
            }
            if (ui.recent.isNotEmpty()) Column {
                Caps(t("Zuletzt", "Recent"))
                ui.recent.forEach { (date, r) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(when (date) { today.minusDays(1) -> t("gestern", "yesterday"); else -> "${date.dayOfMonth}.${date.monthValue}." },
                            color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.name, color = TextPrimary, fontSize = 13.sp, maxLines = 2)
                            Text(t("${kcal(r.kcal)} kcal · ${g(r.protein)} g E · ${g(r.carbs)} g KH", "${kcal(r.kcal)} kcal · ${g(r.protein)} g P · ${g(r.carbs)} g C"), color = TextSecondary, fontSize = 11.5.sp)
                        }
                        Chip("＋", false) { if (!busy) log(r, false) }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps(t("Selbst eintragen", "Enter yourself"))
                Field(desc, { desc = it }, t("Was hast du gegessen?", "What did you eat?"), Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Field(k, { k = it.filter(Char::isDigit) }, "kcal", Modifier.weight(1f), number = true)
                    Field(p, { p = it.filter(Char::isDigit) }, t("Eiweiß", "Protein"), Modifier.weight(1f), number = true)
                    Field(c, { c = it.filter(Char::isDigit) }, t("KH", "Carbs"), Modifier.weight(1f), number = true)
                    Field(f, { f = it.filter(Char::isDigit) }, t("Fett", "Fat"), Modifier.weight(1f), number = true)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(fav, { fav = it }, colors = CheckboxDefaults.colors(checkedColor = RecGreen))
                    Text(t("Als Favorit merken", "Save as favourite"), color = TextPrimary, fontSize = 14.sp, modifier = Modifier.clickable { fav = !fav })
                }
                val ready = desc.isNotBlank() && k.isNotBlank() && !busy
                Text(t("Eintragen", "Log"), color = if (ready) OnText else TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (ready) TextPrimary else Track)
                        .clickable(enabled = ready) {
                            log(Nutrition.Favorite(desc.trim(), k.toDouble(), p.toDoubleOrNull() ?: 0.0, c.toDoubleOrNull() ?: 0.0, f.toDoubleOrNull() ?: 0.0), fav)
                            desc = ""; k = ""; p = ""; c = ""; f = ""; fav = false
                        }.padding(12.dp))
            }
            status?.let { Text(it, color = if (it.startsWith("✓")) RecGreen else TextSecondary, fontSize = 13.sp) }
            Text(t("Die Nährwerte gibst du selbst ein. Gespeichert wird in deinem Ernährungsprotokoll bei athletedata.",
                "You enter the nutrition values yourself. They are saved to your athletedata food log."), color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Chip(label: String, selected: Boolean, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Text(label, color = if (selected) OnText else TextPrimary, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) TextPrimary else CardBg2)
            .then(if (onLong != null) Modifier.combinedClickable(onLongClick = onLong, onClick = onClick) else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
private fun Field(v: String, on: (String) -> Unit, label: String, modifier: Modifier, number: Boolean = false) {
    OutlinedTextField(v, on, modifier, label = { Text(label, fontSize = 12.sp, maxLines = 1) }, singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
            focusedBorderColor = RecGreen, unfocusedBorderColor = Track, focusedLabelColor = RecGreen, unfocusedLabelColor = TextSecondary, cursorColor = RecGreen))
}
