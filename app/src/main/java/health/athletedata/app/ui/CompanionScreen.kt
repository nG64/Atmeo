package health.athletedata.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.CompanionLogic
import health.athletedata.app.Load
import health.athletedata.app.Speaker
import health.athletedata.app.t
import kotlinx.coroutines.delay

@Composable fun CompanionScreen(vm: AppViewModel, arg: String, onBack: () -> Unit) {
    val kit = vm.trainingKit
    val c by kit.companion.collectAsState(); val voice by kit.voice.collectAsState()
    val plan by vm.plan.collectAsState(); val perf by vm.perf.collectAsState()
    // Nach einem Neustart der App die Einheit aus dem Plan wiederfinden
    LaunchedEffect(arg, plan) {
        if (kit.companion.value?.key == arg) return@LaunchedEffect
        vm.loadPlan(); (plan as? Load.Ok)?.value?.sessions?.firstOrNull { kit.keyOf(it) == arg }?.let(kit::prepare)
    }
    LaunchedEffect(Unit) { vm.loadPerf() }
    val cur = c?.takeIf { it.key == arg }
    if (cur == null) { ExtraFrame(t("Trainings-Begleiter", "Workout guide"), onBack) { DarkCard { TrText(t("Diese Einheit ist gerade nicht geladen.", "This session is not loaded right now.")) } }; return }
    val steps = remember(cur.session, perf, health.athletedata.app.I18n.lang) { CompanionLogic.steps(cur.session, vm.ftp()) }
    val total = CompanionLogic.total(steps)

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(cur.clock) {
        now = SystemClock.elapsedRealtime()
        while (cur.clock.running && cur.clock.elapsed(now, total) < total * 1000L) { delay(200); now = SystemClock.elapsedRealtime() }
    }
    val elapsed = cur.clock.elapsed(now, total)
    val pos = CompanionLogic.position(steps, elapsed)

    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.close() } }
    val haptic = LocalHapticFeedback.current
    // Ansage nur beim Wechsel; der Kit merkt sich den letzten, damit Drehen nichts wiederholt
    val mark = if (pos.done) steps.size else pos.index
    LaunchedEffect(mark, cur.clock.started) {
        if (!cur.clock.started || mark == cur.spoken || steps.isEmpty()) return@LaunchedEffect
        kit.spoke(mark); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (voice) speaker.say(listOf(if (pos.done) t("Geschafft.", "Done.") else CompanionLogic.announce(steps[pos.index])))
    }

    var ask by remember { mutableStateOf(false) }
    val leave = { if (cur.clock.started && !pos.done) ask = true else { if (pos.done) kit.stop(); onBack() } }
    BackHandler(onBack = leave)
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = CardBg,
        title = { Text(t("Beenden?", "Stop?"), color = TextPrimary) },
        text = { Text(t("Die laufende Zeit geht verloren.", "The running time will be lost."), color = TextSecondary) },
        confirmButton = { TextButton({ ask = false; kit.stop(); onBack() }) { Text(t("Beenden", "Stop"), color = RecRed) } },
        dismissButton = { TextButton({ ask = false }) { Text(t("Weitermachen", "Keep going"), color = TextPrimary) } })

    ExtraFrame(t("Trainings-Begleiter", "Workout guide"), leave) {
        CompanionContent(cur.title, steps, pos, cur.clock.started, cur.clock.running, voice,
            onVoice = { kit.setVoice(it); if (!it) speaker.stop() }, onToggle = kit::toggle, onBackStep = { kit.jump(steps, false) }, onNext = { kit.jump(steps, true) },
            onDone = { kit.stop(); onBack() })
    }
}

@Composable fun CompanionContent(
    title: String, steps: List<CompanionLogic.Step>, pos: CompanionLogic.Position, started: Boolean, running: Boolean, voice: Boolean,
    onVoice: (Boolean) -> Unit = {}, onToggle: () -> Unit = {}, onBackStep: () -> Unit = {}, onNext: () -> Unit = {}, onDone: () -> Unit = {},
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (steps.isEmpty()) { DarkCard { TrText(t("Diese Einheit hat keine Schritte.", "This session has no steps.")) }; return@Column }
    val step = steps[pos.index]
    Row(Modifier.fillMaxWidth()) {
        Text(title, color = TextPrimary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Text(t("Schritt ${pos.index + 1} von ${steps.size}", "Step ${pos.index + 1} of ${steps.size}"), color = TextSecondary, fontSize = TextSize.Caption)
    }
    val time = if (pos.done) "0:00" else CompanionLogic.clock(pos.left)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val color = if (running || pos.done) RecYellow else TextSecondary; val track = Track
        Box(Modifier.size(270.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = t("Fortschritt im Schritt", "Progress in this step"); stateDescription = "${(pos.fraction * 100).toInt()} %" }) {
                val w = 14.dp.toPx(); val o = Offset(w / 2, w / 2); val s = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, o, s, style = Stroke(w))
                if (pos.fraction > 0f) drawArc(color, -90f, 360f * pos.fraction, false, o, s, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(Modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (pos.done) t("Geschafft", "Done") else step.name, color = TextSecondary, fontSize = TextSize.Body, textAlign = TextAlign.Center, maxLines = 2)
                Text(time, color = TextPrimary, fontSize = if (time.length > 5) 48.sp else 64.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(if (!started) t("noch nicht gestartet", "not started yet") else if (pos.done) "" else if (running) t("noch", "left") else t("angehalten", "paused"), color = TextSecondary, fontSize = TextSize.Body)
            }
        }
    }
    if (!pos.done) {
        DarkCard(Modifier.fillMaxWidth()) {
            Caps(t("Ziel", "Target")); Spacer(Modifier.height(4.dp))
            Text(step.target, color = TextPrimary, fontSize = if (step.target.length > 14) 28.sp else 36.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            if (step.sub.isNotBlank()) TrText(step.sub)
        }
        DarkCard(Modifier.fillMaxWidth(), padding = 14.dp) {
            Caps(t("Danach", "Next"))
            val next = steps.getOrNull(pos.index + 1)
            if (next == null) TrRow(t("Fertig", "Finished")) else TrRow(next.name, "${CompanionLogic.clock(next.seconds)} min · ${next.target}")
        }
    }
    val done = TextSecondary.copy(alpha = 0.28f); val open = TextSecondary.copy(alpha = 0.65f); val active = RecYellow
    Row(Modifier.fillMaxWidth().height(62.dp).semantics { contentDescription = t("Ablauf der Einheit", "Session profile") }, horizontalArrangement = Arrangement.spacedBy(if (steps.size > 30) 1.dp else 3.dp), verticalAlignment = Alignment.Bottom) {
        steps.forEachIndexed { i, s ->
            Box(Modifier.weight(s.seconds.toFloat()).height((12 + s.zone * 10).dp).clip(RoundedCornerShape(3.dp))
                .background(if (pos.done || i < pos.index) done else if (i == pos.index) active else open))
        }
    }
    if (pos.done) AppButton(onDone, Modifier.fillMaxWidth()) { Text(t("Schließen", "Close")) }
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val pad = PaddingValues(horizontal = 6.dp, vertical = 12.dp)
        AppOutlinedButton(onBackStep, Modifier.weight(1f), contentPadding = pad) { Text(t("Zurück", "Back"), maxLines = 1) }
        AppButton(onToggle, Modifier.weight(1.3f), contentPadding = pad) { Text(if (running) t("Pause", "Pause") else if (started) t("Weiter", "Resume") else t("Start", "Start"), maxLines = 1) }
        AppOutlinedButton(onNext, Modifier.weight(1f), contentPadding = pad) { Text(t("Nächster", "Skip"), maxLines = 1) }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TrText(t("Ansage beim Wechsel · Bildschirm bleibt an", "Voice on each change · screen stays on"), Modifier.weight(1f))
        Switch(voice, onVoice, Modifier.semantics { contentDescription = t("Ansage", "Voice") })
    }
}
