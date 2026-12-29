package health.athletedata.app.ui

import health.athletedata.app.t
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Phase
import health.athletedata.app.Season
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val Lime = Color(0xFFB5E550)
/** Lindgrün als Schrift-/Linienfarbe – im hellen Design dunkler für Kontrast. */
private val LimeInk: Color get() = if (ThemeState.light) Color(0xFF5E8A00) else Color(0xFFB5E550)

/** Phasen in einer Farbfamilie: je näher am Rennen, desto kräftiger. */
private fun phaseColor(p: Phase) = Color(if (ThemeState.light) when (p) {
    Phase.BASE -> 0xFF9CC7B3; Phase.BUILD -> 0xFF3A946F; Phase.PEAK, Phase.TAPER -> 0xFF14573F; Phase.RACE -> 0xFF0C3F2E
} else when (p) {
    Phase.BASE -> 0xFF23705A; Phase.BUILD -> 0xFF4BB58D; Phase.PEAK, Phase.TAPER -> 0xFFC9F2CB; Phase.RACE -> 0xFFF2FBDC
})
/** Dieselben Farben als Schrift, mit genug Kontrast. */
private fun phaseInk(p: Phase) = if (p == Phase.BASE) (if (ThemeState.light) Color(0xFF1F7A58) else Color(0xFF56BD93)) else if (ThemeState.light && p == Phase.BUILD) Color(0xFF237A58) else phaseColor(p)

/** Der Punkt einer Phase: gefüllt, im Tapering ein offener Ring. */
@Composable
private fun PhaseDot(p: Phase, size: androidx.compose.ui.unit.Dp, alpha: Float = 1f) = Canvas(Modifier.size(size)) {
    val c = phaseColor(p).copy(alpha = alpha); val r = this.size.minDimension / 2
    if (p == Phase.TAPER) drawCircle(c, r - 0.8.dp.toPx(), style = Stroke(1.6.dp.toPx())) else drawCircle(c, r)
}

private fun dateShort(d: LocalDate) = "${d.dayOfMonth}.${d.monthValue}."

// ---------- Karte oben auf „Heute“ ----------

@Composable
fun SeasonCard(season: Season, onClick: () -> Unit) {
    val today = LocalDate.now()
    val days = ChronoUnit.DAYS.between(today, season.raceDate)
    val cur = season.currentCtl
    val soll = season.targetAt(today)
    val phase = season.phaseAt(today)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card))
            .background(Brush.linearGradient(listOf(CardBg, if (ThemeState.light) Color(0xFFE9F6DD) else Color(0xFF1A2410))))
            .clickable(onClick = onClick).padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("A-Rennen", "A race"), color = Color.Black, fontSize = TextSize.Label, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Bar)).background(Lime).padding(horizontal = 8.dp, vertical = 3.dp))
            Spacer(Modifier.width(6.dp))
            Text(season.raceType?.let { if (it.contains("Triathlon", true)) "Triathlon" else it } ?: t("Wettkampf", "Race"),
                color = TextPrimary, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Bar)).background(CardBg2).padding(horizontal = 8.dp, vertical = 3.dp))
            Spacer(Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary)
        }
        Spacer(Modifier.height(10.dp))
        Text(season.raceName, color = TextPrimary, fontSize = TextSize.Title1, fontWeight = FontWeight.Black)
        Text(t("${prettyDate(season.raceDate.toString())} ${season.raceDate.year} · noch $days Tage", "${prettyDate(season.raceDate.toString())} ${season.raceDate.year} · $days days to go"), color = TextSecondary, fontSize = TextSize.Footnote)
        season.otherRaces.minByOrNull { it.date }?.let { r ->
            Text(t("Vorher: ${r.name} · ${prettyDate(r.date.toString())} · noch ${ChronoUnit.DAYS.between(today, r.date)} Tage", "Before that: ${r.name} · ${prettyDate(r.date.toString())} · ${ChronoUnit.DAYS.between(today, r.date)} days to go"),
                color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            Metric("Fitness", cur.fmt(), Modifier.weight(1f), size = 20, color = LoadBlue, info = Info.FITNESS)
            Metric(t("Soll heute", "Target today"), soll.fmt(), Modifier.weight(1f), size = 20, info = Info.SEASON)
            Metric(t("Ziel", "Goal"), season.targetCtl.fmt(), Modifier.weight(1f), size = 20, color = LimeInk, info = Info.SEASON)
        }
        Spacer(Modifier.height(10.dp))
        // Fortschritt Richtung Ziel, mit Markierung für das heutige Soll
        val f = ((cur ?: 0.0) / season.targetCtl).toFloat().coerceIn(0f, 1f)
        val fs = (soll / season.targetCtl).toFloat().coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(10.dp)) {
            ProgressBar(f, LoadBlue, Modifier.fillMaxWidth(), height = 8.dp)
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val x = size.width * fs
                drawLine(TextPrimary, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(t("${((cur ?: 0.0) / season.targetCtl * 100).fmt()} % der Ziel-Fitness erreicht", "${((cur ?: 0.0) / season.targetCtl * 100).fmt()} % of target fitness reached"), color = TextSecondary, fontSize = TextSize.Label)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (phase != null) Pill(phase.phase.title, phaseInk(phase.phase))
            Spacer(Modifier.width(8.dp))
            if (cur != null) {
                val d = cur - soll
                Text(
                    when {
                        d >= 1 -> t("${d.fmt()} über Soll", "${d.fmt()} above target")
                        d <= -1 -> t("${(-d).fmt()} unter Soll", "${(-d).fmt()} below target")
                        else -> t("genau im Soll", "right on target")
                    },
                    color = if (d >= -1) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ---------- Punktefeld ----------

/** Aufteilung des Punktefelds: Spalten sind immer ganze Wochen, damit jeder Wochentag seine Spalte behält. */
internal data class FieldGrid(val first: LocalDate, val cols: Int, val rows: Int) {
    fun index(d: LocalDate) = ChronoUnit.DAYS.between(first, d).toInt()
    fun date(i: Int): LocalDate = first.plusDays(i.toLong())
    companion object {
        /** [width] in dp; so viele Wochen je Zeile, dass das Feld höchstens etwa [maxRows] Zeilen hoch wird. */
        fun of(today: LocalDate, race: LocalDate, historyStart: LocalDate?, width: Float, maxRows: Int = 19): FieldGrid {
            val from = Season.monday(maxOf(today.minusDays(34), historyStart ?: today))
            val n = ChronoUnit.DAYS.between(from, race).toInt() + 1
            val most = (width / 11f / 7).toInt().coerceAtLeast(2)
            val weeks = (2..most).firstOrNull { w -> (n + w * 7 - 1) / (w * 7) <= maxRows && width / (w * 7) <= 30f } ?: most
            val cols = weeks * 7
            return FieldGrid(from, cols, (n + cols - 1) / cols)
        }
    }
}

/** Ein Punkt je Tag bis zum Rennen: dahinter liegendes Training grau und nach Belastung groß, die Phasen werden zum Rennen hin kräftiger. */
@Composable
fun SeasonField(s: Season, today: LocalDate) {
    val days = ChronoUnit.DAYS.between(today, s.raceDate)
    val cur = s.currentCtl; val accent = sport("ride").color
    var picked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Zielrennen", "Goal race"), color = accent, info = Info.SEASON)
            Spacer(Modifier.width(10.dp))
            Text("${prettyDate(s.raceDate.toString())} ${s.raceDate.year}", color = TextSecondary, fontSize = TextSize.Caption)
        }
        Text(s.raceName, color = TextPrimary, fontSize = TextSize.Display, lineHeight = 36.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                Text("$days", color = TextPrimary, fontSize = 84.sp, lineHeight = 84.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Text(if (days == 1L) t("Tag", "day") else t("Tage", "days"), color = TextSecondary, fontSize = 26.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
            }
            Column(Modifier.padding(bottom = 12.dp), horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(cur.fmt(), color = TextPrimary, fontSize = 27.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(" → ${s.targetCtl.fmt()}", color = TextSecondary, fontSize = 22.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
                }
                Text(t("Fitness bis Ziel", "Fitness to goal"), color = TextSecondary, fontSize = TextSize.Caption)
                cur?.let { c -> val d = c - s.targetAt(today)
                    Text(when { d >= 1 -> t("${d.fmt()} über Soll", "${d.fmt()} above target"); d <= -1 -> t("${(-d).fmt()} unter Soll", "${(-d).fmt()} below target"); else -> t("genau im Soll", "right on target") },
                        color = if (d >= -1) accent else RecYellow, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(14.dp))
        val loads = androidx.compose.runtime.remember(s) { s.history.mapNotNull { h -> h.load?.let { h.date to it } }.toMap() }
        val races = s.otherRaces.filter { !it.date.isBefore(today) }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val g = FieldGrid.of(today, s.raceDate, s.history.firstOrNull()?.date, maxWidth.value)
            val px = maxWidth / g.cols; val py = minOf(26.dp, px * 1.12f)
            val top = g.index(today).let { n -> (0 until n).mapNotNull { loads[g.date(it)] }.sorted().let { v -> if (v.isEmpty()) 1.0 else v[(v.size * 0.92).toInt().coerceAtMost(v.lastIndex)] } }.coerceAtLeast(1.0)
            val phases = s.phases; val ink = TextPrimary; val past = TextSecondary; val goalC = phaseColor(Phase.RACE)
            val cd = t("Noch $days Tage bis ${s.raceName}. ", "$days days until ${s.raceName}. ") + phases.filter { !it.end.isBefore(today) }.joinToString { "${it.phase.title} ${prettyDate(maxOf(it.start, today).toString())} – ${prettyDate(it.end.toString())}" }
            Canvas(Modifier.fillMaxWidth().height(py * g.rows).semantics { contentDescription = cd }
                .pointerInput(g) { detectTapGestures { p ->
                    val i = (p.y / py.toPx()).toInt() * g.cols + (p.x / px.toPx()).toInt().coerceIn(0, g.cols - 1)
                    val d = g.date(i); picked = d.toString().takeIf { it != picked && !d.isAfter(s.raceDate) }
                } }) {
                val r = minOf(px.toPx(), py.toPx()) * 0.205f
                for (i in 0..g.index(s.raceDate)) {
                    val d = g.date(i); val c = Offset((i % g.cols + 0.5f) * px.toPx(), (i / g.cols + 0.5f) * py.toPx())
                    when {
                        d.isBefore(today) -> { val h = ((loads[d] ?: 0.0) / top).toFloat().coerceIn(0f, 1f); drawCircle(past.copy(alpha = 0.32f + 0.5f * h), r * (0.42f + 1.35f * kotlin.math.sqrt(h)), c) }
                        d == s.raceDate -> { drawCircle(goalC.copy(alpha = 0.22f), r * 2.7f, c); drawCircle(goalC, r * 1.6f, c); drawCircle(goalC, r * 2.25f, c, style = Stroke(1.5.dp.toPx())) }
                        d == today -> drawCircle(ink, r * 1.7f, c, style = Stroke(2.2.dp.toPx()))
                        else -> when (val p = phases.firstOrNull { !d.isAfter(it.end) }?.phase ?: Phase.BASE) {
                            Phase.TAPER, Phase.RACE -> drawCircle(phaseColor(Phase.TAPER), r * 0.86f, c, style = Stroke(1.5.dp.toPx()))
                            else -> drawCircle(phaseColor(p), r, c)
                        }
                    }
                    if (races.any { it.date == d }) drawCircle(ink, r * 1.85f, c, style = Stroke(1.4.dp.toPx()))
                    if (picked == d.toString() && d != today) drawCircle(ink, r * 2.05f, c, style = Stroke(2.2.dp.toPx()))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        FieldLegend(races.isNotEmpty())
        Spacer(Modifier.height(12.dp)); Hairline(); Spacer(Modifier.height(12.dp))
        val pick = picked?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        Text(if (pick != null) fieldDay(s, pick, today, loads[pick]) else fieldSentence(s, today), color = TextPrimary, fontSize = TextSize.Body, lineHeight = 21.sp)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FieldLegend(races: Boolean) = androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf(Phase.BASE, Phase.BUILD, Phase.PEAK, Phase.TAPER).forEach { p ->
        Row(verticalAlignment = Alignment.CenterVertically) { PhaseDot(p, 9.dp); Spacer(Modifier.width(5.dp)); Text(p.title, color = TextSecondary, fontSize = TextSize.Caption) }
    }
    if (races) Row(verticalAlignment = Alignment.CenterVertically) {
        val ink = TextPrimary; Canvas(Modifier.size(11.dp)) { drawCircle(ink, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.4.dp.toPx())) }
        Spacer(Modifier.width(5.dp)); Text(t("Weiteres Rennen", "Another race"), color = TextSecondary, fontSize = TextSize.Caption)
    }
}

private fun fieldSentence(s: Season, today: LocalDate): String {
    val p = s.phaseAt(today); val left = p?.let { ChronoUnit.DAYS.between(today, it.end).toInt() + 1 } ?: 0
    val span = if (left >= 14) t("${(left + 3) / 7} Wochen", "${(left + 3) / 7} weeks") else if (left == 1) t("1 Tag", "1 day") else t("$left Tage", "$left days")
    return when {
        p == null -> ""
        p.phase == Phase.RACE -> t("Rennwoche. ", "Race week. ")
        else -> t("Noch $span ${p.phase.title}. ", "$span of ${p.phase.title.lowercase()} left. ")
    } + t("Grau ist, was du schon trainiert hast: je größer der Punkt, desto mehr.", "Grey is what you've already trained: the bigger the dot, the more.")
}

/** Was an einem angetippten Tag war oder ansteht. */
private fun fieldDay(s: Season, d: LocalDate, today: LocalDate, load: Double?): String = prettyDate(d.toString()) + " · " + when {
    d == s.raceDate -> s.raceName
    d.isBefore(today) -> if ((load ?: 0.0) < 1) t("kein Training", "no training") else t("Belastung ${load.fmt()}", "load ${load.fmt()}")
    else -> listOfNotNull(s.otherRaces.firstOrNull { it.date == d }?.name, s.phases.firstOrNull { !d.isAfter(it.end) }?.phase?.title,
        t("Soll-Fitness ${s.targetAt(d).fmt()}", "target fitness ${s.targetAt(d).fmt()}")).joinToString(" · ")
}

// ---------- Saisonansicht ----------

@Composable
fun SeasonScreen(vm: AppViewModel, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    LaunchedEffect(Unit) { vm.loadSeason() }
    val state by vm.season.collectAsState()
    // Geöffnete Rennstrecke; sie bringt ihre eigene Kopfzeile mit
    var course by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        if (course == null) Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Saison", "Season"))
        }
        val prediction by vm.prediction.collectAsState()
        LoadContent(state, Modifier, onRetry = { vm.loadSeason(force = true) }) { season ->
            // Lauf-Prognose für die Laufdistanz des Zielrennens
            val dist = health.athletedata.app.SeasonHistory.predictionDistance(season.raceName, season.raceType)
            LaunchedEffect(dist) { dist?.let { vm.loadPrediction(it, season.raceName) }; vm.loadPerf() }
            val perf by vm.perf.collectAsState()
            val dists by vm.raceDist.collectAsState()
            val pred = prediction?.takeIf { it.distance == dist }
            val main = health.athletedata.app.Race(season.raceName, season.raceDate, "A", season.raceType)
            val weight = season.history.lastOrNull { it.weight != null }?.weight
            fun estimateFor(r: health.athletedata.app.Race, d: health.athletedata.app.Distances?, runBand: Pair<Double, Double>?) =
                d?.let {
                    val run = runBand ?: health.athletedata.app.RaceDistances.runFromPerf(perf, it.runKm)
                    health.athletedata.app.TriEstimate.estimate(health.athletedata.app.TriEstimate.Inputs(
                        swimCssSecPer100 = health.athletedata.app.TriEstimate.swimCss(perf),
                        ftpWatts = health.athletedata.app.TriEstimate.ftp(perf),
                        weightKg = weight, runLowSec = run?.first, runHighSec = run?.second,
                        swimKm = it.swimKm, bikeKm = it.bikeKm, runKm = it.runKm,
                        climbM = it.climbM ?: health.athletedata.app.TriEstimate.climbFor(r.name, it.bikeKm),
                    ))
                }
            val estimate = androidx.compose.runtime.remember(perf, pred, season, dists) {
                // Gleiche Rechnung wie im Hintergrund-Check (SeasonHistory)
                health.athletedata.app.SeasonHistory.estimate(main, vm.distancesFor(main), perf, weight, pred?.low, pred?.high, pred?.distance)
            }
            val prep = androidx.compose.runtime.remember(perf, season, dists) {
                season.otherRaces.associateWith { r -> vm.distancesFor(r).let { d -> d to estimateFor(r, d, null) } }
            }
            val history = androidx.compose.runtime.remember(estimate) {
                estimate?.let { vm.rememberEstimate(season.raceDate.toString(), it.total.mid) }.orEmpty()
            }
            val tests by vm.sweatTests.collectAsState()
            val cands by vm.sweatCandidates.collectAsState()
            val weathers by vm.raceWeather.collectAsState()
            val fuelSettings by vm.fuel.collectAsState()
            val gutLog by health.athletedata.app.Gut.entries.collectAsState()
            val fuel = androidx.compose.runtime.remember(estimate, prep, tests, cands, weathers, fuelSettings, gutLog) {
                val guts = listOf("ride", "run").mapNotNull { sp -> health.athletedata.app.Gut.summary(gutLog, sp)?.let { sp to it } }.toMap()
                fun planFor(r: health.athletedata.app.Race, e: health.athletedata.app.TriEstimate.Result?) = e?.let {
                    health.athletedata.app.RaceFuel.plan(it, vm.weatherFor(r).tempC, tests, fuelSettings.products, fuelSettings.sweatSodium, guts)
                }
                FuelUi(
                    mainRace = main, main = planFor(main, estimate),
                    prep = prep.mapValues { (r, v) -> planFor(r, v.second) },
                    weather = { vm.weatherFor(it) }, tests = tests, candidates = cands,
                    onTemp = vm::setRaceTemp, onForecast = vm::loadRaceForecast, onFind = vm::findSweatCandidates,
                    onAddTest = vm::addSweatTest, onRemoveTest = vm::removeSweatTest,
                )
            }
            val heat by vm.heat.collectAsState()
            LaunchedEffect(main) { if (health.athletedata.app.HeatPrep.relevant(main.date, vm.weatherFor(main).tempC)) vm.loadHeat(main) }
            LaunchedEffect(season.recentRaces) { vm.loadRaceSessions(season.recentRaces) }
            val raceSessions by vm.raceSessions.collectAsState()
            val reports = androidx.compose.runtime.remember(raceSessions, season, estimate) {
                season.recentRaces.sortedByDescending { it.date }.mapNotNull { r ->
                    val main = r.date == season.raceDate
                    health.athletedata.app.RaceReport.build(r, raceSessions[r.date.toString()], if (main) estimate else prep[r]?.second, if (main) season.goalHours else null)
                }
            }
            val goalState by vm.goalCheck.collectAsState()
            val goal = GoalUi(goalState, { m -> health.athletedata.app.Analysis.currentFromPerf(m, perf) },
                ChronoUnit.WEEKS.between(LocalDate.now(), season.raceDate).toInt().takeIf { it > 0 }, vm::checkGoal, vm::resetGoalCheck)
            val resState by vm.raceResult.collectAsState()
            val resName by vm.resultsName.collectAsState()
            val suggestion = (season.recentRaces.sortedByDescending { it.date } + main).firstOrNull { health.athletedata.app.Analysis.resultsCovered(it.name) }
                ?.let { it.name to it.date.year }
            val results = ResultsUi(resState, resName, suggestion, vm::lookupRaceResult, vm::resetRaceResult)
            // Rennstrecken: Hauptrennen zuerst, dann die übrigen, jeweils mit eigener Zeitschätzung
            val courses = androidx.compose.runtime.remember(season, estimate, prep, fuel, dists) { season.upcomingRaces.sortedBy { it.date != season.raceDate }.map { r ->
                if (r.date == season.raceDate) CourseRace(main, vm.distancesFor(main), estimate, fuel.main) else CourseRace(r, vm.distancesFor(r), prep[r]?.second, fuel.prep[r]) } }
            if (course != null && courses.none { health.athletedata.app.Course.key(it.race, "") == course }) LaunchedEffect(course) { course = null }
            courses.firstOrNull { health.athletedata.app.Course.key(it.race, "") == course }?.let { c -> CourseScreen(c) { course = null }; return@LoadContent }
            pages.SaveableStateProvider("season") { SeasonContent(season, pred, estimate, history, prep, { r, d -> vm.setDistances(r, d) }, fuel, heat, vm::addHeatManual, vm::setHeatIndoor, reports,
                androidx.compose.runtime.remember(season, dists) { season.upcomingRaces.associateWith { vm.distancesFor(it) } }, goal, results, courses, { course = health.athletedata.app.Course.key(it, "") }) }
        }
    }
}

@Composable
fun SeasonContent(
    s: Season,
    prediction: health.athletedata.app.AppViewModel.Prediction? = null,
    estimate: health.athletedata.app.TriEstimate.Result? = null,
    estimateHistory: List<Pair<String, Double>> = emptyList(),
    prep: Map<health.athletedata.app.Race, Pair<health.athletedata.app.Distances?, health.athletedata.app.TriEstimate.Result?>> = emptyMap(),
    onDistances: (health.athletedata.app.Race, health.athletedata.app.Distances?) -> Unit = { _, _ -> },
    fuel: FuelUi? = null,
    heat: health.athletedata.app.AppViewModel.Heat? = null,
    onHeatAdd: (String) -> Unit = {}, onHeatIndoor: (Boolean) -> Unit = {},
    reports: List<health.athletedata.app.RaceReport.Report> = emptyList(),
    raceDistances: Map<health.athletedata.app.Race, health.athletedata.app.Distances?> = emptyMap(),
    goal: GoalUi? = null,
    results: ResultsUi? = null,
    courses: List<CourseRace> = emptyList(), onCourse: (health.athletedata.app.Race) -> Unit = {},
    startWhat: health.athletedata.app.FormCurve.What = health.athletedata.app.FormCurve.What.PLAN,
) {
    val today = LocalDate.now()
    val cur = s.currentCtl
    CardScroll {
        reports.forEach { RaceReportCard(it) }
        val daysLeft = ChronoUnit.DAYS.between(today, s.raceDate)
        if (daysLeft >= 0) Box(Modifier.fullSpan()) { SeasonField(s, today) } else SeasonCard(s) {}
        if (daysLeft >= 0) {
            val sharingState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            var sharing by sharingState
            AppOutlinedButton(onClick = { sharing = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(androidx.compose.material.icons.Icons.Filled.Share, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Countdown teilen", "Share countdown"), color = TextPrimary)
            }
            if (sharing) ShareStudioDialog(androidx.compose.runtime.remember(s) { countdownShareContent(s, today) }, onDismiss = { sharing = false })
        }
        DarkCard(padding = 14.dp) {
            Caps(t("Trainingsbogen", "Training arc"), Modifier.padding(start = 4.dp), info = Info.ARC)
            Spacer(Modifier.height(10.dp))
            ArcChart(s, today)
            Spacer(Modifier.height(12.dp))
            Legend()
        }
        androidx.compose.runtime.remember(s, today) { health.athletedata.app.FormCurve.of(s, today) }?.let { c ->
            var what by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(startWhat) }
            FormCurveCard(c, today, what, androidx.compose.runtime.remember(s, today, what) { if (what == health.athletedata.app.FormCurve.What.PLAN) null else health.athletedata.app.FormCurve.whatIf(s, today, what) }) { what = it } }
        DarkCard {
            Caps(t("Phasen", "Phases"), info = Info.PHASES)
            s.phases.forEach { p ->
                val active = !today.isBefore(p.start) && !today.isAfter(p.end)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PhaseDot(p.phase, 11.dp, if (active) 1f else 0.7f)
                    Spacer(Modifier.width(10.dp))
                    Text(p.phase.title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    Text("${prettyDate(p.start.toString())} – ${prettyDate(p.end.toString())}", color = TextSecondary, fontSize = TextSize.Caption)
                }
                if (active) {
                    val total = ChronoUnit.DAYS.between(p.start, p.end) + 1
                    val done = ChronoUnit.DAYS.between(p.start, today) + 1
                    Text(t("Woche ${(done + 6) / 7} von ${(total + 6) / 7}", "Week ${(done + 6) / 7} of ${(total + 6) / 7}"), color = phaseInk(p.phase), fontSize = TextSize.Caption, modifier = Modifier.padding(start = 22.dp))
                }
            }
        }
        AllRacesCard(s.upcomingRaces, today, raceDistances, onDistances)
        PrepRacesCard(s, today, prep, onDistances, fuel)
        TriEstimateCard(estimate, s.goalHours, estimateHistory)
        CoursesCard(courses, onCourse)
        RaceFuelCard(fuel)
        LocalVm.current?.let { RaceSeasonSlot(it) }
        HeatCard(heat, today, onHeatAdd, onHeatIndoor)
        PredictionCard(prediction, s.raceName)
        DarkCard {
            Caps(t("Auf Kurs?", "On track?"), info = Info.ON_TRACK)
            Spacer(Modifier.height(10.dp))
            val need = s.requiredRampPerWeek(today)
            val last4 = s.history.filter { it.ctl != null && !it.date.isBefore(today.minusDays(28)) }
            val actualRamp = if (last4.size >= 2) (last4.last().ctl!! - last4.first().ctl!!) /
                (ChronoUnit.DAYS.between(last4.first().date, last4.last().date) / 7.0).coerceAtLeast(1.0) else null
            MetricRow(
                { m -> Metric(t("Nötig", "Needed"), need?.let { (if (it > 0) "+" else "") + it.fmt(1) } ?: "–", m, size = 20, sub = if (health.athletedata.app.Detail.simple) t("Fitness pro Woche", "Fitness per week") else t("CTL pro Woche", "CTL per week")) },
                { m -> Metric(t("Zuletzt", "Recently"), actualRamp?.let { (if (it > 0) "+" else "") + it.fmt(1) } ?: "–", m, size = 20, sub = t("Ø letzte 4 Wochen", "Avg last 4 weeks"),
                    color = if (actualRamp != null && need != null && actualRamp >= need) RecGreen else RecYellow) },
                { m -> Metric(t("Abstand", "Gap"), cur?.let { (if (it - s.targetAt(today) > 0) "+" else "") + (it - s.targetAt(today)).fmt() } ?: "–", m, size = 20, sub = t("zum Soll", "to target")) },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                t("Die Soll-Kurve steigt gleichmäßig von deiner Fitness am Saisonstart (${prettyDate(s.seasonStart.toString())}: ${s.startCtl.fmt()}) ", "The target curve rises evenly from your fitness at season start (${prettyDate(s.seasonStart.toString())}: ${s.startCtl.fmt()}) ") +
                    t("bis zum Ziel ${s.targetCtl.fmt()} am Ende der Spitze und fällt im Tapering leicht ab. Sie ist eine Orientierung, kein Muss – ", "to the goal of ${s.targetCtl.fmt()} at the end of the peak phase and drops slightly during the taper. It is a guide, not a must – ") +
                    t("Erholungswochen liegen bewusst darunter.", "recovery weeks are meant to sit below it."),
                color = TextSecondary, fontSize = TextSize.Caption,
            )
        }
        goal?.let { GoalCheckCard(it) }
        results?.let { RaceResultCard(it) }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    @Composable
    fun item(color: Color, label: String, dashed: Boolean = false, bar: Boolean = false) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 12.dp, bottom = 6.dp)) {
            Canvas(Modifier.width(18.dp).height(10.dp)) {
                if (bar) drawRoundRect(color, Offset(size.width / 2 - 3, 0f), Size(6f, size.height), CornerRadius(2f))
                else drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 3.dp.toPx(),
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 5f)) else null, cap = StrokeCap.Round)
            }
            Spacer(Modifier.width(4.dp))
            Text(label, color = TextSecondary, fontSize = TextSize.Label)
        }
    }
    androidx.compose.foundation.layout.FlowRow {
        item(LoadBlue, health.athletedata.app.Detail.fitnessTitle)
        item(LoadBlue.copy(alpha = 0.7f), t("Soll-Kurve", "Target curve"), dashed = true)
        item(LimeInk, t("Ziel", "Goal"), dashed = true)
        item(TextPrimary, t("Belastung/Woche", "Load/week"), bar = true)
        item(TextSecondary, t("Geplant", "Planned"), bar = true)
    }
}

/** Verlauf von ~13 Wochen zurück bis zum Rennen: Phasen, Fitness, Soll-Kurve, Ziel und Wochenbelastung. */
@Composable
private fun ArcChart(s: Season, today: LocalDate) {
    val start = (s.history.firstOrNull()?.date ?: today.minusDays(91)).let { Season.monday(it) }
    val end = s.raceDate.plusDays(3)
    val totalDays = ChronoUnit.DAYS.between(start, end).toFloat()
    val actualW = s.actualWeekly()
    val maxCtl = listOfNotNull(s.targetCtl, s.history.mapNotNull { it.ctl }.maxOrNull()).max() * 1.12
    val maxLoad = (actualW.values + s.plannedWeekly.values).maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val labelPaint = android.graphics.Paint().apply { isAntiAlias = true; textSize = 26f; color = TextSecondary.toArgb() }
    val boldPaint = android.graphics.Paint(labelPaint).apply { isFakeBoldText = true; color = TextPrimary.toArgb() }

    Canvas(Modifier.fillMaxWidth().height(280.dp)) {
        val left = 56f; val bottom = size.height - 40f; val top = 40f
        val w = size.width - left - 8f; val h = bottom - top
        fun x(d: LocalDate) = left + ChronoUnit.DAYS.between(start, d) / totalDays * w
        fun yCtl(v: Double) = (bottom - v / maxCtl * h).toFloat()

        // Phasen als Hintergrund
        s.phases.forEach { p ->
            val x0 = x(maxOf(p.start, start)); val x1 = x(p.end.plusDays(1))
            if (x1 > x0) {
                drawRect(phaseColor(p.phase).copy(alpha = 0.10f), Offset(x0, top), Size(x1 - x0, h))
                if (x1 - x0 > 70) {
                    val lp = android.graphics.Paint(labelPaint).apply { color = phaseInk(p.phase).toArgb(); isFakeBoldText = true; textSize = 22f }
                    val t = p.phase.title.uppercase()
                    drawContext.canvas.nativeCanvas.drawText(t, (x0 + x1) / 2 - lp.measureText(t) / 2, top + 26f, lp)
                }
            }
        }
        // Raster + Achse
        val step = if (maxCtl > 90) 30 else 20
        var v = 0
        while (v <= maxCtl) {
            val y = yCtl(v.toDouble())
            drawLine(Track, Offset(left, y), Offset(left + w, y), strokeWidth = 1f)
            drawContext.canvas.nativeCanvas.drawText("$v", 4f, y + 9f, labelPaint)
            v += step
        }
        // Wochenbalken (unten, auf eigene Skala bis 45 % der Höhe)
        val barW = (w / (totalDays / 7f) * 0.35f).coerceIn(3f, 14f)
        fun bar(monday: LocalDate, load: Double, color: Color) {
            val cx = x(monday.plusDays(3))
            val bh = (load / maxLoad * h * 0.45).toFloat()
            drawRoundRect(color, Offset(cx - barW / 2, bottom - bh), Size(barW, bh), CornerRadius(barW / 2))
        }
        val thisMonday = Season.monday(today)
        actualW.forEach { (mon, load) -> if (mon.isBefore(thisMonday)) bar(mon, load, TextPrimary.copy(alpha = 0.85f)) }
        s.plannedWeekly.forEach { (mon, load) -> if (!mon.isBefore(thisMonday)) bar(mon, load, TextSecondary.copy(alpha = 0.55f)) }

        // Ziel-Linie
        val yt = yCtl(s.targetCtl)
        drawLine(LimeInk, Offset(left, yt), Offset(left + w, yt), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
        val tp = android.graphics.Paint(labelPaint).apply { color = LimeInk.toArgb(); textSize = 22f; isFakeBoldText = true }
        drawContext.canvas.nativeCanvas.drawText(t("ZIEL", "GOAL") + " ${s.targetCtl.fmt()}", left + 8f, yt - 8f, tp)

        // Soll-Kurve ab Saisonstart
        val soll = Path()
        var d = maxOf(s.seasonStart, start); var first = true
        while (!d.isAfter(s.raceDate)) {
            val px = x(d); val py = yCtl(s.targetAt(d))
            if (first) { soll.moveTo(px, py); first = false } else soll.lineTo(px, py)
            d = d.plusDays(3)
        }
        drawPath(soll, LoadBlue.copy(alpha = 0.75f), style = Stroke(width = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f)), cap = StrokeCap.Round))

        // Ist-Fitness
        val pts = s.history.filter { it.ctl != null && !it.date.isBefore(start) }
        if (pts.size >= 2) {
            val line = Path().apply {
                moveTo(x(pts[0].date), yCtl(pts[0].ctl!!))
                pts.drop(1).forEach { lineTo(x(it.date), yCtl(it.ctl!!)) }
            }
            drawPath(line, LoadBlue, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            val last = pts.last()
            drawCircle(Bg, 6.dp.toPx(), Offset(x(last.date), yCtl(last.ctl!!)))
            drawCircle(LoadBlue, 4.dp.toPx(), Offset(x(last.date), yCtl(last.ctl)))
        }

        // Heute + Rennen
        val xt = x(today)
        drawLine(TextPrimary, Offset(xt, top), Offset(xt, bottom), strokeWidth = 2f)
        drawContext.canvas.nativeCanvas.drawText(t("HEUTE", "TODAY"), xt - boldPaint.measureText(t("HEUTE", "TODAY")) / 2, top - 10f, boldPaint)
        val xr = x(s.raceDate)
        drawLine(TextPrimary, Offset(xr, top), Offset(xr, bottom), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        val rl = t("RENNEN", "RACE")
        drawContext.canvas.nativeCanvas.drawText(rl, (xr - boldPaint.measureText(rl)).coerceAtLeast(left), top - 10f, boldPaint)
        s.otherRaces.forEach { r ->
            val xb = x(r.date)
            drawLine(RecYellow, Offset(xb, top + 60f), Offset(xb, bottom), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            drawCircle(RecYellow, 16f, Offset(xb, top + 44f))
            val bl = r.priority
            val p = android.graphics.Paint(boldPaint).apply { color = android.graphics.Color.BLACK }
            drawContext.canvas.nativeCanvas.drawText(bl, xb - p.measureText(bl) / 2, top + 44f + p.textSize / 3, p)
        }

        // Monatsbeschriftung
        var m = start.withDayOfMonth(1).plusMonths(1)
        val months = if (health.athletedata.app.I18n.en) listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        else listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")
        while (m.isBefore(end)) {
            val mx = x(m)
            drawLine(Track, Offset(mx, bottom), Offset(mx, bottom + 8f), strokeWidth = 2f)
            val t = months[m.monthValue - 1]
            drawContext.canvas.nativeCanvas.drawText(t, mx - labelPaint.measureText(t) / 2, bottom + 34f, labelPaint)
            m = m.plusMonths(1)
        }
        drawLine(Track, Offset(left, bottom), Offset(left + w, bottom), strokeWidth = 2f)
    }
}

/** Inhalt des Teilen-Studios für den Countdown zum Zielrennen. */
fun countdownShareContent(s: Season, today: LocalDate): ShareContent {
    val days = ChronoUnit.DAYS.between(today, s.raceDate)
    val phase = s.phases.firstOrNull { !today.isBefore(it.start) && !today.isAfter(it.end) }
    val stats = buildList {
        s.currentCtl?.let { add(t("Fitness", "Fitness") to it.fmt()) }
        add(t("Ziel-Fitness", "Target fitness") to s.targetCtl.fmt())
        phase?.let { add(t("Phase", "Phase") to it.phase.title) }
        add(t("Wochen", "Weeks") to ((days + 6) / 7).toString())
    }
    val ctl = s.history.mapNotNull { it.ctl }.takeLast(120)
    return ShareContent(
        key = "countdown", dialogTitle = t("Countdown teilen", "Share countdown"), title = null, stats = stats, cardStats = 3,
        cards = posterCards { c, sel, paper, h -> health.athletedata.app.SharePoster.countdown(c, s.raceName, s.raceDate, days, sel.stats, paper, h) } +
            reportCards { c, sel, dark, h -> health.athletedata.app.ShareReport.countdown(c, s.raceName, s.raceDate, days, sel.stats, ctl, s.targetCtl, dark, h) },
        overlay = { sel -> health.athletedata.app.Share.countdownOverlay(s.raceName, s.raceDate, days, sel.stats) },
        caption = { sel -> health.athletedata.app.ShareStudio.captionCountdown(s.raceName, days, sel.stats) },
    )
}

