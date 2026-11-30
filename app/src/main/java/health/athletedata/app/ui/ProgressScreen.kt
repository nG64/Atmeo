package health.athletedata.app.ui

import health.athletedata.app.t
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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

private val sections get() = listOf(t("Übersicht", "Overview"), t("Bestwerte", "Bests"), t("Kraft", "Strength"), t("Körper", "Body"), t("Strecken", "Routes"), "Trends", t("Erkenntnisse", "Insights"))

@Composable
fun ProgressScreen(vm: AppViewModel, modifier: Modifier) {
    val section by vm.progressSection.collectAsState()
    LaunchedEffect(section) { vm.onShow(3) }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sections.forEachIndexed { i, t ->
                FilterChip(
                    selected = section == i, onClick = { vm.progressSection.value = i }, label = { Text(t) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CardBg, labelColor = TextSecondary,
                        selectedContainerColor = TextPrimary, selectedLabelColor = OnText,
                    ),
                    border = null,
                )
            }
        }
        Box(Modifier.weight(1f)) {
            when (section) {
                0 -> TrainingScreen(vm, Modifier)
                1 -> {
                    val s by vm.curves.collectAsState(); val sw by vm.swimBests.collectAsState(); val perf by vm.perf.collectAsState()
                    LoadContent(s, Modifier, { vm.loadProgress(true) }) { CurvesContent(it, sw, health.athletedata.app.TriEstimate.swimCss(perf)) }
                }
                2 -> { val s by vm.strength.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { StrengthContent(Progress.strength(it.optJSONArray("workouts"))) } }
                3 -> {
                    val s by vm.season.collectAsState(); val perf by vm.perf.collectAsState(); val target by vm.weightTarget.collectAsState()
                    LaunchedEffect(Unit) { vm.loadPerf() }
                    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadNutritionTrend() }
                    val trend by vm.nutritionTrend.collectAsState()
                    LoadContent(s, Modifier, { vm.loadProgress(true); vm.loadNutritionTrend(true) }) { BodyContent(it, health.athletedata.app.TriEstimate.ftp(perf), target, vm::saveWeightTarget, trend) }
                }
                4 -> { val s by vm.routes.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { RoutesContent(Progress.routes(it)) } }
                6 -> {
                    val s by vm.trends.collectAsState()
                    LoadContent(s, Modifier, { vm.loadProgress(true) }) { InsightsContent(health.athletedata.app.Insights.all(it), it.optJSONArray("rows")?.length() ?: 0) }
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
private fun Scroll(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
    return (0 until arr.length()).map { arr.getJSONObject(it) }.associateBy { it.optInt("durationSec") }
}

private fun paceText(sec: Double) = "${sec.toInt() / 60}:${"%02d".format(Math.round(sec % 60).toInt().coerceAtMost(59))} /km"

@Composable
fun CurvesContent(c: JSONObject, swim: health.athletedata.app.SwimBests.Summary? = null, storedCss: Double? = null) = Scroll {
    val p90 = pointsOf(c.optJSONObject("power90")); val p365 = pointsOf(c.optJSONObject("power365"))
    if (p90.isNotEmpty() || p365.isNotEmpty()) {
        DarkCard {
            Caps(t("Rad · beste Leistung", "Bike · best power"), info = Info.BEST_POWER)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("", Modifier.weight(1f))
                Text(t("90 Tage", "90 days"), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                Text(t("12 Monate", "12 months"), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
            }
            (p90.keys + p365.keys).toSortedSet().forEach { d ->
                val a = p90[d]?.optDouble("bestValue"); val b = p365[d]?.optDouble("bestValue")
                HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(durLabel(d), color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(a?.let { "${it.fmt()} W" } ?: "–", color = if (a != null && b != null && a >= b - 0.5) RecGreen else TextPrimary,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                    Text(b?.let { "${it.fmt()} W" } ?: "–", color = TextSecondary, fontSize = 15.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(t("Grün = aktueller Wert ist auch dein bester der letzten 12 Monate.", "Green = current value is also your best of the last 12 months."), color = TextSecondary, fontSize = 11.sp)
        }
    }
    val r90 = pointsOf(c.optJSONObject("pace90")); val r365 = pointsOf(c.optJSONObject("pace365"))
    if (r90.isNotEmpty() || r365.isNotEmpty()) {
        DarkCard {
            Caps(t("Laufen · beste Pace", "Run · best pace"), info = Info.BEST_PACE)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("", Modifier.weight(1f))
                Text(t("90 Tage", "90 days"), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                Text(t("12 Monate", "12 months"), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
            }
            (r90.keys + r365.keys).toSortedSet().forEach { d ->
                val a = r90[d]?.optDouble("bestValue")?.takeIf { !it.isNaN() }; val b = r365[d]?.optDouble("bestValue")?.takeIf { !it.isNaN() }
                HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(durLabel(d), color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(a?.let(::paceText) ?: "–", color = if (a != null && b != null && a <= b + 0.5) RecGreen else TextPrimary,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                    Text(b?.let(::paceText) ?: "–", color = TextSecondary, fontSize = 15.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                }
            }
        }
    }
    SwimBestsCard(swim, storedCss)
}

@Composable
private fun SwimBestsCard(sw: health.athletedata.app.SwimBests.Summary?, storedCss: Double?) {
    if (sw == null || (sw.total == 0 && sw.swims == 0)) return
    fun mmss(sec: Double): String { val r = Math.round(sec).toInt(); return if (r >= 3600) "${r / 3600}:${"%02d".format(r % 3600 / 60)}:${"%02d".format(r % 60)}" else "${r / 60}:${"%02d".format(r % 60)}" }
    fun per100(sec: Double) = mmss(sec) + " /100 m"
    fun dist(m: Int) = if (m >= 1000 && m % 100 == 0) "${health.athletedata.app.Distances.fmt(m / 1000.0)} km" else "$m m"
    DarkCard {
        Caps(t("Schwimmen · beste Zeiten", "Swim · best times"), info = Info.BEST_SWIM)
        if (sw.loaded < sw.total) Text(t("Lade Schwimmeinheiten ${sw.loaded}/${sw.total} …", "Loading swims ${sw.loaded}/${sw.total} …"), color = TextSecondary, fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp))
        if (sw.best365.isEmpty() && sw.loaded >= sw.total) {
            Text(t("Keine Bahnen mit Zeiten gefunden – Bestzeiten gibt es für Becken-Schwimmen mit Bahnerkennung der Uhr.",
                "No timed lengths found – best times need pool swims with length detection on the watch."), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            return@DarkCard
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("", Modifier.weight(1f))
            Text(t("90 Tage", "90 days"), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(96.dp), textAlign = TextAlign.End)
            Text(t("12 Monate", "12 months"), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
        }
        health.athletedata.app.SwimBests.distances.filter { sw.best365.containsKey(it) }.forEach { d ->
            val a = sw.best90[d]; val b = sw.best365[d]
            HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(dist(d), color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Column(Modifier.width(96.dp), horizontalAlignment = Alignment.End) {
                    Text(a?.let { mmss(it.sec) } ?: "–", color = if (a != null && b != null && a.sec <= b.sec + 0.5) RecGreen else TextPrimary,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    a?.let { Text(per100(it.pacePer100), color = TextSecondary, fontSize = 10.sp) }
                }
                Text(b?.let { mmss(it.sec) } ?: "–", color = TextSecondary, fontSize = 15.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
            }
        }
        Spacer(Modifier.height(12.dp))
        val longest = sw.longest90 ?: sw.longest365
        MetricRow(
            { m -> Metric(t("Am Stück", "Non-stop"), longest?.let { dist(it.distM) } ?: "–", m, size = 20, sub = longest?.let { per100(it.sec / it.distM * 100) }) },
            { m -> Metric("CSS", sw.css?.let { mmss(it) } ?: "–", m, size = 20, sub = t("aus 200 + 400 m", "from 200 + 400 m"), info = Info.CSS) },
            { m -> Metric(t("Schwelle", "Threshold"), storedCss?.let { mmss(it) } ?: "–", m, size = 20, sub = "athletedata") },
        )
        Spacer(Modifier.height(10.dp))
        Text(t("Nur Kraul-Bahnen am Stück ohne Pause, aus ${sw.swims} Einheiten. Grün = bester Wert der letzten 12 Monate.",
            "Only freestyle lengths swum non-stop, from ${sw.swims} sessions. Green = best of the last 12 months."), color = TextSecondary, fontSize = 11.sp)
    }
}

// ---------- Kraft ----------

@Composable
fun StrengthContent(list: List<Progress.Exercise>) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val sel = list.firstOrNull { it.name == open }
    if (sel != null) {
        BackHandler { open = null }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
                Caps(t("Kraft", "Strength"))
            }
            ExerciseDetail(sel)
        }
        return
    }
    Scroll {
        val sugg = health.athletedata.app.Progress.suggestions(list)
        if (sugg.isNotEmpty()) DarkCard {
            Caps(t("Nächstes Mal", "Next time"), info = Info.STRENGTH_NEXT)
            sugg.forEach { sg ->
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sg.exercise, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(sg.detail, color = TextSecondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(sg.badge, color = if (sg.up) RecGreen else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (sg.up) RecGreen.copy(alpha = 0.16f) else CardBg2).padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
        }
        if (list.isEmpty()) Text(t("Keine Krafteinheiten aus Hevy gefunden.", "No strength sessions found from Hevy."), color = TextSecondary)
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
                        Text(e.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${e.points.size}× · zuletzt ${prettyDate(last.date.toString())} · " +
                            (last.bestWeight?.takeIf { it > 0 }?.let { "${it.fmt(if (it % 1 == 0.0) 0 else 1)} kg × ${last.bestReps}" } ?: t("${last.bestReps} Wdh.", "${last.bestReps} reps")),
                            color = TextSecondary, fontSize = 12.sp)
                    }
                    if (trend != null && Math.abs(trend) >= 0.5) {
                        Text((if (trend > 0) "▲ " else "▼ ") + if (e.weighted) "${Math.abs(trend).fmt(1)} kg 1RM" else t("${Math.abs(trend).fmt()} Wdh.", "${Math.abs(trend).fmt()} reps"),
                            color = if (trend > 0) RecGreen else RecRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun ExerciseDetail(e: Progress.Exercise) = Scroll {
    val pts = e.points.takeLast(10)
    DarkCard {
        Text(e.name, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(if (e.weighted) t("Geschätztes Maximalgewicht (1 Wdh.)", "Estimated one-rep max") else t("Meiste Wiederholungen pro Satz", "Most reps per set"), color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        LineChart(pts.map { e.metric(it) }, pts.map { "${it.date.dayOfMonth}.${it.date.monthValue}." }, Color(0xFFB07CFF),
            format = { if (e.weighted) it.fmt(1) else it.fmt() })
    }
    DarkCard(padding = 6.dp) {
        Caps(t("Einheiten", "Sessions"), Modifier.padding(start = 12.dp, top = 10.dp))
        e.points.reversed().forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(prettyDate(p.date.toString()), color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(p.bestWeight?.takeIf { it > 0 }?.let { "${it.fmt(if (it % 1 == 0.0) 0 else 1)} kg × ${p.bestReps}" } ?: t("${p.bestReps} Wdh.", "${p.bestReps} reps"),
                    color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (p.volume > 0) Text("  ${p.volume.fmt()} kg", color = TextSecondary, fontSize = 12.sp)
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
    NutritionTrendCard(trend, s.history.lastOrNull { it.weight != null }?.weight)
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
    Text(t("Wochenschnitte der letzten 13 Wochen – rechts ist diese Woche.", "Weekly averages of the last 13 weeks – this week on the right."), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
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
                    Text(latest.fmt(1), color = TextPrimary, fontSize = 34.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(" kg", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                first?.let { f -> val d = latest - f
                    Text((if (d > 0) "+" else if (d < 0) "−" else "±") + kotlin.math.abs(d).fmt(1) + t(" kg in ${weekly.size} Wochen", " kg in ${weekly.size} weeks"), color = TextSecondary, fontSize = 12.sp) }
            }
            ftp?.let { f ->
                Column {
                    Text(String.format(health.athletedata.app.I18n.locale, "%.2f", f / latest), color = LoadBlue, fontSize = 34.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(t("W/kg (FTP ${f.fmt()} W)", "W/kg (FTP ${f.fmt()} W)"), color = TextSecondary, fontSize = 12.sp)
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
            target?.let { (a, b) -> Text(t("Wunschgewicht ${a.fmt(1)}–${b.fmt(1)} kg", "Target weight ${a.fmt(1)}–${b.fmt(1)} kg"), color = RecGreen, fontSize = 11.sp) }
        }
        if (edit) {
            var a by remember { mutableStateOf(target?.first?.fmt(1) ?: "") }; var b by remember { mutableStateOf(target?.second?.fmt(1) ?: "") }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(t("von kg", "from kg") to a, t("bis kg", "to kg") to b).forEachIndexed { i, (l, v) ->
                    androidx.compose.material3.OutlinedTextField(v, { if (i == 0) a = it else b = it }, label = { Text(l) }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                }
                Text("OK", color = RecGreen, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    val x = a.replace(',', '.').toDoubleOrNull(); val y = b.replace(',', '.').toDoubleOrNull()
                    onTarget(if (x != null && y != null && x in 30.0..200.0 && y >= x) x to y else null); edit = false
                }.padding(8.dp))
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (target == null) t("Wunschgewicht festlegen (optional)", "Set a target weight (optional)") else t("Wunschgewicht ändern", "Change target weight"),
                color = LoadBlue, fontSize = 12.sp, modifier = Modifier.clickable { edit = !edit })
            if (target != null) Text(t("entfernen", "remove"), color = TextSecondary, fontSize = 12.sp, modifier = Modifier.clickable { onTarget(null) })
        }
        Text(t("Eine Orientierung, kein Muss – die Leistung pro kg zählt mehr als die Waage.", "A guide, not a must – power per kg matters more than the scale."), color = TextSecondary, fontSize = 11.sp)
    }
}

/** Erkenntnisse aus den eigenen Daten. */
@Composable
fun InsightsContent(list: List<health.athletedata.app.Insights.Insight>, days: Int) = Scroll {
    DarkCard {
        Caps(t("Das zeigen deine Daten", "What your data shows"), info = Info.INSIGHTS)
        if (list.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(t("Noch keine deutlichen Zusammenhänge – sie erscheinen, sobald genug Tage zusammenkommen (aktuell $days).",
                "No clear patterns yet – they appear once enough days have come together (currently $days)."), color = TextSecondary, fontSize = 13.sp)
        }
    }
    list.forEach { ins ->
        val good = ins.better
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(ins.title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(t("${ins.metric} · ${ins.n} Mal", "${ins.metric} · ${ins.n} times"), color = TextSecondary, fontSize = 12.sp)
                }
                Text((if (ins.diff > 0) "+" else "−") + health.athletedata.app.Insights.fmt(kotlin.math.abs(ins.diff)) + " " + ins.unit,
                    color = if (good) RecGreen else RecYellow, fontSize = 22.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            val mx = maxOf(ins.a, ins.b).coerceAtLeast(1.0)
            listOf(Triple(ins.a, ins.aLabel, if (good) RecYellow else RecGreen), Triple(ins.b, ins.bLabel, if (good) RecGreen else RecYellow)).forEach { (v, l, c) ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Track)) {
                        Box(Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("${health.athletedata.app.Insights.fmt(v)} ${ins.unit} $l", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(150.dp))
                }
            }
        }
    }
    Text(t("Beobachtungen aus deinen eigenen Daten, kein Beweis. Grundlage: die letzten 12 Monate.", "Observations from your own data, not proof. Based on the last 12 months."),
        color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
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
            Spacer(Modifier.height(8.dp)); Text(empty, color = TextSecondary, fontSize = 13.sp); return@DarkCard
        }
        val now = headline ?: values.lastOrNull { it != null }
        val first = values.firstOrNull { it != null }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${now.fmt(decimals)} $unit", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Black)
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
            if (sub != null) Text(sub, color = subColor, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (headline == null) Text(t("Schnitt dieser Woche", "This week's average"), color = TextSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        LineChart(values, labels, color, format = { it.fmt(decimals) })
    }
}

// ---------- Strecken ----------

@Composable
fun RoutesContent(routes: List<Progress.Route>) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val sel = open?.let { routes.getOrNull(it) }
    if (sel != null) {
        BackHandler { open = null }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
                Caps(t("Strecken", "Routes"))
            }
            RouteDetail(sel)
        }
        return
    }
    Scroll {
        DarkCard {
            Caps(t("Deine Strecken · 4 Monate", "Your routes · 4 months"), info = Info.ROUTES)
            Spacer(Modifier.height(6.dp))
            Text(t("Einheiten mit gleichem Namen und ähnlicher Länge, mindestens 3-mal gefahren oder gelaufen.", "Sessions with the same name and similar length, ridden or run at least 3 times."), color = TextSecondary, fontSize = 13.sp)
        }
        if (routes.isEmpty()) Text(t("Noch keine wiederholten Strecken gefunden.", "No repeated routes found yet."), color = TextSecondary)
        DarkCard(padding = 6.dp) {
            routes.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                val first = r.rides.first(); val last = r.rides.last()
                val d = last.speedKmh - r.rides.map { it.speedKmh }.average()
                Row(Modifier.fillMaxWidth().clickable { open = i }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name.replace("/Offroad-Radfahren", "").replace("-Radfahren", " Rad"), color = TextPrimary, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("~${kmText(r.km)} · ${r.rides.size}× · seit ${prettyDate(first.date.toString())}", color = TextSecondary, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${last.speedKmh.fmt(1)} km/h", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text((if (d >= 0) "▲ " else "▼ ") + t("${Math.abs(d).fmt(1)} ggü. Ø", "${Math.abs(d).fmt(1)} vs. avg"), color = if (d >= 0) RecGreen else RecYellow, fontSize = 11.sp)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun RouteDetail(r: Progress.Route) = Scroll {
    val pts = r.rides.takeLast(10)
    val labels = pts.map { "${it.date.dayOfMonth}.${it.date.monthValue}." }
    DarkCard {
        Text(r.name, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(t("~${kmText(r.km)} · ${r.rides.size} Einheiten", "~${kmText(r.km)} · ${r.rides.size} sessions"), color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        Caps(t("Tempo (km/h)", "Speed (km/h)"))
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
                    Text(prettyDate(x.date.toString()), color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(prettyDuration(x.minutes), x.avgHr?.let { "${it.fmt()} bpm" }, x.avgWatts?.let { "${it.fmt()} W" })
                        .joinToString(" · "), color = TextSecondary, fontSize = 12.sp)
                }
                Text("${x.speedKmh.fmt(1)} km/h", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
