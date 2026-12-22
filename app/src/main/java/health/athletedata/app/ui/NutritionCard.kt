package health.athletedata.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.compose.material.icons.filled.Add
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
    /** Menge eines eigenen Eintrags ändern (ID, neue Werte). */
    val onUpdate: (String, Nutrition.Favorite, (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    /** Eigenen Eintrag löschen. */
    val onDelete: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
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
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable { open = !open }
            .semantics { contentDescription = if (open) t("Ernährung einklappen", "Collapse nutrition") else t("Ernährung aufklappen", "Expand nutrition") },
            verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Ernährung", "Nutrition"), Modifier.weight(1f), info = Info.NUTRITION)
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.rotate(rot))
        }
        Spacer(Modifier.height(10.dp))
        val need = d.need
        Row(verticalAlignment = Alignment.Bottom) {
            Text(kcal(d.eatenKcal), color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text(need?.let { t("von ${kcal(it)} kcal", "of ${kcal(it)} kcal") } ?: "kcal", color = TextSecondary, fontSize = TextSize.Body,
                modifier = Modifier.padding(bottom = 5.dp).weight(1f))
            d.open?.let { o ->
                Text(if (o >= 0) t("noch ${kcal(o)}", "${kcal(o)} left") else t("${kcal(-o)} drüber", "${kcal(-o)} over"),
                    color = if (o >= 0) TextSecondary else RecYellow, fontSize = TextSize.Footnote, modifier = Modifier.padding(bottom = 5.dp))
            }
        }
        if (need != null) { Spacer(Modifier.height(8.dp)); Bar((d.eatenKcal / need).toFloat(), RecGreen) }
        if (!d.hasMeals) {
            Spacer(Modifier.height(8.dp))
            Text(t("Noch keine Mahlzeiten eingetragen. Trag sie hier ein, über den WhatsApp-Coach oder eine verbundene Ernährungs-App.",
                "No meals logged yet. Log them here, via the WhatsApp coach or a connected nutrition app."), color = TextSecondary, fontSize = TextSize.Caption)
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
                    color = TextSecondary, fontSize = TextSize.Label, lineHeight = 15.sp,
                )
            }
        }
        if (!open) { Spacer(Modifier.height(10.dp)); AddButton { sheet = true } }
    }
    if (sheet) FoodSheet(ui, today) { sheet = false }
}

/** Schmale Zeile auf „Heute“; ein Tipp öffnet den Ernährungs-Tab. */
@Composable
fun NutritionSummaryRow(d: Nutrition.Day?, onOpen: () -> Unit) {
    d ?: return
    Row(Modifier.fillMaxWidth().card().clickable(onClick = onOpen).padding(horizontal = 18.dp, vertical = 14.dp)
        .semantics { contentDescription = t("Ernährung öffnen", "Open nutrition") }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Caps(t("Ernährung", "Nutrition"), area = Area.NUTRITION)
            Spacer(Modifier.height(4.dp))
            Text(listOfNotNull(d.need?.let { t("${kcal(d.eatenKcal)} von ${kcal(it)} kcal", "${kcal(d.eatenKcal)} of ${kcal(it)} kcal") } ?: "${kcal(d.eatenKcal)} kcal",
                d.protein?.let { t("Eiweiß ${g(d.eatenProtein)}/${g(it.grams)} g", "Protein ${g(d.eatenProtein)}/${g(it.grams)} g") }).joinToString(" · "),
                color = TextPrimary, fontSize = TextSize.Body)
            d.need?.let { Spacer(Modifier.height(6.dp)); Bar((d.eatenKcal / it).toFloat(), RecGreen) }
        }
        Text("›", color = TextSecondary, fontSize = TextSize.Title1, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Der ganze Tag im Ernährungs-Tab: Energie, Makros mit Status und Folgen, Mahlzeiten, Eintragen. */
@Composable
fun NutritionToday(ui: NutritionUi, today: java.time.LocalDate = java.time.LocalDate.now(), hour: Int = java.time.LocalTime.now().hour, openExplain: String? = null) {
    val d = ui.day
    var sheet by remember { mutableStateOf(false) }
    var mealSel by remember { mutableStateOf<Nutrition.Meal?>(null) }
    LaunchedEffect(ui.openSheet) { if (ui.openSheet) { sheet = true; ui.onSheetOpened() } }
    if (d == null) {
        DarkCard {
            Text(t("Noch keine Ernährungsdaten. Trag deine erste Mahlzeit ein oder verbinde eine Ernährungs-App bei athletedata.",
                "No nutrition data yet. Log your first meal or connect a nutrition app at athletedata."), color = TextSecondary, fontSize = TextSize.Footnote)
            Spacer(Modifier.height(10.dp)); AddButton { sheet = true }
        }
    } else {
        OpenToday(d, hour, ui.favorites)
        // Energie
        DarkCard {
            Caps(t("Energie heute", "Energy today"), info = Info.NUTRITION, area = Area.NUTRITION)
            Spacer(Modifier.height(8.dp))
            val need = d.need
            Row(verticalAlignment = Alignment.Bottom) {
                Text(kcal(d.eatenKcal), color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(need?.let { t(" von ${kcal(it)} kcal", " of ${kcal(it)} kcal") } ?: " kcal", color = TextSecondary, fontSize = TextSize.Body,
                    modifier = Modifier.padding(bottom = 5.dp).weight(1f))
                need?.let { StatusChip(Nutrition.status(d.eatenKcal, it, hour, 1.15), d.eatenKcal - it, "kcal") }
            }
            need?.let { Spacer(Modifier.height(8.dp)); Bar((d.eatenKcal / it).toFloat(), RecGreen) }
            Explain("energy", openExplain == "energy", t("Was bedeutet zu wenig oder zu viel Energie?", "What does too little or too much energy mean?"), null)
            Spacer(Modifier.height(14.dp))
            Balance(d)
        }
        // Makros
        DarkCard {
            Caps(t("Makros: Bedarf und Aufnahme", "Macros: need and intake"), area = Area.NUTRITION)
            listOf(Triple("protein", t("Eiweiß", "Protein"), Triple(d.eatenProtein, d.protein, ProteinColor)),
                Triple("carbs", t("Kohlenhydrate", "Carbohydrates"), Triple(d.eatenCarbs, d.carbs, RecYellow)),
                Triple("fat", t("Fett", "Fat"), Triple(d.eatenFat, d.fat, FatColor))).forEachIndexed { i, (kind, label, v) ->
                val (eaten, target, color) = v
                if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(Track)) else Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(label, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    Text(g(eaten), color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(target?.let { " / ${g(it.grams)} g" } ?: " g", color = TextSecondary, fontSize = TextSize.Footnote)
                    target?.let {
                        // Fett: „zu wenig“ erst unter der Untergrenze, „viel“ gegen das Ziel
                        val st = Nutrition.status(eaten, it.grams, hour, if (kind == "fat") 1.4 else 1.3).let { st0 ->
                            if (it.min != null && st0 in setOf(Nutrition.Status.LOW, Nutrition.Status.OPEN) && eaten >= it.min * 0.85) Nutrition.Status.OK else st0 }
                        Spacer(Modifier.width(8.dp)); StatusChip(st, eaten - it.grams, "g") }
                }
                target?.let {
                    Spacer(Modifier.height(5.dp)); Bar((eaten / it.grams).toFloat(), color)
                    Text(it.reason, color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
                }
                Explain(kind, openExplain == kind, when (kind) {
                    "protein" -> t("Was bedeutet zu wenig oder zu viel Eiweiß?", "What does too little or too much protein mean?")
                    "carbs" -> t("Was bedeutet zu wenig oder zu viel Kohlenhydrate?", "What does too little or too much carbs mean?")
                    else -> t("Was bedeutet zu wenig oder zu viel Fett?", "What does too little or too much fat mean?")
                }, null)
            }
        }
        DarkCard {
            if (d.meals.isNotEmpty()) { Meals(d.meals) { mealSel = it }; Spacer(Modifier.height(12.dp)) }
            else Text(t("Noch keine Mahlzeiten eingetragen. Trag sie hier ein, über den WhatsApp-Coach oder eine verbundene Ernährungs-App.",
                "No meals logged yet. Log them here, via the WhatsApp coach or a connected nutrition app."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(bottom = 10.dp))
            AddButton { sheet = true }
            d.tip?.let { Spacer(Modifier.height(12.dp)); Tip(it) }
        }
        Text(t("Grundumsatz und Aktivität kommen von deiner Uhr, die Mahlzeiten aus deinem Ernährungsprotokoll.", "Resting energy and activity come from your watch, meals from your food log.") +
            (if (d.ownTargets) t(" Es gelten deine Ziele aus athletedata.", " Your targets from athletedata apply.")
            else t(" Solange keine eigenen Ziele hinterlegt sind, rechnet atmeo mit Richtwerten aus Gewicht und Training.", " Until you set your own targets, atmeo uses guide values from weight and training.")) +
            t(" Die Hinweise ersetzen keine ärztliche Beratung.", " The hints do not replace medical advice."),
            color = TextSecondary, fontSize = TextSize.Label, lineHeight = 15.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
    if (sheet) FoodSheet(ui, today) { sheet = false }
    mealSel?.let { m -> MealSheet(m, ui) { mealSel = null } }
}

/** Oben im Tab: was heute noch fehlt, in einer Zeile, darunter die Tipps zu deinem Tag. */
@Composable
private fun OpenToday(d: Nutrition.Day, hour: Int, favorites: List<Nutrition.Favorite>) {
    val items = listOfNotNull(
        d.need?.let { n -> (n - d.eatenKcal).takeIf { it >= 100 }?.let { Triple(kcal(it), "kcal", RecGreen) } },
        d.protein?.let { tg -> (tg.grams - d.eatenProtein).takeIf { it >= 10 }?.let { Triple("${g(it)} g", t("Eiweiß", "Protein"), ProteinColor) } },
        d.carbs?.let { tg -> (tg.grams - d.eatenCarbs).takeIf { it >= 20 }?.let { Triple("${g(it)} g", t("KH", "Carbs"), RecYellow) } },
        d.fat?.let { tg -> (tg.grams - d.eatenFat).takeIf { it >= 10 }?.let { Triple("${g(it)} g", t("Fett", "Fat"), FatColor) } },
    )
    val hints = listOf("carbs", "protein", "energy", "fat").mapNotNull { Nutrition.dayHint(it, d, hour, favorites) }.distinct()
    DarkCard {
        Caps(if (items.isEmpty()) t("Heute", "Today") else t("Heute noch offen", "Still to go today"), area = Area.NUTRITION)
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) Text(t("Alles drin – dein Bedarf für heute ist gedeckt.", "All in – today's needs are covered."), color = TextPrimary, fontSize = TextSize.Body)
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (v, l, c) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(c.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 9.dp)) {
                    Text(v, color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Text(l, color = c, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
        hints.take(2).forEach {
            Text(it, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun StatusChip(s: Nutrition.Status, diff: Double, unit: String) {
    val (label, color) = when (s) {
        Nutrition.Status.OPEN -> t("noch offen", "to go") to TextSecondary
        Nutrition.Status.LOW -> t("zu wenig", "too little") to RecYellow
        Nutrition.Status.OK -> t("passt", "on track") to RecGreen
        Nutrition.Status.HIGH -> t("viel", "a lot") to FatColor
    }
    Text(label, color = TextPrimary, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.2f)).padding(horizontal = 8.dp, vertical = 2.dp)
            .semantics { contentDescription = "$label, " + (if (diff >= 0) "+" else "") + "${diff.roundToInt()} $unit" })
}

/** Aufklappbar: Folgen von zu wenig und zu viel, darunter ein Hinweis zu deinem Tag. */
@Composable
private fun Explain(kind: String, startOpen: Boolean, question: String, hint: String?) {
    var open by rememberSaveable(kind) { mutableStateOf(startOpen) }
    val (low, high) = Nutrition.effects(kind)
    Column(Modifier.padding(top = 8.dp)) {
        Text("ⓘ $question", color = if (open) TextPrimary else TextSecondary, fontSize = TextSize.Caption,
            modifier = Modifier.clip(RoundedCornerShape(Corner.Bar)).clickable { open = !open }.padding(vertical = 4.dp))
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                listOf(Triple(t("ZU WENIG", "TOO LITTLE"), low, RecYellow), Triple(t("ZU VIEL", "TOO MUCH"), high, FatColor)).forEach { (h, txt, c) ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(10.dp)) {
                        Text(h, color = c, fontSize = TextSize.Label, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(txt, color = TextPrimary, fontSize = TextSize.Caption, lineHeight = 17.sp)
                    }
                }
            }
        }
        hint?.let {
            Text(t("Dein Tag: ", "Your day: ") + it, color = TextPrimary, fontSize = TextSize.Caption, lineHeight = 17.sp,
                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(RecYellow.copy(alpha = 0.13f)).padding(10.dp))
        }
    }
}

@Composable
private fun Bar(f: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(color))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacroChips(d: Nutrition.Day) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple(t("Eiweiß", "Protein"), d.eatenProtein, d.protein), Triple(t("KH", "Carbs"), d.eatenCarbs, d.carbs), Triple(t("Fett", "Fat"), d.eatenFat, d.fat))
            .forEach { (l, v, tg) ->
                Text("$l ${g(v)}" + (tg?.let { " / ${g(it.grams)} g" } ?: " g"), color = TextPrimary, fontSize = TextSize.Caption,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(CardBg2).padding(horizontal = 10.dp, vertical = 5.dp))
            }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    Text(t("＋ Mahlzeit eintragen", "＋ Log a meal"), color = OnText, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(TextPrimary).clickable(onClick = onClick).padding(10.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun Tip(text: String) {
    Text(text, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(RecYellow.copy(alpha = 0.14f)).padding(12.dp))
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
                Text(label, color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.width(96.dp))
                Box(Modifier.weight(1f).height(14.dp)) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                        val x = (start / scale).toFloat() * size.width
                        val w = (len / scale).toFloat() * size.width
                        drawRoundRect(color, topLeft = androidx.compose.ui.geometry.Offset(x, 0f), size = androidx.compose.ui.geometry.Size(w.coerceAtLeast(2f), size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
                    }
                }
                Text(value, color = valueColor, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.widthIn(min = 62.dp))
            }
        }
        line(t("Grundumsatz", "Resting"), 0.0, bmr, Track, kcal(bmr))
        line(t("+ Training", "+ Training"), bmr, tr, LoadBlue, "+" + kcal(tr))
        line(t("+ Alltag", "+ Everyday"), bmr + tr, ev, Teal, "+" + kcal(ev))
        d.planned?.let { pl -> line(t("+ Geplant", "+ Planned"), bmr + tr + ev, pl, RecGreen.copy(alpha = 0.45f), "≈ +" + kcal(pl)) }
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(Track))
        line(t("Verbrauch", "Burn"), 0.0, burn, TextSecondary.copy(alpha = 0.5f), kcal(burn), bold = true)
        if (d.kcalGoal != null) line(t("Dein Ziel", "Your target"), 0.0, d.kcalGoal, TextSecondary.copy(alpha = 0.3f), kcal(d.kcalGoal), bold = true)
        line(t("Gegessen", "Eaten"), 0.0, d.eatenKcal, RecGreen, kcal(d.eatenKcal), bold = true, valueColor = RecGreen)
        d.open?.takeIf { it > 0 }?.let { line(t("Offen", "Left"), d.eatenKcal, it, RecYellow.copy(alpha = 0.6f), kcal(it), valueColor = RecYellow) }
        Spacer(Modifier.height(4.dp))
        Text(listOfNotNull(
            d.trainingLabel?.let { t("Training: $it.", "Training: $it.") },
            d.plannedLabel?.let { t("Geplant: $it (geschätzt, wird nach der Einheit durch den echten Wert ersetzt).", "Planned: $it (estimated, replaced by the real value after the session).") },
            if (d.partial) t("Der Alltag zählt bis Mitternacht weiter.", "Everyday activity keeps counting until midnight.") else null,
        ).joinToString(" "), color = TextSecondary, fontSize = TextSize.Label)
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
                    Text(label, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    Text(g(eaten), color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(" / ${g(target.grams)} g", color = TextSecondary, fontSize = TextSize.Footnote)
                }
                Spacer(Modifier.height(5.dp))
                Bar((eaten / target.grams).toFloat(), color)
                Text(target.reason, color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Meals(meals: List<Nutrition.Meal>, onMeal: ((Nutrition.Meal) -> Unit)? = null) {
    Column {
        Caps(t("Mahlzeiten", "Meals"), area = Area.NUTRITION)
        Spacer(Modifier.height(4.dp))
        meals.forEachIndexed { i, m ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Track))
            var full by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(m.time?.let { "%d:%02d".format(it.hour, it.minute) } ?: "–", color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.width(48.dp))
                    Column(Modifier.weight(1f)) {
                        // Lange Beschreibungen auf zwei Zeilen kürzen, Tipp zeigt alles
                        Text(m.description, color = TextPrimary, fontSize = TextSize.Footnote, maxLines = if (full) Int.MAX_VALUE else 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.clickable { full = !full })
                        Text(Nutrition.mealLabel(m.mealType), color = TextSecondary, fontSize = TextSize.Label)
                    }
                    Text(m.kcal?.let { "${kcal(it)} kcal" } ?: "", color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 8.dp))
                    // Plus: nochmal essen oder die Menge anpassen
                    if (onMeal != null && m.kcal != null) Box(Modifier.padding(start = 10.dp).size(30.dp).clip(CircleShape).background(CardBg2)
                        .clickable { onMeal(m) }.semantics { contentDescription = t("Menge oder nochmal: ${m.description}", "Amount or again: ${m.description}") },
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    }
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
        Text(label, color = color, fontSize = TextSize.Label, fontWeight = FontWeight.Bold)
        Text(" ${grams?.let { g(it) } ?: "–"} g", color = TextPrimary, fontSize = TextSize.Label)
    }
}

// ---------- Mahlzeit eintragen ----------

@Composable
fun FoodSheet(ui: NutritionUi, today: java.time.LocalDate = java.time.LocalDate.now(), onClose: () -> Unit) {
    // Abstände der Systemleisten aus dem App-Fenster lesen – im Dialogfenster selbst kommen sie nicht zuverlässig an
    val bars = androidx.compose.foundation.layout.WindowInsets.systemBars.asPaddingValues()
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Bg).padding(bars).imePadding()) {
            FoodSheetContent(ui, today, onClose)
        }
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
        Column(Modifier.padding(16.dp).fillMaxWidth().card().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Mahlzeit eintragen", "Log a meal"), color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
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
                Text(t("Lange drücken zum Entfernen", "Long-press to remove"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
            }
            if (ui.recent.isNotEmpty()) Column {
                Caps(t("Zuletzt", "Recent"))
                ui.recent.forEach { (date, r) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(when (date) { today.minusDays(1) -> t("gestern", "yesterday"); else -> "${date.dayOfMonth}.${date.monthValue}." },
                            color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.width(56.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.name, color = TextPrimary, fontSize = TextSize.Footnote, maxLines = 2)
                            Text(t("${kcal(r.kcal)} kcal · ${g(r.protein)} g E · ${g(r.carbs)} g KH", "${kcal(r.kcal)} kcal · ${g(r.protein)} g P · ${g(r.carbs)} g C"), color = TextSecondary, fontSize = TextSize.Label)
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
                    Text(t("Als Favorit merken", "Save as favourite"), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.clickable { fav = !fav })
                }
                val ready = desc.isNotBlank() && k.isNotBlank() && !busy
                Text(t("Eintragen", "Log"), color = if (ready) OnText else TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(if (ready) TextPrimary else Track)
                        .clickable(enabled = ready) {
                            log(Nutrition.Favorite(desc.trim(), k.toDouble(), p.toDoubleOrNull() ?: 0.0, c.toDoubleOrNull() ?: 0.0, f.toDoubleOrNull() ?: 0.0), fav)
                            desc = ""; k = ""; p = ""; c = ""; f = ""; fav = false
                        }.padding(12.dp))
            }
            status?.let { Text(it, color = if (it.startsWith("✓")) RecGreen else TextSecondary, fontSize = TextSize.Footnote) }
            Text(t("Die Nährwerte gibst du selbst ein. Gespeichert wird in deinem Ernährungsprotokoll bei athletedata.",
                "You enter the nutrition values yourself. They are saved to your athletedata food log."), color = TextSecondary, fontSize = TextSize.Label)
        }
    }
}

/** Mahlzeit nochmal eintragen oder die Menge des Eintrags ändern – in Portionen. */
@Composable
fun MealSheet(m: Nutrition.Meal, ui: NutritionUi, onClose: () -> Unit) {
    val bars = androidx.compose.foundation.layout.WindowInsets.systemBars.asPaddingValues()
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Bg.copy(alpha = 0.6f)).padding(bars).clickable(onClick = onClose),
            contentAlignment = Alignment.BottomCenter) {
            // Tipps ins Blatt selbst schlucken – sonst schließt ein Tipp auf eine leere Stelle das Fenster
            Box(Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}) {
                MealSheetContent(m, ui, onClose)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealSheetContent(m: Nutrition.Meal, ui: NutritionUi, onClose: () -> Unit = {}, startFactor: Double = 1.0) {
    var factor by remember { mutableStateOf(startFactor) }
    var meal by remember { mutableStateOf(Nutrition.mealFor(java.time.LocalTime.now())) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val p = Nutrition.portion(m, factor)
    fun done(ok: Boolean, okText: String) {
        busy = false
        status = if (ok) okText else t("Nicht gespeichert. Bitte Verbindung prüfen.", "Not saved. Please check your connection.")
        if (ok) onClose()
    }
    Column(Modifier.padding(12.dp).fillMaxWidth().card().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Caps(t("Wie viel?", "How much?"), area = Area.NUTRITION)
                Spacer(Modifier.height(4.dp))
                Text(m.description, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold, maxLines = 3,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextSecondary) }
        }
        // Portionen: Stepper in Viertelschritten, darunter Schnellwahl
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun step(label: String, desc: String, enabled: Boolean, onClick: () -> Unit) =
                Box(Modifier.size(48.dp).clip(CircleShape).background(if (enabled) CardBg2 else Track.copy(alpha = 0.4f))
                    .clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (enabled) TextPrimary else TextSecondary, fontSize = TextSize.Title1, fontWeight = FontWeight.Bold)
                }
            step("−", t("Weniger", "Less"), factor > 0.25) { factor = (factor - 0.25).coerceAtLeast(0.25) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${Nutrition.factorLabel(factor)}×", color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(if (factor == 1.0) t("so wie eingetragen", "as logged") else t("der eingetragenen Menge", "of the logged amount"), color = TextSecondary, fontSize = TextSize.Caption)
            }
            step("+", t("Mehr", "More"), factor < 10) { factor = (factor + 0.25).coerceAtMost(10.0) }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.5, 1.0, 1.5, 2.0, 3.0).forEach { f -> Chip("${Nutrition.factorLabel(f)}×", factor == f) { factor = f } }
        }
        // Was das ergibt
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${kcal(p.kcal)} kcal", color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MacroChip(t("E", "P"), p.protein, ProteinColor)
                MacroChip(t("KH", "C"), p.carbs, RecYellow)
                MacroChip(t("F", "F"), p.fat, FatColor)
            }
        }
        // Nochmal essen
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("breakfast", "lunch", "dinner", "snack").forEach { mt -> Chip(Nutrition.mealLabel(mt), mt == meal) { meal = mt } }
            }
            Text(t("Nochmal eintragen", "Log again") + " · ${kcal(p.kcal)} kcal", color = if (!busy) OnText else TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(if (!busy) TextPrimary else Track)
                    .clickable(enabled = !busy) {
                        busy = true; status = t("Wird eingetragen …", "Logging …")
                        ui.onLog(p, meal, false) { ok -> done(ok, t("✓ Eingetragen", "✓ Logged")) }
                    }.padding(12.dp))
        }
        // Eigene Einträge: Menge korrigieren oder löschen
        if (m.id != null) {
            val changed = factor != 1.0
            Text(if (changed) t("Diesen Eintrag auf ${Nutrition.factorLabel(factor)}× ändern", "Change this entry to ${Nutrition.factorLabel(factor)}×")
                else t("Menge dieses Eintrags ändern: erst oben wählen", "Change this entry's amount: pick it above first"),
                color = if (changed && !busy) TextPrimary else TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile))
                    .background(if (changed) CardBg2 else Color.Transparent)
                    .clickable(enabled = changed && !busy) {
                        busy = true; status = t("Wird geändert …", "Updating …")
                        ui.onUpdate(m.id, p) { ok -> done(ok, t("✓ Geändert", "✓ Updated")) }
                    }.padding(12.dp))
            Text(if (confirmDelete) t("Wirklich löschen? Nochmal tippen", "Really delete? Tap again") else t("Eintrag löschen", "Delete entry"),
                color = RecRed, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable(enabled = !busy) {
                    if (!confirmDelete) confirmDelete = true
                    else { busy = true; status = t("Wird gelöscht …", "Deleting …"); ui.onDelete(m.id) { ok -> done(ok, t("✓ Gelöscht", "✓ Deleted")) } }
                }.padding(8.dp))
        } else Text(t("Dieser Eintrag kommt aus einer verbundenen App – ändern kannst du ihn dort.", "This entry comes from a connected app – change it there."),
            color = TextSecondary, fontSize = TextSize.Label)
        status?.let { Text(it, color = if (it.startsWith("✓")) RecGreen else TextSecondary, fontSize = TextSize.Footnote) }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Chip(label: String, selected: Boolean, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Text(label, color = if (selected) OnText else TextPrimary, fontSize = TextSize.Footnote,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) TextPrimary else CardBg2)
            .then(if (onLong != null) Modifier.combinedClickable(onLongClick = onLong, onClick = onClick) else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
private fun Field(v: String, on: (String) -> Unit, label: String, modifier: Modifier, number: Boolean = false) {
    OutlinedTextField(v, on, modifier, label = { Text(label, fontSize = TextSize.Caption, maxLines = 1) }, singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
            focusedBorderColor = RecGreen, unfocusedBorderColor = Track, focusedLabelColor = RecGreen, unfocusedLabelColor = TextSecondary, cursorColor = RecGreen))
}
