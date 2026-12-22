package health.athletedata.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.Race
import health.athletedata.app.RaceFuel
import health.athletedata.app.t
import kotlin.math.roundToInt

/** Alles, was die Verpflegungs-Ansicht braucht – Daten und Aktionen, damit die Saison-Ansicht ohne ViewModel testbar bleibt. */
class FuelUi(
    val mainRace: Race,
    val main: RaceFuel.Plan?,
    val prep: Map<Race, RaceFuel.Plan?> = emptyMap(),
    val weather: (Race) -> AppViewModel.RaceWeather = { AppViewModel.RaceWeather(20.0, false, null) },
    val tests: List<RaceFuel.SweatTest> = emptyList(),
    val candidates: Load<List<RaceFuel.Candidate>> = Load.Idle,
    val onTemp: (Race, Double) -> Unit = { _, _ -> },
    val onForecast: (Race, String) -> Unit = { _, _ -> },
    val onFind: () -> Unit = {},
    val onAddTest: (RaceFuel.SweatTest) -> Unit = {},
    val onRemoveTest: (RaceFuel.SweatTest) -> Unit = {},
    val initiallyExpanded: Boolean = false,
)

private val SwimBlue = Color(0xFF3FC1E8)
private val RunOrange = Color(0xFFFF8A3D)
private fun phaseColor(key: String) = when (key) { "swim" -> SwimBlue; "ride" -> RecGreen; "run" -> RunOrange; "pre" -> TextPrimary; else -> TextSecondary }
private fun l1(v: Double) = String.format(health.athletedata.app.I18n.locale, "%.1f", v)
private fun num(s: String) = s.replace(',', '.').trim().toDoubleOrNull()

@Composable
private fun field(value: String, label: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, label = { Text(label, fontSize = TextSize.Label) }, singleLine = true, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = TextStyle(fontSize = TextSize.Body, color = TextPrimary),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) =
    Text(text, color = if (selected) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (selected) TextPrimary else CardBg2).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp))

/** Hauptrennen: einklappbare Karte unter der geschätzten Zielzeit. */
@Composable
fun RaceFuelCard(f: FuelUi?) {
    val plan = f?.main ?: return
    var open by rememberSaveable { mutableStateOf(f.initiallyExpanded) }
    DarkCard {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Caps(t("Verpflegung im Rennen", "Race fueling"), info = Info.RACE_FUEL)
                Spacer(Modifier.height(6.dp))
                Text(t("≈ ${plan.carbsG} g Kohlenhydrate", "≈ ${plan.carbsG} g carbs"), color = TextPrimary, fontSize = if (open) 30.sp else 22.sp,
                    fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(listOfNotNull(t("${l1(plan.fluidL)} l trinken", "drink ${l1(plan.fluidL)} l"),
                    plan.sodiumMg.takeIf { it > 0 }?.let { t("${l1(it / 1000.0)} g Natrium", "${l1(it / 1000.0)} g sodium") }).joinToString(" · "),
                    color = TextSecondary, fontSize = TextSize.Footnote)
            }
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) t("Einklappen", "Collapse") else t("Aufklappen", "Expand"), tint = TextSecondary)
        }
        AnimatedVisibility(open) {
            Column {
                RaceFuelBody(plan, f.mainRace, f)
                Spacer(Modifier.height(14.dp))
                SweatTestSection(f)
                Spacer(Modifier.height(12.dp))
                IconLine(Sym.Lab, t("Im Training testen: lange Einheiten mit genau dieser Menge fahren und laufen – am Renntag nichts Neues.",
                    "Test it in training: do long sessions with exactly these amounts – nothing new on race day."), TextPrimary,
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(12.dp), fontSize = TextSize.Caption, iconColor = RecYellow)
                Spacer(Modifier.height(6.dp))
                Text(t("Richtwerte aus Sportwissenschaft und deinen Daten, keine Ernährungsberatung.", "Guide values from sports science and your data, not nutrition advice."),
                    color = TextSecondary, fontSize = TextSize.Label)
            }
        }
    }
}

/** Kurzfassung für ein Vorbereitungsrennen; antippen klappt den ganzen Plan auf. */
@Composable
fun RaceFuelShort(r: Race, plan: RaceFuel.Plan, f: FuelUi, modifier: Modifier = Modifier) {
    var open by rememberSaveable(r.name + r.date) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Sym.Fuel, null, tint = RecYellow, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(plan.short.first, color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
                Text(plan.short.second, color = TextSecondary, fontSize = TextSize.Label)
            }
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary)
        }
        AnimatedVisibility(open) { Column(Modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp)) { RaceFuelBody(plan, r, f) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RaceFuelBody(plan: RaceFuel.Plan, r: Race, f: FuelUi) {
    val w = f.weather(r)
    val days = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), r.date)
    Spacer(Modifier.height(10.dp))
    Text(t("Berechnet aus: ", "Based on: ") + plan.basis, color = TextSecondary, fontSize = TextSize.Label)
    Spacer(Modifier.height(10.dp))
    // Temperatur am Renntag
    Text(t("Temperatur am Renntag", "Race-day temperature"), color = TextSecondary, fontSize = TextSize.Caption)
    Spacer(Modifier.height(6.dp))
    var askPlace by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(10.0, 15.0, 20.0, 25.0, 30.0).forEach { c ->
            Chip("${c.roundToInt()} °C", !w.forecast && (w.tempC - c).let { it > -2.5 && it <= 2.5 }) { f.onTemp(r, c) }
        }
        if (days in 0..16) Chip(if (w.forecast) t("Vorhersage ${w.tempC.roundToInt()} °C", "Forecast ${w.tempC.roundToInt()} °C") else t("Vorhersage", "Forecast"), w.forecast) {
            if (w.place != null && !askPlace) f.onForecast(r, w.place) else askPlace = true
        }
    }
    if (days > 16) Text(t("Die Vorhersage gibt es ab 16 Tagen vor dem Rennen.", "The forecast is available from 16 days before the race."), color = TextSecondary, fontSize = TextSize.Label,
        modifier = Modifier.padding(top = 4.dp))
    if (askPlace) {
        var place by remember { mutableStateOf(w.place ?: "") }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            field(place, t("Ort des Rennens", "Race location"), Modifier.weight(1f)) { place = it }
            Text("OK", color = RecGreen, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile))
                .clickable { if (place.isNotBlank()) { f.onForecast(r, place.trim()); askPlace = false } }.padding(8.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    Timeline(plan)
    Spacer(Modifier.height(6.dp))
    plan.phases.filter { it.title.isNotEmpty() }.forEach { p ->
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
            Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(phaseColor(p.key)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(p.title, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    Text(p.rate, color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                }
                Text(p.time, color = TextSecondary, fontSize = TextSize.Label)
                p.lines.forEach { Text("• $it", color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
    }
}

/** Zeitleiste in den Farben der Zielzeit; jeder Strich = etwas nehmen. */
@Composable
private fun Timeline(plan: RaceFuel.Plan) {
    val legs = plan.phases.filter { it.sec > 0 }
    Row(Modifier.fillMaxWidth().height(22.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        legs.forEach { p ->
            val c = phaseColor(p.key)
            Box(Modifier.weight(p.sec.toFloat()).fillMaxHeight().padding(vertical = 4.dp).clip(RoundedCornerShape(Corner.Bar)).background(c.copy(alpha = 0.35f))) {
                if (p.ticks > 0) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    repeat(p.ticks) { Box(Modifier.width(2.dp).height(10.dp).background(c)) }
                }
            }
        }
    }
    Text(t("Jeder Strich = etwas nehmen (Rad alle 20 min, Laufen an jeder Verpflegung)", "Each tick = take something (bike every 20 min, run at every aid station)"),
        color = TextSecondary, fontSize = TextSize.Label)
}

/** Schweißtest: Wiegung vor und nach einer Einheit → persönliche Schweißrate. */
@Composable
private fun SweatTestSection(f: FuelUi) {
    Text(t("SCHWEISSTEST", "SWEAT TEST"), color = TextSecondary, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
    Spacer(Modifier.height(4.dp))
    Text(t("Wieg dich direkt vor und nach einer langen Einheit (abgetrocknet, gleiche Kleidung) und trag ein, wie viel du getrunken hast. " +
        "Daraus rechnet die App deine Schweißrate – mehrere Tests bei verschiedenen Temperaturen machen Flüssigkeit und Natrium genauer.",
        "Weigh yourself right before and after a long session (towelled dry, same clothes) and enter how much you drank. " +
            "The app works out your sweat rate from that – several tests at different temperatures make fluid and sodium more accurate."),
        color = TextSecondary, fontSize = TextSize.Caption)
    f.tests.forEach { s ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Sym.Drop, null, tint = LoadBlue, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(t("${l1(s.rateLph)} l/h bei ${s.tempC.roundToInt()} °C", "${l1(s.rateLph)} l/h at ${s.tempC.roundToInt()} °C"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                Text(listOf(prettyDate(s.date), s.name).filter { it.isNotBlank() }.joinToString(" · "), color = TextSecondary, fontSize = TextSize.Label)
            }
            Icon(Icons.Filled.Close, t("Entfernen", "Remove"), tint = TextSecondary, modifier = Modifier.clip(CircleShape).clickable { f.onRemoveTest(s) }.padding(6.dp).size(16.dp))
        }
    }
    Spacer(Modifier.height(8.dp))
    var manual by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(t("Einheit mit Wiegung suchen", "Find session with weigh-ins"), false) { f.onFind() }
        Chip(t("Selbst eintragen", "Enter manually"), manual) { manual = !manual }
    }
    when (val c = f.candidates) {
        is Load.Loading -> Text(t("Suche Wiegungen und Einheiten der letzten 30 Tage …", "Looking for weigh-ins and sessions in the last 30 days …"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
        is Load.Ok -> if (c.value.isEmpty()) Text(t("Keine Einheit mit Wiegung direkt davor und danach gefunden (bis 2 h Abstand, z. B. mit Withings).",
            "No session found with a weigh-in right before and after (up to 2 h apart, e.g. with Withings)."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
        else c.value.filter { cand -> f.tests.none { it.date == cand.date && it.name == cand.name } }.forEach { cand -> CandidateRow(cand, f) }
        else -> {}
    }
    if (manual) ManualTest(f) { manual = false }
}

@Composable
private fun CandidateRow(c: RaceFuel.Candidate, f: FuelUi) {
    var drank by remember { mutableStateOf("") }
    var temp by remember { mutableStateOf(c.tempC?.roundToInt()?.toString() ?: "") }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(10.dp)) {
        Text("${prettyDate(c.date)} · ${c.name}", color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
        Text("${health.athletedata.app.TriEstimate.hm(c.hours * 3600)} h · ${l1(c.before)} → ${l1(c.after)} kg", color = TextSecondary, fontSize = TextSize.Caption)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            field(drank, t("getrunken (ml)", "drank (ml)"), Modifier.weight(1f)) { drank = it }
            field(temp, "°C", Modifier.width(76.dp)) { temp = it }
            val rate = num(drank)?.let { RaceFuel.SweatTest.rate(c.before, c.after, it / 1000, c.hours) }
            Text(t("Übernehmen", "Add"), color = if (rate != null) RecGreen else TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable(enabled = rate != null) {
                    f.onAddTest(RaceFuel.SweatTest(c.date, c.name, rate!!, num(temp) ?: 20.0, c.kcalPerH))
                }.padding(8.dp))
        }
    }
}

@Composable
private fun ManualTest(f: FuelUi, onDone: () -> Unit) {
    var before by remember { mutableStateOf("") }; var after by remember { mutableStateOf("") }
    var drank by remember { mutableStateOf("") }; var minutes by remember { mutableStateOf("") }; var temp by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            field(before, t("vorher (kg)", "before (kg)"), Modifier.weight(1f)) { before = it }
            field(after, t("nachher (kg)", "after (kg)"), Modifier.weight(1f)) { after = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            field(drank, t("getrunken (ml)", "drank (ml)"), Modifier.weight(1f)) { drank = it }
            field(minutes, t("Dauer (min)", "duration (min)"), Modifier.weight(1f)) { minutes = it }
            field(temp, "°C", Modifier.weight(0.7f)) { temp = it }
        }
        val b = num(before); val a = num(after); val d = num(drank); val m = num(minutes)
        val rate = if (b != null && a != null && d != null && m != null) RaceFuel.SweatTest.rate(b, a, d / 1000, m / 60) else null
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(rate?.let { t("= ${l1(it)} l Schweiß pro Stunde", "= ${l1(it)} l sweat per hour") } ?: t("Alle Felder ausfüllen", "Fill in all fields"),
                color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
            Text(t("Übernehmen", "Add"), color = if (rate != null) RecGreen else TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable(enabled = rate != null) {
                    f.onAddTest(RaceFuel.SweatTest(java.time.LocalDate.now().toString(), t("Eigener Test", "Own test"), rate!!, num(temp) ?: 20.0, null)); onDone()
                }.padding(8.dp))
        }
    }
}
