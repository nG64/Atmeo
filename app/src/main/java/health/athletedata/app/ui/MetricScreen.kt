package health.athletedata.app.ui

import health.athletedata.app.objects

import health.athletedata.app.t
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.MonitorHeart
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONObject

/** Beschreibung eines Werts aus get_daily_metrics. */
enum class KeyMetric(
    val titleDe: String,
    val icon: ImageVector,
    val color: Color,
    val field: String,
    val unit: String,
    val decimals: Int,
    val higherIsBetter: Boolean?,
    val infoDe: String,
    val titleEn: String,
    val infoEn: String,
) {

    HRV("HRV", Icons.Filled.MonitorHeart, RecGreen, "hrv", "ms", 0, true,
        "Die Herzfrequenzvariabilität misst die Schwankung zwischen deinen Herzschlägen in der Nacht. Höher als dein Durchschnitt heißt meist: gut erholt. Deutlich darunter kann auf Stress, Krankheit oder hohe Belastung hindeuten.",
        "HRV", "Heart rate variability measures the variation between your heartbeats at night. Higher than your average usually means: well recovered. Clearly lower can point to stress, illness or high load."),
    RHR("Ruhepuls", Icons.Filled.Favorite, RecRed, "restingHr", "bpm", 0, false,
        "Dein niedrigster Puls in Ruhe. Liegt er über deinem Durchschnitt, ist der Körper oft noch mit Erholung, Hitze, Alkohol oder einem Infekt beschäftigt.",
        "Resting HR", "Your lowest heart rate at rest. If it is above your average, your body is often still busy with recovery, heat, alcohol or an infection."),
    RESP("Atemfrequenz", Icons.Filled.Air, Teal, "respiratoryRate", "/min", 1, null,
        "Atemzüge pro Minute im Schlaf. Sie ist meist sehr stabil – ein deutlicher Anstieg kann ein frühes Zeichen für einen Infekt sein.",
        "Breathing rate", "Breaths per minute during sleep. It is usually very stable – a clear rise can be an early sign of an infection."),
    SLEEP("Schlafdauer", Icons.Filled.Bedtime, SleepPurple, "sleepDurationMin", "h", 0, true,
        "Wie lange du tatsächlich geschlafen hast. Die gestrichelte Linie ist dein Schlafbedarf.",
        "Sleep duration", "How long you actually slept. The dashed line is your sleep need."),
    DEBT("Schlafschuld", Icons.Filled.HourglassBottom, RecYellow, "sleepDebtMin", "h", 0, false,
        "Wie viel Schlaf du nachholen müsstest. Sie gewichtet die letzten Nächte am stärksten – eine lange Nacht baut sie nicht sofort komplett ab.",
        "Sleep debt", "How much sleep you would need to catch up on. It weighs the last nights most – one long night doesn't clear it completely right away.");

    val title: String get() = t(titleDe, titleEn)
    val info: String get() = t(infoDe, infoEn)

    fun format(v: Double): String = when (this) {
        SLEEP, DEBT -> minutesToHm(v)
        else -> v.fmt(decimals)
    }

    fun formatWithUnit(v: Double?): String = if (v == null) "–" else when (this) {
        SLEEP, DEBT -> minutesToHm(v) + " h"
        RESP -> "${v.fmt(1)} /min"
        else -> "${v.fmt(decimals)} $unit"
    }

    /** Referenzwert: 60-Tage-Durchschnitt bzw. Schlafbedarf. */
    fun reference(row: JSONObject?): Double? = when (this) {
        HRV -> row.num("hrvBaseline60d")
        RHR -> row.num("rhrBaseline60d")
        RESP -> row?.optJSONObject("baselineSpread")?.optJSONObject("respiratoryRate").num("mean")
        SLEEP -> row.num("sleepNeedMin")
        DEBT -> null
    }
}

fun dailyRows(daily: JSONObject?): List<JSONObject> {
    val arr = daily?.optJSONArray("rows") ?: return emptyList()
    return arr.objects().sortedBy { it.optString("date") }.takeLast(7)
}

@Composable
fun MetricScreen(vm: AppViewModel, metric: KeyMetric, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    LaunchedEffect(Unit) { vm.loadDaily() }
    val state by vm.daily.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Wichtige Werte", "Key metrics"))
        }
        LoadContent(state, Modifier, onRetry = { vm.loadDaily(force = true) }) { MetricContent(it, metric) }
    }
}

@Composable
fun MetricContent(daily: JSONObject, metric: KeyMetric) {
    val rows = dailyRows(daily)
    val values = rows.map { it.num(metric.field) }
    val latestRow = rows.lastOrNull()
    val latest = values.lastOrNull()
    val ref = metric.reference(latestRow)
    val present = values.filterNotNull()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(metric.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(metric.icon, null, tint = metric.color, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Caps(metric.title, color = metric.color)
                    Text(metric.formatWithUnit(latest), color = TextPrimary, fontSize = TextSize.Display, fontWeight = FontWeight.Black)
                    latestRow?.str("date")?.let { Text(prettyDate(it), color = TextSecondary, fontSize = TextSize.Caption) }
                }
            }
            if (metric.higherIsBetter != null && ref != null && latest != null) {
                val (txt, col) = compareText(latest, ref, metric.higherIsBetter, metric.decimals)
                if (metric == KeyMetric.SLEEP) {
                    val diff = latest - ref
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (diff >= 0) t("${minutesToHm(diff)} h über deinem Bedarf", "${minutesToHm(diff)} h above your need") else t("${minutesToHm(-diff)} h unter deinem Bedarf", "${minutesToHm(-diff)} h below your need"),
                        color = if (diff >= 0) RecGreen else RecYellow, fontSize = TextSize.Footnote,
                    )
                } else if (txt != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(txt, color = col, fontSize = TextSize.Footnote)
                }
            }
        }

        DarkCard {
            Caps(t("Letzte 7 Tage", "Last 7 days"))
            Spacer(Modifier.height(12.dp))
            LineChart(
                values = values,
                labels = rows.map { shortWeekday(it.str("date")) },
                color = metric.color,
                format = metric::format,
                reference = ref,
            )
        }

        if (present.isNotEmpty()) {
            DarkCard {
                Caps(t("Auswertung", "Summary"))
                Spacer(Modifier.height(12.dp))
                MetricRow(
                    { m -> Metric(t("Ø 7 Tage", "Avg 7 days"), metric.formatWithUnit(present.average()), m, size = 18) },
                    { m -> Metric(t("Tiefster", "Lowest"), metric.formatWithUnit(present.min()), m, size = 18) },
                    { m -> Metric(t("Höchster", "Highest"), metric.formatWithUnit(present.max()), m, size = 18) },
                )
                if (ref != null) {
                    Spacer(Modifier.height(12.dp))
                    Metric(if (metric == KeyMetric.SLEEP) t("Dein Schlafbedarf", "Your sleep need") else t("Dein Ø (60 Tage)", "Your avg (60 days)"), metric.formatWithUnit(ref), size = 18)
                }
            }
        }

        DarkCard {
            Caps(t("Was bedeutet das?", "What does this mean?"))
            Spacer(Modifier.height(8.dp))
            Text(metric.info, color = TextSecondary, fontSize = TextSize.Body)
        }
        Spacer(Modifier.height(16.dp))
    }
}
