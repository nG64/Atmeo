package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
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
    // Geöffnete Einheit: "id|quelle|plantitel"
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val season by vm.season.collectAsState()
    val warning by vm.warning.collectAsState()
    val name by vm.name.collectAsState()
    val now by vm.weatherNow.collectAsState()
    val milestones by vm.milestones.collectAsState()
    val calendar by vm.calendar.collectAsState()
    val pool by vm.pool.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadSeason() }
    LoadContent(state, modifier, onRetry = { vm.loadToday(force = true) }) { data -> SlideNav(open) { nav ->
        val sel = nav?.split("|")
        val metric = nav?.removePrefix("metric:")?.takeIf { nav.startsWith("metric:") }
        val planId = nav?.removePrefix("plan:")?.takeIf { nav.startsWith("plan:") }
        val planSession = planId?.let { id ->
            data.plan?.optJSONArray("sessions")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                ?.firstOrNull { it.optString("session_id") == id }
        }
        if (planSession != null) {
            // Ob die Einheit auf der Uhr liegt, kommt aus dem Plan-Tab (wird dafür geladen)
            androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadPlan() }
            val plan by vm.plan.collectAsState()
            PlanSessionScreen(planSession, (plan as? health.athletedata.app.Load.Ok)?.value?.onWatch.orEmpty()) { open = null }
        } else if (nav == "recap") {
            RecapScreen(vm) { open = null }
        } else if (nav == "season") {
            SeasonScreen(vm) { open = null }
        } else if (metric != null) {
            MetricScreen(vm, KeyMetric.valueOf(metric)) { open = null }
        } else if (sel != null) {
            ActivityScreen(vm, sel[0], sel.getOrNull(1)?.ifEmpty { null }, sel.getOrNull(2)?.ifEmpty { null }) { open = null }
        } else {
            val refreshing = (state as? health.athletedata.app.Load.Ok)?.refreshing == true
            TodayContent(
                data, refreshing,
                season = (season as? health.athletedata.app.Load.Ok)?.value,
                warning = warning,
                name = name, now = now, milestones = milestones, calendar = calendar, pool = pool,
                showRecap = recapVisible(), onRecap = { open = "recap" },
                onSeason = { open = "season" },
                onOpen = { s, planTitle -> open = "${s.id}|${s.source ?: ""}|${planTitle ?: ""}" },
                onMetric = { open = "metric:${it.name}" },
                onPlan = { open = "plan:${it.optString("session_id")}" },
            )
        }
    } }
}

@Composable
fun TodayContent(
    data: health.athletedata.app.TodayData,
    refreshing: Boolean = false,
    season: health.athletedata.app.Season? = null,
    warning: health.athletedata.app.Weather.Warning? = null,
    name: String? = null,
    now: health.athletedata.app.Greeting.Now? = null,
    milestones: List<health.athletedata.app.Milestone> = emptyList(),
    calendar: JSONObject? = null,
    pool: Map<Int, health.athletedata.app.Pool.Day> = emptyMap(),
    showRecap: Boolean = false,
    onRecap: () -> Unit = {},
    today: java.time.LocalDate = java.time.LocalDate.now(),
    hour: Int = java.time.LocalTime.now().hour,
    onSeason: () -> Unit = {},
    onOpen: (Session, String?) -> Unit = { _, _ -> },
    onPlan: (JSONObject) -> Unit = {},
    onMetric: (KeyMetric) -> Unit = {},
) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GreetingHeader(name, now, data.plan, today, hour)
            warning?.let { WarningBanner(it) }
            if (showRecap) RecapTeaser(onOpen = onRecap)
            season?.let { SeasonCard(it, onSeason) }
            Dials(data.readiness, data.pmc, data.sleep, sessionsOf(data.activities).isNotEmpty())
            data.readiness?.let { RecommendationCard(it, data.sleep) }
            SessionsCard(data.activities, data.plan, refreshing, onOpen, onPlan)
            DayPlanCard(calendar, data.plan, pool, today)
            MilestonesCard(milestones)
            KeyStats(data.readiness?.optJSONObject("context"), data.sleep, onMetric)
            data.pmc?.let { PmcCard(it) }
            data.readiness?.optJSONObject("adjusted_zones")?.let { ZonesCard(it) }
            data.errors.forEach { Text(it, color = RecRed, fontSize = 12.sp) }
            Spacer(Modifier.height(16.dp))
        }
}

@Composable
private fun Dials(r: JSONObject?, p: JSONObject?, sleep: JSONObject?, trainedToday: Boolean = false) {
    val readiness = r.num("readiness_score")
    val sleepScore = sleep.num("score")
    val tsb = p.num("tsb")
    DarkCard(padding = 16.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            DialStat(
                "Schlaf", sleepScore.fmt(), "%", ((sleepScore ?: 0.0) / 100).toFloat(), SleepPurple, 94.dp, orb = true,
                info = Info.SLEEP_SCORE,
                infoExtra = sleepScore?.let { "Letzte Nacht: ${it.fmt()} – " + when { it >= 80 -> "gut erholsam"; it >= 60 -> "okay"; else -> "eher schlecht" } },
            )
            DialStat(
                "Bereitschaft", readiness.fmt(), "%", ((readiness ?: 0.0) / 100).toFloat(), verdictColor(r.str("verdict")), 106.dp, orb = true,
                info = Info.READINESS,
                infoExtra = readiness?.let { "Heute: ${it.fmt()} – ${verdictLabel(r.str("verdict"))}" },
            )
            DialStat(
                "Form", (if ((tsb ?: 0.0) > 0) "+" else "") + tsb.fmt(), null,
                (((tsb ?: 0.0) + 30) / 60).toFloat(), LoadBlue, 94.dp, orb = true,
                info = Info.FORM,
                infoExtra = formExtra(tsb, r?.optJSONObject("context"), trainedToday),
            )
        }
    }
}

@Composable
private fun RecommendationCard(r: JSONObject, sleep: JSONObject? = null) {
    val verdict = r.str("verdict")
    val call = r.optJSONObject("readiness_call")
    DarkCard {
        Caps("Empfehlung", color = verdictColor(verdict), info = Info.RECOMMENDATION)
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
            Metric("Erholung", "${r.num("recovery_score").fmt()} %", Modifier.weight(1f), color = recoveryColor(r.num("recovery_score")), info = Info.RECOVERY)
            Metric("Bereitschaft", "${r.num("readiness_score").fmt()} %", Modifier.weight(1f), color = verdictColor(verdict), info = Info.READINESS)
        }
        r.optJSONObject("recovery_components")?.let { comp ->
            Spacer(Modifier.height(14.dp))
            Caps("Was deine Erholung beeinflusst · Punkte", info = Info.INFLUENCES)
            Spacer(Modifier.height(6.dp))
            val names = mapOf("hrv" to "HRV", "rhr" to "Ruhepuls", "sleepContribution" to "Schlaf", "sleepDebt" to "Schlafschuld")
            val scale = comp.keys().asSequence().mapNotNull { comp.num(it)?.let(Math::abs) }.maxOrNull()?.coerceAtLeast(1.0) ?: 10.0
            val ctx = r.optJSONObject("context")
            // Der tatsächliche Messwert hinter den Punkten, damit z. B. „−5,2“ nicht als Stunden gelesen wird
            val measured = mapOf(
                "hrv" to ctx.num("hrv")?.let { "${it.fmt()} ms" + (ctx.num("hrv_baseline_60d")?.let { b -> " · Ø ${b.fmt()}" } ?: "") },
                "rhr" to ctx.num("resting_hr")?.let { "${it.fmt()} bpm" + (ctx.num("rhr_baseline_60d")?.let { b -> " · Ø ${b.fmt()}" } ?: "") },
                "sleepContribution" to sleep.num("asleep_min")?.let { minutesToHm(it) + " h geschlafen" },
                "sleepDebt" to ctx.num("sleep_debt_min")?.let { minutesToHm(it) + " h" },
            )
            comp.keys().forEach { k ->
                val v = comp.num(k) ?: return@forEach
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(110.dp)) {
                        Text(names[k] ?: k, color = TextPrimary, fontSize = 14.sp)
                        measured[k]?.let { Text(it, color = TextSecondary, fontSize = 11.sp, maxLines = 1) }
                    }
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
                    Text((if (v > 0) "+" else "") + v.fmt(1) + " P.", Modifier.width(58.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End, color = if (v >= 0) RecGreen else RecRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun KeyStats(c: JSONObject?, sleep: JSONObject?, onMetric: (KeyMetric) -> Unit) {
    if (c == null && sleep == null) return
    DarkCard(padding = 14.dp) {
        Row(Modifier.padding(start = 4.dp, top = 4.dp)) {
            Caps("Wichtige Werte", Modifier.weight(1f))
            Caps("Antippen für Verlauf", color = TextSecondary.copy(alpha = 0.6f))
        }
        val (hrvCmp, hrvCol) = compareText(c.num("hrv"), c.num("hrv_baseline_60d"), higherIsBetter = true)
        StatLine(Icons.Filled.MonitorHeart, "HRV", "${c.num("hrv").fmt()} ms", hrvCmp, hrvCol, iconColor = RecGreen) { onMetric(KeyMetric.HRV) }
        Divider()
        val (rhrCmp, rhrCol) = compareText(c.num("resting_hr"), c.num("rhr_baseline_60d"), higherIsBetter = false)
        StatLine(Icons.Filled.Favorite, "Ruhepuls", "${c.num("resting_hr").fmt()} bpm", rhrCmp, rhrCol, iconColor = RecRed) { onMetric(KeyMetric.RHR) }
        Divider()
        StatLine(Icons.Filled.Air, "Atemfrequenz", "${c.num("respiratory_rate").fmt(1)} /min", iconColor = Teal) { onMetric(KeyMetric.RESP) }
        if (sleep != null) {
            Divider()
            StatLine(
                Icons.Filled.Bedtime, "Schlafdauer", minutesToHm(sleep.num("asleep_min")) + " h",
                "${sleep.str("bedtime") ?: "?"} – ${sleep.str("wake_time") ?: "?"}", iconColor = SleepPurple,
            ) { onMetric(KeyMetric.SLEEP) }
        }
        c.num("sleep_debt_min")?.let {
            Divider()
            StatLine(Icons.Filled.HourglassBottom, "Schlafschuld", minutesToHm(it) + " h", "Nachholbedarf", iconColor = RecYellow) { onMetric(KeyMetric.DEBT) }
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = Track, thickness = 0.5.dp)

@Composable
private fun PmcCard(p: JSONObject) {
    val tsb = p.num("tsb")
    DarkCard {
        Caps("Trainingszustand", info = Info.PMC)
        Spacer(Modifier.height(12.dp))
        MetricRow(
            { m -> Metric("Fitness", p.num("ctl").fmt(1), m, color = LoadBlue, info = Info.FITNESS) },
            { m -> Metric("Ermüdung", p.num("atl").fmt(1), m, color = RecYellow, info = Info.FATIGUE) },
            { m -> Metric("Form", (if ((tsb ?: 0.0) > 0) "+" else "") + tsb.fmt(1), m, color = if ((tsb ?: 0.0) >= 0) RecGreen else RecRed, info = Info.FORM) },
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
        Caps("Deine Zonen heute", info = Info.ZONES)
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


// ---------- Einheiten heute ----------

data class Session(
    val id: String?,
    val source: String?,
    val sport: String,
    val name: String,
    val minutes: Double?,
    val distance: String?,
    val extra: String?,
)

private fun prettyDistance(d: String?) = d?.replace(".", ",")?.replace(Regex("(\\d)(km|m)$"), "$1 $2")

private fun sessionsOf(json: JSONObject?): List<Session> {
    val a = json?.optJSONObject("activity") ?: return emptyList()
    val today = java.time.LocalDate.now().toString()
    if (a.str("date") != null && a.str("date") != today) return emptyList()
    val main = Session(
        id = a.str("sourceActivityId"), source = a.str("source"), sport = a.str("sportType") ?: "",
        name = a.str("name") ?: "", minutes = durationToMin(a.str("durationDisplay")) ?: a.num("elapsedSec")?.div(60),
        distance = prettyDistance(a.str("distanceDisplay")),
        extra = listOfNotNull(
            a.num("avgHr")?.let { "Ø ${it.fmt()} bpm" },
            a.num("avgPower")?.let { "Ø ${it.fmt()} W" },
            a.num("trainingLoad")?.let { "Last ${it.fmt()}" },
        ).joinToString(" · ").ifEmpty { null },
    )
    val others = json.optJSONArray("other_activities_on_date")
    val rest = (0 until (others?.length() ?: 0)).map { i ->
        val o = others!!.getJSONObject(i)
        Session(
            id = o.str("source_activity_id"), source = o.str("source"), sport = o.str("sport_type") ?: "",
            name = o.str("name") ?: "", minutes = durationToMin(o.str("duration_display")),
            distance = prettyDistance(o.str("distance_display")), extra = null,
        )
    }
    return listOf(main) + rest
}

private fun planStatus(p: JSONObject): Pair<String, Color> = when (p.str("status")) {
    "completed" -> (if (p.str("sport") == "Rest") "Ruhetag ✓" else "Erledigt") to RecGreen
    "skipped" -> "Ausgelassen" to RecRed
    "moved" -> "Verschoben" to RecYellow
    else -> "Offen" to TextSecondary
}

@Composable
private fun PlanRow(p: JSONObject, dateLabel: String? = null, onClick: (() -> Unit)? = null) {
    val st = sport(p.str("sport") ?: "")
    val (label, color) = planStatus(p)
    val clickable = onClick != null && p.str("sport") != "Rest"
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(12.dp))
        .then(if (clickable) Modifier.clickable { onClick!!() } else Modifier).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(st.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(st.icon, null, tint = st.color, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(p.str("title") ?: st.name, color = TextPrimary, fontSize = 14.sp)
            val sub = listOfNotNull(dateLabel, p.num("targetDurationMin")?.let { "Ziel ${prettyDuration(it)}" }).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = TextSecondary, fontSize = 12.sp)
            if (dateLabel != null) SwimHint(p, java.time.LocalDate.now())
        }
        if (dateLabel == null) { Spacer(Modifier.width(8.dp)); Pill(label, color) }
        if (clickable) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SessionsCard(
    activities: JSONObject?, plan: JSONObject?, refreshing: Boolean,
    onOpen: (Session, String?) -> Unit, onPlan: (JSONObject) -> Unit = {},
) {
    val today = java.time.LocalDate.now().toString()
    val sessions = sessionsOf(activities)
    val planned = plan?.optJSONArray("sessions")?.let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }.orEmpty()
    val todayPlan = planned.filter { it.str("date") == today }
    val next = planned.firstOrNull { (it.str("date") ?: "") > today && it.str("status") == "planned" && it.str("sport") != "Rest" }
    val planByActivity = planned.mapNotNull { p -> p.str("linkedActivityId")?.let { it to (p.str("title") ?: "") } }.toMap()

    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps("Einheiten heute", Modifier.weight(1f), info = Info.SESSIONS)
            if (sessions.isNotEmpty()) Caps("${sessions.size} ${if (sessions.size == 1) "Einheit" else "Einheiten"}", color = TextPrimary)
        }
        if (sessions.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                if (activities == null && refreshing) "Einheiten werden geladen …" else "Heute noch keine Einheit aufgezeichnet.",
                color = TextSecondary, fontSize = 14.sp,
            )
        } else {
            Spacer(Modifier.height(12.dp))
            val totalMin = sessions.mapNotNull { it.minutes }.sum()
            val totalKm = sessions.mapNotNull { s -> s.distance?.takeIf { it.endsWith("km") }?.removeSuffix(" km")?.replace(",", ".")?.toDoubleOrNull() }.sum()
            MetricRow(
                { m -> Metric("Dauer", prettyDuration(totalMin), m) },
                { m -> Metric("Distanz", if (totalKm > 0) "${totalKm.fmt(1)} km" else "–", m) },
                { m -> Metric("Sportarten", sessions.map { sport(it.sport).name }.distinct().size.toString(), m) },
            )
            Spacer(Modifier.height(8.dp))
            sessions.forEach { s ->
                HorizontalDivider(color = Track, thickness = 0.5.dp)
                val planTitle = s.id?.let { planByActivity[it] }
                SessionRow(s, inPlan = planTitle != null) { if (s.id != null) onOpen(s, planTitle) }
            }
        }
        if (todayPlan.isNotEmpty() || next != null) {
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = Track, thickness = 0.5.dp)
            Spacer(Modifier.height(14.dp))
            if (todayPlan.isNotEmpty()) {
                Caps("Plan für heute")
                todayPlan.forEach { p -> PlanRow(p) { onPlan(p) } }
            }
            if (next != null) {
                if (todayPlan.isNotEmpty()) Spacer(Modifier.height(14.dp))
                Caps("Als Nächstes")
                PlanRow(next, dateLabel = prettyDate(next.str("date"))) { onPlan(next) }
            }
        } else if (plan == null && refreshing) {
            Spacer(Modifier.height(12.dp))
            Text("Plan wird geladen …", color = TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SessionRow(s: Session, inPlan: Boolean, onClick: () -> Unit) {
    val st = sport(s.sport)
    Row(Modifier.fillMaxWidth().clickable(enabled = s.id != null, onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(st.icon, null, tint = st.color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name.ifEmpty { st.name }, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(sourceLabel(s.source), s.distance).joinToString(" · "), color = TextSecondary, fontSize = 12.sp)
            s.extra?.let { Text(it, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(prettyDuration(s.minutes), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (inPlan) Text("✓ Plan", color = RecGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        if (s.id != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

/** Zusatz für das Form-Fenster: Form heute früh und wo du morgen früh voraussichtlich startest. */
internal fun formExtra(startOfDay: Double?, ctx: JSONObject?, trainedToday: Boolean = false): String? {
    if (startOfDay == null) return null
    fun sign(v: Double) = (if (v > 0) "+" else "") + v.fmt()
    fun band(v: Double) = when {
        v > 25 -> "sehr frisch"; v >= 5 -> "frisch"; v >= -10 -> "neutral"; v >= -30 -> "produktiver Trainingsbereich"; else -> "hohe Belastung"
    }
    val end = ctx.num("tsb")
    val sb = StringBuilder("Heute früh: ${sign(startOfDay)} – ${band(startOfDay)}")
    if (end != null && Math.abs(end - startOfDay) >= 1) {
        if (trainedToday) sb.append("\nMit dem Training von heute startest du morgen früh bei ${sign(end)} – ${band(end)}.")
        else sb.append("\nOhne Training heute startest du morgen früh bei ${sign(end)} – ${band(end)}. Jede Einheit heute senkt den Wert.")
    }
    return sb.toString()
}

@Composable
private fun WarningBanner(w: health.athletedata.app.Weather.Warning) {
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .background(RecYellow.copy(alpha = 0.14f)).padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text("⚠️", fontSize = 20.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(w.title, color = RecYellow, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(w.text, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        InfoIcon(Info.WARNING)
    }
}
