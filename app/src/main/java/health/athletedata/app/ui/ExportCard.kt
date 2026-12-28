package health.athletedata.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AllSessions
import health.athletedata.app.AppViewModel
import health.athletedata.app.Export
import health.athletedata.app.Progress
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Alle Einheiten als Tabelle sichern; lädt vorher so weit zurück, wie der Zeitraum es braucht. */
@Composable
fun ExportCard(vm: AppViewModel) {
    val st by vm.allSessions.collectAsState(); LaunchedEffect(Unit) { vm.loadAllSessions() }
    ExportContent(st) { vm.loadAllSessions(more = it) }
}

@Composable
fun ExportContent(st: AllSessions.State, today: LocalDate = LocalDate.now(), onLoad: (more: Boolean) -> Unit) = DarkCard {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var span by remember { mutableIntStateOf(0) }; var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val from = when (span) { 0 -> today.withDayOfYear(1); 1 -> today.minusYears(1).plusDays(1); else -> null }
    val enough = st.oldest != null && (st.done || from != null && !st.oldest.isAfter(from)); val list = remember(st.list, from) { st.list.filter { from == null || it.date.take(10) >= from.toString() } }
    LaunchedEffect(enough, st.oldest, st.loading, st.error) { if (!enough && !st.loading && st.error == null) onLoad(st.oldest != null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> if (uri != null) scope.launch { val n = list.size
        msg = runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Export.csv(list).toByteArray()) } }; true to t("✓ $n Einheiten gesichert", "✓ $n sessions saved") }.getOrElse { false to t("Die Datei ließ sich nicht speichern.", "The file could not be saved.") } } }
    Caps(t("Einheiten als Tabelle", "Sessions as a table"))
    Text(t("Datum, Sportart, Name, Dauer und Kilometer als CSV-Datei, zum Beispiel für Excel. Die Strecke einer einzelnen Einheit sicherst du unten auf ihrer Seite als GPX.", "Date, sport, name, duration and kilometres as a CSV file, for example for Excel. Save the route of a single session as GPX at the bottom of its page."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("${today.year}", t("12 Monate", "12 months"), t("Alles", "Everything")).forEachIndexed { i, l ->
        Text(l, color = if (span == i) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (span == i) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (span == i) TextPrimary else CardBg2).clickable(role = Role.RadioButton) { span = i; msg = null }.semantics { selected = span == i }.padding(horizontal = 14.dp, vertical = 9.dp)) } }
    if (st.error != null && !enough) Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text(st.error, color = RecRed, fontSize = TextSize.Caption, modifier = Modifier.weight(1f)); Text(t("Nochmal", "Retry"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onLoad(st.oldest != null) }.padding(10.dp)) }
    else if (!enough) { Text(t("${list.size} Einheiten bisher, ältere werden geladen …", "${list.size} sessions so far, loading older ones …"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)); LoadingBar() }
    else AppOutlinedButton(onClick = { save.launch("atmeo-${if (span == 2) "alle" else from.toString() + "-bis-" + today}.csv".let { if (health.athletedata.app.I18n.en) it.replace("alle", "all").replace("-bis-", "-to-") else it }) }, enabled = list.isNotEmpty(), shape = RoundedCornerShape(Corner.Tile), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Icon(Icons.Filled.FileDownload, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (list.size == 1) t("1 Einheit speichern", "Save 1 session") else t("${list.size} Einheiten speichern", "Save ${list.size} sessions")) }
    msg?.let { (ok, s) -> Text(s, color = if (ok) RecGreen else RecRed, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 8.dp)) }
}

/** Strecke einer Einheit als GPX sichern; [load] holt sie erst beim Speichern. */
@Composable
fun GpxRow(file: String, load: suspend () -> String?) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }; var busy by remember { mutableStateOf(false) }; var text by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri -> val x = text; if (uri != null && x != null) scope.launch {
        msg = runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(x.toByteArray()) } }; true to t("✓ Gespeichert", "✓ Saved") }.getOrElse { false to t("Die Datei ließ sich nicht speichern.", "The file could not be saved.") } } }
    DarkCard {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable(enabled = !busy, role = Role.Button) { busy = true; msg = null; scope.launch { text = runCatching { load() }.getOrNull(); busy = false; if (text == null) msg = false to t("Die Strecke ließ sich nicht laden.", "The route could not be loaded.") else save.launch(file) } }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.FileDownload, null, tint = TextPrimary, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) { Text(if (busy) t("Strecke wird geladen …", "Loading the route …") else t("Als GPX speichern", "Save as GPX"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                Text(t("Ganze Strecke mit Start und Ziel, Zeit, Höhe, Puls und Leistung", "The whole route including start and finish, time, elevation, heart rate and power"), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp) }
        }
        msg?.let { (ok, s) -> Text(s, color = if (ok) RecGreen else RecRed, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 8.dp)) }
    }
}
