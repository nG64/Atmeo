package health.athletedata.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.GpxMatch
import health.athletedata.app.OwnRoute
import health.athletedata.app.RouteBook
import health.athletedata.app.t

/** GPX-Dateien auswählen; atmeo sucht die passenden Einheiten. */
@Composable
internal fun GpxEntry(vm: AppViewModel) {
    val run by vm.gpxImport.collectAsState(); var problem by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.importGpx(it) }
    // Dateimanager kennen den Typ von GPX oft nicht, deshalb ohne Filter
    val choose = { problem = runCatching { pick.launch(arrayOf("*/*")) }.isFailure }
    GpxContent(run, problem, choose, vm::chooseGpx, vm::undoGpx, vm::seenGpx, vm::changeGpx) { x -> vm.openExtra("session:${x.date}|${x.name}") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GpxContent(run: GpxMatch.Import?, problem: Boolean = false, onPick: () -> Unit = {}, onChoose: (GpxMatch.Row, RouteBook.Item) -> Unit = { _, _ -> }, onUndo: (GpxMatch.Row) -> Unit = {}, onDone: () -> Unit = {}, onChange: ((GpxMatch.Row) -> Unit)? = null, onOpen: ((RouteBook.Item) -> Unit)? = null) {
    if (run == null) Row(Modifier.fillMaxWidth().card().clickable(role = Role.Button, onClick = onPick).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Icons.Filled.Map, Teal, 36.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("GPX-Dateien hinzufügen", "Add GPX files"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(if (problem) t("Auf diesem Gerät gibt es keine Dateiauswahl.", "This device has no file picker.") else t("atmeo findet die passende Einheit", "atmeo finds the matching session"), color = if (problem) RecYellow else TextSecondary, fontSize = TextSize.Caption) }
        Chevron()
    } else DarkCard {
        @Composable fun note(s: String, tint: androidx.compose.ui.graphics.Color = TextSecondary) = Text(s, color = tint, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
        @Composable fun name(s: String) = Text(s, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        fun session(x: RouteBook.Item) = "${prettyDate(x.date.toString())} · ${x.km.fmt(1)} km"
        if (run.running && run.rows.isEmpty()) { name(t("Sucht die passenden Einheiten …", "Looking for the matching sessions …")); return@DarkCard }
        run.error?.let { note(it, RecYellow) }
        run.rows.forEachIndexed { i, r ->
            if (i > 0) Spacer(Modifier.height(16.dp))
            name(r.file.title)
            val x = r.item
            when (r.state) {
                GpxMatch.State.ADDED -> { val far = remember(r) { r.file.route?.let { OwnRoute.length(it.points) / 1000 } ?: 0.0 }
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { RouteOutline(remember(r) { r.file.route?.points?.let { p -> OwnRoute.fit(p, x!!.km) ?: p }.orEmpty() }, 60.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) { note(t("Hinzugefügt zu „${x!!.name}“, ${session(x)}", "Added to “${x!!.name}”, ${session(x)}"), RecGreen)
                            if (far > x.km * 1.03) note(t("Die Datei ist länger. atmeo zeigt die Strecke bis Kilometer ${x.km.fmt(1)}.", "The file is longer. atmeo shows the route up to kilometre ${x.km.fmt(1)}.")) } }
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onUndo(r) }, enabled = !run.running) { Text(t("Rückgängig", "Undo"), color = TextSecondary) }
                        onChange?.let { TextButton(onClick = { it(r) }, enabled = !run.running) { Text(t("Andere Einheit", "Other session"), color = TextSecondary) } }
                        onOpen?.let { TextButton(onClick = { it(x!!) }) { Text(t("Öffnen", "Open"), color = TextPrimary, fontWeight = FontWeight.Bold) } } } }
                GpxMatch.State.UNDONE -> note(t("Wieder entfernt.", "Removed again."))
                GpxMatch.State.HAS -> note(t("„${x!!.name}“, ${session(x)}, hat schon eine aufgezeichnete Strecke.", "“${x!!.name}”, ${session(x)}, already has a recorded route."))
                GpxMatch.State.NONE -> note(t("Dazu gibt es keine passende Einheit.", "There is no matching session."), RecYellow)
                GpxMatch.State.BAD -> note(t("In dieser Datei steckt keine Strecke.", "There is no route in this file."), RecYellow)
                GpxMatch.State.FULL -> note(t("Mehr als ${OwnRoute.MAX} eigene Strecken passen nicht. Entferne zuerst eine andere.", "No room for more than ${OwnRoute.MAX} routes of your own. Remove another one first."), RecYellow)
                GpxMatch.State.CHOOSE -> { note(t("Welche Einheit gehört dazu?", "Which session does it belong to?"))
                    r.options.forEach { o -> Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).clickable(enabled = !run.running, role = Role.Button) { onChoose(r, o) }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(o.name, color = TextPrimary, fontSize = TextSize.Body, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(session(o), color = TextSecondary, fontSize = TextSize.Caption) } } } }
            }
        }
        if (!run.running) Row(Modifier.align(Alignment.End)) {
            TextButton(onClick = onPick) { Text(t("Weitere Dateien", "More files"), color = TextSecondary) }
            TextButton(onClick = onDone) { Text(t("Fertig", "Done"), color = RecGreen, fontWeight = FontWeight.Bold) } }
    }
}
