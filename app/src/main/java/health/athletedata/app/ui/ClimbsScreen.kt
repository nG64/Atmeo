package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.*
import org.json.JSONObject

/** Anstiege und getroffene eigene Abschnitte in einer erledigten Einheit (Rad und Lauf draußen). */
@Composable
internal fun RideActivityCards(vm: AppViewModel, json: JSONObject) {
    val a = json.optJSONObject("activity") ?: return
    val sport = WeekShareBuilder.sportKey(a.optString("sportType")).takeIf { it == "ride" || it == "run" } ?: return
    if (GarminRow.outdoor(JSONObject().put("sport", a.optString("sportType")).put("activityName", a.optString("name"))) == null) return
    val source = a.optString("source")
    if (source.lowercase() in setOf("rouvy", "zwift", "mywhoosh")) return
    val id = a.optString("sourceActivityId").ifBlank { a.optString("id") }.ifBlank { return }
    val tracks by vm.rideKit.tracks.collectAsState()
    val track = tracks[id]
    val season by vm.season.collectAsState()
    val segments by vm.rideKit.segments.collectAsState()
    LaunchedEffect(id) { vm.loadSeason(); vm.rideKit.track(id, source, Units.seconds(a)) }
    val d = track?.ride
    val weight = remember(season) { vm.rideKit.weight() }
    val climbs = remember(d, weight) { d?.let { Climbs.find(it, sport == "run", weight) }.orEmpty() }
    if (d != null && climbs.isNotEmpty()) ClimbsContent(remember(d) { Climbs.profile(d) }, d, climbs)

    if (track == null || track.points.size < 2) return
    var hits by remember(id) { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    LaunchedEffect(track, segments.size) { hits = vm.rideKit.check(sport, id, a.optString("date").take(10), track) }
    val shown = hits.mapNotNull { (sid, sec) -> segments.firstOrNull { it.id == sid }?.let { it to sec } }
    if (shown.isNotEmpty()) SegmentHitsContent(shown) { vm.openExtra("segment:$it") }
    EntryRow(Icons.Filled.Flag, Teal, t("Abschnitt markieren", "Mark a segment"), t("Ein Stück dieser Strecke wiedererkennen", "Recognise a stretch of this route")) { vm.openExtra("newsegment:$id|$source") }
}

@Composable
internal fun SegmentHitsContent(hits: List<Pair<Segments.Segment, Int>>, onOpen: (String) -> Unit) = DarkCard {
    Caps(t("Deine Abschnitte", "Your segments"))
    hits.forEach { (s, sec) ->
        val gap = sec - (s.best?.seconds ?: sec)
        SegmentRow(s.name, if (s.tries.size < 2) t("Erster Versuch", "First attempt") else if (gap <= 0) t("Deine Bestzeit", "Your best time") else t("${Segments.diff(gap)} zur Bestzeit", "${Segments.diff(gap)} off your best"),
            Segments.clock(sec)) { onOpen(s.id) }
    }
}

private fun steep(avg: Double) = ((avg - 3) / 6).toFloat().coerceIn(0f, 1f)

/** Höhenprofil mit farbigen Anstiegen und Liste; [profile] liegt alle 50 m vor. */
@Composable
internal fun ClimbsContent(profile: List<Double>, d: RideStream.Data, climbs: List<Climbs.Climb>) {
    var all by rememberSaveable { mutableStateOf(false) }
    val start = remember(d) { d.km.indices.first { d.km[it] != null && d.alt[it] != null }.let { d.km[it]!! } }
    DarkCard {
        Caps(t("Anstiege", "Climbs"))
        Spacer(Modifier.height(10.dp))
        val track = Track; val yellow = RecYellow; val red = RecRed
        val label = t("Höhenprofil mit ${climbs.size} markierten Anstiegen", "Elevation profile with ${climbs.size} climbs marked")
        Canvas(Modifier.fillMaxWidth().height(130.dp).semantics { contentDescription = label }) {
            val lo = profile.min(); val span = (profile.max() - lo).coerceAtLeast(40.0); val n = profile.lastIndex
            fun p(i: Int) = Offset(size.width * i / n, size.height * (1f - 0.08f - 0.84f * ((profile[i] - lo) / span).toFloat()))
            fun line(a: Int, b: Int) = Path().apply { moveTo(p(a).x, p(a).y); for (i in a + 1..b) lineTo(p(i).x, p(i).y) }
            fun area(a: Int, b: Int) = line(a, b).apply { lineTo(p(b).x, size.height); lineTo(p(a).x, size.height); close() }
            drawPath(area(0, n), track)
            climbs.forEach { c ->
                val a = ((c.fromKm - start) / 0.05).toInt().coerceIn(0, n); val b = ((c.toKm - start) / 0.05).toInt().coerceIn(a, n)
                val color = lerp(yellow, red, steep(c.avg))
                drawPath(area(a, b), color.copy(alpha = 0.55f))
                drawPath(line(a, b), color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Spacer(Modifier.height(14.dp))
        MetricRow({ m -> Metric(t("Anstiege", "Climbs"), "${climbs.size}", m) }, { m -> Metric(t("Höhenmeter", "Ascent"), "${climbs.sumOf { it.gain }.fmt()} m", m) },
            { m -> Metric(t("Steilste 100 m", "Steepest 100 m"), "${climbs.maxOf { it.steepest }.fmt()} %", m) })
        Spacer(Modifier.height(8.dp))
        (if (all) climbs else climbs.take(4)).forEachIndexed { i, c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(CardBg2), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = TextPrimary, fontSize = 13.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${c.km.fmt(1)} km · ${c.avg.fmt(1)} %", color = TextPrimary, fontSize = TextSize.Body)
                    Text(t("km ${c.fromKm.fmt(1)} · ${c.gain.fmt()} hm · max ${c.steepest.fmt()} %", "km ${c.fromKm.fmt(1)} · ${c.gain.fmt()} m · max ${c.steepest.fmt()} %"), color = TextSecondary, fontSize = TextSize.Caption)
                    listOfNotNull(c.watts?.let { "${it.fmt()} W" }, c.wkg?.let { "${it.fmt(1)} W/kg" }, c.hr?.let { "${it.fmt()} bpm" }).takeIf { it.isNotEmpty() }
                        ?.let { Text(it.joinToString(" · "), color = TextSecondary, fontSize = TextSize.Caption) }
                }
                Spacer(Modifier.width(8.dp))
                Text(Segments.clock(c.seconds), color = TextPrimary, fontSize = 20.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
        }
        if (climbs.size > 4) TextButton(onClick = { all = !all }) { Text(if (all) t("weniger anzeigen", "show fewer") else t("alle ${climbs.size} anzeigen", "show all ${climbs.size}"), color = Accent) }
    }
}
