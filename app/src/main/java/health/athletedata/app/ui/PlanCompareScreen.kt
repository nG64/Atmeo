package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import health.athletedata.app.PlanCompare
import health.athletedata.app.RideStream
import health.athletedata.app.Units
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Lädt den Verlauf nur, wenn der Plan überhaupt zwei Schritte mit Zielen hat, und nutzt den schon geladenen mit. */
@Composable internal fun PlanCompareSlot(vm: AppViewModel, json: JSONObject, plan: JSONObject?) {
    val act = json.optJSONObject("activity") ?: return
    val session = plan ?: return
    val id = act.optString("sourceActivityId").takeIf { it.isNotBlank() } ?: return
    val streams by vm.intervalStreams.collectAsState(); val perf by vm.perf.collectAsState()
    val wanted = remember(session, perf) { PlanCompare.planSteps(session, vm.ftp()).count { it.lo != null } >= 2 }
    if (!wanted) return
    val seconds = Units.seconds(act)
    LaunchedEffect(id) { vm.loadIntervalStream(id, act.optString("source").takeIf { it.isNotBlank() }, seconds) }
    val stream = streams[id] ?: return
    val result by produceState<PlanCompare.Result?>(null, session, stream, perf) {
        value = withContext(Dispatchers.Default) { PlanCompare.compare(session, RideStream.parse(stream), vm.ftp(), seconds) }
    }
    result?.let { PlanCompareContent(session.optString("title"), it) }
}

@Composable fun PlanCompareContent(title: String, r: PlanCompare.Result) = DarkCard(Modifier.fillMaxWidth()) {
    Caps(if (title.isBlank()) t("Soll und Ist", "Plan vs. actual") else title); Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(t("${r.hits} von ${r.judged}", "${r.hits} of ${r.judged}"), color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        TrText(t("Schritte im Zielbereich", "steps on target"), Modifier.padding(bottom = 6.dp))
    }
    Spacer(Modifier.height(12.dp))
    val good = RecGreen; val off = RecYellow; val band = TextSecondary.copy(alpha = 0.22f); val free = TextSecondary.copy(alpha = 0.6f)
    // Achse: alle Ziele und der Großteil der Messwerte; bei Pace ist oben schneller
    val values = r.points.map { it.second }.sorted()
    val lows = r.steps.mapNotNull { it.lo } + values[(values.size * 0.04).toInt()]
    val highs = r.steps.mapNotNull { it.hi } + values[(values.size * 0.96).toInt().coerceAtMost(values.lastIndex)]
    val min = lows.min() * 0.95; val max = highs.max() * 1.05
    val label = t("Verlauf gegen Zielbereich", "Actual against target") + ". " + r.sentence
    Canvas(Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = label }) {
        val total = r.duration.toFloat()
        fun x(sec: Int) = (sec / total).coerceIn(0f, 1f) * size.width
        fun y(v: Double): Float { val f = ((v - min) / (max - min)).toFloat().coerceIn(0f, 1f); return if (r.pace) f * size.height else size.height - f * size.height }
        r.steps.forEach { s ->
            if (s.lo == null) return@forEach
            val a = y(s.lo); val b = y(s.hi!!); val left = x(s.start + r.offset) + 1.dp.toPx(); val right = x(s.start + r.offset + s.seconds) - 1.dp.toPx()
            if (right > left) drawRect(band, Offset(left, minOf(a, b)), Size(right - left, kotlin.math.abs(a - b).coerceAtLeast(4.dp.toPx())))
        }
        var before: Offset? = null; var last = 0; var i = 0
        r.points.forEach { (sec, v) ->
            while (i < r.steps.lastIndex && sec >= r.steps[i].start + r.steps[i].seconds + r.offset) i++
            val s = r.steps[i]
            // Die Übergänge zwischen zwei Schritten bleiben grau, erst danach wird beurteilt
            val inStep = sec >= s.start + r.offset + minOf(15, s.seconds / 4) && sec < s.start + s.seconds + r.offset - minOf(10, s.seconds / 4) && s.lo != null
            val color = if (!inStep) free else if (v >= s.lo!! * 0.98 && v <= s.hi!! * 1.05) good else off
            val p = Offset(x(sec), y(v))
            if (sec - last <= 30) before?.let { drawLine(color, it, p, 2.dp.toPx(), StrokeCap.Round) }
            before = p; last = sec
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text("Start", color = TextSecondary, fontSize = TextSize.Caption)
        Text(if (r.pace) t("Grau: Zielbereich Pace", "Grey: target pace") else t("Grau: Zielbereich in Watt", "Grey: target watts"), color = TextSecondary, fontSize = TextSize.Caption, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Text("${r.duration / 60} min", color = TextSecondary, fontSize = TextSize.Caption)
    }
    Spacer(Modifier.height(6.dp))
    IconLine(Sym.Idea, r.sentence, TextPrimary, iconColor = Accent)
}
