package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.DayRing
import health.athletedata.app.NightCurve
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Alles für den Tagesring auf „Heute“. */
class DayRingData(val sleep: DayRing.Arc?, val done: List<DayRing.Arc>, val open: List<DayRing.Open>, val now: Int, val night: NightCurve.Night? = null, val date: LocalDate = LocalDate.now())

/** Kleiner Knopf in der Ecke: wechselt zwischen Kugeln und Tagesring. */
@Composable
internal fun RingSwitch(ring: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Box(modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (ring) t("Kugeln zeigen", "Show orbs") else t("Tagesring zeigen", "Show day ring")) { onChange(!ring) }, contentAlignment = Alignment.Center) {
        Icon(if (ring) Icons.Filled.BubbleChart else Icons.Filled.DataUsage, if (ring) t("Zu den Kugeln wechseln", "Switch to orbs") else t("Zum Tagesring wechseln", "Switch to day ring"), tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

/** Der Tag als Ring: ein Strich je zehn Minuten. Schlaf, erledigtes und geplantes Training in ihren Farben, in der Mitte die Bereitschaft. */
@Composable
fun DayRingCard(r: JSONObject?, p: JSONObject?, sleep: JSONObject?, d: DayRingData, trainedToday: Boolean, provisional: Boolean, onSwitch: ((Boolean) -> Unit)?, onMetric: (KeyMetric) -> Unit) {
    val ctx = r?.optJSONObject("context"); val score = r.num("readiness_score"); val verdict = r.str("verdict"); val tsb = p.num("tsb")
    var info by remember { mutableStateOf<Info?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Box(Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, 372.dp)
                Ring(d, Modifier.size(side))
                Column(Modifier.width(side * 0.46f).clip(RoundedCornerShape(Corner.Card)).clickable(onClickLabel = t("Erklärung", "Explanation")) { info = Info.READINESS }.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t("Bereitschaft", "Readiness"), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false)
                    Text(score.fmt(), color = TextPrimary, fontSize = (side.value * 0.225f).sp, lineHeight = (side.value * 0.225f).sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    val word = when (verdict) { "go_hard" -> t("Bestens erholt", "Fully recovered"); "steady" -> t("Gut erholt", "Well recovered"); "easy" -> t("Eher locker", "Take it easy"); "rest" -> t("Erholung zuerst", "Recovery first"); else -> null }
                    word?.let { Text(it, color = verdictColor(verdict), fontSize = 19.sp, lineHeight = 21.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2) }
                }
            }
            if (provisional) Pill(t("VORLÄUFIG", "PROVISIONAL"), RecYellow, Modifier.align(Alignment.TopStart))
            onSwitch?.let { RingSwitch(true, Modifier.align(Alignment.TopEnd), it) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable fun value(label: String, v: String, unit: String?, dot: Color?, weight: Float, go: () -> Unit) =
                Column(Modifier.weight(weight).clip(RoundedCornerShape(Corner.Bar)).clickable(onClick = go).padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        dot?.let { Box(Modifier.size(7.dp).clip(CircleShape).background(it)); Spacer(Modifier.width(6.dp)) }
                        Text(label, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(v, color = TextPrimary, fontSize = 25.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        if (unit != null && v != "–") Text(" $unit", color = TextSecondary, fontSize = 14.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            value(t("Schlaf", "Sleep"), sleep.num("asleep_min")?.let { minutesToHm(it) } ?: "–", "h", StageLight, 1.15f) { onMetric(KeyMetric.SLEEP) }
            value("Form", tsb?.let { (if (it > 0) "+" else "") + it.fmt() } ?: "–", null, null, 0.9f) { info = Info.FORM }
            value("HRV", ctx.num("hrv")?.fmt() ?: "–", "ms", null, 1f) { onMetric(KeyMetric.HRV) }
            value(t("Ruhepuls", "Resting HR"), ctx.num("resting_hr")?.fmt() ?: "–", null, null, 1f) { onMetric(KeyMetric.RHR) }
        }
        val rows = d.done.map { Triple(it.sport.orEmpty(), DayRing.clock(it.from) + t(" Uhr", ""), it.title.ifBlank { sport(it.sport.orEmpty()).name } + " · " + prettyDuration(it.minutes.toDouble())) to false } +
            d.open.map { Triple(it.sport, it.start?.let { s -> DayRing.clock(s) + t(" Uhr", "") } ?: t("offen", "open"), it.title.ifBlank { sport(it.sport).name } + " · " + prettyDuration(it.minutes.toDouble())) to true }
        if (rows.isNotEmpty()) {
            Hairline(Modifier.padding(top = 10.dp, bottom = 8.dp))
            rows.take(4).forEach { (x, open) ->
                val c = sport(x.first).color
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).then(if (open) Modifier.border(1.6.dp, c, CircleShape) else Modifier.background(c)))
                    Spacer(Modifier.width(9.dp))
                    Text(x.second, color = if (open) TextSecondary else TextPrimary, fontSize = 16.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(9.dp))
                    Text(x.third, color = TextPrimary, fontSize = TextSize.Footnote, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (open) Text(if (x.second == t("offen", "open")) t("kein Fenster frei", "no free slot") else t("Vorschlag", "Suggestion"), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        if (provisional) Text(t("Die Nacht ist noch nicht komplett übertragen. Die Werte können sich in der nächsten Stunde noch ändern.",
            "Last night hasn't fully synced yet. The values may still change within the next hour."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
    }
    when (info) {
        Info.READINESS -> InfoDialog(Info.READINESS, score?.let { t("Heute: ${it.fmt()} – ${verdictLabel(verdict)}", "Today: ${it.fmt()} – ${verdictLabel(verdict)}") }) { info = null }
        Info.FORM -> InfoDialog(Info.FORM, formExtra(tsb, ctx, trainedToday)) { info = null }
        else -> {}
    }
}

@Composable
private fun Ring(d: DayRingData, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val hour = TextStyle(color = TextSecondary, fontSize = 14.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
    val nowStyle = TextStyle(color = TextPrimary, fontSize = 14.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
    val quiet = Track; val past = if (ThemeState.light) Color(0xFFA9AFBC) else Color(0xFF565C69); val ink = TextPrimary; val zone = ZoneId.systemDefault()
    val night = StageLight; val deep = StageDeep
    val open = d.open.mapNotNull { o -> o.start?.let { DayRing.Arc(it, o.minutes, DayRing.Kind.PLANNED, o.sport, o.title) } }
    val colors = (d.done + open).associateWith { sport(it.sport.orEmpty()).color }
    val words = listOfNotNull(d.sleep?.let { t("Schlaf ${DayRing.clock(it.from)} bis ${DayRing.clock(it.to)}", "Sleep ${DayRing.clock(it.from)} to ${DayRing.clock(it.to)}") },
        d.done.takeIf { it.isNotEmpty() }?.joinToString { t("erledigt ${DayRing.clock(it.from)} ${it.title}", "done ${DayRing.clock(it.from)} ${it.title}") },
        open.takeIf { it.isNotEmpty() }?.joinToString { t("Vorschlag ${DayRing.clock(it.from)} ${it.title}", "suggestion ${DayRing.clock(it.from)} ${it.title}") }).joinToString(". ")
    val cd = t("Dein Tag als Ring. ", "Your day as a ring. ") + words
    Canvas(modifier.semantics { contentDescription = cd }) {
        val r1 = size.minDimension / 2 - 14.dp.toPx(); val r0 = r1 * 0.785f; val room = r1 - r0; val n = 144; val w = (2 * PI * r0 / n * 0.50).toFloat()
        fun dir(min: Float) = (min / DayRing.DAY * 2 * PI - PI / 2).let { Offset(cos(it).toFloat(), sin(it).toFloat()) }
        drawCircle(quiet, r0 - 7.dp.toPx(), center, style = Stroke(1.dp.toPx()))
        for (i in 0 until n) {
            val m = i * 10 + 5; val u = dir(m.toFloat())
            val done = d.done.firstOrNull { it.covers(m) || it.minutes < 10 && m / 10 == it.from / 10 }; val plan = open.firstOrNull { it.covers(m) }; val asleep = d.sleep?.covers(m) == true
            var c = if (m <= d.now) past else quiet; var len = if (m <= d.now) 0.24f else 0.17f
            when {
                done != null -> { c = colors[done] ?: c; len = 1f }
                plan != null -> { c = (colors[plan] ?: c).copy(alpha = 0.45f); len = 0.92f }
                asleep -> {
                    // Mit Garmins Verlauf zeigt die Länge die Schlaftiefe, sonst sind alle Striche gleich lang
                    val s = d.sleep!!; val day = if (m >= s.from && s.from > s.to) d.date.minusDays(1) else d.date
                    val z = d.night?.depthAt(day.atStartOfDay(zone).toEpochSecond() + m * 60L)
                    len = if (d.night == null) 0.74f else 0.30f + 0.70f * (z ?: 0.17f); c = androidx.compose.ui.graphics.lerp(night, deep, (((z ?: 0f) - 0.72f) / 0.28f).coerceIn(0f, 1f) * 0.55f)
                }
            }
            drawLine(c, center + u * r0, center + u * (r0 + room * len), w, StrokeCap.Round)
        }
        listOf(0, 6, 12, 18).forEach { h ->
            val l = measurer.measure("$h", hour); val at = center + dir(h * 60f) * (r0 - 21.dp.toPx())
            drawText(l, topLeft = at - Offset(l.size.width / 2f, l.size.height / 2f))
        }
        val u = dir(d.now.toFloat())
        drawLine(ink, center + u * (r0 - 7.dp.toPx()), center + u * (r0 + room * 0.62f), 2.6.dp.toPx(), StrokeCap.Round)
        // „jetzt“ außen neben dem Zeiger – nur, wenn dort nichts liegt
        val covered = d.done.any { it.covers(d.now) } || open.any { it.covers(d.now) } || d.sleep?.covers(d.now) == true
        if (!covered) {
            val l = measurer.measure(t("jetzt", "now"), nowStyle); val at = center + u * (r0 + room * 0.62f + 12.dp.toPx()) - Offset(l.size.width / 2f * (1 - u.x), l.size.height / 2f)
            drawText(l, topLeft = Offset(at.x.coerceIn(0f, size.width - l.size.width), at.y.coerceIn(0f, size.height - l.size.height)))
        }
    }
}
