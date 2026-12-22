package health.athletedata.app.ui

import androidx.compose.material.icons.filled.EmojiEvents
import health.athletedata.app.objects

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.I18n
import health.athletedata.app.SwimBests
import health.athletedata.app.t
import org.json.JSONObject
import kotlin.math.ln
import kotlin.math.roundToInt

private val Gold = Color(0xFFFFC53D)
private val RideC = Color(0xFF1ED67A)
private val RunC = Color(0xFFFF8A3D)
private val SwimC = Color(0xFF3FC1E8)

/** Ein Punkt der Kurve: Dauer in s, Wert 90 Tage, Wert 12 Monate (Watt oder s/km). */
data class BestPoint(val sec: Int, val v90: Double?, val v365: Double?)

private fun points(c: JSONObject, k90: String, k365: String): List<BestPoint> {
    fun map(o: JSONObject?) = o?.optJSONArray("points")?.let { a -> a.objects() }.orEmpty()
        .associate { it.optInt("durationSec") to it.optDouble("bestValue").takeIf { v -> !v.isNaN() && v > 0 } }
    val a = map(c.optJSONObject(k90)); val b = map(c.optJSONObject(k365))
    return (a.keys + b.keys).toSortedSet().map { BestPoint(it, a[it], b[it]) }
}

private fun dur(sec: Int) = when { sec < 3600 -> "${sec / 60} min"; sec % 3600 == 0 -> "${sec / 3600} h"; else -> "${sec / 3600}:${"%02d".format(sec % 3600 / 60)} h" }
private fun pace(sec: Double) = "${sec.toInt() / 60}:${"%02d".format((sec % 60).roundToInt().coerceAtMost(59))}"
private fun mmss(sec: Double): String { val r = sec.roundToInt(); return if (r >= 3600) "${r / 3600}:${"%02d".format(r % 3600 / 60)}:${"%02d".format(r % 60)}" else "${r / 60}:${"%02d".format(r % 60)}" }

/** Bestwerte: Highlights oben, Umschalter Rad · Laufen · Schwimmen, Kurve und Balken je Dauer. */
@Composable
fun BestsContent(c: JSONObject, swim: SwimBests.Summary? = null, storedCss: Double? = null, weightKg: Double? = null, perf: JSONObject? = null, startSport: Int? = null) = Scroll {
    val ride = points(c, "power90", "power365")
    val run = points(c, "pace90", "pace365")
    val hasSwim = swim != null && swim.best365.isNotEmpty()
    val sports = listOfNotNull(if (ride.isNotEmpty()) 0 else null, if (run.isNotEmpty()) 1 else null, if (hasSwim) 2 else null)
    if (sports.isEmpty() && swim == null) {
        EmptyCard(androidx.compose.material.icons.Icons.Filled.EmojiEvents, t("Noch keine Bestwerte", "No bests yet"), t("Sie entstehen aus deinen Einheiten mit Leistung, Pace oder Bahnzeiten.", "They come from sessions with power, pace or pool lengths."))
        return@Scroll
    }
    Highlights(ride, run, swim, weightKg, perf)
    var sel by rememberSaveable { mutableIntStateOf(startSport ?: sports.firstOrNull() ?: 2) }
    Segmented(listOf(t("Rad", "Bike"), t("Laufen", "Run"), t("Schwimmen", "Swim")), sel) { sel = it }
    when (sel) {
        0 -> if (ride.isEmpty()) Empty(t("Keine Einheiten mit Leistungsmesser.", "No sessions with a power meter.")) else {
            CurveCard(t("Leistungskurve", "Power curve"), ride, RideC, pace = false, info = Info.BEST_POWER)
            RowsCard(t("Rad · Bestwerte 90 Tage", "Bike · bests 90 days"), ride, RideC, pace = false)
        }
        1 -> if (run.isEmpty()) Empty(t("Keine Läufe mit Pace.", "No runs with pace.")) else {
            CurveCard(t("Pace-Kurve", "Pace curve"), run, RunC, pace = true, info = Info.BEST_PACE)
            RowsCard(t("Laufen · Bestwerte 90 Tage", "Run · bests 90 days"), run, RunC, pace = true)
        }
        else -> SwimTiles(swim, storedCss)
    }
}

@Composable
private fun Empty(text: String) = DarkCard { Text(text, color = TextSecondary, fontSize = TextSize.Footnote) }

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(CardBg2).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            Text(o, color = if (i == selected) TextPrimary else TextSecondary, fontSize = TextSize.Footnote, fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (i == selected) CardBg else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 8.dp))
        }
    }
}

@Composable
private fun Highlights(ride: List<BestPoint>, run: List<BestPoint>, swim: SwimBests.Summary?, weightKg: Double?, perf: JSONObject?) {
    data class H(val label: String, val value: String, val unit: String, val sub: String, val trend: String, val good: Boolean, val color: Color)
    val list = mutableListOf<H>()
    ride.firstOrNull { it.sec == 1200 }?.let { p ->
        val v = p.v90 ?: p.v365 ?: return@let
        val best = p.v365 != null && p.v90 != null && p.v90 >= p.v365 - 0.5
        val pct = if (p.v90 != null && p.v365 != null) ((p.v90 / p.v365 - 1) * 100).roundToInt() else null
        list += H(t("Rad 20 min", "Bike 20 min"), "${v.roundToInt()}", "W", weightKg?.let { String.format(I18n.locale, "%.1f W/kg", v / it) } ?: t("90 Tage", "90 days"),
            if (best) t("★ Bestwert", "★ Best") else pct?.let { t("$it % zum Bestwert", "$it % to best") } ?: "", best, RideC)
    }
    // Laufen: 10 km aus den Renn-Äquivalenten, sonst die 20-min-Pace
    val eq10 = perf?.optJSONObject("running")?.optJSONObject("raceEquivalents")?.optString("10k")?.takeIf { it.isNotBlank() }
        ?.let { health.athletedata.app.TriEstimate.parseHms(it) }
    val r20 = run.firstOrNull { it.sec == 1200 }
    if (eq10 != null) {
        val best = r20?.let { it.v90 != null && it.v365 != null && it.v90 <= it.v365 + 0.5 } == true
        list += H(t("Lauf 10 km", "Run 10 km"), pace(eq10 / 10), "/km", "≈ ${mmss(eq10)} min", if (best) t("★ in Bestform", "★ at your best") else t("geschätzt", "estimated"), best, RunC)
    } else r20?.let { p ->
        val v = p.v90 ?: p.v365 ?: return@let
        val best = p.v365 != null && p.v90 != null && p.v90 <= p.v365 + 0.5
        val diff = if (p.v90 != null && p.v365 != null) (p.v90 - p.v365).roundToInt() else null
        list += H(t("Lauf 20 min", "Run 20 min"), pace(v), "/km", t("90 Tage", "90 days"),
            if (best) t("★ Bestwert", "★ Best") else diff?.let { t("$it s langsamer", "$it s slower") } ?: "", best, RunC)
    }
    swim?.css?.let { css ->
        val b200 = swim.best90[200]; val b400 = swim.best90[400]
        val best = b200 != null && b400 != null && swim.best365[200]?.let { b200.sec <= it.sec + 0.5 } == true && swim.best365[400]?.let { b400.sec <= it.sec + 0.5 } == true
        list += H(t("Swim CSS", "Swim CSS"), pace(css), "/100", t("aus 200 + 400 m", "from 200 + 400 m"), if (best) t("★ Bestwert", "★ Best") else "", best, SwimC)
    }
    if (list.isEmpty()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { h ->
            Column(Modifier.weight(1f).card().padding(top = 0.dp)
                .semantics { contentDescription = "${h.label}: ${h.value} ${h.unit}, ${h.trend}" }) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(h.color))
                Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Caps(h.label)
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                        FitText(h.value, androidx.compose.ui.text.TextStyle(fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold), TextPrimary)
                        Text(h.unit, color = TextSecondary, fontSize = TextSize.Caption, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
                    }
                    Text(h.sub, color = TextSecondary, fontSize = TextSize.Label, maxLines = 1)
                    if (h.trend.isNotBlank()) Text(h.trend, color = if (h.good) RecGreen else RecYellow, fontSize = TextSize.Label, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** Kurve: 90 Tage als volle Linie, 12 Monate gestrichelt, x logarithmisch nach Dauer. Bei Pace ist „oben“ schneller. */
@Composable
private fun CurveCard(title: String, pts: List<BestPoint>, color: Color, pace: Boolean, info: Info) {
    DarkCard {
        Caps(title, info = info)
        Spacer(Modifier.height(10.dp))
        val all = pts.flatMap { listOfNotNull(it.v90, it.v365) }
        if (all.size < 2) return@DarkCard
        val lo = all.min(); val hi = all.max()
        val xs = pts.map { ln(it.sec.toDouble()) }; val x0 = xs.min(); val x1 = xs.max().coerceAtLeast(x0 + 0.01)
        val grey = TextSecondary; val track = Track
        Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = title }) {
            val w = size.width; val h = size.height
            fun x(i: Int) = ((xs[i] - x0) / (x1 - x0)).toFloat() * (w - 16f) + 8f
            fun y(v: Double): Float { val f = ((v - lo) / (hi - lo).coerceAtLeast(1e-6)).toFloat(); return if (pace) 10f + f * (h - 20f) else h - 10f - f * (h - 20f) }
            for (k in 0..2) drawLine(track, Offset(0f, 10f + k * (h - 20f) / 2), Offset(w, 10f + k * (h - 20f) / 2), 2f)
            fun line(sel: (BestPoint) -> Double?, c: Color, dashed: Boolean, width: Float) {
                val p = Path(); var first = true
                pts.forEachIndexed { i, pt -> sel(pt)?.let { v -> if (first) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v)); first = false } }
                drawPath(p, c, style = Stroke(width, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null))
            }
            line({ it.v365 }, grey, true, 4f)
            line({ it.v90 }, color, false, 7f)
            pts.forEachIndexed { i, pt ->
                val a = pt.v90; val b = pt.v365
                if (a != null && b != null && (if (pace) a <= b + 0.5 else a >= b - 0.5)) drawCircle(Gold, 8f, Offset(x(i), y(a)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(dur(pts.first().sec), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
            Text(dur(pts.last().sec), color = TextSecondary, fontSize = TextSize.Label)
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(14.dp).height(3.dp).background(color)); Text(t("  letzte 90 Tage   ", "  last 90 days   "), color = TextSecondary, fontSize = TextSize.Label)
            Box(Modifier.width(14.dp).height(3.dp).background(TextSecondary)); Text(t("  12 Monate   ", "  12 months   "), color = TextSecondary, fontSize = TextSize.Label)
            Box(Modifier.width(8.dp).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(Gold)); Text(t("  Bestwert", "  best"), color = TextSecondary, fontSize = TextSize.Label)
        }
    }
}

@Composable
private fun RowsCard(title: String, pts: List<BestPoint>, color: Color, pace: Boolean) {
    DarkCard {
        Caps(title)
        pts.forEachIndexed { i, p ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Track))
            val cur = p.v90; val best = p.v365
            val ratio = if (cur != null && best != null) (if (pace) best / cur else cur / best) else null
            val isBest = ratio != null && ratio >= 0.999
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(dur(p.sec), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.width(60.dp))
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    ratio?.let { ProgressBar(it.toFloat(), color) }
                    Text(when {
                        isBest -> t("★ Bestwert", "★ Best")
                        ratio != null -> t("${(ratio * 100).roundToInt()} % vom Bestwert · ", "${(ratio * 100).roundToInt()} % of best · ") + (if (pace) "${pace(best!!)} /km" else "${best!!.roundToInt()} W")
                        cur == null -> t("in 90 Tagen keiner", "none in 90 days") + (best?.let { " · " + if (pace) "${pace(it)} /km" else "${it.roundToInt()} W" } ?: "")
                        else -> ""
                    }, color = if (isBest) Gold else TextSecondary, fontSize = TextSize.Label, fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 3.dp))
                }
                Text(cur?.let { if (pace) "${pace(it)} /km" else "${it.roundToInt()} W" } ?: "–", color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
        }
        Text(t("Balken = wie nah am 12-Monats-Bestwert. ★ = aktueller Wert ist auch dein bester der letzten 12 Monate.",
            "Bar = how close to your 12-month best. ★ = current value is also your best of the last 12 months."), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SwimTiles(sw: SwimBests.Summary?, storedCss: Double?) {
    if (sw == null || (sw.total == 0 && sw.swims == 0)) { Empty(t("Noch keine Schwimmeinheiten mit Bahnen.", "No swims with lengths yet.")); return }
    DarkCard {
        Caps(t("Schwimmen · beste Zeiten 90 Tage", "Swim · best times 90 days"), info = Info.BEST_SWIM)
        if (sw.loaded < sw.total) Text(t("Lade Schwimmeinheiten ${sw.loaded}/${sw.total} …", "Loading swims ${sw.loaded}/${sw.total} …"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
        if (sw.best365.isEmpty() && sw.loaded >= sw.total) {
            Text(t("Keine Bahnen mit Zeiten gefunden – Bestzeiten gibt es für Becken-Schwimmen mit Bahnerkennung der Uhr.",
                "No timed lengths found – best times need pool swims with length detection on the watch."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
            return@DarkCard
        }
        Spacer(Modifier.height(10.dp))
        val ds = SwimBests.distances.filter { sw.best365.containsKey(it) }.take(4)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ds.forEach { d ->
                val a = sw.best90[d]; val b = sw.best365[d]
                val pr = a != null && b != null && a.sec <= b.sec + 0.5
                Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)
                    .then(if (pr) Modifier.background(Gold.copy(alpha = 0.10f)) else Modifier).padding(vertical = 9.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (d >= 1000) "${d / 1000.0} km".replace(".0", "").replace('.', ',') else "$d m", color = TextSecondary, fontSize = TextSize.Label)
                    Text((a ?: b)?.let { mmss(it.sec) } ?: "–", color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text((if (pr) "★ " else "") + ((a ?: b)?.let { pace(it.pacePer100) } ?: ""), color = if (pr) Gold else TextSecondary, fontSize = TextSize.Label, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val longest = sw.longest90 ?: sw.longest365
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable fun box(label: String, v: String, sub: String, info: Info? = null) =
                Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(9.dp)) {
                    Caps(label, info = info); Text(v, color = TextPrimary, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                    Text(sub, color = TextSecondary, fontSize = TextSize.Label, maxLines = 1)
                }
            box(t("Am Stück", "Non-stop"), longest?.let { if (it.distM >= 1000) String.format(I18n.locale, "%,d m", it.distM) else "${it.distM} m" } ?: "–",
                longest?.let { pace(it.sec / it.distM * 100) + " /100" } ?: "")
            box("CSS", sw.css?.let { pace(it) } ?: "–", t("aus 200 + 400 m", "from 200 + 400 m"), Info.CSS)
            box(t("Schwelle", "Threshold"), storedCss?.let { pace(it) } ?: "–", "athletedata")
        }
        Text(t("Nur Kraul-Bahnen am Stück ohne Pause, aus ${sw.swims} Einheiten. ★ = bester Wert der letzten 12 Monate.",
            "Only freestyle lengths swum non-stop, from ${sw.swims} sessions. ★ = best of the last 12 months."), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 10.dp))
    }
}
