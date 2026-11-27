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
import androidx.compose.material3.FilterChip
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
import health.athletedata.app.AppViewModel
import org.json.JSONObject

private val sportColors = mapOf(
    "Ride" to Color(0xFF14B8A6), "Run" to Color(0xFFF59E0B), "Swim" to Color(0xFF3B82F6),
    "Strength" to Color(0xFFA78BFA), "Walk" to Color(0xFF84CC16), "Row" to Color(0xFFEC4899),
)
private val sportNames = mapOf("Ride" to "Rad", "Run" to "Laufen", "Swim" to "Schwimmen", "Strength" to "Kraft", "Walk" to "Gehen", "Row" to "Rudern")
private fun sportColor(s: String) = sportColors[s] ?: Color(0xFF94A3B8)

@Composable
fun TrainingScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.training.collectAsState()
    val days by vm.trainingDays.collectAsState()
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(14 to "2 Wo", 28 to "4 Wo", 84 to "12 Wo").forEach { (d, l) ->
                FilterChip(selected = days == d, onClick = { vm.loadTraining(d) }, label = { Text(l) })
            }
        }
        LoadContent(state, Modifier, onRetry = { vm.loadTraining(force = true) }) { data ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                data.optJSONObject("range_totals")?.let { TotalsCard(it, data.str("period")) }
                data.optJSONObject("plan_adherence")?.let { PlanCard(it) }
                data.optJSONArray("weekly_volume")?.let { arr ->
                    WeeksCard((0 until arr.length()).map { arr.getJSONObject(it) })
                }
                data.optJSONObject("hr_zones")?.let { HrZonesCard(it) }
                data.optJSONObject("wellness")?.let { WellnessCard(it) }
            }
        }
    }
}

@Composable
private fun TotalsCard(t: JSONObject, period: String?) {
    SectionCard("Gesamt ${period ?: ""}") {
        MetricRow(
            { m -> Metric("Stunden", t.num("hours").fmt(1), m, sub = "${t.num("hours_per_week").fmt(1)} h/Woche") },
            { m -> Metric("Einheiten", t.num("sessions").fmt(), m) },
            { m -> Metric("Load", t.num("load").fmt(), m) },
        )
        val bySport = t.optJSONObject("by_sport")
        val dist = t.optJSONObject("by_sport_distance_display")
        if (bySport != null && bySport.length() > 0) {
            Spacer(Modifier.height(12.dp))
            val entries = bySport.keys().asSequence().map { it to (bySport.num(it) ?: 0.0) }.sortedByDescending { it.second }.toList()
            StackedBar(entries.map { it.second.toFloat() to sportColor(it.first) })
            Spacer(Modifier.height(8.dp))
            entries.forEach { (s, h) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("●", color = sportColor(s))
                    Spacer(Modifier.width(6.dp))
                    Text(sportNames[s] ?: s, Modifier.weight(1f))
                    Text("${h.fmt(1)} h" + (dist.str(s)?.let { " · $it" } ?: ""))
                }
            }
        }
    }
}

@Composable
private fun PlanCard(p: JSONObject) {
    SectionCard("Trainingsplan") {
        val pct = p.num("completion_pct")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${pct.fmt()} %", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = if ((pct ?: 0.0) >= 85) GoodGreen else WarnAmber)
            Spacer(Modifier.width(12.dp))
            Text("${p.num("completed").fmt()} von ${p.num("planned_graded").fmt()} geplanten Einheiten erledigt")
        }
        ProgressBar(((pct ?: 0.0) / 100).toFloat(), if ((pct ?: 0.0) >= 85) GoodGreen else WarnAmber, Modifier.padding(top = 6.dp))
        p.optJSONArray("missed_sessions")?.takeIf { it.length() > 0 }?.let { arr ->
            Spacer(Modifier.height(10.dp))
            Text("Verpasst", style = MaterialTheme.typography.labelLarge)
            for (i in 0 until arr.length()) {
                val s = arr.getJSONObject(i)
                Text("${s.str("date")?.drop(5) ?: ""}  ${s.str("title") ?: ""}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun WeeksCard(weeks: List<JSONObject>) {
    val maxH = weeks.maxOfOrNull { it.num("hours") ?: 0.0 }?.coerceAtLeast(1.0) ?: 1.0
    SectionCard("Wochenumfang") {
        weeks.asReversed().forEach { w ->
            val partial = w.optBoolean("is_partial_week")
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(78.dp)) {
                    Text("KW ab ${w.str("week")?.drop(5) ?: ""}", style = MaterialTheme.typography.bodySmall)
                    if (partial) Text("${w.num("days_covered").fmt()}/7 Tage", style = MaterialTheme.typography.labelSmall, color = WarnAmber)
                }
                val bySport = w.optJSONObject("by_sport")
                val segs = bySport?.keys()?.asSequence()?.map { (bySport.num(it) ?: 0.0).toFloat() to sportColor(it) }?.toList().orEmpty()
                val frac = ((w.num("hours") ?: 0.0) / maxH).toFloat().coerceIn(0.02f, 1f)
                Row(Modifier.weight(1f)) {
                    StackedBar(segs, Modifier.weight(frac))
                    if (frac < 1f) Spacer(Modifier.weight(1f - frac))
                }
                Spacer(Modifier.width(8.dp))
                Text("${w.num("hours").fmt(1)} h", Modifier.width(52.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun HrZonesCard(z: JSONObject) {
    val zones = z.optJSONObject("zones") ?: return
    val colors = listOf(Color(0xFF94A3B8), CalmBlue, GoodGreen, WarnAmber, BadRed)
    SectionCard("Pulszonen (${z.num("total_hours").fmt(1)} h)") {
        (1..5).forEach { i ->
            val zo = zones.optJSONObject("z$i") ?: return@forEach
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Z$i", Modifier.width(32.dp))
                ProgressBar(((zo.num("pct") ?: 0.0) / 100).toFloat(), colors[i - 1], Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text("${zo.num("pct").fmt()} % · ${zo.num("hours").fmt(1)} h", Modifier.width(96.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun WellnessCard(w: JSONObject) {
    val rows = mutableListOf<Pair<String, String>>()
    w.keys().forEach { k ->
        val v = w.opt(k)
        if (v is Number || (v is String && v.length < 40)) rows += k to v.toString()
    }
    if (rows.isEmpty()) return
    SectionCard("Wellness") {
        rows.take(16).forEach { (k, v) ->
            Row(Modifier.fillMaxWidth()) {
                Text(k.replace('_', ' '), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text(v, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
