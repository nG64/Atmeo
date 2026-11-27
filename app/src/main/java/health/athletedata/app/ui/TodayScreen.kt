package health.athletedata.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONObject

private fun verdictLabel(v: String?) = when (v) {
    "go_hard" -> "Hart trainieren"
    "steady" -> "Normal trainieren"
    "easy" -> "Locker"
    "rest" -> "Erholung / reduzieren"
    else -> v ?: "–"
}

private fun verdictColor(v: String?) = when (v) {
    "go_hard" -> GoodGreen
    "steady" -> Teal
    "easy" -> WarnAmber
    "rest" -> BadRed
    else -> Color.Gray
}

private fun formLabel(s: String?) = when (s) {
    "fresh" -> "frisch"
    "neutral" -> "neutral"
    "optimal" -> "optimal"
    "tired" -> "müde"
    "very_tired", "overreaching" -> "sehr müde"
    "transition", "detraining" -> "Formverlust"
    else -> s ?: "–"
}

private fun trendLabel(s: String?) = when (s) {
    "rising", "increasing" -> "steigend"
    "falling", "decreasing", "declining" -> "fallend"
    "stable" -> "stabil"
    else -> s ?: "–"
}

@Composable
fun TodayScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.today.collectAsState()
    LoadContent(state, modifier, onRetry = { vm.loadToday(force = true) }) { data ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            data.readiness?.let { ReadinessCard(it) }
            data.readiness?.optJSONObject("context")?.let { VitalsCard(it) }
            data.pmc?.let { PmcCard(it) }
            data.readiness?.optJSONObject("adjusted_zones")?.let { ZonesCard(it) }
            data.errors.forEach { Text(it, color = BadRed, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun ReadinessCard(r: JSONObject) {
    val verdict = r.str("verdict")
    val call = r.optJSONObject("readiness_call")
    SectionCard("Bereitschaft · ${r.str("as_of") ?: ""}") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                r.num("readiness_score").fmt(),
                fontSize = 56.sp,
                fontWeight = FontWeight.Black,
                color = verdictColor(verdict),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(verdictLabel(verdict), style = MaterialTheme.typography.titleLarge, color = verdictColor(verdict))
                Text("Erholung: ${r.num("recovery_score").fmt()} / 100", style = MaterialTheme.typography.bodyMedium)
                r.str("night_of")?.let { Text("Nacht: $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
        ProgressBar((r.num("readiness_score") ?: 0.0).toFloat() / 100f, verdictColor(verdict), Modifier.padding(top = 8.dp))
        if (call != null) {
            Spacer(Modifier.height(12.dp))
            val c = call.str("call")
            Text(
                "Empfehlung: " + when (c) { "train" -> "Training wie geplant"; "reduce" -> "Training reduzieren"; "rest" -> "Pause"; else -> c ?: "–" },
                fontWeight = FontWeight.SemiBold,
            )
            call.str("why")?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        r.optJSONObject("recovery_components")?.let { comp ->
            Spacer(Modifier.height(12.dp))
            Text("Einflüsse auf die Erholung (Punkte)", style = MaterialTheme.typography.labelLarge)
            val names = mapOf("hrv" to "HRV", "rhr" to "Ruhepuls", "sleepContribution" to "Schlaf", "sleepDebt" to "Schlafschuld")
            comp.keys().forEach { k ->
                val v = comp.num(k) ?: return@forEach
                Row(Modifier.fillMaxWidth()) {
                    Text(names[k] ?: k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text((if (v > 0) "+" else "") + v.fmt(1), color = if (v >= 0) GoodGreen else BadRed)
                }
            }
        }
    }
}

@Composable
private fun VitalsCard(c: JSONObject) {
    SectionCard("Vitalwerte") {
        MetricRow(
            { m -> Metric("HRV", "${c.num("hrv").fmt()} ms", m, sub = "Ø ${c.num("hrv_baseline_60d").fmt()} · z ${c.num("hrv_z").fmt(1)}") },
            { m -> Metric("Ruhepuls", "${c.num("resting_hr").fmt()}", m, sub = "Ø ${c.num("rhr_baseline_60d").fmt()} · z ${c.num("rhr_z").fmt(1)}") },
        )
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric("Atemfrequenz", c.num("respiratory_rate").fmt(1), m, sub = "/min") },
            { m -> Metric("Schlafschuld", minutesToHm(c.num("sleep_debt_min")), m, sub = "Nachholbedarf") },
        )
    }
}

@Composable
private fun PmcCard(p: JSONObject) {
    val tsb = p.num("tsb")
    SectionCard("Fitness & Form") {
        MetricRow(
            { m -> Metric("Fitness (CTL)", p.num("ctl").fmt(1), m, color = CalmBlue) },
            { m -> Metric("Ermüdung (ATL)", p.num("atl").fmt(1), m, color = WarnAmber) },
            { m -> Metric("Form (TSB)", tsb.fmt(1), m, color = if ((tsb ?: 0.0) >= 0) GoodGreen else BadRed, sub = "Tagesbeginn") },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Form: ${formLabel(p.str("form_status"))} · Trend: ${trendLabel(p.str("fitness_trend"))} · Rampe: ${p.num("ramp_rate").fmt(2)}/Woche",
            style = MaterialTheme.typography.bodyMedium,
        )
        p.optJSONObject("ctl_frame")?.let { f ->
            val lo = f.optJSONObject("low").num("ctl")
            val hi = f.optJSONObject("high").num("ctl")
            val cur = p.num("ctl")
            if (lo != null && hi != null && cur != null && hi > lo) {
                Spacer(Modifier.height(10.dp))
                Text("CTL im Jahresvergleich (${lo.fmt(1)} – ${hi.fmt(1)})", style = MaterialTheme.typography.labelMedium)
                ProgressBar(((cur - lo) / (hi - lo)).toFloat(), CalmBlue, Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun ZonesCard(z: JSONObject) {
    SectionCard("Zonen heute") {
        z.str("rationale")?.let { Text(it, style = MaterialTheme.typography.bodySmall); Spacer(Modifier.height(8.dp)) }
        Text("FTP ${z.num("ftp").fmt()} W · LTHR Rad ${z.num("lthr").fmt()} · LTHR Lauf ${z.num("lthr_run").fmt()}", style = MaterialTheme.typography.bodyMedium)
        listOf("hr" to "Puls Rad", "hr_run" to "Puls Lauf", "power" to "Leistung (W)").forEach { (key, label) ->
            val adj = z.optJSONObject(key)?.optJSONObject("adjusted") ?: return@forEach
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
            var prev = 0.0
            val bounds = (1..6).mapNotNull { i -> adj.num("z${i}Max")?.let { i to it } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                bounds.forEach { (i, max) ->
                    Text("Z$i\n${prev.fmt()}–${max.fmt()}", style = MaterialTheme.typography.bodySmall)
                    prev = max
                }
                Text("Z${bounds.size + 1}\n>${prev.fmt()}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
