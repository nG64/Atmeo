package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.RaceReport
import health.athletedata.app.Share
import health.athletedata.app.t
import kotlin.math.abs

private val legColor get() = mapOf("swim" to Color(0xFF3FC1E8), "ride" to RecGreen, "run" to Color(0xFFFF8A3D))

/** Rennbericht: Splits, Vergleich mit der Schätzung und Teilen-Karte. */
@Composable
fun RaceReportCard(r: RaceReport.Report, advice: String? = null, title: String? = null) {
    val ctx = LocalContext.current
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(title ?: t("Rennbericht", "Race report"), Modifier.weight(1f), info = Info.RACE_REPORT)
            IconButton(onClick = { runCatching { Share.share(ctx, Share.page(ctx, RaceReport.page(r), null)) } }) {
                Icon(Icons.Filled.Share, t("Teilen", "Share"), tint = TextPrimary)
            }
        }
        Text(r.race.name, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(RaceReport.hm(r.totalSec), color = TextPrimary, fontSize = 46.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text(" h", color = TextSecondary, fontSize = TextSize.Headline, modifier = Modifier.padding(bottom = 8.dp))
        }
        r.goalHours?.let { g ->
            Text(t("Ziel ${RaceReport.goal(g)}", "Goal ${RaceReport.goal(g)}") + if (r.inGoal == true) " ✓" else "",
                color = if (r.inGoal == true) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(Corner.Bar)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            r.legs.forEach { l -> Box(Modifier.weight(l.sec.toFloat()).height(10.dp).background(legColor[l.key] ?: TextSecondary)) }
        }
        r.legs.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(legColor[l.key] ?: TextSecondary))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.label + (l.km?.let { " " + health.athletedata.app.Distances.fmt(it) + " km" } ?: ""), color = TextPrimary, fontSize = TextSize.Body)
                    Text(listOfNotNull(RaceReport.pace(l), l.estimate?.let { e ->
                        val inside = l.sec in e.low..e.high
                        t("geschätzt ${RaceReport.hm(e.low)}–${RaceReport.hm(e.high)}", "estimated ${RaceReport.hm(e.low)}–${RaceReport.hm(e.high)}") + if (inside) " ✓" else ""
                    }).joinToString(" · "), color = TextSecondary, fontSize = TextSize.Label)
                }
                Text(RaceReport.hm(l.sec), color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
        }
        r.transitionsSec?.let {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(t("Wechsel", "Transitions"), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                Text(RaceReport.hm(it), color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
        }
        advice?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
        }
    }
}

/** Erholung in den Tagen nach einem Rennen. */
@Composable
fun RecoveryCard(rc: RaceReport.Recovery) {
    DarkCard {
        Caps(t("Erholung nach dem Rennen", "Recovery after the race"), info = Info.RACE_RECOVERY)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(t("Tag ${rc.day}", "Day ${rc.day}"), color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text(t("  von etwa ${rc.expectedDays}", "  of about ${rc.expectedDays}"), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(bottom = 8.dp))
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
            Box(Modifier.fillMaxWidth((rc.day.toFloat() / rc.expectedDays).coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(RecGreen))
        }
        Spacer(Modifier.height(8.dp))
        @Composable fun line(label: String, v: String, good: Boolean?) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text(label, color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            Text(v, color = when (good) { true -> RecGreen; false -> RecYellow; null -> TextPrimary }, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        }
        rc.hrvDiff?.let { line(t("HRV gegenüber Normalwert", "HRV vs. your normal"), (if (it >= 0) "+" else "−") + abs(it).fmt() + " ms", it >= -3) }
        rc.rhrDiff?.let { line(t("Ruhepuls", "Resting HR"), (if (it >= 0) "+" else "−") + abs(it).fmt(), it <= 2) }
        rc.sleepMin?.let { line(t("Schlaf", "Sleep"), "${(it / 60).toInt()}:${"%02d".format((it % 60).toInt())} h", it >= 450) }
        if (rc.hrv.size >= 3) {
            val vals = rc.hrv.map { it.second } + listOfNotNull(rc.hrvBaseline)
            val lo = vals.min() - 3; val hi = vals.max() + 3
            Canvas(Modifier.fillMaxWidth().height(70.dp).padding(top = 6.dp)) {
                fun y(v: Double) = (size.height * (1 - (v - lo) / (hi - lo))).toFloat()
                rc.hrvBaseline?.let { b -> drawLine(TextSecondary, Offset(0f, y(b)), Offset(size.width, y(b)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))) }
                val pts = rc.hrv.mapIndexed { i, (_, v) -> Offset(size.width * i / (rc.hrv.size - 1), y(v)) }
                for (k in 1 until pts.size) drawLine(RecGreen, pts[k - 1], pts[k], 2.5.dp.toPx(), StrokeCap.Round)
                drawCircle(RecGreen, 4.dp.toPx(), pts.last())
            }
            Text(t("HRV der letzten Tage · gestrichelt: dein Normalwert", "HRV of the last days · dashed: your normal"), color = TextSecondary, fontSize = TextSize.Label)
        }
        Spacer(Modifier.height(6.dp))
        Text(if (rc.recovered) t("Wieder bereit: HRV und Ruhepuls sind seit zwei Tagen im Normalbereich – härteres Training passt wieder.",
                "Ready again: HRV and resting HR have been normal for two days – harder training fits again.")
            else t("Locker bewegen, noch keine Intensität. Sobald HRV und Ruhepuls zwei Tage im Normalbereich liegen, meldet sich atmeo hier.",
                "Move easily, no intensity yet. Once HRV and resting HR are normal for two days, atmeo will tell you here."),
            color = if (rc.recovered) RecGreen else TextPrimary, fontSize = TextSize.Footnote)
    }
}
