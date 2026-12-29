package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import health.athletedata.app.*

@Composable
internal fun SegmentRow(title: String, sub: String, value: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body)
            Text(sub, color = TextSecondary, fontSize = TextSize.Caption)
        }
        Text(value, color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp)); Chevron()
    }

/** Strecke mit hervorgehobenem Stück zwischen den Anteilen [from] und [to] der Länge. */
@Composable
private fun SegmentMap(points: List<RouteShape.Point>, from: Float, to: Float) {
    val base = TextSecondary.copy(alpha = 0.45f); val mark = Teal; val end = TextPrimary; val hole = CardBg
    val label = t("Strecke mit markiertem Abschnitt", "Route with marked segment")
    val cum = remember(points) { Segments.cum(points) }
    Canvas(Modifier.fillMaxWidth().height(220.dp).semantics { contentDescription = label }) {
        val xy = RouteShape.project(points, size.width, size.height, 12.dp.toPx()).map { Offset(it.first, it.second) }
        if (xy.size < 2) return@Canvas
        fun path(l: List<Offset>) = Path().apply { moveTo(l[0].x, l[0].y); l.drop(1).forEach { lineTo(it.x, it.y) } }
        drawPath(path(xy), base, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        val part = xy.indices.filter { cum[it] >= cum.last() * from && cum[it] <= cum.last() * to }.map { xy[it] }
        if (part.size < 2) return@Canvas
        drawPath(path(part), mark, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(mark, 7.dp.toPx(), part.first()); drawCircle(hole, 3.dp.toPx(), part.first())
        drawCircle(end, 7.dp.toPx(), part.last()); drawCircle(mark, 3.5.dp.toPx(), part.last())
    }
}

private val privacy get() = t("Nur für dich auf diesem Handy. Nichts wird veröffentlicht.", "Only for you on this phone. Nothing gets published.")

@Composable
internal fun SegmentsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val list by vm.rideKit.segments.collectAsState()
    SegmentsContent(list, onBack) { vm.openExtra("segment:$it") }
}

@Composable
internal fun SegmentsContent(list: List<Segments.Segment>, onBack: () -> Unit, onOpen: (String) -> Unit) = ExtraFrame(t("Eigene Abschnitte", "My segments"), onBack) {
    DarkCard {
        if (list.isEmpty()) RideText(t("Noch keine Abschnitte. Öffne eine Fahrt oder einen Lauf mit GPS und tippe auf „Abschnitt markieren“.", "No segments yet. Open a ride or run with GPS and tap “Mark a segment”."))
        list.forEach { s ->
            SegmentRow(s.name, "${if (s.sport == "run") t("Laufen", "Run") else t("Rad", "Bike")} · ${s.km.fmt(1)} km · ${s.tries.size} ${if (s.tries.size == 1) t("Versuch", "attempt") else t("Versuche", "attempts")}",
                s.best?.let { Segments.clock(it.seconds) } ?: "–") { onOpen(s.id) }
        }
    }
    RideText(privacy)
}

@Composable
internal fun SegmentScreen(vm: AppViewModel, id: String, onBack: () -> Unit) {
    val list by vm.rideKit.segments.collectAsState(); val search by vm.rideKit.search.collectAsState()
    val s = list.firstOrNull { it.id == id }
    if (s == null) ExtraFrame(t("Abschnitt", "Segment"), onBack) { DarkCard { RideText(t("Diesen Abschnitt gibt es nicht mehr.", "This segment no longer exists.")) } }
    else SegmentContent(s, search?.takeIf { it.segment == id }, onBack, onSearch = { vm.rideKit.searchOld(id) }, onCancel = { vm.rideKit.cancelSearch() },
        onRename = { vm.rideKit.renameSegment(id, it) }, onDelete = { vm.rideKit.deleteSegment(id); onBack() })
}

@Composable
internal fun SegmentContent(s: Segments.Segment, search: RideKit.Search?, onBack: () -> Unit, onSearch: () -> Unit = {}, onCancel: () -> Unit = {},
                            onRename: (String) -> Unit = {}, onDelete: () -> Unit = {}) = ExtraFrame(t("Abschnitt", "Segment"), onBack) {
    var rename by rememberSaveable { mutableStateOf(false) }; var delete by rememberSaveable { mutableStateOf(false) }
    DarkCard {
        RideTitle(s.name)
        Spacer(Modifier.height(10.dp))
        SegmentMap(s.points, 0f, 1f)
        Spacer(Modifier.height(8.dp))
        RideText("${s.km.fmt(1)} km")
    }
    DarkCard {
        Caps(t("Deine Zeiten", "Your times"))
        val best = s.best
        if (best == null) RideText(t("Noch keine Zeit.", "No time yet."), Modifier.padding(top = 8.dp))
        else {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                RideNumber(Segments.clock(best.seconds), size = 40.sp2)
                RideText(t("Bestzeit", "Best time"), Modifier.padding(start = 8.dp, bottom = 8.dp))
            }
            val last = s.tries.takeLast(12)
            if (last.size > 1) {
                val color = Teal; val mark = TextPrimary
                val label = t("Verlauf deiner Zeiten, tiefer ist schneller", "Your times over time, lower is faster")
                Canvas(Modifier.fillMaxWidth().height(80.dp).padding(6.dp).semantics { contentDescription = label }) {
                    val lo = last.minOf { it.seconds }; val span = (last.maxOf { it.seconds } - lo).coerceAtLeast(1).toFloat()
                    val pts = last.mapIndexed { i, v -> Offset(size.width * i / (last.size - 1), size.height * (1f - (v.seconds - lo) / span)) }
                    for (i in 1 until pts.size) drawLine(color, pts[i - 1], pts[i], 2.dp.toPx(), StrokeCap.Round)
                    pts.forEachIndexed { i, q -> val top = last[i] == best; drawCircle(if (top) mark else color, (if (top) 5 else 3).dp.toPx(), q) }
                }
                RideText(t("${s.tries.size} Versuche · tiefer = schneller", "${s.tries.size} attempts · lower = faster"), Modifier.padding(vertical = 6.dp))
            }
            s.tries.takeLast(6).reversed().forEach { x ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(prettyDate(x.date), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    Text(Segments.clock(x.seconds), color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Box(Modifier.width(96.dp), contentAlignment = Alignment.CenterEnd) {
                        if (x == best) Pill(t("Bestzeit", "Best"), Teal) else RideText(Segments.diff(x.seconds - best.seconds))
                    }
                }
            }
        }
    }
    DarkCard {
        if (search?.running == true) {
            RideText(if (search.total == 0) t("Einheiten werden gesucht …", "Looking for sessions …") else t("${search.done} von ${search.total} geprüft · ${search.found} Treffer", "${search.done} of ${search.total} checked · ${search.found} hits"), color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            ProgressBar(if (search.total == 0) 0f else search.done.toFloat() / search.total, Teal, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            AppOutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(t("Abbrechen", "Cancel")) }
        } else {
            if (search != null) RideText(if (search.error) t("Das Laden ging nicht. Versuch es später noch einmal.", "Loading failed. Try again later.")
                else t("${search.done} von ${search.total} Einheiten geprüft, ${search.found} mit diesem Abschnitt.", "${search.done} of ${search.total} sessions checked, ${search.found} with this segment."), Modifier.padding(bottom = 10.dp))
            AppButton(onClick = onSearch, modifier = Modifier.fillMaxWidth()) { Text(t("Frühere Einheiten durchsuchen", "Search earlier sessions")) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AppOutlinedButton(onClick = { rename = true }, modifier = Modifier.weight(1f)) { Text(t("Umbenennen", "Rename")) }
        AppOutlinedButton(onClick = { delete = true }, modifier = Modifier.weight(1f)) { Text(t("Löschen", "Delete")) }
    }
    if (rename) {
        var name by remember { mutableStateOf(s.name) }
        AlertDialog(onDismissRequest = { rename = false }, containerColor = CardBg, title = { Text(t("Abschnitt umbenennen", "Rename segment"), color = TextPrimary) },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(onClick = { rename = false; onRename(name) }) { Text(t("Speichern", "Save")) } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text(t("Abbrechen", "Cancel")) } })
    }
    if (delete) AlertDialog(onDismissRequest = { delete = false }, containerColor = CardBg, title = { Text(t("Abschnitt löschen?", "Delete segment?"), color = TextPrimary) },
        text = { Text(t("„${s.name}“ und seine Zeiten werden entfernt.", "“${s.name}” and its times will be removed."), color = TextSecondary) },
        confirmButton = { TextButton(onClick = { delete = false; onDelete() }) { Text(t("Ja, löschen", "Yes, delete"), color = RecRed) } },
        dismissButton = { TextButton(onClick = { delete = false }) { Text(t("Abbrechen", "Cancel")) } })
}

private val Int.sp2 get() = androidx.compose.ui.unit.TextUnit(toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

/** Neuer Abschnitt aus einer Einheit; [arg] = „activityId|source“. */
@Composable
internal fun NewSegmentScreen(vm: AppViewModel, arg: String, onBack: () -> Unit) {
    val id = arg.substringBefore("|"); val source = arg.substringAfter("|", "")
    val tracks by vm.rideKit.tracks.collectAsState()
    var meta by remember { mutableStateOf<Pair<String, String>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(arg) {
        val a = runCatching { vm.detailOf(id, source.ifBlank { null }).optJSONObject("activity") }.getOrNull()
        val sport = a?.let { health.athletedata.app.WeekShareBuilder.sportKey(it.optString("sportType")) }
        if (sport != null) meta = sport to a.optString("date").take(10)
        if (vm.rideKit.track(id, source, Units.seconds(a)) == null || sport == null) failed = true
    }
    val track = tracks[id]; val m = meta
    if (track != null && m != null && track.points.size > 1) NewSegmentContent(track.points, onBack) { name, pts, km ->
        val sid = "s${System.currentTimeMillis()}"
        val first = Segments.time(track.fixes, pts)?.let { listOf(Segments.Try(m.second, id, Math.round(it).toInt())) }.orEmpty()
        vm.rideKit.addSegment(Segments.Segment(sid, name, m.first, pts, km, first))
        onBack(); vm.openExtra("segment:$sid")
    } else ExtraFrame(t("Neuer Abschnitt", "New segment"), onBack) {
        DarkCard { RideText(if (failed || track != null && m != null) t("Zu dieser Einheit ist keine GPS-Strecke zu bekommen.", "There is no GPS route for this session.") else t("Strecke wird geladen …", "Loading route …")) }
    }
}

@Composable
internal fun NewSegmentContent(points: List<RouteShape.Point>, onBack: () -> Unit, onSave: (String, List<RouteShape.Point>, Double) -> Unit) = ExtraFrame(t("Neuer Abschnitt", "New segment"), onBack) {
    var a by rememberSaveable { mutableStateOf(0.3f) }; var b by rememberSaveable { mutableStateOf(0.6f) }
    var name by rememberSaveable { mutableStateOf("") }
    val total = remember(points) { Segments.cum(points).last() }
    val len = total * (b - a)
    DarkCard {
        SegmentMap(points, a, b)
        Spacer(Modifier.height(8.dp))
        val label = t("Start und Ende wählen", "Choose start and end")
        RangeSlider(a..b, { a = it.start; b = it.endInclusive }, modifier = Modifier.semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = Teal, activeTrackColor = Teal, inactiveTrackColor = Track))
        RideText(t("Start bei km ${(total * a / 1000).fmt(1)} · Ende bei km ${(total * b / 1000).fmt(1)} · ${(len / 1000).fmt(2)} km", "Start at km ${(total * a / 1000).fmt(1)} · end at km ${(total * b / 1000).fmt(1)} · ${(len / 1000).fmt(2)} km"), color = TextPrimary)
        if (len < 300) RideText(t("Mindestens 300 m.", "At least 300 m."), color = RecYellow)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text(t("Name des Abschnitts", "Segment name")) }, modifier = Modifier.fillMaxWidth())
    }
    AppButton(onClick = { val pts = Segments.cut(points, total * a, total * b); onSave(name.trim(), pts, Segments.cum(pts).last() / 1000) }, enabled = len >= 300 && name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text(t("Abschnitt speichern", "Save segment"))
    }
    RideText(privacy)
}
