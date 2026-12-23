package health.athletedata.app.ui

import health.athletedata.app.t
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.PlanData
import health.athletedata.app.Season
import health.athletedata.app.Workout
import org.json.JSONObject
import java.time.LocalDate

val ZoneColors = listOf(Color(0xFF3A3F47), Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, RecRed)

private fun statusPill(s: JSONObject, today: LocalDate): Pair<String, Color>? {
    val date = runCatching { LocalDate.parse(s.optString("date")) }.getOrNull()
    return when (s.optString("status")) {
        "completed" -> (if (s.optString("sport") == "Rest") t("Ruhetag ✓", "Rest day ✓") else t("Erledigt", "Done")) to RecGreen
        // Grau statt rot: ausgelassen ist eine Info, kein Vorwurf
        "skipped" -> t("Ausgelassen", "Skipped") to TextSecondary
        "moved" -> t("Verschoben", "Moved") to RecYellow
        else -> if (date != null && date.isBefore(today)) t("Offen geblieben", "Left open") to TextSecondary else null
    }
}

private fun dayLabel(d: LocalDate, today: LocalDate) = when (d) {
    today -> t("Heute", "Today")
    today.plusDays(1) -> t("Morgen", "Tomorrow")
    else -> prettyDate(d.toString())
}

@Composable
fun PlanScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.plan.collectAsState()
    val weather by vm.weather.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadWeather() }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Aufgezeichnete Einheit zu einer erledigten geplanten (ID, Plan-Titel, gleich teilen?)
    var openActivity by androidx.compose.runtime.remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    LoadContent(state, modifier, onRetry = { vm.loadPlan(force = true); vm.loadWeather(force = true) }) { data -> SlideNav(open to openActivity, open = open != null || openActivity != null) { (nav, act) ->
        val sel = nav?.let { id -> data.sessions.firstOrNull { it.optString("session_id") == id } }
        if (act != null) {
            androidx.compose.runtime.LaunchedEffect(act) { if (act.third) vm.autoShare.value = health.athletedata.app.OverlayStyle.CARD }
            ActivityScreen(vm, act.first, null, act.second) { openActivity = null }
            return@SlideNav
        }
        val push by vm.push.collectAsState()
        if (sel != null) {
            val swaps by vm.swapStatus.collectAsState()
            PlanSessionScreen(sel, data.onWatch, push[health.athletedata.app.WatchPush.key(sel)], vm::pushToWatch,
                SwapUi(swaps[health.athletedata.app.WatchPush.key(sel)], onSwap = vm::swapSession),
                onActivity = { id, share -> openActivity = Triple(id, sel.optString("title"), share) }) { open = null }
        }
        else PlanContent(data, weather = weather) { open = it.optString("session_id") }
    } }
}

@Composable
fun PlanContent(
    data: PlanData,
    today: LocalDate = LocalDate.now(),
    weather: health.athletedata.app.Weather.Commute? = null,
    onOpen: (JSONObject) -> Unit = {},
) {
    val start = Season.monday(today)
    val days = (0 until 21).map { start.plusDays(it.toLong()) }.filter { !it.isAfter(today.plusDays(13)) }
    val byDay = data.sessions.groupBy { it.optString("date") }
    val past = days.filter { it.isBefore(today) }
    val upcoming = days.filter { !it.isBefore(today) }
    // Vergangene Tage der Woche eingeklappt: der Plan beginnt bei heute
    var showPast by rememberSaveable { mutableStateOf(false) }
    val weatherDay = weather?.let { w -> runCatching { LocalDate.parse(w.date) }.getOrNull() }?.takeIf { it in upcoming } ?: today
    if (twoColumns()) {
        CardScroll(spacing = 12.dp) {
            Box(Modifier.fullSpan()) { WeekSummary(data, start, today) }
            if (past.isNotEmpty()) {
                Box(Modifier.fullSpan()) { PastDays(past.flatMap { byDay[it.toString()].orEmpty() }, showPast) { showPast = !showPast } }
                if (showPast) past.forEach { d -> PlanDay(d, start, today, byDay, data, onOpen) }
            }
            upcoming.forEach { d ->
                PlanDay(d, start, today, byDay, data, onOpen)
                if (weather != null && d == weatherDay) WeatherCard(weather, today)
            }
            Spacer(Modifier.fullSpan().height(12.dp))
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { WeekSummary(data, start, today) }
        if (past.isNotEmpty()) {
            item(key = "past") { PastDays(past.flatMap { byDay[it.toString()].orEmpty() }, showPast) { showPast = !showPast } }
            if (showPast) past.forEach { d -> item(key = d.toString()) { PlanDay(d, start, today, byDay, data, onOpen) } }
        }
        upcoming.forEach { d ->
            item(key = d.toString()) { PlanDay(d, start, today, byDay, data, onOpen) }
            if (weather != null && d == weatherDay) item(key = "weather") { WeatherCard(weather, today) }
        }
    }
}

/** Eine Zeile für die schon vergangenen Tage der Woche, aufklappbar. */
@Composable
private fun PastDays(sessions: List<JSONObject>, open: Boolean, onToggle: () -> Unit) {
    val training = sessions.filter { it.optString("sport") != "Rest" }
    val done = training.count { it.optString("status") == "completed" }
    val skipped = training.count { it.optString("status") == "skipped" }
    Row(Modifier.fillMaxWidth().card().clickable(onClick = onToggle)
        .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Caps(t("Bisher diese Woche", "Earlier this week"))
            Spacer(Modifier.height(4.dp))
            Text(t("$done von ${training.size} erledigt", "$done of ${training.size} done") +
                (if (skipped > 0) t(" · $skipped ausgelassen", " · $skipped skipped") else ""),
                color = TextPrimary, fontSize = TextSize.Body)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            training.take(10).forEach { s ->
                val c = sport(s.optString("sport")).color
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (s.optString("status") == "completed") c else Track))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(if (open) t("Ausblenden", "Hide") else t("Anzeigen", "Show"), color = TextSecondary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PlanDay(d: LocalDate, start: LocalDate, today: LocalDate, byDay: Map<String, List<JSONObject>>, data: PlanData, onOpen: (JSONObject) -> Unit) {
    val list = byDay[d.toString()].orEmpty()
    val past = d.isBefore(today)
    Column(Modifier.alpha(if (past) 0.6f else 1f)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = if (d.dayOfWeek.value == 1 && d != start) 14.dp else 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (d.dayOfWeek.value == 1 && d != start) {
                Caps(t("Nächste Woche", "Next week"), color = TextPrimary); Spacer(Modifier.width(8.dp))
            }
            Caps(dayLabel(d, today), color = if (d == today) RecGreen else TextSecondary)
            if (!past) {
                fun mins(x: LocalDate) = byDay[x.toString()].orEmpty().filter { it.optString("sport") != "Rest" }
                    .sumOf { it.optDouble("targetDurationMin").takeIf { v -> !v.isNaN() } ?: 0.0 }
                val next = byDay[d.plusDays(1).toString()].orEmpty()
                // Hart: mindestens 10 Minuten im Schwellen- oder VO2max-Bereich
                val hard = next.any { s -> health.athletedata.app.Workout.segments(s).filter { it.intensity >= 4 }.sumOf { it.seconds } >= 600 }
                val (lv, g, why) = health.athletedata.app.Nutrition.carbLevel(mins(d), mins(d.plusDays(1)), hard)
                Spacer(Modifier.weight(1f)); CarbPill(lv, g, why)
            }
        }
        DarkCard(padding = 4.dp) {
            if (list.isEmpty()) {
                Text(t("Kein Training geplant", "No training planned"), color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(14.dp))
            } else list.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                PlanRow(s, data.onWatch, today) { onOpen(s) }
            }
        }
    }
}

@Composable
private fun WeekSummary(data: PlanData, monday: LocalDate, today: LocalDate) {
    val week = data.sessions.filter {
        val d = runCatching { LocalDate.parse(it.optString("date")) }.getOrNull()
        d != null && !d.isBefore(monday) && d.isBefore(monday.plusDays(7)) && it.optString("sport") != "Rest"
    }
    val minutes = week.sumOf { it.optDouble("targetDurationMin").takeIf { v -> !v.isNaN() } ?: 0.0 }
    val done = week.count { it.optString("status") == "completed" }
    DarkCard {
        Caps(t("Diese Woche", "This week"))
        Spacer(Modifier.height(10.dp))
        MetricRow(
            { m -> Metric(t("Geplant", "Planned"), prettyDuration(minutes), m, size = 20) },
            { m -> Metric(t("Einheiten", "Sessions"), "$done / ${week.size}", m, size = 20, sub = t("erledigt", "done")) },
            { m -> Metric(t("Belastung", "Load"), week.sumOf { it.optDouble("targetLoad").takeIf { v -> !v.isNaN() } ?: 0.0 }.fmt(), m, size = 20, color = LoadBlue) },
        )
        Spacer(Modifier.height(14.dp))
        // Mini-Kalender: ein Punkt je Einheit, eingefärbt nach Sportart
        Row(Modifier.fillMaxWidth()) {
            (0 until 7).forEach { i ->
                val d = monday.plusDays(i.toLong())
                val ss = week.filter { it.optString("date") == d.toString() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(shortWeekday(d.toString()), color = if (d == today) RecGreen else TextSecondary, fontSize = TextSize.Label,
                        fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (ss.isEmpty()) Box(Modifier.size(8.dp).clip(CircleShape).background(Track))
                        ss.forEach { s ->
                            val c = sport(s.optString("sport")).color
                            val st = s.optString("status")
                            Box(Modifier.size(10.dp).clip(CircleShape).background(
                                when (st) { "completed" -> c; "skipped" -> c.copy(alpha = 0.25f); else -> c.copy(alpha = 0.6f) }))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanRow(s: JSONObject, onWatch: Set<String>, today: LocalDate, onClick: () -> Unit) {
    val st = sport(s.optString("sport"))
    val rest = s.optString("sport") == "Rest"
    val pill = statusPill(s, today)
    val watch = "${s.optString("date")}|${s.optString("title")}" in onWatch
    val segs = Workout.segments(s)
    Row(Modifier.fillMaxWidth().clickable(enabled = !rest, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.optString("title").ifBlank { st.name }, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                s.optDouble("targetDurationMin").takeIf { !it.isNaN() }?.let { prettyDuration(it) },
                s.optDouble("targetLoad").takeIf { !it.isNaN() }?.let { t("Last ${it.fmt()}", "Load ${it.fmt()}") },
            ).joinToString(" · ")
            // Status in der zweiten Zeile, damit der Name die ganze Breite bekommt
            Row(Modifier.padding(top = if (pill != null) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                if (pill != null) { Pill(pill.first, pill.second); if (sub.isNotEmpty() || (watch && !rest)) Spacer(Modifier.width(8.dp)) }
                if (sub.isNotEmpty()) Text(sub, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false)
                if (watch && !rest) {
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Filled.Watch, t("Auf der Uhr", "On watch"), tint = TextSecondary, modifier = Modifier.size(13.dp))
                }
            }
            if (segs.size > 1) {
                Spacer(Modifier.height(6.dp))
                WorkoutGraph(segs, Modifier.fillMaxWidth().height(16.dp))
            }
            SwimHint(s, today, Modifier.padding(top = 4.dp))
        }
        if (!rest) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

/** Intervall-Grafik: Breite = Dauer, Höhe und Farbe = Intensität. */
@Composable
fun WorkoutGraph(segs: List<Workout.Segment>, modifier: Modifier) {
    val total = segs.sumOf { it.seconds }.coerceAtLeast(1.0)
    Canvas(modifier) {
        var x = 0f
        val gap = if (segs.size > 30) 0.5f else 1.5f
        segs.forEach { s ->
            val w = (s.seconds / total * size.width).toFloat()
            val h = size.height * (0.22f + 0.78f * (s.intensity / 5f))
            drawRoundRect(ZoneColors[s.intensity.coerceIn(0, 5)], Offset(x, size.height - h), Size((w - gap).coerceAtLeast(1f), h),
                CornerRadius(2.dp.toPx()))
            x += w
        }
    }
}

@Composable
fun PlanSessionScreen(s: JSONObject, onWatch: Set<String>, pushStatus: String? = null, onPush: ((JSONObject) -> Unit)? = null, swap: SwapUi? = null,
                      onActivity: ((id: String, share: Boolean) -> Unit)? = null, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    // Erledigt und mit aufgezeichneter Einheit verknüpft → teilen und ansehen direkt von hier
    val linked = linkedActivity(s).takeIf { onActivity != null }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps("Plan", Modifier.weight(1f))
            if (linked != null) IconButton(onClick = { onActivity!!(linked, true) }) {
                Icon(Icons.Filled.Share, t("Teilen", "Share"), tint = TextPrimary)
            }
        }
        PlanSessionContent(s, onWatch, pushStatus = pushStatus, onPush = onPush, swap = swap,
            onActivity = linked?.let { id -> { onActivity!!(id, false) } })
    }
}

@Composable
fun PlanSessionContent(s: JSONObject, onWatch: Set<String>, today: LocalDate = LocalDate.now(),
                       pushStatus: String? = null, onPush: ((JSONObject) -> Unit)? = null, swap: SwapUi? = null,
                       onActivity: (() -> Unit)? = null) {
    var swapOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(swap?.status != null) }
    val st = sport(s.optString("sport"))
    val segs = Workout.segments(s)
    val steps = Workout.steps(s)
    val ex = Workout.exercises(s)
    val watch = "${s.optString("date")}|${s.optString("title")}" in onWatch
    CardScroll {
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(s.optString("title"), color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
                    val d = runCatching { LocalDate.parse(s.optString("date")) }.getOrNull()
                    Text(listOfNotNull(st.name, d?.let { dayLabel(it, today) }).joinToString(" · "), color = TextSecondary, fontSize = TextSize.Footnote)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                statusPill(s, today)?.let { Pill(it.first, it.second) }
                if (watch) Pill(t("Auf der Uhr", "On watch"), LoadBlue, icon = Sym.Watch)
                s.optString("execution").takeIf { it.isNotBlank() && it != "null" }?.let {
                    Pill(when (it) { "DONE" -> t("Wie geplant", "As planned"); "PARTIAL" -> t("Teilweise", "Partly"); "OVER" -> t("Mehr als geplant", "More than planned"); "HARDER" -> t("Härter", "Harder"); "EASIER" -> t("Lockerer", "Easier"); else -> it }, TextSecondary)
                }
            }
            Spacer(Modifier.height(12.dp))
            MetricRow(
                { m -> Metric(t("Dauer", "Duration"), s.optDouble("targetDurationMin").takeIf { !it.isNaN() }?.let { prettyDuration(it) } ?: "–", m, size = 20) },
                { m -> Metric(t("Belastung", "Load"), s.optDouble("targetLoad").takeIf { !it.isNaN() }?.fmt() ?: "–", m, size = 20, color = LoadBlue, info = Info.LOAD) },
            )
            SwimHint(s, today, Modifier.padding(top = 10.dp))
            if (onActivity != null) {
                Spacer(Modifier.height(12.dp))
                AppOutlinedButton(onClick = onActivity, shape = RoundedCornerShape(Corner.Tile), modifier = Modifier.fillMaxWidth()) {
                    Text(t("Aufgezeichnete Einheit ansehen & teilen", "View & share recorded session"))
                }
            }
            if (swap != null && !swapOpen && health.athletedata.app.WatchPush.args(s, today) != null && health.athletedata.app.SessionSwap.alternatives(s).isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.TextButton(onClick = { swapOpen = true }) { Text(t("⇄ Einheit tauschen", "⇄ Swap session")) }
            }
            if (!watch && onPush != null && health.athletedata.app.WatchPush.args(s, today) != null) {
                Spacer(Modifier.height(12.dp))
                when (pushStatus) {
                    "ok" -> Text(t("✓ Auf die Uhr geschickt – nach dem nächsten Sync dort zu finden", "✓ Sent to your watch – it appears after the next sync"), color = RecGreen, fontSize = TextSize.Footnote)
                    "sending" -> IconLine(Sym.Watch, t("Wird gesendet …", "Sending …"), TextSecondary)
                    else -> {
                        AppOutlinedButton(onClick = { onPush(s) }, shape = RoundedCornerShape(Corner.Tile),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LoadBlue)) {
                            Icon(Icons.Filled.Watch, null, tint = LoadBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(t("Auf die Uhr senden", "Send to watch"), color = LoadBlue)
                        }
                        pushStatus?.let { Text(it, color = RecRed, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
            }
        }
        if (swap != null && swapOpen) SwapCard(s, swap) { swapOpen = false }
        if (s.optString("status") != "completed") SessionFueling(s)

        if (segs.size > 1) {
            DarkCard {
                Caps(t("Ablauf", "Structure"))
                Spacer(Modifier.height(12.dp))
                WorkoutGraph(segs, Modifier.fillMaxWidth().height(90.dp))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(1 to t("locker", "easy"), 2 to t("Grundlage", "Endurance"), 3 to t("Tempo", "Tempo"), 4 to t("Schwelle", "Threshold"), 5 to t("hart", "hard")).forEach { (z, l) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(ZoneColors[z]))
                            Spacer(Modifier.width(3.dp))
                            Text(l, color = TextSecondary, fontSize = TextSize.Label)
                        }
                    }
                }
            }
        }

        if (steps.isNotEmpty()) {
            DarkCard {
                Caps(t("Schritte", "Steps"))
                steps.forEach { step ->
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = if (step.indent) 18.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (step.intensity >= 0) {
                            Box(Modifier.size(width = 4.dp, height = 18.dp).clip(RoundedCornerShape(Corner.Bar)).background(ZoneColors[step.intensity]))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(step.text, color = if (step.intensity < 0) TextPrimary else TextPrimary,
                            fontWeight = if (step.intensity < 0) FontWeight.Bold else FontWeight.Normal, fontSize = TextSize.Body)
                    }
                }
            }
        }

        if (ex.isNotEmpty()) {
            DarkCard {
                Caps(t("Übungen", "Exercises"))
                ex.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 10.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Text(e.name + if (e.warmup) t(" (inkl. Aufwärmsätze)", " (incl. warm-up sets)") else "", color = TextPrimary, fontSize = TextSize.Body,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    }
                    Text(e.sets, color = TextSecondary, fontSize = TextSize.Footnote)
                }
            }
        }

        s.optString("description").takeIf { it.isNotBlank() && it != "null" }?.let {
            DarkCard {
                Caps(t("Beschreibung", "Description"))
                Spacer(Modifier.height(8.dp))
                Text(it, color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WeatherCard(w: health.athletedata.app.Weather.Commute, today: LocalDate) {
    val d = runCatching { LocalDate.parse(w.date) }.getOrNull()
    DarkCard {
        Caps(t("Pendel-Wetter · ", "Commute weather · ") + (d?.let { dayLabel(it, today) } ?: w.date) + (w.location?.let { " · $it" } ?: ""), info = Info.WEATHER)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            w.windows.forEach { x ->
                Column(Modifier.weight(1f)) {
                    Text(x.label, color = TextSecondary, fontSize = TextSize.Caption)
                    Text("${x.tempMin.fmt()}…${x.tempMax.fmt()} °C", color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
                    Text(t("gefühlt ${x.feelsMin.fmt()} °C", "feels like ${x.feelsMin.fmt()} °C"), color = TextSecondary, fontSize = TextSize.Caption)
                    Spacer(Modifier.height(4.dp))
                    IconLine(Sym.Drop, "${x.rainProb} %" + (if (x.rainMm >= 0.1) " · ${x.rainMm.fmt(1)} mm" else ""),
                        color = if (x.rainProb >= 50) LoadBlue else TextPrimary, iconColor = LoadBlue)
                    IconLine(Sym.Wind, t("${x.windMax.fmt()} km/h · Böen ${x.gustMax.fmt()}", "${x.windMax.fmt()} km/h · gusts ${x.gustMax.fmt()}"), TextPrimary, iconColor = TextSecondary)
                }
            }
        }
        if (w.hints.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(w.hints.joinToString(" · "), color = RecYellow, fontSize = TextSize.Caption)
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Track, thickness = 0.5.dp)
        Spacer(Modifier.height(8.dp))
        IconLine(Sym.Clothes, t("Anziehen", "What to wear"), TextSecondary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold)
        val cl = w.clothing
        if (cl.map { it.second }.distinct().size == 1) Text(cl.first().second, color = TextPrimary, fontSize = TextSize.Footnote)
        else cl.forEach { (l, c) -> Text("$l: $c", color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 2.dp)) }
        w.lightHint?.let { Text(it.removePrefix("🔦 "), color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp)) }
    }
}

/** ID der aufgezeichneten Einheit, wenn die geplante als erledigt verknüpft ist (sonst null). */
internal fun linkedActivity(s: JSONObject): String? =
    s.optString("linkedActivityId").takeIf { s.optString("status") == "completed" && it.isNotBlank() && it != "null" }
