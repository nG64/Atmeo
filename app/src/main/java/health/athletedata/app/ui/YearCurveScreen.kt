package health.athletedata.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.*

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

/** [complete] = bis zu diesem Tag ist alles geladen. */
@Composable internal fun YearCurveContent(sessions: List<Progress.Session>, today: java.time.LocalDate, oldest: java.time.LocalDate?, done: Boolean,
    loading: Boolean, error: String?, goals: List<OwnGoals.Goal>, onRetry: () -> Unit = {}) {
    var pick by rememberSaveable { mutableStateOf(0) }
    val what = YearCurve.What.entries[pick]
    RaceChips(YearCurve.What.entries.map { it.title }, pick, { pick = it })
    val days = remember(sessions, what) { YearCurve.daily(sessions, what) }
    // Ein früheres Jahr zählt erst, wenn es ganz geladen ist und darin etwas steht
    val years = (0..2).filter { back ->
        back == 0 || (done || oldest != null && oldest <= java.time.LocalDate.of(today.year - back, 1, 1)) && days.keys.any { it.year == today.year - back }
    }
    val total = remember(days, today) { YearCurve.sumTo(days, today) }
    val digits = if (what == YearCurve.What.SWIM) 1 else 0
    fun f(v: Double) = String.format(I18n.locale, "%,.${digits}f", v)
    val unit = what.unit
    val color = when (what) { YearCurve.What.ALL -> Accent; else -> sport(what.name.lowercase()).color }
    if (sessions.isEmpty()) {
        DarkCard {
            RaceNote(when { error != null -> error; loading -> t("Einheiten werden geladen …", "Loading sessions …"); else -> t("Noch keine Einheiten gefunden.", "No sessions found yet.") })
            if (error != null) AppOutlinedButton(onRetry, Modifier.fillMaxWidth()) { Text(t("Nochmal versuchen", "Try again")) }
        }
        return
    }
    var sel by remember(what) { mutableStateOf<Int?>(null) }
    val curves = remember(days, today, years) { years.associateWith { b -> YearCurve.curve(days, if (b == 0) today else java.time.LocalDate.of(today.year - b, 12, 31)) } }
    val projection = remember(days, today) { YearCurve.projection(days, today) }
    DarkCard {
        val day = sel?.let { java.time.LocalDate.of(today.year, 1, 1).plusDays(it.toLong().coerceAtMost(today.lengthOfYear() - 1L)) }
        fun at(back: Int, d: java.time.LocalDate) = YearCurve.sumTo(days, YearCurve.sameDay(d, back))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(f(if (day == null) total else at(0, minOf(day, today))), color = TextPrimary, fontSize = 42.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text(if (day == null) t("$unit in diesem Jahr", "$unit this year") else t("$unit bis ${dayMonth(minOf(day, today).toString())}", "$unit by ${dayMonth(minOf(day, today).toString())}"),
                color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        }
        if (day != null) Text(years.drop(1).joinToString(" · ") { "${today.year - it}: ${f(at(it, day))} $unit" }.ifBlank { t("Keine Vorjahre zum Vergleich.", "No earlier years to compare.") }, color = TextSecondary, fontSize = TextSize.Footnote)
        else if (1 in years) {
            val diff = total - at(1, today)
            Text(t("${if (diff >= 0) "+" else "−"}${f(kotlin.math.abs(diff))} $unit gegenüber dem Vorjahr zu diesem Tag", "${if (diff >= 0) "+" else "−"}${f(kotlin.math.abs(diff))} $unit vs. this day last year"),
                color = if (diff >= 0) RecGreen else TextSecondary, fontSize = TextSize.Footnote)
        }
        Spacer(Modifier.height(16.dp))
        val max = maxOf(curves.values.maxOf { it.lastOrNull() ?: 0.0 }, projection, 1.0) * 1.05
        val grid = Track; val grey = TextSecondary
        Canvas(Modifier.fillMaxWidth().height(220.dp).chartTouch(366, sel) { sel = it }
            .semantics { contentDescription = t("Aufsummierte $unit je Tag, Jahr gegen Jahr. Antippen zeigt einen Tag.", "Cumulative $unit per day, year by year. Tap to see a day.") }) {
            fun pt(i: Int, v: Double) = Offset(i / 365f * size.width, (size.height * (1 - v / max)).toFloat())
            for (i in 0..4) drawLine(grid, Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1.dp.toPx())
            years.reversed().forEach { b ->
                val c = curves.getValue(b)
                val p = Path(); c.forEachIndexed { i, v -> val o = pt(i, v); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
                drawPath(p, when (b) { 0 -> color; 1 -> grey; else -> grey.copy(alpha = 0.35f) }, style = Stroke((if (b == 0) 3.5f else 2f).dp.toPx(), cap = StrokeCap.Round))
            }
            val end = pt(today.dayOfYear - 1, total)
            if (today.dayOfYear < today.lengthOfYear() && total > 0) drawLine(color, end, pt(today.lengthOfYear() - 1, projection), 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())))
            drawCircle(color, 5.dp.toPx(), end)
            sel?.let { val x = it / 365f * size.width; drawLine(grey, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            "JFMAMJJASOND".forEach { Text(it.toString(), color = TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(10.dp))
        RaceLegend(years.map { (today.year - it).toString() to when (it) { 0 -> color; 1 -> TextSecondary; else -> TextSecondary.copy(alpha = 0.35f) } })
        val missing = !done && (oldest == null || oldest > YearCurve.from(today))
        if (missing) {
            Spacer(Modifier.height(8.dp))
            RaceNote(if (error != null) t("Ältere Jahre ließen sich nicht laden.", "Could not load earlier years.") else t("Ältere Jahre werden noch geladen …", "Still loading earlier years …"))
            if (error != null) AppOutlinedButton(onRetry, Modifier.fillMaxWidth()) { Text(t("Nochmal versuchen", "Try again")) }
        }
    }
    val goal = goals.firstOrNull { it.year && it.what == what.goal }
    DarkCard {
        MetricRow({ m -> Metric(t("Hochrechnung", "Projection"), "${f(projection)} $unit", m, size = 20) },
            { m -> if (goal != null) Metric(t("Dein Ziel", "Your goal"), "${f(goal.target)} $unit", m, size = 20) else Spacer(m) })
        Spacer(Modifier.height(8.dp))
        val recent = YearCurve.recentPerWeek(days, today)
        if (goal != null) {
            ProgressBar((total / goal.target).toFloat().coerceIn(0f, 1f), color, Modifier.fillMaxWidth(), height = 8.dp)
            Spacer(Modifier.height(10.dp))
            val need = YearCurve.needPerWeek(total, goal.target, today)
            RaceNote(when {
                total >= goal.target -> t("Jahresziel geschafft.", "Yearly goal reached.")
                need == null -> t("Heute ist der letzte Tag des Jahres.", "Today is the last day of the year.")
                else -> t("Dafür brauchst du ${f(need)}\u00a0$unit pro Woche. Zuletzt waren es ${f(recent)}\u00a0$unit.", "You need ${f(need)} $unit a week. Lately it was ${f(recent)} $unit.")
            })
        } else RaceNote(t("Hochgerechnet aus den letzten 4 Wochen (${f(recent)} $unit pro Woche).", "Projected from the last 4 weeks (${f(recent)} $unit a week)."))
    }
}
