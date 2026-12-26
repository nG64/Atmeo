package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Contours
import health.athletedata.app.Effort
import health.athletedata.app.Ramps
import health.athletedata.app.RideStream
import health.athletedata.app.RouteShape
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** GPS-Strecke einer Einheit; [loading] = wird noch geholt, [points] leer = keine Strecke. */
data class RouteUi(val points: List<RouteShape.Point>, val loading: Boolean = false) {
    val show get() = loading || points.size >= 2
}

/** Holt die Strecke, wenn die Einheit draußen mit GPS aufgezeichnet wurde. */
@Composable
fun rememberRouteUi(vm: AppViewModel, json: JSONObject, id: String?, source: String?): RouteUi? {
    val a = json.optJSONObject("activity")
    if (id == null || a == null || !hasRoute(a, id)) return null
    LaunchedEffect(id) { vm.loadRoute(id, source ?: a.str("source"), health.athletedata.app.Units.seconds(a)) }
    val all by vm.routeShapes.collectAsState()
    return remember(all[id]) { RouteUi(all[id].orEmpty(), loading = !all.containsKey(id)) }
}

/** Die Strecke, fertig gerechnet auf einer gedachten Fläche von [w] × [h]; ein Handy ist 1080 breit, ein Tablet entsprechend breiter. */
private class RoutePicture(val w: Float, val h: Float, val xy: List<Pair<Float, Float>>, val cum: DoubleArray, val tones: FloatArray, val lines: List<Contours.Line>) {
    /** Ort nach dem Anteil [f] der Strecke. */
    fun at(f: Double): Pair<Float, Float> {
        val m = f.coerceIn(0.0, 1.0) * cum.last(); var i = cum.asList().binarySearch(m); if (i < 0) i = -i - 1
        if (i <= 0) return xy.first(); if (i >= xy.size) return xy.last()
        val u = ((m - cum[i - 1]) / (cum[i] - cum[i - 1]).coerceAtLeast(1e-6)).toFloat()
        return (xy[i - 1].first + (xy[i].first - xy[i - 1].first) * u) to (xy[i - 1].second + (xy[i].second - xy[i - 1].second) * u)
    }
}

private fun picture(pts: List<RouteShape.Point>, e: Effort?, km: Double?, w: Float, h: Float): RoutePicture {
    val xy = RouteShape.project(pts, w, h, minOf(110f, h * 0.16f))
    val cum = DoubleArray(pts.size); for (i in 1 until pts.size) cum[i] = cum[i - 1] + RouteShape.meters(pts[i - 1], pts[i])
    val total = cum.last().coerceAtLeast(1e-6)
    val tones = FloatArray(pts.size) { i -> val f = (cum[i] + cum[maxOf(0, i - 1)]) / 2 / total; if (e == null) 0.62f else if (km != null) e.byKm(f * km) else e.at(f) }
    return RoutePicture(w, h, xy, cum, tones, Contours.of(xy, w, 0f, h))
}
private const val PER_DP = 2.7f

/** Anteil der Strecke an einer Stelle der Zeit (0..1). */
private fun routeFraction(d: RideStream.Data?, km: Double?, f: Float): Double {
    if (d == null || km == null) return f.toDouble()
    val i = RideStream.index(d, f); return ((i downTo 0).firstNotNullOfOrNull { d.km[it] } ?: 0.0) / km
}

/**
 * Kopf einer Einheit mit GPS: die Strecke groß über die ganze Breite, gefärbt nach Anstrengung, darunter Name, Werte und
 * das Höhenprofil. Mit dem Finger über das Profil fahren bewegt den Punkt auf der Strecke; [sel] gilt auch für die Diagramme darunter.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteHero(a: JSONObject, route: RouteUi, d: RideStream.Data?, sel: MutableState<Float?>, planTitle: String? = null, bleed: Boolean = true, line: String? = null) {
    val kind = health.athletedata.app.WeekShareBuilder.sportKey(a.str("sportType")); val st = sport(a.str("sportType") ?: "")
    val light = ThemeState.light; val ramp = remember(kind, light) { Ramps.of(kind, light) }
    val effort = remember(d, kind) { Effort.of(kind, d) }
    val km = remember(d) { d?.km?.lastOrNull { it != null }?.takeIf { it > 0 } }
    Column(Modifier.fillMaxWidth()) {
        // Die Seite hat 16 dp Rand; das Bild geht darüber hinaus bis an die Bildschirmkante
        BoxWithConstraints(if (!bleed) Modifier.fillMaxWidth() else Modifier.layout { m, c ->
            val extra = 16.dp.roundToPx(); val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * extra, maxWidth = c.maxWidth + 2 * extra))
            layout(c.maxWidth, p.height) { p.place(-extra, 0) }
        }) {
            val hDp = 300.dp; val vw = maxWidth.value * PER_DP; val vh = hDp.value * PER_DP
            var pic by remember(route.points, d, vw) { mutableStateOf(if (route.points.size >= 2 && !Motion.enabled) picture(route.points, effort, km, vw, vh) else null) }
            // Höhenlinien und Färbung im Hintergrund rechnen, damit die Seite beim Öffnen nicht ruckelt
            LaunchedEffect(route.points, d, vw) { if (pic == null && route.points.size >= 2) pic = withContext(Dispatchers.Default) { picture(route.points, effort, km, vw, vh) } }
            val bg = Bg; val ink = TextPrimary; val accent = Color(ramp[2]); val faint = Color(if (light) ramp[2] else ramp[1])
            val cd = t("Strecke", "Route") + (effort?.let { t(", gefärbt nach ${it.label}", ", coloured by ${it.label.lowercase()}") } ?: "")
            val path = remember(pic) { pic?.let { p -> Path().apply { p.xy.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) } } } }
            Canvas(Modifier.fillMaxWidth().height(hDp).semantics { contentDescription = cd }) {
                if (!light) drawRect(Brush.radialGradient(listOf(Color(ramp[0]).copy(alpha = 0.40f), Color.Transparent), center = Offset(size.width / 2, size.height * 0.5f), radius = size.width * 0.62f))
                val p = pic ?: return@Canvas
                val k = size.width / p.w
                scale(k, k, Offset.Zero) {
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeCap = android.graphics.Paint.Cap.ROUND }
                    p.lines.forEach { l ->
                        paint.color = (android.graphics.Color.rgb((faint.red * 255).toInt(), (faint.green * 255).toInt(), (faint.blue * 255).toInt()) and 0x00FFFFFF) or (((if (l.major) 0x78 else 0x46) * l.fade * l.fade).toInt() shl 24)
                        paint.strokeWidth = if (l.major) 2.4f else 1.8f
                        drawContext.canvas.nativeCanvas.drawLines(l.pts, paint)
                    }
                }
                // Oben und unten weich auslaufen
                drawRect(Brush.verticalGradient(0f to bg, 0.18f to bg.copy(alpha = 0f), 0.80f to bg.copy(alpha = 0f), 1f to bg))
                if (!bleed) drawRect(Brush.horizontalGradient(0f to bg, 0.12f to bg.copy(alpha = 0f), 0.88f to bg.copy(alpha = 0f), 1f to bg))
                scale(k, k, Offset.Zero) {
                    path?.let {
                        if (!light) listOf(46f to 0.06f, 32f to 0.09f).forEach { (w, al) -> drawPath(it, accent.copy(alpha = al), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                        drawPath(it, bg, style = Stroke(27f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    for (i in 1 until p.xy.size) drawLine(Color(Ramps.tone(ramp, p.tones[i])), Offset(p.xy[i - 1].first, p.xy[i - 1].second), Offset(p.xy[i].first, p.xy[i].second), 14f, StrokeCap.Round)
                    fun dot(x: Float, y: Float, r: Float, w: Float) { drawCircle(bg, r + w, Offset(x, y)); drawCircle(ink, r, Offset(x, y), style = Stroke(w)) }
                    val f = sel.value
                    if (f == null) dot(p.xy[0].first, p.xy[0].second, 13f, 5f)
                    else p.at(routeFraction(d, km, f)).let { (x, y) -> dot(x, y, 25f, 9f) }
                }
            }
        }
        Column(Modifier.padding(horizontal = 4.dp)) {
            val start = a.num("startTimeSec")?.let { java.time.Instant.ofEpochSecond(it.toLong()).atZone(java.time.ZoneId.systemDefault()).toLocalTime() }
                ?.let { x -> t("%02d:%02d Uhr", "%02d:%02d").format(x.hour, x.minute) }
            Text(androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = st.color, fontWeight = FontWeight.SemiBold)); append(st.name); pop()
                listOfNotNull(prettyDate(a.str("date")), start, sourceLabel(a.str("source"))).forEach { append(" · "); append(it) }
            }, color = TextSecondary, fontSize = TextSize.Footnote)
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.Bottom) {
                Text(a.str("name") ?: st.name, color = TextPrimary, fontSize = 34.sp, lineHeight = 36.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                health.athletedata.app.Units.display(a.str("distanceDisplay"), a.str("sportType"))?.let { v ->
                    val n = v.substringBefore(" "); val u = v.substringAfter(" ", "")
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.Bottom) {
                        Text(n, color = TextPrimary, fontSize = 34.sp, lineHeight = 36.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        if (u.isNotEmpty()) Text(" $u", color = TextSecondary, fontSize = 18.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            }
            if (planTitle != null) { Spacer(Modifier.height(8.dp)); Pill(t("✓ Geplant: $planTitle", "✓ Planned: $planTitle"), st.color) }
            line?.let { Spacer(Modifier.height(10.dp)); OneLineCard(it, st.color) }
            Spacer(Modifier.height(12.dp)); Hairline(); Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric(t("Zeit", "Time"), prettyDuration(durationToMin(a.str("durationDisplay")) ?: a.num("elapsedSec")?.div(60)), Modifier.weight(1f), size = 18)
                val pace = if (kind == "ride") null else paceText(a, kind == "swim")
                when {
                    pace != null -> Metric(if (kind == "swim") "Pace /100" else "Pace /km", pace.substringBefore(" "), Modifier.weight(1f), size = 18)
                    a.num("avgPower") != null -> Metric(t("Ø Leistung", "Avg power"), "${a.num("avgPower").fmt()} W", Modifier.weight(1f), size = 18)
                    else -> Metric(t("Ø Puls", "Avg HR"), a.num("avgHr")?.fmt() ?: "–", Modifier.weight(1f), size = 18)
                }
                if (pace != null || a.num("avgPower") != null) Metric(t("Ø Puls", "Avg HR"), a.num("avgHr")?.fmt() ?: "–", Modifier.weight(1f), size = 18)
                a.num("elevationGainM")?.let { Metric(t("Anstieg", "Climb"), "${it.fmt()} m", Modifier.weight(1f), size = 18) }
                    ?: Metric(t("Belastung", "Load"), a.num("trainingLoad")?.fmt() ?: "–", Modifier.weight(1f), size = 18)
            }
            if (d != null) RouteProfile(d, effort, ramp, km, sel)
        }
    }
}

/** Höhenprofil aus Strichen (ohne nennenswerte Höhen: der Verlauf der Anstrengung), zum Durchfahren mit dem Finger. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteProfile(d: RideStream.Data, e: Effort?, ramp: IntArray, km: Double?, sel: MutableState<Float?>) {
    val alt = remember(d) { d.alt.filterNotNull() }
    val hills = d.has(d.alt) && alt.max() - alt.min() >= 8
    if (!hills && e == null) return
    val lo = if (hills) alt.min() else 0.0; val hi = if (hills) alt.max() else 1.0
    Spacer(Modifier.height(22.dp))
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (hills) t("Höhe ${lo.fmt()}–${hi.fmt()} m", "Elevation ${lo.fmt()}–${hi.fmt()} m") else t("Verlauf", "Timeline"), color = TextSecondary, fontSize = TextSize.Caption)
        if (e != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(e.label, color = TextPrimary, fontSize = TextSize.Caption); Text(e.lo, color = TextSecondary, fontSize = TextSize.Caption)
            Canvas(Modifier.size(44.dp, 5.dp)) { drawRoundRect(Brush.horizontalGradient(ramp.map { Color(it) }), cornerRadius = CornerRadius(2.dp.toPx())) }
            Text(e.hi, color = TextSecondary, fontSize = TextSize.Caption)
        }
    }
    val measurer = rememberTextMeasurer(); val ink = TextPrimary; val on = OnText; val sub = TextSecondary
    val tip = TextStyle(color = on, fontSize = 15.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
    val axis = TextStyle(color = sub, fontSize = TextSize.Label)
    val f = sel.value
    fun words(x: Float) = listOfNotNull(RideStream.where(d, x), RideStream.at(d, d.watts, x)?.takeIf { d.has(d.watts) }?.let { "${it.fmt()} W" },
        RideStream.at(d, d.speed, x)?.takeIf { e?.label == "Pace" }?.let { "${RideStream.pace(it)} /km" }, RideStream.at(d, d.hr, x)?.takeIf { d.has(d.hr) }?.let { "${it.fmt()} bpm" }).joinToString(" · ")
    val hint = t("Mit dem Finger über das Profil fahren: Der Punkt fährt auf der Strecke mit.", "Slide your finger along the profile: the dot follows the route.")
    Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(132.dp)
        .semantics { contentDescription = (if (hills) t("Höhenprofil. ", "Elevation profile. ") else t("Verlauf der Einheit. ", "Session timeline. ")) + (f?.let { words(it) } ?: hint) }
        .scrub(f != null) { sel.value = it }) {
        val top = 36.dp.toPx(); val base = size.height - 18.dp.toPx(); val n = (size.width / 3.4.dp.toPx()).toInt().coerceIn(40, 260); val dx = size.width / n
        val v = if (hills) RideStream.buckets(d, d.alt, n) else List(n) { (e?.at?.invoke((it + 0.5) / n) ?: 0.5f).toDouble() }
        v.forEachIndexed { i, raw ->
            val y = raw ?: return@forEachIndexed; val x = (i + 0.5f) / n
            val h = (0.20f + 0.80f * ((y - lo) / (hi - lo).coerceAtLeast(1e-6)).toFloat().coerceIn(0f, 1f)) * (base - top)
            drawLine(Color(Ramps.tone(ramp, e?.at?.invoke(x.toDouble()) ?: 0.6f)).copy(alpha = if (f == null || x <= f) 1f else 0.40f), Offset(x * size.width, base - h), Offset(x * size.width, base), dx * 0.56f, StrokeCap.Round)
        }
        val end = measurer.measure(km?.let { "${it.fmt(if (it < 10) 1 else 0)} km" } ?: RideStream.clock(d.duration.toDouble()), axis)
        drawText(measurer.measure("0", axis), topLeft = Offset(0f, size.height - end.size.height)); drawText(end, topLeft = Offset(size.width - end.size.width, size.height - end.size.height))
        if (f != null) {
            val x = f * size.width; drawLine(ink, Offset(x, top - 6.dp.toPx()), Offset(x, base), 1.6.dp.toPx(), StrokeCap.Round)
            val l = measurer.measure(words(f), tip, maxLines = 1, softWrap = false); val bw = l.size.width + 22.dp.toPx(); val bh = 28.dp.toPx()
            val bx = (x - bw / 2).coerceIn(0f, (size.width - bw).coerceAtLeast(0f))
            drawRoundRect(ink, Offset(bx, 0f), Size(bw, bh), CornerRadius(8.dp.toPx())); drawText(l, topLeft = Offset(bx + 11.dp.toPx(), (bh - l.size.height) / 2))
        }
    }
    if (f == null) Text(hint, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
}
