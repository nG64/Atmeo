package health.athletedata.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.FlightTiles
import health.athletedata.app.OwnRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Rad oder Lauf ohne eigene Koordinaten: Hier lässt sich eine Strecke aus einer Datei zuordnen. */
internal fun canAddRoute(a: JSONObject?) = a != null && a.num("startLat") == null && health.athletedata.app.WeekShareBuilder.sportKey(a.str("sportType")).let { it == "ride" || it == "run" }

/** Hat die Einheit eine Strecke, aufgezeichnet oder aus einer Datei? */
@Composable
internal fun hasRoute(a: JSONObject?, id: String?): Boolean { val own by OwnRoute.entries.collectAsState(); return a?.num("startLat") != null || OwnRoute.of(id, own) != null }

/** Zeile auf der Detailseite: Strecke hinzufügen, ändern oder entfernen. */
@Composable
fun OwnRouteRow(name: String?, onClick: () -> Unit) {
    DarkCard {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(RecGreen.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Map, null, tint = RecGreen, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (name == null) t("Strecke hinzufügen", "Add a route") else t("Eigene Strecke", "Your own route"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                Text(name ?: t("GPX- oder TCX-Datei, zum Beispiel für den Überflug", "GPX or TCX file, for example for the flyover"), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

/** Zeile mit Fenster für die Detailseite. */
@Composable
internal fun OwnRouteEntry(vm: AppViewModel, a: JSONObject?, id: String?) {
    if (id == null || !canAddRoute(a)) return
    val all by OwnRoute.entries.collectAsState(); var open by remember(id) { mutableStateOf(false) }
    OwnRouteRow(OwnRoute.of(id, all)?.name) { open = true }
    if (open) OwnRouteDialog(vm, a, id) { open = false }
}

/** Datei auswählen und der Einheit zuordnen. */
@Composable
internal fun OwnRouteDialog(vm: AppViewModel, a: JSONObject?, id: String, onDone: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val prefs = remember { health.athletedata.app.appPrefs(ctx) }
    val all by OwnRoute.entries.collectAsState(); val mine = OwnRoute.of(id, all); val km = a?.num("distanceMeters")?.div(1000)?.takeIf { it > 0 }
    var busy by remember { mutableStateOf(false) }; var problem by remember { mutableStateOf<String?>(null) }
    fun take(name: String, pts: List<health.athletedata.app.RouteShape.Point>) {
        val fitted = OwnRoute.fit(pts, km); val long = OwnRoute.length(pts) / 1000
        if (fitted == null) { problem = t("Diese Strecke ist ${long.fmt(1)} km lang, deine Einheit ${km?.fmt(1)} km. Sie passt nicht zusammen.", "This route is ${long.fmt(1)} km long, your session ${km?.fmt(1)} km. They don't match."); return }
        if (!OwnRoute.add(prefs, id, km, name, pts)) { problem = t("Mehr als ${OwnRoute.MAX} eigene Strecken passen nicht. Entferne zuerst eine andere.", "No room for more than ${OwnRoute.MAX} routes of your own. Remove another one first."); return }
        vm.ownRouteChanged(id)
        val extra = if (!FlightTiles.covers(fitted)) t(". Der Überflug geht nur in Deutschland, Karte und 3D überall.", ". The flyover only works in Germany, map and 3D work everywhere.")
            else if (km != null && long > km * 1.03) t(", bis Kilometer ${km.fmt(1)}", ", up to kilometre ${km.fmt(1)}") else ""
        android.widget.Toast.makeText(ctx, t("Strecke hinzugefügt", "Route added") + extra, android.widget.Toast.LENGTH_LONG).show(); onDone()
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { busy = true; problem = null; scope.launch {
        val (file, name) = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use(OwnRoute::read) }.getOrNull() to runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull() }
        busy = false
        if (file == null) problem = t("In dieser Datei steckt keine Strecke. Nimm eine GPX- oder TCX-Datei.", "There is no route in this file. Use a GPX or TCX file.")
        else take(file.name ?: name?.substringBeforeLast('.')?.take(60) ?: t("Strecke", "Route"), file.points)
    } } }
    OwnRouteSheet(mine, all.filter { it !== mine && OwnRoute.fit(it.points, km) != null }.take(5), busy, problem, onDismiss = onDone, onPick = { take(it.name, it.points) }, onRemove = { OwnRoute.remove(prefs, id); vm.ownRouteChanged(id); onDone() }) {
        // Dateimanager kennen den Typ von GPX und TCX oft nicht, deshalb ohne Filter
        runCatching { open.launch(arrayOf("*/*")) }.onFailure { problem = t("Auf diesem Gerät gibt es keine Dateiauswahl.", "This device has no file picker.") }
    }
}

@Composable
internal fun OwnRouteSheet(mine: OwnRoute.Entry?, others: List<OwnRoute.Entry>, busy: Boolean, problem: String?, onDismiss: () -> Unit, onPick: (OwnRoute.Entry) -> Unit, onRemove: () -> Unit, onFile: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = CardBg,
        title = { Text(if (mine == null) t("Strecke hinzufügen", "Add a route") else t("Eigene Strecke", "Your own route"), color = TextPrimary) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            if (mine != null) Text("${mine.name} · ${mine.km.fmt(1)} km", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
            Text(t("Rouvy und andere Indoor-Apps geben keine Koordinaten weiter. Mit einer GPX- oder TCX-Datei bekommt die Einheit trotzdem Karte, 3D und Überflug.", "Rouvy and other indoor apps don't pass on coordinates. With a GPX or TCX file the session still gets a map, 3D and the flyover."), color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp)
            Text(t("In Garmin Connect geht das im Browser: Einheit öffnen, dann über das Zahnrad als GPX exportieren. Die Datei bleibt auf deinem Handy.", "In Garmin Connect this works in the browser: open the activity, then export it as GPX via the gear icon. The file stays on your phone."), color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
            if (others.isNotEmpty()) { Text(t("Schon verwendet", "Used before"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                others.forEach { e -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).clickable(enabled = !busy) { onPick(e) }.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name, color = TextPrimary, fontSize = TextSize.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Text("${e.km.fmt(1)} km", color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(start = 8.dp)) } } }
            problem?.let { Text(it, color = RecYellow, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp)) }
        } },
        confirmButton = { TextButton(onClick = onFile, enabled = !busy) { Text(if (busy) t("Liest …", "Reading …") else if (mine == null) t("Datei wählen", "Choose file") else t("Andere Datei", "Other file"), color = RecGreen, fontWeight = FontWeight.Bold) } },
        dismissButton = { Row { if (mine != null) TextButton(onClick = onRemove, enabled = !busy) { Text(t("Entfernen", "Remove"), color = RecRed) }; TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) } } })
}

/** Hinweis im Teilen-Fenster einer Einheit ohne Strecke. */
@Composable
internal fun OwnRouteHint(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Map, null, tint = RecGreen, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
        Text(t("Überflug und Karte: Strecke hinzufügen", "Flyover and map: add a route"), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}
