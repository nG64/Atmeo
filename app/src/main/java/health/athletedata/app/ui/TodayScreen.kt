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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material3.HorizontalDivider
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
    "go_hard" -> "Bereit für hartes Training"
    "steady" -> "Normales Training"
    "easy" -> "Heute eher locker"
    "rest" -> "Erholung priorisieren"
    else -> "–"
}

private fun verdictColor(v: String?) = when (v) {
    "go_hard", "steady" -> RecGreen
    "easy" -> RecYellow
    "rest" -> RecRed
    else -> TextSecondary
}

private fun formLabel(s: String?): String {
    val k = s?.lowercase()?.replace(' ', '_')?.replace('-', '_') ?: return "–"
    return when (k) {
        "very_fresh" -> "Sehr frisch"
        "fresh" -> "Frisch"
        "slightly_fresh" -> "Leicht frisch"
        "neutral" -> "Neutral"
        "optimal", "productive", "optimal_training" -> "Optimal"
        "slightly_tired", "slightly_fatigued" -> "Leicht müde"
        "tired", "fatigued" -> "Müde"
        "very_tired", "very_fatigued" -> "Sehr müde"
        "overreaching", "high_risk" -> "Überlastet"
        "transition", "detraining" -> "Formverlust"
        else -> k.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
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
    LoadContent(state, modifier, onRetry = { vm.loadToday(force = true) }) { data -> TodayContent(data) }
}

@Composable
fun TodayContent(data: health.athletedata.app.TodayData) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Caps(prettyDate(data.readiness.str("as_of") ?: data.pmc.str("date")), Modifier.padding(top = 4.dp))
            Dials(data.readiness, data.pmc, data.sleep)
            data.readiness?.let { RecommendationCard(it) }
            KeyStats(data.readiness?.optJSONObject("context"), data.sleep)
            data.pmc?.let { PmcCard(it) }
            data.readiness?.optJSONObject("adjusted_zones")?.let { ZonesCard(it) }
            data.errors.forEach { Text(it, color = RecRed, fontSize = 12.sp) }
            Spacer(Modifier.height(16.dp))
        }
}

@Composable
private fun Dials(r: JSONObject?, p: JSONObject?, sleep: JSONObject?) {
    val readiness = r.num("readiness_score")
    val sleepScore = sleep.num("score")
    val tsb = p.num("tsb")
    DarkCard(padding = 16.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            DialStat(
                "Schlaf", sleepScore.fmt(), "%", ((sleepScore ?: 0.0) / 100).toFloat(), SleepPurple, 92.dp,
            )
            DialStat(
                "Bereitschaft", readiness.fmt(), "%", ((readiness ?: 0.0) / 100).toFloat(), verdictColor(r.str("verdict")), 150.dp,
            )
            DialStat(
                "Form", (if ((tsb ?: 0.0) > 0) "+" else "") + tsb.fmt(), null,
                (((tsb ?: 0.0) + 30) / 60).toFloat(), LoadBlue, 92.dp,
            )
        }
    }
}

@Composable
private fun RecommendationCard(r: JSONObject) {
    val verdict = r.str("verdict")
    val call = r.optJSONObject("readiness_call")
    DarkCard {
        Caps("Empfehlung", color = verdictColor(verdict))
        Spacer(Modifier.height(6.dp))
        Text(verdictLabel(verdict), color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        val callText = when (call.str("call")) {
            "train" -> "Dein Training kann wie geplant stattfinden."
            "reduce" -> "Reduziere heute Umfang oder Intensität."
            "rest" -> "Heute lieber pausieren."
            else -> null
        }
        callText?.let { Text(it, color = TextSecondary, fontSize = 14.sp) }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Erholung", "${r.num("recovery_score").fmt()} %", Modifier.weight(1f), color = recoveryColor(r.num("recovery_score")))
            Metric("Bereitschaft", "${r.num("readiness_score").fmt()} %", Modifier.weight(1f), color = verdictColor(verdict))
        }
        r.optJSONObject("recovery_components")?.let { comp ->
            Spacer(Modifier.height(14.dp))
            Caps("Was deine Erholung beeinflusst")
            Spacer(Modifier.height(6.dp))
            val names = mapOf("hrv" to "HRV", "rhr" to "Ruhepuls", "sleepContribution" to "Schlaf", "sleepDebt" to "Schlafschuld")
            val scale = comp.keys().asSequence().mapNotNull { comp.num(it)?.let(Math::abs) }.maxOrNull()?.coerceAtLeast(1.0) ?: 10.0
            comp.keys().forEach { k ->
                val v = comp.num(k) ?: return@forEach
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(names[k] ?: k, Modifier.width(100.dp), color = TextPrimary, fontSize = 14.sp)
                    // Balken: Mitte = 0, links negativ, rechts positiv
                    val f = (Math.abs(v) / scale).toFloat().coerceIn(0.03f, 1f)
                    Row(Modifier.weight(1f)) {
                        Row(Modifier.weight(1f)) {
                            if (v < 0) { Spacer(Modifier.weight(1f - f + 0.0001f)); ProgressBar(1f, RecRed, Modifier.weight(f)) }
                        }
                        Spacer(Modifier.width(2.dp))
                        Row(Modifier.weight(1f)) {
                            if (v >= 0) { ProgressBar(1f, RecGreen, Modifier.weight(f)); Spacer(Modifier.weight(1f - f + 0.0001f)) }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text((if (v > 0) "+" else "") + v.fmt(1), Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End, color = if (v >= 0) RecGreen else RecRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun KeyStats(c: JSONObject?, sleep: JSONObject?) {
    if (c == null && sleep == null) return
    DarkCard(padding = 14.dp) {
        Caps("Wichtige Werte", Modifier.padding(start = 4.dp, top = 4.dp))
        val (hrvCmp, hrvCol) = compareText(c.num("hrv"), c.num("hrv_baseline_60d"), higherIsBetter = true)
        StatLine(Icons.Filled.MonitorHeart, "HRV", "${c.num("hrv").fmt()} ms", hrvCmp, hrvCol, iconColor = RecGreen)
        Divider()
        val (rhrCmp, rhrCol) = compareText(c.num("resting_hr"), c.num("rhr_baseline_60d"), higherIsBetter = false)
        StatLine(Icons.Filled.Favorite, "Ruhepuls", "${c.num("resting_hr").fmt()} bpm", rhrCmp, rhrCol, iconColor = RecRed)
        Divider()
        StatLine(Icons.Filled.Air, "Atemfrequenz", "${c.num("respiratory_rate").fmt(1)} /min", iconColor = Teal)
        if (sleep != null) {
            Divider()
            StatLine(
                Icons.Filled.Bedtime, "Schlafdauer", minutesToHm(sleep.num("asleep_min")) + " h",
                "${sleep.str("bedtime") ?: "?"} – ${sleep.str("wake_time") ?: "?"}", iconColor = SleepPurple,
            )
        }
        c.num("sleep_debt_min")?.let {
            Divider()
            StatLine(Icons.Filled.HourglassBottom, "Schlafschuld", minutesToHm(it) + " h", "Nachholbedarf", iconColor = RecYellow)
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = Track, thickness = 0.5.dp)

@Composable
private fun PmcCard(p: JSONObject) {
    val tsb = p.num("tsb")
    DarkCard {
        Caps("Trainingszustand")
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric("Fitness", p.num("ctl").fmt(1), m, color = LoadBlue) },
            { m -> Metric("Ermüdung", p.num("atl").fmt(1), m, color = RecYellow) },
            { m -> Metric("Form", (if ((tsb ?: 0.0) > 0) "+" else "") + tsb.fmt(1), m, color = if ((tsb ?: 0.0) >= 0) RecGreen else RecRed) },
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(formLabel(p.str("form_status")), Teal)
            Pill("Trend " + trendLabel(p.str("fitness_trend")), LoadBlue)
            Pill("Rampe ${p.num("ramp_rate").fmt(1)}/Wo", TextSecondary)
        }
        p.optJSONObject("ctl_frame")?.let { f ->
            val lo = f.optJSONObject("low").num("ctl")
            val hi = f.optJSONObject("high").num("ctl")
            val cur = p.num("ctl")
            if (lo != null && hi != null && cur != null && hi > lo) {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("Fitness im Jahresvergleich", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${lo.fmt()} – ${hi.fmt()}", color = TextSecondary, fontSize = 12.sp)
                }
                ProgressBar(((cur - lo) / (hi - lo)).toFloat(), LoadBlue, Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun ZonesCard(z: JSONObject) {
    DarkCard {
        Caps("Deine Zonen heute")
        Spacer(Modifier.height(4.dp))
        Text("FTP ${z.num("ftp").fmt()} W · Schwelle Rad ${z.num("lthr").fmt()} · Lauf ${z.num("lthr_run").fmt()} bpm", color = TextSecondary, fontSize = 12.sp)
        val zoneColors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, Color(0xFFFF8A3D), RecRed, Color(0xFFB04DFF))
        listOf("hr" to "Puls Rad", "hr_run" to "Puls Laufen", "power" to "Leistung (Watt)").forEach { (key, label) ->
            val adj = z.optJSONObject(key)?.optJSONObject("adjusted") ?: return@forEach
            Spacer(Modifier.height(14.dp))
            Text(label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            val bounds = (1..6).mapNotNull { i -> adj.num("z${i}Max") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                var prev = 0.0
                (bounds + listOf<Double?>(null)).forEachIndexed { i, max ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        ProgressBar(1f, zoneColors[i % zoneColors.size], height = 5.dp)
                        Spacer(Modifier.height(4.dp))
                        Text("Z${i + 1}", color = TextSecondary, fontSize = 10.sp)
                        Text(if (max != null) max.fmt() else ">${prev.fmt()}", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (max != null) prev = max
                }
            }
        }
    }
}
