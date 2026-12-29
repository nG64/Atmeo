package health.athletedata.app.ui

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Hydration
import health.athletedata.app.I18n
import health.athletedata.app.Notes
import health.athletedata.app.Nutrition
import health.athletedata.app.Spoken
import health.athletedata.app.t
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun SpeakScreen(vm: AppViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadNutrition() }
    val favorites by vm.favorites.collectAsState(); val recent by vm.recentFood.collectAsState(); val often by vm.frequentFood.collectAsState()
    val known = remember(favorites, recent, often) { (favorites + recent.map { it.second } + often.map { it.food }).distinctBy { it.name.lowercase() } }
    var text by rememberSaveable { mutableStateOf("") }
    var noSpeech by rememberSaveable { mutableStateOf(false) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { text = it }
    }
    ExtraFrame(t("Einfach einsprechen", "Just say it"), onBack) {
        SpeakContent(text, { text = it }, known, noSpeech,
            onMic = {
                val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (I18n.en) "en-US" else "de-DE")
                noSpeech = runCatching { speech.launch(ask) }.isFailure
            },
            onFood = { f, meal, done -> vm.logFood(f, meal, false, done) },
            onDrink = { d -> vm.addDrink(Hydration.Size("spoken", "💧", d.name, d.name, d.ml)) },
            onNote = vm::addNote)
    }
}

/** Zustand einer Vorschau: was schon eingetragen oder weggenommen ist. */
@Composable
fun SpeakContent(
    text: String, onText: (String) -> Unit, known: List<Nutrition.Favorite>, noSpeech: Boolean = false, onMic: () -> Unit = {},
    onFood: (Nutrition.Favorite, String, (Boolean) -> Unit) -> Unit = { _, _, done -> done(true) },
    onDrink: (Spoken.Drink) -> Unit = {}, onNote: (Notes.Note, Boolean) -> Unit = { _, _ -> },
    now: LocalTime = LocalTime.now(), today: LocalDate = LocalDate.now(),
) {
    val result = remember(text, known) { Spoken.parse(text, known, today, now) }
    var gone by remember(text) { mutableStateOf(setOf<String>()) }
    var values by remember(text) { mutableStateOf(mapOf<String, String>()) }
    var send by rememberSaveable { mutableStateOf(true) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    DarkCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val accent = Accent
            Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) { drawCircle(accent, 56.dp.toPx(), alpha = 0.16f); drawCircle(accent, 69.dp.toPx(), alpha = 0.07f) }
                Box(Modifier.size(88.dp).clip(CircleShape).background(accent).clickable(role = Role.Button, onClick = onMic), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Mic, t("Sprechen", "Speak"), tint = OnText, modifier = Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            EvText(if (noSpeech) t("Auf diesem Handy gibt es keine Spracherkennung. Schreib es einfach unten hin.", "This phone has no speech recognition. Just type it below.")
                else t("Tippen und sprechen, oder unten schreiben.", "Tap and speak, or type below."))
            Spacer(Modifier.height(10.dp))
            EvField(text, { status = null; onText(it) }, t("z. B. „Zwei Brötchen und ein Glas Wasser“", "e.g. “Two rolls and a glass of water”"), single = false)
        }
    }

    val foods = result.foods.indices.filter { "f$it" !in gone }
    val drinks = result.drinks.indices.filter { "d$it" !in gone }
    val notes = result.notes.indices.filter { "n$it" !in gone }
    fun number(k: String) = values[k]?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it >= 0 && it < 20000 }
    fun favorite(i: Int): Nutrition.Favorite? = result.foods[i].total ?: number("$i:k")?.let { kcal ->
        val f = result.foods[i]
        Nutrition.Favorite(if (f.count == 1.0) f.name else "${Spoken.amount(f.count)} × ${f.name}", kcal, number("$i:p") ?: 0.0, number("$i:c") ?: 0.0, number("$i:f") ?: 0.0)
    }
    val count = foods.size + drinks.size + notes.size

    status?.let { DarkCard { Text(it, color = TextPrimary, fontSize = TextSize.Body) } }
    if (text.isNotBlank() && result.empty) DarkCard { EvText(t("Darin habe ich nichts zum Eintragen erkannt.", "I didn't find anything to log in that.")) }
    if (count == 0) {
        EvText(t("Die Spracherkennung läuft über dein Handy. Eingetragen wird erst, wenn du tippst.", "Speech recognition runs through your phone. Nothing is saved until you tap."), Modifier.fillMaxWidth())
        return
    }
    DarkCard {
        Caps(t("Das trage ich ein", "What I'll log")); Spacer(Modifier.height(4.dp))
        foods.forEach { i ->
            val f = result.foods[i]; val total = f.total
            Line(Icons.Filled.Restaurant, Area.NUTRITION.color, Spoken.mealName(result.meal),
                if (total != null) "${Spoken.amount(f.count)} × ${f.name}" else "${Spoken.amount(f.count)} × ${f.name} – " + t("kenne ich noch nicht", "I don't know this yet"),
                total?.let { "${it.kcal.fmt()} kcal" }, total?.let { t("${it.carbs.fmt()} g KH", "${it.carbs.fmt()} g carbs") }) { gone = gone + "f$i" }
            if (total == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("k" to "kcal", "c" to t("KH g", "Carbs g"), "p" to t("Eiweiß g", "Protein g"), "f" to t("Fett g", "Fat g")).forEach { (k, label) ->
                        EvField(values["$i:$k"].orEmpty(), { v -> values = values + ("$i:$k" to v.take(6)) }, label, Modifier.weight(1f), number = true)
                    }
                }
            }
        }
        drinks.forEach { i ->
            val d = result.drinks[i]
            Line(Icons.Filled.LocalDrink, LoadBlue, t("Trinken", "Drink"), d.name, "${d.ml} ml", null) { gone = gone + "d$i" }
        }
        notes.forEach { i ->
            val n = result.notes[i]
            Line(Icons.Filled.Healing, RecRed, t("Befinden", "How you feel"), "${n.label}, ${Notes.sevWord(n.severity)}", null, null) { gone = gone + "n$i" }
        }
        if (notes.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(t("An den Coach senden", "Send to the coach"), color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
            Switch(send, { send = it }, colors = SwitchDefaults.colors(checkedTrackColor = RecGreen))
        }
    }
    val missing = foods.any { favorite(it) == null }
    if (missing) EvText(t("Trag bei unbekannten Speisen mindestens die kcal ein oder lass die Zeile weg.", "For unknown foods, enter at least the kcal or leave the line out."))
    AppButton(enabled = !missing && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
        drinks.forEach { onDrink(result.drinks[it]) }
        notes.forEach { onNote(result.notes[it], send) }
        gone = gone + drinks.map { "d$it" } + notes.map { "n$it" }
        val rows = foods.mapNotNull { i -> favorite(i)?.let { i to it } }
        if (rows.isEmpty()) { status = t("Eingetragen.", "Logged."); onText("") }
        else {
            busy = true; var open = rows.size; val failed = mutableListOf<String>()
            rows.forEach { (i, f) ->
                onFood(f, result.meal) { ok ->
                    if (ok) gone = gone + "f$i" else failed += f.name
                    if (--open == 0) {
                        busy = false
                        if (failed.isEmpty()) { status = t("Eingetragen.", "Logged."); onText("") }
                        else status = t("Nicht eingetragen: ${failed.joinToString(", ")}. Versuch es nochmal.", "Not logged: ${failed.joinToString(", ")}. Please try again.")
                    }
                }
            }
        }
    }) { Text(if (busy) t("Wird eingetragen …", "Logging …") else t("Eintragen", "Log")) }
}

@Composable
private fun Line(icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, title: String, sub: String, value: String?, small: String?, onRemove: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, color); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body)
            Text(sub, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
        }
        if (value != null) Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 10.dp)) {
            Text(value, color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont)
            if (small != null) Text(small, color = TextSecondary, fontSize = TextSize.Caption)
        }
        Icon(Icons.Filled.Close, t("$sub weglassen", "Leave out $sub"), tint = TextSecondary, modifier = Modifier.padding(start = 2.dp).size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove).padding(12.dp))
    }
