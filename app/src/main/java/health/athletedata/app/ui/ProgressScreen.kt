package health.athletedata.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Progress
import health.athletedata.app.Season
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val sections = listOf("Übersicht", "Roth-Check", "Bestwerte", "Kraft", "Körper", "Strecken")

@Composable
fun ProgressScreen(vm: AppViewModel, modifier: Modifier) {
    val section by vm.progressSection.collectAsState()
    LaunchedEffect(section) { vm.loadProgress() }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sections.forEachIndexed { i, t ->
                FilterChip(
                    selected = section == i, onClick = { vm.progressSection.value = i }, label = { Text(t) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CardBg, labelColor = TextSecondary,
                        selectedContainerColor = TextPrimary, selectedLabelColor = Color.Black,
                    ),
                    border = null,
                )
            }
        }
        Box(Modifier.weight(1f)) {
            when (section) {
                0 -> TrainingScreen(vm, Modifier)
                1 -> { val s by vm.roth.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { RothContent(Progress.roth(it)) } }
                2 -> { val s by vm.curves.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { CurvesContent(it) } }
                3 -> { val s by vm.strength.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { StrengthContent(Progress.strength(it.optJSONArray("workouts"))) } }
                4 -> { val s by vm.season.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { BodyContent(it) } }
                5 -> { val s by vm.routes.collectAsState(); LoadContent(s, Modifier, { vm.loadProgress(true) }) { RoutesContent(Progress.routes(it)) } }
            }
        }
    }
}

@Composable
private fun Scroll(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        content()
        Spacer(Modifier.height(16.dp))
    }
}

private fun kmText(v: Double?) = v?.let { if (it < 10) "${it.fmt(1)} km" else "${it.fmt()} km" } ?: "–"

// ---------- Roth-Check ----------

@Composable
fun RothContent(list: List<Progress.Discipline>) = Scroll {
    DarkCard {
        Caps("Roth-Check · letzte 8 Wochen", info = Info.ROTH)
        Spacer(Modifier.height(6.dp))
        Text("Wie nah sind deine längsten Einheiten schon an der Langdistanz?", color = TextSecondary, fontSize = 13.sp)
    }
    list.forEach { d ->
        val st = sport(d.key)
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(st.icon, null, tint = st.color, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.name, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Renndistanz ${kmText(d.raceKm)}", color = TextSecondary, fontSize = 12.sp)
                }
                val pct = ((d.longestKm ?: 0.0) / d.longestTargetKm * 100)
                Text("${pct.coerceAtMost(999.0).fmt()} %", color = if (pct >= 100) RecGreen else st.color, fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Längster Tag", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("${kmText(d.longestKm)} von ${kmText(d.longestTargetKm)}" + (d.longestDate?.let { " · ${prettyDate(it)}" } ?: ""),
                    color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            ProgressBar(((d.longestKm ?: 0.0) / d.longestTargetKm).toFloat(), st.color, height = 8.dp)
            Spacer(Modifier.height(12.dp))
            MetricRow(
                { m -> Metric("Pro Woche", kmText(d.kmPerWeek), m, size = 18) },
                { m -> Metric("Std./Woche", d.hoursPerWeek?.let { "${it.fmt(1)} h" } ?: "–", m, size = 18) },
                { m -> Metric("8 Wochen", kmText(d.totalKm), m, size = 18) },
            )
            if (d.key == "run") {
                Spacer(Modifier.height(8.dp))
                Text("Richtwert für den längsten Lauf vor einer Langdistanz: etwa 30 km – mehr kostet meist mehr Erholung, als es bringt.",
                    color = TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

// ---------- Bestwerte ----------

private fun durLabel(sec: Int) = when {
    sec < 3600 -> "${sec / 60} min"
    sec % 3600 == 0 -> "${sec / 3600} h"
    else -> "${sec / 3600}:${"%02d".format(sec % 3600 / 60)} h"
}

private fun pointsOf(o: JSONObject?): Map<Int, JSONObject> {
    val arr = o?.optJSONArray("points") ?: return emptyMap()
    return (0 until arr.length()).map { arr.getJSONObject(it) }.associateBy { it.optInt("durationSec") }
}

private fun paceText(sec: Double) = "${sec.toInt() / 60}:${"%02d".format(Math.round(sec % 60).toInt().coerceAtMost(59))} /km"

@Composable
fun CurvesContent(c: JSONObject) = Scroll {
    val p90 = pointsOf(c.optJSONObject("power90")); val p365 = pointsOf(c.optJSONObject("power365"))
    if (p90.isNotEmpty() || p365.isNotEmpty()) {
        DarkCard {
            Caps("Rad · beste Leistung", info = Info.BEST_POWER)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("", Modifier.weight(1f))
                Text("90 Tage", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                Text("12 Monate", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
            }
            (p90.keys + p365.keys).toSortedSet().forEach { d ->
                val a = p90[d]?.optDouble("bestValue"); val b = p365[d]?.optDouble("bestValue")
                HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(durLabel(d), color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(a?.let { "${it.fmt()} W" } ?: "–", color = if (a != null && b != null && a >= b - 0.5) RecGreen else TextPrimary,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                    Text(b?.let { "${it.fmt()} W" } ?: "–", color = TextSecondary, fontSize = 15.sp, modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Grün = aktueller Wert ist auch dein bester der letzten 12 Monate.", color = TextSecondary, fontSize = 11.sp)
        }
    }
    val r90 = pointsOf(c.optJSONObject("pace90")); val r365 = pointsOf(c.optJSONObject("pace365"))
    if (r90.isNotEmpty() || r365.isNotEmpty()) {
        DarkCard {
            Caps("Laufen · beste Pace", info = Info.BEST_PACE)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("", Modifier.weight(1f))
                Text("90 Tage", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                Text("12 Monate", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
            }
            (r90.keys + r365.keys).toSortedSet().forEach { d ->
                val a = r90[d]?.optDouble("bestValue")?.takeIf { !it.isNaN() }; val b = r365[d]?.optDouble("bestValue")?.takeIf { !it.isNaN() }
                HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(durLabel(d), color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(a?.let(::paceText) ?: "–", color = if (a != null && b != null && a <= b + 0.5) RecGreen else TextPrimary,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                    Text(b?.let(::paceText) ?: "–", color = TextSecondary, fontSize = 15.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                }
            }
        }
    }
}

// ---------- Kraft ----------

@Composable
fun StrengthContent(list: List<Progress.Exercise>) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val sel = list.firstOrNull { it.name == open }
    if (sel != null) {
        BackHandler { open = null }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = TextPrimary) }
                Caps("Kraft")
            }
            ExerciseDetail(sel)
        }
        return
    }
    Scroll {
        if (list.isEmpty()) Text("Keine Krafteinheiten aus Hevy gefunden.", color = TextSecondary)
        else DarkCard(padding = 6.dp) {
            Caps("Übungen aus Hevy", Modifier.padding(start = 12.dp, top = 10.dp), info = Info.STRENGTH)
            list.take(20).forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                val last = e.points.last()
                val first = e.points.first()
                val trend = if (e.points.size >= 2) (e.metric(last) ?: 0.0) - (e.metric(first) ?: 0.0) else null
                Row(Modifier.fillMaxWidth().clickable { open = e.name }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${e.points.size}× · zuletzt ${prettyDate(last.date.toString())} · " +
                            (last.bestWeight?.takeIf { it > 0 }?.let { "${it.fmt(if (it % 1 == 0.0) 0 else 1)} kg × ${last.bestReps}" } ?: "${last.bestReps} Wdh."),
                            color = TextSecondary, fontSize = 12.sp)
                    }
                    if (trend != null && Math.abs(trend) >= 0.5) {
                        Text((if (trend > 0) "▲ " else "▼ ") + if (e.weighted) "${Math.abs(trend).fmt(1)} kg 1RM" else "${Math.abs(trend).fmt()} Wdh.",
                            color = if (trend > 0) RecGreen else RecRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun ExerciseDetail(e: Progress.Exercise) = Scroll {
    val pts = e.points.takeLast(10)
    DarkCard {
        Text(e.name, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(if (e.weighted) "Geschätztes Maximalgewicht (1 Wdh.)" else "Meiste Wiederholungen pro Satz", color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        LineChart(pts.map { e.metric(it) }, pts.map { "${it.date.dayOfMonth}.${it.date.monthValue}." }, Color(0xFFB07CFF),
            format = { if (e.weighted) it.fmt(1) else it.fmt() })
    }
    DarkCard(padding = 6.dp) {
        Caps("Einheiten", Modifier.padding(start = 12.dp, top = 10.dp))
        e.points.reversed().forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(prettyDate(p.date.toString()), color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(p.bestWeight?.takeIf { it > 0 }?.let { "${it.fmt(if (it % 1 == 0.0) 0 else 1)} kg × ${p.bestReps}" } ?: "${p.bestReps} Wdh.",
                    color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (p.volume > 0) Text("  ${p.volume.fmt()} kg", color = TextSecondary, fontSize = 12.sp)
            }
        }
    }
}

// ---------- Körper ----------

private data class Weekly(val monday: LocalDate, val weight: Double?, val rhr: Double?, val hrv: Double?)

@Composable
fun BodyContent(s: Season) = Scroll {
    val weeks = s.history.groupBy { Season.monday(it.date) }.toSortedMap().map { (m, d) ->
        fun avg(f: (health.athletedata.app.DayPoint) -> Double?) = d.mapNotNull(f).takeIf { it.isNotEmpty() }?.average()
        Weekly(m, avg { it.weight }, avg { it.restingHr }, avg { it.hrv })
    }.takeLast(13)
    val labels = weeks.map { "${it.monday.dayOfMonth}.${it.monday.monthValue}." }
    val lastWeight = s.history.lastOrNull { it.weight != null }
    DarkCard {
        Caps("Gewicht · Wochenschnitt", info = Info.BODY)
        Spacer(Modifier.height(4.dp))
        if (lastWeight != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${lastWeight.weight!!.fmt(1)} kg", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text("zuletzt gewogen ${prettyDate(lastWeight.date.toString())}", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            LineChart(weeks.map { it.weight }, labels.map { "" }, Color(0xFF9BD34C), format = { it.fmt(1) })
        } else Text("Keine Waagen-Messungen in den letzten 13 Wochen.", color = TextSecondary, fontSize = 13.sp)
    }
    DarkCard {
        Caps("Ruhepuls · Wochenschnitt")
        Spacer(Modifier.height(10.dp))
        LineChart(weeks.map { it.rhr }, labels.map { "" }, RecRed, format = { it.fmt() })
    }
    DarkCard {
        Caps("HRV · Wochenschnitt")
        Spacer(Modifier.height(10.dp))
        LineChart(weeks.map { it.hrv }, labels.map { "" }, RecGreen, format = { it.fmt() })
        Spacer(Modifier.height(6.dp))
        Text("Letzte 13 Wochen, von links (${labels.firstOrNull() ?: ""}) nach rechts (diese Woche).", color = TextSecondary, fontSize = 11.sp)
    }
}

// ---------- Strecken ----------

@Composable
fun RoutesContent(routes: List<Progress.Route>) {
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val sel = open?.let { routes.getOrNull(it) }
    if (sel != null) {
        BackHandler { open = null }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = TextPrimary) }
                Caps("Strecken")
            }
            RouteDetail(sel)
        }
        return
    }
    Scroll {
        DarkCard {
            Caps("Deine Strecken · 4 Monate", info = Info.ROUTES)
            Spacer(Modifier.height(6.dp))
            Text("Einheiten mit gleichem Namen und ähnlicher Länge, mindestens 3-mal gefahren oder gelaufen.", color = TextSecondary, fontSize = 13.sp)
        }
        if (routes.isEmpty()) Text("Noch keine wiederholten Strecken gefunden.", color = TextSecondary)
        DarkCard(padding = 6.dp) {
            routes.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                val first = r.rides.first(); val last = r.rides.last()
                val d = last.speedKmh - r.rides.map { it.speedKmh }.average()
                Row(Modifier.fillMaxWidth().clickable { open = i }.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name.replace("/Offroad-Radfahren", "").replace("-Radfahren", " Rad"), color = TextPrimary, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("~${kmText(r.km)} · ${r.rides.size}× · seit ${prettyDate(first.date.toString())}", color = TextSecondary, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${last.speedKmh.fmt(1)} km/h", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text((if (d >= 0) "▲ " else "▼ ") + "${Math.abs(d).fmt(1)} ggü. Ø", color = if (d >= 0) RecGreen else RecYellow, fontSize = 11.sp)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun RouteDetail(r: Progress.Route) = Scroll {
    val pts = r.rides.takeLast(10)
    val labels = pts.map { "${it.date.dayOfMonth}.${it.date.monthValue}." }
    DarkCard {
        Text(r.name, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("~${kmText(r.km)} · ${r.rides.size} Einheiten", color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        Caps("Tempo (km/h)")
        Spacer(Modifier.height(8.dp))
        LineChart(pts.map { it.speedKmh }, labels, Teal, format = { it.fmt(1) })
    }
    if (pts.count { it.wattsPerBeat != null } >= 2) {
        DarkCard {
            Caps("Effizienz (Watt pro Herzschlag)", info = Info.EFFICIENCY)
            Spacer(Modifier.height(8.dp))
            LineChart(pts.map { it.wattsPerBeat }, labels, LoadBlue, format = { it.fmt(2) })
        }
    }
    DarkCard(padding = 6.dp) {
        Caps("Alle Einheiten", Modifier.padding(start = 12.dp, top = 10.dp))
        r.rides.reversed().forEachIndexed { i, x ->
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(prettyDate(x.date.toString()), color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(prettyDuration(x.minutes), x.avgHr?.let { "${it.fmt()} bpm" }, x.avgWatts?.let { "${it.fmt()} W" })
                        .joinToString(" · "), color = TextSecondary, fontSize = 12.sp)
                }
                Text("${x.speedKmh.fmt(1)} km/h", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
