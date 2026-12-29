package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.I18n
import health.athletedata.app.Load
import health.athletedata.app.MonthPlan
import health.athletedata.app.t
import java.time.LocalDate
import java.time.YearMonth

@Composable fun MonthPlanScreen(vm: AppViewModel, arg: String, onBack: () -> Unit) {
    val kit = vm.trainingKit; val today = LocalDate.now(); val window = MonthPlan.months(today)
    var text by rememberSaveable { mutableStateOf((runCatching { YearMonth.parse(arg) }.getOrNull() ?: YearMonth.from(today)).coerceIn(window.start, window.endInclusive).toString()) }
    val ym = YearMonth.parse(text)
    val months by kit.months.collectAsState()
    LaunchedEffect(ym) { kit.loadMonth(ym) }
    ExtraFrame(t("Monatsplan", "Month plan"), onBack) {
        MonthPlanContent(ym, months[ym] ?: Load.Loading, today, ym > window.start, ym < window.endInclusive,
            onMonth = { text = ym.plusMonths(it.toLong()).toString() }, onRetry = { kit.loadMonth(ym) })
    }
}

private fun monthName(ym: YearMonth) = ym.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, I18n.locale) + " ${ym.year}"

@Composable fun MonthPlanContent(
    month: YearMonth, state: Load<MonthPlan.Grid>, today: LocalDate, canBack: Boolean = true, canNext: Boolean = true,
    onMonth: (Int) -> Unit = {}, onRetry: () -> Unit = {}, selected: LocalDate? = null,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    var picked by rememberSaveable(month.toString()) { mutableStateOf((selected ?: today.takeIf { YearMonth.from(it) == month })?.toString()) }
    val grid = (state as? Load.Ok)?.value
    DarkCard(Modifier.fillMaxWidth(), padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onMonth(-1) }, enabled = canBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, t("Monat zurück", "Previous month"), tint = if (canBack) TextPrimary else Track) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                TrTitle(monthName(month))
                if (grid != null && grid.minutes > 0) Text(t("${MonthPlan.hours(grid.minutes)} geplant", "${MonthPlan.hours(grid.minutes)} planned"), color = TextSecondary, fontSize = TextSize.Caption)
            }
            IconButton({ onMonth(1) }, enabled = canNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, t("Monat vor", "Next month"), tint = if (canNext) TextPrimary else Track) }
        }
        when {
            state is Load.Error -> { TrText(state.message, Modifier.padding(8.dp)); AppOutlinedButton(onRetry, Modifier.fillMaxWidth()) { Text(t("Nochmal versuchen", "Try again")) } }
            grid == null -> TrText(t("Plan wird geladen …", "Loading the plan …"), Modifier.padding(8.dp))
            else -> {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    (1..7).forEach { Text(java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, I18n.locale).take(2), color = TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
                    Spacer(Modifier.width(44.dp))
                }
                grid.weeks.forEach { w ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp)).background(if (w.relief) CardBg2 else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
                        w.days.forEach { d -> DayCell(d, today, picked == d.date.toString(), Modifier.weight(1f)) { picked = d.date.toString() } }
                        Text(w.minutes?.let { MonthPlan.hours(it) } ?: "–", color = if (w.relief || w.minutes == null) TextSecondary else TextPrimary, fontSize = TextSize.Caption,
                            fontFamily = NumberFont, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(44.dp).padding(end = 2.dp))
                    }
                    if (w.relief) Text(t("Entlastungswoche", "Recovery week"), color = TextSecondary, fontSize = TextSize.Caption, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 2.dp))
                }
                val used = grid.items.map { it.sport }.distinct()
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.padding(top = 8.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    used.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(12.dp).height(4.dp).clip(CircleShape).background(sport(s).color)); Spacer(Modifier.width(5.dp)); Text(sport(s).name, color = TextSecondary, fontSize = TextSize.Caption) } }
                }
            }
        }
    }
    if (grid == null) return@Column
    if (grid.items.isEmpty()) { DarkCard(Modifier.fillMaxWidth()) { TrText(if (month >= YearMonth.from(today)) t("Dein Plan reicht noch nicht so weit.", "Your plan doesn't reach that far yet.") else t("Für diesen Monat gibt es keine geplanten Einheiten.", "No planned sessions for this month.")) }; return@Column }
    val day = grid.weeks.flatMap { it.days }.firstOrNull { it.date.toString() == picked }
    if (day != null) DarkCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Caps(prettyDate(day.date.toString()))
        if (day.items.isEmpty()) TrRow(t("Nichts geplant", "Nothing planned"))
        day.items.forEach { TrRow(it.title, listOfNotNull(sport(it.sport).name, when (it.status) { "completed" -> t("erledigt", "done"); "skipped" -> t("ausgelassen", "skipped"); else -> null }).joinToString(" · "), it.minutes?.let { m -> prettyDuration(m.toDouble()) }) }
    }
    MonthPlan.sentence(grid)?.let { s -> DarkCard(Modifier.fillMaxWidth()) { Caps(t("Der Monat in einem Satz", "The month in short")); Spacer(Modifier.height(8.dp)); TrText(s, color = TextPrimary) } }
}

@Composable private fun DayCell(d: MonthPlan.Day, today: LocalDate, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val past = d.date.isBefore(today); val isToday = d.date == today
    val label = prettyDate(d.date.toString()) + ": " + d.items.joinToString { it.title }.ifEmpty { t("nichts geplant", "nothing planned") }
    Column(modifier.height(56.dp).clip(RoundedCornerShape(8.dp)).selectable(picked, role = Role.Button, onClick = onClick)
        .background(if (picked) TextSecondary.copy(alpha = 0.18f) else Color.Transparent)
        .then(if (isToday) Modifier.border(1.5.dp, TextPrimary, RoundedCornerShape(8.dp)) else Modifier)
        .semantics { contentDescription = label }.padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${d.date.dayOfMonth}", color = if (!d.inMonth) TextSecondary.copy(alpha = 0.45f) else if (past) TextSecondary else TextPrimary, fontSize = 13.sp, fontFamily = NumberFont, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
        Spacer(Modifier.height(4.dp))
        d.items.take(3).forEach { i ->
            Box(Modifier.padding(bottom = 3.dp).width((8 + (i.minutes ?: 0).coerceAtMost(240) / 12).dp).height(4.dp).alpha(if (i.status == "skipped") 0.25f else if (past) 0.55f else 1f).clip(CircleShape).background(sport(i.sport).color))
        }
        if (d.items.any { it.status == "completed" }) Icon(Icons.Filled.Check, null, tint = TextSecondary, modifier = Modifier.size(9.dp))
    }
}
