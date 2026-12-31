package health.athletedata.app.ui

import health.athletedata.app.objects
import health.athletedata.app.strings
import health.athletedata.app.range

import health.athletedata.app.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONObject


@Composable
fun TrainingScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.training.collectAsState()
    val days by vm.trainingDays.collectAsState()
    val season by vm.season.collectAsState()
    // Geöffnete Sportart ("ride") bzw. Einheit ("datum|name")
    var openSport by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var openSession by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    // Aus der Galerie geöffnet: Zurück führt wieder dorthin
    var fromGallery by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val want by vm.trainingNav.collectAsState()
    androidx.compose.runtime.LaunchedEffect(want) { want?.let { openSession = null; openSport = it; vm.trainingNav.value = null } }
    fun close(to: String? = null) { openSport = if (fromGallery) "gallery" else to; fromGallery = false }
    SlideNav(openSport to openSession, open = openSport != null || openSession != null) { (navSport, navSession) ->
    val sess = navSession?.split("|", limit = 2)
    when {
        navSport == "recap" -> RecapScreen(vm) { close() }
        navSport == "year" -> YearRecapScreen(vm) { close() }
        navSport == "month" -> { DetailBack { close() }; MonthRecapScreen(vm, health.athletedata.app.WeekStory.defaultMonth(java.time.LocalDate.now())) { close() } }
        sess != null -> ActivityByDateScreen(vm, sess[0], sess[1], within = navSport?.takeIf { it in health.athletedata.app.AllSessions.MAIN }) { openSession = null }
        navSport == "diary" -> DiaryScreen(vm, { openSport = null }) { s -> openSession = "${s.date}|${s.name}" }
        navSport == "all" -> AllSessionsScreen(vm, { openSport = null }, onRoutes = { openSport = "routes" }) { s -> openSession = "${s.date}|${s.name}" }
        navSport == "routes" -> RoutesPictureScreen(vm) { close("all") }
        navSport == "film" -> RoutesPictureScreen(vm, film = true) { close("all") }
        navSport == "gallery" -> GalleryScreen(vm, { openSport = null }, { l -> fromGallery = true; openSport = when (l) {
            health.athletedata.app.Gallery.Look.WEEK -> "recap"; health.athletedata.app.Gallery.Look.MONTH -> "month"; health.athletedata.app.Gallery.Look.YEAR -> "year"; health.athletedata.app.Gallery.Look.YEARFILM -> "film"; else -> "routes" } }) { s -> openSession = "${s.date}|${s.name}" }
        navSport != null -> SportSessionsScreen(vm, navSport, days, { openSport = null }) { s -> openSession = "${s.date}|${s.name}" }
        else -> Column(modifier.fillMaxSize()) {
            Spacer(Modifier.height(8.dp))
            // Beim Wechsel des Zeitraums bleibt die Seite stehen, bis die neuen Zahlen da sind
            val last = androidx.compose.runtime.remember { arrayOfNulls<JSONObject>(1) }
            (state as? health.athletedata.app.Load.Ok)?.let { last[0] = it.value }
            val shown = last[0]?.takeIf { state is health.athletedata.app.Load.Loading }?.let { health.athletedata.app.Load.Ok(it, refreshing = true) } ?: state
            LoadContent(shown, Modifier, onRetry = { vm.loadTraining(force = true) }) { data ->
                val ctx = androidx.compose.ui.platform.LocalContext.current
                androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadYearAgo() }
                val analysis by vm.analysis.collectAsState()
                val pins by health.athletedata.app.Pins.items.collectAsState(); var pinning by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadAllSessions(); vm.loadPerf() }
                val sessions by vm.allSessions.collectAsState(); val perf by vm.perf.collectAsState(); val hiddenNow by health.athletedata.app.Hidden.entries.collectAsState()
                val days0 = (season as? health.athletedata.app.Load.Ok)?.value?.history.orEmpty()
                val values = androidx.compose.runtime.remember(pins, sessions.list, perf, days0, hiddenNow, health.athletedata.app.Detail.simple) {
                    val list = sessions.list.filterNot { health.athletedata.app.Hidden.isHidden(null, it.date, it.name, hiddenNow) }
                    pins.map { it to if (list.isEmpty() && it.ordinal <= health.athletedata.app.Pins.Key.SWIM.ordinal) null else health.athletedata.app.Pins.of(it, days0, list, health.athletedata.app.TriEstimate.ftp(perf), java.time.LocalDate.now()) } }
                // Jahresziele brauchen alle Einheiten seit Januar
                val goals by health.athletedata.app.OwnGoals.entries.collectAsState(); var aiming by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }; val today = java.time.LocalDate.now()
                val lacks = goals.any { it.year } && !sessions.done && (sessions.oldest?.isAfter(today.withDayOfYear(1)) ?: true)
                androidx.compose.runtime.LaunchedEffect(lacks, sessions.oldest, sessions.loading) { if (lacks && sessions.oldest != null && !sessions.loading && sessions.error == null) vm.loadAllSessions(more = true) }
                val reached = androidx.compose.runtime.remember(goals, sessions.list, hiddenNow) { val list = sessions.list.filterNot { health.athletedata.app.Hidden.isHidden(null, it.date, it.name, hiddenNow) }; goals.map { health.athletedata.app.OwnGoals.of(it, list, today) } }
                if (aiming) GoalsDialog(goals, { w, y, v -> health.athletedata.app.OwnGoals.set(health.athletedata.app.appPrefs(ctx), w, y, v) }) { aiming = false }
                if (pinning) PinsDialog(pins, { health.athletedata.app.Pins.toggle(health.athletedata.app.appPrefs(ctx), it) }) { pinning = false }
                TrainingContent(data, (season as? health.athletedata.app.Load.Ok)?.value, pins = { PinsCard(values, { pinning = true }) { k -> when (k) {
                    health.athletedata.app.Pins.Key.HOURS -> openSport = "all"
                    health.athletedata.app.Pins.Key.RIDE, health.athletedata.app.Pins.Key.RUN, health.athletedata.app.Pins.Key.SWIM -> openSport = k.key
                    health.athletedata.app.Pins.Key.WEIGHT -> vm.progressSection.value = 3
                    health.athletedata.app.Pins.Key.FTP -> vm.progressSection.value = 1
                    else -> { vm.trendOpen.value = when (k) { health.athletedata.app.Pins.Key.SLEEP -> "SLEEP"; health.athletedata.app.Pins.Key.HRV -> "HRV"; health.athletedata.app.Pins.Key.RHR -> "RHR"; else -> "FITNESS" }; vm.progressSection.value = 5 } } }; if (goals.isNotEmpty()) GoalsCard(reached, today, lacks) { aiming = true } }, onGoal = if (goals.isEmpty()) ({ aiming = true }) else null,
                    range = { ChipRow(listOf(14 to t("2 Wochen", "2 weeks"), 28 to t("4 Wochen", "4 weeks"), 84 to t("12 Wochen", "12 weeks")), days, { vm.loadTraining(it); vm.loadAnalysis(it) }, inset = 0.dp) }, analysis = (analysis as? health.athletedata.app.Load.Ok)?.value, onRecap = { openSport = "recap" },
                    onMonthStory = if (java.time.LocalDate.now().dayOfMonth <= 7) ({ openSport = "month" }) else null,
                    onYear = if (health.athletedata.app.YearRecap.visible(java.time.LocalDate.now())) ({ openSport = "year" }) else null,
                    yearAgo = vm.yearAgo.collectAsState().value, onMonth = { vm.shareMonthReport(ctx) }, monthBusy = vm.monthBusy.collectAsState().value, monthError = vm.monthError.collectAsState().value,
                    onAll = { openSport = "all" }, onDiary = { openSport = "diary" }, onGallery = { openSport = "gallery" }) { openSport = it }
            }
        }
    }
    }
}

@Composable
fun TrainingContent(
    data: JSONObject, season: health.athletedata.app.Season? = null,
    analysis: JSONObject? = null,
    onRecap: (() -> Unit)? = null, onYear: (() -> Unit)? = null,
    yearAgo: health.athletedata.app.YearAgo? = null, onMonth: (() -> Unit)? = null, monthBusy: Boolean = false, monthError: String? = null,
    onMonthStory: (() -> Unit)? = null,
    onAll: (() -> Unit)? = null, onDiary: (() -> Unit)? = null, onGallery: (() -> Unit)? = null, pins: @Composable () -> Unit = {},
    /** Auswahl des Zeitraums; steht dort, wo sie wirkt. */ range: (@Composable () -> Unit)? = null, onGoal: (() -> Unit)? = null, /** „Mehr Auswertungen“ gleich aufgeklappt. */ expanded: Boolean = false,
    onSport: (String) -> Unit = {},
) {
            CardScroll {
                pins()
                // Eingang zur Liste aller Einheiten weit oben, damit man alte Trainings schnell findet
                onAll?.let { AllSessionsRow(onDiary, onGallery, it) }
                val now = java.time.LocalDate.now(); val month = health.athletedata.app.WeekStory.defaultMonth(now)
                RecapTiles(listOfNotNull(
                    onYear?.let { Triple(Sym.Sparkle, t("Dein Jahr ${health.athletedata.app.YearRecap.year(now)}", "Your ${health.athletedata.app.YearRecap.year(now)}"), it) },
                    onRecap?.let { Triple(Sym.Chart, t("Wochenrückblick", "Weekly recap"), it) },
                    onMonthStory?.let { Triple(Sym.Calendar, t("Dein ${health.athletedata.app.WeekStory.monthName(month)}", "Your ${health.athletedata.app.WeekStory.monthName(month)}"), it) }))
                range?.let { Column(Modifier.fullSpan().fillMaxWidth().padding(start = 4.dp, top = 10.dp)) { Caps(t("Dein Training", "Your training")); Spacer(Modifier.height(10.dp)); it() } }
                data.optJSONObject("range_totals")?.let { TotalsCard(it) }
                val disc = health.athletedata.app.Progress.disciplines(data)
                if (disc.isNotEmpty()) {
                    val targets = health.athletedata.app.Progress.raceTargets(season?.raceName, season?.raceType)
                    Row(Modifier.padding(start = 4.dp, top = 4.dp)) {
                        Caps(t("Sportarten", "Sports"), Modifier.weight(1f), info = Info.DISCIPLINES)
                        Caps(t("Antippen für Einheiten", "Tap for sessions"), color = TextSecondary.copy(alpha = 0.6f))
                    }
                    disc.forEach { d -> DisciplineCard(d, targets[d.key], season?.raceName) { onSport(d.key) } }
                }
                data.optJSONArray("weekly_volume")?.let { arr -> WeeksCard(arr.objects()) }
                var more by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(expanded) }
                FoldRow(t("Mehr Auswertungen", "More analysis"), t("Verteilung, Intensität, Plan, Pulszonen, Vorjahr", "Split, intensity, plan, heart rate zones, last year"), more) { more = !more }
                if (more) {
                    health.athletedata.app.SportSplit.of(data, season?.raceName, season?.raceType)?.let { SportSplitCard(it) }
                    AnalysisCards(analysis)
                    data.optJSONObject("plan_adherence")?.let { PlanCard(it) }
                    data.optJSONObject("hr_zones")?.let { HrZonesCard(it) }
                    yearAgo?.let { YearAgoCard(it, now.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear()), partial = true) }
                }
                val vm = LocalVm.current
                MoreList(listOfNotNull(
                    vm?.let { v -> MoreRow(Sym.Chart, LoadBlue, t("Dein Jahr als Kurve", "Your year as a curve")) { v.openExtra("yearcurve") } },
                    vm?.let { v -> MoreRow(androidx.compose.material.icons.Icons.Filled.Schedule, SleepPurple, t("Wann du trainierst", "When you train")) { v.openExtra("whentrain") } },
                    onMonth?.let { go -> MoreRow(Sym.Report, LoadBlue, t("Monatsbericht als PDF", "Monthly report as PDF"),
                        if (monthBusy) t("Wird erstellt …", "Creating …") else monthError ?: health.athletedata.app.MonthReport.monthName(health.athletedata.app.MonthReport.defaultMonth(now)), !monthBusy, !monthBusy && monthError != null, go) },
                    onGoal?.let { MoreRow(androidx.compose.material.icons.Icons.Filled.Flag, RecGreen, t("Eigenes Ziel setzen", "Set your own goal"), go = it) }))
                Spacer(Modifier.height(16.dp))
            }
}

/** Rückblicke als Kacheln, zwei nebeneinander. */
@Composable
private fun RecapTiles(tiles: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, () -> Unit>>) {
    if (tiles.isEmpty()) return
    Column(Modifier.fullSpan().fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row -> Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (icon, title, go) ->
                Row(Modifier.weight(1f).fillMaxHeight().clip(androidx.compose.foundation.shape.RoundedCornerShape(Corner.Card))
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(if (ThemeState.light) listOf(Color(0xFFD5F2E3), Color(0xFFDCE7F6)) else listOf(Color(0xFF0F5132), Color(0xFF16324F))))
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = go).padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = TextPrimary, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                    Text(title, color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold, maxLines = 2)
                } }
        } }
    }
}

/** Überschrift zum Auf- und Zuklappen. */
@Composable
private fun FoldRow(title: String, sub: String, open: Boolean, onClick: () -> Unit) =
    Row(Modifier.fullSpan().fillMaxWidth().card().clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (open) t("Zuklappen", "Collapse") else t("Aufklappen", "Expand"), onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            if (!open) Text(sub, color = TextSecondary, fontSize = TextSize.Caption)
        }
        Icon(androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.graphicsLayer { rotationZ = if (open) 180f else 0f })
    }

private class MoreRow(val icon: androidx.compose.ui.graphics.vector.ImageVector, val color: Color, val title: String, val sub: String? = null, val enabled: Boolean = true, val warn: Boolean = false, val go: () -> Unit)

/** Was man seltener braucht, als eine ruhige Liste statt einzelner Karten. */
@Composable
private fun MoreList(rows: List<MoreRow>) {
    if (rows.isEmpty()) return
    Column(Modifier.fullSpan().fillMaxWidth().card()) {
        rows.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 50.dp).height(1.dp).background(Track))
            Row(Modifier.fillMaxWidth().clickable(enabled = r.enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = r.go).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(r.icon, null, tint = r.color, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.title, color = TextPrimary, fontSize = TextSize.Body)
                    r.sub?.let { Text(it, color = if (r.warn) RecYellow else TextSecondary, fontSize = TextSize.Caption) }
                }
                Chevron()
            }
        }
    }
}

@Composable
fun SportSplitCard(r: health.athletedata.app.SportSplit.Result) {
    val colors = mapOf("swim" to Color(0xFF3FC1E8), "ride" to RecGreen, "run" to Color(0xFFFF8A3D))
    val names = mapOf("swim" to t("Schwimmen", "Swim"), "ride" to t("Rad", "Bike"), "run" to t("Laufen", "Run"))
    DarkCard {
        Caps(t("Verteilung", "Split"), info = Info.SPORT_SPLIT)
        Text(t("Anteil der Trainingszeit · Richtwert ${r.profile}", "Share of training time · guide for ${r.profile}"), color = TextSecondary, fontSize = TextSize.Caption)
        Spacer(Modifier.height(6.dp))
        val scale = 70f
        r.shares.forEach { sh ->
            val c = colors[sh.key] ?: TextSecondary
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                FitText(names[sh.key] ?: sh.key, TextStyle(fontSize = TextSize.Body), TextPrimary, Modifier.width(90.dp).padding(end = 6.dp))
                androidx.compose.foundation.Canvas(Modifier.weight(1f).height(16.dp)) {
                    val w = size.width; val h = size.height
                    drawRoundRect(Track, size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                    // Richtwert-Bereich
                    drawRect(c.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(w * sh.low / scale, 0f),
                        androidx.compose.ui.geometry.Size(w * (sh.high - sh.low) / scale, h))
                    val x = (w * (sh.pct.toFloat() / scale)).coerceIn(0f, w)
                    drawRoundRect(c, size = androidx.compose.ui.geometry.Size(x, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2), alpha = 0.85f)
                }
                Text("${Math.round(sh.pct)} %", color = when (sh.status) { -1 -> RecYellow; else -> TextPrimary }, fontSize = TextSize.Body, fontFamily = NumberFont,
                    fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
            Text(t("${minutesToHm(sh.hours * 60)} h · Richtwert ${sh.low}–${sh.high} %", "${minutesToHm(sh.hours * 60)} h · guide ${sh.low}–${sh.high} %"), color = TextSecondary, fontSize = TextSize.Label,
                modifier = Modifier.padding(start = 90.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(r.hint ?: t("Passt zur Renndistanz – alle drei Disziplinen im Richtbereich.", "Fits the race distance – all three disciplines within the guide."),
            color = if (r.hint != null) RecYellow else RecGreen, fontSize = TextSize.Footnote)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TotalsCard(t: JSONObject) {
    DarkCard {
        Caps("${prettyDate(t.str("from"))} – ${prettyDate(t.str("to"))}")
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric(t("Stunden", "Hours"), minutesToHm(t.num("hours")?.times(60)), m, sub = t("${minutesToHm(t.num("hours_per_week")?.times(60))} pro Woche", "${minutesToHm(t.num("hours_per_week")?.times(60))} per week")) },
            { m -> Metric(t("Einheiten", "Sessions"), t.num("sessions").fmt(), m) },
            { m -> Metric(t("Belastung", "Load"), t.num("load").fmt(), m, color = LoadBlue, info = Info.LOAD) },
        )
        val bySport = t.optJSONObject("by_sport")
        val dist = t.optJSONObject("by_sport_distance_display")
        if (bySport != null && bySport.length() > 0) {
            val entries = bySport.keys().asSequence().map { it to (bySport.num(it) ?: 0.0) }.sortedByDescending { it.second }.toList()
            val total = entries.sumOf { it.second }.coerceAtLeast(0.01)
            Spacer(Modifier.height(16.dp))
            StackedBar(entries.map { it.second.toFloat() to sport(it.first).color }, height = 10.dp)
            Spacer(Modifier.height(6.dp))
            // Name und Zeit statt nur Prozent: So erklärt sich der Balken von selbst
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                entries.filter { it.second * 60 >= 1 }.forEach { (sp, h) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(sport(sp).color))
                        Text(sport(sp).name, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(start = 5.dp, end = 4.dp))
                        Text("${minutesToHm(h * 60)} h", color = TextPrimary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun kmTxt(v: Double?) = v?.let { if (it < 10) "${it.fmt(1)} km" else "${it.fmt()} km" } ?: "–"

@Composable
private fun DisciplineCard(
    d: health.athletedata.app.Progress.Discipline,
    target: health.athletedata.app.Progress.RaceTarget?,
    raceName: String?,
    onClick: () -> Unit,
) {
    val st = sport(d.sport)
    // Schwimmen in Metern
    fun k(v: Double?) = if (health.athletedata.app.Units.isSwim(d.key)) v?.let { health.athletedata.app.Units.meters(it) } ?: "–" else kmTxt(v)
    Column(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(Corner.Card)).background(CardBg)
        .clickable(onClick = onClick).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(st.name, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                Text(t("${minutesToHm(d.hours * 60)} h · ${(d.share * 100).fmt()} % deiner Zeit", "${minutesToHm(d.hours * 60)} h · ${(d.share * 100).fmt()} % of your time"), color = TextSecondary, fontSize = TextSize.Caption)
            }
            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary)
        }
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric(t("Pro Woche", "Per week"), if (d.kmPerWeek != null) k(d.kmPerWeek) else "${minutesToHm(d.hoursPerWeek?.times(60))} h", m, size = 18,
                sub = if (d.kmPerWeek != null) "${minutesToHm(d.hoursPerWeek?.times(60))} h" else null) },
            { m -> Metric(t("Längster Tag", "Longest day"), k(d.longestKm), m, size = 18, sub = d.longestDate?.let { prettyDate(it) }) },
            { m -> Metric(t("Gesamt", "Total"), if (d.totalKm != null) k(d.totalKm) else "${minutesToHm(d.hours * 60)} h", m, size = 18) },
        )
        if (target != null && d.longestKm != null) {
            val pct = d.longestKm / target.longestTargetKm
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(t("Für ${raceName ?: "dein Zielrennen"}", "For ${raceName ?: "your goal race"}"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
                Text(t("${k(d.longestKm)} von ${k(target.longestTargetKm)} · ${(pct * 100).fmt()} %", "${k(d.longestKm)} of ${k(target.longestTargetKm)} · ${(pct * 100).fmt()} %"),
                    color = if (pct >= 1) RecGreen else TextPrimary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
            }
            Spacer(Modifier.height(6.dp))
            ProgressBar(pct.toFloat(), st.color, height = 6.dp)
            if (target.longestTargetKm < target.raceKm) {
                Spacer(Modifier.height(4.dp))
                Text(t("Richtwert ${k(target.longestTargetKm)} – die volle Renndistanz (${k(target.raceKm)}) läuft man im Training nicht.", "Guide ${k(target.longestTargetKm)} – you don't run the full race distance (${k(target.raceKm)}) in training."),
                    color = TextSecondary, fontSize = TextSize.Label)
            }
        }
    }
}

@Composable
private fun WeeksCard(weeks: List<JSONObject>) {
    if (weeks.isEmpty()) return
    val maxH = weeks.maxOf { it.num("hours") ?: 0.0 }.coerceAtLeast(1.0)
    DarkCard {
        Caps(t("Stunden pro Woche", "Hours per week"))
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            weeks.forEach { w ->
                val partial = w.optBoolean("is_partial_week")
                val bySport = w.optJSONObject("by_sport")
                val segs = bySport?.keys()?.asSequence()?.map { (bySport.num(it) ?: 0.0) to sport(it).color }?.filter { it.first > 0 }?.toList().orEmpty()
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    // Bei vielen Wochen ist für Minuten kein Platz
                    Text(if (weeks.size > 6) w.num("hours").fmt() else minutesToHm(w.num("hours")?.times(60)), color = TextSecondary, fontSize = TextSize.Label, maxLines = 1, softWrap = false)
                    Spacer(Modifier.height(2.dp))
                    Column(
                        Modifier.fillMaxWidth().fillMaxHeight((((w.num("hours") ?: 0.0) / maxH) * 0.85).toFloat().coerceIn(0.01f, 0.85f))
                            .clip(RoundedCornerShape(Corner.Bar)).background(if (partial) Track else Color.Transparent)
                    ) {
                        segs.forEach { (h, c) -> Box(Modifier.fillMaxWidth().weight(h.toFloat()).background(if (partial) c.copy(alpha = 0.45f) else c)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            weeks.forEach { w ->
                Text(dayMonth(w.str("week"), true), color = TextSecondary, fontSize = TextSize.Label, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        if (weeks.any { it.optBoolean("is_partial_week") }) {
            Spacer(Modifier.height(8.dp))
            Text(t("Blasse Balken = Woche noch nicht vollständig", "Faded bars = week not complete yet"), color = TextSecondary, fontSize = TextSize.Label)
        }
    }
}

@Composable
private fun PlanCard(p: JSONObject) {
    val pct = p.num("completion_pct")
    val color = if ((pct ?: 0.0) >= 85) RecGreen else RecYellow
    DarkCard {
        Caps(t("Trainingsplan", "Training plan"), info = Info.PLAN)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(((pct ?: 0.0) / 100).toFloat(), color, 84.dp, stroke = 8.dp) {
                Text("${pct.fmt()}%", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = TextSize.Title)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(t("${p.num("completed").fmt()} von ${p.num("planned_graded").fmt()} Einheiten", "${p.num("completed").fmt()} of ${p.num("planned_graded").fmt()} sessions"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                p.optJSONObject("key_sessions")?.let {
                    Text(t("Schlüsseleinheiten: ${it.num("completed").fmt()} erledigt, ${it.num("missed").fmt()} verpasst", "Key sessions: ${it.num("completed").fmt()} done, ${it.num("missed").fmt()} missed"), color = TextSecondary, fontSize = TextSize.Footnote)
                }
            }
        }
        p.optJSONArray("missed_sessions")?.takeIf { it.length() > 0 }?.let { arr ->
            Spacer(Modifier.height(14.dp))
            Caps(t("Verpasst", "Missed"))
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val st = sport(s.str("sport") ?: "")
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.str("title") ?: "", color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    Text(prettyDate(s.str("date")), color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
        }
    }
}

@Composable
private fun HrZonesCard(z: JSONObject) {
    val zones = z.optJSONObject("zones") ?: return
    val colors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, RecRed)
    val names = listOf(t("Regeneration", "Recovery"), t("Grundlage", "Endurance"), t("Tempo", "Tempo"), t("Schwelle", "Threshold"), t("Maximal", "Maximal"))
    DarkCard {
        Caps(t("Pulszonen · ${minutesToHm(z.num("total_hours")?.times(60))} h", "HR zones · ${minutesToHm(z.num("total_hours")?.times(60))} h"), info = Info.HR_ZONES)
        Spacer(Modifier.height(10.dp))
        (1..5).forEach { i ->
            val zo = zones.optJSONObject("z$i") ?: return@forEach
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(110.dp)) {
                    Text("Zone $i", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                    Text(names[i - 1], color = TextSecondary, fontSize = TextSize.Label)
                }
                ProgressBar(((zo.num("pct") ?: 0.0) / 100).toFloat(), colors[i - 1], Modifier.weight(1f), height = 10.dp)
                Text("${zo.num("pct").fmt()} %", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(50.dp))
            }
        }
    }
}
