package health.athletedata.app.ui

import health.athletedata.app.objects

import health.athletedata.app.t
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import health.athletedata.app.DayCheck
import health.athletedata.app.Fueling
import health.athletedata.app.Pool
import org.json.JSONObject
import java.time.LocalDate

/** Schwimmzeiten und Verpflegungs-Produkte, überall in der Oberfläche verfügbar. */
val LocalPool = androidx.compose.runtime.staticCompositionLocalOf { emptyMap<Int, Pool.Day>() }
val LocalProducts = androidx.compose.runtime.staticCompositionLocalOf { emptyList<Fueling.Product>() }

private fun JSONObject.durMin() = optDouble("targetDurationMin").takeIf { !it.isNaN() }

/** Bad-Hinweis für eine geplante Schwimmeinheit (nur heute oder später). */
@Composable
fun SwimHint(s: JSONObject, today: LocalDate, modifier: Modifier = Modifier) {
    if (!s.optString("sport").equals("Swim", true)) return
    val d = runCatching { LocalDate.parse(s.optString("date")) }.getOrNull() ?: return
    if (d.isBefore(today) || s.optString("status") == "completed") return
    PoolHint(Pool.hint(LocalPool.current, d, s.durMin()), modifier)
}

/** Verpflegungs-Karte für eine geplante Einheit. */
@Composable
fun SessionFueling(s: JSONObject) {
    FuelingCard(Fueling.advice(s.optString("sport"), s.optString("title"), s.durMin(), LocalProducts.current))
}

// ---------- Schwimmzeiten (Einstellungen) ----------

/** Pro Wochentag: Haken setzen und Zeiten eintragen („6:00–7:00, 18:30–20:00“). */
@Composable
fun PoolSettingsCard(days: Map<Int, Pool.Day>, onChange: (Map<Int, Pool.Day>) -> Unit, onImport: (() -> Unit)? = null) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    DarkCard {
        Caps(t("Schwimmzeiten im Bad", "Pool opening hours"), info = Info.POOL)
        Spacer(Modifier.height(4.dp))
        Text(t("Haken an den Tagen, an denen du schwimmen kannst, und die Zeiten eintragen – mehrere mit Komma trennen, z. B. „6:00–7:00, 18:30–20:00“.", "Tick the days you can swim and enter the times – separate several with commas, e.g. “6:00–7:00, 18:30–20:00”."),
            color = TextSecondary, fontSize = TextSize.Caption)
        (1..7).forEach { d ->
            val day = days[d] ?: Pool.Day(false, "")
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = day.on,
                    onCheckedChange = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onChange(days + (d to day.copy(on = it)))
                    },
                    colors = CheckboxDefaults.colors(checkedColor = RecGreen, checkmarkColor = androidx.compose.ui.graphics.Color.Black, uncheckedColor = TextSecondary),
                )
                Text(Pool.dayNames[d - 1], color = if (day.on) TextPrimary else TextSecondary, fontSize = TextSize.Body, modifier = Modifier.width(92.dp))
                if (day.on) {
                    val bad = day.times.isNotBlank() && Pool.parse(day.times).isEmpty()
                    OutlinedTextField(
                        value = day.times, onValueChange = { onChange(days + (d to day.copy(times = it))) },
                        placeholder = { Text("6:00–7:00", fontSize = TextSize.Footnote) }, singleLine = false, maxLines = 3, isError = bad,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = TextSize.Footnote, color = TextPrimary),
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Text),
                        shape = RoundedCornerShape(Corner.Tile),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (onImport != null) TextButton(onClick = onImport) { Text(t("Zeiten aus meinem athletedata-Profil übernehmen", "Use times from my athletedata profile")) }
    }
}

// ---------- Schwimm-Hinweis ----------

@Composable
fun PoolHint(text: String?, modifier: Modifier = Modifier) {
    if (text == null) return
    val closed = !text.startsWith(t("Bad offen", "Pool open"))
    IconLine(Sym.Pool, text, if (closed || text.contains(t("knapp", "tight"))) RecYellow else Teal, modifier, fontSize = TextSize.Caption)
}

// ---------- Verpflegung ----------

@Composable
fun FuelingCard(a: Fueling.Advice?) {
    if (a == null) return
    DarkCard {
        Caps(t("Verpflegung", "Fueling"), info = Info.FUELING)
        Spacer(Modifier.height(6.dp))
        Text(a.headline, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        a.lines.forEach { Text("• $it", color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}

/** Ab so vielen gespeicherten Tagen wird ein Verlauf gezeigt. */
const val HISTORY_MIN_DAYS = 7

// ---------- Kalender-Check auf Heute ----------

/** Termine heute, freie Zeit und – wenn geschwommen wird – wann das ins Bad passt. */
@Composable
fun DayPlanCard(calendar: JSONObject?, plan: JSONObject?, pool: Map<Int, Pool.Day>, today: LocalDate = LocalDate.now(),
                now: java.time.LocalTime = java.time.LocalTime.now()) {
    val events = DayCheck.events(calendar, today)
    val own = events.filterNot { it.plan }
    val arr = plan?.optJSONArray("sessions")
    val open = arr.objects()
        .filter { it.optString("date") == today.toString() && it.optString("status") == "planned" && it.optString("sport") != "Rest" }
    if (open.isEmpty() || (own.isEmpty() && open.none { it.optString("sport").equals("Swim", true) })) return
    val longest = open.maxOf { it.optDouble("targetDurationMin").takeIf { d -> !d.isNaN() } ?: 30.0 }.toLong()
    val after = if (now.isAfter(java.time.LocalTime.of(6, 0))) now.withSecond(0).withNano(0) else null
    val free = DayCheck.free(events, minMinutes = minOf(longest, 30L), after = after)
    val conflicts = DayCheck.conflicts(events)
    DarkCard {
        Caps(t("Dein Tag", "Your day"), info = Info.DAY_CHECK)
        if (own.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            own.forEach { e ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text("${Pool.fmt(e.start)}–${Pool.fmt(e.end)}", color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.width(96.dp))
                    Text(e.title, color = TextPrimary, fontSize = TextSize.Footnote, maxLines = 1)
                }
            }
        }
        conflicts.forEach { (p, o) ->
            IconLine(Sym.Warning, t("„${p.title}“ (${Pool.fmt(p.start)}) kollidiert mit „${o.title}“", "“${p.title}” (${Pool.fmt(p.start)}) clashes with “${o.title}”"), RecYellow, Modifier.padding(top = 6.dp), fontSize = TextSize.Caption)
        }
        Spacer(Modifier.height(8.dp))
        Text(if (free.isEmpty()) t("Heute ist kaum noch Zeit frei.", "Hardly any free time left today.") else t("Frei für Training: ", "Free for training: ") + free.joinToString(" · ") { it.text },
            color = if (free.isEmpty()) RecYellow else RecGreen, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
        open.filter { it.optString("sport").equals("Swim", true) }.forEach { s ->
            val slots = Pool.slotsOn(pool, today)
            if (pool.values.none { it.on }) return@forEach
            val dur = s.optDouble("targetDurationMin").takeIf { !it.isNaN() } ?: 45.0
            val fit = DayCheck.intersect(DayCheck.free(events, 0, after = after), slots, dur.toLong() + 10)
            IconLine(Sym.Pool,
                when {
                    slots.isEmpty() -> t("Heute ist laut deinen Zeiten kein Schwimmen möglich – Einheit verschieben?", "No swimming possible today according to your times – move the session?")
                    fit.isEmpty() -> t("Kein Bad-Fenster passt heute mehr zu deinen Terminen.", "No pool slot fits your appointments today.")
                    else -> t("Schwimmen passt: ", "Swim fits: ") + fit.joinToString(" · ") { it.text }
                },
                if (fit.isEmpty()) RecYellow else Teal, Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ---------- Prognose ----------

@Composable
fun PredictionCard(p: health.athletedata.app.AppViewModel.Prediction?, raceName: String?) {
    if (p == null) return
    val label = when (p.distance) { "marathon" -> "Marathon"; "half" -> t("Halbmarathon", "Half marathon"); "10k" -> "10 km"; "5k" -> "5 km"; else -> p.distance }
    fun pretty(s: String) = s.replace(Regex("(\\d+)h(\\d+)m(\\d+)s")) { m ->
        "${m.groupValues[1]}:${m.groupValues[2].padStart(2, '0')} h"
    }.replace(Regex("^(\\d+)m(\\d+)s$")) { m -> "${m.groupValues[1]}:${m.groupValues[2].padStart(2, '0')} min" }
    DarkCard {
        Caps(t("Lauf-Prognose · $label", "Run prediction · $label"), info = Info.PREDICTION)
        Spacer(Modifier.height(8.dp))
        Text("${pretty(p.low)} – ${pretty(p.high)}", color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Text(t("So schnell könntest du $label heute frisch laufen", "How fast you could run $label today when fresh") + (raceName?.let { t(" – in $it nach Schwimmen und Rad deutlich langsamer.", " – much slower in $it after the swim and bike.") } ?: "."),
            color = TextSecondary, fontSize = TextSize.Caption)
        p.note?.let { Text(it, color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp)) }
        if (p.history.size < HISTORY_MIN_DAYS) {
            Spacer(Modifier.height(10.dp))
            Text(t("atmeo merkt sich jeden Tag die Prognose – der Verlauf erscheint nach einer Woche (${p.history.size}/$HISTORY_MIN_DAYS Tage).",
                "atmeo saves the prediction every day – the history appears after one week (${p.history.size}/$HISTORY_MIN_DAYS days)."),
                color = TextSecondary, fontSize = TextSize.Caption)
        } else {
            Spacer(Modifier.height(12.dp))
            Text(t("Verlauf deiner Prognose – sinkt die Linie, wirst du schneller", "History of your prediction – a falling line means you're getting faster"),
                color = TextSecondary, fontSize = TextSize.Caption)
            Spacer(Modifier.height(6.dp))
            val pts = p.history.takeLast(30)
            LineChart(pts.map { it.second / 60 }, pts.map { d -> d.first.substring(8).trimStart('0') + "." + d.first.substring(5, 7).trimStart('0') + "." },
                LoadBlue, { v -> "${(v / 60).toInt()}:${"%02d".format((v % 60).toInt())}" }, height = 130.dp)
            val first = pts.first().second; val last = pts.last().second
            val diff = (first - last) / 60
            if (Math.abs(diff) >= 1) Text(if (diff > 0) t("▼ ${diff.toInt()} min schneller seit ${prettyDate(pts.first().first)}", "▼ ${diff.toInt()} min faster since ${prettyDate(pts.first().first)}") else t("▲ ${(-diff).toInt()} min langsamer seit ${prettyDate(pts.first().first)}", "▲ ${(-diff).toInt()} min slower since ${prettyDate(pts.first().first)}"),
                color = if (diff > 0) RecGreen else RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ---------- Langzeit-Trends ----------

data class TrendSeries(val title: String, val unit: String, val color: androidx.compose.ui.graphics.Color, val points: List<Pair<LocalDate, Double>>,
                       val format: (Double) -> String, val higherIsBetter: Boolean)

/** Wochen-Durchschnitte aus Tageswerten. */
fun weekly(rows: List<JSONObject>, key: String, from: LocalDate, scale: Double = 1.0): List<Pair<LocalDate, Double>> =
    rows.mapNotNull { r ->
        val d = runCatching { LocalDate.parse(r.optString("date")) }.getOrNull() ?: return@mapNotNull null
        val v = r.optDouble(key).takeIf { !it.isNaN() && !r.isNull(key) } ?: return@mapNotNull null
        if (d.isBefore(from)) null else d.with(java.time.DayOfWeek.MONDAY) to v * scale
    }.groupBy({ it.first }, { it.second }).map { (w, v) -> w to v.average() }.sortedBy { it.first }

@Composable
fun TrendsContent(data: JSONObject, months: Int, onMonths: (Int) -> Unit, today: LocalDate = LocalDate.now(), loading: Boolean = false) {
    val arr = data.optJSONArray("rows")
    val rows = arr.objects()
    val from = today.minusMonths(months.toLong())
    val series = listOf(
        TrendSeries("Fitness (CTL)", "", LoadBlue, weekly(rows, "ctl", from), { it.fmt() }, true),
        TrendSeries("HRV", "ms", RecGreen, weekly(rows, "hrv", from), { it.fmt() }, true),
        TrendSeries(t("Ruhepuls", "Resting HR"), "bpm", RecRed, weekly(rows, "restingHr", from), { it.fmt() }, false),
        TrendSeries(t("Schlaf", "Sleep"), "h", SleepPurple, weekly(rows, "sleepDurationMin", from, 1 / 60.0), { minutesToHm(it * 60) }, true),
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChipRow(listOf(3 to t("3 Monate", "3 months"), 6 to t("6 Monate", "6 months"), 12 to t("12 Monate", "12 months")), months, onMonths, Modifier.padding(start = 0.dp))
        Text(t("Wochen-Durchschnitte – so siehst du, ob der Aufbau wirkt.", "Weekly averages – see whether your build-up is working."), color = TextSecondary, fontSize = TextSize.Caption)
        val oldest = rows.firstOrNull()?.optString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (loading && (oldest == null || oldest.isAfter(from.plusDays(7))))
            Text(t("Ältere Wochen werden noch geladen …", "Loading older weeks …"), color = RecYellow, fontSize = TextSize.Caption)
        series.forEach { s -> TrendCard(s) }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TrendCard(s: TrendSeries) {
    if (s.points.size < 2) return
    val first = s.points.take(3).map { it.second }.average()
    val last = s.points.takeLast(3).map { it.second }.average()
    val diff = last - first
    val good = if (s.higherIsBetter) diff >= 0 else diff <= 0
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(s.color))
            Spacer(Modifier.width(8.dp))
            Caps(s.title, Modifier.weight(1f))
            Text((if (diff >= 0) "▲ " else "▼ ") + s.format(Math.abs(diff)) + (if (s.unit.isNotEmpty() && s.unit != "h") " ${s.unit}" else if (s.unit == "h") " h" else ""),
                color = if (Math.abs(diff) < 0.01) TextSecondary else if (good) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        Text(t("Jetzt", "Now") + " ${s.format(last)}${if (s.unit.isNotEmpty() && s.unit != "h") " ${s.unit}" else if (s.unit == "h") " h" else ""} · " + t("am Anfang", "at the start") + " ${s.format(first)}",
            color = TextSecondary, fontSize = TextSize.Caption)
        Spacer(Modifier.height(10.dp))
        val n = s.points.size
        LineChart(
            s.points.map { it.second },
            s.points.mapIndexed { i, (d, _) ->
                val step = n / 5 + 1
                if (n <= 10 || i == n - 1 || (i % step == 0 && n - 1 - i >= step / 2 + 1)) "${d.dayOfMonth}.${d.monthValue}." else ""
            },
            s.color, s.format, height = 140.dp,
        )
    }
}


// ---------- Vorbereitungsrennen ----------

@Composable
fun PrepRacesCard(
    s: health.athletedata.app.Season, today: LocalDate,
    prep: Map<health.athletedata.app.Race, Pair<health.athletedata.app.Distances?, health.athletedata.app.TriEstimate.Result?>> = emptyMap(),
    onDistances: (health.athletedata.app.Race, health.athletedata.app.Distances?) -> Unit = { _, _ -> },
    fuel: FuelUi? = null,
) {
    if (s.otherRaces.isEmpty()) return
    DarkCard {
        Caps(t("Vorbereitungsrennen", "Preparation races"), info = Info.PREP_RACE)
        s.otherRaces.sortedBy { it.date }.forEach { r ->
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, r.date)
            val before = java.time.temporal.ChronoUnit.DAYS.between(r.date, s.raceDate)
            val (dist, est) = prep[r] ?: (null to null)
            var edit by remember(r) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(Corner.Tile)).background(RecYellow.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Text(r.priority, color = RecYellow, fontSize = TextSize.Headline, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
                    Text(t("${prettyDate(r.date.toString())} ${r.date.year} · noch $days Tage", "${prettyDate(r.date.toString())} ${r.date.year} · $days days to go"), color = TextSecondary, fontSize = TextSize.Caption)
                    val phase = s.phaseAt(r.date)?.phase?.title
                    Text(listOfNotNull(t("${(before + 3) / 7} Wochen vor ${s.raceName}", "${(before + 3) / 7} weeks before ${s.raceName}"), phase?.let { t("in der Phase $it", "in the $it phase") }).joinToString(" · "),
                        color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
            if (dist != null && !edit) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dist.text, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                    Text(t("ändern", "change"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable { edit = true }.padding(4.dp))
                }
                est?.let { e ->
                    Column(Modifier.padding(start = 52.dp, top = 4.dp)) {
                        Text(t("Geschätzt ${health.athletedata.app.TriEstimate.hm(e.total.low)}–${health.athletedata.app.TriEstimate.hm(e.total.high)} h", "Estimated ${health.athletedata.app.TriEstimate.hm(e.total.low)}–${health.athletedata.app.TriEstimate.hm(e.total.high)} h"),
                            color = RecYellow, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                        Text(e.legs.filter { !it.key.startsWith("t") }.joinToString(" · ") { l ->
                            l.label.substringBefore(" ") + " " + health.athletedata.app.TriEstimate.hm(l.time.low) + "–" + health.athletedata.app.TriEstimate.hm(l.time.high)
                        }, color = TextSecondary, fontSize = TextSize.Label)
                        fuel?.prep?.get(r)?.let { p -> RaceFuelShort(r, p, fuel, Modifier.padding(top = 10.dp)) }
                    }
                }
            } else {
                DistancePicker(dist, Modifier.padding(start = 52.dp, top = 8.dp)) { d -> onDistances(r, d); edit = false }
            }
        }
    }
}

/** Distanz wählen: erst die Sportart, dann Standard-Distanzen als Chips oder eigene Werte in km. */
@Composable
fun DistancePicker(current: health.athletedata.app.Distances?, modifier: Modifier = Modifier, onPick: (health.athletedata.app.Distances?) -> Unit) {
    var sport by remember { mutableStateOf(current?.sport ?: "tri") }
    var custom by remember { mutableStateOf(false) }
    fun f(v: Double?) = v?.takeIf { it > 0 }?.let { health.athletedata.app.Distances.fmt(it) } ?: ""
    var sw by remember { mutableStateOf(f(current?.swimKm)) }
    var bi by remember { mutableStateOf(f(current?.bikeKm)) }
    var ru by remember { mutableStateOf(f(current?.runKm)) }
    Column(modifier) {
        Text(t("Welche Distanz startest du?", "Which distance are you racing?"), color = TextSecondary, fontSize = TextSize.Caption)
        Spacer(Modifier.height(6.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            health.athletedata.app.RaceDistances.sports.forEach { (key, label) ->
                val sel = sport == key
                Text(label, color = if (sel) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (sel) TextPrimary else CardBg2).clickable { sport = key; custom = false }
                        .padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (health.athletedata.app.RaceDistances.presetsFor(sport).map { it.label to it.d } + (t("Eigene", "Custom") to null)).forEach { (label, d) ->
                Text(label, color = TextPrimary, fontSize = TextSize.Footnote,
                    modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).clickable { if (d == null) custom = true else onPick(d) }
                        .padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
        if (custom) {
            Spacer(Modifier.height(8.dp))
            val fields = listOfNotNull(
                if (sport == "tri" || sport == "swim") Triple(t("Schwimmen", "Swim"), sw) { v: String -> sw = v } else null,
                if (sport == "tri" || sport == "ride") Triple(t("Rad", "Bike"), bi) { v: String -> bi = v } else null,
                if (sport == "tri" || sport == "run") Triple(t("Laufen", "Run"), ru) { v: String -> ru = v } else null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                fields.forEach { (label, v, set) ->
                    OutlinedTextField(v, set, label = { Text(label, fontSize = TextSize.Label) }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = TextSize.Body, color = TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
                }
                Text("OK", color = RecGreen, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable {
                    fun n(s: String) = s.replace(',', '.').toDoubleOrNull()
                    val d = when (sport) {
                        "run" -> n(ru)?.takeIf { it > 0 }?.let { health.athletedata.app.Distances(0.0, 0.0, it) }
                        "ride" -> n(bi)?.takeIf { it > 0 }?.let { health.athletedata.app.Distances(0.0, it, 0.0) }
                        "swim" -> n(sw)?.takeIf { it > 0 }?.let { health.athletedata.app.Distances(it, 0.0, 0.0) }
                        else -> { val a = n(sw); val b = n(bi); val c = n(ru)
                            if (a != null && b != null && c != null && a > 0 && b > 0 && c > 0) health.athletedata.app.Distances(a, b, c) else null }
                    }
                    d?.let(onPick)
                }.padding(8.dp))
            }
            Text(if (sport == "tri") t("in km, z. B. 0,8 · 40 · 10", "in km, e.g. 0.8 · 40 · 10") else t("in km", "in km"), color = TextSecondary, fontSize = TextSize.Label)
        }
    }
}

// ---------- Geschätzte Zielzeit ----------

@Composable
fun TriEstimateCard(e: health.athletedata.app.TriEstimate.Result?, goal: Pair<Double, Double>?, history: List<Pair<String, Double>>) {
    if (e == null) return
    var showAssumptions by remember { mutableStateOf(false) }
    val colors = mapOf("swim" to Color(0xFF3FC1E8), "ride" to RecGreen, "run" to Color(0xFFFF8A3D), "t1" to TextSecondary, "t2" to TextSecondary)
    DarkCard {
        Caps(t("Geschätzte Zielzeit", "Estimated finish time"), info = Info.TRI_ESTIMATE)
        Spacer(Modifier.height(8.dp))
        Text("${health.athletedata.app.TriEstimate.hm(e.total.low)} – ${health.athletedata.app.TriEstimate.hm(e.total.high)} h",
            color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        goal?.let { (lo, hi) ->
            val mid = e.total.mid / 3600
            val (txt, c) = when {
                mid <= hi -> t("Passt zu deinem Ziel von ${lo.fmt()}–${hi.fmt()} h", "Matches your goal of ${lo.fmt()}–${hi.fmt()} h") to RecGreen
                else -> t("Noch über deinem Ziel von ${lo.fmt()}–${hi.fmt()} h – bis Juli ist viel Zeit", "Still above your goal of ${lo.fmt()}–${hi.fmt()} h – there's plenty of time") to RecYellow
            }
            Text(txt, color = c, fontSize = TextSize.Footnote)
        }
        Text(t("Eigene Schätzung von atmeo, keine Prognose von athletedata", "atmeo's own estimate, not a prediction by athletedata"), color = TextSecondary, fontSize = TextSize.Label)
        Spacer(Modifier.height(12.dp))
        // Anteile der Disziplinen
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(Corner.Bar)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            e.legs.forEach { l -> Box(Modifier.weight(l.time.mid.toFloat()).fillMaxSize().background(colors[l.key] ?: TextSecondary)) }
        }
        Spacer(Modifier.height(10.dp))
        e.legs.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(colors[l.key] ?: TextSecondary))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.label, color = TextPrimary, fontSize = TextSize.Body)
                    Text(l.detail, color = TextSecondary, fontSize = TextSize.Label)
                }
                Text("${health.athletedata.app.TriEstimate.hm(l.time.low)}–${health.athletedata.app.TriEstimate.hm(l.time.high)}",
                    color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
        }
        // Verlauf erst ab einer Woche – vorher wäre es nur ein flacher Strich zwischen zwei Punkten
        if (history.size < HISTORY_MIN_DAYS) {
            Spacer(Modifier.height(10.dp))
            Text(t("atmeo merkt sich jeden Tag deine geschätzte Zielzeit – der Verlauf erscheint nach einer Woche (${history.size}/$HISTORY_MIN_DAYS Tage).",
                "atmeo saves your estimated finish time every day – the history appears after one week (${history.size}/$HISTORY_MIN_DAYS days)."),
                color = TextSecondary, fontSize = TextSize.Caption)
        } else {
            Spacer(Modifier.height(10.dp))
            Text(t("Verlauf deiner geschätzten Zielzeit – sinkt die Linie, wirst du schneller", "History of your estimated finish time – a falling line means you're getting faster"),
                color = TextSecondary, fontSize = TextSize.Caption)
            Spacer(Modifier.height(6.dp))
            val pts = history.takeLast(30)
            LineChart(pts.map { it.second / 60 }, pts.map { d -> d.first.substring(8).trimStart('0') + "." + d.first.substring(5, 7).trimStart('0') + "." },
                Color(0xFF3FC1E8), { v -> "${(v / 60).toInt()}:${"%02d".format((v % 60).toInt())}" }, height = 120.dp)
        }
        TextButton(onClick = { showAssumptions = !showAssumptions }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(if (showAssumptions) t("Annahmen ausblenden", "Hide assumptions") else t("So wird geschätzt", "How this is estimated"), color = TextPrimary, fontSize = TextSize.Footnote)
        }
        if (showAssumptions) e.assumptions.forEach { Text("• $it", color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}
