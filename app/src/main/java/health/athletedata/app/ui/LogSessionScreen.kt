package health.athletedata.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.LogSession
import health.athletedata.app.TrainingKit
import health.athletedata.app.t
import java.time.LocalDate

@Composable fun LogSessionScreen(vm: AppViewModel, onBack: () -> Unit) {
    val kit = vm.trainingKit
    val log by kit.log.collectAsState(); val plan by vm.plan.collectAsState(); val strength by vm.strength.collectAsState()
    LaunchedEffect(Unit) { if (kit.log.value.saved) kit.newEntry(); vm.loadPlan() }
    val names = remember(strength) { LogSession.recentExercises((strength as? Load.Ok)?.value) }
    val match = (plan as? Load.Ok)?.value?.let { LogSession.matching(it.sessions, log.form) }
    ExtraFrame(t("Einheit nachtragen", "Log a session"), onBack) {
        LogSessionContent(log, LocalDate.now(), match?.optString("title"), names, onEdit = kit::edit, onSend = { kit.send(it) }, onNew = kit::newEntry, onDone = onBack)
    }
}

@Composable private fun Field(value: String, label: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, modifier, label = { Text(label) }, singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboard))

@OptIn(ExperimentalLayoutApi::class)
@Composable fun LogSessionContent(
    log: TrainingKit.Log, today: LocalDate, planned: String?, exerciseNames: List<String>,
    onEdit: ((LogSession.Form) -> LogSession.Form) -> Unit = {}, onSend: (Boolean) -> Unit = {}, onNew: () -> Unit = {}, onDone: () -> Unit = {},
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val f = log.form
    if (log.saved) {
        DarkCard(Modifier.fillMaxWidth()) {
            TrTitle(t("Eingetragen", "Saved")); Spacer(Modifier.height(6.dp))
            TrText("${LogSession.sportName(f.sport)} · ${prettyDate(f.date.toString())} · ${f.minutes.trim()} min")
        }
        AppButton(onDone, Modifier.fillMaxWidth()) { Text(t("Fertig", "Done")) }
        AppOutlinedButton(onNew, Modifier.fillMaxWidth()) { Text(t("Noch eine eintragen", "Log another")) }
        return@Column
    }
    DarkCard(Modifier.fillMaxWidth()) {
        TrTitle(t("Was hast du gemacht?", "What did you do?")); Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LogSession.SPORTS.forEach { s -> TrChip(LogSession.sportName(s), f.sport == s) { onEdit { it.copy(sport = s) } } }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onEdit { it.copy(date = it.date.minusDays(1)) } }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, t("Tag zurück", "Previous day"), tint = TextPrimary) }
            androidx.compose.material3.Text(when (f.date) { today -> t("Heute", "Today"); today.minusDays(1) -> t("Gestern", "Yesterday"); else -> prettyDate(f.date.toString()) },
                color = TextPrimary, fontSize = TextSize.Body, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton({ onEdit { it.copy(date = it.date.plusDays(1)) } }, enabled = f.date.isBefore(today)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, t("Tag vor", "Next day"), tint = if (f.date.isBefore(today)) TextPrimary else Track) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(f.minutes, t("Dauer (min)", "Minutes"), Modifier.weight(1f), KeyboardType.Number) { v -> onEdit { it.copy(minutes = v.take(4)) } }
            Field(f.time, t("Beginn, z. B. 18:30", "Start, e.g. 18:30"), Modifier.weight(1f)) { v -> onEdit { it.copy(time = v.take(5)) } }
        }
        if (LogSession.hasDistance(f.sport)) Field(f.distance, if (LogSession.meters(f.sport)) t("Strecke in m (freiwillig)", "Distance in m (optional)") else t("Strecke in km (freiwillig)", "Distance in km (optional)"),
            Modifier.fillMaxWidth(), KeyboardType.Decimal) { v -> onEdit { it.copy(distance = v.take(8)) } }
    }
    if (f.sport == "Strength") DarkCard(Modifier.fillMaxWidth()) {
        Caps(t("Übungen", "Exercises"))
        f.exercises.forEachIndexed { i, e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrRow(e.name, e.label(), modifier = Modifier.weight(1f))
                IconButton({ onEdit { it.copy(exercises = it.exercises.filterIndexed { j, _ -> j != i }) } }) { Icon(Icons.Filled.Close, t("${e.name} entfernen", "Remove ${e.name}"), tint = TextSecondary) }
            }
        }
        var name by rememberSaveable { mutableStateOf("") }; var sets by rememberSaveable { mutableStateOf("3") }
        var reps by rememberSaveable { mutableStateOf("") }; var kg by rememberSaveable { mutableStateOf("") }; var sec by rememberSaveable { mutableStateOf("") }
        Field(name, t("Übung", "Exercise"), Modifier.fillMaxWidth()) { name = it.take(80) }
        if (name.isBlank() && exerciseNames.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            exerciseNames.take(6).forEach { n -> TrChip(n, false) { name = n } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(sets, t("Sätze", "Sets"), Modifier.weight(1f), KeyboardType.Number) { sets = it.take(2) }
            Field(reps, t("Wdh", "Reps"), Modifier.weight(1f), KeyboardType.Number) { reps = it.take(3) }
            Field(kg, "kg", Modifier.weight(1f), KeyboardType.Decimal) { kg = it.take(6) }
        }
        Field(sec, t("oder Sekunden je Satz (z. B. Plank)", "or seconds per set (e.g. plank)"), Modifier.fillMaxWidth(), KeyboardType.Number) { sec = it.take(4) }
        Spacer(Modifier.height(8.dp))
        val ex = LogSession.exercise(name, sets, reps, kg, sec)
        AppOutlinedButton({ if (ex != null) { onEdit { it.copy(exercises = it.exercises + ex) }; name = ""; reps = ""; kg = ""; sec = "" } }, Modifier.fillMaxWidth(), enabled = ex != null) {
            Text(t("Übung hinzufügen", "Add exercise"))
        }
    }
    DarkCard(Modifier.fillMaxWidth()) {
        TrTitle(t("Wie anstrengend war es?", "How hard was it?")); TrText(t("Freiwillig · 1 sehr leicht, 10 alles gegeben", "Optional · 1 very easy, 10 all out")); Spacer(Modifier.height(10.dp))
        for (row in listOf(1..5, 6..10)) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { n -> TrChip("$n", f.rpe == n, Modifier.weight(1f)) { onEdit { it.copy(rpe = if (it.rpe == n) null else n) } } }
        }
        Spacer(Modifier.height(6.dp)); TrText(t("Wie hast du dich gefühlt?", "How did you feel?")); Spacer(Modifier.height(8.dp))
        val feels = listOf(t("schlecht", "bad"), t("mäßig", "meh"), "okay", t("gut", "good"), t("stark", "great"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            feels.forEachIndexed { i, s -> TrChip(s, f.feel == i + 1) { onEdit { it.copy(feel = if (it.feel == i + 1) null else i + 1) } } }
        }
        Field(f.title, t("Titel (freiwillig)", "Title (optional)"), Modifier.fillMaxWidth()) { v -> onEdit { it.copy(title = v.take(100)) } }
        Field(f.notes, t("Notiz (freiwillig)", "Note (optional)"), Modifier.fillMaxWidth()) { v -> onEdit { it.copy(notes = v.take(500)) } }
    }
    if (planned != null) DarkCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        IconLine(Sym.Idea, t("Am selben Tag ist „$planned“ geplant.", "“$planned” is planned for that day."), TextPrimary, iconColor = Accent)
    }
    log.reply?.let { r ->
        DarkCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            IconLine(Sym.Warning, t("Nicht gespeichert: ", "Not saved: ") + r.text, TextPrimary, iconColor = RecYellow)
            if (r.offerSeparate) { Spacer(Modifier.height(8.dp)); AppOutlinedButton({ onSend(true) }, Modifier.fillMaxWidth()) { Text(t("Trotzdem eintragen", "Log it anyway")) } }
        }
    }
    val problem = LogSession.problem(f, today)
    if (problem != null) TrText(problem)
    AppButton({ onSend(false) }, Modifier.fillMaxWidth(), enabled = problem == null && !log.sending) {
        Text(if (log.sending) t("Wird eingetragen …", "Saving …") else t("Eintragen", "Log it"))
    }
}
