package health.athletedata.app.ui

import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.FitnessCenter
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Progress
import health.athletedata.app.Season
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Vier Bereiche oben statt sieben Chips; zusammengehörige Seiten liegen als zweite Ebene darunter.
 * Die Seiten-Nummern (0–6) bleiben, weil das Laden daran hängt; 7 ist das Material.
 */
private val groups get() = listOf(
    t("Übersicht", "Overview") to listOf(0 to ""),
    t("Bestwerte", "Bests") to listOf(1 to t("Leistung", "Performance"), 4 to t("Strecken", "Routes"), 7 to t("Material", "Gear")),
    t("Körper", "Body") to listOf(3 to t("Körper", "Body"), 2 to t("Kraft", "Strength")),
    "Trends" to listOf(5 to t("Verlauf", "History"), 6 to t("Was dir guttut", "What helps you")),
)

@Composable
fun ProgressTabs(section: Int, onSelect: (Int) -> Unit) {
    val gi = groups.indexOfFirst { g -> g.second.any { it.first == section } }.coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        SegmentedTabs(groups.map { it.first }, gi, { onSelect(groups[it].second.first().first) })
        val pages = groups[gi].second
        if (pages.size > 1) Row(Modifier.padding(top = 10.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            pages.forEach { (idx, label) ->
                val sel = idx == section
                Column(Modifier.clickable { onSelect(idx) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = if (sel) TextPrimary else TextSecondary, fontSize = TextSize.Body, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.height(2.dp).width(24.dp).clip(RoundedCornerShape(Corner.Bar)).background(if (sel) RecGreen else Color.Transparent))
                }
            }
        }
    }
}

@Composable
fun ProgressScreen(vm: AppViewModel, modifier: Modifier) {
    val section by vm.progressSection.collectAsState()
    LaunchedEffect(section) { vm.onShow(AppViewModel.TAB_PROGRESS) }
    Column(modifier.fillMaxSize()) {
        ProgressTabs(section) { vm.progressSection.value = it }
        Box(Modifier.weight(1f)) {
            when (section) {
                0 -> TrainingScreen(vm, Modifier)
                1 -> {
                    val s by vm.curves.collectAsState(); val sw by vm.swimBests.collectAsState(); val perf by vm.perf.collectAsState()
                    val season by vm.season.collectAsState()
                    val kg = (season as? health.athletedata.app.Load.Ok)?.value?.history?.lastOrNull { it.weight != null }?.weight
                    var keys by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
                    // „“ = Liste der Schlüsseleinheiten, „datum|name“ = eine davon
                    SlideNav(keys) { k -> when {
                        k == null -> LoadContent(s, Modifier, { vm.loadProgress(true) }) { BestsContent(it, sw, health.athletedata.app.TriEstimate.swimCss(perf), kg, perf, onKeys = { keys = "" }) }
                        k.isEmpty() -> KeySessionsScreen(vm, { keys = null }) { e -> keys = "${e.date}|${e.name}" }
                        else -> k.split("|", limit = 2).let { p -> ActivityByDateScreen(vm, p[0], p[1]) { keys = "" } }
                    } }
                }
                2 -> { val s by vm.strength.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { StrengthContent(Progress.strength(it.optJSONArray("workouts"))) { EverydayStrengthSlot(vm) } } }
                3 -> {
                    val s by vm.season.collectAsState(); val perf by vm.perf.collectAsState(); val target by vm.weightTarget.collectAsState()
                    LaunchedEffect(Unit) { vm.loadPerf() }
                    LoadContent(s, Modifier, { vm.loadProgress(true) }) { BodyContent(it, health.athletedata.app.TriEstimate.ftp(perf), target, vm::saveWeightTarget) }
                }
                4 -> {
                    var picture by rememberSaveable { mutableStateOf(false) }; val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                    val s by vm.routes.collectAsState()
                    if (picture) RoutesPictureScreen(vm) { picture = false }
                    else pages.SaveableStateProvider("list") { LoadContent(s, Modifier, { vm.loadProgress(true) }) { val fav by health.athletedata.app.RouteLog.favorites.collectAsState(); val ctx = androidx.compose.ui.platform.LocalContext.current
                        val list = androidx.compose.runtime.remember(it) { Progress.routes(it) }
                        RoutesContent(list, onPicture = { picture = true }, favorites = fav, onFavorite = { r -> health.athletedata.app.RouteLog.toggle(health.athletedata.app.appPrefs(ctx), r) },
                            shape = { r -> RouteShapeOf(vm, r) }) } }
                }
                7 -> GearScreen(vm)
                6 -> {
                    val s by vm.trends.collectAsState(); val pat by vm.patterns.collectAsState()
                    LoadContent(s, Modifier, { vm.loadProgress(true) }) {
                        InsightsContent(health.athletedata.app.Insights.all(it), it.optJSONArray("rows")?.length() ?: 0,
                            (pat as? health.athletedata.app.Load.Ok)?.value?.let { health.athletedata.app.Patterns.parse(it) }, pat is health.athletedata.app.Load.Loading)
                    }
                }
                5 -> {
                    val s by vm.trends.collectAsState()
                    var months by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(6) }
                    LoadContent(s, Modifier, { vm.loadTrends(true) }) {
                        TrendsContent(it, months, { m -> months = m }, loading = (s as? health.athletedata.app.Load.Ok)?.refreshing == true)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Scroll(content: @Composable () -> Unit) {
    CardScroll(vertical = 4.dp) {
        content()
        Spacer(Modifier.height(16.dp))
    }
}

private fun kmText(v: Double?) = v?.let { if (it < 10) "${it.fmt(1)} km" else "${it.fmt()} km" } ?: "–"

// ---------- Bestwerte ----------

private fun durLabel(sec: Int) = when {
    sec < 3600 -> "${sec / 60} min"
    sec % 3600 == 0 -> "${sec / 3600} h"
    else -> "${sec / 3600}:${"%02d".format(sec % 3600 / 60)} h"
}

private fun pointsOf(o: JSONObject?): Map<Int, JSONObject> {
    val arr = o?.optJSONArray("points") ?: return emptyMap()
    return arr.objects().associateBy { it.optInt("durationSec") }
}

private fun paceText(sec: Double) = "${sec.toInt() / 60}:${"%02d".format(Math.round(sec % 60).toInt().coerceAtMost(59))} /km"

// ---------- Kraft ----------

@Composable
fun StrengthContent(list: List<Progress.Exercise>, top: @Composable () -> Unit = {}) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val sel = list.firstOrNull { it.name == open }
    if (sel != null) {
        DetailBack { open = null }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
                Caps(t("Kraft", "Strength"))
            }
            ExerciseDetail(sel)
        }
        return
    }
    pages.SaveableStateProvider("list") { Scroll {
        top()
        val sugg = health.athletedata.app.Progress.suggestions(list)
        if (sugg.isNotEmpty()) DarkCard {
            Caps(t("Nächstes Mal", "Next time"), info = Info.STRENGTH_NEXT)
            sugg.forEach { sg ->
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sg.exercise, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                        Text(sg.detail, color = TextSecondary, fontSize = TextSize.Caption)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(sg.badge, color = if (sg.up) RecGreen else TextSecondary, fontSize = TextSize.Caption, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (sg.up) RecGreen.copy(alpha = 0.16f) else CardBg2).padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
        }
        if (list.isEmpty()) EmptyCard(androidx.compose.material.icons.Icons.Filled.FitnessCenter, t("Noch keine Krafteinheiten", "No strength sessions yet"),
            t("Verbinde Hevy bei athletedata – deine Übungen, Gewichte und Bestwerte erscheinen dann hier.", "Connect Hevy in athletedata – your exercises, weights and bests will show up here."))
        else DarkCard(padding = 6.dp) {
            Caps(t("Übungen aus Hevy", "Exercises from Hevy"), Modifier.padding(start = 12.dp, top = 10.dp), info = Info.STRENGTH)
            list.take(20).forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                val last = e.points.last()
                val first = e.points.first()
                val trend = if (e.points.size >= 2) (e.metric(last) ?: 0.0) - (e.metric(first) ?: 0.0) else null
                Row(Modifier.fillMaxWidth().clickable { open = e.name }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${e.points.size}× · ${t("zuletzt", "last")} ${prettyDate(last.date.toString())} · " +
                            (last.bestWeight?.takeIf { it > 0 }?.let { "${it.fmt(if (it % 1 == 0.0) 0 else 1)} kg × ${last.bestReps}" } ?: t("${last.bestReps} Wdh.", "${last.bestReps} reps")),
                            color = TextSecondary, fontSize = TextSize.Caption)
                    }
                    if (trend != null && Math.abs(trend) >= 0.5) {
                        Text((if (trend > 0) "▲ " else "▼ ") + if (e.weighted) "${Math.abs(trend).fmt(1)} kg 1RM" else t("${Math.abs(trend).fmt()} Wdh.", "${Math.abs(trend).fmt()} reps"),
                            color = if (trend > 0) RecGreen else RecRed, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    } }
}

@Composable
private fun ExerciseDetail(e: Progress.Exercise) = Scroll {
    val pts = e.points.takeLast(10)
    DarkCard {
        Text(e.name, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
        Text(if (e.weighted) t("Geschätztes Maximalgewicht (1 Wdh.)", "Estimated one-rep max") else t("Meiste Wiederholungen pro Satz", "Most reps per set"), color = TextSecondary, fontSize = TextSize.Footnote)
        Spacer(Modifier.height(14.dp))
        LineChart(pts.map { e.metric(it) }, pts.map { "${it.date.dayOfMonth}.${it.date.monthValue}." }, Color(0xFFB07CFF),
            format = { if (e.weighted) it.fmt(1) else it.fmt() })
    }
    DarkCard(padding = 6.dp) {
        Caps(t("Einheiten", "Sessions"), Modifier.padding(start = 12.dp, top = 10.dp))
        e.points.reversed().forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(prettyDate(p.date.toString()), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                Text(p.bestWeight?.takeIf { it > 0 }?.let { "${it.fmt(if (it % 1 == 0.0) 0 else 1)} kg × ${p.bestReps}" } ?: t("${p.bestReps} Wdh.", "${p.bestReps} reps"),
                    color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                if (p.volume > 0) Text("  ${p.volume.fmt()} kg", color = TextSecondary, fontSize = TextSize.Caption)
            }
        }
    }
}

// ---------- Körper ----------

private data class Weekly(val monday: LocalDate, val weight: Double?, val rhr: Double?, val hrv: Double?)

@Composable
fun BodyContent(s: Season, ftp: Double? = null, target: Pair<Double, Double>? = null, onTarget: (Pair<Double, Double>?) -> Unit = {},
                trend: List<health.athletedata.app.Nutrition.TrendWeek> = emptyList()) = Scroll {
    val weeks = s.history.groupBy { Season.monday(it.date) }.toSortedMap().map { (m, d) ->
        fun avg(f: (health.athletedata.app.DayPoint) -> Double?) = d.mapNotNull(f).takeIf { it.isNotEmpty() }?.average()
        Weekly(m, avg { it.weight }, avg { it.restingHr }, avg { it.hrv })
    }.takeLast(13)
    PowerToWeightCard(weeks.map { it.weight }, s.history.lastOrNull { it.weight != null }?.weight, ftp, target, onTarget)
    // Nur jede vierte Woche beschriften, damit es lesbar bleibt
    val labels = weeks.mapIndexed { i, w -> if ((weeks.size - 1 - i) % 4 == 0) "${w.monday.dayOfMonth}.${w.monday.monthValue}." else "" }
    val lastWeight = s.history.lastOrNull { it.weight != null }
    BodyCard(
        t("Gewicht", "Weight"), Info.BODY, Color(0xFF9BD34C), weeks.map { it.weight }, labels, unit = "kg", decimals = 1, higherIsBetter = null,
        headline = lastWeight?.weight, headlineSub = lastWeight?.let { t("zuletzt gewogen ${prettyDate(it.date.toString())}", "last weighed ${prettyDate(it.date.toString())}") },
        empty = t("Keine Waagen-Messungen in den letzten 13 Wochen.", "No scale readings in the last 13 weeks."),
    )
    BodyCard(t("Ruhepuls", "Resting HR"), null, RecRed, weeks.map { it.rhr }, labels, unit = "bpm", decimals = 0, higherIsBetter = false)
    BodyCard("HRV", null, RecGreen, weeks.map { it.hrv }, labels, unit = "ms", decimals = 0, higherIsBetter = true)
    Text(t("Wochenschnitte der letzten 13 Wochen – rechts ist diese Woche.", "Weekly averages of the last 13 weeks – this week on the right."), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(start = 4.dp))
}

/** Gewicht und Watt pro kg (FTP ÷ Gewicht), optional mit Wunschgewicht-Bereich. */
@Composable
private fun PowerToWeightCard(weekly: List<Double?>, latest: Double?, ftp: Double?, target: Pair<Double, Double>?, onTarget: (Pair<Double, Double>?) -> Unit) {
    if (latest == null) return
    var edit by remember { mutableStateOf(false) }
    val first = weekly.firstOrNull { it != null }
    DarkCard {
        Caps(t("Gewicht & Watt pro kg", "Weight & watts per kg"), info = Info.POWER_WEIGHT)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(latest.fmt(1), color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(" kg", color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(bottom = 6.dp))
                }
                first?.let { f -> val d = latest - f
                    Text((if (d > 0) "+" else if (d < 0) "−" else "±") + kotlin.math.abs(d).fmt(1) + t(" kg in ${weekly.size} Wochen", " kg in ${weekly.size} weeks"), color = TextSecondary, fontSize = TextSize.Caption) }
            }
            ftp?.let { f ->
                Column {
                    Text(String.format(health.athletedata.app.I18n.locale, "%.2f", f / latest), color = LoadBlue, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(t("W/kg (FTP ${f.fmt()} W)", "W/kg (FTP ${f.fmt()} W)"), color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
        }
        val vals = weekly.filterNotNull()
        if (vals.size >= 2) {
            Spacer(Modifier.height(10.dp))
            val lo = minOf(vals.min(), target?.first ?: vals.min()) - 0.8; val hi = maxOf(vals.max(), target?.second ?: vals.max()) + 0.8
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                fun y(v: Double) = (size.height * (1 - (v - lo) / (hi - lo))).toFloat()
                target?.let { (a, b) -> drawRect(RecGreen.copy(alpha = 0.13f), androidx.compose.ui.geometry.Offset(0f, y(b)), androidx.compose.ui.geometry.Size(size.width, y(a) - y(b))) }
                val pts = weekly.mapIndexedNotNull { i, v -> v?.let { androidx.compose.ui.geometry.Offset(size.width * i / (weekly.size - 1).coerceAtLeast(1), y(it)) } }
                for (k in 1 until pts.size) drawLine(TextPrimary, pts[k - 1], pts[k], 2.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                pts.lastOrNull()?.let { drawCircle(TextPrimary, 4.dp.toPx(), it) }
            }
            target?.let { (a, b) -> Text(t("Wunschgewicht ${a.fmt(1)}–${b.fmt(1)} kg", "Target weight ${a.fmt(1)}–${b.fmt(1)} kg"), color = RecGreen, fontSize = TextSize.Label) }
        }
        if (edit) {
            var a by remember { mutableStateOf(target?.first?.fmt(1) ?: "") }; var b by remember { mutableStateOf(target?.second?.fmt(1) ?: "") }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(t("von kg", "from kg") to a, t("bis kg", "to kg") to b).forEachIndexed { i, (l, v) ->
                    androidx.compose.material3.OutlinedTextField(v, { if (i == 0) a = it else b = it }, label = { Text(l) }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                }
                Text("OK", color = RecGreen, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable {
                    val x = a.replace(',', '.').toDoubleOrNull(); val y = b.replace(',', '.').toDoubleOrNull()
                    onTarget(if (x != null && y != null && x in 30.0..200.0 && y >= x) x to y else null); edit = false
                }.padding(8.dp))
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (target == null) t("Wunschgewicht festlegen (optional)", "Set a target weight (optional)") else t("Wunschgewicht ändern", "Change target weight"),
                color = LoadBlue, fontSize = TextSize.Caption, modifier = Modifier.clickable { edit = !edit })
            if (target != null) Text(t("entfernen", "remove"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.clickable { onTarget(null) })
        }
        Text(t("Eine Orientierung, kein Muss – die Leistung pro kg zählt mehr als die Waage.", "A guide, not a must – power per kg matters more than the scale."), color = TextSecondary, fontSize = TextSize.Label)
    }
}

/** Erkenntnisse aus den eigenen Daten. */
@Composable
fun InsightsContent(
    list: List<health.athletedata.app.Insights.Insight>, days: Int,
    patterns: health.athletedata.app.Patterns.Result? = null, patternsLoading: Boolean = false,
) = Scroll {
    DarkCard {
        Caps(t("Was dir guttut", "What helps you"), info = Info.INSIGHTS)
        Spacer(Modifier.height(4.dp))
        Text(t("Wie dein Körper auf Training, Schlaf und Gewohnheiten reagiert – aus deinen eigenen Daten.",
            "How your body responds to training, sleep and habits – from your own data."), color = TextSecondary, fontSize = TextSize.Footnote)
        if (patternsLoading) { Spacer(Modifier.height(10.dp)); LoadingBar() }
        if (list.isEmpty() && (patterns == null || patterns.isEmpty) && !patternsLoading) {
            Spacer(Modifier.height(8.dp))
            EmptyState(androidx.compose.material.icons.Icons.Filled.Insights, t("Noch keine deutlichen Muster", "No clear patterns yet"),
                t("Sie erscheinen, sobald genug Tage zusammenkommen (aktuell $days).", "They appear once enough days have come together (currently $days)."))
        }
    }
    patterns?.let { PatternCards(it) }
    list.forEach { ins ->
        val good = ins.better
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(ins.title, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
                    Text(t("${ins.metric} · ${ins.n} Mal", "${ins.metric} · ${ins.n} times"), color = TextSecondary, fontSize = TextSize.Caption)
                }
                Text((if (ins.diff > 0) "+" else "−") + health.athletedata.app.Insights.fmt(kotlin.math.abs(ins.diff)) + " " + ins.unit,
                    color = if (good) RecGreen else RecYellow, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            val mx = maxOf(ins.a, ins.b).coerceAtLeast(1.0)
            listOf(Triple(ins.a, ins.aLabel, if (good) RecYellow else RecGreen), Triple(ins.b, ins.bLabel, if (good) RecGreen else RecYellow)).forEach { (v, l, c) ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
                        Box(Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(c))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("${health.athletedata.app.Insights.fmt(v)} ${ins.unit} $l", color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.width(150.dp))
                }
            }
        }
    }
    Text(t("Beobachtungen aus deinen eigenen Daten, kein Beweis. Grundlage: die letzten 12 Monate.", "Observations from your own data, not proof. Based on the last 12 months."),
        color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(start = 4.dp))
}

@Composable
private fun BodyCard(
    title: String, info: Info?, color: Color, values: List<Double?>, labels: List<String>,
    unit: String, decimals: Int, higherIsBetter: Boolean?,
    headline: Double? = null, headlineSub: String? = null, empty: String = t("Keine Werte.", "No values."),
) {
    val present = values.filterNotNull()
    DarkCard {
        Caps(t("$title · Wochenschnitt", "$title · weekly average"), info = info)
        if (present.isEmpty()) {
            Spacer(Modifier.height(8.dp)); Text(empty, color = TextSecondary, fontSize = TextSize.Footnote); return@DarkCard
        }
        val now = headline ?: values.lastOrNull { it != null }
        val first = values.firstOrNull { it != null }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${now.fmt(decimals)} $unit", color = TextPrimary, fontSize = TextSize.Title1, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            val diff = if (now != null && first != null) now - first else null
            val sub = headlineSub ?: diff?.let { d ->
                if (Math.abs(d) < 0.5 * Math.pow(10.0, -decimals.toDouble())) t("gleich wie vor 3 Monaten", "same as 3 months ago")
                else (if (d > 0) "▲ " else "▼ ") + t("${Math.abs(d).fmt(decimals)} ggü. vor 3 Monaten", "${Math.abs(d).fmt(decimals)} vs. 3 months ago")
            }
            val subColor = when {
                headlineSub != null || diff == null || higherIsBetter == null -> TextSecondary
                (diff > 0) == higherIsBetter -> RecGreen
                else -> RecYellow
            }
            if (sub != null) Text(sub, color = subColor, fontSize = TextSize.Caption, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (headline == null) Text(t("Schnitt dieser Woche", "This week's average"), color = TextSecondary, fontSize = TextSize.Label)
        Spacer(Modifier.height(10.dp))
        LineChart(values, labels, color, format = { it.fmt(decimals) })
    }
}

// ---------- Strecken ----------

/** Umriss der Runde aus der letzten Einheit; leer, wenn es keinen gibt. */
@Composable
private fun RouteShapeOf(vm: AppViewModel, r: Progress.Route) {
    val last = r.rides.last(); val s = androidx.compose.runtime.remember(r) { Progress.Session(last.date.toString(), last.name, last.km, last.minutes, if (r.run) "run" else "ride") }
    val minis by vm.minis.collectAsState()
    LaunchedEffect(s) { vm.mini(s) }
    val m = minis[health.athletedata.app.MiniArt.key(s)]
    if (m?.kind == health.athletedata.app.MiniArt.Kind.ROUTE) MiniPicture(m, if (r.run) "run" else "ride", 60.dp)
}

/** „Dez. 2025“: Bei langen Zeiträumen gehört das Jahr dazu. */
internal fun monthYear(d: java.time.LocalDate): String = d.format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", health.athletedata.app.I18n.locale))

/** Tempo so, wie man es in der Sportart angibt. */
private fun tempo(kmh: Double, run: Boolean) = if (run) "${health.athletedata.app.RideStream.pace(kmh)} /km" else "${kmh.fmt(1)} km/h"

@Composable
fun RoutesContent(all: List<Progress.Route>, onPicture: (() -> Unit)? = null, favorites: Set<String> = emptySet(), onFavorite: ((Progress.Route) -> Unit)? = null, shape: @Composable (Progress.Route) -> Unit = {}, start: Int? = null) {
    val routes = androidx.compose.runtime.remember(all, favorites) { health.athletedata.app.RouteLog.sort(all, favorites) }
    // Gemerkt wird die Runde selbst: Ein Stern sortiert die Liste um
    var open by rememberSaveable { mutableStateOf(start?.let { routes.getOrNull(it) }?.let { "${it.name}|${it.km}" }) }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val sel = open?.let { k -> routes.firstOrNull { "${it.name}|${it.km}" == k } }
    if (sel != null) {
        DetailBack { open = null }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
                Caps(t("Streckenbuch", "Route book"), Modifier.weight(1f))
                onFavorite?.let { fav -> val on = health.athletedata.app.RouteLog.isFavorite(sel, favorites)
                    IconButton(onClick = { fav(sel) }) { Icon(if (on) Icons.Filled.Star else Icons.Filled.StarBorder, if (on) t("Keine Lieblingsrunde mehr", "Remove from favourites") else t("Als Lieblingsrunde merken", "Add to favourites"), tint = if (on) RecYellow else TextSecondary) } }
            }
            RouteDetail(sel, shape)
        }
        return
    }
    pages.SaveableStateProvider("list") { Scroll {
        onPicture?.let { RoutesPictureRow(it) }
        LocalVm.current?.let { RideRoutesSlot(it) }
        DarkCard {
            Caps(t("Streckenbuch · 12 Monate", "Route book · 12 months"), info = Info.ROUTES)
            Spacer(Modifier.height(6.dp))
            Text(t("Runden mit gleichem Namen und ähnlicher Länge, mindestens 3-mal gefahren oder gelaufen. Mit dem Stern bleiben Lieblingsrunden oben.", "Routes with the same name and similar length, done at least 3 times. Star your favourites to keep them on top."), color = TextSecondary, fontSize = TextSize.Footnote)
        }
        if (routes.isEmpty()) EmptyCard(androidx.compose.material.icons.Icons.Filled.Route, t("Noch keine Lieblingsstrecken", "No favourite routes yet"),
            t("Sobald du eine Runde mindestens 3-mal fährst oder läufst, vergleicht atmeo hier deine Zeiten.", "Once you ride or run a loop at least 3 times, atmeo compares your times here."))
        else DarkCard(padding = 6.dp) {
            routes.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                val first = r.rides.first(); val last = r.rides.last()
                val best = health.athletedata.app.RouteLog.best(r)
                Row(Modifier.fillMaxWidth().clickable { open = "${r.name}|${r.km}" }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (health.athletedata.app.RouteLog.isFavorite(r, favorites)) Icon(Icons.Filled.Star, t("Lieblingsrunde", "Favourite"), tint = RecYellow, modifier = Modifier.padding(end = 10.dp).size(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.name.replace("/Offroad-Radfahren", "").replace("-Radfahren", " Rad"), color = TextPrimary, fontSize = TextSize.Body,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("~${kmText(r.km)} · ${r.rides.size}× · ${t("seit", "since")} ${monthYear(first.date)}", color = TextSecondary, fontSize = TextSize.Caption)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(health.athletedata.app.RideStream.clock(best.minutes * 60), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
                        Text(if (last === best) t("Bestzeit, zuletzt", "Best, last time") else t("Bestzeit", "Best time"), color = if (last === best) RecGreen else TextSecondary, fontSize = TextSize.Label)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    } }
}

@Composable
private fun RouteDetail(r: Progress.Route, shape: @Composable (Progress.Route) -> Unit = {}, today: java.time.LocalDate = java.time.LocalDate.now()) = Scroll {
    val pts = r.rides.takeLast(10); val best = health.athletedata.app.RouteLog.best(r); val last = r.rides.last()
    val labels = pts.map { "${it.date.dayOfMonth}.${it.date.monthValue}." }
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.name, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                Text(t("~${kmText(r.km)} · seit ${monthYear(r.rides.first().date)}", "~${kmText(r.km)} · since ${monthYear(r.rides.first().date)}"), color = TextSecondary, fontSize = TextSize.Footnote)
            }
            shape(r)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric(t("Bestzeit", "Best time"), health.athletedata.app.RideStream.clock(best.minutes * 60), Modifier.weight(1.2f), sub = prettyDate(best.date.toString()), color = RecGreen)
            Metric(t("Zuletzt", "Last time"), health.athletedata.app.RideStream.clock(last.minutes * 60), Modifier.weight(1.2f), sub = prettyDate(last.date.toString()))
            Metric(t("Anzahl", "Count"), "${r.rides.size}×", Modifier.weight(0.8f), sub = t("12 Monate", "12 months"))
        }
        health.athletedata.app.RouteLog.trend(r)?.takeIf { kotlin.math.abs(it) >= 0.2 }?.let { d ->
            Text(if (d > 0) t("Du bist hier im Schnitt ${d.fmt(1)} km/h schneller als am Anfang.", "You are ${d.fmt(1)} km/h faster here than at the start, on average.")
                else t("Du bist hier im Schnitt ${(-d).fmt(1)} km/h langsamer als am Anfang.", "You are ${(-d).fmt(1)} km/h slower here than at the start, on average."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 12.dp)) }
    }
    val months = androidx.compose.runtime.remember(r) { health.athletedata.app.RouteLog.months(r, today) }
    if (months.count { it.speed != null } >= 2) DarkCard {
        val names = months.map { it.month.atDay(1).format(java.time.format.DateTimeFormatter.ofPattern("MMM", health.athletedata.app.I18n.locale)).trimEnd('.').take(3) }
        Caps(t("Monat für Monat · km/h", "Month by month · km/h"))
        Spacer(Modifier.height(8.dp))
        LineChart(months.map { it.speed }, names, Teal, format = { it.fmt(1) }, showValues = months.size <= 8)
        val most = months.maxBy { it.rides }
        Text(t("Am häufigsten im ${most.month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM", health.athletedata.app.I18n.locale))}: ${most.rides}-mal", "Most often in ${most.month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM", health.athletedata.app.I18n.locale))}: ${most.rides} times"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
    }
    DarkCard {
        Caps(t("Letzte ${pts.size} · Tempo (km/h)", "Last ${pts.size} · speed (km/h)"))
        Spacer(Modifier.height(8.dp))
        LineChart(pts.map { it.speedKmh }, labels, Teal, format = { it.fmt(1) })
    }
    if (pts.count { it.wattsPerBeat != null } >= 2) {
        DarkCard {
            Caps(t("Effizienz (Watt pro Herzschlag)", "Efficiency (watts per heartbeat)"), info = Info.EFFICIENCY)
            Spacer(Modifier.height(8.dp))
            LineChart(pts.map { it.wattsPerBeat }, labels, LoadBlue, format = { it.fmt(2) })
        }
    }
    DarkCard(padding = 6.dp) {
        Caps(t("Alle Einheiten", "All sessions"), Modifier.padding(start = 12.dp, top = 10.dp))
        r.rides.reversed().forEachIndexed { i, x ->
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(prettyDate(x.date.toString()), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(prettyDuration(x.minutes), x.avgHr?.let { "${it.fmt()} bpm" }, x.avgWatts?.let { "${it.fmt()} W" })
                        .joinToString(" · "), color = TextSecondary, fontSize = TextSize.Caption)
                }
                if (x === best) Icon(Icons.Filled.EmojiEvents, t("Bestzeit", "Best time"), tint = RecYellow, modifier = Modifier.padding(end = 6.dp).size(16.dp))
                Text(tempo(x.speedKmh, r.run), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
            }
        }
    }
}
