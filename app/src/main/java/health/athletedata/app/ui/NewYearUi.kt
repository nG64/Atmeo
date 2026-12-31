package health.athletedata.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.NewYear
import health.athletedata.app.OwnGoals
import health.athletedata.app.ShareReport
import health.athletedata.app.YearShare
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import java.time.LocalDate

/** Anfang Januar einmal auf „Heute“, bis man Ziele gesetzt oder die Karte geschlossen hat. */
@Composable
internal fun NewYearSlot(vm: AppViewModel, today: LocalDate) {
    val prefs = appPrefs(LocalContext.current); val stack by vm.extra.collectAsState()
    var on by remember(today, stack.isEmpty()) { mutableStateOf(NewYear.show(today, prefs)) }; if (!on) return
    LaunchedEffect(today) { vm.loadYearRecap() }
    val s = vm.yearShare.collectAsState().value?.takeIf { it.year == today.year - 1 && it.sessions >= 10 } ?: return
    NewYearCard(s, onGoals = { vm.openExtra(NEWYEAR) }, onYear = { vm.progressSection.value = 0; vm.trainingNav.value = "year"; vm.tabNav.value = AppViewModel.TAB_PROGRESS }) { NewYear.seen(today, prefs); on = false }
}

@Composable
internal fun NewYearCard(s: YearShare, onGoals: () -> Unit = {}, onYear: () -> Unit = {}, onClose: () -> Unit = {}) = DarkCard {
    Row(verticalAlignment = Alignment.CenterVertically) { Caps(t("Frohes neues Jahr", "Happy new year"), Modifier.weight(1f), color = SleepPurple)
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextSecondary, modifier = Modifier.size(18.dp)) } }
    Text(t("Das war dein ${s.year}", "That was your ${s.year}"), color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    // Rad zuerst; wer nicht fährt, sieht seine Laufkilometer
    val far = s.km.toMap().let { m -> m["ride"]?.takeIf { it >= 20 }?.let { it to t("Radkilometer", "km on the bike") } ?: m["run"]?.let { it to t("Laufkilometer", "km running") } }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) { listOfNotNull(ShareReport.int(s.hours) to t("Stunden", "Hours"), far?.let { ShareReport.int(it.first) to it.second }, "${s.sessions}" to t("Einheiten", "Sessions")).forEach { (v, l) ->
        Column(Modifier.weight(1f)) { Text(v, color = TextPrimary, fontSize = 26.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold); Text(l, color = TextSecondary, fontSize = TextSize.Caption) } } }
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onGoals, Modifier.weight(1.3f), colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) { Text(t("Ziele für ${s.year + 1}", "Goals for ${s.year + 1}"), fontWeight = FontWeight.Bold, maxLines = 1) }
        AppOutlinedButton(onClick = onYear, modifier = Modifier.weight(1f)) { Text(t("Rückblick", "Review"), color = TextPrimary, maxLines = 1) } }
}

@Composable
internal fun NewYearPage(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current; val prefs = appPrefs(ctx); val today = LocalDate.now(); val goals by OwnGoals.entries.collectAsState(); var own by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadYearRecap() }
    val s = vm.yearShare.collectAsState().value
    if (own) GoalsDialog(goals, { w, y, v -> OwnGoals.set(prefs, w, y, v) }) { own = false }
    ExtraFrame(t("Ziele für ${(s?.year ?: (today.year - 1)) + 1}", "Goals for ${(s?.year ?: (today.year - 1)) + 1}"), onBack) {
        if (s == null) DarkCard { SkeletonLines(5) } else NewYearGoals(s, goals, onOwn = { own = true }) { picked ->
            picked.forEach { OwnGoals.set(prefs, it.what, true, it.target) }; NewYear.seen(today, prefs)
            android.widget.Toast.makeText(ctx, t("Ziele gesetzt. Du findest sie unter Fortschritt.", "Goals set. You'll find them under Progress."), android.widget.Toast.LENGTH_LONG).show(); onBack() }
    }
}

internal fun goalText(w: OwnGoals.What, v: Double) = "${ShareReport.int(v)} " + when (w) { OwnGoals.What.HOURS -> t("Stunden Training", "hours of training"); OwnGoals.What.SESSIONS -> t("Einheiten", "sessions"); OwnGoals.What.RIDE -> t("km Rad", "km on the bike"); OwnGoals.What.RUN -> t("km Laufen", "km running"); OwnGoals.What.SWIM -> t("km Schwimmen", "km swimming") }

@Composable
internal fun NewYearGoals(s: YearShare, goals: List<OwnGoals.Goal> = emptyList(), onOwn: () -> Unit = {}, onTake: (List<NewYear.Idea>) -> Unit = {}) {
    val ideas = remember(s) { NewYear.ideas(s) }; val yearly = goals.filter { it.year }
    var on by remember(ideas) { mutableStateOf(ideas.filter { i -> yearly.any { it.what == i.what } }.ifEmpty { ideas.take(2) }.map { it.what }.toSet()) }
    // Höchstens vier Ziele; ein vorhandenes derselben Art wird ersetzt
    val room = OwnGoals.MAX - goals.count { g -> !g.year || g.what !in on }
    Text(t("Vorschläge aus deinem Jahr ${s.year}: etwas mehr, aber machbar.", "Suggestions based on your ${s.year}: a little more, but doable."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp))
    DarkCard {
        ideas.forEachIndexed { i, x -> if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp); val picked = x.what in on
            Row(Modifier.fillMaxWidth().toggleable(picked, enabled = picked || on.size < room, role = Role.Checkbox) { on = if (it) on + x.what else on - x.what }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(picked, null, enabled = picked || on.size < room, colors = CheckboxDefaults.colors(checkedColor = RecGreen, checkmarkColor = OnText, uncheckedColor = TextSecondary))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(goalText(x.what, x.target), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold); Text("${s.year}: ${goalText(x.what, x.last)}", color = TextSecondary, fontSize = TextSize.Caption) }
                Text("+${Math.round((x.target / x.last - 1) * 100)} %", color = TextSecondary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold) } }
        if (on.size >= room) Text(t("Mehr als vier Ziele gehen nicht.", "Four goals is the maximum."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
        yearly.filter { g -> ideas.none { it.what == g.what } }.forEach { Text(t("Schon gesetzt: ${goalText(it.what, it.target)}", "Already set: ${goalText(it.what, it.target)}"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp)) }
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOwn).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Flag, null, tint = RecGreen, modifier = Modifier.size(18.dp)); Text(t("Eigenes Ziel", "Your own goal"), color = RecGreen, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp)) }
        AppButton({ onTake(ideas.filter { it.what in on }) }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = on.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) { Text(t("Übernehmen", "Set goals"), fontWeight = FontWeight.Bold) }
    }
}
