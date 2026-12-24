package health.athletedata.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.I18n
import health.athletedata.app.Load
import health.athletedata.app.Onboarding
import health.athletedata.app.Race
import health.athletedata.app.RaceDistances
import health.athletedata.app.Season
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Farben der Etappen: Start, Verbinden (Schwimmen), Apps (Rad), Rennen (Laufen), Ziel
private val SwimC = Color(0xFF3FC1E8)
private val RunC = Color(0xFFFF8A3D)
private val stageColors get() = listOf(TextPrimary, SwimC, RecGreen, RunC, SleepPurple)

/** Weniger Bewegung: Android-Einstellung „Animationen aus“ oder Tests. */
@Composable
private fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        !Motion.enabled || runCatching {
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/** Endlos laufender Wert 0…1 – bei weniger Bewegung gar nicht erst gestartet (auch für Tests). */
@Composable
private fun loop(reduce: Boolean, ms: Int, label: String): Float =
    if (reduce) 0f else rememberInfiniteTransition(label = label).animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = label).value

/** Einrichtung beim ersten Start – als kleiner Triathlon: Start, Verbinden, Apps, Rennen, Ziel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    vm: AppViewModel,
    /** Nur für Vorschau-Bilder: Schritt, Key, verbundene Apps und Zielrennen vorgeben. */
    previewStep: Int = 0, previewKey: String = "", previewApps: List<String>? = null, previewSeason: Load<Season>? = null,
    /** „Ohne Konto ausprobieren“: startet den Demo-Modus. */
    onDemo: () -> Unit = {},
    onDone: (wantsNotifications: Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduce = rememberReduceMotion()
    var step by rememberSaveable { mutableStateOf(previewStep) }
    var key by rememberSaveable { mutableStateOf(previewKey) }
    var checking by rememberSaveable { mutableStateOf(false) }
    var apps by rememberSaveable { mutableStateOf(previewApps) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var finishing by rememberSaveable { mutableStateOf(false) }
    var toast by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var forward by remember { mutableStateOf(true) }
    val steps = 5

    fun go(to: Int) { forward = to > step; step = to; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun connect() {
        if (key.isBlank()) { error = t("Füge zuerst deinen Key ein.", "Paste your key first."); return }
        checking = true; error = null
        vm.checkKey(key) { r ->
            checking = false
            r.onSuccess { apps = it; vm.saveSettings(key, vm.notifySettings.value); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                .onFailure { error = t("Das hat nicht geklappt: ", "That didn't work: ") + it.message }
        }
    }
    fun complete() {
        val ns = vm.notifySettings.value
        vm.saveSettings(key.ifBlank { vm.apiKey.value }, ns)
        vm.startTour()
        vm.finishOnboarding()
        onDone(ns.anyEnabled)
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().readable().padding(horizontal = 20.dp, vertical = 12.dp)) {
            // Überspringen: überall außer beim Key (solange er fehlt) und im letzten Schritt
            Box(Modifier.fillMaxWidth().height(36.dp)) {
                val canSkip = !(step == 1 && apps == null) && step < steps - 1
                if (canSkip) Text(t("Überspringen", "Skip"), color = TextSecondary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.CenterEnd).clip(RoundedCornerShape(Corner.Tile))
                        .clickable { if (step == 0 && apps == null) go(1) else finishing = true }.padding(8.dp))
            }
            Course(step, reduce)
            Spacer(Modifier.height(12.dp))
            AnimatedContent(step, Modifier.weight(1f), transitionSpec = {
                if (reduce) fadeIn(tween(250)) togetherWith fadeOut(tween(200))
                else (slideInHorizontally(tween(450)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(350))) togetherWith
                    (slideOutHorizontally(tween(350)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(250)))
            }, label = "step") { s ->
                Box(Modifier.fillMaxSize()) {
                    when (s) {
                        0 -> WelcomeStep(reduce)
                        1 -> ConnectStep(key, { key = it.trim(); apps = null; error = null }, checking, apps != null, error, reduce, ::connect)
                        2 -> AppsStep(apps.orEmpty(), reduce)
                        3 -> RaceStep(vm, previewSeason, reduce)
                        else -> NotifyStep(vm, reduce) { toast = it }
                    }
                }
            }
            // Ohne athletedata-Konto ausprobieren (Demo-Modus)
            AnimatedVisibility(step == 0, enter = fadeIn(), exit = fadeOut()) {
                AppOutlinedButton(onClick = onDemo, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(Corner.Card),
                    border = androidx.compose.foundation.BorderStroke(1.dp, RecGreen.copy(alpha = 0.45f))) {
                    Text(t("Ohne Konto ausprobieren (Demo)", "Try without an account (demo)"), color = RecGreen, fontWeight = FontWeight.SemiBold, fontSize = TextSize.Body)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { go(step - 1) }) { Text(t("Zurück", "Back"), color = TextSecondary) }
                Spacer(Modifier.weight(1f))
                AppButton(
                    onClick = {
                        when {
                            step == 1 && apps == null -> connect()
                            step == steps - 1 -> finishing = true
                            else -> go(step + 1)
                        }
                    },
                    enabled = !checking, shape = RoundedCornerShape(Corner.Card),
                    colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText),
                ) {
                    Text(when { step == 1 && apps == null -> t("Verbinden", "Connect"); step == steps - 1 -> t("Los geht's", "Let's go"); else -> t("Weiter", "Next") },
                        fontWeight = FontWeight.Bold, fontSize = TextSize.Headline, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                }
            }
        }
        // Vorschau einer Benachrichtigung, wenn ein Schalter eingeschaltet wird
        AnimatedVisibility(toast != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(10.dp),
            enter = slideInVertically { -it * 2 } + fadeIn(), exit = slideOutVertically { -it * 2 } + fadeOut()) {
            val tt = toast
            if (tt != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(Color(0xF7202429)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(Corner.Tile)).background(Color.Black), contentAlignment = Alignment.Center) { Text(tt.first, fontSize = TextSize.Headline) }
                Spacer(Modifier.width(10.dp))
                Column { Text(tt.second, color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold); Text(tt.third, color = Color(0xFFC7CCD3), fontSize = TextSize.Caption) }
            }
        }
        LaunchedEffect(toast) { if (toast != null) { delay(2600); toast = null } }
        if (finishing) FinishOverlay(reduce) { complete() }
    }
}

// ---------- Strecke oben ----------

@Composable
private fun Course(step: Int, reduce: Boolean) {
    val labels = listOf(t("Start", "Start"), t("Verbinden", "Connect"), "Apps", t("Rennen", "Race"), t("Ziel", "Finish"))
    val pos by animateFloatAsState(step.toFloat(), if (reduce) tween(0) else tween(900, easing = FastOutSlowInEasing), label = "pos")
    val halo = loop(reduce, 1400, "halo")
    Column {
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val pad = 10.dp.toPx(); val y = size.height / 2; val w = size.width - 2 * pad; val gap = w / 4
            drawLine(Track, Offset(pad, y), Offset(pad + w, y), 4.dp.toPx(), StrokeCap.Round)
            for (i in 1..4) {
                val f = (pos - (i - 1)).coerceIn(0f, 1f)
                if (f > 0) drawLine(stageColors[i], Offset(pad + gap * (i - 1), y), Offset(pad + gap * (i - 1) + gap * f, y), 4.dp.toPx(), StrokeCap.Round)
            }
            for (i in 0..4) {
                val c = Offset(pad + gap * i, y)
                drawCircle(if (i <= pos + 0.01f) stageColors[i] else CardBg2, 7.dp.toPx(), c)
                if (i > pos + 0.01f) drawCircle(Track, 7.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            }
            val rc = Offset(pad + gap * pos, y); val col = stageColors[pos.roundToInt().coerceIn(0, 4)]
            if (!reduce) drawCircle(col.copy(alpha = 0.6f * (1 - halo)), 6.dp.toPx() * (1 + 1.6f * halo), rc)
            drawCircle(col, 6.dp.toPx(), rc)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            labels.forEachIndexed { i, l ->
                Text(l, color = if (i == step) TextPrimary else TextSecondary, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold,
                    textAlign = when (i) { 0 -> TextAlign.Start; 4 -> TextAlign.End; else -> TextAlign.Center }, modifier = Modifier.weight(1f))
            }
        }
    }
}

// ---------- 1 Start ----------

private fun DrawScope.partialLine(a: Offset, b: Offset, f: Float, color: Color, width: Float) {
    if (f <= 0f) return
    drawLine(color, a, Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f), width, StrokeCap.Round)
}

@Composable
private fun WelcomeStep(reduce: Boolean) {
    val ctx = LocalContext.current
    val parts = remember { List(4) { Animatable(if (reduce) 1f else 0f) } }
    val fades = remember { List(3) { Animatable(if (reduce) 1f else 0f) } }
    val glow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduce) return@LaunchedEffect
        launch { parts.forEachIndexed { k, a -> delay(if (k == 0) 150 else 0); a.animateTo(1f, tween(if (k < 3) 520 else 480, easing = FastOutSlowInEasing)) } }
        launch { delay(1900); fades.forEach { f -> launch { f.animateTo(1f, tween(600)) }; delay(200) } }
        // Herzschlag: kurz aufleuchten und neu zeichnen
        delay(2400)
        while (true) {
            glow.animateTo(1f, tween(250)); parts[3].snapTo(0f); glow.snapTo(0f)
            parts[3].animateTo(1f, tween(600, easing = FastOutSlowInEasing))
            delay(1000)
        }
    }
    Column(Modifier.fillMaxSize().padding(bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.size(140.dp)) {
            val s = size.width / 108f; fun p(x: Float, y: Float) = Offset(x * s, y * s)
            val w = 9f * s
            partialLine(p(22f, 80f), p(54f, 22f), parts[0].value, SwimC, w)
            partialLine(p(54f, 22f), p(86f, 80f), parts[1].value, RecGreen, w)
            partialLine(p(86f, 80f), p(22f, 80f), parts[2].value, RunC, w)
            val pulse = Path().apply { moveTo(30 * s, 60 * s); lineTo(44 * s, 60 * s); lineTo(49 * s, 50 * s); lineTo(56 * s, 70 * s); lineTo(61 * s, 56 * s); lineTo(78 * s, 56 * s) }
            val pm = PathMeasure().apply { setPath(pulse, false) }
            val seg = Path(); pm.getSegment(0f, pm.length * parts[3].value, seg, true)
            if (glow.value > 0) drawPath(seg, TextPrimary.copy(alpha = 0.35f * glow.value), style = Stroke(14f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(seg, TextPrimary, style = Stroke(6f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Spacer(Modifier.height(14.dp))
        @Composable fun fade(i: Int) = Modifier.graphicsLayer { alpha = fades[i].value; translationY = (1 - fades[i].value) * 14.dp.toPx() }
        Column(fade(0), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("atmeo", color = TextPrimary, fontSize = 56.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text("ATHLETE METRICS", color = TextSecondary, fontSize = TextSize.Label, letterSpacing = 5.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(I18n.lang, fade(1), transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) }, label = "lang") { lang ->
            Text(if (lang == "en") "Training, recovery, sleep and your road to race day – from every app you connected in athletedata."
                else "Training, Erholung, Schlaf und dein Weg zum Zielrennen – aus allen Apps, die du bei athletedata verbunden hast.",
                color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.width(290.dp))
        }
        Spacer(Modifier.height(16.dp))
        Row(fade(2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Deutsch", !I18n.en) { I18n.save(appPrefs(ctx), "de") }
            Chip("English", I18n.en) { I18n.save(appPrefs(ctx), "en") }
        }
    }
}

@Composable
private fun Chip(label: String, sel: Boolean, small: Boolean = false, onClick: () -> Unit) =
    Text(label, color = if (sel) OnText else TextPrimary, fontSize = if (small) 12.sp else 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(if (small) 9.dp else 12.dp)).background(if (sel) TextPrimary else CardBg2).clickable(onClick = onClick)
            .padding(horizontal = if (small) 9.dp else 14.dp, vertical = if (small) 5.dp else 9.dp))

@Composable private fun StepTitle(s: String) = Text(s, color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold, lineHeight = 32.sp)
@Composable private fun Body(s: String) = Text(s, color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp)

// ---------- 2 Verbinden ----------

@Composable
private fun ConnectStep(key: String, onKey: (String) -> Unit, checking: Boolean, ok: Boolean, error: String?, reduce: Boolean, onConnect: () -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val wave = loop(reduce, 6000, "wave")
    val run = if (checking) loop(reduce, 1100, "ekg") else 0f
    val tick by animateFloatAsState(if (ok) 1f else 0f, spring(Spring.DampingRatioMediumBouncy), label = "tick")
    Box(Modifier.fillMaxSize()) {
        // Wellen am unteren Rand
        Canvas(Modifier.fillMaxWidth().height(120.dp).align(Alignment.BottomCenter).offset(y = 12.dp)) {
            for ((k, a) in listOf(0.10f, 0.16f).withIndex()) {
                val base = size.height * (0.4f + 0.18f * k); val amp = 10.dp.toPx(); val len = size.width / 2
                val shift = (if (reduce) 0f else (if (k == 0) wave else 1 - wave)) * len
                val path = Path().apply {
                    moveTo(-len + shift - len, base)
                    var x = -len + shift - len
                    while (x < size.width + len) { quadraticTo(x + len / 4, base - amp, x + len / 2, base); quadraticTo(x + 3 * len / 4, base + amp, x + len, base); x += len }
                    lineTo(size.width + len, size.height); lineTo(-len, size.height); close()
                }
                drawPath(path, SwimC.copy(alpha = a))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StepTitle(t("Mit athletedata verbinden", "Connect to athletedata"))
            Body(t("Deinen persönlichen Key findest du im athletedata-Dashboard. Er bleibt nur auf diesem Handy.",
                "Your personal key is in the athletedata dashboard. It stays on this phone only."))
            Text(t("Key im Dashboard holen ↗", "Get your key in the dashboard ↗"), color = LoadBlue, fontSize = TextSize.Body,
                modifier = Modifier.clickable { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.athletedata.health/dashboard/mcp"))) } })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(key, onKey, label = { Text("API-Key") }, placeholder = { Text("sk_soma_…", color = TextSecondary) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
                Text(t("Einfügen", "Paste"), color = Color.White, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(LoadBlue).clickable {
                        clip.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let { onKey(it); onConnect() }
                    }.padding(horizontal = 14.dp, vertical = 14.dp))
            }
            // Pulslinie vom Handy zu athletedata
            Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                val w = size.width; val y = size.height * 0.45f; val h = size.height * 0.35f
                val path = Path().apply {
                    moveTo(0f, y); lineTo(w * .30f, y); lineTo(w * .34f, y - h); lineTo(w * .38f, y + h); lineTo(w * .41f, y - h * .5f); lineTo(w * .44f, y)
                    lineTo(w * .66f, y); lineTo(w * .69f, y - h * .7f); lineTo(w * .72f, y + h * .6f); lineTo(w * .74f, y); lineTo(w, y)
                }
                val stroke = 2.5.dp.toPx()
                when {
                    ok -> drawPath(path, RecGreen, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    checking -> {
                        val pm = PathMeasure().apply { setPath(path, false) }; val L = pm.length
                        val seg = Path(); val start = (run * 1.4f - 0.4f) * L
                        pm.getSegment(start.coerceAtLeast(0f), (start + 0.4f * L).coerceAtMost(L), seg, true)
                        drawPath(seg, SwimC, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    else -> drawPath(path, Track, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))))
                }
            }
            Row { Text(t("Handy", "Phone"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f)); Text("athletedata", color = TextSecondary, fontSize = TextSize.Label) }
            when {
                checking -> Text(t("Puls wird gesucht …", "Looking for a pulse …"), color = TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                ok -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✓", color = RecGreen, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.scale(tick))
                    Text(t(" Verbunden", " Connected"), color = RecGreen, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                }
                error != null -> Text(error, color = RecRed, fontSize = TextSize.Footnote)
            }
        }
    }
}

// ---------- 3 Apps im Laufrad ----------

private fun appInfo(id: String): String = when (id.lowercase()) {
    "garmin" -> t("Einheiten, Puls, Schlaf und HRV – und Workouts zurück auf die Uhr.", "Sessions, heart rate, sleep and HRV – and workouts back to your watch.")
    "whoop" -> t("Erholung, Schlaf und Belastung.", "Recovery, sleep and strain.")
    "withings" -> t("Gewicht und Körperwerte – und die Wiegungen für den Schweißtest.", "Weight and body values – and the weigh-ins for the sweat test.")
    "hevy" -> t("Krafteinheiten mit Übungen, Sätzen und Gewichten.", "Strength sessions with exercises, sets and weights.")
    "rouvy" -> t("Deine Indoor-Radeinheiten.", "Your indoor rides.")
    "google-calendar", "google_calendar", "apple_calendar", "outlook_calendar" -> t("Termine für „Dein Tag“, Schwimmzeiten und die Schlafenszeit.", "Appointments for “Your day”, swim times and bedtime.")
    "google_health", "oura", "apple_health" -> t("Schlaf, Puls und Aktivität.", "Sleep, heart rate and activity.")
    "strava", "intervals", "wahoo", "coros", "suunto", "polar", "zwift", "trainingpeaks" -> t("Deine Einheiten mit Leistung, Puls und Strecke.", "Your sessions with power, heart rate and route.")
    else -> t("Daten fließen in die Auswertungen von atmeo ein.", "Its data flows into atmeo's analysis.")
}

@Composable
private fun AppsStep(apps: List<String>, reduce: Boolean) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prog = remember(apps) { apps.map { Animatable(if (reduce) 1f else 0f) } }
    var shown by remember(apps) { mutableStateOf(if (reduce) apps.size else 0) }
    var sel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(apps) {
        if (reduce) return@LaunchedEffect
        prog.forEachIndexed { k, a -> delay(if (k == 0) 350 else 330); launch { a.animateTo(1f, spring(0.55f, 300f)) }; shown = k + 1; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
    val spin = loop(reduce, 22000, "rim") * 360f
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StepTitle(t("Deine Apps", "Your apps"))
            Body(if (apps.isEmpty()) t("Bei athletedata ist noch keine App verbunden. Verbinde dort deine Uhr – atmeo zeigt dann alles automatisch.",
                "No app is connected in athletedata yet. Connect your watch there – atmeo then shows everything automatically.")
                else t("Bei athletedata verbunden – ihre Daten erscheinen in atmeo.", "Connected in athletedata – their data shows up in atmeo."))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            val d = maxWidth; val r = d * 0.38f
            Canvas(Modifier.size(d * 0.72f).rotate(if (reduce) 0f else spin)) {
                drawCircle(Track, size.minDimension / 2, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))))
            }
            Canvas(Modifier.fillMaxSize()) {
                apps.forEachIndexed { k, _ ->
                    val ang = Math.toRadians(-90.0 + k * 360.0 / apps.size)
                    val len = r.toPx() * 0.9f * prog[k].value
                    drawLine(Brush.linearGradient(listOf(Color.Transparent, RecGreen.copy(alpha = .5f)), center, center + Offset((cos(ang) * len).toFloat(), (sin(ang) * len).toFloat())),
                        center, center + Offset((cos(ang) * len).toFloat(), (sin(ang) * len).toFloat()), 2.dp.toPx())
                }
            }
            Box(Modifier.size(62.dp).clip(CircleShape).background(CardBg).border(6.dp, RecGreen.copy(alpha = .08f), CircleShape), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(34.dp)) {
                    val s = size.width / 108f; fun p(x: Float, y: Float) = Offset(x * s, y * s)
                    partialLine(p(22f, 80f), p(54f, 22f), 1f, SwimC, 10 * s); partialLine(p(54f, 22f), p(86f, 80f), 1f, RecGreen, 10 * s); partialLine(p(86f, 80f), p(22f, 80f), 1f, RunC, 10 * s)
                }
            }
            val density = LocalDensity.current
            apps.forEachIndexed { k, a ->
                val ang = Math.toRadians(-90.0 + k * 360.0 / apps.size); val f = prog[k].value
                val x = with(density) { (cos(ang) * r.toPx() * f).toFloat() }; val y = with(density) { (sin(ang) * r.toPx() * f).toFloat() }
                val isSel = sel == a
                Text("✓ " + Onboarding.appName(a), color = TextPrimary, fontSize = TextSize.Caption, maxLines = 1,
                    modifier = Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.graphicsLayer { alpha = f.coerceIn(0f, 1f); scaleX = 0.2f + 0.8f * f; scaleY = 0.2f + 0.8f * f }
                        .clip(RoundedCornerShape(Corner.Tile)).background(if (isSel) RecGreen.copy(alpha = .18f) else CardBg2)
                        .border(1.dp, if (isSel) RecGreen else RecGreen.copy(alpha = .35f), RoundedCornerShape(Corner.Tile))
                        .clickable { sel = a; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }.padding(horizontal = 10.dp, vertical = 7.dp))
            }
        }
        if (apps.isNotEmpty()) Row(verticalAlignment = Alignment.Bottom) {
            Text("$shown", color = RecGreen, fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text(t(" Apps verbunden", " apps connected"), color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 3.dp))
        }
        AnimatedContent(sel, label = "info") { s ->
            Text(if (s == null) t("Tippe eine App an – du siehst, was von dort kommt.", "Tap an app to see what comes from it.")
                else "${Onboarding.appName(s)}: ${appInfo(s)}", color = TextSecondary, fontSize = TextSize.Footnote, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Onboarding.tips(apps).takeIf { apps.isNotEmpty() }?.firstOrNull()?.let { IconLine(Sym.Idea, it, TextSecondary, fontSize = TextSize.Caption, iconColor = RecYellow) }
        if (apps.isEmpty()) TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.athletedata.health/dashboard"))) } }) {
            Text(t("Apps bei athletedata verbinden ↗", "Connect apps in athletedata ↗"), color = LoadBlue)
        }
    }
}

// ---------- 4 Rennen ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RaceStep(vm: AppViewModel, preview: Load<Season>?, reduce: Boolean) {
    LaunchedEffect(Unit) { if (preview == null) vm.loadSeason() }
    val live by vm.season.collectAsState()
    val st = preview ?: live
    val season = (st as? Load.Ok)?.value
    val loading = st is Load.Loading || st is Load.Idle
    var editing by rememberSaveable { mutableStateOf(false) }
    var imported by rememberSaveable { mutableStateOf<Boolean?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepTitle(t("Dein Zielrennen", "Your goal race"))
        when {
            loading && season == null -> Body(t("Suche in deinen Zielen …", "Looking at your goals …"))
            season != null && !editing -> RaceCard(season, reduce) { editing = true }
            else -> {
                if (season == null) Text(t("Bei athletedata ist noch kein Rennen eingetragen – trag es einfach hier ein:", "No race in athletedata yet – just add it here:"),
                    color = RunC, fontSize = TextSize.Footnote)
                RaceForm(vm, season) { editing = false }
            }
        }
        if (season != null && !editing) Body(t("Aus deinen Zielen bei athletedata. Daraus baut atmeo Saison, Zielzeit und Verpflegungsplan.",
            "From your goals in athletedata. atmeo builds your season, finish time and fueling plan from it."))
        Body(t("Schwimmst du im Bad? Hast du deine Bahnzeiten bei athletedata hinterlegt, kann atmeo sie übernehmen.",
            "Do you swim in a pool? If your lane times are stored in athletedata, atmeo can use them."))
        TextButton(onClick = { vm.importPool { imported = it } }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(when (imported) { true -> t("✓ Schwimmzeiten übernommen", "✓ Swim times imported"); false -> t("Keine Schwimmzeiten gefunden – später in den Einstellungen", "No swim times found – later in Settings"); null -> t("Schwimmzeiten übernehmen", "Import swim times") },
                color = if (imported == true) RecGreen else LoadBlue)
        }
    }
}

@Composable
private fun RaceCard(s: Season, reduce: Boolean, onEdit: () -> Unit) {
    val days = ChronoUnit.DAYS.between(LocalDate.now(), s.raceDate).coerceAtLeast(0)
    val legs = remember(s.raceName, s.raceDate) { List(3) { Animatable(if (reduce) 1f else 0f) } }
    val flag = remember(s.raceName, s.raceDate) { Animatable(if (reduce) 1f else 0f) }
    val count = remember(s.raceName, s.raceDate) { Animatable(if (reduce) 1f else 0f) }
    val ctl = s.currentCtl ?: 0.0
    LaunchedEffect(s.raceName, s.raceDate) {
        if (reduce) return@LaunchedEffect
        launch { delay(400); count.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)) }
        delay(300); legs[0].animateTo(1f, tween(800)); legs[1].animateTo(1f, tween(1100)); legs[2].animateTo(1f, tween(900))
        flag.animateTo(1f, spring(0.4f, 400f))
    }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(Brush.linearGradient(listOf(RecGreen.copy(alpha = .12f), CardBg, CardBg))).padding(14.dp)) {
        Column {
            Text(t("A-Rennen", "A race"), color = Color.Black, fontSize = TextSize.Label, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Bar)).background(Color(0xFFB4F04A)).padding(horizontal = 8.dp, vertical = 4.dp))
            Spacer(Modifier.height(8.dp))
            Text(s.raceName, color = TextPrimary, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text("${prettyDate(s.raceDate.toString())} ${s.raceDate.year}", color = TextSecondary, fontSize = TextSize.Caption)
            Canvas(Modifier.fillMaxWidth().height(100.dp).padding(top = 8.dp)) {
                val w = size.width; val h = size.height
                val paths = listOf(
                    Path().apply { moveTo(.03f * w, .85f * h); cubicTo(.10f * w, .83f * h, .13f * w, .68f * h, .23f * w, .70f * h) },
                    Path().apply { moveTo(.23f * w, .70f * h); cubicTo(.40f * w, .74f * h, .47f * w, .30f * h, .63f * w, .40f * h) },
                    Path().apply { moveTo(.63f * w, .40f * h); cubicTo(.77f * w, .48f * h, .83f * w, .22f * h, .93f * w, .20f * h) },
                )
                val cols = listOf(SwimC, RecGreen, RunC)
                paths.forEachIndexed { k, path ->
                    val pm = PathMeasure().apply { setPath(path, false) }; val seg = Path()
                    pm.getSegment(0f, pm.length * legs[k].value, seg, true)
                    drawPath(seg, cols[k], style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                }
                if (flag.value > 0) {
                    val base = Offset(.93f * w, .20f * h); val sc = flag.value
                    drawLine(TextPrimary, base, base + Offset(0f, -22.dp.toPx() * sc), 2.dp.toPx())
                    val f = Path().apply { val o = base + Offset(0f, -22.dp.toPx() * sc); moveTo(o.x, o.y); lineTo(o.x + 16.dp.toPx() * sc, o.y + 5.dp.toPx() * sc); lineTo(o.x, o.y + 10.dp.toPx() * sc); close() }
                    drawPath(f, TextPrimary)
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${(days * count.value).roundToInt()}", color = TextPrimary, fontSize = 50.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(t(" TAGE", " DAYS"), color = RunC, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(bottom = 8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fitness", color = TextSecondary, fontSize = TextSize.Caption)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
                    Box(Modifier.fillMaxWidth((ctl / s.targetCtl).toFloat().coerceIn(0f, 1f) * count.value).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(LoadBlue))
                }
                Spacer(Modifier.width(10.dp))
                Text("${(ctl * count.value).roundToInt()}/${s.targetCtl.roundToInt()}", color = TextSecondary, fontSize = TextSize.Caption)
            }
        }
        Text(t("Ändern", "Change"), color = TextPrimary, fontSize = TextSize.Caption, modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(Corner.Tile))
            .background(CardBg2).clickable(onClick = onEdit).padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RaceForm(vm: AppViewModel, current: Season?, onSaved: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current?.raceName ?: "") }
    var date by rememberSaveable { mutableStateOf(current?.raceDate?.let { "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year) } ?: "") }
    var sport by rememberSaveable { mutableStateOf("tri") }
    var dist by rememberSaveable { mutableStateOf(3) }
    val presets = RaceDistances.presetsFor(sport)
    val colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2)
    Column(Modifier.fillMaxWidth().card().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(name, { name = it }, label = { Text(t("Name des Rennens", "Race name")) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = colors)
        OutlinedTextField(date, { date = it }, label = { Text(t("Datum (TT.MM.JJJJ)", "Date (DD.MM.YYYY)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = colors)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RaceDistances.sports.forEach { (k, l) -> Chip(l, sport == k, small = true) { sport = k; dist = if (k == "tri") 3 else 2 } }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.forEachIndexed { i, p -> Chip(p.label, dist == i, small = true) { dist = i } }
        }
        val parsed = runCatching { val (d, m, y) = date.split('.').map { it.trim().toInt() }; LocalDate.of(if (y < 100) 2000 + y else y, m, d) }.getOrNull()
        val ok = name.isNotBlank() && parsed != null && parsed.isAfter(LocalDate.now())
        AppButton(onClick = {
            val p = presets[dist.coerceIn(0, presets.lastIndex)]
            vm.setDistances(Race(name.trim(), parsed!!, "A", null), p.d)
            vm.saveSeasonOverrides(AppViewModel.SeasonOverrides(name.trim(), date.trim(), if (current == null) p.targetCtl.toString() else ""))
            onSaved()
        }, enabled = ok, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(Corner.Tile),
            colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText)) { Text(t("Übernehmen", "Save"), fontWeight = FontWeight.Bold) }
    }
}

// ---------- 5 Benachrichtigungen ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotifyStep(vm: AppViewModel, reduce: Boolean, onToast: (Triple<String, String, String>) -> Unit) {
    val ns by vm.notifySettings.collectAsState()
    val wake by vm.wake.collectAsState()
    val haptic = LocalHapticFeedback.current
    fun fmt(t: LocalTime) = "${t.hour}:${"%02d".format(t.minute)}"
    fun bed(w: LocalTime) = w.minusMinutes(8 * 60 + 15)
    LaunchedEffect(Unit) { delay(if (reduce) 0 else 1300); onToast(Triple("☀️", t("Morgen-Briefing", "Morning briefing"), t("Bereitschaft, HRV und dein Plan für heute.", "Readiness, HRV and today's plan."))) }
    @Composable fun row(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit, preview: Triple<String, String, String>, times: (@Composable () -> Unit)? = null) {
        Column {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(title, color = TextPrimary, fontSize = TextSize.Body); Text(sub, color = TextSecondary, fontSize = TextSize.Caption) }
                Switch(on, { set(it); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (it) onToast(preview) }, colors = SwitchDefaults.colors(checkedTrackColor = RecGreen))
            }
            if (times != null) AnimatedVisibility(on, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { times() }
        }
    }
    @Composable fun timeChips(label: String, opts: List<String>, sel: String, pick: (String) -> Unit) =
        FlowRow(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.align(Alignment.CenterVertically))
            opts.forEach { o -> Chip(o, o == sel, small = true) { pick(o); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
        }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StepTitle(t("Benachrichtigungen", "Notifications"))
        Body(t("Tippe einen Schalter an – du siehst sofort, wie die Nachricht aussieht.", "Tap a switch – you'll see right away what the message looks like."))
        Spacer(Modifier.height(4.dp))
        row(t("Morgen-Briefing", "Morning briefing"), t("Bereitschaft, HRV und Plan", "Readiness, HRV and plan"), ns.morning, { vm.notifySettings.value = ns.copy(morning = it) },
            Triple("☀️", t("Morgen-Briefing", "Morning briefing"), t("Bereitschaft, HRV und dein Plan für heute.", "Readiness, HRV and today's plan."))) {
            timeChips(t("Ab", "From"), listOf("6:00", "7:00", "8:00"), "${ns.morningHour}:00") { o ->
                vm.notifySettings.value = ns.copy(morningHour = o.substringBefore(':').toInt())
                onToast(Triple("☀️", t("Morgen-Briefing", "Morning briefing"), t("Kommt ab $o, sobald deine Daten da sind.", "Arrives from $o once your data is in.")))
            }
        }
        row(t("Neue Einheit bewerten", "Rate new sessions"), t("Direkt aus der Nachricht", "Right from the notification"), ns.activities, { vm.notifySettings.value = ns.copy(activities = it) },
            Triple("🚴", t("Neue Einheit", "New session"), t("Wie war's? 😀 🙂 😐 – direkt bewerten.", "How was it? 😀 🙂 😐 – rate it right away.")))
        row(t("Schlafenszeit", "Bedtime"), t("Vor frühen Einheiten", "Before early sessions"), ns.bedtime, { vm.notifySettings.value = ns.copy(bedtime = it) },
            Triple("🌙", t("Schlafenszeit ${fmt(bed(wake))}", "Bedtime ${fmt(bed(wake))}"), t("Für 8 h Schlaf bis ${fmt(bed(wake))} ins Bett.", "Be in bed by ${fmt(bed(wake))} for 8 h of sleep."))) {
            TimeChoice(t("Weckzeit", "Wake-up"), wake, Modifier.padding(bottom = 6.dp)) { w ->
                vm.saveWake(w)
                onToast(Triple("🌙", t("Schlafenszeit ${fmt(bed(w))}", "Bedtime ${fmt(bed(w))}"), t("Weckzeit ${fmt(w)} – für 8 h Schlaf bis ${fmt(bed(w))} ins Bett.", "Wake-up ${fmt(w)} – be in bed by ${fmt(bed(w))} for 8 h of sleep.")))
            }
        }
        row(t("Wochen- und Jahresrückblick", "Weekly and yearly recap"), t("Als Story zum Teilen", "As a story to share"), ns.recap, { vm.notifySettings.value = ns.copy(recap = it) },
            Triple("📊", t("Dein Wochenrückblick", "Your weekly recap"), t("Stunden, Einheiten und dein Highlight der Woche.", "Hours, sessions and your highlight of the week.")))
        row(t("Pendel-Wetter und Frühwarnung", "Commute weather and early warning"), t("Mit Kleidungstipp", "With a clothing tip"), ns.weather && ns.warning,
            { vm.notifySettings.value = ns.copy(weather = it, warning = it) },
            Triple("🧥", t("Pendel-Wetter", "Commute weather"), t("Morgen 2–3 °C – Regenjacke einpacken.", "Tomorrow 2–3 °C – pack a rain jacket."))) {
            timeChips(t("Um", "At"), listOf("19:00", "20:00", "21:00"), "${ns.weatherHour}:00") { o ->
                vm.notifySettings.value = ns.copy(weatherHour = o.substringBefore(':').toInt())
                onToast(Triple("🧥", t("Pendel-Wetter", "Commute weather"), t("Kommt jeden Abend um $o für den nächsten Morgen.", "Arrives every evening at $o for the next morning.")))
            }
        }
    }
}

// ---------- Ziel: Band, Konfetti, Kugeln, Widget-Tipp ----------

private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, var a: Float, val va: Float, val c: Color)

@Composable
internal fun FinishOverlay(reduce: Boolean, onContinue: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val tape = remember { Animatable(if (reduce) 1f else 0f) }
    val big = remember { Animatable(if (reduce) 1f else 0f) }
    val orbs = remember { List(3) { Animatable(if (reduce) 1f else 0f) } }
    var hint by remember { mutableStateOf(reduce) }
    var particles by remember { mutableStateOf<List<Particle>>(emptyList()) }
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (reduce) return@LaunchedEffect
        launch { tape.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
        launch { big.animateTo(1f, spring(0.45f, 300f)) }
        orbs.forEachIndexed { k, o -> launch { delay(500L + k * 150); o.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) } }
        launch { delay(1900); hint = true }
        // Konfetti in den Etappen-Farben
        val cols = listOf(SwimC, RecGreen, RunC, Color.White, SleepPurple)
        val rnd = java.util.Random()
        particles = List(110) { Particle(0f, 0f, (rnd.nextFloat() - .5f) * 18f, -rnd.nextFloat() * 18f - 6f, rnd.nextFloat() * 12f + 6f, rnd.nextFloat() * 6f, (rnd.nextFloat() - .5f) * .3f, cols[rnd.nextInt(cols.size)]) }
        val t0 = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            particles.forEach { p -> p.vy += 0.45f; p.x += p.vx; p.y += p.vy; p.a += p.va }
            tick = now
            if (now - t0 > 3_200_000_000L) { particles = emptyList(); break }
        }
    }
    val fills = listOf(0.88f, 0.83f, 0.70f)
    val orbCols = listOf(listOf(Color(0xFFA69BFF), Color(0xFF7A6BF0)), listOf(Color(0xFF4BE39A), Color(0xFF16B866)), listOf(Color(0xFF5FA2FF), Color(0xFF2F6FE0)))
    Box(Modifier.fillMaxSize().background(Bg.copy(alpha = 0.94f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(RecGreen.copy(alpha = .25f), Color.Transparent), center.copy(y = size.height * .42f), size.minDimension * .6f), size.minDimension * .6f, center.copy(y = size.height * .42f))
            // Zielband reißt in zwei Hälften
            val y = size.height * .44f; val tp = tape.value; val h = 6.dp.toPx()
            if (tp < 1f) for (side in listOf(-1, 1)) {
                rotate(side * 14f * tp, Offset(size.width / 2, y)) {
                    val x0 = if (side < 0) 0f else size.width / 2; val shift = side * size.width * .6f * tp
                    var x = x0; var k = 0
                    while (x < x0 + size.width / 2) {
                        drawRect(if (k % 2 == 0) Color.White.copy(alpha = 1 - tp) else Color(0xFFE8443A).copy(alpha = 1 - tp), Offset(x + shift, y), Size(10.dp.toPx(), h)); x += 10.dp.toPx(); k++
                    }
                }
            }
            if (tick > 0) particles.forEach { p ->
                rotate(Math.toDegrees(p.a.toDouble()).toFloat(), Offset(size.width / 2 + p.x, y + p.y)) {
                    drawRect(p.c, Offset(size.width / 2 + p.x - p.r / 2, y + p.y - p.r / 4), Size(p.r, p.r / 2))
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text(t("Im Ziel!", "Finished!"), color = TextPrimary, fontSize = 46.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold,
                modifier = Modifier.graphicsLayer { val s = 0.6f + 0.4f * big.value; scaleX = s; scaleY = s; alpha = big.value.coerceIn(0f, 1f) })
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                orbs.forEachIndexed { k, o ->
                    Canvas(Modifier.size(58.dp).clip(CircleShape)) {
                        drawCircle(CardBg2)
                        val lvl = size.height * (1 - fills[k] * o.value)
                        drawRect(Brush.verticalGradient(orbCols[k]), Offset(0f, lvl), Size(size.width, size.height - lvl))
                    }
                }
            }
            AnimatedVisibility(hint, enter = fadeIn() + slideInVertically { it / 3 }) {
                Column(Modifier.padding(top = 18.dp).width(280.dp).card().padding(14.dp)) {
                    IconLine(Sym.Idea, t("Tipp: atmeo als Widget", "Tip: atmeo as a widget"), TextPrimary, fontSize = TextSize.Body, iconColor = RecYellow, fontWeight = FontWeight.Bold)
                    Text(t("Schlaf, Bereitschaft und Form gibt's auch auf dem Startbildschirm: lange auf eine freie Stelle drücken → Widgets → atmeo.",
                        "Sleep, readiness and form are on your home screen too: long-press an empty spot → Widgets → atmeo."),
                        color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                    AppButton(onClick = onContinue, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(Corner.Tile),
                        colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText)) { Text(t("Weiter", "Next"), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** Sperrbildschirm der App-Sperre. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Sym.Lock, null, tint = TextSecondary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("atmeo", color = TextPrimary, fontSize = 40.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Text(t("Gesperrt", "Locked"), color = TextSecondary, fontSize = TextSize.Body)
        Spacer(Modifier.height(28.dp))
        AppButton(onClick = onUnlock, shape = RoundedCornerShape(Corner.Card), colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText)) {
            Text(t("Entsperren", "Unlock"), fontWeight = FontWeight.Bold, fontSize = TextSize.Headline, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
    }
}
