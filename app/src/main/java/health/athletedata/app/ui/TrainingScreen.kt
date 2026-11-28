package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONObject

private data class SportStyle(val name: String, val color: Color, val icon: ImageVector)

private val sports = mapOf(
    "Ride" to SportStyle("Radfahren", Teal, Icons.Filled.DirectionsBike),
    "Run" to SportStyle("Laufen", Color(0xFFFF8A3D), Icons.Filled.DirectionsRun),
    "Swim" to SportStyle("Schwimmen", LoadBlue, Icons.Filled.Pool),
    "Strength" to SportStyle("Kraft", Color(0xFFB07CFF), Icons.Filled.FitnessCenter),
    "Walk" to SportStyle("Gehen", Color(0xFF9BD34C), Icons.Filled.DirectionsWalk),
    "Row" to SportStyle("Rudern", Color(0xFFFF5CA8), Icons.Filled.Rowing),
)
private fun sport(s: String) = sports[s] ?: SportStyle(s, TextSecondary, Icons.Filled.SportsScore)

@Composable
fun TrainingScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.training.collectAsState()
    val days by vm.trainingDays.collectAsState()
    Column(modifier.fillMaxSize()) {
        ChipRow(listOf(14 to "2 Wochen", 28 to "4 Wochen", 84 to "12 Wochen"), days, { vm.loadTraining(it) })
        LoadContent(state, Modifier, onRetry = { vm.loadTraining(force = true) }) { data -> TrainingContent(data) }
    }
}

@Composable
fun TrainingContent(data: JSONObject) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                data.optJSONObject("range_totals")?.let { TotalsCard(it) }
                data.optJSONArray("weekly_volume")?.let { arr -> WeeksCard((0 until arr.length()).map { arr.getJSONObject(it) }) }
                data.optJSONObject("plan_adherence")?.let { PlanCard(it) }
                data.optJSONObject("hr_zones")?.let { HrZonesCard(it) }
                Spacer(Modifier.height(16.dp))
            }
}

@Composable
private fun TotalsCard(t: JSONObject) {
    DarkCard {
        Caps("${prettyDate(t.str("from"))} – ${prettyDate(t.str("to"))}")
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric("Stunden", t.num("hours").fmt(1), m, sub = "${t.num("hours_per_week").fmt(1)} pro Woche") },
            { m -> Metric("Einheiten", t.num("sessions").fmt(), m) },
            { m -> Metric("Belastung", t.num("load").fmt(), m, color = LoadBlue) },
        )
        val bySport = t.optJSONObject("by_sport")
        val dist = t.optJSONObject("by_sport_distance_display")
        if (bySport != null && bySport.length() > 0) {
            val entries = bySport.keys().asSequence().map { it to (bySport.num(it) ?: 0.0) }.sortedByDescending { it.second }.toList()
            val total = entries.sumOf { it.second }.coerceAtLeast(0.01)
            Spacer(Modifier.height(16.dp))
            StackedBar(entries.map { it.second.toFloat() to sport(it.first).color }, height = 10.dp)
            Spacer(Modifier.height(6.dp))
            entries.forEachIndexed { i, (s, h) ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
                val st = sport(s)
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(st.icon, null, tint = st.color, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(st.name, color = TextPrimary, fontSize = 15.sp)
                        dist.str(s)?.let { Text(it.replace(".", ",").replace("km", " km"), color = TextSecondary, fontSize = 12.sp) }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${h.fmt(1)} h", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("${(h / total * 100).fmt()} %", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeksCard(weeks: List<JSONObject>) {
    if (weeks.isEmpty()) return
    val maxH = weeks.maxOf { it.num("hours") ?: 0.0 }.coerceAtLeast(1.0)
    DarkCard {
        Caps("Stunden pro Woche")
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            weeks.forEach { w ->
                val partial = w.optBoolean("is_partial_week")
                val bySport = w.optJSONObject("by_sport")
                val segs = bySport?.keys()?.asSequence()?.map { (bySport.num(it) ?: 0.0) to sport(it).color }?.filter { it.first > 0 }?.toList().orEmpty()
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(w.num("hours").fmt(1), color = TextSecondary, fontSize = 10.sp)
                    Spacer(Modifier.height(2.dp))
                    Column(
                        Modifier.fillMaxWidth().fillMaxHeight((((w.num("hours") ?: 0.0) / maxH) * 0.85).toFloat().coerceIn(0.01f, 0.85f))
                            .clip(RoundedCornerShape(5.dp)).background(if (partial) Track else Color.Transparent)
                    ) {
                        segs.forEach { (h, c) -> Box(Modifier.fillMaxWidth().weight(h.toFloat()).background(if (partial) c.copy(alpha = 0.45f) else c)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            weeks.forEach { w ->
                Text(w.str("week")?.let { it.substring(8, 10) + "." + it.substring(5, 7) + "." } ?: "", color = TextSecondary, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        if (weeks.any { it.optBoolean("is_partial_week") }) {
            Spacer(Modifier.height(8.dp))
            Text("Blasse Balken = Woche noch nicht vollständig", color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PlanCard(p: JSONObject) {
    val pct = p.num("completion_pct")
    val color = if ((pct ?: 0.0) >= 85) RecGreen else RecYellow
    DarkCard {
        Caps("Trainingsplan")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(((pct ?: 0.0) / 100).toFloat(), color, 84.dp, stroke = 8.dp) {
                Text("${pct.fmt()}%", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 20.sp)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text("${p.num("completed").fmt()} von ${p.num("planned_graded").fmt()} Einheiten", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                p.optJSONObject("key_sessions")?.let {
                    Text("Schlüsseleinheiten: ${it.num("completed").fmt()} erledigt, ${it.num("missed").fmt()} verpasst", color = TextSecondary, fontSize = 13.sp)
                }
            }
        }
        p.optJSONArray("missed_sessions")?.takeIf { it.length() > 0 }?.let { arr ->
            Spacer(Modifier.height(14.dp))
            Caps("Verpasst")
            for (i in 0 until arr.length()) {
                val s = arr.getJSONObject(i)
                val st = sport(s.str("sport") ?: "")
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(st.icon, null, tint = st.color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.str("title") ?: "", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(prettyDate(s.str("date")), color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun HrZonesCard(z: JSONObject) {
    val zones = z.optJSONObject("zones") ?: return
    val colors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, RecRed)
    val names = listOf("Regeneration", "Grundlage", "Tempo", "Schwelle", "Maximal")
    DarkCard {
        Caps("Pulszonen · ${z.num("total_hours").fmt(1)} h")
        Spacer(Modifier.height(10.dp))
        (1..5).forEach { i ->
            val zo = zones.optJSONObject("z$i") ?: return@forEach
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(110.dp)) {
                    Text("Zone $i", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(names[i - 1], color = TextSecondary, fontSize = 11.sp)
                }
                ProgressBar(((zo.num("pct") ?: 0.0) / 100).toFloat(), colors[i - 1], Modifier.weight(1f), height = 10.dp)
                Text("${zo.num("pct").fmt()} %", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(50.dp))
            }
        }
    }
}
