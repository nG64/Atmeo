package health.athletedata.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.*

private fun clock(start: java.time.LocalTime, sec: Double) = start.plusSeconds(sec.toLong()).let { "%02d:%02d".format(it.hour, it.minute) }

/** Die Karte für Familie und Freunde, hochkant. */
internal fun fanDrawing(race: String, date: java.time.LocalDate, start: java.time.LocalTime, points: List<FanCard.Point>, setup: FanCard.Setup, firstName: String?): Drawing {
    val day = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, I18n.locale)
    val who = firstName?.takeIf { setup.showName && it.isNotBlank() }
    val title = who?.let { t("$it ist am $day dabei", "$it is racing on $day") } ?: t("Am $day ist Renntag", "Race day is $day")
    val info = listOfNotNull("${date.dayOfMonth}.${date.monthValue}.${date.year}", t("Start ${clock(start, 0.0)} Uhr", "start ${clock(start, 0.0)}"),
        setup.number.takeIf { it.isNotBlank() }?.let { t("Startnummer $it", "bib $it") }).joinToString(" · ")
    val foot = t("Geschätzte Zeiten aus dem Rennplan · atmeo", "Estimated times from the race plan · atmeo")
    val w = 360f; val step = 44f
    val h = maxOf(450f, 118f + points.size * step + 40f)
    val words = "$race. $title. $info. " + points.joinToString("; ") { "${clock(start, it.sec)} ± ${it.plusMinus} min ${it.title} ${setup.places[it.key].orEmpty()}" } + ". $foot"
    return Drawing(w, h, words) { c ->
        val text = 0xFFF2F4F7.toInt(); val grey = 0xFFA6ADBA.toInt(); val accent = 0xFF1ED67A.toInt()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.color = 0xFF14171C.toInt(); c.drawRect(0f, 0f, w, h, fill)
        fill.color = accent; c.drawRect(0f, 0f, w, 5f, fill)
        c.line(race.uppercase(I18n.locale), 24f, 36f, w - 48, paint(12f, grey, true))
        val tp = paint(23f, text, true); while (tp.measureText(title) > w - 48 && tp.textSize > 15f) tp.textSize -= 1f
        c.line(title, 24f, 68f, w - 48, tp)
        c.line(info, 24f, 90f, w - 48, paint(12f, grey))
        var y = 128f
        points.forEachIndexed { i, p ->
            val last = i == points.lastIndex
            fill.color = 0xFF2A2F38.toInt(); if (!last) c.drawRect(29f, y - 4, 31f, y - 4 + step, fill)
            fill.color = if (last) accent else grey; c.drawCircle(30f, y - 4, if (last) 6f else 4f, fill)
            c.drawText(clock(start, p.sec), 46f, y + 1, paint(17f, if (last) accent else text, true))
            c.drawText("± ${p.plusMinus} min", 46f, y + 16, paint(11f, grey))
            c.line(p.title, 120f, y, w - 140, paint(14f, text, true))
            setup.places[p.key]?.takeIf { it.isNotBlank() }?.let { c.line(it, 120f, y + 16, w - 140, paint(12f, grey)) }
            y += step
        }
        c.line(foot, 24f, h - 18, w - 48, paint(11f, grey))
    }
}

/** [points] leer = keine Schätzung; [start] null = Startzeit fehlt noch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun FanContent(race: String, date: java.time.LocalDate, start: java.time.LocalTime?, points: List<FanCard.Point>, setup: FanCard.Setup, firstName: String?,
    onStart: (java.time.LocalTime) -> Unit = {}, onSetup: (FanCard.Setup) -> Unit = {}) {
    if (points.isEmpty()) { DarkCard { RaceNote(t("Für die Fan-Karte fehlen noch die geschätzten Zeiten.", "The fan card needs estimated times first.")) }; return }
    val ctx = LocalContext.current
    var pick by remember { mutableStateOf(false) }
    var edit by rememberSaveable { mutableStateOf(false) }
    if (pick) {
        val state = rememberTimePickerState(start?.hour ?: 9, start?.minute ?: 0, true)
        AlertDialog(onDismissRequest = { pick = false }, containerColor = CardBg,
            confirmButton = { TextButton({ pick = false; onStart(java.time.LocalTime.of(state.hour, state.minute)) }) { Text(t("Übernehmen", "Apply")) } },
            dismissButton = { TextButton({ pick = false }) { Text(t("Abbrechen", "Cancel")) } },
            text = { TimeInput(state) })
    }
    if (start == null) {
        DarkCard { RaceNote(t("Wann ist dein Start? Dann rechnet die Karte die Uhrzeiten aus.", "When do you start? The card then works out the times.")) }
        AppButton({ pick = true }, Modifier.fillMaxWidth()) { Text(t("Startzeit wählen", "Choose start time")) }
        return
    }
    val drawing = remember(race, date, start, points, setup, firstName, I18n.lang) { fanDrawing(race, date, start, points, setup, firstName) }
    var failed by remember { mutableStateOf(false) }
    DrawingImage(drawing, 380.dp, Modifier.clip(RoundedCornerShape(Corner.Card)))
    AppButton({ failed = runCatching { Share.share(ctx, drawing.bitmap(3f), t("Geschätzte Zeiten – im Rennen kann es abweichen.", "Estimated times – race day may differ.")) }.isFailure },
        Modifier.fillMaxWidth()) { Text(t("An Familie und Freunde schicken", "Send to family and friends")) }
    if (failed) RaceNote(t("Teilen hat nicht geklappt.", "Sharing failed."))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton({ edit = !edit }, Modifier.weight(1f)) { Text(if (edit) t("Fertig", "Done") else t("Orte eintragen", "Add places")) }
        AppOutlinedButton({ pick = true }, Modifier.weight(1f)) { Text(t("Startzeit ändern", "Change start")) }
    }
    if (edit) DarkCard {
        if (!firstName.isNullOrBlank()) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Vornamen zeigen", "Show first name"), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
            Switch(setup.showName, { onSetup(setup.copy(showName = it)) }, Modifier.semantics { contentDescription = t("Vornamen zeigen", "Show first name") })
        }
        @Composable fun field(value: String, label: String, onChange: (String) -> Unit) =
            OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) })
        field(setup.number, t("Startnummer (freiwillig)", "Bib number (optional)")) { onSetup(setup.copy(number = it.take(8))) }
        points.forEach { p -> field(setup.places[p.key].orEmpty(), t("Ort: ${p.title}", "Place: ${p.title}")) { onSetup(setup.copy(places = setup.places + (p.key to it.take(40)))) } }
    }
}
