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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

internal fun dayLabel(d: LocalDate, today: LocalDate) = when (d) {
    today -> t("Heute", "Today")
    today.plusDays(1) -> t("Morgen", "Tomorrow")
    else -> prettyDate(d.toString())
}

@Composable
fun PlanScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.plan.collectAsState()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val wantCheck by vm.weekCheckOpen.collectAsState()
    androidx.compose.runtime.LaunchedEffect(wantCheck) { if (wantCheck) { open = "check"; vm.weekCheckOpen.value = false } }
    // Aufgezeichnete Einheit zu einer erledigten geplanten (ID, Plan-Titel, gleich teilen?)
    var openActivity by androidx.compose.runtime.remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    LoadContent(state, modifier, onRetry = { vm.loadPlan(force = true) }) { data -> SlideNav(open to openActivity, open = open != null || openActivity != null) { (nav, act) ->
        val sel = nav?.let { id -> data.sessions.firstOrNull { it.optString("session_id") == id } }
        if (act != null) {
            androidx.compose.runtime.LaunchedEffect(act) { if (act.third) vm.autoShare.value = health.athletedata.app.OverlayStyle.CARD }
            ActivityScreen(vm, act.first, null, act.second) { openActivity = null }
            return@SlideNav
        }
        if (nav == "check") { WeekCheckScreen(vm) { open = null }; return@SlideNav }
        val push by vm.push.collectAsState()
        if (sel != null) {
            val swaps by vm.swapStatus.collectAsState()
            PlanSessionScreen(sel, data.onWatch, push[health.athletedata.app.WatchPush.key(sel)], vm::pushToWatch,
                SwapUi(swaps[health.athletedata.app.WatchPush.key(sel)], onSwap = vm::swapSession),
                onActivity = { id, share -> openActivity = Triple(id, sel.optString("title"), share) }, calendar = calendarUi(vm, sel)) { open = null }
        }
        else PlanContent(data, onCheck = { open = "check" }) { open = it.optString("session_id") }
    } }
}

@Composable
fun PlanContent(
    data: PlanData,
    today: LocalDate = LocalDate.now(),
    onCheck: (() -> Unit)? = null,
    onOpen: (JSONObject) -> Unit = {},
) {
    val start = Season.monday(today)
    val days = (0 until 21).map { start.plusDays(it.toLong()) }.filter { !it.isAfter(today.plusDays(13)) }
    val byDay = data.sessions.groupBy { it.optString("date") }
    val past = days.filter { it.isBefore(today) }
    val upcoming = days.filter { !it.isBefore(today) }
    val longest = days.flatMap { byDay[it.toString()].orEmpty() }.maxOfOrNull { it.optDouble("targetDurationMin").takeIf { v -> !v.isNaN() } ?: 0.0 } ?: 60.0
    // Vergangene Tage der Woche eingeklappt: der Plan beginnt bei heute
    var showPast by rememberSaveable { mutableStateOf(false) }
    if (twoColumns()) {
        CardScroll(spacing = 12.dp) {
            Box(Modifier.fullSpan()) { WeekSheet(data, start, today) }
            onCheck?.let { Box(Modifier.fullSpan()) { CheckRow(today, it) } }
            LocalVm.current?.let { v -> CardColumn(Modifier.fullSpan(), spacing = 12.dp, columns = 1) { TrainingPlanSlot(v) } }
            if (past.isNotEmpty()) {
                Box(Modifier.fullSpan()) { PastDays(past.flatMap { byDay[it.toString()].orEmpty() }, showPast) { showPast = !showPast } }
                if (showPast) past.forEach { d -> PlanDay(d, start, today, byDay, data, longest, onOpen) }
            }
            upcoming.forEach { d ->
                PlanDay(d, start, today, byDay, data, longest, onOpen)
            }
            Spacer(Modifier.fullSpan().height(12.dp))
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        item { WeekSheet(data, start, today) }
        onCheck?.let { item(key = "check") { CheckRow(today, it) } }
        item(key = "extra") { LocalVm.current?.let { v -> CardColumn(Modifier.padding(vertical = 10.dp), spacing = 10.dp, columns = 1) { TrainingPlanSlot(v) } } }
        if (past.isNotEmpty()) {
            item(key = "past") { PastDays(past.flatMap { byDay[it.toString()].orEmpty() }, showPast) { showPast = !showPast } }
            if (showPast) past.forEach { d -> item(key = d.toString()) { PlanDay(d, start, today, byDay, data, longest, onOpen) } }
        }
        upcoming.forEach { d ->
            item(key = d.toString()) { PlanDay(d, start, today, byDay, data, longest, onOpen) }
        }
    }
}

/** Eingang zum Wochen-Check. */
@Composable
private fun CheckRow(today: LocalDate, onClick: () -> Unit) = Column {
    val next = health.athletedata.app.WeekCheck.range(today).first.isAfter(today)
    Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(t("Wochen-Check", "Week check"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(if (next) t("Passt die nächste Woche zu deinen Terminen?", "Does next week fit your appointments?") else t("Passt der Rest der Woche zu deinen Terminen?", "Does the rest of the week fit your appointments?"), color = TextSecondary, fontSize = TextSize.Caption) }
        Chevron()
    }
    Hairline()
}

/** Kalender-Karte für eine offene geplante Einheit ab heute; sonst null. */
@Composable
internal fun calendarUi(vm: AppViewModel, s: JSONObject): CalendarUi? {
    val today = LocalDate.now(); val d = runCatching { LocalDate.parse(s.optString("date").take(10)) }.getOrNull() ?: return null
    if (d.isBefore(today) || s.optString("status") != "planned" || s.optString("sport") == "Rest") return null
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadWeekCalendar() }
    val cal by vm.weekCalendar.collectAsState(); val pool by vm.pool.collectAsState(); val entries by health.athletedata.app.CalendarPlan.entries.collectAsState(); val status by vm.calendarStatus.collectAsState()
    if (cal.json == null && entries.isEmpty()) return null
    val key = health.athletedata.app.CalendarPlan.key(s)
    val start = androidx.compose.runtime.remember(s, cal, pool, entries) { val now = java.time.LocalTime.now(); health.athletedata.app.DayRing.open(JSONObject().put("sessions", org.json.JSONArray().put(s)), cal.json, pool, d, if (d == today) now.hour * 60 + now.minute else 0).firstOrNull()?.start }
    return CalendarUi(entries.firstOrNull { it.key == key }, start, status[key], { vm.addToCalendar(s, it) }, { vm.removeFromCalendar(s) }, health.athletedata.app.CalendarPlan.mirrored(cal.json, s))
}

/** Eine Zeile für die schon vergangenen Tage der Woche, aufklappbar. */
@Composable
private fun PastDays(sessions: List<JSONObject>, open: Boolean, onToggle: () -> Unit) {
    val training = sessions.filter { it.optString("sport") != "Rest" }
    val done = training.count { it.optString("status") == "completed" }
    val skipped = training.count { it.optString("status") == "skipped" }
    val moved = training.count { it.optString("status") == "moved" }
    val left = training.size - done - skipped - moved
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 4.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Bisher", "So far"), color = TextPrimary, fontSize = TextSize.Body, maxLines = 1, softWrap = false)
            Text(t("$done von ${training.size} erledigt", "$done of ${training.size} done") + (if (skipped > 0) t(" · $skipped ausgelassen", " · $skipped skipped") else "") +
                (if (moved > 0) t(" · $moved verschoben", " · $moved moved") else "") + (if (left > 0) t(" · $left offen", " · $left open") else ""),
                color = TextSecondary, fontSize = TextSize.Caption, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            Text(if (open) t("Ausblenden", "Hide") else t("Anzeigen", "Show"), color = TextPrimary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
        Hairline()
    }
}

private fun minutesOf(l: List<JSONObject>) = l.filter { it.optString("sport") != "Rest" }.sumOf { it.optDouble("targetDurationMin").takeIf { v -> !v.isNaN() } ?: 0.0 }

/** Ein Tag im Wochenblatt: links das Datum groß, rechts jede Einheit mit ihrem Profil. */
@Composable
private fun PlanDay(d: LocalDate, start: LocalDate, today: LocalDate, byDay: Map<String, List<JSONObject>>, data: PlanData, longest: Double, onOpen: (JSONObject) -> Unit) {
    val list = byDay[d.toString()].orEmpty()
    val past = d.isBefore(today)
    Column {
        if (d.dayOfWeek.value == 1 && d != start) {
            val wk = (0 until 7).flatMap { byDay[d.plusDays(it.toLong()).toString()].orEmpty() }
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 26.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                val next = d == start.plusDays(7)
                Text(if (next) t("Nächste Woche", "Next week") else t("Übernächste Woche", "In two weeks"), color = TextPrimary, fontSize = 24.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                // Die übernächste Woche ist nur teilweise zu sehen, ihre Summe wäre zu klein
                if (next) Text(prettyDuration(minutesOf(wk)), color = TextSecondary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
            }
            Hairline()
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 14.dp).alpha(if (past) 0.6f else 1f)) {
            Column(Modifier.width(52.dp)) {
                Text(if (d == today) t("Heute", "Today") else shortWeekday(d.toString()), color = if (d == today) sport("ride").color else TextSecondary,
                    fontSize = TextSize.Caption, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                Text("${d.dayOfMonth}", color = TextPrimary, fontSize = 30.sp, lineHeight = 32.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val training = list.filter { it.optString("sport") != "Rest" }
                if (training.isEmpty()) Text(if (list.isEmpty()) t("Kein Training geplant", "No training planned") else t("Ruhetag", "Rest day"),
                    color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(top = 14.dp))
                training.forEach { s -> PlanRow(s, data.onWatch, today, longest) { onOpen(s) } }
                if (!past) {
                    val next = byDay[d.plusDays(1).toString()].orEmpty()
                    // Hart: mindestens 10 Minuten im Schwellen- oder VO2max-Bereich
                    val hard = next.any { s -> Workout.segments(s).filter { it.intensity >= 4 }.sumOf { it.seconds } >= 600 }
                    val (lv, g, why) = health.athletedata.app.Nutrition.carbLevel(minutesOf(list), minutesOf(next), hard)
                    CarbPill(lv, g, why, plain = true, next = shortWeekday(d.plusDays(1).toString()))
                }
            }
        }
        Hairline()
    }
}

@Composable
internal fun Hairline(modifier: Modifier = Modifier) = HorizontalDivider(modifier, color = Track, thickness = 1.dp)

/** „21.–27. Dezember“ bzw. über den Monatswechsel „30. Nov – 6. Dez“. */
private fun weekRange(m: LocalDate): String {
    val e = m.plusDays(6)
    fun mon(d: LocalDate) = health.athletedata.app.AllSessions.monthLabel(java.time.YearMonth.from(d), false)
    fun short(d: LocalDate) = prettyDate(d.toString()).substringAfter(", ")
    return if (m.month != e.month) "${short(m)} – ${short(e)}"
    else if (health.athletedata.app.I18n.en) "${m.dayOfMonth}–${e.dayOfMonth} ${mon(m)}" else "${m.dayOfMonth}.–${e.dayOfMonth}. ${mon(m)}"
}

/** Kopf des Wochenblatts: ein Balken je Tag (gefüllt = erledigt), darunter die Summen. */
@Composable
private fun WeekSheet(data: PlanData, monday: LocalDate, today: LocalDate) {
    val week = data.sessions.filter {
        val d = runCatching { LocalDate.parse(it.optString("date")) }.getOrNull()
        d != null && !d.isBefore(monday) && d.isBefore(monday.plusDays(7)) && it.optString("sport") != "Rest"
    }
    val doneList = week.filter { it.optString("status") == "completed" }
    val days = (0 until 7).map { i -> val d = monday.plusDays(i.toLong()); d to week.filter { it.optString("date") == d.toString() } }
    val max = days.maxOf { minutesOf(it.second) }.coerceAtLeast(1.0)
    Column(Modifier.padding(horizontal = 4.dp).padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Diese Woche", "This week"), Modifier.weight(1f))
            Text(weekRange(monday), color = TextSecondary, fontSize = TextSize.Caption)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEach { (d, ss) ->
                val min = minutesOf(ss)
                val words = if (ss.isEmpty()) t("kein Training", "no training") else "${prettyDuration(min)}, ${ss.count { it.optString("status") == "completed" }}/${ss.size} ${t("erledigt", "done")}"
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${prettyDate(d.toString())}: $words" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.width(24.dp).height(62.dp)) {
                        if (ss.isEmpty()) { drawCircle(Track, 2.5.dp.toPx(), Offset(size.width / 2, size.height - 3.dp.toPx())); return@Canvas }
                        val full = (size.height * (min / max)).toFloat().coerceAtLeast(10.dp.toPx())
                        val shape = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, size.height - full, size.width, size.height, CornerRadius(5.dp.toPx()))) }
                        clipPath(shape) {
                            var y = size.height; val gap = 1.5.dp.toPx()
                            // Erledigtes unten, damit der Balken sich im Lauf des Tages füllt
                            ss.sortedBy { if (it.optString("status") == "completed") 0 else 1 }.forEach { s ->
                                val share = if (min > 0) (s.optDouble("targetDurationMin").takeIf { !it.isNaN() } ?: 0.0) / min else 1.0 / ss.size
                                val h = (full * share).toFloat()
                                val c = sport(s.optString("sport")).color
                                drawRect(when (s.optString("status")) { "completed" -> c; "skipped" -> Track; else -> c.copy(alpha = 0.32f) }, Offset(0f, y - h), Size(size.width, (h - gap).coerceAtLeast(1f)))
                                y -= h
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(shortWeekday(d.toString()), color = if (d == today) TextPrimary else TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false,
                        fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        MetricRow(
            { m -> Metric(t("Geplant", "Planned"), prettyDuration(minutesOf(week)), m, size = 21) },
            { m -> Metric(t("Erledigt", "Done"), if (doneList.isEmpty()) "–" else prettyDuration(minutesOf(doneList)), m, size = 21,
                sub = t("${doneList.size} von ${week.size} Einheiten", "${doneList.size} of ${week.size} sessions")) },
            { m -> Metric(t("Belastung", "Load"), week.sumOf { it.optDouble("targetLoad").takeIf { v -> !v.isNaN() } ?: 0.0 }.fmt(), m, size = 21, sub = t("geplant", "planned")) },
        )
        Spacer(Modifier.height(16.dp))
    }
    Hairline()
}

@Composable
private fun PlanRow(s: JSONObject, onWatch: Set<String>, today: LocalDate, longest: Double, onClick: () -> Unit) {
    val st = sport(s.optString("sport"))
    val status = s.optString("status")
    val done = status == "completed"
    val pill = statusPill(s, today).takeIf { !done }
    val watch = "${s.optString("date")}|${s.optString("title")}" in onWatch
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).alpha(if (done || status == "skipped") 0.62f else 1f)) {
        Row(verticalAlignment = Alignment.Top) {
            // Zahl und Einheit bleiben beim Umbruch zusammen („1.500 m“)
            Text(s.optString("title").ifBlank { st.name }.replace(Regex("(\\d) (?=(m|km|h|min|s|W|×|x)\\b)"), "$1\u00A0"), color = TextPrimary, fontSize = 19.sp, lineHeight = 22.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (watch) { Icon(Icons.Filled.Watch, t("Auf der Uhr", "On watch"), tint = TextSecondary, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(5.dp)) }
                val dur = s.optDouble("targetDurationMin").takeIf { !it.isNaN() }?.let { prettyDuration(it) }
                Text(listOfNotNull("✓".takeIf { done }, dur).joinToString(" "), color = TextSecondary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, softWrap = false, modifier = if (done) Modifier.semantics { contentDescription = t("Erledigt", "Done") + " " + dur.orEmpty() } else Modifier)
            }
        }
        Spacer(Modifier.height(7.dp))
        WorkoutStrokes(s, longest)
        if (pill != null) Text(pill.first, color = pill.second, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp))
        SwimHint(s, today, Modifier.padding(top = 5.dp))
    }
}

/**
 * Kleines Bild einer geplanten Einheit aus Strichen: Breite = Dauer (gemessen an der längsten Einheit [longest]),
 * Höhe und Helligkeit = Intensität, bei Kraft ein Strich je Satz. Ohne bekannten Aufbau gleich hohe Striche.
 */
@Composable
fun WorkoutStrokes(s: JSONObject, longest: Double, modifier: Modifier = Modifier) {
    val key = s.optString("sport").lowercase()
    val ramp = health.athletedata.app.Ramps.of(key, ThemeState.light)
    val base = sport(key).color
    val segs = Workout.segments(s); val total = segs.sumOf { it.seconds }
    val sets = Workout.setCounts(s)
    val minutes = s.optDouble("targetDurationMin").takeIf { !it.isNaN() } ?: 30.0
    val byParts = segs.size > 1 && total > 0
    val bySets = !byParts && sets.isNotEmpty()
    // Das Bild ist so hoch wie sein höchster Strich: Lockeres bleibt niedrig, ohne Leerraum darüber
    fun tall(level: Double) = 0.16f + 0.84f * (level / 5).toFloat()
    val top = if (byParts) tall(segs.maxOf { it.level }) else 1f
    Canvas(modifier.fillMaxWidth().height(if (byParts) (30 * top).dp else if (bySets) 22.dp else 14.dp)) {
        val pitch = 5.dp.toPx(); val w = 3.dp.toPx(); val r = CornerRadius(w / 2)
        fun stroke(x: Float, f: Float, c: Color) { val h = size.height * f; drawRoundRect(c, Offset(x, size.height - h), Size(w, h), r) }
        if (bySets) {
            var x = 0f
            sets.forEachIndexed { i, n -> repeat(n) { if (x < size.width - w) stroke(x, if (i % 2 == 0) 0.8f else 1f, base); x += pitch }; x += pitch * 1.4f }
            return@Canvas
        }
        val n = (size.width * (minutes / longest.coerceAtLeast(1.0)).coerceIn(0.22, 1.0) / pitch).toInt().coerceAtLeast(6)
        if (!byParts) { repeat(n) { stroke(it * pitch, 1f, base.copy(alpha = 0.75f)) }; return@Canvas }
        val ends = segs.runningFold(0.0) { a, g -> a + g.seconds }
        repeat(n) { i ->
            val a = total * i / n; val b = total * (i + 1) / n
            val mid = segs[segs.indices.firstOrNull { ends[it + 1] > (a + b) / 2 } ?: segs.lastIndex]
            // Liegt ein härterer Abschnitt ganz im Strich, zählt er, damit kurze Intervalle nicht verschwinden
            val inside = segs.indices.filter { ends[it] >= a && ends[it + 1] <= b }.map { segs[it] }.maxByOrNull { it.level }
            val g = if (inside != null && inside.level > mid.level) inside else mid
            stroke(i * pitch, tall(g.level) / top, Color(health.athletedata.app.Ramps.tone(ramp, 0.12f + 0.88f * (g.level / 5).toFloat())))
        }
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
            val h = size.height * (0.22f + 0.78f * (s.level / 5).toFloat())
            drawRoundRect(ZoneColors[s.intensity.coerceIn(0, 5)], Offset(x, size.height - h), Size((w - gap).coerceAtLeast(1f), h),
                CornerRadius(2.dp.toPx()))
            x += w
        }
    }
}

@Composable
fun PlanSessionScreen(s: JSONObject, onWatch: Set<String>, pushStatus: String? = null, onPush: ((JSONObject) -> Unit)? = null, swap: SwapUi? = null,
                      onActivity: ((id: String, share: Boolean) -> Unit)? = null, calendar: CalendarUi? = null, onBack: () -> Unit) {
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
        PlanSessionContent(s, onWatch, pushStatus = pushStatus, onPush = onPush, swap = swap, calendar = calendar,
            onActivity = linked?.let { id -> { onActivity!!(id, false) } })
    }
}

@Composable
fun PlanSessionContent(s: JSONObject, onWatch: Set<String>, today: LocalDate = LocalDate.now(),
                       pushStatus: String? = null, onPush: ((JSONObject) -> Unit)? = null, swap: SwapUi? = null,
                       onActivity: (() -> Unit)? = null, calendar: CalendarUi? = null) {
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
        calendar?.let { CalendarCard(it, health.athletedata.app.CalendarPlan.minutes(s)) }
        if (swap != null && swapOpen) SwapCard(s, swap) { swapOpen = false }
        LocalVm.current?.let { TrainingSessionSlot(it, s); RideSessionSlot(it, s) }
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

/** ID der aufgezeichneten Einheit, wenn die geplante als erledigt verknüpft ist (sonst null). */
internal fun linkedActivity(s: JSONObject): String? =
    s.optString("linkedActivityId").takeIf { s.optString("status") == "completed" && it.isNotBlank() && it != "null" }
