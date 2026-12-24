package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AllSessions
import health.athletedata.app.AppViewModel
import health.athletedata.app.Diary
import health.athletedata.app.Hidden
import health.athletedata.app.MiniArt
import health.athletedata.app.Progress
import health.athletedata.app.t
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun DiaryScreen(vm: AppViewModel, onBack: () -> Unit, onOpen: (Progress.Session) -> Unit) {
    DetailBack(onBack = onBack)
    val st by vm.allSessions.collectAsState()
    val today = LocalDate.now()
    LaunchedEffect(Unit) { vm.loadAllSessions() }
    // Ein ganzes Jahr für die Balken oben: Abschnitt für Abschnitt nachladen
    LaunchedEffect(st.loading, st.oldest, st.error) {
        val o = st.oldest ?: return@LaunchedEffect
        if (!st.loading && st.error == null && !st.done && o.isAfter(today.withDayOfMonth(1).minusMonths(11))) vm.loadAllSessions(more = true)
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Tagebuch", "Diary"), Modifier.weight(1f))
        }
        val minis by vm.minis.collectAsState()
        DiaryContent(st, today, onMore = { vm.loadAllSessions(more = true) }, onRetry = { vm.loadAllSessions() }, minis = minis, onMini = vm::mini, onOpen = onOpen)
    }
}

private fun partColor(key: String) = if (key == "other") TextSecondary else sport(key).color

@Composable
fun DiaryContent(st: AllSessions.State, today: LocalDate = LocalDate.now(), onMore: () -> Unit = {}, onRetry: () -> Unit = {},
    minis: Map<String, MiniArt> = emptyMap(), onMini: suspend (Progress.Session) -> Unit = {}, startDay: String? = null, onOpen: (Progress.Session) -> Unit = {}) {
    val hidden by Hidden.entries.collectAsState()
    val list = remember(st.list, hidden) { st.list.filterNot { Hidden.isHidden(null, it.date, it.name, hidden) } }
    val months = remember(list, st.oldest, today) { Diary.months(list, st.oldest, today) }
    val long = remember(months) { Diary.longDay(months) }
    var picked by rememberSaveable { mutableStateOf(startDay) }
    val state = rememberLazyListState(); val scope = rememberCoroutineScope()
    if (st.list.isEmpty()) {
        Column(Modifier.padding(16.dp)) {
            if (st.error != null) EmptyCard(Sym.Calendar, t("Konnte nicht laden", "Couldn't load"), st.error, action = t("Nochmal", "Retry") to onRetry)
            else if (st.loading || st.oldest == null) DarkCard { SkeletonLines(6) }
            else EmptyCard(Sym.Calendar, t("Noch keine Einheiten", "No sessions yet"), t("Sobald du trainierst, füllt sich dein Kalender.", "Your calendar fills up as soon as you train."))
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = listPadding()) {
        item(key = "year") {
            YearBars(months, today) { ym -> months.indexOfFirst { it.ym == ym }.takeIf { it >= 0 }?.let { i -> scope.launch { if (Motion.enabled) state.animateScrollToItem(i + 1) else state.scrollToItem(i + 1) } } }
        }
        months.forEach { m ->
            item(key = "${m.ym}") {
                MonthSheet(m, long, today, picked, { picked = if (picked == it) null else it }) { s ->
                    val key = MiniArt.key(s); LaunchedEffect(key) { onMini(s) }
                    PictureRow(s, minis[key]) { onOpen(s) }
                }
            }
        }
        item(key = "more") {
            Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    st.loading -> LoadingBar(Modifier.fillMaxWidth(0.5f))
                    st.done -> Text(t("Keine älteren Einheiten gefunden", "No older sessions found"), color = TextSecondary, fontSize = TextSize.Caption)
                    else -> AppOutlinedButton(onClick = onMore) { Text(t("Ältere laden", "Load older")) }
                }
                if (st.error != null) Text(st.error, color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Die letzten zwölf Monate als Balken (Trainingszeit); antippen springt zum Monat. Darunter die Farberklärung. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearBars(months: List<Diary.Month>, today: LocalDate, onPick: (YearMonth) -> Unit) {
    val by = months.associateBy { it.ym }; val now = YearMonth.from(today)
    val last = (11L downTo 0L).map { now.minusMonths(it) }; val max = last.maxOf { by[it]?.minutes ?: 0.0 }.coerceAtLeast(1.0)
    val accent = sport("ride").color; val quiet = Track; val year = last.sumOf { by[it]?.minutes ?: 0.0 }
    Column(Modifier.padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Letzte 12 Monate", "Last 12 months"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
            Text("${(year / 60).fmt()} h", color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            last.forEach { ym ->
                val min = by[ym]?.minutes ?: 0.0
                Column(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable { onPick(ym) }.padding(vertical = 4.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${AllSessions.monthLabel(ym)}: ${prettyDuration(min)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.width(15.dp).height(44.dp)) {
                        val h = (size.height * min / max).toFloat().coerceAtLeast(3.dp.toPx())
                        drawRoundRect(if (ym == now) accent else quiet, Offset(0f, size.height - h), Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                    }
                    Text(AllSessions.monthLabel(ym, false).take(1), color = if (ym == now) TextPrimary else TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 5.dp),
                        fontWeight = if (ym == now) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AllSessions.sports(months.flatMap { m -> m.days.values.flatMap { it.sessions } }).forEach { k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(partColor(k))); Spacer(Modifier.width(6.dp))
                    Text(if (k == "other") t("Sonstige", "Other") else sport(k).name, color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
        }
        Text(t("Je größer der Punkt, desto mehr Training. Tippe auf einen Tag.", "The bigger the dot, the more training. Tap a day."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Ein Monat als Kalender; die Einheiten des angetippten Tages erscheinen unter seiner Woche. */
@Composable
private fun MonthSheet(m: Diary.Month, long: Double, today: LocalDate, picked: String?, onPick: (String) -> Unit, row: @Composable (Progress.Session) -> Unit) {
    val ink = TextPrimary; val quiet = Track
    // Bei großer Schrift braucht die Zahl über dem Punkt mehr Platz
    val head = 13.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f); val cell = 41.dp + head
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 26.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text(AllSessions.monthLabel(m.ym, m.ym.year != today.year), color = TextPrimary, fontSize = 25.sp, lineHeight = 28.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${m.count} ${if (m.count == 1) t("Einheit", "session") else t("Einheiten", "sessions")} · ${prettyDuration(m.minutes)}",
                color = TextSecondary, fontSize = 16.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i -> Text(shortWeekday(LocalDate.of(2024, 1, 1).plusDays(i.toLong()).toString()), color = TextSecondary, fontSize = TextSize.Label, maxLines = 1, softWrap = false,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        Hairline(Modifier.padding(top = 6.dp, bottom = 4.dp))
        repeat(m.weeks) { w ->
            Row(Modifier.fillMaxWidth()) {
                (0 until 7).forEach { c ->
                    val n = w * 7 + c - m.lead + 1
                    if (n !in 1..m.ym.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(cell)); return@forEach }
                    val d = m.ym.atDay(n); val day = m.days[n]; val sel = picked == d.toString()
                    val parts = day?.parts.orEmpty().map { (k, f) -> partColor(k) to f }
                    val words = prettyDate(d.toString()) + ": " + (day?.let { x -> x.sessions.joinToString { it.name.ifBlank { sport(it.sport ?: "").name } } + ", " + prettyDuration(x.minutes) } ?: t("kein Training", "no training"))
                    Box(Modifier.weight(1f).height(cell).clip(RoundedCornerShape(10.dp)).background(if (sel) CardBg2 else androidx.compose.ui.graphics.Color.Transparent)
                        .then(if (day != null) Modifier.clickable { onPick(d.toString()) } else Modifier).semantics(mergeDescendants = true) { contentDescription = words }) {
                        Text("$n", color = if (d == today) ink else TextSecondary, fontSize = TextSize.Label, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(start = 5.dp, top = 1.dp))
                        Canvas(Modifier.fillMaxSize().padding(top = head)) {
                            if (day == null) { if (!d.isAfter(today)) drawCircle(quiet, 2.dp.toPx(), center); return@Canvas }
                            val r = Diary.size(day.minutes, long) * minOf(size.minDimension / 2 - 1.dp.toPx(), 16.5.dp.toPx())
                            if (parts.size == 1) drawCircle(parts[0].first, r, center)
                            else { var a = -90f; parts.forEach { (col, f) -> drawArc(col, a, 360f * f, true, center - Offset(r, r), Size(2 * r, 2 * r)); a += 360f * f } }
                            if (d == today) drawCircle(ink, r + 3.dp.toPx(), center, style = Stroke(1.4.dp.toPx()))
                        }
                    }
                }
            }
            val open = (0 until 7).firstNotNullOfOrNull { c -> m.days[w * 7 + c - m.lead + 1]?.takeIf { it.date.toString() == picked } }
            if (open != null) Column(Modifier.padding(top = 4.dp, bottom = 10.dp)) { Hairline(); open.sessions.forEach { row(it) } }
        }
    }
}
