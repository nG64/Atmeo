package health.athletedata.app.ui

import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import health.athletedata.app.objects

import health.athletedata.app.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONObject

private val DeepC get() = StageDeep
private val LightC get() = StageLight
private val RemC get() = StageRem
private val AwakeC get() = StageAwake

private fun scoreColor(s: Double?) = when {
    s == null -> TextSecondary
    s >= 80 -> RecGreen
    s >= 60 -> RecYellow
    else -> RecRed
}

@Composable
fun SleepScreen(vm: AppViewModel, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val state by vm.sleep.collectAsState()
    val days by vm.sleepDays.collectAsState()
    val daily by vm.daily.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadDaily() }
    // Persönlicher Schlafbedarf (Garmin) aus den Tageswerten, neuester Eintrag
    val need = (daily as? health.athletedata.app.Load.Ok)?.value?.optJSONArray("rows")?.let { a ->
        a.objects().sortedByDescending { it.optString("date") }
            .firstNotNullOfOrNull { it.num("sleepNeedMin") }
    }
    val tip = bedtimeTip(vm)
    Column(modifier.fillMaxSize()) {
        BedtimeCard(tip)
        ChipRow(listOf(7 to t("7 Nächte", "7 nights"), 14 to t("14 Nächte", "14 nights"), 30 to t("30 Nächte", "30 nights")), days, { vm.loadSleep(it) })
        LoadContent(state, Modifier, onRetry = { vm.loadSleep(force = true) }) { data -> SlideNav(open) { nav ->
            val night = nav?.let { d -> nightsOf(data).firstOrNull { it.str("date") == d } }
            if (night != null) NightScreen(vm, night) { open = null }
            else {
                androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadSleepRegularity() }
                // Den genauen Verlauf gibt es nur von Garmin; ohne ihn zeigt die Seite die Phasen als Balken
                val last = nightsOf(data).firstOrNull(); val lastDate = last.str("date")?.takeIf { last.str("source") == "garmin" }
                androidx.compose.runtime.LaunchedEffect(lastDate) { lastDate?.let { vm.loadLastNight(it, final = last?.optBoolean("still_syncing") != true) } }
                val timelines by vm.lastNights.collectAsState()
                SleepContent(data, need, vm.sleepRegularity.collectAsState().value, timeline = lastDate?.let { timelines[it] ?: health.athletedata.app.Load.Loading }) { open = it }
            }
        } }
    }
}

/** Schlafenszeit für heute Abend aus Plan, Kalender, Schwimmzeiten und Schlafbedarf. */
@Composable
internal fun bedtimeTip(vm: AppViewModel): health.athletedata.app.Bedtime.Tip {
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadDaily() }
    val daily by vm.daily.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadPlan(); vm.ensureCalendar() }
    val planState by vm.plan.collectAsState()
    val cal by vm.calendar.collectAsState()
    val pool by vm.pool.collectAsState()
    val wake by vm.wake.collectAsState()
    return androidx.compose.runtime.remember(planState, cal, pool, wake, daily) {
        val plan = (planState as? health.athletedata.app.Load.Ok)?.value?.let { JSONObject().put("sessions", org.json.JSONArray(it.sessions)) }
        val (n, d) = health.athletedata.app.Bedtime.needAndDebt((daily as? health.athletedata.app.Load.Ok)?.value)
        health.athletedata.app.Bedtime.tip(java.time.LocalDate.now().plusDays(1), plan, cal, pool, n, d, wake)
    }
}

/** Schlafenszeit für heute Abend – kompakt über der Liste. */
@Composable
fun BedtimeCard(tip: health.athletedata.app.Bedtime.Tip, /** In einer Liste mit eigenem Rand. */ inList: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = if (inList) 0.dp else 16.dp, vertical = if (inList) 0.dp else 6.dp).clip(RoundedCornerShape(Corner.Card))
        .background(SleepPurple.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Sym.Night, SleepPurple)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Heute ins Bett bis ${health.athletedata.app.Pool.fmt(tip.bed)}", "Bed tonight by ${health.athletedata.app.Pool.fmt(tip.bed)}"),
                color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(tip.text.substringBefore(" – "), tip.debtNote).joinToString(" · "), color = TextSecondary, fontSize = TextSize.Caption)
        }
        InfoIcon(Info.BEDTIME, color = SleepPurple)
    }
}

@Composable
fun SleepContent(data: JSONObject, sleepNeedMin: Double? = null, regularity: health.athletedata.app.SleepRegularity.Result? = null,
    timeline: health.athletedata.app.Load<JSONObject>? = null, onOpen: (String) -> Unit = {}) {
            val nights = data.optJSONArray("nights")
            val list = nights.objects()
            CardScroll {
                if (list.isEmpty()) EmptyCard(androidx.compose.material.icons.Icons.Filled.Bedtime, t("Keine Nächte im Zeitraum", "No nights in this period"), t("Trag deine Uhr nachts und synchronisiere sie – oder wähle oben einen längeren Zeitraum.", "Wear your watch at night and sync it – or pick a longer period above."))
                else {
                    Box(Modifier.fullSpan()) { LastNight(list.first(), timeline) { list.first().str("date")?.let(onOpen) } }
                    regularity?.let { r -> Box(Modifier.fullSpan().padding(top = 14.dp, bottom = 8.dp)) { SleepRhythm(r) } }
                    SleepChart(list.reversed())
                    SleepDebtCard(list.reversed(), sleepNeedMin)
                    Averages(list)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Caps(t("Alle Nächte", "All nights"), Modifier.padding(start = 4.dp, top = 8.dp))
                        DarkCard(padding = 6.dp) {
                            // Die letzten drei stehen da, der Rest klappt auf
                            var all by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                            val short = if (list.size > 4) 3 else list.size
                            (if (all) list else list.take(short)).forEachIndexed { i, n ->
                                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                                NightRow(n) { n.str("date")?.let(onOpen) }
                            }
                            if (short < list.size) {
                                HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                                InlineFold(if (all) t("Weniger anzeigen", "Show less") else t("${list.size - short} weitere Nächte", "${list.size - short} more nights"), all, Modifier.padding(horizontal = 12.dp)) { all = !all }
                            }
                        }
                    }
                }
                Spacer(Modifier.fullSpan().height(12.dp))
            }
}

/** Die letzte Nacht als Bild: Dauer groß, der Verlauf in hängenden Strichen, darunter die Phasen. */
@Composable
private fun LastNight(n: JSONObject, timeline: health.athletedata.app.Load<JSONObject>?, onClick: () -> Unit) {
    val rec = (timeline as? health.athletedata.app.Load.Ok)?.value
    val curve = remember(rec) { health.athletedata.app.NightCurve.parse(rec) != null }
    val stages = listOf("deep_min" to DeepC, "light_min" to LightC, "rem_min" to RemC, "awake_min" to AwakeC).map { (k, c) -> (n.num(k) ?: 0.0).toFloat() to c }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Bar)).clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Letzte Nacht · ${prettyDate(n.str("date"))}", "Last night · ${prettyDate(n.str("date"))}"), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            Text("Details", color = SleepPurple, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = SleepPurple, modifier = Modifier.size(18.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                Text(minutesToHm(n.num("asleep_min")), color = TextPrimary, fontSize = 68.sp, lineHeight = 68.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Text(" h", color = TextSecondary, fontSize = 28.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 7.dp))
            }
            n.num("score")?.let { s ->
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(s.fmt(), color = TextPrimary, fontSize = 34.sp, lineHeight = 36.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                        Text(" %", color = TextSecondary, fontSize = 18.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Schlafwert", "Sleep score"), color = TextSecondary, fontSize = TextSize.Caption); InfoIcon(Info.SLEEP_SCORE)
                    }
                }
            }
        }
        if (curve || timeline is health.athletedata.app.Load.Loading) { Spacer(Modifier.height(6.dp)); NightStrokes(rec) }
        else {
            Text(t("Im Bett ${n.str("bedtime") ?: "?"} – ${n.str("wake_time") ?: "?"}", "In bed ${n.str("bedtime") ?: "?"} – ${n.str("wake_time") ?: "?"}"), color = TextSecondary, fontSize = TextSize.Footnote)
            if (stages.any { it.first > 0 }) { Spacer(Modifier.height(16.dp)); StackedBar(stages, height = 22.dp) }
        }
        Spacer(Modifier.height(14.dp))
        StageValues(n)
        Hairline(Modifier.padding(vertical = 14.dp))
        MetricRow(
            { m -> Metric("HRV", n.num("hrv_ms")?.let { "${it.fmt()} ms" } ?: "–", m) },
            { m -> Metric(t("Ruhepuls", "Resting HR"), n.num("resting_hr").fmt(), m) },
            { m -> Metric("SpO₂", n.num("spo2_avg")?.let { "${it.fmt()} %" } ?: "–", m) },
        )
        if (n.optBoolean("still_syncing")) { Spacer(Modifier.height(8.dp)); Pill(t("wird noch synchronisiert", "still syncing"), RecYellow) }
    }
}

@Composable
private fun SleepChart(nights: List<JSONObject>) {
    val maxMin = nights.maxOf { (it.num("asleep_min") ?: 0.0) + (it.num("awake_min") ?: 0.0) }.coerceAtLeast(60.0)
    var sel by remember(nights) { mutableStateOf<Int?>(null) }
    DarkCard {
        Caps(t("Schlafdauer", "Sleep duration"), area = Area.RECOVERY)
        Spacer(Modifier.height(6.dp))
        // Angetippte Nacht im Klartext, sonst ein Hinweis
        val picked = sel?.let { nights.getOrNull(it) }
        Text(
            if (picked == null) t("Tippe auf eine Nacht für Details", "Tap a night for details")
            else listOfNotNull(
                prettyDate(picked.str("date")),
                picked.num("asleep_min")?.let { minutesToHm(it) + t(" h geschlafen", " h asleep") },
                picked.num("deep_min")?.let { t("Tief ", "Deep ") + minutesToHm(it) },
                picked.num("rem_min")?.let { "REM " + minutesToHm(it) },
            ).joinToString(" · "),
            color = if (picked == null) TextSecondary else TextPrimary, fontSize = TextSize.Caption,
            fontWeight = if (picked == null) FontWeight.Normal else FontWeight.SemiBold, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(150.dp).chartTouch(nights.size, sel) { sel = it },
            horizontalArrangement = Arrangement.spacedBy(if (nights.size > 14) 2.dp else 6.dp), verticalAlignment = Alignment.Bottom) {
            nights.forEachIndexed { i, n ->
                val parts = listOf(
                    (n.num("awake_min") ?: 0.0) to AwakeC,
                    (n.num("rem_min") ?: 0.0) to RemC,
                    (n.num("light_min") ?: 0.0) to LightC,
                    (n.num("deep_min") ?: 0.0) to DeepC,
                )
                val sum = parts.sumOf { it.first }
                val total = if (sum > 0) sum else (n.num("asleep_min") ?: 0.0)
                Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = if (sel == null || sel == i) 1f else 0.35f }, verticalArrangement = Arrangement.Bottom) {
                    Column(Modifier.fillMaxWidth().fillMaxHeight((total / maxMin).toFloat().coerceIn(0.01f, 1f)).clip(RoundedCornerShape(Corner.Bar))) {
                        if (sum > 0) parts.filter { it.first > 0 }.forEach { (m, c) -> Box(Modifier.fillMaxWidth().weight(m.toFloat()).background(c)) }
                        else Box(Modifier.fillMaxSize().background(LightC))
                    }
                }
            }
        }
        if (nights.size <= 14) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                nights.forEach { Text(shortWeekday(it.str("date")), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
}

private val LightGreen = Color(0xFFB4F0C8)
private val DeepGreen = Color(0xFF12B866)
private val Orange = Color(0xFFFF8A3D)
/** Ab so vielen Minuten zu wenig Schlaf wird eine Nacht rot. */
private const val CRITICAL_MIN = -90.0

/** Farbe für eine Nacht: über 0 hell- bis dunkelgrün, unter 0 gelb bis orange, kritisch rot. */
internal fun balanceColor(v: Double): Color = when {
    v >= 0 -> androidx.compose.ui.graphics.lerp(LightGreen, DeepGreen, (v / 60).toFloat().coerceIn(0f, 1f))
    v > CRITICAL_MIN -> androidx.compose.ui.graphics.lerp(RecYellow, Orange, (v / CRITICAL_MIN).toFloat().coerceIn(0f, 1f))
    else -> RecRed
}

private fun signedHm(v: Double): String = (if (v >= 0) "+" else "−") + minutesToHm(Math.abs(v))

/** Schlafschuld (Garmin) und Schlafbilanz pro Nacht: geschlafen minus Schlafbedarf, mit 0 in der Mitte. */
@Composable
private fun SleepDebtCard(nights: List<JSONObject>, needMin: Double?) {
    val debts = nights.filter { it.num("sleep_debt_min") != null }
    val need = needMin ?: 480.0
    val pts = nights.filter { it.num("asleep_min") != null }
    if (pts.size < 2) return
    DarkCard {
        Caps(t("Schlafschuld", "Sleep debt"), info = Info.SLEEP_DEBT, area = Area.RECOVERY)
        if (debts.isNotEmpty()) {
            val now = debts.last().num("sleep_debt_min")!!
            val diff = debts.getOrNull(debts.size - 2)?.num("sleep_debt_min")?.let { now - it }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(minutesToHm(now) + " h", color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                if (diff != null && Math.abs(diff) >= 5) {
                    Text(
                        if (diff < 0) t("▼ ${minutesToHm(-diff)} h abgebaut", "▼ ${minutesToHm(-diff)} h paid back") else t("▲ ${minutesToHm(diff)} h dazu", "▲ ${minutesToHm(diff)} h added"),
                        color = if (diff < 0) RecGreen else RecYellow, fontSize = TextSize.Footnote, modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }
            Text(
                when {
                    now < 60 -> t("Kaum Nachholbedarf – gut ausgeschlafen.", "Hardly any catching up needed – well rested.")
                    now < 180 -> t("Etwas Nachholbedarf – eine frühere Nacht hilft.", "Some catching up needed – an earlier night helps.")
                    else -> t("Deutlicher Nachholbedarf – plane ein, zwei längere Nächte ein.", "Clear sleep deficit – plan one or two longer nights.")
                },
                color = TextSecondary, fontSize = TextSize.Footnote,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(t("Bilanz pro Nacht", "Balance per night"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
        Text(t("Geschlafen im Vergleich zu deinem Bedarf von ${minutesToHm(need)} h", "Slept compared with your need of ${minutesToHm(need)} h") + if (needMin == null) t(" (Richtwert)", " (guide value)") else "",
            color = TextSecondary, fontSize = TextSize.Caption)
        Spacer(Modifier.height(10.dp))
        BalanceChart(
            pts.map { it.num("asleep_min")!! - need },
            pts.map { if (pts.size <= 14) shortWeekday(it.str("date")) else dayMonth(it.str("date")).substringBefore('.', "").let { d -> if (d.isEmpty()) "" else "$d." } },
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LegendDot(DeepGreen, t("mehr als nötig", "more than needed"))
            LegendDot(RecYellow, t("zu wenig", "too little"))
            LegendDot(RecRed, t("über 1:30 h zu wenig", "over 1:30 h short"))
        }
    }
}

@Composable
private fun LegendDot(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(5.dp))
        Text(label, color = TextSecondary, fontSize = TextSize.Label)
    }
}

/** Liniendiagramm mit der Null in der Mitte; Linie und Fläche färben sich je nach Wert. */
@Composable
private fun BalanceChart(values: List<Double>, labels: List<String>, height: androidx.compose.ui.unit.Dp = 170.dp) {
    val maxAbs = (values.maxOf { Math.abs(it) }.coerceAtLeast(90.0)) * 1.15
    val n = values.size
    val showValues = n <= 14
    // Farbverlauf entlang der Höhe: oben grün, an der Null hellgrün/gelb, unten rot
    fun frac(v: Double) = (0.5 - v / (2 * maxAbs)).toFloat().coerceIn(0f, 1f)
    val stops = listOf(
        0f to DeepGreen, frac(60.0) to DeepGreen, frac(0.01) to LightGreen, frac(-0.01) to RecYellow,
        frac(CRITICAL_MIN + 1) to Orange, frac(CRITICAL_MIN - 1) to RecRed, 1f to RecRed,
    ).sortedBy { it.first }.toTypedArray()
    var sel by remember(values) { mutableStateOf<Int?>(null) }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val tipStyle = androidx.compose.ui.text.TextStyle(color = OnText, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val tipBg = TextPrimary
    Column(Modifier.fillMaxWidth()) {
        if (showValues) Row(Modifier.fillMaxWidth()) {
            values.forEach {
                Text(signedHm(it), color = balanceColor(it), fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(height).chartTouch(n, sel) { sel = it }) {
            val w = size.width; val h = size.height
            val step = w / n
            fun x(i: Int) = step * i + step / 2
            fun y(v: Double) = h * frac(v)
            val brush = androidx.compose.ui.graphics.Brush.verticalGradient(colorStops = stops, startY = 0f, endY = h)
            // Hilfslinien bei ±1 h und die Null
            listOf(60.0, -60.0).forEach { g ->
                drawLine(Track, androidx.compose.ui.geometry.Offset(0f, y(g)), androidx.compose.ui.geometry.Offset(w, y(g)),
                    strokeWidth = 1f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            }
            drawLine(TextSecondary.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(0f, y(0.0)), androidx.compose.ui.geometry.Offset(w, y(0.0)), strokeWidth = 2f)
            // Fläche zwischen Linie und Null
            val area = androidx.compose.ui.graphics.Path().apply {
                moveTo(x(0), y(0.0))
                values.forEachIndexed { i, v -> lineTo(x(i), y(v)) }
                lineTo(x(n - 1), y(0.0)); close()
            }
            drawPath(area, brush, alpha = 0.22f)
            val line = androidx.compose.ui.graphics.Path().apply {
                values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) }
            }
            drawPath(line, brush, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            values.forEachIndexed { i, v ->
                drawCircle(balanceColor(v), radius = if (n > 14) 5f else 9f, center = androidx.compose.ui.geometry.Offset(x(i), y(v)))
            }
            sel?.let { i -> values.getOrNull(i)?.let { v ->
                drawLine(TextSecondary.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(x(i), 0f), androidx.compose.ui.geometry.Offset(x(i), h), strokeWidth = 1.dp.toPx())
                drawCircle(Bg, radius = 9.dp.toPx(), center = androidx.compose.ui.geometry.Offset(x(i), y(v)))
                drawCircle(balanceColor(v), radius = 6.dp.toPx(), center = androidx.compose.ui.geometry.Offset(x(i), y(v)))
                chartTip(measurer.measure(listOfNotNull(labels.getOrNull(i)?.takeIf { it.isNotBlank() }, signedHm(v)).joinToString(" · "), tipStyle), x(i), y(v), tipBg)
            } }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Text(if (n <= 14 || i % 5 == 0 || i == n - 1) l else "", color = TextSecondary, fontSize = TextSize.Label,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun Averages(list: List<JSONObject>) {
    fun avg(k: String) = list.mapNotNull { it.num(k) }.takeIf { it.isNotEmpty() }?.average()
    DarkCard {
        Caps(t("Durchschnitt · ${list.size} Nächte", "Average · ${list.size} nights"), area = Area.RECOVERY)
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric(t("Schlaf", "Sleep"), minutesToHm(avg("asleep_min")) + " h", m) },
            { m -> Metric("Score", avg("score").fmt(), m, color = scoreColor(avg("score"))) },
            { m -> Metric("HRV", avg("hrv_ms").fmt(), m) },
        )
    }
}

@Composable
private fun NightRow(n: JSONObject, onClick: () -> Unit) {
    val score = n.num("score")
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(prettyDate(n.str("date")), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text("${n.str("bedtime") ?: "?"} – ${n.str("wake_time") ?: "?"}", color = TextSecondary, fontSize = TextSize.Caption)
        }
        Text(minutesToHm(n.num("asleep_min")) + " h", color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.padding(end = 12.dp))
        Box(Modifier.size(42.dp).clip(CircleShape).background(scoreColor(score).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Text(score.fmt(), color = scoreColor(score), fontWeight = FontWeight.Bold, fontSize = TextSize.Body)
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

fun nightsOf(data: JSONObject): List<JSONObject> {
    val arr = data.optJSONArray("nights") ?: return emptyList()
    return arr.objects()
}
