package health.athletedata.app.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Course
import health.athletedata.app.CoursePlan
import health.athletedata.app.Distances
import health.athletedata.app.FlightTiles
import health.athletedata.app.Intervals
import health.athletedata.app.Race
import health.athletedata.app.RaceFuel
import health.athletedata.app.RouteShape
import health.athletedata.app.TriEstimate
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.cos

/** Ein Rennen mit allem, was der Tempoplan braucht. */
class CourseRace(val race: Race, val dist: Distances?, val estimate: TriEstimate.Result?, val fuel: RaceFuel.Plan?) {
    val legs get() = if (dist == null) listOf("ride", "run") else listOfNotNull("ride".takeIf { dist.bikeKm > 0 }, "run".takeIf { dist.runKm > 0 })
    fun legKm(leg: String) = (if (leg == "ride") dist?.bikeKm else dist?.runKm)?.takeIf { it > 0 }
    /** null = Zielzeit oder FTP fehlen. */
    fun plan(leg: String, t: Course.Track): CoursePlan.Plan? {
        val e = estimate ?: return null; val carbs = fuel?.phases?.firstOrNull { it.key == leg }?.carbsPerH ?: 0
        return if (leg == "ride") { val w = e.bikeWatts?.mid ?: return null; CoursePlan.ride(t, legKm(leg), w, e.ftp ?: return null, (e.weightKg ?: 75.0) + 10, carbs) }
        else CoursePlan.run(t, legKm(leg), (e.leg("run")?.time?.mid ?: return null) / e.runKm)
    }
}

private val Orange get() = if (ThemeState.light) Color(0xFFC4561A) else Color(0xFFFF8A3D)
private fun legName(leg: String) = if (leg == "ride") t("Rad", "Bike") else t("Laufen", "Run")

/** Eingang auf der Saison-Seite: die Strecken der kommenden Rennen. */
@Composable
fun CoursesCard(races: List<CourseRace>, onOpen: (Race) -> Unit) {
    val all by Course.entries.collectAsState()
    val list = races.filter { it.legs.isNotEmpty() }.take(4); if (list.isEmpty()) return
    DarkCard {
        Caps(t("Rennstrecke", "Race course"))
        list.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Track))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable(role = Role.Button) { onOpen(r.race) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val tracks = r.legs.mapNotNull { l -> all[Course.key(r.race, l)]?.let { l to it } }
                Column(Modifier.weight(1f)) {
                    Text(r.race.name, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                    Text(if (tracks.isEmpty()) t("GPX laden: Überflug, Höhenprofil und Tempoplan", "Load a GPX: flyover, elevation and pacing plan")
                        else tracks.joinToString(" · ") { (l, x) -> "${legName(l)} ${x.km.fmt(1)} km" + (x.climb?.let { " ↑ ${it.fmt()} m" } ?: "") }, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp)
                }
                tracks.firstOrNull()?.let { (l, x) -> MiniCourse(x, sport(l).color, Modifier.size(44.dp)); Spacer(Modifier.width(8.dp)) }
                Chevron()
            }
        }
    }
}

private fun lay(p: List<RouteShape.Point>, w: Float, h: Float, pad: Float): List<Offset> {
    val k = cos(Math.toRadians(p.map { it.lat }.average())); val x0 = p.minOf { it.lng } * k; val x1 = p.maxOf { it.lng } * k; val y0 = p.minOf { it.lat }; val y1 = p.maxOf { it.lat }
    val s = minOf((w - 2 * pad) / (x1 - x0).coerceAtLeast(1e-9), (h - 2 * pad) / (y1 - y0).coerceAtLeast(1e-9))
    return p.map { Offset((w / 2 + (it.lng * k - (x0 + x1) / 2) * s).toFloat(), (h / 2 - (it.lat - (y0 + y1) / 2) * s).toFloat()) }
}

@Composable
private fun MiniCourse(x: Course.Track, c: Color, modifier: Modifier) = Canvas(modifier) {
    val pts = lay(x.points, size.width, size.height, 3.dp.toPx()); val path = Path().apply { moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y) }
    drawPath(path, c, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Die Rennstrecke: Datei laden, ansehen, abfliegen, Tempo einteilen. */
@Composable
fun CourseScreen(r: CourseRace, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    val ctx = LocalContext.current; val prefs = remember { appPrefs(ctx) }; val scope = rememberCoroutineScope()
    val all by Course.entries.collectAsState(); var leg by rememberSaveable { mutableStateOf(r.legs.firstOrNull { Course.key(r.race, it) in all } ?: r.legs.first()) }
    var busy by remember { mutableStateOf(false) }; var problem by remember { mutableStateOf<String?>(null) }; var flying by remember { mutableStateOf(false) }; var ask by remember { mutableStateOf(false) }
    val key = Course.key(r.race, leg); val track = all[key]
    val plan = remember(track, r, leg) { track?.let { runCatching { r.plan(leg, it) }.getOrNull() } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { busy = true; problem = null; val to = key; scope.launch {
        val got = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { Course.read(it, t("Strecke", "Route")) } }.getOrNull() }
        busy = false; if (got == null) problem = t("In dieser Datei steckt keine Strecke. Nimm eine GPX- oder TCX-Datei.", "There is no route in this file. Use a GPX or TCX file.") else Course.put(prefs, to, got)
    } } }
    fun heights() { val x = track ?: return; busy = true; problem = null; scope.launch {
        val got = withContext(Dispatchers.IO) { runCatching { Course.heights(ctx, x) }.getOrNull() }
        busy = false; if (got == null) problem = t("Die Höhen sind gerade nicht erreichbar.", "The elevation data can't be reached right now.") else Course.put(prefs, key, got) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Rennstrecke", "Race course"), Modifier.weight(1f))
        }
        CourseContent(r, leg, track, plan, busy, problem, onLeg = { leg = it; problem = null }, onFile = { runCatching { open.launch(arrayOf("*/*")) }.onFailure { problem = t("Auf diesem Gerät gibt es keine Dateiauswahl.", "This device has no file picker.") } },
            onFly = { flying = true }, onHeights = { if (FlightTiles.enabled(prefs)) heights() else ask = true }, onRemove = { Course.put(prefs, key, null) })
    }
    if (ask) androidx.compose.material3.AlertDialog(onDismissRequest = { ask = false }, containerColor = CardBg, title = { Text(t("Höhen laden?", "Load elevation?"), color = TextPrimary) },
        text = { Text(t("Die Höhen kommen von Amazon Web Services (USA). Der Server sieht deine IP-Adresse und die ungefähre Gegend der Strecke.", "The elevation comes from Amazon Web Services (USA). The server sees your IP address and the rough area of the course."), color = TextSecondary, fontSize = TextSize.Body) },
        confirmButton = { TextButton(onClick = { ask = false; heights() }) { Text(t("Laden", "Load"), color = Accent, fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton(onClick = { ask = false }) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) } })
    if (flying && track != null) {
        var air by remember { mutableStateOf(FlightTiles.enabled(prefs)) }
        ShareStudioDialog(remember(track, plan, air) { courseShareContent(r, leg, track, plan, air) { air = true; FlightTiles.setEnabled(prefs, true) } }, extraKey = listOf(air), onDismiss = { flying = false }, initialCard = "flight".takeIf { FlightTiles.covers(track.points) } ?: "relief")
    }
}

@Composable
fun CourseContent(r: CourseRace, leg: String, track: Course.Track?, plan: CoursePlan.Plan?, busy: Boolean = false, problem: String? = null, onLeg: (String) -> Unit = {}, onFile: () -> Unit = {}, onFly: () -> Unit = {}, onHeights: () -> Unit = {}, onRemove: () -> Unit = {}, startPick: Int? = null) = CardScroll {
    var pick by remember(track, leg) { mutableStateOf(startPick) }
    if (r.legs.size > 1) Box(Modifier.fullSpan()) { SegmentedTabs(r.legs.map(::legName), r.legs.indexOf(leg).coerceAtLeast(0), { onLeg(r.legs[it]) }) }
    if (track == null) {
        EmptyCard(Icons.Filled.Route, t("Noch keine Strecke", "No course yet"), t("Viele Veranstalter bieten die Strecke als GPX zum Herunterladen an. Lade die Datei hier: Dann kannst du den Kurs abfliegen und bekommst einen Tempoplan.", "Many organisers offer the course as a GPX download. Load the file here to fly over it and get a pacing plan."),
            if (busy) null else t("GPX oder TCX wählen", "Choose GPX or TCX") to onFile)
        if (busy) LoadingBar(); problem?.let { Text(it, color = RecYellow, fontSize = TextSize.Footnote) }
        return@CardScroll
    }
    val laps = Course.laps(track, r.legKm(leg)); val color = sport(leg).color
    DarkCard {
        Text(r.race.name, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
        Text("${legName(leg)} · ${track.name}", color = TextSecondary, fontSize = TextSize.Footnote, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        CourseMap(track, plan, color, pick, Modifier.fillMaxWidth().height(230.dp).padding(vertical = 10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric(t("Strecke", "Distance"), "${(track.km * laps).fmt(1)} km", Modifier.weight(1f), size = 19, sub = if (laps > 1) t("$laps Runden à ${track.km.fmt(1)}", "$laps laps of ${track.km.fmt(1)}") else null)
            Metric(t("Höhenmeter", "Climbing"), track.climb?.let { "${(it * laps).fmt()} m" } ?: "–", Modifier.weight(1f), size = 19)
            Metric(t("Zeit", "Time"), plan?.let { TriEstimate.hm(it.sec) } ?: "–", Modifier.weight(1f), size = 19, sub = if (plan != null) t("geschätzt", "estimated") else null)
        }
        Spacer(Modifier.height(14.dp))
        AppButton(onClick = onFly, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text(if (FlightTiles.covers(track.points)) t("Strecke abfliegen", "Fly the course") else t("Strecke in 3D", "Course in 3D")) }
        if (!FlightTiles.covers(track.points)) Text(t("Luftbilder gibt es nur für Deutschland, 3D und Poster überall.", "Aerial images are only available for Germany, 3D and poster everywhere."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
    }
    if (track.alt != null) DarkCard {
        Caps(if (laps > 1) t("Höhenprofil einer Runde", "Elevation of one lap") else t("Höhenprofil", "Elevation"))
        CourseProfile(track, plan, color, pick, Modifier.fillMaxWidth().height(170.dp).padding(top = 12.dp))
        if (plan != null && plan.feeds.isNotEmpty() && laps == 1) Text(t("Punkte unter dem Profil: hier essen", "Dots below the profile: eat here"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
    } else DarkCard {
        Caps(t("Höhenprofil", "Elevation")); Text(t("Diese Datei enthält keine Höhen. Ohne sie rechnet der Tempoplan flach.", "This file has no elevation. Without it the pacing plan assumes a flat course."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
        AppOutlinedButton(onClick = onHeights, enabled = !busy) { Text(if (busy) t("Lädt …", "Loading …") else t("Höhen ergänzen", "Add elevation")) }
    }
    if (plan == null) DarkCard { Caps(t("Tempoplan", "Pacing plan")); Text(if (leg == "ride") t("Dafür fehlt noch deine FTP oder die Distanz des Rennens. Beides steht auf der Saison-Seite.", "This still needs your FTP or the race distance. You'll find both on the season page.")
        else t("Dafür fehlt noch eine Lauf-Prognose oder die Distanz des Rennens.", "This still needs a run prediction or the race distance."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp)) }
    else {
        DarkCard {
            Caps(if (laps > 1) t("Tempoplan je Runde", "Pacing plan per lap") else t("Tempoplan", "Pacing plan"))
            Text(if (leg == "ride") t("Bergauf etwas mehr, bergab rollen lassen: im Schnitt ${plan.watts} W und ${(plan.km / plan.sec * 3600).fmt(1)} km/h.", "A bit more uphill, roll downhill: ${plan.watts} W and ${(plan.km / plan.sec * 3600).fmt(1)} km/h on average.")
                else t("Gleiche Anstrengung statt gleicher Pace: im Schnitt ${Intervals.pace(plan.pace!!)} /km.", "Even effort instead of even pace: ${Intervals.pace(plan.pace!!)} /km on average."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
            plan.parts.forEachIndexed { i, p -> PartRow(p, i == pick) { pick = if (pick == i) null else i } }
        }
        val rate = r.fuel?.phases?.firstOrNull { it.key == leg }?.carbsPerH ?: 0
        if (plan.feeds.isNotEmpty()) DarkCard {
            Caps(t("Wo du isst", "Where to eat"))
            Text(t("Jeweils ${plan.feeds[0].grams} g Kohlenhydrate, zusammen etwa $rate g pro Stunde. Die Punkte liegen auf flachen Stücken.", "${plan.feeds[0].grams} g of carbs each, about $rate g per hour in total. The points are on flat sections."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.feeds.forEach { f -> Row(Modifier.clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Restaurant, null, tint = Orange, modifier = Modifier.size(13.dp)); Text(" km ${f.km.fmt()}", color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold); Text("  ${TriEstimate.hm(f.sec)}", color = TextSecondary, fontSize = TextSize.Caption) } }
            }
        } else if (leg == "run" && rate > 0) DarkCard { Caps(t("Wo du isst", "Where to eat")); Text(t("Etwa $rate g Kohlenhydrate pro Stunde: an jeder zweiten Verpflegungsstelle ein Gel oder zwei Becher Cola, dazu immer ein paar Schlucke Wasser.", "About $rate g of carbs per hour: a gel or two cups of cola at every other aid station, plus a few sips of water each time."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp)) }
        Text(t("Gerechnet ohne Wind, Kurven und Verkehr. Die Werte sind Richtwerte: Wenn sie sich zu hart anfühlen, nimm Tempo raus.", "Calculated without wind, corners or traffic. Treat the values as a guide: if they feel too hard, back off."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
    problem?.let { Text(it, color = RecYellow, fontSize = TextSize.Footnote) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { AppOutlinedButton(onClick = onFile, enabled = !busy) { Text(t("Andere Datei", "Other file")) }; TextButton(onClick = onRemove) { Text(t("Entfernen", "Remove"), color = RecRed) } }
}

@Composable private fun kindColor(k: CoursePlan.Kind) = when (k) { CoursePlan.Kind.UP -> Orange; CoursePlan.Kind.FLAT -> sport("ride").color; CoursePlan.Kind.DOWN -> LoadBlue }
private fun kindName(k: CoursePlan.Kind) = when (k) { CoursePlan.Kind.UP -> t("Anstieg", "Climb"); CoursePlan.Kind.FLAT -> t("Flach", "Flat"); CoursePlan.Kind.DOWN -> t("Abfahrt", "Descent") }

@Composable
private fun PartRow(p: CoursePlan.Part, on: Boolean, onClick: () -> Unit) {
    val c = kindColor(p.kind)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(if (on) CardBg2 else Color.Transparent).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(when (p.kind) { CoursePlan.Kind.UP -> Icons.AutoMirrored.Filled.TrendingUp; CoursePlan.Kind.FLAT -> Icons.AutoMirrored.Filled.TrendingFlat; CoursePlan.Kind.DOWN -> Icons.AutoMirrored.Filled.TrendingDown }, null, tint = c, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text("km ${p.from.fmt(1)}–${p.to.fmt(1)}", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(kindName(p.kind) + if (p.kind == CoursePlan.Kind.FLAT) "" else " · ${if (p.meters > 0) "+" else "−"}${kotlin.math.abs(p.meters).fmt()} m · ${kotlin.math.abs(p.grade).fmt(1)} %", color = TextSecondary, fontSize = TextSize.Caption)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(p.watts?.let { "$it W" } ?: "${Intervals.pace(p.pace!!)} /km", color = TextPrimary, fontSize = 19.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text((if (p.watts != null) "${p.kmh.fmt()} km/h · " else "") + (if (p.sec >= 3600) "${TriEstimate.hm(p.sec)} h" else "${Math.round(p.sec / 60)} min"), color = TextSecondary, fontSize = TextSize.Caption)
        }
    }
}

/** Strecke von oben, Anstiege und Abfahrten farbig; [pick] hebt einen Abschnitt hervor. */
@Composable
private fun CourseMap(x: Course.Track, plan: CoursePlan.Plan?, base: Color, pick: Int?, modifier: Modifier) {
    val cols = plan?.parts?.map { kindColor(it.kind) }; val back = CardBg; val label = t("Karte der Strecke", "Map of the course"); val ink = TextPrimary
    Canvas(modifier.semantics { contentDescription = label }) {
        val pts = lay(x.points, size.width, size.height, 12.dp.toPx()); val n = pts.lastIndex
        fun line(a: Int, b: Int, c: Color, w: Float) { val p = Path().apply { moveTo(pts[a].x, pts[a].y); for (i in a + 1..b) lineTo(pts[i].x, pts[i].y) }; drawPath(p, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        val w = 3.4.dp.toPx(); val parts = plan?.parts
        if (parts == null || x.alt == null) line(0, n, base, w) else parts.forEachIndexed { i, p -> val a = Math.round(p.from / x.km * n).toInt(); val b = Math.round(p.to / x.km * n).toInt().coerceAtMost(n); if (b > a) line(a, b, cols!![i].copy(alpha = if (pick == null || pick == i) 1f else 0.25f), w) }
        if (parts != null && pick != null) parts.getOrNull(pick)?.let { p -> val a = Math.round(p.from / x.km * n).toInt(); val b = Math.round(p.to / x.km * n).toInt().coerceAtMost(n); if (b > a) line(a, b, cols!![pick], w * 1.8f) }
        listOf(pts.last() to ink.copy(alpha = 0.6f), pts.first() to ink).forEach { (o, c) -> drawCircle(back, 7.dp.toPx(), o); drawCircle(c, 4.5.dp.toPx(), o) }
    }
}

@Composable
private fun CourseProfile(x: Course.Track, plan: CoursePlan.Plan?, base: Color, pick: Int?, modifier: Modifier) {
    val alt = x.alt ?: return; val cols = plan?.parts?.map { kindColor(it.kind) }; val label = t("Höhenprofil von ${alt.min().fmt()} bis ${alt.max().fmt()} m", "Elevation from ${alt.min().fmt()} to ${alt.max().fmt()} m"); val grid = Track; val dim = TextSecondary; val food = Orange
    Canvas(modifier.semantics { contentDescription = label }) {
        val left = 34.dp.toPx(); val right = size.width - 4.dp.toPx(); val top = 6.dp.toPx(); val low = size.height - 30.dp.toPx(); val n = alt.lastIndex
        val span = (alt.max() - alt.min()).coerceAtLeast(40.0); val h0 = alt.min() - span * 0.12; val h1 = h0 + span * 1.2
        fun px(i: Int) = left + (right - left) * i / n
        fun py(h: Double) = (low - (h - h0) / (h1 - h0) * (low - top)).toFloat()
        val text = android.graphics.Paint().apply { isAntiAlias = true; textSize = 11.sp.toPx(); color = dim.toArgb() }; val nc = drawContext.canvas.nativeCanvas
        listOf(alt.min(), (alt.min() + alt.max()) / 2, alt.max()).forEach { h -> drawLine(grid, Offset(left, py(h)), Offset(right, py(h)), 1f); nc.drawText(h.fmt(), 0f, py(h) + 4.dp.toPx(), text) }
        fun part(a: Int, b: Int, c: Color, on: Boolean) { if (b <= a) return
            val p = Path().apply { moveTo(px(a), low); for (i in a..b) lineTo(px(i), py(alt[i])); lineTo(px(b), low); close() }; drawPath(p, c.copy(alpha = if (on) 0.35f else 0.10f))
            val l = Path().apply { moveTo(px(a), py(alt[a])); for (i in a + 1..b) lineTo(px(i), py(alt[i])) }; drawPath(l, c.copy(alpha = if (on) 1f else 0.4f), style = Stroke(2.2.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)) }
        val parts = plan?.parts; if (parts == null) part(0, n, base, true) else parts.forEachIndexed { i, p -> part(Math.round(p.from / x.km * n).toInt(), Math.round(p.to / x.km * n).toInt().coerceAtMost(n), cols!![i], pick == null || pick == i) }
        if (plan != null && plan.laps == 1) plan.feeds.forEach { f -> drawCircle(food, 3.4.dp.toPx(), Offset(left + ((right - left) * f.km / x.km).toFloat(), low + 8.dp.toPx())) }
        val step = listOf(1, 2, 5, 10, 20, 25, 50, 100).first { x.km / it <= 6 || it == 100 }; var k = 0
        while (k < x.km) { val at = left + ((right - left) * k / x.km).toFloat(); val s = if (k == 0) "0" else "$k km"; if (at + text.measureText(s) < size.width) nc.drawText(s, at, size.height - 3.dp.toPx(), text); k += step }
    }
}

/** Teilen-Studio für eine Strecke, die noch vor einem liegt: Überflug, 3D und Poster mit den geplanten Werten; bei Runden eine davon. */
fun courseShareContent(r: CourseRace, leg: String, x: Course.Track, plan: CoursePlan.Plan?, air: Boolean, onAir: () -> Unit): ShareContent {
    val sec = plan?.let { it.sec / it.laps }
    val a = JSONObject().put("sportType", if (leg == "ride") "Ride" else "Run").put("name", r.race.name).put("date", r.race.date.toString()).put("source", "").put("distanceDisplay", String.format(java.util.Locale.US, "%.2f km", x.km)).put("distanceMeters", x.km * 1000)
        .apply { x.climb?.let { put("elevationGainM", it) }; sec?.let { put("elapsedSec", it) }; plan?.watts?.let { put("avgPower", it) } }
    val c = activityShareContent(JSONObject().put("activity", a), x.points, trimM = 0, trace = plan?.trace(x.alt), ftp = r.estimate?.ftp, air = air, onAir = onAir)
    val keep = setOf("flight", "relief", "relief_light", "poster", "poster_light")
    return ShareContent(key = "course", dialogTitle = t("Rennstrecke", "Race course"), title = c.title, stats = c.stats, cardStats = c.cardStats, cards = c.cards.filter { it.key in keep }, overlay = null,
        caption = { t("${r.race.name}: ${x.km.fmt(1)} km, die ich mir schon mal von oben angesehen habe.", "${r.race.name}: ${x.km.fmt(1)} km that I've already checked out from above.") }, trace = c.trace)
}
