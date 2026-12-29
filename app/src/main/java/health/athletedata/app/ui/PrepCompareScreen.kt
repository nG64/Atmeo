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

private fun num(v: Double?, unit: String = "", digits: Int = 0) = v?.let { String.format(I18n.locale, "%.${digits}f", it) + unit } ?: "–"
private fun full(d: java.time.LocalDate) = "${d.dayOfMonth}.${d.monthValue}.${d.year}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PrepPastPicker(current: java.time.LocalDate?, label: String, onPick: (java.time.LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = current?.toEpochDay()?.times(86_400_000L))
        DatePickerDialog(onDismissRequest = { open = false },
            confirmButton = { TextButton({ open = false; state.selectedDateMillis?.let { val d = java.time.LocalDate.ofEpochDay(it / 86_400_000L); if (d < java.time.LocalDate.now()) onPick(d) } }) { Text(t("Übernehmen", "Apply")) } },
            dismissButton = { TextButton({ open = false }) { Text(t("Abbrechen", "Cancel")) } }) { DatePicker(state) }
    }
    AppOutlinedButton({ open = true }, Modifier.fillMaxWidth()) { Text(label) }
}

/** [goal] = kommendes Rennen, [past] = früheres; die Listen reichen je 40 Wochen zurück. */
@Composable internal fun PrepContent(goal: java.time.LocalDate, past: java.time.LocalDate, today: java.time.LocalDate,
    days: List<DayPoint>, sessions: List<Progress.Session>, oldDays: List<DayPoint>, oldSessions: List<Progress.Session>) {
    val at = PrepCompare.same(today, goal, past)
    val week = PrepCompare.week(today, goal)
    val oldFit = remember(oldDays, past) { PrepCompare.fitness(oldDays, past) }
    // Ohne Fitnesswerte von damals: Wochenstunden statt Fitness
    val useFit = oldFit.size >= 8
    val old = remember(oldDays, oldSessions, past) { if (useFit) oldFit else PrepCompare.weeklyHours(oldSessions, past) }
    val cur = remember(days, sessions, goal, today) { if (useFit) PrepCompare.fitness(days, goal, today) else PrepCompare.weeklyHours(sessions, goal, today) }
    val now = remember(days, sessions, today) { PrepCompare.stats(days, sessions, today) }
    val then = remember(oldDays, oldSessions, at) { PrepCompare.stats(oldDays, oldSessions, at) }
    DarkCard {
        Text(if (-week == 1) t("Noch 1 Woche", "1 week to go") else t("Noch ${-week} Wochen", "${-week} weeks to go"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
        RaceNote(t("Verglichen mit deinem Rennen am ${full(past)}.", "Compared with your race on ${full(past)}."))
        Spacer(Modifier.height(12.dp))
        if (old.isEmpty()) RaceNote(t("Aus der Zeit vor diesem Rennen liegen keine Daten vor.", "There is no data from before that race."))
        else {
            val label = if (useFit) t("Fitness", "Fitness") else t("Stunden pro Woche", "Hours per week")
            Caps(label)
            Spacer(Modifier.height(8.dp))
            val values = (old + cur).map { it.second }
            val lo = if (useFit) (values.minOrNull() ?: 0.0) * 0.85 else 0.0
            val hi = maxOf((values.maxOrNull() ?: 1.0) * 1.05, lo + 1)
            val accent = Accent; val grey = TextSecondary; val grid = Track
            Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = t("$label über die Wochen bis zum Rennen, diesmal und damals", "$label over the weeks to race day, now and then") }) {
                fun pt(w: Int, v: Double) = Offset((w + PrepCompare.WEEKS) / PrepCompare.WEEKS.toFloat() * size.width, (size.height * (1 - (v - lo) / (hi - lo))).toFloat())
                for (i in 0..3) drawLine(grid, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1.dp.toPx())
                if (week >= -PrepCompare.WEEKS) pt(week, lo).x.let { drawLine(grey, Offset(it, 0f), Offset(it, size.height), 1.dp.toPx()) }
                old.zipWithNext().forEach { (a, b) -> drawLine(grey.copy(alpha = 0.7f), pt(a.first, a.second), pt(b.first, b.second), 2.dp.toPx()) }
                cur.zipWithNext().forEach { (a, b) -> drawLine(accent, pt(a.first, a.second), pt(b.first, b.second), 3.dp.toPx()) }
                cur.lastOrNull()?.let { drawCircle(accent, 5.dp.toPx(), pt(it.first, it.second)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("−40", "−30", "−20", "−10", t("Rennen", "Race")).forEach { Text(it, color = TextSecondary, fontSize = 11.sp) }
            }
            RaceNote(t("Wochen bis zum Rennen", "Weeks to race day"))
            Spacer(Modifier.height(6.dp))
            RaceLegend(listOf(t("diesmal", "this time") to Accent, t("damals", "back then") to TextSecondary))
            if (!useFit) { Spacer(Modifier.height(6.dp)); RaceNote(t("Fitnesswerte von damals fehlen, deshalb zeigt die Kurve Wochenstunden.", "Fitness values from back then are missing, so the chart shows weekly hours.")) }
        }
    }
    DarkCard {
        Caps(t("Heute im Vergleich", "Today compared"))
        Spacer(Modifier.height(4.dp))
        @Composable fun row(name: String, a: Double?, b: Double?, unit: String, digits: Int = 0) {
            if (a == null && b == null) return
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(num(a, unit, digits), color = if (a != null && b != null && a >= b) RecGreen else TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(t("damals ${num(b, unit, digits)}", "then ${num(b, unit, digits)}"), color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
        }
        row(t("Fitness", "Fitness"), now.ctl, then.ctl, "")
        row(t("Stunden pro Woche", "Hours per week"), now.hours, then.hours, "", 1)
        row(t("Längste Radfahrt", "Longest ride"), now.rideKm, then.rideKm, " km")
        row(t("Längster Lauf", "Longest run"), now.runKm, then.runKm, " km")
        row(t("Schwimmen pro Woche", "Swimming per week"), now.swimKm, then.swimKm, " km", 1)
        Text(t("Stunden und Schwimmen: Schnitt aus 4 Wochen. Längste Einheiten: letzte 6 Wochen.", "Hours and swimming: 4-week average. Longest sessions: last 6 weeks."), color = TextSecondary, fontSize = TextSize.Label)
    }
    val ahead = if (useFit) now.ctl?.let { PrepCompare.ahead(oldFit, it, week) } else null
    PrepCompare.sentence(now, then, ahead)?.let { s ->
        DarkCard { IconLine(Sym.Idea, s, TextPrimary, iconColor = Accent, lineHeight = 19.sp) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun RaceLegend(entries: List<Pair<String, Color>>) = FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    entries.forEach { (name, color) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(14.dp).height(3.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp))
            Text(name, color = TextSecondary, fontSize = TextSize.Caption)
        }
    }
}
