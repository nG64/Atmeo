package health.athletedata.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun ActivityScreen(vm: AppViewModel, id: String, source: String?, planTitle: String?, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    LaunchedEffect(id) { vm.loadActivity(id, source) }
    val state by vm.activity.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = TextPrimary) }
            Caps("Einheiten heute")
        }
        LoadContent(state, Modifier, onRetry = { vm.loadActivity(id, source) }) { ActivityContent(it, planTitle) }
    }
}

private val compassDe = mapOf("N" to "Nord", "NE" to "Nordost", "E" to "Ost", "SE" to "Südost", "S" to "Süd", "SW" to "Südwest", "W" to "West", "NW" to "Nordwest",
    "NNE" to "Nordnordost", "ENE" to "Ostnordost", "ESE" to "Ostsüdost", "SSE" to "Südsüdost", "SSW" to "Südsüdwest", "WSW" to "Westsüdwest", "WNW" to "Westnordwest", "NNW" to "Nordnordwest")

private fun durLabel(sec: Int) = when {
    sec < 60 -> "${sec} s"
    sec < 3600 -> "${sec / 60} min"
    else -> "${sec / 3600} h" + if (sec % 3600 != 0) " ${sec % 3600 / 60} min" else ""
}

private fun secToHms(sec: Double): String {
    val s = Math.round(sec).toInt()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun ActivityContent(json: JSONObject, planTitle: String? = null) {
    val a = json.optJSONObject("activity") ?: JSONObject()
    val st = sport(a.str("sportType") ?: "")
    val dm = json.optJSONObject("derived_metrics")
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Kopf
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(st.icon, null, tint = st.color, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(a.str("name") ?: st.name, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    val start = a.num("startTimeSec")?.let {
                        java.time.Instant.ofEpochSecond(it.toLong()).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                            .let { t -> "%02d:%02d Uhr".format(t.hour, t.minute) }
                    }
                    Text(listOfNotNull(st.name, prettyDate(a.str("date")), start, sourceLabel(a.str("source"))).joinToString(" · "),
                        color = TextSecondary, fontSize = 13.sp)
                }
            }
            if (planTitle != null) {
                Spacer(Modifier.height(12.dp))
                Pill("✓ Geplant: $planTitle", RecGreen)
            }
        }

        // Kennzahlen
        val stats = buildList {
            add("Dauer" to prettyDuration(durationToMin(a.str("durationDisplay")) ?: a.num("elapsedSec")?.div(60)))
            a.str("distanceDisplay")?.let { add("Distanz" to it.replace(".", ",").replace("km", " km")) }
            a.num("trainingLoad")?.let { add("Belastung" to it.fmt()) }
            a.num("avgHr")?.let { add("Ø Puls" to "${it.fmt()} bpm") }
            a.num("maxHr")?.let { add("Max. Puls" to "${it.fmt()} bpm") }
            a.num("avgPower")?.let { add("Ø Leistung" to "${it.fmt()} W") }
            a.num("normalizedPower")?.let { add("NP" to "${it.fmt()} W") }
            a.num("maxPower")?.let { add("Max. Leistung" to "${it.fmt()} W") }
            dm.num("intensity_factor")?.let { add("Intensität (IF)" to it.fmt(2)) }
            a.num("elevationGainM")?.let { add("Höhenmeter" to "${it.fmt()} m") }
            a.num("avgCadence")?.let { add("Ø Kadenz" to it.fmt()) }
            json.num("energy_kcal")?.let { add("Kalorien" to "${it.fmt()} kcal") }
            a.str("total_volume_display")?.let { add("Volumen" to it.replace(",", ".")) }
            a.num("totalSets")?.let { add("Sätze" to it.fmt()) }
        }
        DarkCard {
            Caps("Kennzahlen", info = Info.ACTIVITY_METRICS)
            Spacer(Modifier.height(6.dp))
            stats.chunked(3).forEach { row ->
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (l, v) -> Metric(l, v, Modifier.weight(1f), size = 19) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        // Pulszonen
        a.optJSONObject("hrZones")?.optJSONObject("zones")?.let { z ->
            val colors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, RecRed)
            val names = listOf("Regeneration", "Grundlage", "Tempo", "Schwelle", "Maximal")
            DarkCard {
                Caps("Pulszonen", info = Info.HR_ZONES)
                Spacer(Modifier.height(8.dp))
                (1..5).forEach { i ->
                    val zo = z.optJSONObject("z$i") ?: return@forEach
                    ZoneRow("Zone $i", names[i - 1], (zo.num("pct") ?: 0.0), zo.str("time")?.let(::prettyZoneTime) ?: "", colors[i - 1])
                }
            }
        }

        // Leistungszonen
        a.optJSONObject("powerZones")?.let { z ->
            val secs = (1..7).map { z.num("z$it") ?: 0.0 }
            val total = secs.sum()
            if (total > 0) {
                val colors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, Color(0xFFFF8A3D), RecRed, Color(0xFFB04DFF))
                val names = listOf("Regeneration", "Grundlage", "Tempo", "Schwelle", "VO₂max", "Anaerob", "Neuromuskulär")
                DarkCard {
                    Caps("Leistungszonen", info = Info.POWER_ZONES)
                    Spacer(Modifier.height(8.dp))
                    secs.forEachIndexed { i, s ->
                        ZoneRow("Zone ${i + 1}", names[i], s / total * 100, prettyZoneTime(secToHms(s)), colors[i])
                    }
                }
            }
        }

        // Bestwerte
        json.optJSONObject("mean_max_peaks")?.optJSONArray("power")?.takeIf { it.length() > 0 }?.let { arr ->
            DarkCard {
                Caps("Beste Leistung", info = Info.BEST_POWER)
                Spacer(Modifier.height(10.dp))
                val items = (0 until arr.length()).map { arr.getJSONObject(it) }
                items.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        row.forEach { p ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${p.num("bestValue").fmt()} W", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(durLabel(p.optInt("durationSec")), color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // Wind
        json.optJSONObject("stream_analysis")?.optJSONObject("wind")?.let { w -> WindCard(w) }

        // Krafttraining
        a.optJSONArray("strengthExercises")?.takeIf { it.length() > 0 }?.let { ex -> StrengthCard(ex) }

        Spacer(Modifier.height(16.dp))
    }
}

/** "45m39s" → "45:39" */
private fun prettyZoneTime(t: String): String {
    val m = durationToMin(t) ?: return t
    return secToHms(m * 60)
}

@Composable
private fun ZoneRow(title: String, name: String, pct: Double, time: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(104.dp)) {
            Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(name, color = TextSecondary, fontSize = 11.sp)
        }
        ProgressBar((pct / 100).toFloat(), color, Modifier.weight(1f), height = 10.dp)
        Column(Modifier.width(64.dp), horizontalAlignment = Alignment.End) {
            Text("${pct.fmt()} %", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(time, color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StrengthCard(ex: JSONArray) {
    DarkCard {
        Caps("Übungen")
        for (i in 0 until ex.length()) {
            val e = ex.getJSONObject(i)
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.str("name") ?: "", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                e.num("volumeKg")?.takeIf { it > 0 }?.let { Text("${it.fmt()} kg", color = TextSecondary, fontSize = 12.sp) }
            }
            val sets = e.optJSONArray("sets") ?: JSONArray()
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (j in 0 until sets.length()) {
                    val s = sets.getJSONObject(j)
                    val warm = s.str("type") == "warmup"
                    val w = s.num("weightKg")
                    val txt = "${s.num("reps").fmt()}" + (w?.let { " × ${it.fmt(if (it % 1.0 == 0.0) 0 else 1)} kg" } ?: "")
                    Text(
                        txt, fontSize = 12.sp, color = if (warm) TextSecondary else TextPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (warm) CardBg else CardBg2)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Graue Sätze = Aufwärmen", color = TextSecondary, fontSize = 11.sp)
    }
}

private val sourceLabels = mapOf(
    "garmin" to "Garmin", "rouvy" to "Rouvy", "hevy" to "Hevy", "whoop" to "WHOOP", "withings" to "Withings",
    "google_health" to "Google Health", "apple_health" to "Apple Health", "oura" to "Oura", "wahoo" to "Wahoo",
    "intervals" to "Intervals.icu", "strava" to "Strava", "zwift" to "Zwift", "peloton" to "Peloton",
    "concept2" to "Concept2", "trainingpeaks" to "TrainingPeaks", "polar" to "Polar", "coros" to "COROS", "suunto" to "Suunto",
)

fun sourceLabel(s: String?) = s?.let { sourceLabels[it] ?: it.replaceFirstChar { c -> c.uppercase() } }

@Composable
private fun WindCard(w: JSONObject) {
    val share = w.optJSONObject("distance_share")
    val head = share.num("head")
    val tail = share.num("tail")
    val cross = share.num("cross") ?: if (head != null && tail != null) (1 - head - tail).coerceAtLeast(0.0) else null
    val parts = listOfNotNull(
        head?.let { Triple("Gegenwind", it, RecRed) to "von vorne" },
        cross?.let { Triple("Seitenwind", it, TextSecondary) to "von der Seite" },
        tail?.let { Triple("Rückenwind", it, RecGreen) to "von hinten" },
    )
    val main = parts.maxByOrNull { it.first.second }?.first

    DarkCard {
        Caps("Wind", info = Info.WIND)
        Spacer(Modifier.height(10.dp))
        if (main != null) {
            Caps("Vorwiegend")
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(main.first, color = main.third, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text("${(main.second * 100).fmt()} % der Strecke", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
        }
        MetricRow(
            { m -> Metric("Ø Wind", "${w.num("mean_speed_kph").fmt()} km/h", m, size = 20, sub = w.str("from_compass")?.let { "aus ${compassDe[it] ?: it}" }) },
            { m -> Metric("Böen", w.num("max_gust_kph")?.let { "${it.fmt()} km/h" } ?: "–", m, size = 20) },
        )
        if (parts.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            StackedBar(parts.map { it.first.second.toFloat() to it.first.third }, height = 12.dp)
            Spacer(Modifier.height(8.dp))
            parts.forEach { (p, sub) ->
                val (label, v, color) = p
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(10.dp))
                    Text(label, color = TextPrimary, fontSize = 15.sp, fontWeight = if (p == main) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.width(6.dp))
                    Text(sub, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${(v * 100).fmt()} %", color = if (p == main) color else TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Anteil der Strecke – aus den Winddaten am Ort und deiner Fahrtrichtung laut GPS.", color = TextSecondary, fontSize = 11.sp)
        }
    }
}
