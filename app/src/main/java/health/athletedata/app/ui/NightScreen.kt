package health.athletedata.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import org.json.JSONObject

val StageDeep = Color(0xFF5B4BDB)
val StageLight = Color(0xFF9D92FF)
val StageRem = Color(0xFF3FC1E8)
val StageAwake = Color(0xFFFF8A65)

@Composable
fun NightScreen(vm: AppViewModel, night: JSONObject, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val date = night.str("date") ?: ""
    val isGarmin = night.str("source") == "garmin"
    LaunchedEffect(date) { if (isGarmin) vm.loadNight(date) }
    val timeline by vm.night.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = TextPrimary) }
            Caps("Schlaf")
        }
        NightContent(night, if (isGarmin) timeline else null)
    }
}

private fun nightTitle(n: JSONObject): String {
    val d = n.str("date") ?: return ""
    return runCatching {
        val wake = java.time.LocalDate.parse(d)
        "Nacht ${shortWeekday(wake.minusDays(1).toString())} → ${prettyDate(d)}"
    }.getOrDefault(prettyDate(d))
}

private val ratingDe = mapOf("excellent" to ("Sehr gut" to RecGreen), "good" to ("Gut" to RecGreen), "fair" to ("Mittel" to RecYellow), "poor" to ("Schwach" to RecRed))
private val factorDe = listOf(
    "duration" to "Dauer", "deep" to "Tiefschlaf", "light" to "Leichtschlaf", "rem" to "REM",
    "awakenings" to "Aufwachen", "restlessness" to "Unruhe", "stress" to "Stress",
)

@Composable
fun NightContent(n: JSONObject, timeline: Load<JSONObject>?) {
    val score = n.num("score")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Kopf mit Score
        DarkCard {
            Caps(nightTitle(n))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DialStat("Schlaf", score.fmt(), "%", ((score ?: 0.0) / 100).toFloat(), SleepPurple, 130.dp, info = Info.SLEEP_SCORE)
                Spacer(Modifier.width(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Metric("Geschlafen", minutesToHm(n.num("asleep_min")) + " h")
                    Metric("Im Bett", "${n.str("bedtime") ?: "?"} – ${n.str("wake_time") ?: "?"}", size = 20)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Gemessen mit ${sourceLabel(n.str("source")) ?: "–"}", color = TextSecondary, fontSize = 12.sp)
        }

        // Schlafverlauf
        if (timeline != null) {
            DarkCard {
                Caps("Schlafverlauf", info = Info.HYPNOGRAM)
                Spacer(Modifier.height(12.dp))
                when (timeline) {
                    is Load.Ok -> Hypnogram(timeline.value)
                    is Load.Error -> Text("Verlauf nicht verfügbar.", color = TextSecondary, fontSize = 13.sp)
                    else -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SleepPurple, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }

        // Phasen
        val stages = listOf(
            Triple("Tiefschlaf", n.num("deep_min") ?: 0.0, StageDeep),
            Triple("Leichtschlaf", n.num("light_min") ?: 0.0, StageLight),
            Triple("REM", n.num("rem_min") ?: 0.0, StageRem),
            Triple("Wach", n.num("awake_min") ?: 0.0, StageAwake),
        )
        val total = stages.sumOf { it.second }
        if (total > 0) {
            DarkCard {
                Caps("Schlafphasen", info = Info.STAGES)
                Spacer(Modifier.height(12.dp))
                StackedBar(stages.map { it.second.toFloat() to it.third }, height = 14.dp)
                Spacer(Modifier.height(8.dp))
                stages.forEach { (label, min, color) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(10.dp))
                        Text(label, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(minutesToHm(min) + " h", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("${(min / total * 100).fmt()} %", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
                    }
                }
            }
        }

        // Bewertung durch das Gerät
        n.optJSONObject("score_factors")?.let { f ->
            val items = factorDe.mapNotNull { (k, l) -> f.str(k)?.let { l to (ratingDe[it.lowercase()] ?: (it to TextSecondary)) } }
            if (items.isNotEmpty()) {
                DarkCard {
                    Caps("Bewertung", info = Info.SLEEP_RATING)
                    Spacer(Modifier.height(4.dp))
                    items.forEachIndexed { i, (label, r) ->
                        if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Pill(r.first, r.second)
                        }
                    }
                }
            }
        }

        // Werte in der Nacht
        val vit = buildList {
            (n.num("sleep_hrv_ms") ?: n.num("hrv_ms"))?.let { add("HRV" to "${it.fmt()} ms") }
            n.num("resting_hr")?.let { add("Ruhepuls" to "${it.fmt()} bpm") }
            n.num("lowest_hr")?.let { add("Tiefster Puls" to "${it.fmt()} bpm") }
            n.num("avg_sleep_hr")?.let { add("Ø Puls" to "${it.fmt()} bpm") }
            n.num("spo2_avg")?.let { add("Ø SpO₂" to "${it.fmt()} %") }
            n.num("spo2_min")?.let { add("Min. SpO₂" to "${it.fmt()} %") }
            n.num("respiratory_rate")?.let { add("Atmung" to "${it.fmt(1)} /min") }
            n.num("latency_min")?.let { add("Einschlafzeit" to "${it.fmt()} min") }
            n.num("awakenings")?.let { add("Aufgewacht" to "${it.fmt()}×") }
            n.num("efficiency_pct")?.let { add("Effizienz" to "${it.fmt()} %") }
            n.num("sleep_debt_min")?.let { add("Schlafschuld" to minutesToHm(it) + " h") }
        }
        if (vit.isNotEmpty()) {
            DarkCard {
                Caps("Werte in der Nacht")
                vit.chunked(3).forEach { row ->
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (l, v) -> Metric(l, v, Modifier.weight(1f), size = 19) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Phasenverlauf über die Nacht aus Garmins sleepLevelsMap. */
@Composable
private fun Hypnogram(rec: JSONObject) {
    val map = rec.optJSONObject("sleepLevelsMap") ?: run {
        Text("Kein Verlauf gespeichert.", color = TextSecondary, fontSize = 13.sp); return
    }
    data class Seg(val level: Int, val start: Long, val end: Long)
    val levels = listOf("awake" to 0, "rem" to 1, "light" to 2, "deep" to 3)
    val colors = listOf(StageAwake, StageRem, StageLight, StageDeep)
    val segs = levels.flatMap { (k, lvl) ->
        val arr = map.optJSONArray(k) ?: return@flatMap emptyList()
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Seg(lvl, o.optLong("startTimeInSeconds"), o.optLong("endTimeInSeconds"))
        }
    }.sortedBy { it.start }
    if (segs.isEmpty()) { Text("Kein Verlauf gespeichert.", color = TextSecondary, fontSize = 13.sp); return }
    val t0 = segs.minOf { it.start }; val t1 = segs.maxOf { it.end }
    val span = (t1 - t0).coerceAtLeast(1).toFloat()
    val zone = java.time.ZoneId.systemDefault()
    fun clock(t: Long) = java.time.Instant.ofEpochSecond(t).atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

    Row {
        Column(Modifier.width(62.dp).height(160.dp), verticalArrangement = Arrangement.SpaceEvenly) {
            listOf("Wach", "REM", "Leicht", "Tief").forEachIndexed { i, l -> Text(l, color = colors[i], fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
        }
        Canvas(Modifier.weight(1f).height(160.dp)) {
            val rowH = size.height / 4
            for (k in 0..4) drawLine(Track, Offset(0f, rowH * k), Offset(size.width, rowH * k), strokeWidth = 1f)
            var prev: Seg? = null
            segs.forEach { s ->
                val x0 = (s.start - t0) / span * size.width
                val x1 = ((s.end - t0) / span * size.width).coerceAtLeast(x0 + 2f)
                val y = rowH * s.level + rowH * 0.18f
                // senkrechte Verbindung zur vorherigen Phase
                prev?.let { p ->
                    drawLine(TextSecondary.copy(alpha = 0.35f), Offset(x0, rowH * p.level + rowH / 2), Offset(x0, rowH * s.level + rowH / 2), strokeWidth = 2f)
                }
                drawRoundRect(colors[s.level], Offset(x0, y), Size(x1 - x0, rowH * 0.64f), CornerRadius(4.dp.toPx()))
                prev = s
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth().padding(start = 62.dp)) {
        val mid = t0 + (t1 - t0) / 2
        Text(clock(t0), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(clock(mid), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        Text(clock(t1), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
    }
}
