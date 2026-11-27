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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import org.json.JSONObject

private val DeepC = Color(0xFF1E3A8A)
private val LightC = Color(0xFF60A5FA)
private val RemC = Color(0xFFA78BFA)
private val AwakeC = Color(0xFFF87171)

@Composable
fun SleepScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.sleep.collectAsState()
    val days by vm.sleepDays.collectAsState()
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 14, 30).forEach { d ->
                FilterChip(selected = days == d, onClick = { vm.loadSleep(d) }, label = { Text("$d Nächte") })
            }
        }
        LoadContent(state, Modifier, onRetry = { vm.loadSleep(force = true) }) { data ->
            val nights = data.optJSONArray("nights")
            val list = (0 until (nights?.length() ?: 0)).map { nights!!.getJSONObject(it) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (list.isNotEmpty()) item { SleepChart(list.reversed()) }
                item { Legend() }
                items(list) { NightCard(it) }
                if (list.isEmpty()) item { Text("Keine Nächte im Zeitraum.") }
            }
        }
    }
}

@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("Tief" to DeepC, "Leicht" to LightC, "REM" to RemC, "Wach" to AwakeC).forEach { (l, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                Spacer(Modifier.width(4.dp))
                Text(l, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Säulendiagramm Schlafdauer pro Nacht (gestapelt nach Phasen). */
@Composable
private fun SleepChart(nights: List<JSONObject>) {
    val maxMin = nights.maxOf { (it.num("asleep_min") ?: 0.0) + (it.num("awake_min") ?: 0.0) }.coerceAtLeast(60.0)
    SectionCard("Schlafdauer") {
        Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            nights.forEach { n ->
                val parts = listOf(
                    (n.num("awake_min") ?: 0.0) to AwakeC,
                    (n.num("rem_min") ?: 0.0) to RemC,
                    (n.num("light_min") ?: 0.0) to LightC,
                    (n.num("deep_min") ?: 0.0) to DeepC,
                )
                val total = parts.sumOf { it.first }.takeIf { it > 0 } ?: (n.num("asleep_min") ?: 0.0)
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    Column(Modifier.fillMaxWidth().fillMaxHeight((total / maxMin).toFloat().coerceIn(0.01f, 1f)).clip(RoundedCornerShape(3.dp))) {
                        if (parts.sumOf { it.first } > 0) {
                            parts.filter { it.first > 0 }.forEach { (m, c) -> Box(Modifier.fillMaxWidth().weight(m.toFloat()).background(c)) }
                        } else Box(Modifier.fillMaxSize().background(LightC))
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(nights.first().str("date")?.drop(5) ?: "", style = MaterialTheme.typography.bodySmall)
            Text(nights.last().str("date")?.drop(5) ?: "", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NightCard(n: JSONObject) {
    SectionCard(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.str("night_of") ?: n.str("date") ?: "", fontWeight = FontWeight.SemiBold)
                Text(
                    "${n.str("bedtime") ?: "?"} – ${n.str("wake_time") ?: "?"} · ${n.str("source") ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            n.num("score")?.let { s ->
                Text(
                    s.fmt(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = when { s >= 80 -> GoodGreen; s >= 60 -> WarnAmber; else -> BadRed },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        StackedBar(
            listOf(
                (n.num("deep_min") ?: 0.0).toFloat() to DeepC,
                (n.num("light_min") ?: 0.0).toFloat() to LightC,
                (n.num("rem_min") ?: 0.0).toFloat() to RemC,
                (n.num("awake_min") ?: 0.0).toFloat() to AwakeC,
            )
        )
        Spacer(Modifier.height(10.dp))
        MetricRow(
            { m -> Metric("Schlaf", n.str("asleep") ?: minutesToHm(n.num("asleep_min")), m) },
            { m -> Metric("Tief/REM", "${n.num("deep_min").fmt()}/${n.num("rem_min").fmt()}", m, sub = "Minuten") },
            { m -> Metric("HRV", n.num("hrv_ms").fmt(), m, sub = "Puls ${n.num("resting_hr").fmt()}") },
        )
        val extra = listOfNotNull(
            n.num("spo2_avg")?.let { "SpO₂ ${it.fmt(1)} %" },
            n.num("respiratory_rate")?.let { "Atmung ${it.fmt(1)}/min" },
            n.num("sleep_debt_min")?.let { "Schlafschuld ${minutesToHm(it)}" },
            if (n.optBoolean("still_syncing")) "synchronisiert noch…" else null,
        )
        if (extra.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
    }
}
