package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.I18n
import health.athletedata.app.Intervals
import health.athletedata.app.Nutrition
import health.athletedata.app.RaceWeek
import health.athletedata.app.TrainingFuel
import health.athletedata.app.YearAgo
import health.athletedata.app.t
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

private fun f1(v: Double) = String.format(I18n.locale, "%.1f", v)
private fun hm(t: LocalTime) = "${t.hour}:${"%02d".format(t.minute)}"

// ---------- Rennwoche ----------

class RaceWeekUi(
    val race: health.athletedata.app.Race, val days: Long, val taper: RaceWeek.Taper,
    val carbLoad: List<Pair<LocalDate, Int>>, val carbsToday: Double?,
    val items: List<RaceWeek.Item>, val checked: Set<String>, val onToggle: (String) -> Unit = {}, val onAdd: (String) -> Unit = {},
    val start: LocalTime?, val onStart: (LocalTime) -> Unit = {}, val timeline: List<Pair<LocalTime, String>> = emptyList(),
    val weather: String? = null,
)

@Composable
fun RaceWeekCards(ui: RaceWeekUi, today: LocalDate = LocalDate.now(), now: LocalTime? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Am Renntag selbst: großer Countdown bis zum Start und der nächste Schritt statt Tapering-Check
        if (ui.days == 0L) RaceDayHero(ui, now)
        // Kopf mit Countdown und Tapering-Check
        else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card))
            .background(Brush.linearGradient(listOf(RecGreen.copy(alpha = 0.22f), CardBg))).padding(18.dp)) {
            Caps(t("Rennwoche · ${ui.race.name}", "Race week · ${ui.race.name}"))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (ui.days == 0L) t("Heute!", "Today!") else ui.days.toString(), color = TextPrimary, fontSize = 40.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                if (ui.days > 0) Text(t(if (ui.days == 1L) " Tag" else " Tage", if (ui.days == 1L) " day" else " days") + " · " +
                    "${ui.race.date.dayOfMonth}.${ui.race.date.monthValue}.", color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(bottom = 7.dp))
            }
            ui.taper.loadChangePct?.let { c ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(t("Belastung letzte 7 Tage", "Load last 7 days"), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                    Text((if (c >= 0) "+" else "") + "${c.roundToInt()} %" + if (ui.taper.loadOk == true) " ✓" else "",
                        color = if (ui.taper.loadOk == true) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
                }
            }
            ui.taper.tsbRaceDay?.let { f ->
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(t("Form am Renntag (Prognose)", "Form on race day (forecast)"), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                    Text((if (f >= 0) "+" else "") + "${f.roundToInt()}" + if (ui.taper.formOk == true) " ✓" else "",
                        color = if (ui.taper.formOk == true) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
                }
            }
            if (ui.taper.loadOk == false) Text(t("Tipp: In der Rennwoche die Umfänge deutlich senken, kurze Reize mit Renntempo reichen.",
                "Tip: cut volume clearly in race week, short efforts at race pace are enough."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
        }
        // Carb-Loading
        if (ui.carbLoad.isNotEmpty() && ui.days > 0) DarkCard {
            Caps(t("Carb-Loading", "Carb loading"))
            Spacer(Modifier.height(6.dp))
            ui.carbLoad.forEach { (d, g) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, I18n.locale) + " · 10 g/kg", color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                    Text("$g g", color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
                }
            }
            ui.carbLoad.firstOrNull { it.first == today }?.let { (_, g) ->
                val eaten = ui.carbsToday ?: 0.0
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text(t("Heute bisher", "Today so far"), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                    Text("${eaten.roundToInt()} / $g g", color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                ProgressBar((eaten / g).toFloat(), RecYellow)
            } ?: Text(t("Die zwei Tage vor dem Rennen: viel Reis, Nudeln, Brot, wenig Ballaststoffe und Fett.",
                "The two days before the race: lots of rice, pasta, bread, little fibre and fat."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
        }
        // Packliste
        DarkCard {
            val done = ui.items.count { it.id in ui.checked }
            Caps(t("Packliste · $done von ${ui.items.size}", "Packing list · $done of ${ui.items.size}"))
            Spacer(Modifier.height(4.dp))
            ui.items.forEach { item ->
                val on = item.id in ui.checked
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable { ui.onToggle(item.id) }.padding(vertical = 6.dp)
                    .semantics { contentDescription = item.text + if (on) t(", erledigt", ", done") else "" },
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).clip(RoundedCornerShape(Corner.Bar)).background(if (on) RecGreen else Track), contentAlignment = Alignment.Center) {
                        if (on) Text("✓", color = Color.White, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("${item.group} ${item.text}", color = if (on) TextSecondary else TextPrimary, fontSize = TextSize.Footnote)
                }
            }
            var adding by remember { mutableStateOf(false) }
            var txt by remember { mutableStateOf("") }
            if (adding) Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(txt, { txt = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text(t("Eigener Punkt", "Own item")) })
                Text(t("Hinzufügen", "Add"), color = RecGreen, fontWeight = FontWeight.Bold, fontSize = TextSize.Body,
                    modifier = Modifier.padding(start = 8.dp).clickable { if (txt.isNotBlank()) { ui.onAdd(txt.trim()); txt = ""; adding = false } })
            } else Text(t("+ Eigener Punkt", "+ Own item"), color = RecGreen, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp).clickable { adding = true })
        }
        // Ablauf am Renntag
        DarkCard {
            Caps(t("Renntag · Ablauf", "Race day · schedule"))
            Spacer(Modifier.height(6.dp))
            TimeChoice(t("Startzeit", "Start time"), ui.start ?: LocalTime.of(8, 0), onPick = ui.onStart)
            if (ui.start == null) Text(t("Trag deine Startzeit ein, dann rechnet atmeo den Ablauf rückwärts.", "Enter your start time and atmeo works the schedule backwards."),
                color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
            else {
                Spacer(Modifier.height(8.dp))
                ui.timeline.forEach { (time, what) ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(hm(time), color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
                        Text(what, color = TextPrimary, fontSize = TextSize.Footnote)
                    }
                }
            }
            ui.weather?.let { Text(it, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
}

/** Renntag: Minuten bis zum Start, was als Nächstes dran ist, Wetter und offene Punkte der Packliste. */
@Composable
private fun RaceDayHero(ui: RaceWeekUi, fixedNow: LocalTime?) {
    val now by androidx.compose.runtime.produceState(fixedNow ?: LocalTime.now(), fixedNow) {
        while (fixedNow == null) { value = LocalTime.now(); kotlinx.coroutines.delay(30_000) }
    }
    val start = ui.start
    val toStart = start?.let { java.time.Duration.between(now, it).toMinutes() }
    val next = ui.timeline.firstOrNull { !it.first.isBefore(now.withSecond(0).withNano(0)) }
    val open = ui.items.count { it.id !in ui.checked }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card))
        .background(Brush.linearGradient(listOf(RecYellow.copy(alpha = 0.28f), RecGreen.copy(alpha = 0.14f), CardBg))).padding(18.dp)
        .semantics(mergeDescendants = true) {}) {
        Caps(t("Renntag · ${ui.race.name}", "Race day · ${ui.race.name}"), color = RecYellow)
        Spacer(Modifier.height(6.dp))
        when {
            toStart == null -> Text(t("Heute ist dein Tag!", "Today is your day!"), color = TextPrimary, fontSize = TextSize.Display, fontWeight = FontWeight.Bold)
            toStart > 0 -> Row(verticalAlignment = Alignment.Bottom) {
                Text(if (toStart >= 60) "${toStart / 60}:%02d".format(toStart % 60) else "$toStart", color = TextPrimary, fontSize = 44.sp,
                    fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text((if (toStart >= 60) t(" h bis zum Start", " h to the start") else t(" min bis zum Start", " min to the start")) + " · ${hm(start)}",
                    color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(bottom = 8.dp))
            }
            toStart > -720 -> Text(t("Du bist unterwegs – viel Erfolg!", "You're out there – good luck!"), color = TextPrimary, fontSize = TextSize.Title1, fontWeight = FontWeight.Bold)
            else -> Text(t("Geschafft – erhol dich gut!", "Done – recover well!"), color = TextPrimary, fontSize = TextSize.Title1, fontWeight = FontWeight.Bold)
        }
        if (toStart != null && toStart > 0 && next != null) {
            Spacer(Modifier.height(10.dp))
            Text(t("Als Nächstes", "Next up"), color = TextSecondary, fontSize = TextSize.Caption)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(hm(next.first), color = RecYellow, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp))
                Text(next.second, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            }
        }
        ui.weather?.let { Text(it, color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 8.dp)) }
        if (open > 0 && (toStart == null || toStart > 0)) Text(
            t("Noch $open ${if (open == 1) "Punkt" else "Punkte"} auf der Packliste", "$open ${if (open == 1) "item" else "items"} left on the packing list"),
            color = RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun ProgressBar(f: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track)) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(color))
    }
}

// ---------- Verpflegung im Training ----------

@Composable
fun TrainingFuelCard(e: TrainingFuel.Eval) {
    DarkCard {
        Caps(t("Verpflegung in der Einheit", "Fueling during the session"))
        Spacer(Modifier.height(6.dp))
        if (e.items.isEmpty()) {
            Text(t("Nichts eingetragen", "Nothing logged"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
            Text(t("Für ${f1(e.minutes / 60)} h wären ${e.targetLo}–${e.targetHi} g Kohlenhydrate pro Stunde gut. Trag beim nächsten Mal ein, was du unterwegs isst und trinkst (z. B. „2 Gels während der Ausfahrt“), dann wertet atmeo es hier aus.",
                "For ${f1(e.minutes / 60)} h, ${e.targetLo}–${e.targetHi} g carbs per hour would be good. Next time log what you eat and drink on the way (e.g. “2 gels during the ride”) and atmeo evaluates it here."),
                color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp))
            return@DarkCard
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${e.carbsPerHour.roundToInt()}", color = TextPrimary, fontSize = TextSize.Display, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text(t(" g KH pro Stunde · Ziel ${e.targetLo}–${e.targetHi}", " g carbs per hour · target ${e.targetLo}–${e.targetHi}"), color = TextSecondary, fontSize = TextSize.Footnote,
                modifier = Modifier.padding(bottom = 6.dp))
        }
        Spacer(Modifier.height(6.dp))
        ProgressBar((e.carbsPerHour / e.targetHi).toFloat(), if (e.onTarget) RecGreen else RecYellow)
        Spacer(Modifier.height(8.dp))
        Text(t("Eingetragen: ", "Logged: ") + e.items.joinToString(", "), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 3)
        e.waterPerHour?.let { Text(t("Flüssigkeit: ${f1(it)} l pro Stunde", "Fluids: ${f1(it)} l per hour"), color = TextSecondary, fontSize = TextSize.Caption) }
        Spacer(Modifier.height(8.dp))
        Text(if (e.onTarget) t("Gut versorgt – so trainierst du die Renn-Verpflegung.", "Well fuelled – that's how you train race fueling.")
            else t("Steigere dich pro langer Einheit um etwa 10 g – nächstes Mal etwa ${e.next} g pro Stunde.", "Increase by about 10 g per long session – next time about ${e.next} g per hour."),
            color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background((if (e.onTarget) RecGreen else RecYellow).copy(alpha = 0.14f)).padding(10.dp))
    }
}

// ---------- Plan gegen Umsetzung ----------

@Composable
fun IntervalCard(r: Intervals.Result) {
    DarkCard {
        Caps(r.label)
        Spacer(Modifier.height(24.dp))
        val values = r.reps.map { it.value }
        val all = values + r.lo + r.hi
        // Pace: kleiner ist besser → Achse umdrehen, damit „höher = besser“ bleibt
        val top = if (r.pace) all.min() * 0.97 else all.max() * 1.03
        val bottom = if (r.pace) all.max() * 1.05 else all.min() * 0.8
        fun y(v: Double, h: Float) = ((v - bottom) / (top - bottom)).toFloat().coerceIn(0f, 1f) * h
        Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            r.reps.forEach { rep ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (r.pace) Intervals.pace(rep.value) else "${rep.value.roundToInt()}", color = TextPrimary, fontSize = TextSize.Label)
                    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                        val h = y(rep.value, size.height).coerceAtLeast(6f)
                        // Zielbereich als heller Streifen hinter dem Balken
                        val a = size.height - y(r.lo, size.height); val b = size.height - y(r.hi, size.height)
                        drawRect(RecGreen.copy(alpha = 0.18f), Offset(-4f, minOf(a, b)), Size(size.width + 8f, kotlin.math.abs(a - b).coerceAtLeast(3f)))
                        drawRoundRect((if (rep.inTarget) RecGreen else RecYellow).copy(alpha = 0.9f), Offset(size.width * 0.12f, size.height - h), Size(size.width * 0.76f, h), CornerRadius(10f, 10f))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(t("Im Ziel", "On target"), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            Text(t("${r.hits} von ${r.reps.size}", "${r.hits} of ${r.reps.size}"), color = if (r.hits == r.reps.size) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
        }
        r.fade?.let { f ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(t("Gleichmäßig", "Even"), color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                Text(if (f >= -3) t("✓ ja", "✓ yes") else t("${f.roundToInt()} % am Ende", "${f.roundToInt()} % at the end"),
                    color = if (f >= -3) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
            }
        }
        val tip = when {
            r.hits == r.reps.size && (r.fade ?: 0.0) >= -3 -> t("Saubere Einheit – alle Wiederholungen im Ziel.", "Clean session – every rep on target.")
            (r.fade ?: 0.0) < -3 -> t("Die letzten Wiederholungen sind eingebrochen. Mehr Kohlenhydrate vorher oder etwas längere Pausen helfen.", "The last reps faded. More carbs beforehand or slightly longer rests help.")
            r.reps.count { !it.inTarget && (if (r.pace) it.value < r.lo else it.value > r.hi) } > r.reps.size / 2 -> t("Meist über dem Ziel – das kostet Erholung. Lieber im Bereich bleiben.", "Mostly above target – that costs recovery. Better stay in range.")
            else -> t("Einige Wiederholungen unter dem Ziel. War der Tag schwer, ist das in Ordnung.", "Some reps below target. If it was a tough day, that's fine.")
        }
        Text(tip, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
        Text(t("Abschnitte nach der Zeit im Plan auf den Verlauf gelegt – bei Pausen unterwegs nur grob.", "Sections placed on the trace by planned timing – only rough if you paused on the way."),
            color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
    }
}

// ---------- Kohlenhydrate nach Plan ----------

@Composable
fun CarbPill(level: Nutrition.CarbLevel, gkg: Int, forTomorrow: Boolean, plain: Boolean = false, next: String? = null) {
    val (dot, txt) = when (level) {
        Nutrition.CarbLevel.LOW -> RecGreen to t("wenig KH", "low carb")
        Nutrition.CarbLevel.MID -> RecYellow to t("mittel KH", "mid carb")
        Nutrition.CarbLevel.HIGH -> Color(0xFFFF8A3D) to t("viel KH", "high carb")
    }
    Row((if (plain) Modifier else Modifier.clip(RoundedCornerShape(50)).background(CardBg2).padding(horizontal = 8.dp, vertical = 3.dp))
        .semantics { contentDescription = "$txt $gkg g/kg" + if (forTomorrow) t(", wegen morgen", ", because of tomorrow") else "" },
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (plain) 6.dp else 8.dp).clip(RoundedCornerShape(Corner.Bar)).background(dot))
        Text(" $txt · $gkg g/kg" + if (forTomorrow && next != null) t(" · für $next", " · for $next") else "", color = if (plain) TextSecondary else TextPrimary, fontSize = TextSize.Label)
    }
}

// ---------- Ernährungstrend ----------

@Composable
fun NutritionTrendCard(weeks: List<Nutrition.TrendWeek>, weightKg: Double?) {
    if (weeks.none { it.eaten != null }) return
    DarkCard {
        Caps(t("Ernährung · ${weeks.size} Wochen", "Nutrition · ${weeks.size} weeks"), info = Info.NUTRITION_TREND)
        Spacer(Modifier.height(10.dp))
        val maxB = weeks.mapNotNull { it.balance?.let { b -> kotlin.math.abs(b) } }.maxOrNull()?.coerceAtLeast(200.0) ?: 500.0
        val wts = weeks.mapNotNull { it.weight }
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val mid = size.height * 0.55f
            drawLine(Track, Offset(0f, mid), Offset(size.width, mid), 2f)
            val cw = size.width / weeks.size
            weeks.forEachIndexed { i, w ->
                val b = w.balance ?: return@forEachIndexed
                val h = (b / maxB * size.height * 0.4).toFloat()
                val c = (if (b >= 0) RecGreen else RecYellow).copy(alpha = if (w.thin) 0.35f else 1f)
                drawRoundRect(c, Offset(i * cw + cw * 0.2f, if (h >= 0) mid - h else mid), Size(cw * 0.6f, kotlin.math.abs(h).coerceAtLeast(3f)), CornerRadius(6f, 6f))
            }
            if (wts.size >= 2) {
                val lo = wts.min() - 0.5; val hi = wts.max() + 0.5
                val p = Path(); var first = true
                weeks.forEachIndexed { i, w ->
                    val v = w.weight ?: return@forEachIndexed
                    val x = i * cw + cw / 2; val yy = (size.height * 0.05f + (1 - (v - lo) / (hi - lo)).toFloat() * size.height * 0.3f)
                    if (first) p.moveTo(x, yy) else p.lineTo(x, yy); first = false
                }
                drawPath(p, Color(0xFFB07CFF), style = Stroke(5f))
            }
        }
        Text(t("Balken: Bilanz pro Tag (grün Überschuss, gelb Defizit) · Linie: Gewicht", "Bars: daily balance (green surplus, yellow deficit) · line: weight"),
            color = TextSecondary, fontSize = TextSize.Label)
        Spacer(Modifier.height(8.dp))
        val bal = weeks.mapNotNull { it.balance }.takeIf { it.isNotEmpty() }?.average()
        bal?.let { Line(t("Ø Bilanz pro Tag", "Avg balance per day"), (if (it >= 0) "+" else "") + String.format(I18n.locale, "%,d", it.roundToInt()) + " kcal", TextPrimary) }
        if (wts.size >= 2) {
            val d = wts.last() - wts.first()
            val fits = bal == null || (bal < 0) == (d < 0)
            Line(t("Gewicht ${weeks.size} Wochen", "Weight ${weeks.size} weeks"), (if (d >= 0) "+" else "") + f1(d) + " kg" + if (fits) t(" · passt zur Bilanz", " · matches balance") else "", TextPrimary)
        }
        val kg = weightKg ?: wts.lastOrNull()
        if (kg != null) {
            weeks.filter { !it.thin }.mapNotNull { it.protein }.takeIf { it.isNotEmpty() }?.average()?.let {
                val v = it / kg; Line(t("Ø Eiweiß", "Avg protein"), f1(v) + " g/kg" + if (v >= 1.6) " ✓" else "", if (v >= 1.6) RecGreen else RecYellow)
            }
            weeks.filter { !it.thin }.mapNotNull { it.carbs }.takeIf { it.isNotEmpty() }?.average()?.let {
                val v = it / kg; Line(t("Ø Kohlenhydrate", "Avg carbs"), f1(v) + " g/kg" + if (v < 5) t(" · eher knapp", " · rather low") else " ✓", if (v >= 5) RecGreen else RecYellow)
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
        Text(value, color = color, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
    }
}

// ---------- Vorjahr und Monatsbericht ----------

@Composable
fun YearAgoCard(y: YearAgo, week: Int, partial: Boolean = false) {
    DarkCard {
        if (y.none) {
            Caps(t("Vor einem Jahr", "A year ago"))
            Text(t("Um diese Zeit vor einem Jahr ist kein Training gespeichert.", "No training is stored for this time a year ago."), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 6.dp))
            return@DarkCard
        }
        Caps(t("Vor einem Jahr · ", "A year ago · ") + (y.label ?: (t("KW $week", "week $week") + if (partial) t(" · Mo bis heute", " · Mon to today") else "")))
        Spacer(Modifier.height(6.dp))
        fun pct(a: Double, b: Double) = if (a > 0) ((b / a - 1) * 100).roundToInt() else 0
        @Composable fun row(label: String, a: String, b: String, p: Int?) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text(label, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            Text("$a → ", color = TextSecondary, fontSize = TextSize.Footnote)
            Text(b, color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold)
            p?.let { Text("  " + (if (it >= 0) "+" else "") + "$it %", color = if (it >= 0) RecGreen else RecYellow, fontSize = TextSize.Footnote) }
        }
        row(if (y.label != null) t("Stunden pro Woche", "Hours per week") else t("Stunden", "Hours"), f1(y.hoursThen), f1(y.hoursNow), pct(y.hoursThen, y.hoursNow))
        if (y.kmThen != null && y.kmNow != null) row(t("Kilometer", "Kilometres"), "${y.kmThen.roundToInt()}", "${y.kmNow.roundToInt()}", pct(y.kmThen, y.kmNow))
        if (y.ctlThen != null && y.ctlNow != null) row("Fitness", "${y.ctlThen.roundToInt()}", "${y.ctlNow.roundToInt()}", null)
        if (y.label != null) Text(t("In der Vorjahreswoche selbst war kein Training gespeichert – deshalb der Schnitt der Wochen drumherum, verglichen mit deinen letzten 4 Wochen.",
            "No training was stored in that week last year – so this compares the weeks around it with your last 4 weeks."), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun MonthReportRow(label: String, busy: Boolean, error: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().card().clickable(enabled = !busy, onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Sym.Report, LoadBlue, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Monatsbericht", "Monthly report"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
            Text(if (busy) t("Wird erstellt …", "Creating …") else error ?: t("$label als PDF teilen", "Share $label as PDF"),
                color = if (!busy && error != null) RecYellow else TextSecondary, fontSize = TextSize.Caption)
        }
        Chevron()
    }
}
