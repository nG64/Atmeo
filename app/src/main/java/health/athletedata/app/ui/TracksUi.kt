package health.athletedata.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Tracks
import health.athletedata.app.t

private const val EXPORT_PAGE = "https://www.garmin.com/account/datamanagement/exportdata/"

/** Unter „Alle Strecken“: ältere Strecken aus dem Garmin-Export ergänzen. Erscheint nur, wenn welche fehlen oder gerade eingelesen wird. */
@Composable
internal fun TracksEntry(vm: AppViewModel, missing: Int) {
    val run by vm.trackImport.collectAsState(); var open by remember { mutableStateOf(false) }
    if (missing == 0 && run == null) return
    if (open || run != null) TracksCard(vm) else TracksRow { open = true }
}

@Composable
internal fun TracksRow(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().card().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Icons.Filled.Map, RecGreen, 36.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Ältere Strecken ergänzen", "Add older routes"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(t("Aus deinem Garmin-Export", "From your Garmin export"), color = TextSecondary, fontSize = TextSize.Caption) }
        Chevron()
    }
}

@Composable
internal fun TracksCard(vm: AppViewModel) {
    val ctx = LocalContext.current; val run by vm.trackImport.collectAsState(); val stored by Tracks.entries.collectAsState(); var problem by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.importTracks(it) }
    TracksContent(run, stored.size, problem, onPick = { problem = null; runCatching { pick.launch(arrayOf("*/*")) }.onFailure { problem = t("Auf diesem Gerät gibt es keine Dateiauswahl.", "This device has no file picker.") } },
        onPage = { problem = null; runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(EXPORT_PAGE))) }.onFailure { problem = t("Auf diesem Gerät gibt es keinen Browser.", "This device has no browser.") } },
        onCancel = vm::cancelTracks, onDone = vm::seenTracks, onClear = vm::clearTracks)
}

@Composable
internal fun TracksContent(run: AppViewModel.TrackImport?, stored: Int, problem: String?, onPick: () -> Unit = {}, onPage: () -> Unit = {}, onCancel: () -> Unit = {}, onDone: () -> Unit = {}, onClear: () -> Unit = {}) = DarkCard {
    fun routes(n: Int) = if (n == 1) t("1 Strecke", "1 route") else t("$n Strecken", "$n routes")
    val done = run?.result; var asking by remember { mutableStateOf(false) }
    @Composable fun note(s: String, top: Int = 6) = Text(s, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = top.dp))
    @Composable fun title(s: String) = Text(s, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
    @Composable fun step(n: Int, s: String) = Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(CardBg2), contentAlignment = Alignment.Center) { Text("$n", color = TextPrimary, fontSize = TextSize.Caption, fontWeight = FontWeight.Bold) }
        Text(s, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.padding(start = 10.dp, top = 1.dp)) }
    if (run?.running == true) {
        title(t("Liest deinen Export …", "Reading your export …")); note(if (run.found == 0) t("Strecken werden gesucht", "Looking for routes") else t("${routes(run.found)} gefunden", "${routes(run.found)} found"))
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(4.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) { run.share?.let { Box(Modifier.fillMaxWidth(it).height(4.dp).background(RecGreen)) } }
        note(t("Das kann ein paar Minuten dauern. Lass die App so lange offen.", "This can take a few minutes. Keep the app open until it's done."), 10)
        TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
        return@DarkCard
    }
    if (done != null) {
        title(when { done.added > 0 -> t("${routes(done.added)} ergänzt", "${routes(done.added)} added"); done.found > 0 -> t("Alles schon da", "Already up to date"); else -> t("Keine Strecken gefunden", "No routes found") })
        note(when { done.added > 0 -> t("Einheiten ohne eigene Aufzeichnung bei athletedata zeigen jetzt diese Strecken, auch bei Karte und Überflug.", "Sessions without a recording at athletedata now show these routes, on the map and in the flyover too.")
            done.found > 0 -> t("Diese Strecken waren schon gespeichert.", "These routes were already stored.")
            done.files > 0 -> t("In den Dateien stecken keine Einheiten mit GPS.", "The files contain no sessions with GPS.")
            else -> t("Nimm die ZIP-Datei von Garmin so, wie sie ist. Einzelne FIT-Dateien gehen auch.", "Use the ZIP file from Garmin as it is. Single FIT files work too.") })
        if (done.broken) note(t("Ein Teil der Datei ließ sich nicht lesen. Lade sie am besten noch einmal herunter.", "Part of the file couldn't be read. It's best to download it again."))
        TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) { Text("OK", color = RecGreen, fontWeight = FontWeight.Bold) }
        return@DarkCard
    }
    title(if (stored > 0) t("${routes(stored)} gespeichert", "${routes(stored)} stored") else t("Ältere Strecken ergänzen", "Add older routes"))
    note(t("athletedata speichert Strecken erst ab der Verbindung mit Garmin. In deinem Garmin-Export stecken auch die früheren.", "athletedata only stores routes once Garmin is connected. Your Garmin export has the earlier ones too."))
    step(1, t("Bei Garmin „Deine Daten exportieren“ anfordern.", "Request “Export Your Data” from Garmin."))
    step(2, t("Garmin schickt dir einen Link per E-Mail, oft erst nach ein bis zwei Tagen.", "Garmin emails you a link, often only after a day or two."))
    step(3, t("ZIP-Datei herunterladen und hier auswählen. Entpacken ist nicht nötig.", "Download the ZIP file and choose it here. No need to unzip it."))
    AppButton(onClick = onPick, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(t("ZIP-Datei auswählen", "Choose ZIP file"), fontWeight = FontWeight.Bold) }
    AppOutlinedButton(onClick = onPage, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(t("Export bei Garmin anfordern", "Request export from Garmin"), color = TextPrimary) }
    problem?.let { Text(it, color = RecYellow, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 8.dp)) }
    note(t("Die Datei bleibt auf deinem Handy. atmeo speichert daraus nur Strecke, Puls, Leistung, Tempo und Höhe.", "The file stays on your phone. atmeo only stores route, heart rate, power, speed and altitude from it."), 10)
    if (stored > 0) TextButton(onClick = { if (asking) { asking = false; onClear() } else asking = true }, modifier = Modifier.align(Alignment.End)) { Text(if (asking) t("Wirklich löschen?", "Really delete?") else t("Gespeicherte Strecken löschen", "Delete stored routes"), color = RecRed) }
}
