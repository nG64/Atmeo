package health.athletedata.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import health.athletedata.app.AllSessions
import health.athletedata.app.AppViewModel
import health.athletedata.app.Progress
import health.athletedata.app.t

/** Eingang im Training-Tab. */
@Composable
fun AllSessionsRow(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().card().clickable(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Icons.AutoMirrored.Filled.ViewList, Teal, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Alle Einheiten", "All sessions"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
            Text(t("Jedes Training nach Monaten – mit Suche und Filter", "Every session by month – with search and filter"), color = TextSecondary, fontSize = TextSize.Caption)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun AllSessionsScreen(vm: AppViewModel, onBack: () -> Unit, onOpen: (Progress.Session) -> Unit) {
    DetailBack(onBack = onBack)
    LaunchedEffect(Unit) { vm.loadAllSessions() }
    val st by vm.allSessions.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Alle Einheiten", "All sessions"), Modifier.weight(1f))
        }
        AllSessionsContent(st, onMore = { vm.loadAllSessions(more = true) }, onRetry = { vm.loadAllSessions() }, onOpen = onOpen)
    }
}

private fun sportName(key: String) = if (key == "other") t("Sonstige", "Other") else sport(key).name

@Composable
fun AllSessionsContent(st: AllSessions.State, onMore: () -> Unit = {}, onRetry: () -> Unit = {}, onOpen: (Progress.Session) -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    val hidden by health.athletedata.app.Hidden.entries.collectAsState()
    val visible = st.list.filterNot { health.athletedata.app.Hidden.isHidden(null, it.date, it.name, hidden) }
    val shown = AllSessions.filter(visible, filter, query) { sport(it).name }
    val months = AllSessions.months(shown)
    val oldestLabel = st.oldest?.let { AllSessions.monthLabel(java.time.YearMonth.from(it)) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "search") {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text(t("Suchen, z. B. Schwelle oder Laufen", "Search, e.g. threshold or running"), color = TextSecondary) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = TextSecondary) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, t("Leeren", "Clear")) } },
                singleLine = true,
                shape = RoundedCornerShape(Corner.Card),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = CardBg, focusedContainerColor = CardBg,
                    unfocusedBorderColor = Color.Transparent, focusedBorderColor = Track,
                ),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
        val sports = AllSessions.sports(visible)
        if (sports.size > 1) item(key = "chips") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("all") + sports).forEach { k ->
                    FilterChip(
                        selected = filter == k, onClick = { filter = if (filter == k && k != "all") "all" else k },
                        label = { Text(if (k == "all") t("Alle", "All") else sportName(k)) },
                        leadingIcon = if (k == "all" || k == "other") null else ({ Icon(sport(k).icon, null, Modifier.size(16.dp), tint = if (filter == k) OnText else sport(k).color) }),
                        colors = FilterChipDefaults.filterChipColors(containerColor = CardBg, labelColor = TextSecondary,
                            selectedContainerColor = TextPrimary, selectedLabelColor = OnText),
                        border = null,
                    )
                }
            }
        }
        if (query.isNotBlank() && oldestLabel != null) item(key = "hint") {
            Text(t("Sucht in den geladenen Monaten ab $oldestLabel", "Searching the loaded months since $oldestLabel"),
                color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(start = 4.dp))
        }

        when {
            st.list.isEmpty() && st.loading -> item(key = "skeleton") { DarkCard { SkeletonLines(6) } }
            st.list.isEmpty() && st.error != null -> item(key = "error") {
                EmptyCard(Icons.AutoMirrored.Filled.ViewList, t("Konnte nicht laden", "Couldn't load"), st.error, action = t("Nochmal", "Retry") to onRetry)
            }
            st.list.isNotEmpty() && shown.isEmpty() -> item(key = "none") {
                EmptyCard(Icons.Filled.SearchOff, t("Nichts gefunden", "Nothing found"),
                    if (st.done) t("Auch in älteren Monaten nicht.", "Not in older months either.") else t("Lade ältere Monate, um weiter zu suchen.", "Load older months to keep searching."))
            }
        }

        months.forEach { m ->
            item(key = "h${m.ym}") { MonthHeader(m) }
            item(key = "m${m.ym}") {
                DarkCard(padding = 6.dp) {
                    m.sessions.forEachIndexed { i, s ->
                        if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(start = 58.dp, end = 12.dp))
                        SessionRow(s) { onOpen(s) }
                    }
                }
            }
        }

        if (st.list.isNotEmpty() || st.oldest != null) item(key = "more") {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when {
                    st.loading -> { LoadingBar(Modifier.fillMaxWidth(0.5f)); Spacer(Modifier.height(8.dp))
                        Text(t("Lade ältere Einheiten …", "Loading older sessions …"), color = TextSecondary, fontSize = TextSize.Caption) }
                    st.done -> Text(t("Keine älteren Einheiten gefunden", "No older sessions found"), color = TextSecondary, fontSize = TextSize.Caption)
                    else -> AppOutlinedButton(onClick = onMore) { Text(t("Ältere laden", "Load older")) }
                }
                if (st.error != null && st.list.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(st.error, color = RecYellow, fontSize = TextSize.Caption)
                }
                oldestLabel?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(t("Geladen ab $it", "Loaded since $it"), color = TextSecondary.copy(alpha = 0.7f), fontSize = TextSize.Label)
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(m: AllSessions.Month) {
    val n = m.sessions.size
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(AllSessions.monthLabel(m.ym), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("$n ${if (n == 1) t("Einheit", "session") else t("Einheiten", "sessions")} · ${prettyDuration(m.minutes)}",
            color = TextSecondary, fontSize = TextSize.Caption)
    }
}

@Composable
private fun SessionRow(s: Progress.Session, onClick: () -> Unit) {
    val st = sport(s.sport ?: "")
    val swim = health.athletedata.app.Units.isSwim(s.sport ?: "")
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(st.icon, st.color, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name.ifBlank { st.name }, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(prettyDate(s.date), color = TextSecondary, fontSize = TextSize.Caption)
                AllSessions.legLabel(s.leg)?.let { Spacer(Modifier.width(6.dp)); Pill(it, st.color) }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            s.km?.takeIf { it > 0 }?.let {
                Text(if (swim) health.athletedata.app.Units.meters(it) else "${it.fmt(if (it < 10) 2 else 1)} km", color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold, fontFamily = NumberFont)
            }
            Text(prettyDuration(s.minutes), color = if (s.km != null && s.km > 0) TextSecondary else TextPrimary, fontSize = if (s.km != null && s.km > 0) TextSize.Caption else TextSize.Body,
                fontWeight = if (s.km != null && s.km > 0) FontWeight.Normal else FontWeight.Bold)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}
