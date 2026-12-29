package health.athletedata.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.PlanDiff
import health.athletedata.app.TrainingKit
import health.athletedata.app.t

@Composable fun PlanChangesScreen(vm: AppViewModel, onBack: () -> Unit) {
    val c by vm.trainingKit.changes.collectAsState()
    LaunchedEffect(Unit) { vm.loadPlan() }
    ExtraFrame(t("Was hat sich geändert?", "What changed?"), onBack) {
        PlanChangesContent(c) { vm.trainingKit.accept(); onBack() }
    }
}

private fun line(i: PlanDiff.Item) = i.title + if (i.minutes > 0) " · ${prettyDuration(i.minutes.toDouble())}" else ""

@Composable fun PlanChangesContent(c: TrainingKit.Changes?, onAccept: () -> Unit = {}) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (c == null) { DarkCard(Modifier.fillMaxWidth()) { TrText(t("Seit deinem letzten Blick hat sich nichts geändert.", "Nothing changed since you last looked.")) }; return@Column }
    DarkCard(Modifier.fillMaxWidth()) {
        TrTitle(changesTitle(c.list.size)); Spacer(Modifier.height(6.dp))
        TrText(t("Vorher und nachher im Vergleich", "Before and after"))
    }
    c.list.forEach { ch ->
        DarkCard(Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.width(52.dp)) {
                    Text(shortWeekday(ch.date.toString()), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
                    Text(dayMonth(ch.date.toString()), color = TextSecondary, fontSize = TextSize.Caption)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val a = ch.before; val b = ch.after
                    if (a != null) Text((if (ch.kind == PlanDiff.Kind.MOVED) "${shortWeekday(a.date.toString())} ${dayMonth(a.date.toString())} · " else "") + line(a),
                        color = TextSecondary, fontSize = TextSize.Footnote, textDecoration = TextDecoration.LineThrough)
                    else TrText(t("Vorher nichts", "Nothing before"))
                    Text(b?.let(::line) ?: t("Fällt weg", "Removed"), color = TextPrimary, fontSize = TextSize.Body, lineHeight = 21.sp)
                    val (word, color) = when (ch.kind) {
                        PlanDiff.Kind.NEW -> t("neu", "new") to LoadBlue
                        PlanDiff.Kind.REMOVED -> t("gestrichen", "removed") to RecYellow
                        PlanDiff.Kind.MOVED -> t("verschoben", "moved") to SleepPurple
                        PlanDiff.Kind.CHANGED -> when {
                            b!!.minutes <= a!!.minutes - 10 -> t("kürzer", "shorter") to RecGreen
                            b.minutes >= a.minutes + 10 -> t("länger", "longer") to RecYellow
                            else -> t("geändert", "changed") to LoadBlue
                        }
                    }
                    Pill(word, color)
                }
            }
        }
    }
    DarkCard(Modifier.fillMaxWidth()) {
        Caps(t("Stunden in der Woche ab ${dayMonth(c.monday.toString())}", "Hours in the week of ${dayMonth(c.monday.toString())}")); Spacer(Modifier.height(8.dp))
        MetricRow({ m -> Metric(t("Vorher", "Before"), "${minutesToHm(c.weekBefore.toDouble())} h", m) }, { m -> Metric(t("Jetzt", "Now"), "${minutesToHm(c.weekNow.toDouble())} h", m) })
        TrText(t("Gezählt ab heute.", "Counted from today."))
    }
    AppButton(onAccept, Modifier.fillMaxWidth()) { Text(t("Verstanden", "Got it")) }
}
