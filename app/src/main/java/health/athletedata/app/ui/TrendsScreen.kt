package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Flag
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import health.athletedata.app.DayPoint
import health.athletedata.app.Detail
import health.athletedata.app.I18n
import health.athletedata.app.Season
import health.athletedata.app.objects
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs

/** Ein Wert unter „Körper und Trends“; die Namen stehen in AppViewModel.trendOpen. */
enum class Trend { FITNESS, HRV, RHR, SLEEP, WEIGHT }

/** [higherIsBetter] null = weder gut noch schlecht (Gewicht). */
class TrendSeries(val kind: Trend, val title: String, val unit: String, val color: Color, val points: List<Pair<LocalDate, Double>>, val format: (Double) -> String, val higherIsBetter: Boolean?) {
    fun text(v: Double) = format(v) + if (unit.isEmpty()) "" else " $unit"
    /** Letzter Punkt gegen den ersten: dieselben Zahlen, die an den Enden der Kurve stehen. */
    val diff get() = points.last().second - points.first().second
    val same get() = format(abs(diff)) == format(0.0)
    val change get() = if (same) t("gleich", "same") else (if (diff > 0) "▲ " else "▼ ") + format(abs(diff))
    val changeColor get() = if (same || higherIsBetter == null) TextSecondary else if ((diff > 0) == higherIsBetter) RecGreen else RecYellow
}

class TrendsUi(
    val data: JSONObject, val months: Int, val onMonths: (Int) -> Unit = {}, val today: LocalDate = LocalDate.now(), val loading: Boolean = false,
    /** Tage aus der Saison, falls das Gewicht im Jahresverlauf noch fehlt. */ val days: List<DayPoint> = emptyList(),
    val ftp: Double? = null, val target: Pair<Double, Double>? = null, val onTarget: (Pair<Double, Double>?) -> Unit = {},
) {
    val rows = data.optJSONArray("rows").objects()
    /** Ganze Wochen: Eine halbe erste Woche wäre ein schlechter Vergleichspunkt. */
    val from: LocalDate = Season.monday(today.minusMonths(months.toLong()))
    val series = listOf(
        TrendSeries(Trend.FITNESS, Detail.fitnessTitle, "", LoadBlue, weekly(rows, "ctl", from), { it.fmt() }, true),
        TrendSeries(Trend.HRV, "HRV", "ms", RecGreen, weekly(rows, "hrv", from), { it.fmt() }, true),
        TrendSeries(Trend.RHR, t("Ruhepuls", "Resting HR"), "bpm", RecRed, weekly(rows, "restingHr", from), { it.fmt() }, false),
        TrendSeries(Trend.SLEEP, t("Schlaf", "Sleep"), "h", SleepPurple, weekly(rows, "sleepDurationMin", from, 1 / 60.0), { minutesToHm(it * 60) }, true),
        TrendSeries(Trend.WEIGHT, t("Gewicht", "Weight"), "kg", Color(0xFF9BD34C), weekly(rows, "weight", from).ifEmpty { weeklyWeight(days, from) }, { it.fmt(1) }, null),
    ).filter { it.points.isNotEmpty() }
    val lastWeighed = days.lastOrNull { it.weight != null }
    val wkg = lastWeighed?.weight?.let { w -> ftp?.let { it / w } }
}

/** Wochen-Durchschnitte aus Tageswerten. */
fun weekly(rows: List<JSONObject>, key: String, from: LocalDate, scale: Double = 1.0): List<Pair<LocalDate, Double>> =
    rows.mapNotNull { r ->
        val d = runCatching { LocalDate.parse(r.optString("date")) }.getOrNull() ?: return@mapNotNull null
        val v = r.optDouble(key).takeIf { !it.isNaN() && !r.isNull(key) } ?: return@mapNotNull null
        // Das Gewicht aus dem Whoop-Profil ist keine Messung; unter „Deine Werte“ zählt es auch nicht
        if (d.isBefore(from) || key == "weight" && r.optString("weightSource") == "whoop_profile") null else Season.monday(d) to v * scale
    }.groupBy({ it.first }, { it.second }).map { (w, v) -> w to Season.mean(v) }.sortedBy { it.first }
private fun weeklyWeight(days: List<DayPoint>, from: LocalDate) =
    days.filter { it.weight != null && !it.date.isBefore(from) }.groupBy({ Season.monday(it.date) }, { it.weight!! }).map { (w, v) -> w to Season.mean(v) }.sortedBy { it.first }

private fun dayDot(d: LocalDate) = if (I18n.en) dayMonth(d.toString()) else "${d.dayOfMonth}.${d.monthValue}."

@Composable
private fun Months(ui: TrendsUi) = ChipRow(listOf(3 to t("3 Monate", "3 months"), 6 to t("6 Monate", "6 months"), 12 to t("12 Monate", "12 months")), ui.months, ui.onMonths, inset = 0.dp)

@Composable
private fun OlderWeeks(ui: TrendsUi) {
    val oldest = ui.rows.firstOrNull()?.optString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    if (ui.loading && (oldest == null || oldest.isAfter(ui.from.plusDays(7)))) Text(t("Ältere Wochen werden noch geladen …", "Loading older weeks …"), color = RecYellow, fontSize = TextSize.Caption)
}

/** Alle Werte auf einen Blick: Schnitt dieser Woche, Verlauf und Veränderung im Zeitraum; ein Tipp öffnet die große Kurve. */
@Composable
fun TrendsContent(ui: TrendsUi, onOpen: (String) -> Unit = {}) = CardScroll {
    Months(ui); OlderWeeks(ui)
    if (ui.series.isEmpty()) EmptyCard(Sym.Chart, t("Noch keine Werte im Zeitraum", "No values in this period yet"), t("Sobald deine Uhr einige Tage synchronisiert hat, steht hier der Verlauf.", "Once your watch has synced for a few days, the history appears here."))
    else Column(Modifier.fullSpan().fillMaxWidth().card().padding(vertical = 6.dp)) {
        ui.series.forEachIndexed { i, s ->
            if (i > 0) Hairline(Modifier.padding(horizontal = 18.dp))
            ValueRow(s.title, s.format(s.points.last().second), s.unit, onClick = { onOpen(s.kind.name) }, line = s, change = if (s.points.size > 1) s.change else null, changeColor = s.changeColor)
        }
        // Ohne Kurve: Eine frühere FTP kennt die App nicht, der Verlauf wäre nur das Gewicht auf dem Kopf
        ui.wkg?.let { v ->
            Hairline(Modifier.padding(horizontal = 18.dp))
            ValueRow(t("Watt pro kg", "Watts per kg"), v.fmt(2), "W/kg", onClick = { onOpen(Trend.WEIGHT.name) }, change = "FTP ${ui.ftp.fmt()} W", changeColor = TextSecondary)
        }
    }
    if (ui.series.isNotEmpty()) Text(t("Schnitt dieser Woche, daneben die Veränderung seit ${dayDot(ui.series.minOf { it.points.first().first })}", "This week's average, next to it the change since ${dayDot(ui.series.minOf { it.points.first().first })}"),
        color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.fullSpan().padding(horizontal = 4.dp))
    if (ui.series.any { it.kind == Trend.WEIGHT }) EntryRow(Icons.Filled.Flag, Teal, if (ui.target == null) t("Wunschgewicht festlegen", "Set a target weight") else t("Wunschgewicht ändern", "Change target weight"),
        ui.target?.let { (a, b) -> "${a.fmt(1)}–${b.fmt(1)} kg" } ?: t("Freiwillig, als Band in der Kurve", "Optional, shown as a band in the chart"), Modifier.fullSpan()) { onOpen("${Trend.WEIGHT.name}:edit") }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ValueRow(title: String, value: String, unit: String, onClick: () -> Unit, line: TrendSeries? = null, change: String?, changeColor: Color) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = t("Verlauf öffnen", "Open history"), onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, color = TextPrimary, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
                if (unit.isNotEmpty()) Text(" $unit", color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
            }
        }
        val v = line?.points.orEmpty().map { it.second }
        if (v.size >= 3) Canvas(Modifier.width(84.dp).height(30.dp)) {
            val lo = v.min(); val hi = v.max().coerceAtLeast(lo + 1e-6); val r = 3.dp.toPx()
            fun p(i: Int) = Offset(r + (size.width - 2 * r) * i / v.lastIndex, (size.height - r - (size.height - 2 * r) * ((v[i] - lo) / (hi - lo))).toFloat())
            val path = Path().apply { moveTo(p(0).x, p(0).y); for (i in 1..v.lastIndex) lineTo(p(i).x, p(i).y) }
            drawPath(path, line!!.color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); drawCircle(line.color, r, p(v.lastIndex))
        }
        Text(change.orEmpty(), color = changeColor, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp).widthIn(min = 58.dp))
        Chevron(Modifier.padding(start = 4.dp))
    }

/** Ein Wert groß; [key] = Name aus [Trend], „WEIGHT:edit“ öffnet gleich das Wunschgewicht. */
@Composable
fun TrendDetail(ui: TrendsUi, key: String, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    val kind = runCatching { Trend.valueOf(key.substringBefore(":")) }.getOrDefault(Trend.FITNESS); val s = ui.series.firstOrNull { it.kind == kind }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Körper und Trends", "Body and trends"), Modifier.weight(1f))
        }
        CardScroll {
            Months(ui); OlderWeeks(ui)
            if (s == null) { EmptyCard(Sym.Chart, t("Keine Werte im Zeitraum", "No values in this period"), t("Wähle oben einen längeren Zeitraum.", "Pick a longer period above.")); return@CardScroll }
            TrendCard(s, ui.today, ui.target.takeIf { kind == Trend.WEIGHT })
            if (kind == Trend.WEIGHT) WeightCard(ui, key.endsWith(":edit"))
            if (s.points.size > 1) DarkCard {
                val v = s.points.map { it.second }
                MetricRow(
                    { m -> Metric(t("Schnitt", "Average"), s.text(v.average()), m, size = 18) }, { m -> Metric(t("Tiefste Woche", "Lowest week"), s.text(v.min()), m, size = 18) },
                    { m -> Metric(t("Höchste Woche", "Highest week"), s.text(v.max()), m, size = 18) },
                )
            }
            DarkCard {
                Caps(t("Was bedeutet das?", "What does this mean?")); Spacer(Modifier.height(8.dp))
                Text(when (kind) {
                    Trend.FITNESS -> t("Deine Trainingsbelastung der letzten sechs Wochen als ein Wert. Steigt er langsam, wirkt der Aufbau; in Erholungswochen darf er etwas fallen.", "Your training load of the last six weeks as one number. A slow rise means the build-up is working; in recovery weeks it may drop a little.")
                    Trend.HRV -> KeyMetric.HRV.info
                    Trend.RHR -> KeyMetric.RHR.info
                    Trend.SLEEP -> t("Wie lange du im Schnitt pro Nacht wirklich geschlafen hast. Regelmäßig genug Schlaf bringt mehr als eine einzelne lange Nacht.", "How long you actually slept per night on average. Enough sleep regularly helps more than a single long night.")
                    Trend.WEIGHT -> t("Nur Messungen einer Waage. Ein Auf und Ab von ein bis zwei Kilo ist normal, deshalb zählt der Schnitt der Woche.", "Scale readings only. Ups and downs of one or two kilos are normal, so the weekly average is what counts.")
                }, color = TextSecondary, fontSize = TextSize.Body)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Der Wert dieser Woche groß, die Veränderung seit Beginn und die Kurve der Wochen-Durchschnitte. */
@Composable
private fun TrendCard(s: TrendSeries, today: LocalDate, band: Pair<Double, Double>?) = DarkCard {
    val (week, now) = s.points.last()
    Caps(s.title, color = s.color)
    Row(Modifier.padding(top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
        Text(s.format(now), color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Text((if (s.unit.isEmpty()) " " else " ${s.unit} ") + if (week == Season.monday(today)) t("diese Woche", "this week") else t("Woche ab ${dayDot(week)}", "week of ${dayDot(week)}"),
            color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f).padding(bottom = 6.dp))
        if (s.points.size > 1) Text("${s.change} " + t("seit ${dayDot(s.points.first().first)}", "since ${dayDot(s.points.first().first)}"), color = s.changeColor, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
    }
    val n = s.points.size
    LineChart(s.points.map { it.second }, s.points.mapIndexed { i, (d, _) -> val step = n / 5 + 1; if (n <= 6 || i == n - 1 || (i % step == 0 && n - 1 - i >= step / 2 + 1)) dayDot(d) else "" },
        s.color, s.format, height = 190.dp, band = band)
    Text(t("Jeder Punkt ist der Schnitt einer Woche.", "Each point is one week's average."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
}

/** Watt pro kg und das Wunschgewicht (freiwillig). */
@Composable
private fun WeightCard(ui: TrendsUi, startEdit: Boolean) = DarkCard {
    var edit by remember { mutableStateOf(startEdit) }; val target = ui.target
    Caps(t("Watt pro kg und Wunschgewicht", "Watts per kg and target weight"), info = Info.POWER_WEIGHT)
    ui.wkg?.let { v ->
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text(v.fmt(2), color = TextPrimary, fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
            Text(" W/kg · FTP ${ui.ftp.fmt()} W ÷ ${ui.lastWeighed?.weight.fmt(1)} kg", color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.alignByBaseline())
        }
    }
    ui.lastWeighed?.let { Text(t("Zuletzt gewogen: ${it.weight.fmt(1)} kg, ${prettyDate(it.date.toString())}", "Last weighed: ${it.weight.fmt(1)} kg, ${prettyDate(it.date.toString())}"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp)) }
    if (target != null) Text(t("Wunschgewicht ${target.first.fmt(1)}–${target.second.fmt(1)} kg", "Target weight ${target.first.fmt(1)}–${target.second.fmt(1)} kg"), color = RecGreen, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 8.dp))
    if (edit) {
        var a by remember { mutableStateOf(target?.first?.fmt(1) ?: "") }; var b by remember { mutableStateOf(target?.second?.fmt(1) ?: "") }
        val x = a.replace(',', '.').toDoubleOrNull(); val y = b.replace(',', '.').toDoubleOrNull(); val ok = x != null && y != null && x in 30.0..200.0 && y in x..200.0
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(a, { a = it }, label = { Text(t("von kg", "from kg")) }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(b, { b = it }, label = { Text(t("bis kg", "to kg")) }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            TextButton(onClick = { ui.onTarget(x!! to y!!); edit = false }, enabled = ok) { Text(t("Sichern", "Save"), fontWeight = FontWeight.Bold) }
        }
    }
    Row {
        if (!edit) TextButton(onClick = { edit = true }) { Text(if (target == null) t("Wunschgewicht festlegen", "Set a target weight") else t("Ändern", "Change")) }
        if (target != null) TextButton(onClick = { ui.onTarget(null); edit = false }) { Text(t("Entfernen", "Remove"), color = TextSecondary) }
    }
    Text(t("Eine Orientierung, kein Muss – die Leistung pro kg zählt mehr als die Waage.", "A guide, not a must – power per kg matters more than the scale."), color = TextSecondary, fontSize = TextSize.Caption)
}
