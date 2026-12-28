package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.RideStream
import health.athletedata.app.RunZones
import health.athletedata.app.SwimWave
import health.athletedata.app.Units
import health.athletedata.app.WeekShareBuilder
import health.athletedata.app.objects
import health.athletedata.app.t
import org.json.JSONObject

/** Farben der fünf Pulszonen. */
val HrZoneColors: List<Color> get() = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, RecRed)

val RunColor: Color get() = Color(0xFFFF8A3D)

/** Schwimmlage → Farbe, in hell und dunkel gut lesbar. */
fun strokeColor(stroke: String): Color = when (stroke) {
    "freestyle" -> LoadBlue; "breaststroke" -> PowerColor; "backstroke" -> Teal
    "butterfly" -> Color(0xFFFF5CA8); else -> Color(0xFF8B929C)
}

/** Pace der Einheit als Text („5:32 /km“, „1:56 /100 m“): aus der Antwort, sonst aus Strecke und Zeit. */
fun paceText(a: JSONObject, swim: Boolean): String? {
    a.str("avgPaceDisplay")?.let { Regex("^(\\d+:\\d\\d)/(km|100m|100yd|mi)").find(it) }?.let { m ->
        return m.groupValues[1] + " /" + when (val u = m.groupValues[2]) { "100m" -> "100 m"; "100yd" -> "100 yd"; else -> u }
    }
    val m = a.num("distanceMeters")?.takeIf { it > 0 } ?: return null
    val s = durationToMin(a.str("durationDisplay"))?.times(60) ?: a.num("elapsedSec") ?: return null
    return if (swim) RideStream.clock(s / m * 100) + " /100 m" else RideStream.clock(s / m * 1000) + " /km"
}

/** Lädt den Verlauf einer Einheit und stellt zusammen, was die Diagramme brauchen (alle Sportarten). */
@Composable
fun rememberStreamUi(vm: AppViewModel, json: JSONObject, id: String?, source: String?): StreamUi {
    val act = json.optJSONObject("activity")
    val sport = WeekShareBuilder.sportKey(act?.str("sportType"))
    LaunchedEffect(json, id) {
        if (id == null) return@LaunchedEffect
        if (sport == "ride") vm.loadPerf()
        vm.loadIntervalStream(id, source ?: act?.str("source"), health.athletedata.app.Units.seconds(act))
    }
    val streams by vm.intervalStreams.collectAsState()
    val perf by vm.perf.collectAsState()
    val today by vm.today.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val readiness = (today as? Load.Ok)?.value?.readiness
    val data = remember(streams[id]) { RideStream.parse(streams[id]) }
    return remember(json, data, streams.containsKey(id), perf, readiness) {
        StreamUi(data, id != null && !streams.containsKey(id),
            if (sport == "ride") json.optJSONObject("derived_metrics")?.optJSONObject("basis")?.num("ftp_watts") ?: vm.ftp() else null,
            if (sport == "run") RunZones.bounds(readiness, health.athletedata.app.appPrefs(ctx)) else null)
    }
}

/** Kopf beim Laufen: Pace über die Zeit als Balken, Farbe = Pulszone (ohne Zonen: Lauffarbe). */
@Composable
fun RunHeadBars(d: RideStream.Data, bounds: List<Double>?) {
    val n = 64
    val run = RunColor; val hrC = HrZoneColors
    val bars = remember(d, bounds, run) {
        val v = RideStream.buckets(d, d.speed, n); val hr = RideStream.buckets(d, d.hr, n)
        val ax = RideStream.paceAxis(d.speed) ?: return@remember emptyList()
        v.mapIndexedNotNull { i, kmh ->
            if (kmh == null || kmh < 1) return@mapIndexedNotNull null
            val h = hr[i]
            val z = if (h != null && bounds != null) RideStream.hrZone(h, bounds) else null
            HeadBar(i.toFloat() / n, (i + 1f) / n, 0.12f + 0.88f * ((kmh - ax.lo) / (ax.hi - ax.lo)).toFloat().coerceIn(0f, 1f), z?.let { hrC[it - 1] } ?: run,
                listOfNotNull("${RideStream.pace(kmh)} /km", h?.let { "${it.toInt()} bpm" }, z?.let { "Z$it" }).joinToString(" · "))
        }
    }
    if (bars.size < 10) return
    Spacer(Modifier.height(14.dp))
    HeadBars(bars, t("Pace über die Einheit, höher ist schneller", "Pace over the session, higher is faster"))
    HeadNote(if (bounds != null) t("Höhe = Pace · Farbe = Pulszone", "Height = pace · colour = HR zone") else t("Höhe = Pace", "Height = pace"))
}

/** Kopf beim Schwimmen: jede Bahn ein Balken über die Zeit, Pausen bleiben leer. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SwimHeadBars(s: SwimWave.Session) {
    val bars = remember(s, ThemeState.mode) {
        val total = s.duration.coerceAtLeast(1.0)
        val ok = s.swum.mapNotNull { it.per100 }
        val fast = ok.min(); val slow = ok.max().coerceAtLeast(fast + 5)
        val unit = if (s.yards) "/100 yd" else "/100 m"
        var at = 0.0; var no = 0
        s.rows.mapNotNull { r ->
            val from = at; at += r.sec
            if (r.stroke == null) return@mapNotNull null
            no++
            val p = r.per100 ?: return@mapNotNull null
            HeadBar((from / total).toFloat(), (at / total).toFloat(), (0.3 + 0.7 * (slow - p) / (slow - fast)).toFloat(), strokeColor(r.stroke),
                t("Bahn $no", "Length $no") + " · ${SwimWave.name(r.stroke)} · ${RideStream.clock(p)} $unit")
        }
    }
    Spacer(Modifier.height(14.dp))
    HeadBars(bars, t("Pace je Bahn, höher ist schneller, Lücken sind Pausen", "Pace per length, higher is faster, gaps are rests"))
    val strokes = s.swum.filter { it.per100 != null }.mapNotNull { it.stroke }.distinct()
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        strokes.forEach { k ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(strokeColor(k)))
                Spacer(Modifier.width(5.dp))
                Text(SwimWave.name(k), color = TextSecondary, fontSize = TextSize.Label)
            }
        }
        Text(t("Höhe = Pace · Lücke = Pause", "Height = pace · gap = rest"), color = TextSecondary, fontSize = TextSize.Label)
    }
}

@Composable
private fun HeadNote(text: String) = Text(text, color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))

/** Verläufe eines Laufs: Pace, Kilometer-Zeiten, Puls, Schrittfrequenz, Höhe. */
@Composable
fun RunCharts(a: JSONObject, json: JSONObject, ui: StreamUi, shared: androidx.compose.runtime.MutableState<Float?>? = null) {
    val d = ui.stream
    if (d == null) { if (ui.loading) StreamPlaceholder(); FastestCard(json); return }
    val n = 240
    var sel by shared ?: remember(d) { mutableStateOf<Float?>(null) }
    val pick: (Float?) -> Unit = { sel = it }
    val marks = remember(d) { RideStream.marks(d) }
    val alt = remember(d) { d.takeIf { it.has(it.alt) }?.let { RideStream.buckets(it, it.alt, n) } }
    val where: (Float) -> String = { RideStream.where(d, it) }
    val splits = remember(d) { RideStream.splits(d) }
    val paceAxis = remember(d) { RideStream.paceAxis(d.speed) }

    if (d.has(d.speed) && paceAxis != null) {
        val speed = remember(d) { RideStream.buckets(d, d.speed, n) }
        val avg = a.num("distanceMeters")?.let { m -> health.athletedata.app.Units.seconds(a)?.let { m / it * 3.6 } }
        val footer = listOfNotNull(paceText(a, false)?.let { t("Durchschn.", "Average") to it },
            splits.filter { it.full }.minByOrNull { it.pace }?.let { t("Schnellster km", "Fastest km") to RideStream.clock(it.pace) + " /km" })
        StreamCard(t("Pace", "Pace"), footer = footer) {
            StreamChart(speed, RunColor, "/km", marks, where, avg = avg, alt = alt, format = { RideStream.pace(it) }, selected = sel, onSelect = pick,
                exact = { RideStream.at(d, d.speed, it) }, axis = paceAxis,
                desc = t("Pace über die Einheit", "Pace over the session") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
        }
    }
    if (splits.count { it.full } >= 2) { Jump("splits"); SplitsCard(splits) }
    FastestCard(json)
    HrCard(a, d, marks, where, alt, sel, pick)
    if (d.has(d.cad)) RideStream.steadyAxis(d.cad)?.let { ax ->
        val cad = remember(d) { RideStream.buckets(d, d.cad, n) }
        val avgCad = a.num("avgCadence") ?: d.cad.filterNotNull().filter { it > ax.lo }.takeIf { it.isNotEmpty() }?.average()
        val unit = t("/min", "/min")
        val footer = listOfNotNull(avgCad?.let { t("Durchschn.", "Average") to "${it.fmt()} $unit" }, a.num("avgStrideLengthM")?.let { t("Schrittlänge", "Stride") to "${it.fmt(2)} m" })
        StreamCard(t("Schrittfrequenz", "Cadence"), footer = footer) {
            StreamChart(cad, CadenceColor, unit, marks, where, avg = avgCad, alt = alt, selected = sel, onSelect = pick,
                exact = { RideStream.at(d, d.cad, it) }, axis = ax,
                desc = t("Schritte pro Minute", "Steps per minute") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
        }
    }
    // Höhe nur, wenn das Profil etwas erzählt (Laufband und flache Bahn nicht)
    if (alt != null && alt.filterNotNull().let { it.max() - it.min() } >= 5) {
        val footer = listOfNotNull(a.num("elevationGainM")?.let { t("Anstieg", "Climb") to "${it.fmt()} m" },
            d.alt.filterNotNull().let { t("Tiefster · höchster Punkt", "Lowest · highest point") to "${it.min().fmt()} · ${it.max().fmt()} m" })
        StreamCard(t("Höhe", "Elevation"), footer = footer) {
            StreamChart(alt, Teal, "m", marks, where, fromZero = false, selected = sel, onSelect = pick, exact = { RideStream.at(d, d.alt, it) },
                desc = t("Höhenprofil", "Elevation profile") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
        }
    }
}

/** Kilometer-Zeiten als Balken: je länger, desto schneller; der schnellste Kilometer ist grün. */
@Composable
fun SplitsCard(splits: List<RideStream.Split>) {
    val full = splits.filter { it.full }
    val fast = full.minOf { it.pace }; val slow = splits.maxOf { it.pace }.coerceAtMost(fast * 1.8).coerceAtLeast(fast + 1)
    val best = full.minByOrNull { it.pace }
    var all by rememberSaveable { mutableStateOf(false) }
    val few = 12
    DarkCard {
        Caps(t("Kilometer-Zeiten", "Kilometre splits"), area = Area.TRAINING)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Head("km", 34); Text(t("Pace", "Pace"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
            Head(t("Puls", "HR"), 40, TextAlign.End); Head(t("Höhe", "Elev."), 48, TextAlign.End)
        }
        Spacer(Modifier.height(2.dp))
        (if (all || splits.size <= few + 2) splits else splits.take(few)).forEach { s ->
            val label = if (s.full) "${s.index}" else String.format(health.athletedata.app.I18n.locale, "%.1f", s.km)
            val climb = s.climb?.let { Math.round(it).toInt() }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(mergeDescendants = true) {
                contentDescription = t("Kilometer $label: ${RideStream.clock(s.pace)} pro Kilometer", "Kilometre $label: ${RideStream.clock(s.pace)} per kilometre") +
                    (s.hr?.let { t(", Puls ${it.toInt()}", ", heart rate ${it.toInt()}") } ?: "")
            }, verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.width(34.dp))
                Box(Modifier.weight(1f)) {
                    val f = (0.42 + 0.58 * (slow - s.pace) / (slow - fast)).toFloat().coerceIn(0.42f, 1f)
                    val c = if (s === best) RecGreen else RunColor
                    Box(Modifier.fillMaxWidth(f).clip(RoundedCornerShape(6.dp)).background(c.copy(alpha = if (s === best) 0.34f else 0.24f)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(RideStream.clock(s.pace), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold)
                    }
                }
                Text(s.hr?.fmt() ?: "–", color = TextPrimary, fontSize = TextSize.Footnote, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                Text(climb?.let { (if (it > 0) "+" else if (it < 0) "−" else "±") + Math.abs(it) + " m" } ?: "–", color = TextSecondary, fontSize = TextSize.Footnote,
                    textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
            }
        }
        if (splits.size > few + 2) MoreRow(all, t("Alle ${splits.size} Kilometer", "All ${splits.size} kilometres")) { all = !all }
    }
}

@Composable
private fun Head(text: String, width: Int, align: TextAlign = TextAlign.Start) =
    Text(text, color = TextSecondary, fontSize = TextSize.Label, textAlign = align, modifier = Modifier.width(width.dp))

@Composable
private fun MoreRow(open: Boolean, label: String, onClick: () -> Unit) =
    Text(if (open) t("Weniger zeigen", "Show less") else label, color = LoadBlue, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable(onClick = onClick).padding(vertical = 12.dp))

/** Schnellste Abschnitte dieses Laufs: 1 km, 5 km, 10 km … am Stück. */
@Composable
private fun FastestCard(json: JSONObject) {
    val items = remember(json) {
        val dist = json.optJSONObject("distance_bests")?.optJSONArray("efforts")?.objects().orEmpty().mapNotNull { e ->
            val sec = e.num("elapsed_sec") ?: return@mapNotNull null
            val name = e.str("distance") ?: return@mapNotNull null
            val label = Regex("^(\\d+)k$").find(name)?.let { "${it.groupValues[1]} km" } ?: when {
                name.startsWith("half") -> t("Halbmarathon", "Half marathon"); name == "marathon" -> "Marathon"
                else -> return@mapNotNull null
            }
            label to RideStream.clock(sec)
        }
        if (dist.size >= 2) return@remember t("Schnellste Abschnitte", "Fastest stretches") to dist
        val pace = json.optJSONObject("mean_max_peaks")?.optJSONArray("pace")?.objects().orEmpty().mapNotNull { e ->
            val s = e.optInt("durationSec").takeIf { it > 0 } ?: return@mapNotNull null
            val p = e.str("paceDisplay")?.let { Regex("^\\d+:\\d\\d").find(it)?.value } ?: return@mapNotNull null
            RideStream.durLabel(s) to "$p /km"
        }
        t("Beste Pace", "Best pace") to pace
    }
    if (items.second.size < 2) return
    DarkCard {
        Caps(items.first, area = Area.TRAINING, info = Info.BEST_PACE)
        Spacer(Modifier.height(6.dp))
        TileGrid(items.second.take(6))
    }
}

/** Verläufe beim Schwimmen: Pace je Bahn, Serien, Lagen, Puls; im Freiwasser die Pace aus dem GPS. */
@Composable
fun SwimCharts(a: JSONObject, ui: StreamUi, session: SwimWave.Session?) {
    val d = ui.stream
    val marks = remember(d) { d?.let { RideStream.marks(it) }.orEmpty() }
    var sel by remember(d) { mutableStateOf<Float?>(null) }
    val pick: (Float?) -> Unit = { sel = it }
    if (session != null) {
        SwimPaceCard(a, session)
        if (session.reps.size >= 2) { Jump("laps"); RepsCard(session) }
        StrokesCard(a)
    } else if (d != null && d.has(d.speed)) RideStream.paceAxis(d.speed, per = 0.1, moving = 1.2)?.let { ax ->
        val speed = remember(d) { RideStream.buckets(d, d.speed, 160) }
        val footer = listOfNotNull(paceText(a, true)?.let { t("Durchschn.", "Average") to it })
        StreamCard(t("Pace", "Pace"), footer = footer) {
            StreamChart(speed, LoadBlue, "/100 m", marks, { RideStream.where(d, it) }, format = { RideStream.pace(it, 0.1) }, selected = sel, onSelect = pick,
                exact = { RideStream.at(d, d.speed, it) }, axis = ax, desc = t("Pace über die Einheit", "Pace over the session"))
        }
    }
    if (d == null && ui.loading) StreamPlaceholder()
    if (d != null) HrCard(a, d, marks, { RideStream.where(d, it) }, null, sel, pick)
}

/** Pace pro 100 über die geschwommene Strecke, ohne Pausen und Fehlmessungen. */
@Composable
private fun SwimPaceCard(a: JSONObject, s: SwimWave.Session) {
    // Position = Bahn in der ganzen Einheit, damit „500 m“ auf der Achse stimmt; Bahnen ohne sichere Pace bleiben eine Lücke
    val swum = s.swum
    val per = 0.1
    fun kmh(p100: Double) = 3600 * per / p100
    val values = remember(s) {
        // Leicht geglättet: einzelne Bahnen schwanken durch die Wende
        val v = swum.map { it.per100 }
        v.indices.map { i -> v[i]?.let { p -> val l = v.getOrNull(i - 1) ?: p; val r = v.getOrNull(i + 1) ?: p; kmh((l + 2 * p + r) / 4) } }
            .let { x -> x.indices.map { i -> x[i] ?: run { val l = x.getOrNull(i - 1); val r = x.getOrNull(i + 1); if (l != null && r != null) (l + r) / 2 else null } } }
    }
    val ax = remember(s) { RideStream.paceAxis(values, per, moving = 0.5) } ?: return
    val unit = if (s.yards) "/100 yd" else "/100 m"
    val total = swum.size * s.pool
    val marks = remember(s) {
        val step = RideStream.axisStep(total)
        generateSequence(step) { it + step }.takeWhile { it < total - step * 0.3 }
            .map { (it / total).toFloat() to if (s.yards) "${it.fmt()} yd" else Units.meters(it / 1000) }.toList()
    }
    val best = remember(a) { health.athletedata.app.SwimBests.parse(JSONObject().put("activity", a))?.let { health.athletedata.app.SwimBests.bestIn(it, 100) } }
    val footer = listOfNotNull(paceText(a, true)?.let { t("Durchschn.", "Average") to it.substringBefore(" ") },
        best?.takeIf { !s.yards }?.let { t("Beste 100 m", "Best 100 m") to RideStream.clock(it) },
        s.swolf?.let { "SWOLF" to it.fmt() })
    StreamCard(t("Pace $unit", "Pace $unit"), footer = footer) {
        StreamChart(values, LoadBlue, unit, marks, { f ->
            val i = (f * swum.size).toInt().coerceIn(0, swum.lastIndex)
            (if (s.yards) "${((i + 1) * s.pool).fmt()} yd" else Units.meters((i + 1) * s.pool / 1000)) + (swum[i].stroke?.let { " · ${SwimWave.name(it)}" } ?: "")
        }, format = { RideStream.pace(it, per) }, axis = ax,
            desc = t("Pace je Bahn", "Pace per length") + footer.joinToString(prefix = ": ") { "${it.first} ${it.second}" })
    }
}

/** Serien: was zwischen zwei Pausen geschwommen wurde. */
@Composable
private fun RepsCard(s: SwimWave.Session) {
    var all by rememberSaveable { mutableStateOf(false) }
    val few = 8
    val best = s.reps.filter { it.per100 != null }.minByOrNull { it.per100!! }
    DarkCard {
        Caps(t("Serien", "Sets"), area = Area.TRAINING)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(t("Strecke", "Distance"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
            Head(t("Zeit", "Time"), 56, TextAlign.End); Head(if (s.yards) "/100 yd" else "/100 m", 60, TextAlign.End); Head(t("Pause", "Rest"), 56, TextAlign.End)
        }
        (if (all || s.reps.size <= few + 2) s.reps else s.reps.take(few)).forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(strokeColor(r.stroke)))
                Spacer(Modifier.width(8.dp))
                Text("${r.meters} ${if (s.yards) "yd" else "m"} ${SwimWave.name(r.stroke)}", color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f), maxLines = 1)
                Text(RideStream.clock(r.sec), color = TextSecondary, fontSize = TextSize.Footnote, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
                Text(r.per100?.let { RideStream.clock(it) } ?: "–", color = if (r === best) RecGreen else TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End, modifier = Modifier.width(60.dp))
                Text(r.restAfter?.let { RideStream.clock(it) } ?: "–", color = TextSecondary, fontSize = TextSize.Footnote, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
            }
        }
        if (s.reps.size > few + 2) MoreRow(all, t("Alle ${s.reps.size} Serien", "All ${s.reps.size} sets")) { all = !all }
        if (s.reps.any { it.per100 == null }) Text(t("„–“ heißt: Die Uhr hat hier Bahnen falsch erkannt.", "“–” means: the watch misread lengths here."),
            color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Meter je Lage – nur, wenn mehr als eine Lage dabei war. */
@Composable
private fun StrokesCard(a: JSONObject) {
    val w = remember(a) { SwimWave.parse(a) } ?: return
    if (w.strokes.size < 2) return
    val total = w.strokes.sumOf { it.second }.coerceAtLeast(1)
    DarkCard {
        Caps(t("Lagen", "Strokes"), area = Area.TRAINING)
        Spacer(Modifier.height(12.dp))
        StackedBar(w.strokes.map { (k, m) -> m.toFloat() to strokeColor(k) }, height = 10.dp)
        Spacer(Modifier.height(8.dp))
        w.strokes.forEach { (k, m) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(strokeColor(k)))
                Spacer(Modifier.width(8.dp))
                Text(SwimWave.name(k), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                Text(Units.meters(m / 1000.0), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold)
                Text("${(100.0 * m / total).fmt()} %", color = TextSecondary, fontSize = TextSize.Footnote, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
            }
        }
    }
}
