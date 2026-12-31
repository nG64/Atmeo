package health.athletedata.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.CourseCompare
import health.athletedata.app.Courses
import health.athletedata.app.Hidden
import health.athletedata.app.IndoorKit
import health.athletedata.app.OwnRoute
import health.athletedata.app.RouteBook
import health.athletedata.app.RouteShape
import health.athletedata.app.WeekShareBuilder
import health.athletedata.app.t
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos

internal const val INDOOR = "indoor"; internal const val GPX = "gpx"; internal const val NEWYEAR = "newyear"

internal val indoorPages: Map<String, ExtraPage> = mapOf(
    INDOOR to { vm, _, back -> IndoorScreen(vm, back) },
    GPX to { vm, _, back -> GpxPage(vm, back) },
    NEWYEAR to { vm, _, back -> NewYearPage(vm, back) },
)

/** Umriss einer Strecke auf ruhigem Grund; leer = gestrichelter Platzhalter mit Plus. */
@Composable
internal fun RouteOutline(points: List<RouteShape.Point>, size: Dp = 46.dp, color: Color = RecGreen) {
    val way = remember(points) { if (points.size < 2) null else { val k = cos(Math.toRadians(points[0].lat)); val some = points.filterIndexed { i, _ -> i % maxOf(1, points.size / 160) == 0 } + points.last()
        val x = some.map { it.lng * k }; val y = some.map { -it.lat }; val z = maxOf(x.max() - x.min(), y.max() - y.min(), 1e-9); val mx = (x.max() + x.min()) / 2; val my = (y.max() + y.min()) / 2
        some.indices.map { Offset(((x[it] - mx) / z).toFloat(), ((y[it] - my) / z).toFloat()) } } }
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).then(if (way == null) Modifier else Modifier.background(color.copy(alpha = 0.10f))), contentAlignment = Alignment.Center) {
        val edge = TextSecondary.copy(alpha = 0.6f)
        Canvas(Modifier.fillMaxSize()) {
            if (way == null) { val w = 1.5.dp.toPx(); drawRoundRect(edge, Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w), CornerRadius(12.dp.toPx()), Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))) }
            else { val m = this.size.minDimension * 0.70f; val p = Path(); way.forEachIndexed { i, o -> val a = center + o * m; if (i == 0) p.moveTo(a.x, a.y) else p.lineTo(a.x, a.y) }
                drawPath(p, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        if (way == null) Icon(Icons.Filled.Add, null, tint = TextSecondary, modifier = Modifier.size(size * 0.45f))
    }
}

// ---------- Indoor-Strecken ----------

@Composable
private fun IndoorScreen(vm: AppViewModel, onBack: () -> Unit) {
    val kit = vm.indoorKit; val s by kit.state.collectAsState(); val hidden by Hidden.entries.collectAsState(); val own by OwnRoute.entries.collectAsState(); val gpx by vm.gpxImport.collectAsState()
    LaunchedEffect(Unit) { kit.load() }
    // Eine Strecke kam dazu oder ging weg, hier oder auf der Seite der Einheit
    var known by remember { mutableStateOf(own) }; LaunchedEffect(own, gpx?.running == true) { if (own !== known && gpx?.running != true) { known = own; kit.refresh() } }
    var adding by remember { mutableStateOf<RouteBook.Item?>(null) }
    adding?.let { x -> OwnRouteDialog(vm, remember(x) { JSONObject().put("distanceMeters", x.km * 1000).put("name", x.name) }, x.id) { adding = null } }
    val fresh by kit.fresh.collectAsState()
    val shown = remember(s, hidden) { s.copy(items = s.items.filterNot { Hidden.isHidden(it.id, it.date.toString(), it.name, hidden) }) }
    ExtraFrame(t("Indoor-Strecken", "Indoor routes"), onBack) {
        IndoorContent(shown, own, gpx = { if (!vm.demo.collectAsState().value) GpxEntry(vm) }, fresh = { if (fresh.isNotEmpty()) CourseCard(fresh, kit::confirm, kit::undo) { vm.openSession(it.date.toString(), it.name) } },
            onRetry = { kit.load(true) }, onAdd = if (vm.demo.collectAsState().value) null else ({ adding = it })) { vm.openSession(it.date.toString(), it.name) }
    }
}
private fun AppViewModel.openSession(date: String, name: String) = openExtra("session:$date|$name")

@Composable
internal fun IndoorContent(s: IndoorKit.State, entries: List<OwnRoute.Entry> = emptyList(), gpx: @Composable () -> Unit = {}, fresh: @Composable () -> Unit = {}, onRetry: () -> Unit = {}, onAdd: ((RouteBook.Item) -> Unit)? = {}, onOpen: (RouteBook.Item) -> Unit = {}) {
    if (s.items.isEmpty()) { if (s.error != null) ErrorState(s.error, onRetry) else if (s.loading) DarkCard { SkeletonLines(5) }
        else EmptyCard(Icons.Filled.DirectionsBike, t("Noch keine Indoor-Einheiten", "No indoor sessions yet"), t("Hier stehen Fahrten und Läufe auf Rolle und Laufband aus den letzten zwölf Monaten.", "Rides and runs on the trainer and treadmill from the last twelve months show up here.")); return }
    val with = s.items.filter { !s.ways[it.id].isNullOrEmpty() }; val without = s.items.filter { s.ways[it.id]?.isEmpty() == true }; val open = s.items.size - with.size - without.size
    fresh()
    DarkCard {
        Text(t("${with.size} von ${s.items.size}", "${with.size} of ${s.items.size}"), color = TextPrimary, fontSize = 28.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Text(if (open > 0) t("Einheiten haben eine Strecke, $open werden noch nachgesehen", "sessions have a route, still checking $open") else t("Einheiten haben eine Strecke", "sessions have a route"), color = TextSecondary, fontSize = TextSize.Footnote)
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) { Box(Modifier.fillMaxWidth(with.size.toFloat() / s.items.size).fillMaxHeight().background(RecGreen)) }
    }
    gpx()
    if (without.isNotEmpty()) RouteList(t("Ohne Strecke", "Without a route"), without, s.ways, onAdd, onOpen)
    val courses = entries.map { e -> e to s.items.filter { it.id in e.ids } }.filter { it.second.isNotEmpty() }
    if (courses.isNotEmpty()) DarkCard {
        Caps(t("Deine Kurse", "Your courses"))
        Text(t("Fährst du einen davon noch einmal, trägt atmeo die Strecke von selbst ein.", "Ride one of them again and atmeo adds the route by itself."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        courses.forEachIndexed { i, (e, l) -> if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
            Line(e.points, e.name, (if (l.size == 1) t("1 Einheit", "1 session") else t("${l.size} Einheiten", "${l.size} sessions")) + " · ${e.km.fmt(1)} km") } }
    if (with.isNotEmpty()) RouteList(t("Mit Strecke", "With a route"), with, s.ways, null, onOpen)
}

/** Bei vielen Einheiten zuerst die neuesten. */
@Composable
private fun RouteList(title: String, list: List<RouteBook.Item>, ways: Map<String, List<RouteShape.Point>>, onAdd: ((RouteBook.Item) -> Unit)?, onOpen: (RouteBook.Item) -> Unit) = DarkCard {
    var all by remember(title) { mutableStateOf(false) }
    Caps(title)
    (if (all) list else list.take(FEW)).forEachIndexed { i, x -> if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
        Line(ways[x.id].orEmpty(), x.name.ifBlank { sport(x.sport).name }, "${prettyDate(x.date.toString())} · ${x.km.fmt(1)} km", onClick = { onOpen(x) }) {
            if (onAdd != null) TextButton(onClick = { onAdd(x) }, colors = ButtonDefaults.textButtonColors(containerColor = CardBg2)) { Text(t("GPX wählen", "Pick GPX"), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold) } else Chevron() } }
    if (list.size > FEW) InlineFold(if (all) t("Weniger anzeigen", "Show less") else t("Alle ${list.size} anzeigen", "Show all ${list.size}"), all) { all = !all }
}
private const val FEW = 8

@Composable
private fun Line(points: List<RouteShape.Point>, name: String, sub: String, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RouteOutline(points); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(sub, color = TextSecondary, fontSize = TextSize.Caption) }
        end() }

/** Eingang zu den Indoor-Strecken. */
@Composable
internal fun IndoorEntry(vm: AppViewModel) = EntryRow(Icons.Filled.DirectionsBike, sport("ride").color, t("Indoor-Strecken", "Indoor routes"), t("Welche Einheiten noch eine Strecke brauchen", "Which sessions still need a route")) { vm.openExtra(INDOOR) }

/** Ergebnis einer Datei, die aus einer anderen App kam. */
@Composable
private fun GpxPage(vm: AppViewModel, onBack: () -> Unit) = ExtraFrame(t("GPX-Dateien", "GPX files"), onBack) {
    if (vm.demo.collectAsState().value) EmptyCard(Icons.Filled.Map, t("Im Demo-Modus geht das nicht", "Not available in demo mode"), t("Melde dich mit deinem athletedata-Konto an, dann findet atmeo die passende Einheit.", "Sign in with your athletedata account and atmeo finds the matching session."))
    else { GpxEntry(vm); IndoorEntry(vm)
        Text(t("Tipp: In Garmin Connect, im Browser oder im Dateimanager kannst du eine GPX-Datei auch direkt mit atmeo teilen.", "Tip: in Garmin Connect, your browser or your file manager you can also share a GPX file straight to atmeo."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp)) }
}

// ---------- Wiedererkannter Kurs ----------

/** Oben auf „Heute“: Neujahr und wiedererkannte Kurse. */
@Composable
internal fun IndoorTodaySlot(vm: AppViewModel) {
    val today = java.time.LocalDate.now(); NewYearSlot(vm, today)
    val fresh by vm.indoorKit.fresh.collectAsState(); LaunchedEffect(today) { vm.indoorKit.look() }
    if (fresh.isNotEmpty()) CourseCard(fresh, vm.indoorKit::confirm, vm.indoorKit::undo) { vm.openSession(it.date.toString(), it.name) }
}

@Composable
internal fun CourseCard(list: List<Courses.Fresh>, onOk: () -> Unit, onUndo: (Courses.Fresh) -> Unit, points: (Courses.Fresh) -> List<RouteShape.Point> = { OwnRoute.route(it.id).orEmpty() }, onOpen: (Courses.Fresh) -> Unit) = DarkCard {
    Caps(if (list.size == 1) t("Strecke erkannt", "Route recognised") else t("${list.size} Strecken erkannt", "${list.size} routes recognised"), color = RecGreen)
    list.take(3).forEach { f -> Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(Corner.Tile)).clickable(role = Role.Button) { onOpen(f) }, verticalAlignment = Alignment.CenterVertically) {
        RouteOutline(remember(f) { points(f) }, if (list.size == 1) 76.dp else 52.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(f.course, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${prettyDate(f.date.toString())} · ${f.km.fmt(1)} km", color = TextSecondary, fontSize = TextSize.Caption)
            if (f.cut) Text(t("Strecke bis Kilometer ${f.km.fmt(1)}", "Route up to kilometre ${f.km.fmt(1)}"), color = TextSecondary, fontSize = TextSize.Caption) }
        if (list.size > 1) TextButton(onClick = { onUndo(f) }) { Text(t("Rückgängig", "Undo"), color = TextSecondary) } } }
    if (list.size > 3) Text(t("und ${list.size - 3} weitere", "and ${list.size - 3} more"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        AppButton(onOk, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) { Text(t("Passt", "Looks right"), fontWeight = FontWeight.Bold) }
        if (list.size == 1) TextButton(onClick = { onUndo(list[0]) }) { Text(t("Rückgängig", "Undo"), color = TextSecondary) } }
}

// ---------- Gleicher Kurs, neuer Versuch ----------

/** Auf der Seite einer Einheit, deren Kurs man schon einmal gefahren ist. */
@Composable
internal fun CourseCompareSlot(vm: AppViewModel, a: JSONObject?, id: String?, onOverlay: ((String) -> Unit)?) {
    if (a == null || id == null) return
    val own by OwnRoute.entries.collectAsState(); val all by vm.indoorKit.compare.collectAsState()
    LaunchedEffect(id, own) { vm.indoorKit.loadCompare(a, id) }
    if (OwnRoute.of(id, own) != null) all[id]?.let { c -> CourseCompareCard(c, WeekShareBuilder.sportKey(a.str("sportType")) == "run", onOverlay?.let { go -> { go("${c.then}|${c.thenName}") } }) }
}

@Composable
internal fun CourseCompareCard(c: CourseCompare, run: Boolean = false, onOverlay: (() -> Unit)? = null) = DarkCard {
    fun span(sec: Double) = abs(sec).let { if (it < 60) "${Math.round(it)} s" else if (it < 600) "%d:%02d min".format(it.toInt() / 60, it.toInt() % 60) else "${Math.round(it / 60)} min" }
    fun clock(sec: Double) = Math.round(sec).toInt().let { if (it >= 3600) "%d:%02d h".format(it / 3600, it % 3600 / 60) else "%d:%02d".format(it / 60, it % 60) }
    val same = abs(c.gain) < 10
    Caps(t("Gleicher Kurs", "Same course"))
    Text(c.course, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    Text(if (c.whole) t("Zuletzt am ${prettyDate(c.then.toString())}", "Last time on ${prettyDate(c.then.toString())}") else t("Auf den ersten ${c.km.fmt(1)} km", "Over the first ${c.km.fmt(1)} km"), color = TextSecondary, fontSize = TextSize.Caption)
    Text(if (same) t("Genauso schnell", "Just as fast") else if (c.gain > 0) t("${span(c.gain)} schneller", "${span(c.gain)} faster") else t("${span(c.gain)} langsamer", "${span(c.gain)} slower"),
        color = if (same) TextPrimary else if (c.gain > 0) RecGreen else RecYellow, fontSize = 26.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
    c.hr?.let { (x, y) -> val d = Math.round(y - x).toInt(); if (abs(d) >= 2) Text(if (d < 0) t("bei ${-d} Schlägen weniger Puls", "at a heart rate ${-d} beats lower") else t("bei $d Schlägen mehr Puls", "at a heart rate $d beats higher"), color = TextSecondary, fontSize = TextSize.Footnote) }
    Spacer(Modifier.height(12.dp))
    @Composable fun row(label: String, a: String, b: String, d: String, head: Boolean = false, tint: Color = TextSecondary) { if (!head) HorizontalDivider(color = Track, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().padding(vertical = if (head) 4.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            @Composable fun cell(s: String, col: Color, w: Float = 1f) = Text(s, color = col, fontSize = if (head) TextSize.Label else TextSize.Body, fontFamily = if (head) null else NumberFont, fontWeight = if (head) null else FontWeight.Bold, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(w))
            cell(a, TextSecondary); cell(b, if (head) TextSecondary else TextPrimary); cell(d, tint, 0.9f) } }
    fun sign(v: Double) = (if (Math.round(v) > 0) "+" else if (Math.round(v) < 0) "−" else "±") + abs(Math.round(v))
    row("", c.then.format(java.time.format.DateTimeFormatter.ofPattern(t("d. MMM", "d MMM"), health.athletedata.app.I18n.locale)), t("Diese", "This one"), "", head = true)
    row(t("Zeit", "Time"), clock(c.seconds.first), clock(c.seconds.second), (if (same) "±" else if (c.gain > 0) "−" else "+") + clock(abs(c.gain)).removeSuffix(" h"), tint = if (same) TextSecondary else if (c.gain > 0) RecGreen else RecYellow)
    c.watts?.let { (x, y) -> row(t("Leistung", "Power"), "${Math.round(x)} W", "${Math.round(y)} W", sign(y - x) + " W") }
    c.hr?.let { (x, y) -> row(t("Puls", "Heart rate"), "${Math.round(x)}", "${Math.round(y)}", sign(y - x)) }
    if (!run) c.lines?.let { (old, new) -> val top = (old + new).filterNotNull().maxOrNull() ?: 1.0; val low = (old + new).filterNotNull().minOrNull() ?: 0.0
        val grey = TextSecondary.copy(alpha = 0.55f); val hot = RecGreen
        Canvas(Modifier.fillMaxWidth().padding(top = 14.dp).height(86.dp).semantics { contentDescription = t("Leistung über die Strecke, beide Fahrten", "Power over the course, both rides") }) {
            fun line(v: List<Double?>, col: Color, w: Float) { val p = Path(); var on = false; v.forEachIndexed { i, y -> if (y == null) { on = false; return@forEachIndexed }; val px = size.width * i / (v.size - 1); val py = size.height * (0.96f - 0.9f * ((y - low) / (top - low).coerceAtLeast(1.0)).toFloat()); if (on) p.lineTo(px, py) else p.moveTo(px, py); on = true }
                drawPath(p, col, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            line(old, grey, 1.8.dp.toPx()); line(new, hot, 2.4.dp.toPx()) }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { @Composable fun key(col: Color, s: String) { Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(col)); Text(s, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(start = 6.dp, end = 14.dp)) }
            key(hot, t("Diese", "This one")); key(grey, t("Früher", "Before")); Text(t("Leistung", "Power"), color = TextSecondary, fontSize = TextSize.Caption) } }
    onOverlay?.let { AppOutlinedButton(onClick = it, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text(t("Übereinanderlegen und teilen", "Overlay and share"), color = TextPrimary, maxLines = 1) } }
}
