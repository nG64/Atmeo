package health.athletedata.app.ui

import androidx.compose.material.icons.filled.CalendarMonth
import health.athletedata.app.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Progress

/** Alle Einheiten einer Sportart im gewählten Zeitraum. */
@Composable
fun SportSessionsScreen(vm: AppViewModel, sportKey: String, days: Int, onBack: () -> Unit, onOpen: (Progress.Session) -> Unit) {
    DetailBack(onBack = onBack)
    LaunchedEffect(sportKey, days) { vm.loadSportSessions(sportKey, days) }
    val state by vm.sportSessions.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Übersicht", "Overview"))
        }
        LoadContent(state, Modifier, onRetry = { vm.loadSportSessions(sportKey, days) }) {
            SportSessionsContent(sportKey, days, Progress.sessions(it), onOpen)
        }
    }
}

@Composable
fun SportSessionsContent(sportKey: String, days: Int, all: List<Progress.Session>, onOpen: (Progress.Session) -> Unit = {}) {
    val hidden by health.athletedata.app.Hidden.entries.collectAsState()
    val list = all.filterNot { health.athletedata.app.Hidden.isHidden(null, it.date, it.name, hidden) }
    val st = sport(sportKey)
    val longest = list.filter { it.km != null }.maxByOrNull { it.km!! }
    val swim = health.athletedata.app.Units.isSwim(sportKey)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(st.name, color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
                    Text(t("Letzte ${days / 7} Wochen · ${list.size} Einheiten", "Last ${days / 7} weeks · ${list.size} sessions"), color = TextSecondary, fontSize = TextSize.Footnote)
                }
            }
            Spacer(Modifier.height(12.dp))
            MetricRow(
                { m -> Metric(t("Gesamt", "Total"), list.mapNotNull { it.km }.sum().takeIf { it > 0 }?.let { if (swim) health.athletedata.app.Units.meters(it) else "${it.fmt(if (it < 10) 1 else 0)} km" }
                    ?: prettyDuration(list.mapNotNull { it.minutes }.sum()), m, size = 18) },
                { m -> Metric(t("Zeit", "Time"), prettyDuration(list.mapNotNull { it.minutes }.sum()), m, size = 18) },
                { m -> Metric(t("Längste", "Longest"), longest?.km?.let { if (swim) health.athletedata.app.Units.meters(it) else "${it.fmt(if (it < 10) 1 else 0)} km" } ?: "–", m, size = 18) },
            )
        }
        if (list.isEmpty()) EmptyCard(androidx.compose.material.icons.Icons.Filled.CalendarMonth, t("Keine Einheiten im Zeitraum", "No sessions in this period"), t("Wähle oben einen längeren Zeitraum.", "Pick a longer period above."))
        else DarkCard(padding = 6.dp) {
            list.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 12.dp))
                Row(Modifier.fillMaxWidth().clickable { onOpen(s) }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (s == longest) { Spacer(Modifier.width(6.dp)); Pill(t("Längste", "Longest"), st.color) }
                        }
                        Text(prettyDate(s.date), color = TextSecondary, fontSize = TextSize.Caption)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        s.km?.let { Text(if (swim) health.athletedata.app.Units.meters(it) else "${it.fmt(if (it < 10) 2 else 1)} km", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold) }
                        Text(prettyDuration(s.minutes), color = TextSecondary, fontSize = TextSize.Caption)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Einheit-Details, gesucht über Datum und Namen. */
@Composable
fun ActivityByDateScreen(vm: AppViewModel, date: String, name: String, onBack: () -> Unit) {
    DetailBack(onBack = onBack)
    LaunchedEffect(date, name) { vm.loadActivityByDate(date, name); vm.resetFeedback() }
    val state by vm.activity.collectAsState()
    val fb by vm.feedback.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Einheiten", "Sessions"), Modifier.weight(1f))
            ActivityActions(vm, state, null, null, onBack)
        }
        LoadContent(state, Modifier, onRetry = { vm.loadActivityByDate(date, name) }) {
            val act = it.optJSONObject("activity")
            val aid = act?.str("sourceActivityId")
            val isRide = health.athletedata.app.WeekShareBuilder.sportKey(act?.str("sportType")) == "ride"
            LaunchedEffect(it) {
                if (aid != null) vm.loadSameRoute(aid, act)
                // Rad: Verlauf für Zonen-Balken und Diagramme wie bei Einheiten von heute
                if (isRide && aid != null) { vm.loadPerf(); vm.loadIntervalStream(aid, act.str("source"), act.num("elapsedSec")) }
            }
            val same by vm.sameRoute.collectAsState()
            val streams by vm.intervalStreams.collectAsState()
            val perf by vm.perf.collectAsState()
            val ride = remember(it, aid?.let { k -> streams[k] }, aid?.let { k -> streams.containsKey(k) }, perf) {
                if (!isRide) null else RideUi(aid?.let { k -> health.athletedata.app.RideStream.parse(streams[k]) }, aid != null && !streams.containsKey(aid),
                    it.optJSONObject("derived_metrics")?.optJSONObject("basis")?.num("ftp_watts") ?: vm.ftp())
            }
            ActivityContent(it, feedback = fb, sameRoute = aid?.let { k -> same[k] }, ride = ride) { rpe, feel ->
                it.optJSONObject("activity")?.str("id")?.let { aid -> vm.saveFeedback(aid, null, rpe, feel) }
            }
        }
    }
}
