package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.NightCurve
import health.athletedata.app.t
import health.athletedata.app.SleepRegularity
import org.json.JSONObject

val StageDeep: Color get() = if (ThemeState.light) Color(0xFF3F35A8) else Color(0xFF5D53C9)
val StageLight: Color get() = if (ThemeState.light) Color(0xFF8A84DC) else Color(0xFF8F8BE0)
val StageRem: Color get() = if (ThemeState.light) Color(0xFF2E9BC4) else Color(0xFF7CC8E6)
val StageAwake: Color get() = if (ThemeState.light) Color(0xFF8B91A3) else Color(0xFFD8DBE6)
fun stageColor(stage: Int) = when (stage) { NightCurve.DEEP -> StageDeep; NightCurve.LIGHT -> StageLight; NightCurve.REM -> StageRem; else -> StageAwake }

private fun clockOf(sec: Long) = java.time.Instant.ofEpochSecond(sec).atZone(java.time.ZoneId.systemDefault()).toLocalTime().let { "%d:%02d".format(it.hour, it.minute) }

/** Die Nacht als hängende Striche: je länger, desto tiefer der Schlaf. Mit dem Finger ablesbar. [rec] = null: noch am Laden. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NightStrokes(rec: JSONObject?, height: Dp = 178.dp) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val n = (maxWidth / 3.5.dp).toInt().coerceIn(40, 220)
        val night = remember(rec, n) { NightCurve.parse(rec, n) }
        var sel by remember(rec) { mutableStateOf<Float?>(null) }
        val f = sel; val colors = listOf(StageAwake, StageRem, StageLight, StageDeep); val quiet = Track; val ink = TextPrimary
        val measurer = rememberTextMeasurer()
        val tip = TextStyle(color = OnText, fontSize = 15.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
        fun words(x: Float) = clockOf(night!!.time(x)) + t(" Uhr", "") + " · " + NightCurve.name(night.stage(x))
        val cd = if (night == null) t("Schlafverlauf wird geladen", "Loading sleep timeline") else
            t("Schlafverlauf von ${clockOf(night.start)} bis ${clockOf(night.end)}. ", "Sleep timeline from ${clockOf(night.start)} to ${clockOf(night.end)}. ") + (f?.let { words(it) } ?: t("Mit dem Finger darüberfahren zeigt Uhrzeit und Phase.", "Slide a finger across to read time and stage."))
        Column {
            Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = cd }.then(if (night == null) Modifier else Modifier.scrub(f != null) { sel = it })) {
                val top = 32.dp.toPx(); val dx = size.width / n; val room = size.height - top - 10.dp.toPx(); val w = dx * 0.52f
                drawLine(quiet, Offset(0f, top), Offset(size.width, top), 1.dp.toPx())
                for (i in 0 until n) {
                    val x = (i + 0.5f) * dx; val y0 = top + 5.dp.toPx()
                    if (night == null) { drawLine(quiet, Offset(x, y0), Offset(x, y0 + room * 0.5f), w, StrokeCap.Round); continue }
                    if (night.stages[i] < 0) continue
                    val c = colors[night.stages[i]].let { if (f != null && kotlin.math.abs((i + 0.5f) / n - f) > 0.5f / n) it.copy(alpha = 0.55f) else it }
                    val y = y0 + (room - 5.dp.toPx()) * night.depth[i]
                    drawLine(c, Offset(x, y0), Offset(x, y), w, StrokeCap.Round); drawCircle(c, w * 0.95f, Offset(x, y))
                }
                if (f != null && night != null) {
                    val x = f * size.width; val l = measurer.measure(words(f), tip, maxLines = 1, softWrap = false); val bw = l.size.width + 22.dp.toPx(); val bh = 27.dp.toPx()
                    val bx = (x - bw / 2).coerceIn(0f, (size.width - bw).coerceAtLeast(0f))
                    drawRoundRect(ink, Offset(bx, 0f), Size(bw, bh), CornerRadius(8.dp.toPx())); drawText(l, topLeft = Offset(bx + 11.dp.toPx(), (bh - l.size.height) / 2))
                }
            }
            if (night != null) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(clockOf(night.start), color = TextSecondary, fontSize = TextSize.Caption)
                Text(t("Tiefer = tieferer Schlaf", "Lower = deeper sleep"), color = TextSecondary, fontSize = TextSize.Caption)
                Text(clockOf(night.end), color = TextSecondary, fontSize = TextSize.Caption)
            }
        }
    }
}

/** Die vier Phasen in Stunden und Anteil. */
@Composable
fun StageValues(n: JSONObject) {
    val v = listOf(NightCurve.DEEP to "deep_min", NightCurve.LIGHT to "light_min", NightCurve.REM to "rem_min", NightCurve.AWAKE to "awake_min").map { (s, k) -> s to n.num(k) }
    val total = v.sumOf { it.second ?: 0.0 }
    if (total <= 0) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        v.forEach { (s, min) ->
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(stageColor(s))); Spacer(Modifier.width(6.dp))
                    Text(when (s) { NightCurve.DEEP -> t("Tief", "Deep"); NightCurve.LIGHT -> t("Leicht", "Light"); NightCurve.REM -> "REM"; else -> t("Wach", "Awake") },
                        color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false)
                }
                Text(min?.let { minutesToHm(it) } ?: "–", color = TextPrimary, fontSize = 24.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Text(min?.let { "${(it / total * 100).fmt()} %" } ?: "", color = TextSecondary, fontSize = TextSize.Caption)
            }
        }
    }
}

/** „Dein Rhythmus“: je Nacht ein Balken von der Bettzeit bis zum Aufstehen; das Band zeigt die übliche Bettzeit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepRhythm(r: SleepRegularity.Result) {
    val nights = r.nights
    var sel by remember(r) { mutableStateOf<Int?>(null) }
    val lo = Math.floorDiv(nights.minOf { it.bedMin } - 10, 120) * 120; val hi = Math.floorDiv(nights.maxOf { it.wakeMin } + 129, 120) * 120
    val measurer = rememberTextMeasurer(); val axis = TextStyle(color = TextSecondary, fontSize = TextSize.Label)
    val quiet = Track; val bar = StageDeep.copy(alpha = 0.62f); val hot = StageLight; val band = SleepPurple.copy(alpha = 0.16f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Dein Rhythmus", "Your rhythm"), color = TextPrimary, fontSize = 23.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                InfoIcon(Info.SLEEP_REGULARITY)
            }
            Text(t("Bettzeit schwankt um ±${r.bedDev} min", "Bedtime varies by ±${r.bedDev} min"), color = if (r.bedOk) TextSecondary else RecYellow, fontSize = TextSize.Caption, modifier = Modifier.align(Alignment.CenterVertically))
        }
        val words = sel?.let { nights.getOrNull(it) }?.let { n -> "${prettyDate(n.date.toString())}: ${SleepRegularity.clock(n.bedMin)}–${SleepRegularity.clock(n.wakeMin)} · " + t("${minutesToHm((n.wakeMin - n.bedMin).toDouble())} h im Bett", "${minutesToHm((n.wakeMin - n.bedMin).toDouble())} h in bed") }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Canvas(Modifier.width(26.dp).height(190.dp)) {
                for (m in lo..hi step 120) { val l = measurer.measure("${(m / 60 + 18) % 24}", axis); drawText(l, topLeft = Offset(0f, 8.dp.toPx() + (size.height - 16.dp.toPx()) * (m - lo) / (hi - lo) - l.size.height / 2)) }
            }
            Canvas(Modifier.weight(1f).height(190.dp).semantics { contentDescription = t("Bettzeiten der letzten ${nights.size} Nächte. ", "Bedtimes of the last ${nights.size} nights. ") + (words ?: "") }.chartTouch(nights.size, sel) { sel = it }) {
                val p = 8.dp.toPx(); fun y(m: Int) = p + (size.height - 2 * p) * (m - lo) / (hi - lo)
                for (m in lo..hi step 120) drawLine(quiet, Offset(0f, y(m)), Offset(size.width, y(m)), 1.dp.toPx())
                val d = r.bedDev.coerceIn(10, 60); drawRect(band, Offset(0f, y(r.bedMid - d)), Size(size.width, y(r.bedMid + d) - y(r.bedMid - d)))
                val cw = size.width / nights.size; val w = minOf(cw * 0.62f, 16.dp.toPx())
                nights.forEachIndexed { i, n ->
                    drawRoundRect(if (i == (sel ?: nights.lastIndex)) hot else bar, Offset((i + 0.5f) * cw - w / 2, y(n.bedMin)), Size(w, (y(n.wakeMin) - y(n.bedMin)).coerceAtLeast(w)), CornerRadius(w / 2))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 26.dp, top = 4.dp)) {
            nights.forEachIndexed { i, n -> Text(shortWeekday(n.date.toString()), color = if (i == (sel ?: nights.lastIndex)) TextPrimary else TextSecondary, fontSize = TextSize.Label, maxLines = 1, softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Clip, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        Text(words ?: SleepRegularity.hint(r) ?: t("Das Band zeigt deine übliche Bettzeit. Tippe auf eine Nacht.", "The band shows your usual bedtime. Tap a night."),
            color = if (words != null) TextPrimary else TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp))
    }
}
