package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AllSessions
import health.athletedata.app.AppViewModel
import health.athletedata.app.BodyMap
import health.athletedata.app.Gear
import health.athletedata.app.Notes
import health.athletedata.app.Progress
import health.athletedata.app.t
import java.time.LocalDate

/** Breite der Figur im Verhältnis zur Höhe. */
private const val ASPECT = 0.44f

/** Umriss der rechten Bildhälfte: Abstand zur Mitte und Höhe, vom Hals außen herum bis zum Schritt. */
private val HALF = listOf(0.052f to 0.118f, 0.058f to 0.152f, 0.15f to 0.178f, 0.232f to 0.198f, 0.272f to 0.245f, 0.292f to 0.32f, 0.325f to 0.40f, 0.355f to 0.475f, 0.372f to 0.525f, 0.338f to 0.538f, 0.312f to 0.485f, 0.262f to 0.40f, 0.222f to 0.325f, 0.192f to 0.272f,
    0.172f to 0.34f, 0.158f to 0.395f, 0.18f to 0.455f, 0.194f to 0.515f, 0.186f to 0.60f, 0.148f to 0.70f, 0.142f to 0.735f, 0.15f to 0.79f, 0.112f to 0.87f, 0.09f to 0.925f, 0.135f to 0.962f, 0.128f to 0.98f, 0.052f to 0.978f, 0.045f to 0.925f, 0.04f to 0.86f, 0.036f to 0.79f, 0.044f to 0.72f, 0.03f to 0.62f, 0.012f to 0.525f)

internal fun figure(size: Size): Path {
    val pts = HALF.map { (x, y) -> Offset((0.5f + x) * size.width, y * size.height) }; val all = pts + pts.reversed().map { Offset(size.width - it.x, it.y) }
    fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) / 2, (a.y + b.y) / 2)
    // Weiche Kurve durch die Mitten der Kanten
    return Path().apply { val s = mid(all.last(), all.first()); moveTo(s.x, s.y); all.indices.forEach { i -> val a = all[i]; val m = mid(a, all[(i + 1) % all.size]); quadraticTo(a.x, a.y, m.x, m.y) }; close() }
}

/** Farbe und Stärke (0..1) einer Stelle. */
private class Heat(val color: Color, val strength: Float)

/** Eine Seite der Figur; [onPick] bekommt die angetippte Stelle und ihre Seite. */
@Composable
private fun Figure(back: Boolean, heat: (BodyMap.Spot) -> Heat?, modifier: Modifier, onPick: ((String, String) -> Unit)?) {
    val body = CardBg2; val edge = TextSecondary; val dot = TextSecondary; val pick by rememberUpdatedState(onPick); val seen = BodyMap.spots.filter { it.back == back && heat(it) != null }.groupBy { it.area }.map { (a, l) -> Notes.areaName(a, l.map { it.side }.distinct().singleOrNull().orEmpty()) }
    val label = (if (back) t("Körper von hinten", "Body from behind") else t("Körper von vorn", "Body from the front")) + if (seen.isEmpty()) "" else ": " + seen.joinToString(", ")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(ASPECT).semantics { contentDescription = label }.pointerInput(back) { detectTapGestures { o -> BodyMap.hit(o.x / size.width, o.y / size.height, back, ASPECT)?.let { s -> pick?.invoke(s.area, s.side) } } }) {
            val p = figure(size); val line = 1.2.dp.toPx(); val hw = size.width * 0.105f * 2; val hh = size.height * 0.066f * 2; val ho = Offset((size.width - hw) / 2, size.height * 0.008f)
            drawPath(p, body); drawPath(p, edge, alpha = 0.45f, style = Stroke(line)); drawOval(body, ho, Size(hw, hh)); drawOval(edge, ho, Size(hw, hh), alpha = 0.45f, style = Stroke(line))
            BodyMap.spots.filter { it.back == back }.forEach { s -> val c = Offset(s.x * size.width, s.y * size.height); val h = heat(s)
                if (h == null) { if (pick != null) drawCircle(dot, 2.6.dp.toPx(), c, alpha = 0.6f) }
                else { val r = size.height * (0.026f + 0.022f * h.strength); drawCircle(h.color, r * 1.55f, c, alpha = 0.16f); drawCircle(h.color, r, c, alpha = 0.32f + 0.3f * h.strength); drawCircle(h.color, r * 0.42f, c) } }
        }
        Text(if (back) t("hinten", "back") else t("vorn", "front"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Vorder- und Rückseite nebeneinander zum Antippen. */
@Composable
fun BodyPicker(area: String?, side: String, color: Color, modifier: Modifier = Modifier, onPick: (String, String) -> Unit) = Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
    val heat = { s: BodyMap.Spot -> if (s.area == area && (side.isEmpty() || s.side.isEmpty() || s.side == side)) Heat(color, 0.4f) else null }
    Figure(false, heat, Modifier.width(112.dp), onPick); Spacer(Modifier.width(26.dp)); Figure(true, heat, Modifier.width(112.dp), onPick)
}

@Composable
fun BodyScreen(vm: AppViewModel, onBack: () -> Unit) {
    DetailBack(onBack = onBack); LaunchedEffect(Unit) { vm.loadAllSessions() }
    val notes by vm.notes.collectAsState(); val all by vm.allSessions.collectAsState(); val gear by Gear.items.collectAsState(); val today = LocalDate.now()
    val areas = remember(notes, today) { BodyMap.areas(notes, today) }
    // Für den Vergleich mit dem Umfang braucht es die Einheiten bis fünf Wochen vor den ersten Beschwerden
    val need = areas.flatMap { it.episodes }.minOfOrNull { it.from }?.minusDays(35); val lacks = need != null && !all.done && (all.oldest?.isAfter(need) ?: true)
    LaunchedEffect(lacks, all.oldest, all.loading) { if (lacks && all.oldest != null && !all.loading && all.error == null) vm.loadAllSessions(more = true) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Körperkarte", "Body map"), Modifier.weight(1f))
        }
        BodyContent(areas, all.list, if (all.done) LocalDate.MIN.plusYears(1) else all.oldest, gear, today, loading = lacks && all.error == null)
    }
}

@Composable
fun BodyContent(areas: List<BodyMap.Area>, sessions: List<Progress.Session>, oldest: LocalDate?, gear: List<Gear.Item>, today: LocalDate, loading: Boolean = false) = CardScroll {
    if (areas.isEmpty()) { EmptyCard(Icons.Filled.Accessibility, t("Nichts gemeldet", "Nothing reported"), t("Zwickt etwas, tippst du auf „Heute“ unter „Befinden“ auf „Eintragen“ und zeigst auf der Figur, wo. Hier siehst du dann, was öfter kommt und was davor anders war.", "If something niggles, tap “Add” under “How you feel” on Today and point to it on the figure. Here you'll see what keeps coming back and what was different before.")); return@CardScroll }
    val most = areas.maxOf { it.days }; val trips = remember(sessions) { Gear.trips(sessions) }
    DarkCard {
        Text(t("Die letzten zwölf Monate", "The last twelve months"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
        Text(t("Je größer der Punkt, desto mehr Tage mit Beschwerden.", "The bigger the dot, the more days with trouble."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        val heat = { s: BodyMap.Spot -> areas.firstOrNull { it.on(s) }?.let { Heat(sevColor(it.worst), it.days / most.toFloat()) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Figure(false, heat, Modifier.width(140.dp), null); Spacer(Modifier.width(28.dp)); Figure(true, heat, Modifier.width(140.dp), null) }
    }
    areas.forEach { a ->
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.label, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(if (a.open) t("offen", "ongoing") else t("wieder gut", "fine again"), color = if (a.open) RecYellow else RecGreen, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold)
            }
            val n = a.episodes.size; val last = a.episodes.last()
            Text(listOf(if (n == 1) t("1 Mal", "once") else t("$n Mal", "$n times"), if (a.days == 1) t("1 Tag", "1 day") else t("${a.days} Tage", "${a.days} days"), t("zuletzt ab ${prettyDate(last.from.toString())}", "last from ${prettyDate(last.from.toString())}")).joinToString(" · "), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp))
            val clue = remember(a, sessions, oldest) { BodyMap.clue(a, sessions, oldest) }; val shoes = remember(a, gear, trips) { BodyMap.shoes(a, gear, trips) }
            listOfNotNull(clue?.let(BodyMap::line), shoes).forEach { Text(it, color = TextPrimary, fontSize = TextSize.Body, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp)) }
        }
    }
    if (loading) { Text(t("Ältere Einheiten werden geladen …", "Loading older sessions …"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(horizontal = 4.dp)); LoadingBar() }
    Text(t("Das sind Zusammenhänge, keine Diagnose. Bleibt der Schmerz oder wird er stärker, geh damit zum Arzt oder zur Physiotherapie.", "These are correlations, not a diagnosis. If the pain stays or gets worse, see a doctor or physiotherapist."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
}
