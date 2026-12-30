package health.athletedata.app.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.OverlayData
import health.athletedata.app.RecapChart
import health.athletedata.app.RecapPage
import health.athletedata.app.Share
import health.athletedata.app.WeekShare
import health.athletedata.app.WeekStory
import health.athletedata.app.YearShare
import health.athletedata.app.t
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** Wie lange eine Story-Seite stehen bleibt, bevor es automatisch weitergeht. */
private const val PAGE_MS = 7000

/** Wochenrückblick als wischbare Story – mit Archiv (letzte 12 Wochen, Monate). */
@Composable
fun RecapScreen(vm: AppViewModel, shareNow: Boolean = false, onClose: () -> Unit) {
    var mode by remember { mutableStateOf("week") }
    DetailBack { if (mode == "week") onClose() else mode = if (mode == "month") "archive" else "week" }
    LaunchedEffect(Unit) { vm.loadRecap() }
    when (mode) {
        "archive" -> RecapArchive(vm, onWeek = { vm.loadRecap(force = true, start = it); mode = "week" },
            onMonth = { vm.loadMonthRecap(it); mode = "month" }, onClose = { mode = "week" })
        "month" -> MonthRecapScreen(vm, onArchive = { mode = "archive" }) { mode = "archive" }
        else -> {
            val state by vm.recap.collectAsState()
            Column(Modifier.fillMaxSize().readable(560.dp)) {
                LoadContent(state, Modifier.weight(1f), onRetry = { vm.loadRecap(force = true) }) { r ->
                    RecapStory(r.pages, onClose, week = r.week, loadRings = r.start?.let { m -> { vm.ringWeek(m) } }, onArchive = { vm.loadRecapArchive(); mode = "archive" },
                        shareNow = shareNow, title = r.week?.let { t("Woche ${it.weekNo} · ${it.range}", "Week ${it.weekNo} · ${it.range}") } ?: t("Wochenrückblick", "Weekly recap"))
                }
                if (state !is Load.Ok) {
                    Row(Modifier.padding(8.dp)) { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) } }
                }
            }
        }
    }
}

/** Monatsrückblick als Story. */
@Composable
fun MonthRecapScreen(vm: AppViewModel, month: YearMonth? = null, onArchive: (() -> Unit)? = null, onClose: () -> Unit) {
    LaunchedEffect(month) { if (month != null) vm.loadMonthRecap(month) }
    val state by vm.monthRecap.collectAsState()
    val shown by vm.monthShown.collectAsState()
    Column(Modifier.fillMaxSize().readable(560.dp)) {
        LoadContent(state, Modifier.weight(1f), onRetry = { shown?.let { vm.loadMonthRecap(it, force = true) } }) { pages ->
            RecapStory(pages, onClose, title = shown?.let { t("Monatsrückblick · ${WeekStory.monthName(it)}", "Month in review · ${WeekStory.monthName(it)}") } ?: t("Monatsrückblick", "Month in review"),
                onArchive = onArchive, footer = shown?.let { WeekStory.monthName(it) + t(" · getrackt mit atmeo", " · tracked with atmeo") })
        }
        if (state !is Load.Ok) {
            Row(Modifier.padding(8.dp)) { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) } }
        }
    }
}

/** Jahresrückblick als Story; teilen als einzelne Karte oder als Jahreskarte in drei Stilen. */
@Composable
fun YearRecapScreen(vm: AppViewModel, onClose: () -> Unit) {
    DetailBack(onBack = onClose)
    LaunchedEffect(Unit) { vm.loadYearRecap() }
    val state by vm.yearRecap.collectAsState()
    Column(Modifier.fillMaxSize().readable(560.dp)) {
        LoadContent(state, Modifier.weight(1f), onRetry = { vm.loadYearRecap(force = true) }) { pages ->
            val y = health.athletedata.app.YearRecap.year(LocalDate.now())
            val share = vm.yearShare.collectAsState().value
            if (share == null) RecapStory(pages, onClose, title = t("Jahresrückblick $y", "Year in review $y"), footer = t("Mein Jahr $y · getrackt mit atmeo", "My $y · tracked with atmeo"))
            else YearReelHost(vm, share, pages, onClose)
        }
        if (state !is Load.Ok) {
            Row(Modifier.padding(8.dp)) { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) } }
        }
    }
}

/**
 * Story wie bei Instagram: Seiten laufen von selbst weiter (Fortschrittsbalken), Gedrückthalten pausiert,
 * links tippen = zurück, rechts tippen = weiter. Teilen öffnet das Studio mit dieser Seite, den Wochenkarten und Overlays.
 */
@Composable
fun RecapStory(
    pages: List<RecapPage>, onClose: () -> Unit = {}, startPage: Int = 0, week: WeekShare? = null,
    title: String = t("Wochenrückblick", "Weekly recap"), year: YearShare? = null,
    onArchive: (() -> Unit)? = null, footer: String? = null, shareNow: Boolean = false,
    /** Lädt die sieben Tagesringe der Woche, sobald das Teilen geöffnet wird. */
    loadRings: (suspend () -> List<health.athletedata.app.DayRing.Day>?)? = null,
    /** Nur für Vorschaubilder: Fortschritt der aktuellen Seite festhalten. */
    previewProgress: Float? = null,
    /** Eigene Darstellung der Seite (Nummer, sichtbar?); null = die übliche Karte. */
    view: (@Composable (Int, Boolean, Modifier) -> Unit)? = null,
    /** Eigener Inhalt des Teilen-Studios für diese Seite. */
    content: ((Int) -> ShareContent)? = null,
    /** Zeile unter der Seite statt des Hinweises. */
    bottom: (@Composable () -> Unit)? = null,
) {
    var choose by remember { mutableStateOf(shareNow) }
    var rings by remember(week) { mutableStateOf<List<health.athletedata.app.DayRing.Day>?>(null) }
    val pager = rememberPagerState(startPage) { pages.size }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val progress = remember { Animatable(previewProgress ?: 0f) }
    var paused by remember { mutableStateOf(false) }
    var shownPage by remember { mutableIntStateOf(-1) }
    val auto = Motion.enabled && previewProgress == null
    LaunchedEffect(pager.currentPage) { if (pager.currentPage > 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    LaunchedEffect(pager.currentPage, paused, choose, auto) {
        if (shownPage != pager.currentPage) { shownPage = pager.currentPage; if (previewProgress == null) progress.snapTo(0f) }
        if (!auto || paused || choose) return@LaunchedEffect
        val left = ((1f - progress.value) * PAGE_MS).toInt()
        if (left > 0) progress.animateTo(1f, tween(left, easing = LinearEasing))
        // Eigene Coroutine: currentPage wechselt schon mitten im Blättern, das startet diesen Effekt neu
        // und würde die Bewegung sonst abbrechen (Seite bliebe halb verschoben stehen).
        if (pager.currentPage < pages.size - 1) { val next = pager.currentPage + 1; scope.launch { pager.animateScrollToPage(next) } }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            pages.indices.forEach { i ->
                val f = when {
                    i < pager.currentPage -> 1f
                    i > pager.currentPage -> 0f
                    auto || previewProgress != null -> progress.value
                    else -> 1f
                }
                Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
                    Box(Modifier.fillMaxWidth(f).height(3.dp).background(TextPrimary))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(title, Modifier.weight(1f))
            onArchive?.let { IconButton(onClick = it) { Icon(Icons.Filled.DateRange, t("Frühere Wochen und Monate", "Earlier weeks and months"), tint = TextPrimary) } }
            IconButton(onClick = { choose = true }) { Icon(Icons.Filled.Share, t("Teilen", "Share"), tint = TextPrimary) }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) }
        }
        if (choose) {
            val page = pages[pager.currentPage.coerceIn(0, pages.lastIndex)]
            if (week != null && loadRings != null) LaunchedEffect(week) { if (rings == null) rings = loadRings() }
            ShareStudioDialog(remember(page, week, year, rings) { content?.invoke(pager.currentPage) ?: recapShareContent(pages, page, week, year, footer, rings) }, onDismiss = { choose = false })
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
            val touch = Modifier.pointerInput(i) {
                detectTapGestures(
                    onPress = { paused = true; tryAwaitRelease(); paused = false },
                    onTap = { o ->
                        scope.launch {
                            if (o.x < size.width * 0.3f) { if (i > 0) pager.animateScrollToPage(i - 1) else progress.snapTo(0f) }
                            else if (i < pages.size - 1) pager.animateScrollToPage(i + 1) else onClose()
                        }
                    },
                )
            }
            if (view != null) view(i, pager.currentPage == i, touch) else RecapPageView(pages[i], pager.currentPage == i, onShare = { choose = true }, modifier = touch)
        }
        if (bottom != null) { bottom(); return@Column }
        Text(
            when {
                paused -> t("Pausiert – loslassen zum Weiterlaufen", "Paused – release to continue")
                pager.currentPage < pages.size - 1 -> t("Halten zum Pausieren · links tippen zurück", "Hold to pause · tap left to go back")
                else -> t("Tippen zum Schließen", "Tap to close")
            },
            color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun RecapPageView(p: RecapPage, visible: Boolean, modifier: Modifier = Modifier, revealAt: Float? = null, onShare: (() -> Unit)? = null) {
    p.hero?.let { RecapReveal(p, it, visible, modifier, revealAt, onShare); return }
    val accent = Color(p.color)
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(Corner.Sheet))
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), CardBg, CardBg)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(p.kicker.uppercase(), color = accent, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            CountUp(p.big, if (p.big.length > 5) 84.sp else 104.sp, visible)
            Spacer(Modifier.width(10.dp))
            Text(p.unit, color = accent, fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 18.dp).weight(1f, fill = false))
        }
        Text(p.text, color = TextPrimary, fontSize = TextSize.Headline)
        p.delta?.let { DeltaChip(it, p.deltaGood, Modifier.padding(top = 12.dp)) }
        p.chart?.let { ch ->
            Spacer(Modifier.height(20.dp))
            RecapChartView(ch, accent, visible)
        }
        if (p.lines.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            p.lines.forEach { (l, v) ->
                if (l == "★") Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("★", color = Color(0xFFFFC53D), fontSize = TextSize.Title)
                    Spacer(Modifier.width(10.dp))
                    Text(v, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
                } else Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                    Text(l, color = TextSecondary, fontSize = TextSize.Headline, modifier = Modifier.weight(1f))
                    Text(v, color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Grüne, orange oder neutrale Plakette mit dem Vergleich. */
@Composable
fun DeltaChip(text: String, good: Boolean?, modifier: Modifier = Modifier) {
    val c = when (good) { true -> RecGreen; false -> Color(0xFFFF8A3D); null -> TextSecondary }
    Text(text, color = c, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 6.dp))
}

/** Zählt die große Zahl hoch – auch Zeiten (6:05) und Kommazahlen (4,2). */
@Composable
fun CountUp(value: String, size: TextUnit, run: Boolean = true) {
    val time = Regex("^(\\d+):(\\d{2})$").find(value)
    val dec = Regex("^(\\d+)([.,])(\\d)$").find(value)
    val int = Regex("^([+−-]?)(\\d+)$").find(value)
    if (!Motion.enabled || (time == null && dec == null && int == null)) {
        Text(value, color = TextPrimary, fontSize = size, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1)
        return
    }
    val anim = remember(value) { Animatable(0f) }
    LaunchedEffect(value, run) { if (run) anim.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    val f = anim.value
    val shown = when {
        time != null -> { val m = ((time.groupValues[1].toInt() * 60 + time.groupValues[2].toInt()) * f).toInt(); "${m / 60}:${"%02d".format(m % 60)}" }
        dec != null -> { val tenth = ((dec.groupValues[1].toInt() * 10 + dec.groupValues[3].toInt()) * f).toInt(); "${tenth / 10}${dec.groupValues[2]}${tenth % 10}" }
        else -> int!!.groupValues[1] + (int.groupValues[2].toInt() * f).toInt()
    }
    Text(shown, color = TextPrimary, fontSize = size, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1)
}

/** Grafik einer Story-Seite; wächst beim Einblenden. */
@Composable
fun RecapChartView(ch: RecapChart, accent: Color, run: Boolean = true) {
    val grow = remember(ch) { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(ch, run) { if (run) grow.animateTo(1f, tween(900, delayMillis = 200, easing = FastOutSlowInEasing)) }
    val g = grow.value
    val dim = TextSecondary.copy(alpha = 0.25f)
    val sportColors = Share.sportColors.mapValues { Color(it.value) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(CardBg2.copy(alpha = 0.6f)).padding(14.dp)) {
        when (ch) {
            is RecapChart.Bars -> {
                val max = (ch.values.maxOrNull() ?: 0.0).coerceAtLeast(0.1)
                Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ch.values.forEachIndexed { i, v ->
                        val hi = i == ch.highlight
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            if (hi) Text(WeekStory.hm(v), color = TextPrimary, fontSize = TextSize.Label, fontWeight = FontWeight.Bold, maxLines = 1)
                            Box(Modifier.fillMaxWidth(0.7f).height((84 * (v / max) * g).coerceAtLeast(3.0).dp).clip(RoundedCornerShape(Corner.Bar))
                                .background(if (hi) Color(ch.color) else dim))
                        }
                    }
                }
                ChartLabels(ch.labels, ch.highlight)
            }
            is RecapChart.Days -> {
                val maxMin = ch.days.maxOfOrNull { it.second.values.sum() }?.coerceAtLeast(30.0) ?: 30.0
                Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ch.days.forEach { (_, m) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom)) {
                            if (m.values.sum() <= 0) Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(RoundedCornerShape(Corner.Bar)).background(dim))
                            listOf("other", "strength", "swim", "run", "ride").forEach { k ->
                                val v = m[k] ?: return@forEach
                                Box(Modifier.fillMaxWidth(0.7f).height((100 * (v / maxMin) * g).coerceAtLeast(3.0).dp).clip(RoundedCornerShape(Corner.Bar))
                                    .background(sportColors[k] ?: dim))
                            }
                        }
                    }
                }
                ChartLabels(ch.days.map { it.first }, -1)
            }
            is RecapChart.Split -> {
                Row(Modifier.fillMaxWidth().height(26.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ch.parts.filter { it.second > 0 }.forEach { (_, f, c) ->
                        Box(Modifier.weight(f.toFloat().coerceAtLeast(0.02f)).fillMaxSize().clip(RoundedCornerShape(Corner.Tile)).background(Color(c).copy(alpha = 0.25f + 0.75f * g)))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    ch.parts.forEach { (name, f, c) ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(Color(c)))
                            Spacer(Modifier.width(5.dp))
                            Text("$name ${Math.round(f * 100)} %", color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1)
                        }
                    }
                }
            }
            is RecapChart.Line -> {
                val color = Color(ch.color)
                val vals = ch.values
                val present = vals.filterNotNull() + listOfNotNull(ch.baseline)
                Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                    if (present.isEmpty()) return@Canvas
                    val lo = present.min(); val hi = present.max(); val span = (hi - lo).coerceAtLeast(1.0)
                    val n = vals.size.coerceAtLeast(2)
                    fun px(i: Int) = size.width * (i + 0.5f) / vals.size.coerceAtLeast(1)
                    fun py(v: Double) = (size.height - 10f - (v - lo) / span * (size.height - 30f)).toFloat()
                    ch.baseline?.let { b -> drawLine(dim, Offset(px(0), py(b)), Offset(px(vals.lastIndex), py(b)), 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))) }
                    val pts = vals.mapIndexedNotNull { i, v -> v?.let { Offset(px(i), py(it)) } }
                    val shown = (pts.size * g).toInt().coerceAtLeast(if (g > 0) 1 else 0)
                    val path = Path()
                    pts.take(shown).forEachIndexed { k, o -> if (k == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                    drawPath(path, color, style = Stroke(6f, cap = StrokeCap.Round))
                    pts.take(shown).forEach { drawCircle(color, 8f, it) }
                }
                ChartLabels(ch.labels, -1)
                ch.baseline?.let { Text(t("gestrichelt: dein 60-Tage-Schnitt", "dashed: your 60-day average"), color = TextSecondary, fontSize = TextSize.Label) }
            }
        }
    }
}

@Composable
private fun ChartLabels(labels: List<String>, highlight: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, l ->
            Text(l, color = if (i == highlight) TextPrimary else TextSecondary, fontSize = TextSize.Label, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
    }
}

/** Archiv: die letzten 12 Wochen und die letzten Monate. */
@Composable
fun RecapArchive(vm: AppViewModel, onWeek: (LocalDate) -> Unit, onMonth: (YearMonth) -> Unit, onClose: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadRecapArchive() }
    val state by vm.recapArchive.collectAsState()
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) }
            Text(t("Rückblicke", "Recaps"), color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
        }
        LoadContent(state, Modifier.weight(1f), onRetry = { vm.loadRecapArchive(force = true) }) { ctx ->
            RecapArchiveContent(WeekStory.weeks(ctx), today, onWeek, onMonth)
        }
    }
}

@Composable
fun RecapArchiveContent(weeks: List<Pair<LocalDate, Double>>, today: LocalDate, onWeek: (LocalDate) -> Unit, onMonth: (YearMonth) -> Unit) {
    val current = health.athletedata.app.WeekRecap.weekStart(today)
    val list = weeks.filter { it.first <= current }.reversed().take(12)
    val max = list.maxOfOrNull { it.second }?.coerceAtLeast(0.1) ?: 1.0
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readable().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Caps(t("Wochen", "Weeks"))
        if (list.isEmpty()) EmptyCard(Icons.Filled.DateRange, t("Noch keine Wochen", "No weeks yet"), t("Sobald Training da ist, erscheinen hier deine Wochen.", "Your weeks appear here once there is training."))
        list.forEach { (d, h) ->
            val end = d.plusDays(6)
            val kw = d.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
            Row(Modifier.fillMaxWidth().card().clickable { onWeek(d) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(118.dp)) {
                    Text(t("KW $kw", "Week $kw") + if (d == current) t(" · aktuell", " · latest") else "", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("${d.dayOfMonth}.${d.monthValue}. – ${end.dayOfMonth}.${end.monthValue}.", color = TextSecondary, fontSize = TextSize.Caption)
                }
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
                    Box(Modifier.fillMaxWidth((h / max).toFloat().coerceIn(0.02f, 1f)).fillMaxSize().clip(RoundedCornerShape(Corner.Bar)).background(if (d == current) RecGreen else RecGreen.copy(alpha = 0.55f)))
                }
                Text(WeekStory.hm(h) + " h", color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary)
            }
        }
        Caps(t("Monate", "Months"), Modifier.padding(top = 10.dp))
        val m0 = YearMonth.from(today)
        (0 until 6).map { m0.minusMonths(it.toLong()) }.forEach { m ->
            Row(Modifier.fillMaxWidth().card().clickable { onMonth(m) }.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Sym.Calendar, LoadBlue, 32.dp)
                Spacer(Modifier.width(12.dp))
                Text(WeekStory.monthName(m) + if (m == m0) t(" · bisher", " · so far") else "", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Studio-Inhalt für eine Story: diese Seite, die Wochen- bzw. Jahreskarten, Overlays und alle Seiten als Serie. */
fun recapShareContent(pages: List<RecapPage>, page: RecapPage, week: WeekShare?, year: YearShare?, footer: String?, rings: List<health.athletedata.app.DayRing.Day>? = null): ShareContent {
    val weekContent = week?.let { weekShareContent(it, rings) }
    val cards = buildList {
        add(StudioCard(t("Diese Seite", "This page"), page.kicker) { c, _, _ -> Share.page(c, page, week, footer) })
        weekContent?.let { addAll(it.cards) }
        val yearly = if (week != null) t("Jahr ", "Year ") else ""
        if (year != null) addAll(posterCards(yearly) { c, _, paper, h -> health.athletedata.app.SharePoster.year(c, year, paper, h) })
        if (year != null) addAll(reportCards(yearly) { c, _, dark, h -> health.athletedata.app.ShareReport.year(c, year, dark, h) })
    }
    val first = pages.firstOrNull()
    return ShareContent(
        key = weekContent?.key ?: "story", dialogTitle = t("Rückblick teilen", "Share recap"), title = null,
        stats = weekContent?.stats.orEmpty(), badges = week?.badges.orEmpty(), cardStats = 3,
        cards = cards, overlay = weekContent?.overlay,
        caption = { sel ->
            weekContent?.caption?.invoke(sel) ?: ((first?.let { "${it.kicker}: ${it.big} ${it.unit} · ${it.text}" } ?: "") + "\n\n#atmeo #Ausdauersport")
        },
        series = { c, sel -> pages.map { Share.page(c, it, week?.copy(badges = sel.badges), footer) } },
    )
}

/** Inhalt des Teilen-Studios für eine Woche; [rings] = die sieben Tagesringe, falls schon geladen. */
fun weekShareContent(w: WeekShare, rings: List<health.athletedata.app.DayRing.Day>? = null): ShareContent {
    val base = OverlayData.of(w)
    val stats = buildList {
        add(t("Einheiten", "Sessions") to w.sessions.toString())
        if (w.highlightLabel != null && w.highlightKm != null)
            add(w.highlightLabel to (if (w.highlightSport == "swim") health.athletedata.app.Units.meters(w.highlightKm) else "${w.highlightKm.fmt(1).removeSuffix(",0").removeSuffix(".0")} km"))
        w.planPct?.let { add(t("Plan erfüllt", "Plan done") to "$it %") }
        w.delta?.let { add(t("Vorwoche", "Last week") to it.substringBefore(" ")+" h") }
        w.sports.take(4).forEach { (k, h) -> add((Share.sportNames[k] ?: k) to Share.hm(h * 60) + " h") }
        w.ctl?.let { add(t("Fitness", "Fitness") to it.fmt()) }
    }.distinctBy { it.first }
    return ShareContent(
        key = "week", dialogTitle = t("Woche teilen", "Share week"), title = null, stats = stats, badges = w.badges, cardStats = 3,
        cards = posterCards { c, sel, paper, h -> health.athletedata.app.SharePoster.week(c, w.copy(badges = sel.badges), paper, h) } +
            ringCards(w, rings) +
            reportCards { c, sel, dark, h -> health.athletedata.app.ShareReport.week(c, w.copy(badges = sel.badges), dark, h) },
        overlay = { sel -> base.copy(stats = sel.stats) },
        caption = { sel -> health.athletedata.app.ShareStudio.captionWeek(w, sel.badges) },
    )
}

/** „Ringe“ dunkel und hell; leer, solange die Tage fehlen oder nirgends etwas eingetragen ist. */
private fun ringCards(w: WeekShare, rings: List<health.athletedata.app.DayRing.Day>?): List<StudioCard> {
    if (rings == null || rings.size != 7 || rings.all { it.done.isEmpty() && it.sleep == null }) return emptyList()
    return listOf(false, true).map { paper -> StudioCard(if (paper) t("Ringe hell", "Rings light") else t("Ringe", "Rings"), t("Sieben Tage als Ringe", "Seven days as rings"), if (paper) "rings_light" else "rings") { c, sel, f ->
        health.athletedata.app.PosterCards.weekRings(c, w.copy(badges = sel.badges), rings, paper, f.h) } }
}

/** Zeitpunkt innerhalb der Enthüllung (0..1) auf einen Abschnitt [a]..[b] abbilden. */
private fun phase(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)

/**
 * Eröffnungskarte mit Enthüllung: Figur und Titel, dann leuchtet der Hauptwert mit Funkenregen auf,
 * die Treppe baut sich auf, die Kacheln kommen nacheinander. [revealAt] hält einen Zeitpunkt fest (Vorschaubilder).
 */
@Composable
fun RecapReveal(p: RecapPage, h: health.athletedata.app.RecapHero, visible: Boolean, modifier: Modifier = Modifier, revealAt: Float? = null, onShare: (() -> Unit)? = null) {
    val accent = Color(p.color)
    val anim = remember(p) { Animatable(revealAt ?: if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(p, visible, revealAt) {
        if (revealAt != null) anim.snapTo(revealAt)
        else if (visible && Motion.enabled) anim.animateTo(1f, tween(3400, easing = LinearEasing))
    }
    val r = anim.value
    val night = Color(0xFF14121F)
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(Corner.Sheet))
            .background(Brush.verticalGradient(listOf(Color(0xFF221D38), night, night)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        // Kopf: Figur + Titel
        val head = phase(r, 0f, 0.14f)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.graphicsLayer { alpha = head; translationY = (1 - head) * 24f }) {
            CheerFigure(accent, phase(r, 0.08f, 0.4f), r, Modifier.size(84.dp, 104.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(h.line1.uppercase(), color = TextPrimary, fontSize = TextSize.Title1, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, letterSpacing = 0.5.sp)
                Text(h.line2, color = TextPrimary, fontSize = if (h.line2.length <= 4) 52.sp else 26.sp, fontFamily = NumberFont,
                    fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1)
            }
        }
        Spacer(Modifier.height(16.dp))

        // Leuchtender Hauptwert mit Funken und Lichtstreif
        val pop = phase(r, 0.14f, 0.26f)
        val burst = phase(r, 0.16f, 0.6f)
        val sweep = phase(r, 0.18f, 0.42f)
        Box(
            Modifier.fillMaxWidth().graphicsLayer { alpha = pop; val s = 0.9f + 0.1f * pop; scaleX = s; scaleY = s }
                .drawBehind {
                    val glow = 1f - 0.6f * phase(r, 0.3f, 0.7f)
                    drawRoundRect(accent.copy(alpha = 0.10f * glow + 0.05f), cornerRadius = CornerRadius(18.dp.toPx()))
                    for (k in 3 downTo 1) drawRoundRect(accent.copy(alpha = 0.10f * glow), Offset(-k * 3f, -k * 3f), Size(size.width + k * 6f, size.height + k * 6f),
                        CornerRadius(18.dp.toPx() + k * 3f), style = Stroke(k * 4f))
                    drawRoundRect(accent, cornerRadius = CornerRadius(18.dp.toPx()), style = Stroke(2.dp.toPx()))
                }
                .drawWithContent {
                    drawContent()
                    if (sweep in 0.001f..0.999f) {
                        val x = -size.width * 0.3f + size.width * 1.6f * sweep
                        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent), x - 90f, x + 90f))
                    }
                    sparks(accent, burst)
                }
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(h.label.uppercase(), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, modifier = Modifier.weight(1f))
                    h.rank?.let {
                        Text(it.uppercase(), color = accent, fontSize = TextSize.Caption, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                            modifier = Modifier.clip(RoundedCornerShape(Corner.Bar)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(countShown(p.big, FastOutSlowInEasing.transform(phase(r, 0.15f, 0.5f))), color = accent, fontSize = 76.sp,
                        fontFamily = NumberFont, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1)
                    Spacer(Modifier.width(8.dp))
                    Text(p.unit.uppercase(), color = accent, fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(bottom = 12.dp))
                }
            }
        }
        p.delta?.let { DeltaChip(it, p.deltaGood, Modifier.padding(top = 12.dp).graphicsLayer { alpha = phase(r, 0.35f, 0.45f) }) }

        // Treppe
        h.stairs?.let { st ->
            Spacer(Modifier.height(18.dp))
            Stairs(st, accent, phase(r, 0.42f, 0.7f))
        }

        // Kacheln nacheinander
        if (h.tiles.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                h.tiles.forEachIndexed { i, (l, v) ->
                    val a = phase(r, 0.66f + i * 0.07f, 0.78f + i * 0.07f)
                    Column(
                        Modifier.weight(1f).graphicsLayer { alpha = a; translationY = (1 - a) * 30f }
                            .clip(RoundedCornerShape(Corner.Tile)).background(Color.White.copy(alpha = 0.06f)).padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(l, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Text(v, color = TextPrimary, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(p.text, color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.graphicsLayer { alpha = phase(r, 0.85f, 1f) })
        onShare?.let { share ->
            Spacer(Modifier.height(18.dp))
            val a = phase(r, 0.88f, 1f)
            AppButton(
                onClick = share, enabled = a > 0.5f,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF14121F)),
                modifier = Modifier.fillMaxWidth().height(50.dp).graphicsLayer { alpha = a; val sc = 0.92f + 0.08f * a; scaleX = sc; scaleY = sc },
            ) { Text(t("Karte teilen", "Share card").uppercase(), fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
        }
    }
}

/** Zwischenwert beim Hochzählen ([f] 0..1) – Zeiten (6:05), Kommazahlen (4,2) und Tausender (5.490). */
internal fun countShown(value: String, f: Float): String {
    if (f >= 1f) return value
    val time = Regex("^(\\d+):(\\d{2})$").find(value)
    val dec = Regex("^(\\d+)([.,])(\\d)$").find(value)
    val digits = value.filter { it.isDigit() }
    return when {
        time != null -> { val m = ((time.groupValues[1].toInt() * 60 + time.groupValues[2].toInt()) * f).toInt(); "${m / 60}:${"%02d".format(m % 60)}" }
        dec != null -> { val tenth = ((dec.groupValues[1].toInt() * 10 + dec.groupValues[3].toInt()) * f).toInt(); "${tenth / 10}${dec.groupValues[2]}${tenth % 10}" }
        digits.isNotEmpty() && digits.length <= 9 && value.all { it.isDigit() || it == '.' || it == ',' || it == '\u202F' || it == ' ' } ->
            String.format(health.athletedata.app.I18n.locale, "%,d", (digits.toLong() * f).toLong())
        else -> value
    }
}

/** Funkenregen aus der Mitte des Rahmens; feste Zufallswerte, damit Vorschaubilder gleich bleiben. */
private val sparkSeeds = List(70) { i ->
    val rnd = java.util.Random(i * 7919L + 13)
    floatArrayOf(rnd.nextFloat() * 6.283f, 0.35f + rnd.nextFloat() * 0.9f, 1.5f + rnd.nextFloat() * 3.5f, rnd.nextFloat())
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.sparks(accent: Color, t: Float) {
    if (t <= 0f || t >= 1f) return
    val c = Offset(size.width * 0.32f, size.height * 0.62f)
    sparkSeeds.forEach { (ang, speed, rad, hue) ->
        val d = speed * t * size.width * 0.75f
        val o = Offset(c.x + kotlin.math.cos(ang) * d, c.y + kotlin.math.sin(ang) * d * 0.6f + t * t * 40f)
        val a = ((1f - t) * 1.3f).coerceAtMost(1f) * (0.65f + 0.35f * hue)
        val col = if (hue > 0.65f) Color.White else accent
        drawCircle(col.copy(alpha = a * 0.3f), rad * 3f * (1.2f - 0.5f * t), o)
        drawCircle(col.copy(alpha = a), rad * 1.4f * (1.2f - 0.5f * t), o)
    }
}

/** Selbst gezeichnete Figur in Leuchtlinien, reißt den Arm hoch; ein Stern funkelt über der Hand. */
@Composable
private fun CheerFigure(accent: Color, raise: Float, r: Float, modifier: Modifier) {
    val line = Color(0xFFB9A8FF)
    Canvas(modifier) {
        val w = size.width; val hh = size.height
        val sw = 3.dp.toPx()
        fun glowLine(a: Offset, b: Offset) {
            drawLine(line.copy(alpha = 0.25f), a, b, sw * 3, StrokeCap.Round)
            drawLine(line, a, b, sw, StrokeCap.Round)
        }
        val head = Offset(w * 0.5f, hh * 0.2f)
        drawCircle(line.copy(alpha = 0.25f), hh * 0.1f, head, style = Stroke(sw * 3))
        drawCircle(line, hh * 0.1f, head, style = Stroke(sw))
        val neck = Offset(w * 0.5f, hh * 0.32f); val hip = Offset(w * 0.5f, hh * 0.64f)
        glowLine(neck, hip)
        glowLine(hip, Offset(w * 0.36f, hh * 0.97f)); glowLine(hip, Offset(w * 0.64f, hh * 0.97f))
        val shoulder = Offset(w * 0.5f, hh * 0.38f)
        glowLine(shoulder, Offset(w * 0.3f, hh * 0.6f))
        // rechter Arm: von unten nach oben gerissen
        val ang = Math.toRadians((55.0 - 100.0 * raise)).toFloat()
        val len = hh * 0.34f
        val sh = Offset(w * 0.53f, hh * 0.38f)
        val hand = Offset(sh.x + kotlin.math.cos(ang) * len, sh.y + kotlin.math.sin(ang) * len)
        glowLine(sh, hand)
        // Medaille
        drawLine(accent.copy(alpha = 0.8f), Offset(w * 0.44f, hh * 0.33f), Offset(w * 0.5f, hh * 0.44f), sw * 0.7f)
        drawLine(accent.copy(alpha = 0.8f), Offset(w * 0.56f, hh * 0.33f), Offset(w * 0.5f, hh * 0.44f), sw * 0.7f)
        drawCircle(accent, hh * 0.045f, Offset(w * 0.5f, hh * 0.47f))
        // Stern über der Hand, funkelt
        if (raise > 0.6f) {
            val tw = 0.75f + 0.25f * kotlin.math.sin(r * 40f)
            val s = hh * 0.09f * phase(raise, 0.6f, 1f) * tw
            val c = Offset(hand.x, hand.y - s * 0.9f)
            val star = Path()
            for (k in 0 until 10) {
                val rr = if (k % 2 == 0) s else s * 0.45f
                val a = Math.toRadians(-90.0 + k * 36.0)
                val pt = Offset(c.x + (kotlin.math.cos(a) * rr).toFloat(), c.y + (kotlin.math.sin(a) * rr).toFloat())
                if (k == 0) star.moveTo(pt.x, pt.y) else star.lineTo(pt.x, pt.y)
            }
            star.close()
            drawCircle(accent.copy(alpha = 0.25f), s * 1.6f, c)
            drawPath(star, accent)
        }
    }
}

/** Treppe: vier Stufen von links oben nach rechts unten, die eigene Stufe leuchtet, darauf ein Stern. */
@Composable
private fun Stairs(st: health.athletedata.app.RecapStairs, accent: Color, g: Float) {
    val dim = Color(0xFF8E7CF0)
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = phase(g, 0f, 0.3f) }) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(st.caption.uppercase(), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                st.sub?.let { Text(it.uppercase(), color = accent, fontSize = TextSize.Label, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp) }
            }
        }
        Spacer(Modifier.height(10.dp))
        val n = st.steps.size
        Box(Modifier.fillMaxWidth().height(120.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val stepW = size.width / n
                val top = 34.dp.toPx(); val drop = (size.height - top - 26.dp.toPx()) / n
                for (i in 0 until n) {
                    val grow = phase(g, i * 0.15f, i * 0.15f + 0.4f)
                    if (grow <= 0f) continue
                    val y = top + i * drop
                    val you = i == st.you
                    val c = if (you) accent else dim
                    val x0 = i * stepW; val x1 = x0 + stepW * grow
                    drawRect((if (you) accent else dim).copy(alpha = if (you) 0.18f else 0.08f), Offset(x0, y), Size(x1 - x0, size.height - y))
                    drawLine(c.copy(alpha = 0.3f), Offset(x0, y), Offset(x1, y), 8f, StrokeCap.Round)
                    drawLine(c, Offset(x0, y), Offset(x1, y), 3f)
                    if (i > 0) drawLine(dim, Offset(x0, y - drop), Offset(x0, y), 3f)
                    // kleine Figur auf jeder Stufe, auf der eigenen ein Stern
                    if (grow >= 1f) {
                        val cx = x0 + stepW / 2; val base = y - 4f
                        val fh = if (you) 30.dp.toPx() else 20.dp.toPx()
                        val fc = if (you) accent else dim.copy(alpha = 0.8f)
                        drawCircle(fc, fh * 0.13f, Offset(cx, base - fh * 0.85f), style = Stroke(3f))
                        drawLine(fc, Offset(cx, base - fh * 0.72f), Offset(cx, base - fh * 0.3f), 3f)
                        drawLine(fc, Offset(cx, base - fh * 0.3f), Offset(cx - fh * 0.15f, base), 3f)
                        drawLine(fc, Offset(cx, base - fh * 0.3f), Offset(cx + fh * 0.15f, base), 3f)
                        if (you) {
                            drawLine(fc, Offset(cx, base - fh * 0.62f), Offset(cx - fh * 0.25f, base - fh * 0.95f), 3f)
                            drawLine(fc, Offset(cx, base - fh * 0.62f), Offset(cx + fh * 0.25f, base - fh * 0.95f), 3f)
                        } else {
                            drawLine(fc, Offset(cx, base - fh * 0.62f), Offset(cx - fh * 0.2f, base - fh * 0.4f), 3f)
                            drawLine(fc, Offset(cx, base - fh * 0.62f), Offset(cx + fh * 0.2f, base - fh * 0.4f), 3f)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxSize()) {
                st.steps.forEachIndexed { i, l ->
                    val you = i == st.you
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        Text(l.uppercase(), color = if (you) accent else TextSecondary, fontSize = TextSize.Label, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                            textAlign = TextAlign.Center, maxLines = 1,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 4.dp)
                                .graphicsLayer { alpha = phase(g, i * 0.15f + 0.3f, i * 0.15f + 0.5f) })
                    }
                }
            }
        }
    }
}
