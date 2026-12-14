package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Patterns
import health.athletedata.app.t
import kotlin.math.abs

/** Muster aus 12 Monaten: Vergleiche, Dosis-Wirkung, Wochentage, Schlaf und HRV. */
@Composable
fun PatternCards(p: Patterns.Result) {
    p.doses.forEach { DoseCard(it) }
    p.compares.forEach { CompareCard(it) }
    p.slope?.let { SlopeCard(it) }
    p.weekday?.let { WeekdayCard(it) }
    if (p.thin.isNotEmpty()) Text(
        t("Noch zu wenige Daten für: ${p.thin.joinToString()}.", "Not enough data yet for: ${p.thin.joinToString()}."),
        color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp),
    )
}

private fun tone(s: Patterns.Strength, better: Boolean) = when {
    s == Patterns.Strength.NONE -> TextSecondary
    better -> RecGreen
    else -> RecYellow
}

@Composable
private fun Head(title: String, sub: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextSecondary, fontSize = 12.sp)
        }
        Text(value, color = color, fontSize = 22.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Sentence(s: String) {
    Spacer(Modifier.height(10.dp))
    Text(s, color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
private fun CompareCard(c: Patterns.Compare) = DarkCard {
    val col = tone(c.strength, c.better)
    Head(c.title, t("${c.metric} · ${c.inN} Mal", "${c.metric} · ${c.inN} times"), Patterns.signed(c.diff) + " " + c.unit, col)
    Spacer(Modifier.height(8.dp))
    val mx = maxOf(c.inMean, c.outMean).coerceAtLeast(1.0)
    listOf(Triple(c.outMean, c.outLabel, TextSecondary.copy(alpha = 0.6f)), Triple(c.inMean, c.inLabel, col)).forEach { (v, l, bar) ->
        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Track)) {
                Box(Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(bar))
            }
            Spacer(Modifier.width(10.dp))
            Text("${Patterns.fmt(v)} ${c.unit} · $l", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(150.dp), maxLines = 1)
        }
    }
    Sentence(c.sentence)
}

/** Drei Stufen als Balken um die Null-Linie: links = HRV unter dem Normalwert, rechts darüber. */
@Composable
private fun DoseCard(d: Patterns.Dose) = DarkCard {
    val ok = d.bins.filter { it.usable }
    val worst = ok.minOf { it.delta!! }
    Head(d.title, t("${d.metric} vs. Normalwert", "${d.metric} vs normal"), Patterns.signed(worst) + " " + d.unit,
        if (worst < -2) RecYellow else TextSecondary)
    Spacer(Modifier.height(10.dp))
    val span = ok.maxOf { abs(it.delta!!) }.coerceAtLeast(3.0)
    d.bins.forEach { b ->
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(112.dp)) {
                Text(b.label.replaceFirstChar { it.uppercase() }, color = TextPrimary, fontSize = 13.sp)
                val range = if (b.from != null && b.to != null) "${b.from.toInt()}–${b.to.toInt()}" else ""
                Text(t("Last $range · ${b.n}×", "Load $range · ${b.n}×"), color = TextSecondary, fontSize = 10.sp, maxLines = 1)
            }
            Row(Modifier.weight(1f).height(14.dp), verticalAlignment = Alignment.CenterVertically) {
                // linke Hälfte: negativ
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
                    val v = b.delta
                    if (b.usable && v != null && v < 0) Box(Modifier.fillMaxWidth((abs(v) / span).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp)).background(if (v < -5) RecRed else RecYellow))
                }
                Box(Modifier.width(2.dp).height(20.dp).background(TextSecondary.copy(alpha = 0.5f)))
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    val v = b.delta
                    if (b.usable && v != null && v >= 0) Box(Modifier.fillMaxWidth((v / span).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight()
                        .clip(RoundedCornerShape(topEnd = 7.dp, bottomEnd = 7.dp)).background(RecGreen))
                }
            }
            Text(if (b.usable) Patterns.signed(b.delta!!) + " ms" else t("zu wenige", "too few"),
                color = if (b.usable) TextPrimary else TextSecondary, fontSize = 12.sp, fontFamily = NumberFont,
                textAlign = TextAlign.End, modifier = Modifier.width(60.dp))
        }
    }
    Sentence(d.sentence)
}

@Composable
private fun SlopeCard(s: Patterns.Slope) = DarkCard {
    Head(s.title, t("pro Stunde mehr Schlaf · ", "per extra hour of sleep · ") + s.label, Patterns.signed(s.slope) + " ms", tone(s.strength, s.slope > 0))
    Sentence(s.sentence)
}

@Composable
private fun WeekdayCard(w: Patterns.Weekday) = DarkCard {
    Text(w.title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Text(t("Ø Stunden, letzte 6 Monate", "avg hours, last 6 months"), color = TextSecondary, fontSize = 12.sp)
    Spacer(Modifier.height(12.dp))
    val vals = w.days.mapNotNull { it.value }
    val lo = (vals.minOrNull() ?: 0.0) - 0.6
    val hi = vals.maxOrNull() ?: 1.0
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        w.days.forEach { d ->
            val v = d.value
            val mark = d.label == w.lowest || d.label == w.highest
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(v?.let { Patterns.fmt(it) } ?: "–", color = if (mark) TextPrimary else TextSecondary, fontSize = 11.sp, fontFamily = NumberFont)
                Spacer(Modifier.height(4.dp))
                val f = if (v == null) 0.04f else ((v - lo) / (hi - lo)).toFloat().coerceIn(0.06f, 1f)
                Box(Modifier.fillMaxWidth().height((70 * f).dp).clip(RoundedCornerShape(6.dp))
                    .background(when { !mark -> SleepPurple.copy(alpha = 0.55f); d.label == w.lowest -> RecYellow; else -> SleepPurple }))
                Spacer(Modifier.height(6.dp))
                Text(d.label, color = if (mark) TextPrimary else TextSecondary, fontSize = 11.sp)
            }
        }
    }
    Sentence(w.sentence)
}
