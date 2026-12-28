package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Analysis
import health.athletedata.app.Analysis.Tone
import health.athletedata.app.Load
import health.athletedata.app.t
import org.json.JSONObject
import kotlin.math.roundToInt

private val EasyC get() = RecGreen
private val ModC get() = RecYellow
private val HardC get() = RecRed

private fun toneColor(t: Tone) = when (t) { Tone.GOOD -> RecGreen; Tone.OK -> TextSecondary; Tone.WARN -> RecYellow }

@Composable
private fun VerdictText(v: Analysis.Verdict?) {
    v ?: return
    Spacer(Modifier.height(10.dp))
    Text(v.text, color = if (v.tone == Tone.OK) TextPrimary else toneColor(v.tone), fontSize = TextSize.Footnote)
}

/** Auswertungen in der Übersicht: Intensität, Belastungsbalance, Effizienz. */
@Composable
fun AnalysisCards(o: JSONObject?) {
    o ?: return
    Analysis.intensity(o.optJSONObject("intensity"))?.let { IntensityCard(it) }
    // Die nächsten beiden sind Fachwerte: unter „Einfach“ genügt locker gegen hart
    if (health.athletedata.app.Detail.simple) return
    Analysis.balance(o.optJSONObject("balance"))?.let { BalanceCard(it) }
    Analysis.efficiency(o.optJSONObject("efficiency")).takeIf { it.isNotEmpty() }?.let { EfficiencyCard(it) }
}

@Composable
private fun StackBar(easy: Int, mod: Int, hard: Int, h: Int = 18) {
    Canvas(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape((h / 2).dp))) {
        val sum = (easy + mod + hard).coerceAtLeast(1).toFloat()
        var x = 0f
        listOf(easy to EasyC, mod to ModC, hard to HardC).forEach { (v, c) ->
            val w = size.width * v / sum
            drawRect(c, Offset(x, 0f), Size(w, size.height)); x += w
        }
    }
}

@Composable
private fun Legend3(easy: Int?, mod: Int?, hard: Int?) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(Triple(t("Locker", "Easy"), easy, EasyC), Triple(t("Mittel", "Moderate"), mod, ModC), Triple(t("Hart", "Hard"), hard, HardC)).forEach { (l, v, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(c))
                Spacer(Modifier.width(6.dp))
                Text(l + (v?.let { " $it %" } ?: ""), color = TextPrimary, fontSize = TextSize.Footnote)
            }
        }
    }
}

@Composable
fun IntensityCard(i: Analysis.Intensity) {
    DarkCard {
        Caps(t("Locker vs. hart", "Easy vs. hard"), info = Info.INTENSITY)
        Text(t("Zeit in Pulszonen · Ziel etwa 80 % locker", "Time in HR zones · aim for about 80 % easy"), color = TextSecondary, fontSize = TextSize.Caption)
        if (i.easy != null && i.moderate != null && i.hard != null) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${i.easy}", color = EasyC, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(" / ${i.moderate + i.hard}", color = TextPrimary, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(8.dp))
            StackBar(i.easy, i.moderate, i.hard)
            Legend3(i.easy, i.moderate, i.hard)
        }
        if (i.weeks.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Caps(t("Pro Woche", "Per week"))
            i.weeks.takeLast(8).forEach { w ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${w.start.dayOfMonth}.${w.start.monthValue}.", color = TextSecondary, fontSize = TextSize.Caption, fontFamily = NumberFont, modifier = Modifier.width(52.dp))
                    Box(Modifier.weight(1f)) { StackBar(w.easy, w.moderate, w.hard, h = 10) }
                    Text("${w.easy} %", color = TextPrimary, fontSize = TextSize.Footnote, fontFamily = NumberFont, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
                }
            }
            if (i.easy == null) Legend3(null, null, null)
        }
        if (i.lowCoverage) {
            Spacer(Modifier.height(10.dp))
            Text(t("Nur ${i.measured} von ${i.total} Ausdauereinheiten haben Pulszonen – zu wenig für eine Gesamtaussage. Fehlende Wochen sind nicht gemessen, nicht leer.",
                "Only ${i.measured} of ${i.total} endurance sessions have HR zones – too few for an overall verdict. Missing weeks weren't measured, they aren't empty."),
                color = TextSecondary, fontSize = TextSize.Caption)
        }
        VerdictText(i.verdict)
    }
}

@Composable
fun BalanceCard(b: Analysis.Balance) {
    val sportColors = mapOf("ride" to RecGreen, "run" to Color(0xFFFF8A3D), "swim" to Color(0xFF3FC1E8), "strength" to Color(0xFFB57BFF))
    DarkCard {
        Caps(t("Belastungsbalance", "Load balance"), info = Info.LOAD_BALANCE)
        Spacer(Modifier.height(12.dp))
        val zoneTxt = b.acwr?.let { listOf(t("niedrig", "low"), t("im grünen Bereich", "in the sweet spot"), t("hoch", "high"), t("sehr hoch", "very high"))[Analysis.acwrZone(it)] }
        val zoneCol = b.acwr?.let { listOf(LoadBlue, RecGreen, RecYellow, RecRed)[Analysis.acwrZone(it)] } ?: TextPrimary
        MetricRow(
            { m -> Metric(t("Akut : Chronisch", "Acute : chronic"), b.acwr.fmt(2).takeIf { b.acwr != null } ?: "–", m, sub = zoneTxt, color = zoneCol) },
            { m -> Metric(t("Gleichförmigkeit", "Monotony"), b.monotony?.fmt(1) ?: "–", m, sub = t("ab 2 auffällig", "2+ is a flag"), color = if ((b.monotony ?: 0.0) > 2) RecYellow else null) },
        )
        b.acwr?.let { a ->
            Spacer(Modifier.height(12.dp))
            // Skala 0,4–1,8 mit grünem Bereich 0,8–1,3
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val lo = 0.4; val hi = 1.8
                fun x(v: Double) = (size.width * ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0)).toFloat()
                drawRoundRect(Track, size = size, cornerRadius = CornerRadius(size.height / 2))
                drawRect(RecGreen.copy(alpha = 0.3f), Offset(x(0.8), 0f), Size(x(1.3) - x(0.8), size.height))
                drawRect(RecYellow.copy(alpha = 0.25f), Offset(x(1.3), 0f), Size(x(1.5) - x(1.3), size.height))
                drawCircle(zoneCol, size.height / 2 + 2, Offset(x(a), size.height / 2))
            }
            Row(Modifier.fillMaxWidth()) {
                Text("0,4", color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
                Text("0,8 – 1,3", color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("1,8", color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            }
        }
        if (b.daily.size >= 7) {
            Spacer(Modifier.height(12.dp))
            Caps(t("Tägliche Belastung", "Daily load"))
            Spacer(Modifier.height(6.dp))
            val max = b.daily.maxOf { it.second }.coerceAtLeast(1.0)
            Canvas(Modifier.fillMaxWidth().height(48.dp)) {
                val n = b.daily.size; val slot = size.width / n; val bw = slot * 0.7f
                b.daily.forEachIndexed { idx, (_, v) ->
                    val h = (size.height * v / max).toFloat().coerceAtLeast(if (v > 0) 2f else 1f)
                    drawRoundRect(if (v > 0) LoadBlue else Track, Offset(idx * slot + (slot - bw) / 2, size.height - h), Size(bw, h), CornerRadius(2f))
                }
            }
        }
        if (b.split.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Caps(t("Belastung nach Sportart", "Load by sport"))
            Spacer(Modifier.height(6.dp))
            Canvas(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(Corner.Bar))) {
                var x = 0f
                b.split.forEach { (k, v) -> val w = size.width * v.toFloat(); drawRect(sportColors[k] ?: TextSecondary, Offset(x, 0f), Size(w, size.height)); x += w }
            }
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                b.split.forEach { (k, v) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(sportColors[k] ?: TextSecondary))
                        Spacer(Modifier.width(6.dp))
                        Text("${Analysis.sportName(k)} ${(v * 100).roundToInt()} %", color = TextPrimary, fontSize = TextSize.Footnote)
                    }
                }
            }
            if (b.mixed) Text(t("Die Werte oben gelten für die Gesamtbelastung aller Sportarten zusammen.", "The values above are for the combined load of all sports."),
                color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
        }
        VerdictText(b.verdict)
    }
}

@Composable
fun EfficiencyCard(list: List<Analysis.EfSport>) {
    DarkCard {
        Caps(t("Effizienz-Trend", "Efficiency trend"), info = Info.EF_TREND)
        Text(t("Leistung pro Herzschlag · Wochenmittel", "Output per heartbeat · weekly median"), color = TextSecondary, fontSize = TextSize.Caption)
        list.forEach { e ->
            val v = Analysis.efVerdict(e)
            val col = when (e.label) { "improving" -> RecGreen; "declining" -> RecYellow; else -> LoadBlue }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Analysis.sportName(e.sport), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(e.changePct?.let { (if (it > 0) "+" else "") + it.fmt(1) + " %" } ?: "–", color = if (e.changePct == null) TextSecondary else col,
                    fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
            Text("${e.weeks.last().second.fmt(2)} ${e.unit} · ${t("${e.sessions} Einheiten", "${e.sessions} sessions")}", color = TextSecondary, fontSize = TextSize.Label)
            Spacer(Modifier.height(6.dp))
            val vals = e.weeks.map { it.second }
            val lo = vals.min(); val hi = vals.max().coerceAtLeast(lo + 0.01)
            Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                fun p(i: Int) = Offset(size.width * i / (vals.size - 1).coerceAtLeast(1), (size.height - 4 - (size.height - 8) * (vals[i] - lo) / (hi - lo)).toFloat())
                val path = androidx.compose.ui.graphics.Path().apply { moveTo(p(0).x, p(0).y); for (i in 1 until vals.size) lineTo(p(i).x, p(i).y) }
                drawPath(path, col, style = Stroke(width = 2.5.dp.toPx()))
                vals.indices.forEach { drawCircle(col, 2.5.dp.toPx(), p(it)) }
            }
            Text(v.text, color = if (v.tone == Tone.WARN) RecYellow else TextPrimary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// ---------- Ziel-Check ----------

/** Zustand und Aktionen des Ziel-Checks in der Saison-Ansicht. */
class GoalUi(
    val state: Load<Analysis.GoalResult>,
    val current: (Analysis.GoalMetric) -> Double?,
    val weeksToRace: Int?,
    val onCheck: (Analysis.GoalMetric, Double, Double, Int) -> Unit,
    val onReset: () -> Unit,
)

@Composable
private fun Field(v: String, set: (String) -> Unit, label: String, modifier: Modifier, number: Boolean = false) =
    OutlinedTextField(v, set, label = { Text(label, fontSize = TextSize.Label) }, singleLine = true, modifier = modifier,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))

@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(containerColor = CardBg2, labelColor = TextSecondary,
    selectedContainerColor = TextPrimary, selectedLabelColor = OnText)

@Composable
fun GoalCheckCard(g: GoalUi, initialTarget: String = "") {
    var metric by rememberSaveable { mutableStateOf(Analysis.GoalMetric.FTP) }
    var cur by rememberSaveable(metric) { mutableStateOf(g.current(metric)?.let { Analysis.formatGoalValue(metric, it).removeSuffix(" W") }.orEmpty()) }
    var target by rememberSaveable(metric) { mutableStateOf(initialTarget) }
    var weeks by rememberSaveable { mutableStateOf(g.weeksToRace?.coerceIn(1, 104)?.toString() ?: "12") }
    DarkCard {
        Caps(t("Ziel-Check", "Goal check"), info = Info.GOAL_CHECK)
        Text(t("Ist dein Ziel in der Zeit realistisch?", "Is your goal realistic in the time you have?"), color = TextSecondary, fontSize = TextSize.Caption)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Analysis.GoalMetric.entries.forEach { m ->
                FilterChip(selected = metric == m, onClick = { metric = m; g.onReset() }, label = { Text(m.label) }, colors = chipColors(), border = null)
            }
        }
        val hint = if (metric.isTime) t("z. B. 1:45:00", "e.g. 1:45:00").let { if (metric == Analysis.GoalMetric.K5 || metric == Analysis.GoalMetric.K10) t("z. B. 22:30", "e.g. 22:30") else it } else "W"
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(cur, { cur = it; g.onReset() }, t("Jetzt", "Now") + " ($hint)", Modifier.weight(1f), number = !metric.isTime)
            Field(target, { target = it; g.onReset() }, t("Ziel", "Goal") + " ($hint)", Modifier.weight(1f), number = !metric.isTime)
            Field(weeks, { weeks = it.filter(Char::isDigit).take(3); g.onReset() }, t("Wochen", "Weeks"), Modifier.width(80.dp), number = true)
        }
        val c = Analysis.parseGoalValue(metric, cur); val tg = Analysis.parseGoalValue(metric, target); val w = weeks.toIntOrNull()
        Spacer(Modifier.height(10.dp))
        AppButton(onClick = { if (c != null && tg != null && w != null) g.onCheck(metric, c, tg, w) }, enabled = c != null && tg != null && (w ?: 0) > 0 && g.state !is Load.Loading,
            colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText)) {
            if (g.state is Load.Loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = OnText) else Text(t("Prüfen", "Check"))
        }
        (g.state as? Load.Ok)?.value?.let { r ->
            val col = when (r.realism) { Analysis.Realism.DONE, Analysis.Realism.REALISTIC -> RecGreen; Analysis.Realism.AMBITIOUS -> RecYellow; Analysis.Realism.UNLIKELY -> RecRed }
            Spacer(Modifier.height(14.dp))
            Text(when (r.realism) {
                Analysis.Realism.DONE -> t("Schon erreicht", "Already there"); Analysis.Realism.REALISTIC -> t("Realistisch", "Realistic")
                Analysis.Realism.AMBITIOUS -> t("Ehrgeizig", "Ambitious"); Analysis.Realism.UNLIKELY -> t("Sehr unwahrscheinlich", "Very unlikely")
            }, color = col, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
            Text(r.verdict.text, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            MetricRow(
                { m -> Metric(t("Pro Woche", "Per week"), (if (r.perWeekPct > 0) "+" else "") + r.perWeekPct.fmt(2) + " %", m, size = 18, color = col) },
                { m -> Metric(t("Std./Woche", "Hrs/week"), r.hoursPerWeek?.let { it.fmt(1) + " h" } ?: "–", m, size = 18, sub = t("Ø 4 Wochen", "4-week avg")) },
                { m -> Metric(if (health.athletedata.app.Detail.simple) "Fitness" else "CTL", r.ctl.fmt(), m, size = 18, sub = when (r.trend) { "rising" -> t("steigend", "rising"); "falling" -> t("fallend", "falling"); "stable" -> t("stabil", "stable"); else -> null }) },
            )
            if (r.evidence.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                r.evidence.forEach { Text("• $it", color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp)) }
            }
        }
    }
}

// ---------- Offizielles Ergebnis ----------

class ResultsUi(
    val state: Load<List<Analysis.RaceResult>>,
    val name: String,
    /** Vorschlag: letztes Rennen mit Ergebnis-Datenbank (Name, Jahr). */
    val suggestion: Pair<String, Int>?,
    val onLookup: (String, String, Int) -> Unit,
    val onReset: () -> Unit,
)

@Composable
fun RaceResultCard(r: ResultsUi) {
    var name by rememberSaveable { mutableStateOf(r.name) }
    var event by rememberSaveable { mutableStateOf(r.suggestion?.first.orEmpty()) }
    var year by rememberSaveable { mutableStateOf((r.suggestion?.second ?: java.time.LocalDate.now().year).toString()) }
    DarkCard {
        Caps(t("Offizielles Ergebnis", "Official result"), info = Info.RACE_RESULT)
        Text(t("Zeiten, Splits und Platzierung · IRONMAN, HYROX und die Marathons in Berlin, Boston, Chicago, London und New York",
            "Times, splits and placing · IRONMAN, HYROX and the Berlin, Boston, Chicago, London and New York marathons"), color = TextSecondary, fontSize = TextSize.Caption)
        Field(name, { name = it; r.onReset() }, t("Dein voller Name", "Your full name"), Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(event, { event = it; r.onReset() }, t("Rennen", "Race"), Modifier.weight(1f))
            Field(year, { year = it.filter(Char::isDigit).take(4); r.onReset() }, t("Jahr", "Year"), Modifier.width(90.dp), number = true)
        }
        if (event.isNotBlank() && !Analysis.resultsCovered(event)) Text(t("Für dieses Rennen gibt es vermutlich keine Ergebnis-Datenbank.", "There's probably no results database for this race."),
            color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        val y = year.toIntOrNull()
        AppButton(onClick = { if (y != null) r.onLookup(name, event, y) }, enabled = name.isNotBlank() && event.isNotBlank() && y != null && r.state !is Load.Loading,
            colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText)) {
            if (r.state is Load.Loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = OnText) else Text(t("Suchen", "Search"))
        }
        when (val s = r.state) {
            is Load.Error -> Text(s.message, color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
            is Load.Ok -> if (s.value.isEmpty()) Text(t("Kein Ergebnis gefunden – Schreibweise des Namens und das Jahr prüfen.", "No result found – check the spelling of the name and the year."),
                color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
                else s.value.forEach { ResultBlock(it, event.trim(), year.toIntOrNull() ?: java.time.LocalDate.now().year) }
            else -> {}
        }
    }
}

@Composable
private fun ResultBlock(e: Analysis.RaceResult, event: String, year: Int) {
    var sharing by remember { mutableStateOf(false) }
    if (sharing) ShareStudioDialog(remember(e, event, year) { raceResultShareContent(e, event, year) }, onDismiss = { sharing = false })
    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(e.name, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (e.otherAthlete) Text(t("andere Person?", "someone else?"), color = RecYellow, fontSize = TextSize.Label)
        androidx.compose.material3.IconButton(onClick = { sharing = true }) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Share, t("Ergebnis teilen", "Share result"), tint = TextPrimary)
        }
    }
    e.finish?.let { Text(it, color = RecGreen, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold) }
    if (e.placement.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        e.placement.forEach { (k, v) ->
            Text("${Analysis.placementLabel(k)} $v.", color = TextPrimary, fontSize = TextSize.Caption,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Bar)).background(CardBg2).padding(horizontal = 8.dp, vertical = 3.dp))
        }
    }
    e.splits.forEach { sp ->
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(Analysis.splitLabel(sp.name), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            Text(sp.time, color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont)
            Text(sp.pos?.let { "#$it" } ?: "", color = TextSecondary, fontSize = TextSize.Caption, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
        }
    }
}

/** Inhalt des Teilen-Studios für ein offizielles Ergebnis. */
fun raceResultShareContent(e: Analysis.RaceResult, event: String, year: Int): ShareContent {
    val main = setOf("swim", "bike", "run")
    val stats = e.splits.sortedBy { if (it.name.lowercase() in main) 0 else 1 }.map { Analysis.splitLabel(it.name) to it.time } +
        e.placement.map { (k, v) -> Analysis.placementLabel(k) to "$v." }
    return ShareContent(
        key = "result", dialogTitle = t("Ergebnis teilen", "Share result"), title = null, stats = stats, cardStats = 3,
        cards = posterCards { c, _, paper, h -> health.athletedata.app.SharePoster.result(c, e, event, year, paper, h) } +
            reportCards { c, _, dark, h -> health.athletedata.app.ShareReport.result(c, e, event, year, dark, h) },
        overlay = { sel -> health.athletedata.app.Share.raceResultOverlay(e, event, year, sel.stats) },
        caption = { health.athletedata.app.ShareStudio.captionResult(e, event) },
    )
}

