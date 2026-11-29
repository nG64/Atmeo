package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONObject

private val DeepC = Color(0xFF5B4BDB)
private val LightC = Color(0xFF9D92FF)
private val RemC = Color(0xFF3FC1E8)
private val AwakeC = Color(0xFF6B7280)

private fun scoreColor(s: Double?) = when {
    s == null -> TextSecondary
    s >= 80 -> RecGreen
    s >= 60 -> RecYellow
    else -> RecRed
}

@Composable
fun SleepScreen(vm: AppViewModel, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val state by vm.sleep.collectAsState()
    val days by vm.sleepDays.collectAsState()
    Column(modifier.fillMaxSize()) {
        ChipRow(listOf(7 to "7 Nächte", 14 to "14 Nächte", 30 to "30 Nächte"), days, { vm.loadSleep(it) })
        LoadContent(state, Modifier, onRetry = { vm.loadSleep(force = true) }) { data -> SlideNav(open) { nav ->
            val night = nav?.let { d -> nightsOf(data).firstOrNull { it.str("date") == d } }
            if (night != null) NightScreen(vm, night) { open = null }
            else SleepContent(data) { open = it }
        } }
    }
}

@Composable
fun SleepContent(data: JSONObject, onOpen: (String) -> Unit = {}) {
            val nights = data.optJSONArray("nights")
            val list = (0 until (nights?.length() ?: 0)).map { nights!!.getJSONObject(it) }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (list.isEmpty()) item { Text("Keine Nächte im Zeitraum.", color = TextSecondary) }
                else {
                    item { LastNight(list.first()) { list.first().str("date")?.let(onOpen) } }
                    item { Stages(list.first()) }
                    item { SleepChart(list.reversed()) }
                    item { SleepDebtCard(list.reversed()) }
                    item { Averages(list) }
                    item { Caps("Alle Nächte", Modifier.padding(start = 4.dp, top = 8.dp)) }
                    item {
                        DarkCard(padding = 6.dp) {
                            list.forEachIndexed { i, n ->
                                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                                NightRow(n) { n.str("date")?.let(onOpen) }
                            }
                        }
                    }
                }
            }
}

@Composable
private fun LastNight(n: JSONObject, onClick: () -> Unit) {
    val score = n.num("score")
    DarkCard(Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps("Letzte Nacht · ${prettyDate(n.str("date"))}", Modifier.weight(1f))
            Caps("Details", color = SleepPurple)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = SleepPurple, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DialStat("Schlaf", score.fmt(), "%", ((score ?: 0.0) / 100).toFloat(), SleepPurple, 130.dp, info = Info.SLEEP_SCORE)
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("Geschlafen", minutesToHm(n.num("asleep_min")) + " h")
                Metric("Im Bett", "${n.str("bedtime") ?: "?"} – ${n.str("wake_time") ?: "?"}")
            }
        }
        Spacer(Modifier.height(14.dp))
        MetricRow(
            { m -> Metric("HRV", "${n.num("hrv_ms").fmt()} ms", m) },
            { m -> Metric("Ruhepuls", n.num("resting_hr").fmt(), m) },
            { m -> Metric("SpO₂", n.num("spo2_avg")?.let { "${it.fmt()} %" } ?: "–", m) },
        )
        if (n.optBoolean("still_syncing")) {
            Spacer(Modifier.height(8.dp)); Pill("wird noch synchronisiert", RecYellow)
        }
    }
}

@Composable
private fun Stages(n: JSONObject) {
    val stages = listOf(
        Triple("Tiefschlaf", n.num("deep_min") ?: 0.0, DeepC),
        Triple("Leichtschlaf", n.num("light_min") ?: 0.0, LightC),
        Triple("REM", n.num("rem_min") ?: 0.0, RemC),
        Triple("Wach", n.num("awake_min") ?: 0.0, AwakeC),
    )
    val total = stages.sumOf { it.second }
    if (total <= 0) return
    DarkCard {
        Caps("Schlafphasen", info = Info.STAGES)
        Spacer(Modifier.height(12.dp))
        StackedBar(stages.map { it.second.toFloat() to it.third }, height = 14.dp)
        Spacer(Modifier.height(12.dp))
        stages.forEach { (label, min, color) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(10.dp))
                Text(label, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(minutesToHm(min) + " h", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("${(min / total * 100).fmt()} %", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.width(52.dp).padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun SleepChart(nights: List<JSONObject>) {
    val maxMin = nights.maxOf { (it.num("asleep_min") ?: 0.0) + (it.num("awake_min") ?: 0.0) }.coerceAtLeast(60.0)
    DarkCard {
        Caps("Schlafdauer")
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(if (nights.size > 14) 2.dp else 6.dp), verticalAlignment = Alignment.Bottom) {
            nights.forEach { n ->
                val parts = listOf(
                    (n.num("awake_min") ?: 0.0) to AwakeC,
                    (n.num("rem_min") ?: 0.0) to RemC,
                    (n.num("light_min") ?: 0.0) to LightC,
                    (n.num("deep_min") ?: 0.0) to DeepC,
                )
                val sum = parts.sumOf { it.first }
                val total = if (sum > 0) sum else (n.num("asleep_min") ?: 0.0)
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    Column(Modifier.fillMaxWidth().fillMaxHeight((total / maxMin).toFloat().coerceIn(0.01f, 1f)).clip(RoundedCornerShape(4.dp))) {
                        if (sum > 0) parts.filter { it.first > 0 }.forEach { (m, c) -> Box(Modifier.fillMaxWidth().weight(m.toFloat()).background(c)) }
                        else Box(Modifier.fillMaxSize().background(LightC))
                    }
                }
            }
        }
        if (nights.size <= 14) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                nights.forEach { Text(shortWeekday(it.str("date")), color = TextSecondary, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
}

/** Schlafschuld (Nachholbedarf laut Garmin) über die Nächte als Liniendiagramm. */
@Composable
private fun SleepDebtCard(nights: List<JSONObject>) {
    val pts = nights.filter { it.num("sleep_debt_min") != null }
    if (pts.size < 2) return
    val now = pts.last().num("sleep_debt_min")!!
    val prev = pts[pts.size - 2].num("sleep_debt_min")!!
    val diff = now - prev
    DarkCard {
        Caps("Schlafschuld", info = Info.SLEEP_DEBT)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(minutesToHm(now) + " h", color = TextPrimary, fontSize = 30.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            if (Math.abs(diff) >= 5) {
                Text(
                    if (diff < 0) "▼ ${minutesToHm(-diff)} h abgebaut" else "▲ ${minutesToHm(diff)} h dazu",
                    color = if (diff < 0) RecGreen else RecYellow, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        Text(
            when {
                now < 60 -> "Kaum Nachholbedarf – gut ausgeschlafen."
                now < 180 -> "Etwas Nachholbedarf – eine frühere Nacht hilft."
                else -> "Deutlicher Nachholbedarf – plane ein, zwei längere Nächte ein."
            },
            color = TextSecondary, fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))
        LineChart(
            pts.map { it.num("sleep_debt_min")!! / 60.0 },
            pts.map { if (pts.size <= 14) shortWeekday(it.str("date")) else it.str("date")?.let { d -> "${d.substring(8).trimStart('0')}.${d.substring(5, 7).trimStart('0')}." } ?: "" },
            RecYellow,
            { minutesToHm(it * 60) },
        )
    }
}

@Composable
private fun Averages(list: List<JSONObject>) {
    fun avg(k: String) = list.mapNotNull { it.num(k) }.takeIf { it.isNotEmpty() }?.average()
    DarkCard {
        Caps("Durchschnitt · ${list.size} Nächte")
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric("Schlaf", minutesToHm(avg("asleep_min")) + " h", m) },
            { m -> Metric("Score", avg("score").fmt(), m, color = scoreColor(avg("score"))) },
            { m -> Metric("HRV", avg("hrv_ms").fmt(), m) },
        )
    }
}

@Composable
private fun NightRow(n: JSONObject, onClick: () -> Unit) {
    val score = n.num("score")
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(prettyDate(n.str("date")), color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("${n.str("bedtime") ?: "?"} – ${n.str("wake_time") ?: "?"}", color = TextSecondary, fontSize = 12.sp)
        }
        Text(minutesToHm(n.num("asleep_min")) + " h", color = TextPrimary, fontSize = 15.sp, modifier = Modifier.padding(end = 12.dp))
        Box(Modifier.size(42.dp).clip(CircleShape).background(scoreColor(score).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Text(score.fmt(), color = scoreColor(score), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

fun nightsOf(data: JSONObject): List<JSONObject> {
    val arr = data.optJSONArray("nights") ?: return emptyList()
    return (0 until arr.length()).map { arr.getJSONObject(it) }
}
