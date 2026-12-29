package health.athletedata.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.Rouvy
import health.athletedata.app.RouvyKit
import health.athletedata.app.Workout
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

private const val PORTAL = "https://riders.rouvy.com"
private const val CONNECT = "https://www.athletedata.health/dashboard/integrations"
private const val INTERVALS = "https://intervals.icu"

/** Radeinheiten nach Rouvy bringen; [arg] = Schlüssel der Einheit oder leer. */
@Composable
internal fun RouvyScreen(vm: AppViewModel, arg: String, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadPlan(); vm.loadPerf() }
    val plan by vm.plan.collectAsState(); val perf by vm.perf.collectAsState(); val auto by vm.rouvyKit.state.collectAsState()
    val ftp = remember(perf) { vm.ftp() }
    val rides = remember(plan, ftp) { (plan as? Load.Ok)?.value?.sessions.orEmpty().filter { Rouvy.offers(it, LocalDate.now(), ftp) }.sortedBy { it.optString("date") } }
    var picked by rememberSaveable { mutableStateOf(arg) }
    ExtraFrame(t("Für Rouvy", "For ROUVY"), onBack) {
        RouvyContent(rides, picked, { picked = it }, ftp, auto, plan is Load.Loading || plan is Load.Idle, LocalDate.now(),
            onAuto = { if (it) vm.rouvyKit.turnOn() else vm.rouvyKit.turnOff() }, onRetry = vm.rouvyKit::retry)
    }
}

@Composable
internal fun RouvyContent(rides: List<JSONObject>, picked: String, onPick: (String) -> Unit, ftp: Double?, auto: RouvyKit.State, loading: Boolean, today: LocalDate,
                          onAuto: (Boolean) -> Unit = {}, onRetry: () -> Unit = {}) {
    val s = rides.firstOrNull { Rouvy.key(it) == picked } ?: rides.firstOrNull()
    if (rides.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        rides.forEach { r -> RideChip(dayLabel(LocalDate.parse(r.optString("date").take(10)), today), r === s) { onPick(Rouvy.key(r)) } }
    }
    if (s == null) DarkCard { RideText(if (loading) t("Dein Plan wird geladen …", "Loading your plan …")
        else t("In den nächsten zwei Wochen steht keine Radeinheit mit Watt-Zielen an.", "There is no ride with power targets in the next two weeks.")) }
    else FileCard(s, ftp)
    AutoCard(auto, rides, onAuto, onRetry)
}

@Composable
private fun FileCard(s: JSONObject, ftp: Double?) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var msg by remember(s) { mutableStateOf<Pair<Boolean, String>?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> if (uri != null) scope.launch {
        msg = runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Rouvy.zwo(s, ftp).toByteArray()) } }; true to t("✓ Gespeichert", "✓ Saved") }
            .getOrElse { false to t("Die Datei ließ sich nicht speichern.", "The file could not be saved.") }
    } }
    DarkCard {
        RideTitle(s.optString("title"))
        RideText(listOfNotNull(prettyDuration(s.optDouble("targetDurationMin").takeIf { !it.isNaN() }), t("Workout-Datei (.zwo)", "Workout file (.zwo)")).joinToString(" · "), Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(12.dp))
        WorkoutGraph(Workout.segments(s), Modifier.fillMaxWidth().height(80.dp))
        Spacer(Modifier.height(14.dp))
        AppButton({ save.launch(Rouvy.fileName(s)) }, Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.FileDownload, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(t("Datei speichern", "Save file"))
        }
        Spacer(Modifier.height(8.dp))
        AppOutlinedButton({ if (runCatching { share(ctx, s, ftp) }.isFailure) msg = false to t("Teilen ging nicht.", "Sharing failed.") }, Modifier.fillMaxWidth()) { Text(t("An ein anderes Gerät schicken", "Send to another device")) }
        msg?.let { (ok, x) -> RideText(x, Modifier.padding(top = 8.dp), color = if (ok) RecGreen else RecRed) }
        Spacer(Modifier.height(14.dp))
        Caps(t("So kommt sie in Rouvy", "How to get it into ROUVY")); Spacer(Modifier.height(4.dp))
        Numbered(1, t("Öffne in der Rouvy-App den Bereich Workouts. Am Computer geht es auch auf riders.rouvy.com.", "Open Workouts in the ROUVY app. On a computer, riders.rouvy.com works too."))
        Numbered(2, t("Tippe bei „Eigenes Workout“ auf „Aus Datei importieren“ (Import from file).", "Under “Add your own workout”, tap “Import from file”."))
        Numbered(3, t("Wähle die gespeicherte Datei und starte das Workout.", "Pick the saved file and start the workout."))
        Spacer(Modifier.height(8.dp))
        val watts = ftp?.let { "${Math.round(it)}\u00a0W" }
        RideHint(if (watts != null) t("Die Watt rechnet Rouvy aus deiner FTP aus. Stell dort dieselbe ein wie bei athletedata: $watts.", "ROUVY works out the watts from your FTP. Set the same one there as in athletedata: $watts.")
            else t("Die Watt rechnet Rouvy aus deiner FTP aus. Stell dort dieselbe ein wie bei athletedata.", "ROUVY works out the watts from your FTP. Set the same one there as in athletedata."))
    }
}

@Composable
private fun AutoCard(a: RouvyKit.State, rides: List<JSONObject>, onAuto: (Boolean) -> Unit, onRetry: () -> Unit) {
    val ctx = LocalContext.current
    fun open(url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    val label = t("Automatisch über Intervals.icu", "Automatic via Intervals.icu")
    DarkCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                RideTitle(label)
                RideText(t("atmeo hält deine Radeinheiten dort im Kalender aktuell. Rouvy holt sich jeden Tag die Einheit von heute.", "atmeo keeps your rides up to date in its calendar. ROUVY picks up today's ride every day."), Modifier.padding(top = 4.dp))
            }
            Switch(a.on, onAuto, enabled = !a.busy || a.on, colors = SwitchDefaults.colors(checkedTrackColor = RecGreen), modifier = Modifier.semantics { contentDescription = label })
        }
        if (a.busy) RideText(t("Wird abgeglichen …", "Syncing …"), Modifier.padding(top = 10.dp))
        if (a.missing) {
            Spacer(Modifier.height(12.dp))
            RideText(t("Intervals.icu ist noch nicht mit athletedata verbunden. Das machst du einmal:", "Intervals.icu isn't connected to athletedata yet. You only do this once:"), color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Numbered(1, t("Leg dir ein kostenloses Konto bei Intervals.icu an.", "Create a free Intervals.icu account.")) { open(INTERVALS) }
            Numbered(2, t("Verbinde Intervals.icu bei athletedata unter Integrationen.", "Connect Intervals.icu in athletedata under Integrations.")) { open(CONNECT) }
            Numbered(3, t("Verbinde Intervals.icu auch in Rouvy: riders.rouvy.com, Profil, verbundene Apps.", "Connect Intervals.icu in ROUVY too: riders.rouvy.com, profile, connected apps.")) { open(PORTAL) }
            AppOutlinedButton(onRetry, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !a.busy) { Text(t("Nochmal prüfen", "Check again")) }
        } else if (a.on) {
            val n = rides.count { Rouvy.key(it) in a.there }
            if (!a.busy && a.at != null) RideText(if (n == 1) t("✓ 1 Radeinheit steht im Kalender", "✓ 1 ride is in the calendar") else t("✓ $n Radeinheiten stehen im Kalender", "✓ $n rides are in the calendar"), Modifier.padding(top = 10.dp), color = RecGreen)
            RideText(t("In Rouvy findest du sie unter Workouts, Meine Sammlungen, Intervals.icu. Dafür muss Intervals.icu auch in Rouvy verbunden sein.", "In ROUVY you find it under Workouts, My Collections, Intervals.icu. For that, Intervals.icu must be connected in ROUVY too."), Modifier.padding(top = 6.dp))
            TextButton({ open(PORTAL) }) { Text(t("Rouvy-Portal öffnen", "Open ROUVY portal"), color = Accent) }
        }
        a.error?.let { e ->
            RideText(e, Modifier.padding(top = 10.dp), color = RecRed)
            TextButton(onRetry, enabled = !a.busy) { Text(t("Nochmal versuchen", "Try again"), color = Accent) }
        }
    }
}

@Composable
private fun Numbered(n: Int, text: String, onOpen: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(24.dp).clip(CircleShape).background(CardBg2), contentAlignment = Alignment.Center) { Text("$n", color = TextPrimary, fontSize = TextSize.Caption, fontFamily = NumberFont) }
    Spacer(Modifier.width(10.dp)); RideText(text, Modifier.weight(1f), color = TextPrimary)
    if (onOpen != null) TextButton(onOpen) { Text(t("Öffnen", "Open"), color = Accent) }
}

private fun share(ctx: Context, s: JSONObject, ftp: Double?) {
    val f = java.io.File(java.io.File(ctx.cacheDir, "share").apply { mkdirs() }, Rouvy.fileName(s)); f.writeText(Rouvy.zwo(s, ftp))
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)
    val send = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, t("Workout-Datei teilen", "Share workout file")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
