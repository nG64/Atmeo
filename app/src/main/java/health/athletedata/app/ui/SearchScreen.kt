package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Finder
import health.athletedata.app.Progress
import health.athletedata.app.t

/** Ein Treffer: Zeile mit Symbol; [go] führt hin. */
class Hit(val icon: ImageVector, val color: Color, val sub: String?, val go: SearchGo, /** Nur bei Einheiten. */ val session: Progress.Session? = null)

/** Wohin ein Treffer führt. */
sealed interface SearchGo {
    class Session(val date: String, val name: String) : SearchGo
    /** Eine Runde im Streckenbuch, „Name|km“. */
    class Route(val key: String) : SearchGo
    class Metric(val metric: KeyMetric) : SearchGo
    class Explain(val info: Info) : SearchGo
    class Settings(val page: String) : SearchGo
    /** Seiten der App: „tab:1“, „progress:4“, „today:season“, „recap“, „year“. */
    class Page(val key: String) : SearchGo
    /** Erst eine kurze Erklärung, dann weiter. */
    class How(val feature: Feature) : SearchGo
}

private const val FEATURES = -1; private const val PAGES = 0; private const val VALUES = 1; private const val SESSIONS = 2; private const val SETTINGS = 3; private const val EXPLAIN = 4
private fun groupName(g: Int) = when (g) { FEATURES -> t("Funktionen", "Features"); PAGES -> t("Bereiche", "Pages"); VALUES -> t("Werte", "Values"); SESSIONS -> t("Einheiten", "Sessions"); SETTINGS -> t("Einstellungen", "Settings"); else -> t("Erklärungen", "Explanations") }

/** Alles, was sich finden lässt; Stichworte in beiden Sprachen, damit auch „sleep“ in der deutschen App trifft. */
internal fun searchIndex(sessions: List<Progress.Session>, settings: List<Triple<String, String, String>> = settingsPages()): List<Finder.Entry<Hit>> = buildList {
    fun page(title: String, words: String, icon: ImageVector, color: Color, key: String) = add(Finder.Entry(PAGES, title, words, value = Hit(icon, color, null, SearchGo.Page(key))))
    page(t("Plan", "Plan"), "training woche kalender workout uhr garmin week calendar watch", Sym.Calendar, LoadBlue, "tab:1")
    page(t("Ernährung", "Nutrition"), "essen mahlzeit kalorien eiweiß protein trinken wasser kohlenhydrate food meal calories water carbs", Sym.Fuel, RecYellow, "tab:2")
    page(t("Schlaf", "Sleep"), "nacht schlafenszeit tiefschlaf rem night bedtime", Sym.Night, SleepPurple, "tab:3")
    page(t("Zielrennen und Saison", "Goal race and season"), "wettkampf rennen triathlon form fitness formkurve countdown race", Sym.Goal, RecYellow, "today:season")
    page(t("Bestwerte", "Bests"), "rekord ftp watt pace leistungskurve record power personal best", Sym.Chart, LoadBlue, "progress:1")
    page(t("Kraft", "Strength"), "gewicht heben hevy übungen kniebeuge exercises squat gym", Icons.Filled.FitnessCenter, Teal, "progress:2")
    page(t("Gewicht und Watt pro kg", "Weight and watts per kg"), "körper wunschgewicht waage weight body scale", Icons.Filled.MonitorWeight, Teal, "progress:3")
    page(t("Strecken", "Routes"), "streckenbuch lieblingsrunde route runde pendeln loop commute", Icons.Filled.Route, RecGreen, "progress:4")
    page(t("Schuhe, Kette und Rad", "Shoes, chain and bike"), "material laufschuhe kilometer wartung ersetzen gear shoes chain service", Sym.Ride, RecGreen, "progress:7")
    page(t("Körper und Trends", "Body and trends"), "verlauf fitness ctl hrv ruhepuls schlaf werte history values", Icons.AutoMirrored.Filled.TrendingUp, LoadBlue, "progress:5")
    page(t("Was dir guttut", "What helps you"), "zusammenhänge einfluss insights", Sym.Idea, RecGreen, "progress:6")
    page(t("Wochenrückblick", "Weekly recap"), "woche story teilen week share", Sym.Sparkle, SleepPurple, "recap")
    page(t("Jahresrückblick", "Year in review"), "jahr story year review", Sym.Sparkle, SleepPurple, "year")
    page(t("Galerie", "Gallery"), "teilen überflug jahresfilm duell rennfilm poster 3d karten video film story share flyover cards", Sym.Gallery, SleepPurple, "gallery")
    page(t("Wochen-Check", "Week check"), "termine kalender google sonntag tauschen verschieben passt calendar appointments swap", Sym.Calendar, LoadBlue, "weekcheck")
    page(t("Einheiten als Tabelle", "Sessions as a table"), "export csv excel gpx daten mitnehmen download data", Icons.Filled.FileDownload, TextSecondary, "export")
    page(t("Körperkarte", "Body map"), "schmerz wehwehchen verletzung knie wade rücken befinden pain injury niggle", Icons.Filled.Accessibility, RecYellow, "today:body")
    page(t("Schlüsseleinheiten", "Key sessions"), "intervalle vergleich watt puls schwelle vo2max intervals threshold compare", Icons.Filled.Repeat, LoadBlue, "progress:1")
    page(t("Rennstrecke und Tempoplan", "Race course and pacing plan"), "gpx tcx strecke höhenprofil pacing watt anstieg überflug rennen course climb flyover race", Icons.Filled.Route, RecGreen, "today:season")
    page(t("Wochen- und Jahresziel", "Weekly and yearly goal"), "ziel kilometer stunden fortschritt goal distance hours target", Icons.Filled.Flag, RecGreen, "progress:0")
    page(t("Heute anpassen", "Customise Today"), "karten reihenfolge ausblenden tagesring kugeln tageszeit cards order hide", Sym.Tune, TextSecondary, "today:layout")
    features().forEach { f -> add(Finder.Entry(FEATURES, f.title, f.words, value = Hit(f.icon, f.color, f.sub, if (f.how == null && f.page != null) SearchGo.Page(f.page) else SearchGo.How(f)))) }
    extraHits().forEach { page(it.title, it.words, it.icon, it.color, "x:${it.key}") }
    KeyMetric.entries.forEach { m -> add(Finder.Entry(VALUES, m.title, "${m.titleDe} ${m.titleEn}", m.info, Hit(m.icon, m.color, t("Verlauf und Durchschnitt", "History and average"), SearchGo.Metric(m)))) }
    sessions.forEach { s -> val sp = sport(s.sport ?: "")
        add(Finder.Entry(SESSIONS, s.name.ifBlank { sp.name }, "${sp.name} ${s.sport.orEmpty()} ${prettyDate(s.date)} ${s.date}", value = Hit(sp.icon, sp.color, listOfNotNull(prettyDate(s.date), s.km?.let { "${it.fmt(1)} km" }, s.minutes?.let { prettyDuration(it) }).joinToString(" · "), SearchGo.Session(s.date, s.name), s))) }
    settings.forEach { (page, title, words) -> add(Finder.Entry(SETTINGS, title, words, value = Hit(Sym.Tune, TextSecondary, null, SearchGo.Settings(page)))) }
    Info.entries.forEach { i -> add(Finder.Entry(EXPLAIN, i.title, i.titleDe, i.body, Hit(Icons.Outlined.Info, Teal, i.body.replace("\n", " ").trim(), SearchGo.Explain(i)))) }
}

/** Ein Feld für alles: Einheiten, Werte, Einstellungen, Erklärungen und Seiten. */
@Composable
fun SearchScreen(vm: AppViewModel, onClose: () -> Unit, onSettings: (String) -> Unit, onPage: (String) -> Unit) {
    LaunchedEffect(Unit) { vm.loadAllSessions() }
    val st by vm.allSessions.collectAsState(); val hidden by health.athletedata.app.Hidden.entries.collectAsState()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Offener Treffer liegt über der Suche; Zurück führt wieder zu den Treffern
    val at = open; val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    if (at != null) Box(Modifier.fillMaxSize().background(Bg)) {
        if (at.startsWith("metric:")) MetricScreen(vm, KeyMetric.valueOf(at.removePrefix("metric:"))) { open = null }
        else at.split("|", limit = 2).let { ActivityByDateScreen(vm, it[0], it.getOrElse(1) { "" }) { open = null } }
    } else pages.SaveableStateProvider("list") {
        androidx.activity.compose.BackHandler(onBack = onClose)
        val sessions = remember(st.list, hidden) { st.list.filterNot { health.athletedata.app.Hidden.isHidden(null, it.date, it.name, hidden) } }
        // Das Streckenbuch liegt meist schon auf dem Handy; für die Suche allein wird es nicht geladen
        val routes by androidx.compose.runtime.produceState(emptyList<Progress.Route>()) { value = vm.routeBook() }
        SearchContent(sessions, st.loading, routes = routes, onClose = onClose) { go -> when (go) {
            is SearchGo.Session -> open = "${go.date}|${go.name}"
            is SearchGo.Metric -> open = "metric:${go.metric.name}"
            is SearchGo.Settings -> onSettings(go.page)
            is SearchGo.Page -> onPage(go.key)
            is SearchGo.Route -> { vm.routeOpen.value = go.key; onPage("progress:4") }
            is SearchGo.Explain, is SearchGo.How -> {}
        } }
    }
}

@Composable
fun SearchContent(sessions: List<Progress.Session>, loading: Boolean = false, start: String = "", focus: Boolean = true, routes: List<Progress.Route> = emptyList(), onClose: () -> Unit = {}, onGo: (SearchGo) -> Unit = {}) {
    var q by rememberSaveable { mutableStateOf(start) }; var explain by remember { mutableStateOf<Info?>(null) }
    explain?.let { InfoDialog(it) { explain = null } }
    var how by remember { mutableStateOf<Feature?>(null) }; how?.let { f -> FeatureDialog(f, { p -> onGo(if (p.startsWith("settings:")) SearchGo.Settings(p.removePrefix("settings:")) else SearchGo.Page(p)) }) { how = null } }
    val index = remember(sessions, health.athletedata.app.I18n.lang) { searchIndex(sessions) }
    val hits = remember(index, q) { Finder.find(q, index).filter { it.group != FEATURES }.let { Finder.find(q, index.filter { e -> e.group == FEATURES }, perGroup = 8) + it } }
    // Viele gleichnamige Einheiten: zusammenfassen statt sechsmal dasselbe zu zeigen
    val digest = remember(index, q) { if (q.isBlank()) null else health.athletedata.app.SearchDigest.of(Finder.find(q, index.filter { it.group == SESSIONS }, perGroup = Int.MAX_VALUE).mapNotNull { it.value.session }) }
    var allOf by rememberSaveable(digest?.name) { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focus && q.isEmpty()) runCatching { field.requestFocus() } }
    Column(Modifier.fillMaxSize().background(Bg).imePadding().readable()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            OutlinedTextField(q, { q = it }, Modifier.weight(1f).focusRequester(field), singleLine = true, shape = RoundedCornerShape(Corner.Card),
                placeholder = { Text(t("Einheit, Wert, Einstellung …", "Session, value, setting …"), color = TextSecondary, maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = TextSecondary) },
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, t("Leeren", "Clear")) } },
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg, focusedContainerColor = CardBg, unfocusedBorderColor = Color.Transparent, focusedBorderColor = Track))
        }
        // Ohne Eingabe: die letzten Einheiten und die wichtigsten Bereiche als Einstieg
        val shown = if (q.isBlank()) index.filter { it.group == SESSIONS }.take(3) + index.filter { it.group == PAGES }.take(6) + index.filter { it.group == VALUES }.take(3) else hits
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (shown.isEmpty()) item { Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t("Nichts gefunden", "Nothing found"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                Text(t("Einheiten werden in den zuletzt geladenen Monaten gesucht. Versuch es mit einem kürzeren Wort.", "Sessions are searched in the most recently loaded months. Try a shorter word."), color = TextSecondary, fontSize = TextSize.Body, lineHeight = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) } }
            val groups = shown.groupBy { it.group }.toList().let { l -> if (q.isBlank()) l else l.sortedBy { it.first } }
            items(groups, key = { it.first }) { (g, l) ->
                Column {
                    if (g == SESSIONS && digest != null) health.athletedata.app.SearchDigest.route(digest.name, routes)?.let { r -> val best = health.athletedata.app.RouteLog.best(r); val sp = sport(if (r.run) "run" else "ride")
                        Caps(t("Runde", "Route"), Modifier.padding(start = 4.dp, bottom = 8.dp))
                        DarkCard(padding = 4.dp) { HitRow(r.name, Hit(sp.icon, sp.color, t("${r.rides.size}-mal in 12 Monaten · Bestzeit ", "${r.rides.size} times in 12 months · best ") + health.athletedata.app.RideStream.clock(best.minutes * 60), SearchGo.Route("${r.name}|${r.km}"))) { onGo(SearchGo.Route("${r.name}|${r.km}")) } }
                        androidx.compose.foundation.layout.Spacer(Modifier.size(14.dp)) }
                    Caps(if (g == SESSIONS && q.isBlank()) t("Zuletzt", "Recent") else groupName(g), Modifier.padding(start = 4.dp, bottom = 8.dp))
                    if (g == SESSIONS && digest != null) DigestCards(digest, routes, allOf, { allOf = !allOf }, onGo)
                    else DarkCard(padding = 4.dp) { l.forEachIndexed { i, e -> if (i > 0) androidx.compose.material3.HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(start = 60.dp))
                        HitRow(e.title, e.value) { when (val go = e.value.go) { is SearchGo.Explain -> explain = go.info; is SearchGo.How -> how = go.feature; else -> onGo(go) } } } }
                }
            }
            if (loading && sessions.isEmpty()) item { LoadingBar(Modifier.fillMaxWidth()) }
        }
    }
}

/** Zuletzt, Schnellste und Weiteste; der Rest klappt auf. */
@Composable
private fun DigestCards(d: health.athletedata.app.SearchDigest, routes: List<Progress.Route>, open: Boolean, onOpen: () -> Unit, onGo: (SearchGo) -> Unit) = DarkCard(padding = 4.dp) {
    fun hit(s: Progress.Session) = sport(s.sport ?: "").let { sp -> Hit(sp.icon, sp.color, listOfNotNull(s.km?.let { "${it.fmt(1)} km" }, s.minutes?.let { prettyDuration(it) }).joinToString(" · "), SearchGo.Session(s.date, s.name)) }
    @Composable fun line() = androidx.compose.material3.HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(start = 60.dp))
    if (health.athletedata.app.SearchDigest.route(d.name, routes) == null) Text("${d.name} · ${d.all.size}×", color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp))
    if (!open) d.picks.forEachIndexed { i, (word, s) -> if (i > 0) line(); HitRow("$word: ${prettyDate(s.date)}", hit(s)) { onGo(SearchGo.Session(s.date, s.name)) } }
    else d.all.take(100).forEachIndexed { i, s -> if (i > 0) line(); HitRow(prettyDate(s.date), hit(s)) { onGo(SearchGo.Session(s.date, s.name)) } }
    if (d.all.size > d.picks.size) { line(); InlineFold(if (open) t("Weniger anzeigen", "Show less") else t("Alle ${d.all.size} anzeigen", "Show all ${d.all.size}"), open, Modifier.padding(horizontal = 12.dp), onOpen) }
    d.others.take(3).forEach { s -> line(); HitRow(s.name.ifBlank { sport(s.sport ?: "").name }, hit(s).let { h -> Hit(h.icon, h.color, "${prettyDate(s.date)} · ${h.sub}", h.go) }) { onGo(SearchGo.Session(s.date, s.name)) } }
}

@Composable
private fun HitRow(title: String, h: Hit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(h.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(h.icon, null, tint = h.color, modifier = Modifier.size(18.dp)) }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            h.sub?.let { Text(it, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}
