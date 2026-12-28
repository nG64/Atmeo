package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Hidden
import health.athletedata.app.Load
import health.athletedata.app.Progress
import health.athletedata.app.RideStream
import health.athletedata.app.SessionCompare
import health.athletedata.app.SwimWave
import health.athletedata.app.Units
import health.athletedata.app.WeekShareBuilder
import health.athletedata.app.t
import org.json.JSONObject
import kotlin.math.abs

/** Farbe der offenen Einheit und der Vergleichseinheit – auch bei Rot-Grün-Schwäche gut zu trennen. */
private val ColorA: Color get() = LoadBlue
private val ColorB: Color get() = Color(0xFFFF8A3D)

/** Eingang auf der Detailseite. */
@Composable
fun CompareRow(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().card().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Icons.AutoMirrored.Filled.CompareArrows, LoadBlue, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Vergleichen", "Compare"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(t("Mit einer anderen Einheit übereinanderlegen", "Overlay with another session"), color = TextSecondary, fontSize = TextSize.Caption)
        }
        Chevron()
    }
}

/** Vergleich zur offenen Einheit [base]: erst die zweite Einheit wählen, dann beide übereinander. */
@Composable
fun CompareScreen(vm: AppViewModel, base: JSONObject, id: String?, source: String?, /** „datum|name“: ohne Auswahl direkt damit vergleichen. */ direct: String? = null, onBack: () -> Unit) {
    var picked by rememberSaveable { mutableStateOf(direct) }
    val back: () -> Unit = { if (picked != null && direct == null) picked = null else onBack() }
    DetailBack(onBack = back)
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(if (picked == null) t("Womit vergleichen?", "Compare with what?") else t("Vergleich", "Comparison"), Modifier.weight(1f))
            if (picked != null) (vm.compare.collectAsState().value as? Load.Ok)?.value?.let { VersusShare(vm, base, id, source, it) }
        }
        val key = picked
        if (key == null) {
            LaunchedEffect(Unit) { vm.loadAllSessions() }
            val st by vm.allSessions.collectAsState()
            pages.SaveableStateProvider("list") { ComparePicker(base, st, onMore = { vm.loadAllSessions(more = true) }) { picked = it.date + "|" + it.name } }
        } else {
            val date = key.substringBefore("|"); val name = key.substringAfter("|")
            LaunchedEffect(key) { vm.loadCompare(date, name) }
            val other by vm.compare.collectAsState()
            LoadContent(other, Modifier, onRetry = { vm.loadCompare(date, name) }) { o ->
                val a = rememberStreamUi(vm, base, id, source)
                val b = rememberStreamUi(vm, o, o.optJSONObject("activity")?.str("sourceActivityId"), null)
                CompareContent(base, a, o, b)
            }
        }
    }
}

@Composable
fun ComparePicker(base: JSONObject, st: health.athletedata.app.AllSessions.State, onMore: () -> Unit = {}, onPick: (Progress.Session) -> Unit) {
    val a = base.optJSONObject("activity") ?: JSONObject()
    val key = WeekShareBuilder.sportKey(a.str("sportType"))
    val hidden by Hidden.entries.collectAsState()
    val picks = remember(st.list, base, hidden) {
        SessionCompare.picks(st.list.filterNot { Hidden.isHidden(null, it.date, it.name, hidden) }, key, a.str("date"), a.str("name"), a.num("distanceMeters")?.div(1000))
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        fun group(id: String, title: String, sub: String?, list: List<Progress.Session>) {
            if (list.isEmpty()) return
            item(key = id) {
                Column(Modifier.padding(start = 4.dp, top = 6.dp)) {
                    Text(title, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                    sub?.let { Text(it, color = TextSecondary, fontSize = TextSize.Caption) }
                }
            }
            item(key = "$id-list") {
                DarkCard(padding = 6.dp) {
                    list.forEachIndexed { i, s ->
                        if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(start = 58.dp, end = 12.dp))
                        SessionRow(s) { onPick(s) }
                    }
                }
            }
        }
        group("similar", t("Passt gut", "Good match"), t("Gleicher Name oder ähnliche Strecke", "Same name or similar distance"), picks.similar)
        group("others", if (picks.similar.isEmpty()) sport(key).name else t("Weitere", "More"), null, picks.others)
        if (picks.similar.isEmpty() && picks.others.isEmpty()) item(key = "none") {
            if (st.loading) DarkCard { SkeletonLines(6) }
            else EmptyCard(Icons.AutoMirrored.Filled.CompareArrows, t("Noch nichts zum Vergleichen", "Nothing to compare yet"),
                t("In den geladenen Monaten gibt es keine weitere Einheit dieser Sportart.", "There is no other session of this sport in the loaded months."))
        }
        item(key = "more") {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                when {
                    st.loading -> LoadingBar(Modifier.fillMaxWidth(0.5f))
                    st.done -> Text(t("Keine älteren Einheiten gefunden", "No older sessions found"), color = TextSecondary, fontSize = TextSize.Caption)
                    else -> AppOutlinedButton(onClick = onMore) { Text(t("Ältere laden", "Load older")) }
                }
            }
        }
    }
}

/** Beide Einheiten nebeneinander (Werte) und übereinander (Verläufe). A = offene Einheit, B = Vergleich. */
@Composable
fun CompareContent(ja: JSONObject, ua: StreamUi, jb: JSONObject, ub: StreamUi) {
    val a = ja.optJSONObject("activity") ?: JSONObject(); val b = jb.optJSONObject("activity") ?: JSONObject()
    val kind = WeekShareBuilder.sportKey(a.str("sportType"))
    val run = kind == "run"; val swim = kind == "swim"
    CardScroll {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SideCard(a, ColorA, t("Diese Einheit", "This session"), Modifier.weight(1f))
            SideCard(b, ColorB, t("Vergleich", "Compared with"), Modifier.weight(1f))
        }
        CompareTable(a, b, kind)

        val da = ua.stream; val db = ub.stream
        if (ua.loading || ub.loading) StreamPlaceholder()
        else if (da != null && db != null) {
            var sel by remember(da, db) { mutableStateOf<Float?>(null) }
            val pick: (Float?) -> Unit = { sel = it }
            val ka = SessionCompare.totalKm(da); val kb = SessionCompare.totalKm(db)
            val byKm = ka >= 1 && kb >= 1
            val maxKm = maxOf(ka, kb); val maxSec = maxOf(da.duration, db.duration)
            fun series(d: RideStream.Data, ch: List<Double?>, n: Int) = if (byKm) SessionCompare.byKm(d, ch, maxKm, n) else SessionCompare.byTime(d, ch, maxSec, n)
            val marks = remember(da, db) {
                if (byKm) { val step = RideStream.axisStep(maxKm); generateSequence(step) { it + step }.takeWhile { it < maxKm - step * 0.3 }.map { (it / maxKm).toFloat() to Units.kmText(it, 1) }.toList() }
                else RideStream.marks(if (da.duration >= db.duration) da else db)
            }
            val where: (Float) -> String = { f -> if (byKm) "${(f * maxKm).fmt(1)} km" else RideStream.clock(f.toDouble() * maxSec) }

            if (byKm && !swim) {
                val lead = remember(da, db) { SessionCompare.lead(da, db, minOf(ka, kb), 120) }
                val end = lead.lastOrNull { it != null }
                if (end != null) StreamCard(t("Zeitabstand", "Time gap"), footer = listOf(
                    (if (end >= 0) t("Am Ende voraus", "Ahead at the end") else t("Am Ende zurück", "Behind at the end")) to gapText(abs(end)),
                    t("Größter Vorsprung", "Largest lead") to gapText((lead.filterNotNull().maxOrNull() ?: 0.0).coerceAtLeast(0.0)))) {
                    val minKm = minOf(ka, kb)
                    val m = remember(da, db) { val step = RideStream.axisStep(minKm); generateSequence(step) { it + step }.takeWhile { it < minKm - step * 0.3 }.map { (it / minKm).toFloat() to Units.kmText(it, 1) }.toList() }
                    LeadChart(lead, m) { f -> "${(f * minKm).fmt(1)} km" }
                    Text(t("Über der Linie warst du nach derselben Strecke früher dran als im Vergleich.", "Above the line you covered the same distance sooner than in the other session."),
                        color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (kind == "ride" && da.has(da.watts) && db.has(db.watts)) {
                val x = remember(da) { series(da, da.watts, 70) }; val y = remember(db) { series(db, db.watts, 70) }
                CompareCard(t("Leistung", "Power"), x, y, "W", marks, where, sel, pick)
            }
            if ((kind == "ride" || run) && da.has(da.speed) && db.has(db.speed)) {
                val x = remember(da) { series(da, da.speed, 90) }; val y = remember(db) { series(db, db.speed, 90) }
                if (run) RideStream.paceAxis(da.speed + db.speed)?.let { ax -> CompareCard("Pace", x, y, "/km", marks, where, sel, pick, axis = ax) { RideStream.pace(it) } }
                else CompareCard(t("Geschwindigkeit", "Speed"), x, y, "km/h", marks, where, sel, pick) { it.fmt(1) }
            }
            if (da.has(da.hr) && db.has(db.hr)) {
                val x = remember(da) { series(da, da.hr, 140) }; val y = remember(db) { series(db, db.hr, 140) }
                CompareCard(t("Puls", "Heart rate"), x, y, "bpm", marks, where, sel, pick, fromZero = false)
            }
        }
        if (swim) SwimCompare(a, b)
        Spacer(Modifier.height(16.dp))
    }
}

private fun gapText(sec: Double) = if (sec < 90) "${sec.fmt()} s" else "${RideStream.clock(sec)} min"

@Composable
private fun SideCard(a: JSONObject, color: Color, role: String, modifier: Modifier) {
    Column(modifier.card().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(role, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(a.str("name") ?: sport(a.str("sportType") ?: "").name, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        val d = a.str("date")
        val year = d?.take(4)?.takeIf { it != java.time.LocalDate.now().year.toString() }
        Text(listOfNotNull(prettyDate(d), year).joinToString(" "), color = TextSecondary, fontSize = TextSize.Caption)
    }
}

/** Werte beider Einheiten mit Unterschied; grün/rot nur, wo „mehr“ oder „weniger“ eindeutig besser ist. */
@Composable
private fun CompareTable(a: JSONObject, b: JSONObject, kind: String) {
    val swim = kind == "swim"; val run = kind == "run"
    fun sec(x: JSONObject) = durationToMin(x.str("durationDisplay"))?.times(60) ?: x.num("elapsedSec")
    fun m(x: JSONObject) = x.num("distanceMeters")?.takeIf { it > 0 }
    fun sign(v: Double, txt: String) = (if (v > 0) "+" else if (v < 0) "−" else "±") + txt
    val sa = sec(a); val sb = sec(b); val ma = m(a); val mb = m(b)
    data class L(val label: String, val x: String, val y: String, val d: String?, val good: Boolean?)
    val rows = buildList {
        if (ma != null && mb != null) add(L(t("Distanz", "Distance"), Units.dist(ma / 1000, a.str("sportType")), Units.dist(mb / 1000, a.str("sportType")),
            sign(ma - mb, Units.dist(abs(ma - mb) / 1000, a.str("sportType"))), null))
        if (sa != null && sb != null) add(L(t("Dauer", "Duration"), RideStream.clock(sa), RideStream.clock(sb), sign(sa - sb, RideStream.clock(abs(sa - sb))), null))
        if (sa != null && sb != null && ma != null && mb != null) {
            if (run || swim) { val u = if (swim) 100 else 1000; val pa = Math.round(sa / ma * u).toDouble(); val pb = Math.round(sb / mb * u).toDouble()
                add(L(if (swim) "Pace /100 m" else "Pace /km", RideStream.clock(pa), RideStream.clock(pb), sign(pa - pb, "${abs(pa - pb).fmt()} s"), (pa - pb).takeIf { abs(it) >= 1 }?.let { it < 0 })) }
            else { val va = Math.round(ma / sa * 36) / 10.0; val vb = Math.round(mb / sb * 36) / 10.0
                add(L("km/h", va.fmt(1), vb.fmt(1), sign(va - vb, abs(va - vb).fmt(1)), (va - vb).takeIf { abs(it) >= 0.05 }?.let { it > 0 })) }
        }
        fun plain(label: String, f: String, good: ((Double) -> Boolean?) = { null }) {
            val x = a.num(f)?.let { Math.round(it).toDouble() }; val y = b.num(f)?.let { Math.round(it).toDouble() }
            if (x != null && y != null) add(L(label, x.fmt(), y.fmt(), sign(x - y, abs(x - y).fmt()), if (x == y) null else good(x - y)))
        }
        if (kind == "ride") { plain(t("Ø Watt", "Avg watts"), "avgPower") { it > 0 }; if (!health.athletedata.app.Detail.simple) plain("NP", "normalizedPower") { it > 0 } }
        plain(t("Ø Puls", "Avg HR"), "avgHr"); if (!swim) plain(t("Höhenmeter", "Elevation"), "elevationGainM"); plain(t("Belastung", "Load"), "trainingLoad")
    }
    val pw = kind == "ride" && a.num("avgPower") != null && b.num("avgPower") != null
    val out = if (pw) (a.num("avgPower")!! / b.num("avgPower")!!.coerceAtLeast(1.0) - 1) * 100
        else if (sa != null && sb != null && ma != null && mb != null) ((ma / sa) / (mb / sb) - 1) * 100 else null
    val hr = a.num("avgHr")?.let { x -> b.num("avgHr")?.let { x - it } }
    DarkCard {
        Caps(t("Im Vergleich", "Side by side"), area = Area.TRAINING)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1.15f))
            listOf(ColorA, ColorB).forEach { c -> Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { Box(Modifier.size(9.dp).clip(CircleShape).background(c)) } }
            Text("Δ", color = TextSecondary, fontSize = TextSize.Caption, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Text(r.label, color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1.15f), maxLines = 1)
                Text(r.x, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f), maxLines = 1)
                Text(r.y, color = TextPrimary, fontSize = TextSize.Body, textAlign = TextAlign.End, modifier = Modifier.weight(1f), maxLines = 1)
                Text(r.d ?: "", color = when (r.good) { true -> RecGreen; false -> RecRed; null -> TextSecondary }, fontSize = TextSize.Footnote,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f), maxLines = 1)
            }
        }
        SessionCompare.verdict(out, hr, pw)?.let { Text(it, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun CompareCard(title: String, a: List<Double?>, b: List<Double?>, unit: String, marks: List<Pair<Float, String>>, where: (Float) -> String,
    selected: Float?, onSelect: (Float?) -> Unit, fromZero: Boolean = true, axis: RideStream.Axis? = null, format: (Double) -> String = { it.fmt() }) {
    if (a.count { it != null } < 5 || b.count { it != null } < 5) return
    DarkCard {
        Caps(title, area = Area.TRAINING)
        Spacer(Modifier.height(10.dp))
        CompareChart(a, b, unit, marks, where, selected, onSelect, fromZero, axis, format, title)
    }
}

/** Zwei Linien auf einer Achse; antippen oder darüberfahren zeigt beide Werte an derselben Stelle. */
@Composable
private fun CompareChart(a: List<Double?>, b: List<Double?>, unit: String, marks: List<Pair<Float, String>>, where: (Float) -> String,
    selected: Float?, onSelect: (Float?) -> Unit, fromZero: Boolean, axis: RideStream.Axis?, format: (Double) -> String, title: String) {
    val measurer = rememberTextMeasurer()
    val small = TextStyle(color = TextSecondary, fontSize = TextSize.Label, fontFeatureSettings = "tnum")
    val tip = TextStyle(color = OnText, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val tipBg = TextPrimary; val grid = Track; val bg = CardBg; val ca = ColorA; val cb = ColorB; val lineC = TextSecondary.copy(alpha = 0.6f)
    val ax = axis ?: remember(a, b) {
        val all = (a + b).filterNotNull(); val loRaw = if (fromZero) 0.0 else all.min(); val hiRaw = all.max()
        val step = RideStream.niceStep((hiRaw - loRaw).coerceAtLeast(1.0) / 3)
        val lo = if (fromZero) 0.0 else kotlin.math.floor(loRaw / step) * step
        val hi = kotlin.math.ceil(hiRaw / step) * step
        RideStream.Axis(lo, hi, generateSequence(lo) { it + step }.takeWhile { it <= hi + 1e-6 }.map { it to it.toInt().toString() }.toList())
    }
    Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = t("$title: beide Einheiten übereinander", "$title: both sessions overlaid") }
        .scrub(selected != null, leftInset = 34.dp, onSelect = onSelect)) {
        val w = size.width; val h = size.height
        val left = 34.dp.toPx(); val top = 26.dp.toPx(); val bottom = 20.dp.toPx()
        val pw = w - left; val ph = h - top - bottom
        fun y(v: Double) = top + ph * (1 - ((v - ax.lo) / (ax.hi - ax.lo)).toFloat().coerceIn(0f, 1f))
        drawText(measurer.measure(unit, small), topLeft = Offset(0f, 0f))
        ax.ticks.forEach { (g, l) ->
            drawLine(grid, Offset(left, y(g)), Offset(w, y(g)), strokeWidth = 1f)
            val m = measurer.measure(l, small); drawText(m, topLeft = Offset(left - 6.dp.toPx() - m.size.width, y(g) - m.size.height / 2))
        }
        marks.forEach { (f, l) ->
            val m = measurer.measure(l, small)
            drawText(m, topLeft = Offset((left + pw * f - m.size.width / 2).coerceIn(left, w - m.size.width), h - bottom + 5.dp.toPx()))
        }
        fun line(v: List<Double?>, c: Color, width: Float) {
            val p = Path(); var open = false
            v.forEachIndexed { i, x -> if (x == null) open = false else { val px = left + pw * (i + 0.5f) / v.size; if (open) p.lineTo(px, y(x)) else { p.moveTo(px, y(x)); open = true } } }
            drawPath(p, c, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        line(b, cb.copy(alpha = 0.9f), 1.6.dp.toPx())
        line(a, ca, 2.dp.toPx())
        selected?.let { f ->
            val pf = f.coerceIn(0f, 0.9999f); val px = left + pw * pf
            val va = a[(pf * a.size).toInt()]; val vb = b[(pf * b.size).toInt()]
            if (va == null && vb == null) return@let
            drawLine(lineC, Offset(px, top), Offset(px, top + ph), strokeWidth = 1.dp.toPx())
            listOf(vb to cb, va to ca).forEach { (v, c) -> if (v != null) { drawCircle(bg, 6.dp.toPx(), Offset(px, y(v))); drawCircle(c, 4.dp.toPx(), Offset(px, y(v))) } }
            val txt = "${va?.let(format) ?: "–"} : ${vb?.let(format) ?: "–"} $unit · ${where(pf)}"
            chartTip(measurer.measure(txt, tip), px, listOfNotNull(va, vb).minOf { y(it) }, tipBg, minLeft = left)
        }
    }
}

/** Zeitabstand über die Strecke: über der Nulllinie (grün) voraus, darunter (rot) zurück. */
@Composable
private fun LeadChart(lead: List<Double?>, marks: List<Pair<Float, String>>, where: (Float) -> String) {
    val vals = lead.filterNotNull(); if (vals.size < 5) return
    var sel by remember(lead) { mutableStateOf<Float?>(null) }
    val measurer = rememberTextMeasurer()
    val small = TextStyle(color = TextSecondary, fontSize = TextSize.Label, fontFeatureSettings = "tnum")
    val tip = TextStyle(color = OnText, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val tipBg = TextPrimary; val grid = Track; val bg = CardBg; val zero = TextSecondary; val up = RecGreen; val down = RecRed
    // Schritte auf runden Zeiten, die Null ist immer dabei
    val span = (maxOf(vals.max(), 0.0) - minOf(vals.min(), 0.0)).coerceAtLeast(10.0)
    val step = listOf(5.0, 10.0, 15.0, 30.0, 60.0, 120.0, 300.0, 600.0, 1200.0).firstOrNull { span / it <= 3.5 } ?: 1800.0
    val lo = kotlin.math.floor(minOf(vals.min(), 0.0) / step) * step; val hi = kotlin.math.ceil(maxOf(vals.max(), 0.0) / step) * step
    fun label(v: Double) = when { v == 0.0 -> "0"; else -> (if (v > 0) "+" else "−") + (if (step < 60) "${abs(v).toInt()}" else "${(abs(v) / 60).fmt()}") }
    Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = t("Zeitabstand über die Strecke", "Time gap over the distance") }
        .scrub(sel != null, leftInset = 34.dp) { sel = it }) {
        val w = size.width; val h = size.height
        val left = 34.dp.toPx(); val top = 26.dp.toPx(); val bottom = 20.dp.toPx()
        val pw = w - left; val ph = h - top - bottom
        fun x(i: Int) = left + pw * (i + 1f) / lead.size
        fun y(v: Double) = top + ph * (1 - ((v - lo) / (hi - lo)).toFloat())
        drawText(measurer.measure(if (step < 60) "s" else "min", small), topLeft = Offset(0f, 0f))
        generateSequence(lo) { it + step }.takeWhile { it <= hi + 1e-6 }.forEach { g ->
            drawLine(if (abs(g) < 1e-6) zero else grid, Offset(left, y(g)), Offset(w, y(g)), strokeWidth = if (abs(g) < 1e-6) 1.dp.toPx() else 1f)
            val m = measurer.measure(label(g), small); drawText(m, topLeft = Offset(left - 6.dp.toPx() - m.size.width, y(g) - m.size.height / 2))
        }
        marks.forEach { (f, l) -> val m = measurer.measure(l, small); drawText(m, topLeft = Offset((left + pw * f - m.size.width / 2).coerceIn(left, w - m.size.width), h - bottom + 5.dp.toPx())) }
        val line = Path().apply { moveTo(left, y(0.0)) }; var last = left
        lead.forEachIndexed { i, v -> if (v != null) { line.lineTo(x(i), y(v)); last = x(i) } }
        val area = Path().apply { addPath(line); lineTo(last, y(0.0)); close() }
        listOf(Triple(top - 1, y(0.0), up), Triple(y(0.0), top + ph + 1, down)).forEach { (t0, t1, c) ->
            clipRect(top = t0, bottom = t1) {
                drawPath(area, c.copy(alpha = 0.18f))
                drawPath(line, c, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        sel?.let { f ->
            val i = (f * lead.size).toInt().coerceIn(0, lead.lastIndex); val v = lead[i] ?: return@let
            drawLine(zero.copy(alpha = 0.6f), Offset(x(i), top), Offset(x(i), top + ph), strokeWidth = 1.dp.toPx())
            drawCircle(bg, 6.dp.toPx(), Offset(x(i), y(v))); drawCircle(if (v >= 0) up else down, 4.dp.toPx(), Offset(x(i), y(v)))
            chartTip(measurer.measure((if (v >= 0) "+" else "−") + gapText(abs(v)) + " · " + where((i + 1f) / lead.size), tip), x(i), y(v), tipBg, minLeft = left)
        }
    }
}

/** Becken: Pace beider Einheiten über die geschwommene Strecke. */
@Composable
private fun SwimCompare(a: JSONObject, b: JSONObject) {
    val sa = remember(a) { SwimWave.session(a) } ?: return; val sb = remember(b) { SwimWave.session(b) } ?: return
    if (sa.yards != sb.yards) return
    val max = maxOf(sa.swum.size * sa.pool, sb.swum.size * sb.pool)
    val n = 40
    fun series(s: SwimWave.Session): List<Double?> {
        val sum = DoubleArray(n); val c = IntArray(n)
        // jede Bahn auf alle Abschnitte verteilen, die sie berührt
        s.swum.forEachIndexed { i, r ->
            val p = r.per100 ?: return@forEachIndexed
            val from = (i * s.pool / max * n).toInt().coerceIn(0, n - 1); val to = kotlin.math.ceil((i + 1) * s.pool / max * n).toInt().coerceIn(from + 1, n)
            for (k in from until to) { sum[k] += 360 / p; c[k]++ }
        }
        return (0 until n).map { if (c[it] > 0) sum[it] / c[it] else null }
    }
    val x = remember(sa) { series(sa) }; val y = remember(sb) { series(sb) }
    val ax = remember(sa, sb) { RideStream.paceAxis(x + y, 0.1, moving = 0.5) } ?: return
    var sel by remember(sa, sb) { mutableStateOf<Float?>(null) }
    val unit = if (sa.yards) "yd" else "m"
    val step = RideStream.axisStep(max)
    val marks = generateSequence(step) { it + step }.takeWhile { it < max - step * 0.3 }.map { (it / max).toFloat() to "${it.fmt()} $unit" }.toList()
    CompareCard("Pace /100 $unit", x, y, "/100 $unit", marks, { "${(it * max).toDouble().fmt()} $unit" }, sel, { sel = it }, axis = ax) { RideStream.pace(it, 0.1) }
}
