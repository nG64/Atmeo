package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import health.athletedata.app.Bag
import health.athletedata.app.WakeAlarm
import health.athletedata.app.appPrefs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Bedtime
import health.athletedata.app.I18n
import health.athletedata.app.Nutrition
import health.athletedata.app.PlanGlance
import health.athletedata.app.Pool
import health.athletedata.app.Weather
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate

/** Ein Balken je Wochentag, nach Sportart geteilt: gefüllt = erledigt, blass = geplant, grau = ausgelassen. */
@Composable
internal fun WeekBars(days: List<Pair<LocalDate, List<JSONObject>>>, today: LocalDate, height: Dp = 62.dp) {
    fun minutes(l: List<JSONObject>) = l.sumOf { PlanGlance.minutes(it) ?: 0.0 }
    val max = days.maxOf { minutes(it.second) }.coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth()) {
        days.forEach { (d, ss) ->
            val min = minutes(ss)
            val words = if (ss.isEmpty()) t("kein Training", "no training") else "${prettyDuration(min)}, ${ss.count { it.optString("status") == "completed" }}/${ss.size} ${t("erledigt", "done")}"
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${prettyDate(d.toString())}: $words" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.width(24.dp).height(height)) {
                    if (ss.isEmpty()) { drawCircle(Track, 2.5.dp.toPx(), Offset(size.width / 2, size.height - 3.dp.toPx())); return@Canvas }
                    val full = (size.height * (min / max)).toFloat().coerceAtLeast(10.dp.toPx())
                    val shape = Path().apply { addRoundRect(RoundRect(0f, size.height - full, size.width, size.height, CornerRadius(5.dp.toPx()))) }
                    clipPath(shape) {
                        var y = size.height; val gap = 1.5.dp.toPx()
                        // Erledigtes unten, damit der Balken sich im Lauf des Tages füllt
                        ss.sortedBy { if (it.optString("status") == "completed") 0 else 1 }.forEach { s ->
                            val share = if (min > 0) (PlanGlance.minutes(s) ?: 0.0) / min else 1.0 / ss.size
                            val h = (full * share).toFloat(); val c = sport(s.optString("sport")).color
                            drawRect(when (s.optString("status")) { "completed" -> c; "skipped" -> Track; else -> c.copy(alpha = 0.32f) }, Offset(0f, y - h), Size(size.width, (h - gap).coerceAtLeast(1f)))
                            y -= h
                        }
                    }
                }
                Spacer(Modifier.height(7.dp))
                Text(shortWeekday(d.toString()), color = if (d == today) TextPrimary else TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false,
                    fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

/** „Deine Woche“ auf Heute: was geschafft ist und was noch kommt; ein Tipp öffnet den Plan. */
@Composable
fun WeekCard(w: PlanGlance.Week, today: LocalDate, onOpen: () -> Unit) {
    if (w.isEmpty) return
    Column(Modifier.fillMaxWidth().card().clickable(role = Role.Button, onClickLabel = t("Plan öffnen", "Open plan"), onClick = onOpen).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Caps(t("Deine Woche", "Your week"), Modifier.weight(1f), area = Area.TRAINING); Chevron() }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
            Text(minutesToHm(w.done), color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(t(" von ${minutesToHm(w.planned)} h", " of ${minutesToHm(w.planned)} h"), color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(bottom = 5.dp))
            Text(when (w.left) { 0 -> t("nichts mehr offen", "nothing left"); 1 -> t("noch 1 Einheit", "1 session left"); else -> t("noch ${w.left} Einheiten", "${w.left} sessions left") },
                color = TextSecondary, fontSize = TextSize.Footnote, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 8.dp, bottom = 5.dp))
        }
        WeekBars(w.days, today, 44.dp)
    }
}

/** „Morgen vorbereiten“, abends auf Heute: Einheiten, Kleidung für den Weg, Essen und Schlaf. */
@Composable
fun TomorrowCard(n: PlanGlance.Next, commute: Weather.Commute?, pool: Map<Int, Pool.Day>, bed: Bedtime.Tip?, openBag: Boolean = false, onOpen: (JSONObject) -> Unit) = DarkCard {
    val day = n.day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, I18n.locale)
    Caps(t("Morgen, $day", "Tomorrow, $day"), area = Area.RECOVERY)
    val kinds = n.sessions.map { sport(it.optString("sport")).name }.distinct()
    Text(if (kinds.isEmpty()) t("Ruhetag", "Rest day") else if (kinds.size == 1) kinds[0] else kinds.dropLast(1).joinToString(", ") + t(" und ", " and ") + kinds.last(),
        color = TextPrimary, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
    var first = true
    @Composable fun line(icon: ImageVector, color: Color, title: String, sub: String?, onClick: (() -> Unit)? = null) {
        if (!first) Hairline(); first = false
        Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, color); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = TextSize.Body, lineHeight = 20.sp)
                if (!sub.isNullOrBlank()) Text(sub, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp)
            }
            if (onClick != null) Chevron()
        }
    }
    n.sessions.forEach { s ->
        val (title, far) = PlanGlance.title(s); val st = sport(s.optString("sport"))
        val water = if (s.optString("sport").equals("Swim", true)) Pool.hint(pool, n.day, PlanGlance.minutes(s)) else null
        line(st.icon, st.color, title.ifBlank { st.name }, listOfNotNull(far, PlanGlance.minutes(s)?.let { prettyDuration(it) }, water).joinToString(" · ")) { onOpen(s) }
    }
    commute?.takeIf { it.date == n.day.toString() }?.let { w ->
        val wear = w.wear; val same = wear.firstOrNull()?.takeIf { x -> w.windows.none { x.startsWith(it.label) } }
        val sky = w.windows.joinToString(" · ") { "${it.label} ${Weather.temps(it.tempMin, it.tempMax)}, " + if (it.rainProb >= 50) t("Regen ${it.rainProb} %", "rain ${it.rainProb}%") else t("trocken", "dry") }
        line(Sym.Clothes, LoadBlue, t("Für den Weg", "For the way") + (same?.let { ": $it" } ?: ""), ((if (same != null) wear.drop(1) else wear) + sky).joinToString("\n"))
    }
    val (level, g, _) = n.carbs
    val tip = when (level) {
        Nutrition.CarbLevel.HIGH -> t("Heute Abend und morgen früh Reis, Nudeln, Brot oder Haferflocken", "Rice, pasta, bread or oats tonight and tomorrow morning")
        Nutrition.CarbLevel.MID -> t("Ein Frühstück mit Haferflocken oder Brot passt gut", "A breakfast with oats or bread fits well")
        Nutrition.CarbLevel.LOW -> t("Normal essen reicht", "Normal meals are enough")
    }
    line(Sym.Fuel, Area.NUTRITION.color, when (level) { Nutrition.CarbLevel.HIGH -> t("Viel", "Plenty of carbs"); Nutrition.CarbLevel.MID -> t("Mittlerer Bedarf an", "Moderate need for carbs"); else -> t("Wenig", "Few carbs") } +
        t(" Kohlenhydrate${if (level == Nutrition.CarbLevel.MID) "n" else ""}: $g g pro kg", ": $g g per kg"), tip)
    val ctx = LocalContext.current
    bed?.let {
        line(Sym.Night, SleepPurple, t("Heute ins Bett bis ${Pool.fmt(it.bed)}", "Bed tonight by ${Pool.fmt(it.bed)}"), listOfNotNull(t("Für ${minutesToHm(it.sleepMin.toDouble())} h Schlaf", "For ${minutesToHm(it.sleepMin.toDouble())} h of sleep"), it.debtNote).joinToString(" · "))
        Hairline(); AlarmRow(n.day, it.wake)
    }
    val bag by Bag.entries.collectAsState(); val items = remember(n, commute, bag.own) { Bag.items(n.sessions, commute?.takeIf { it.date == n.day.toString() }, bag.own) }
    if (items.isNotEmpty()) {
        Hairline(); val done = Bag.checked(bag, n.day); val p = appPrefs(ctx)
        BagRow(items, done, startOpen = openBag, onToggle = { Bag.toggle(p, n.day, it) }, onAdd = { Bag.addOwn(p, it) }, onRemove = { Bag.removeOwn(p, it) })
    }
}

/** Aufstehzeit mit Knopf: Die Uhr-App des Handys stellt den Wecker. */
@Composable
private fun AlarmRow(day: LocalDate, wake: java.time.LocalTime) {
    val ctx = LocalContext.current; var set by remember(day, wake) { mutableStateOf(WakeAlarm.isSet(ctx, day, wake)) }; var failed by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Icons.Filled.Alarm, LoadBlue); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Aufstehen ${Pool.fmt(wake)}", "Get up ${Pool.fmt(wake)}"), color = TextPrimary, fontSize = TextSize.Body)
            if (set) Text(t("An die Uhr-App übergeben", "Passed to your clock app"), color = TextSecondary, fontSize = TextSize.Caption)
            if (failed) Text(t("Keine Uhr-App gefunden, die Wecker annimmt", "No clock app found that accepts alarms"), color = RecYellow, fontSize = TextSize.Caption)
        }
        if (!set) AppOutlinedButton(onClick = { set = WakeAlarm.set(ctx, day, wake); failed = !set }, shape = RoundedCornerShape(Corner.Tile)) { Text(t("Wecker stellen", "Set alarm"), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold) }
    }
}

/** „Tasche packen“: aufklappen, abhaken, eigene Sachen ergänzen. */
@Composable
internal fun BagRow(items: List<Bag.Item>, done: Set<String>, startOpen: Boolean = false, onToggle: (String) -> Unit, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(startOpen) }; var adding by rememberSaveable { mutableStateOf(false) }; var text by rememberSaveable { mutableStateOf("") }
    val n = items.count { it.id in done }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) t("Zuklappen", "Collapse") else t("Aufklappen", "Expand")) { open = !open }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Icons.Filled.ShoppingBag, Teal); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Tasche packen", "Pack your bag"), color = TextPrimary, fontSize = TextSize.Body)
            Text(if (n == items.size) t("Alles eingepackt", "All packed") else t("$n von ${items.size} eingepackt", "$n of ${items.size} packed"), color = if (n == items.size) RecGreen else TextSecondary, fontSize = TextSize.Caption)
        }
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.rotate(if (open) 180f else 0f))
    }
    if (!open) return
    items.chunked(2).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { x -> val on = x.id in done
            Row(Modifier.weight(1f).heightIn(min = 44.dp).toggleable(on, role = Role.Checkbox) { onToggle(x.id) }, verticalAlignment = Alignment.CenterVertically) {
                Icon(if (on) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null, tint = if (on) RecGreen else TextSecondary, modifier = Modifier.size(22.dp))
                Text(x.text, color = if (on) TextSecondary else TextPrimary, fontSize = TextSize.Footnote, textDecoration = if (on) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
                if (x.own) IconButton(onClick = { onRemove(x.id) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.Close, t("${x.text} entfernen", "Remove ${x.text}"), tint = TextSecondary, modifier = Modifier.size(16.dp)) }
            } }
        if (row.size == 1) Spacer(Modifier.weight(1f))
    } }
    fun add() { onAdd(text); text = ""; adding = false }
    if (adding) Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, Modifier.weight(1f), singleLine = true, label = { Text(t("Was soll mit?", "What should come along?")) }, shape = RoundedCornerShape(Corner.Tile),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
        TextButton(onClick = { add() }) { Text(t("Merken", "Keep"), color = RecGreen, fontWeight = FontWeight.Bold) }
    } else TextButton(onClick = { adding = true }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(t("+ Eigenes hinzufügen", "+ Add your own"), color = RecGreen, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold) }
}
