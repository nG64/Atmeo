package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.FormCurve
import health.athletedata.app.I18n
import health.athletedata.app.t
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private fun signed(v: Double) = Math.round(v).let { if (it > 0) "+$it" else "$it".replace("-", "−") }

/** Fitness (oben) und Form (unten) bis zum Renntag: durchgezogen gemessen, gestrichelt vorausgerechnet. */
@Composable
fun FormCurveCard(plan: FormCurve.Curve, today: LocalDate, what: FormCurve.What = FormCurve.What.PLAN, other: FormCurve.Curve? = null, onWhat: ((FormCurve.What) -> Unit)? = null) = DarkCard {
    val c = other ?: plan
    val now = c.points.last { it.real }
    Caps(t("Form zum Renntag", "Form on race day"), info = Info.FORM_CURVE)
    Text(t("Am Renntag: ${c.verdict}", "On race day: ${c.verdict}"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, lineHeight = 24.sp, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Metric("Fitness", "${Math.round(c.race.fitness)}", Modifier.weight(1f), sub = t("heute ${Math.round(now.fitness)}", "today ${Math.round(now.fitness)}"), color = LoadBlue)
        Metric("Form", signed(c.race.form), Modifier.weight(1f), sub = t("heute ${signed(now.form)}", "today ${signed(now.form)}"), color = RecGreen)
        Metric(t("Noch", "To go"), "${ChronoUnit.DAYS.between(today, c.race.date)}", Modifier.weight(1f), sub = t("Tage", "days"))
    }
    if (onWhat != null) {
        Text(t("Was wäre, wenn?", "What if?"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 14.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FormCurve.What.entries.forEach { w ->
            androidx.compose.material3.FilterChip(selected = w == what, onClick = { onWhat(w) }, label = { Text(w.title) }, border = null, colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(containerColor = CardBg2, labelColor = TextSecondary, selectedContainerColor = TextPrimary, selectedLabelColor = Bg)) } }
        if (other != null) Text(FormCurve.compare(plan, other), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
    }
    Spacer(Modifier.height(14.dp))
    val label = t("Vorschau: Fitness ${Math.round(c.race.fitness)}, Form ${signed(c.race.form)} am Renntag", "Preview: fitness ${Math.round(c.race.fitness)}, form ${signed(c.race.form)} on race day")
    Canvas(Modifier.fillMaxWidth().height(230.dp).semantics { contentDescription = label }) {
        val left = 34.dp.toPx(); val right = size.width - 6.dp.toPx(); val a = c.points.first().date; val days = ChronoUnit.DAYS.between(a, c.race.date).toFloat()
        fun x(d: LocalDate) = left + ChronoUnit.DAYS.between(a, d) / days * (right - left)
        val text = android.graphics.Paint().apply { isAntiAlias = true; textSize = 11.sp.toPx(); color = TextSecondary.toArgb() }; val nc = drawContext.canvas.nativeCanvas
        val top0 = 18.dp.toPx(); val top1 = size.height * 0.53f; val low0 = size.height * 0.66f; val low1 = size.height - 20.dp.toPx()
        fun lane(y0: Float, y1: Float, min: Double, max: Double, color: Color, v: (FormCurve.Point) -> Double): (Double) -> Float {
            val y = { q: Double -> (y1 - (q - min) / (max - min) * (y1 - y0)).toFloat() }
            fun line(l: List<FormCurve.Point>, dash: Boolean) {
                if (l.size < 2) return
                val p = Path().apply { l.forEachIndexed { i, q -> if (i == 0) moveTo(x(q.date), y(v(q))) else lineTo(x(q.date), y(v(q))) } }
                drawPath(p, color, alpha = if (dash) 0.9f else 1f, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())) else null)) }
            val real = c.points.filter { it.real }; line(real, false); line(listOf(real.last()) + c.points.filter { !it.real }, true); return y
        }
        val fits = (c.points + plan.points).map { it.fitness }; val f0 = Math.floor((fits.min() - 6) / 10) * 10; val f1 = Math.ceil((maxOf(fits.max(), c.target) + 3) / 10) * 10
        // Einzelne Ruhetage würden die Linie zackig machen: Schnitt über eine Woche, zum Renntag hin immer genauer
        val forms = c.points.indices.map { i -> val r = minOf(3, c.points.lastIndex - i, i); c.points.subList(i - r, i + r + 1).map { it.form }.average() }; val soft = c.points.zip(forms).toMap()
        val b0 = minOf(-20.0, Math.floor(forms.min() / 10) * 10); val b1 = maxOf(30.0, Math.ceil(forms.max() / 10) * 10)
        // Zielbereich der Form und ruhige Hilfslinien
        fun yb(q: Double) = (low1 - (q - b0) / (b1 - b0) * (low1 - low0)).toFloat()
        fun yf(q: Double) = (top1 - (q - f0) / (f1 - f0) * (top1 - top0)).toFloat()
        drawRect(RecGreen.copy(alpha = 0.10f), Offset(left, yb(25.0)), Size(right - left, yb(5.0) - yb(25.0)))
        listOf(f0, (f0 + f1) / 2, f1).forEach { q -> drawLine(Track, Offset(left, yf(q)), Offset(right, yf(q)), 1f); nc.drawText("${q.toInt()}", 0f, yf(q) + 4.dp.toPx(), text) }
        listOf(b0, 0.0, b1).forEach { q -> drawLine(Track, Offset(left, yb(q)), Offset(right, yb(q)), if (q == 0.0) 2.5f else 1f); nc.drawText(signed(q), 0f, yb(q) + 4.dp.toPx(), text) }
        drawLine(LoadBlue.copy(alpha = 0.55f), Offset(left, yf(c.target)), Offset(right, yf(c.target)), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())))
        nc.drawText(t("Ziel", "Goal") + " ${Math.round(c.target)}", left + 4.dp.toPx(), yf(c.target) - 4.dp.toPx(), text)
        val xt = x(today); drawLine(TextSecondary.copy(alpha = 0.6f), Offset(xt, top0 - 4.dp.toPx()), Offset(xt, low1), 1.dp.toPx())
        val w = text.measureText(t("Heute", "Today")); nc.drawText(t("Heute", "Today"), (xt - w / 2).coerceIn(left, right - w), 10.dp.toPx(), text)
        // Zum Vergleich blass: der Weg nach Plan
        if (other != null) plan.points.filter { !it.real }.let { l -> if (l.size >= 2) drawPath(Path().apply { l.forEachIndexed { i, q -> if (i == 0) moveTo(x(q.date), yf(q.fitness)) else lineTo(x(q.date), yf(q.fitness)) } }, TextSecondary, alpha = 0.55f, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)) }
        lane(top0, top1, f0, f1, LoadBlue) { it.fitness }; lane(low0, low1, b0, b1, RecGreen) { soft.getValue(it) }
        listOf(yf(c.race.fitness) to LoadBlue, yb(c.race.form) to RecGreen).forEach { (y, col) -> drawCircle(CardBg, 6.5.dp.toPx(), Offset(right, y)); drawCircle(col, 4.5.dp.toPx(), Offset(right, y)) }
        var m = a.withDayOfMonth(1).plusMonths(1); val fmt = DateTimeFormatter.ofPattern("MMM", I18n.locale); var lastX = -1e6f
        while (m < c.race.date) { val s = m.format(fmt).trimEnd('.'); if (x(m) - lastX > 34.dp.toPx() && x(m) + text.measureText(s) < right) { nc.drawText(s, x(m), size.height - 4.dp.toPx(), text); lastX = x(m) }; m = m.plusMonths(1) }
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("● " + "Fitness", color = LoadBlue, fontSize = TextSize.Caption); Text("● " + t("Form, grün hinterlegt: ideal", "Form, green band: ideal"), color = RecGreen, fontSize = TextSize.Caption)
    }
    if (other != null) Text(what.note + t(" Grau: nach Plan.", " Grey: as planned."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
    else Text(if (c.planned != null) t("Bis ${prettyDate(c.planned.toString())} nach deinem Plan, danach auf dem Weg zu deiner Ziel-Fitness.", "Based on your plan until ${prettyDate(c.planned.toString())}, then on the way to your target fitness.")
        else t("Ohne geplante Einheiten: gerechnet auf dem Weg zu deiner Ziel-Fitness.", "Without planned sessions: calculated on the way to your target fitness."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
}
