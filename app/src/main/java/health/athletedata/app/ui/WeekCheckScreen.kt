package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.CalendarPlan
import health.athletedata.app.Load
import health.athletedata.app.WeekCheck
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Eintragen in den Google Kalender für eine geplante Einheit. [status] = "sending", Fehlertext oder null. */
class CalendarUi(val entry: CalendarPlan.Entry?, val suggested: Int?, val status: String?, val onAdd: (Int) -> Unit, val onRemove: () -> Unit, /** Steht über athletedata schon um diese Zeit im Kalender. */ val mirrored: LocalTime? = null)

@Composable
fun WeekCheckScreen(vm: AppViewModel, onBack: () -> Unit) {
    DetailBack(onBack = onBack); LaunchedEffect(Unit) { vm.loadPlan(); vm.loadWeekCalendar() }
    val plan by vm.plan.collectAsState(); val cal by vm.weekCalendar.collectAsState(); val pool by vm.pool.collectAsState(); val entries by CalendarPlan.entries.collectAsState(); val status by vm.calendarStatus.collectAsState(); val asked by vm.coachAsked.collectAsState(); val today = LocalDate.now()
    val sessions = (plan as? Load.Ok)?.value?.sessions
    val result = remember(sessions, cal, pool, entries, today) { if (sessions == null || cal.loading && cal.json == null) null else { val (a, b) = WeekCheck.range(today); WeekCheck.check(sessions, cal.json, pool, a, b, today, LocalTime.now().let { it.hour * 60 + it.minute }) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Wochen-Check", "Week check"), Modifier.weight(1f))
        }
        when { result != null -> WeekCheckContent(result, status, asked, CalendarPlan.orphans(entries, sessions.orEmpty(), today, today.plusDays(13)), vm::removeFromCalendar, { l -> l.forEach { s -> s.start?.let { vm.addToCalendar(s.session, it) } } }, vm::askCoach)
            plan is Load.Error -> CardScroll { EmptyCard(Icons.Filled.EventAvailable, t("Der Plan ließ sich nicht laden", "The plan could not be loaded"), (plan as Load.Error).message, t("Nochmal", "Retry") to { vm.loadPlan(force = true) }) }
            else -> CardScroll { LoadingBar() } }
    }
}

@Composable
fun WeekCheckContent(r: WeekCheck.Result, status: Map<String, String> = emptyMap(), asked: Map<String, String> = emptyMap(), old: List<CalendarPlan.Entry> = emptyList(), onRemove: (CalendarPlan.Entry) -> Unit = {}, onAdd: (List<WeekCheck.Slot>) -> Unit = {}, onCoach: (WeekCheck.Move) -> Unit = {}) = CardScroll {
    var confirm by remember { mutableStateOf(false) }; val free = r.slots.filter { it.start != null && !it.entered }
    DarkCard {
        Caps(t("${prettyDate(r.from.toString())} bis ${prettyDate(r.to.toString())}", "${prettyDate(r.from.toString())} to ${prettyDate(r.to.toString())}"))
        Text(WeekCheck.headline(r), color = if (r.slots.isEmpty()) TextPrimary else if (r.stuck.isEmpty()) RecGreen else RecYellow, fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        if (r.slots.isNotEmpty()) Text((if (r.slots.size == 1) t("1 Einheit", "1 session") else t("${r.slots.size} Einheiten", "${r.slots.size} sessions")) + " · " + prettyDuration(r.minutes.toDouble()), color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(top = 2.dp))
        if (!r.calendar) Text(t("Ohne Kalender kann ich nur deine Bad-Zeiten prüfen. Verbinde Google Kalender bei athletedata, dann zählen auch deine Termine.", "Without a calendar I can only check your pool times. Connect Google Calendar at athletedata to include your appointments."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 10.dp))
    }
    r.moves.forEach { m -> val key = "${CalendarPlan.key(m.slot.session)}>${m.to}"; val st = asked[key]
        DarkCard {
            Caps(t("Vorschlag", "Suggestion"), color = RecYellow)
            Text(WeekCheck.line(m), color = TextPrimary, fontSize = TextSize.Headline, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            Text("${WeekCheck.day(m.slot.date, true)}: ${m.slot.why.orEmpty()}.", color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            when (st) { "ok" -> Text(t("✓ Dem Coach geschickt. Der Plan ändert sich, sobald er ihn anpasst.", "✓ Sent to the coach. The plan changes once they adjust it."), color = RecGreen, fontSize = TextSize.Footnote)
                "sending" -> Text(t("Wird gesendet …", "Sending …"), color = TextSecondary, fontSize = TextSize.Footnote)
                else -> { AppOutlinedButton(onClick = { onCoach(m) }, shape = RoundedCornerShape(Corner.Tile)) { Text(t("Dem Coach vorschlagen", "Suggest to the coach")) }; st?.let { Text(it, color = RecRed, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp)) } } }
        } }
    if (old.isNotEmpty()) DarkCard {
        Caps(t("Nicht mehr im Plan", "No longer in the plan"))
        Text(t("Diese Termine hat atmeo eingetragen, die Einheiten wurden seitdem verschoben oder gestrichen.", "atmeo added these events, but the sessions have since been moved or dropped."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        old.forEach { e -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(e.title, color = TextPrimary, fontSize = TextSize.Body); Text("${prettyDate(e.start.toLocalDate().toString())}, ${WeekCheck.clock(e.from)}", color = TextSecondary, fontSize = TextSize.Caption); status[e.key]?.takeIf { it != "sending" }?.let { Text(it, color = RecRed, fontSize = TextSize.Caption) } }
            Text(if (status[e.key] == "sending") "…" else t("Entfernen", "Remove"), color = RecRed, fontSize = TextSize.Body, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable(role = Role.Button) { onRemove(e) }.padding(12.dp)) } }
    }
    if (r.slots.isNotEmpty()) DarkCard {
        r.days.forEachIndexed { i, d ->
            if (i > 0) Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Column(Modifier.width(46.dp)) { Text(WeekCheck.day(d.date), color = TextSecondary, fontSize = TextSize.Caption); Text("${d.date.dayOfMonth}", color = TextPrimary, fontSize = 22.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (d.slots.isEmpty()) Text(t("Kein Training", "No training"), color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(top = 8.dp))
                    d.slots.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) {
                        val sp = sport(s.sport); Icon(sp.icon, sp.name, tint = sp.color, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = TextPrimary, fontSize = TextSize.Body, lineHeight = 19.sp)
                            Text(if (s.start == null) s.why.orEmpty() else s.time + (if (s.entered) t(" · im Kalender", " · in your calendar") else ""), color = if (s.start == null) RecYellow else TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
                            status[CalendarPlan.key(s.session)]?.let { Text(if (it == "sending") t("Wird eingetragen …", "Adding …") else it, color = if (it == "sending") TextSecondary else RecRed, fontSize = TextSize.Caption) }
                        } } }
                    if (d.events > 0) Text(if (d.events == 1) t("1 Termin", "1 appointment") else t("${d.events} Termine", "${d.events} appointments"), color = TextSecondary, fontSize = TextSize.Label)
                }
            }
        }
    }
    if (r.calendar && free.isNotEmpty()) AppOutlinedButton(onClick = { confirm = true }, shape = RoundedCornerShape(Corner.Tile), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.EventAvailable, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (free.size == 1) t("Einheit in den Kalender eintragen", "Add the session to your calendar") else t("${free.size} Einheiten in den Kalender eintragen", "Add ${free.size} sessions to your calendar")) }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, containerColor = CardBg, titleContentColor = TextPrimary, textContentColor = TextSecondary, title = { Text(t("In den Google Kalender eintragen?", "Add to Google Calendar?")) },
        text = { Text(free.joinToString("\n") { "${WeekCheck.day(it.date)} ${it.time}  ${it.title}" } + t("\n\nWer deinen Kalender sehen darf, sieht auch diese Termine.", "\n\nAnyone who can see your calendar can see these too."), lineHeight = 20.sp) },
        confirmButton = { TextButton(onClick = { confirm = false; onAdd(free) }) { Text(t("Eintragen", "Add"), color = RecGreen) } }, dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) } })
}

/** Eine geplante Einheit mit Uhrzeit in den Kalender eintragen oder wieder entfernen. */
@Composable
fun CalendarCard(u: CalendarUi, minutes: Int) = DarkCard {
    Caps(t("Google Kalender", "Google Calendar"))
    val e = u.entry
    if (e != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("${WeekCheck.clock(e.from)}–${WeekCheck.clock(e.from + e.minutes)}", color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold); Text(t("Steht in deinem Kalender", "Is in your calendar"), color = TextSecondary, fontSize = TextSize.Caption) }
        if (u.status != "sending") Text(t("Entfernen", "Remove"), color = RecRed, fontSize = TextSize.Body, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).clickable(role = Role.Button, onClick = u.onRemove).padding(12.dp))
    } else {
        u.mirrored?.let { Text(t("athletedata hat die Einheit schon um ${WeekCheck.clock(it.hour * 60 + it.minute)} eingetragen. Ein eigener Termin käme dazu.", "athletedata has already added this session at ${WeekCheck.clock(it.hour * 60 + it.minute)}. Your own event would be a second one."), color = RecYellow, fontSize = TextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp)) }
        var at by remember(u.suggested) { mutableIntStateOf(u.suggested ?: (17 * 60)) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun step(icon: ImageVector, label: String, by: Int) = Icon(icon, label, tint = TextPrimary, modifier = Modifier.clip(CircleShape).background(CardBg2).clickable(role = Role.Button) { at = ((at + by) / 15 * 15).coerceIn(0, 23 * 60 + 45) }.padding(11.dp).size(18.dp))
            step(Icons.Filled.Remove, t("15 Minuten früher", "15 minutes earlier"), -15)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text("${WeekCheck.clock(at)}–${WeekCheck.clock((at + minutes).coerceAtMost(24 * 60 - 1))}", color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(if (u.suggested == null) t("Zwischen deinen Terminen ist kein Platz", "No gap between your appointments") else if (at == u.suggested) t("passt zu deinen Terminen", "fits your appointments") else t("selbst gewählt", "your choice"), color = TextSecondary, fontSize = TextSize.Caption) }
            step(Icons.Filled.Add, t("15 Minuten später", "15 minutes later"), 15)
        }
        Spacer(Modifier.height(10.dp))
        AppOutlinedButton(onClick = { if (u.status != "sending") u.onAdd(at) }, shape = RoundedCornerShape(Corner.Tile), modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.EventAvailable, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(if (u.status == "sending") t("Wird eingetragen …", "Adding …") else t("In den Kalender eintragen", "Add to calendar")) }
    }
    u.status?.takeIf { it != "sending" }?.let { Text(it, color = RecRed, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp)) }
}
