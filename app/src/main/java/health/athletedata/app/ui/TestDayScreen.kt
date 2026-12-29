package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import health.athletedata.app.*
import org.json.JSONObject
import kotlin.math.roundToInt

/** Bisherige Werte, soweit bekannt. */
internal class TestOld(val ftp: Int? = null, val pace: Int? = null, val lthr: Int? = null, val css: Int? = null)

private val sports = listOf("ride", "run", "swim")

@Composable
internal fun TestDayScreen(vm: AppViewModel, arg: String, onBack: () -> Unit) {
    val perf by vm.perf.collectAsState(); val saved by vm.rideKit.saved.collectAsState()
    var suggestion by remember { mutableStateOf<RideKit.Suggestion?>(null) }
    LaunchedEffect(Unit) { vm.rideKit.resetSaved(); vm.loadPerf() }
    LaunchedEffect(perf != null) { if (perf != null) suggestion = vm.rideKit.suggest20() }
    val run = perf?.optJSONObject("running")
    fun num(k: String) = run?.optDouble(k)?.takeIf { !it.isNaN() && it > 0 }?.roundToInt()
    val old = TestOld(TriEstimate.ftp(perf)?.roundToInt(), num("storedThresholdPaceSecPerKm"), num("lthr"), TriEstimate.swimCss(perf)?.roundToInt())
    TestDayContent(if (arg in sports) arg else "ride", old, suggestion, saved, onSave = vm.rideKit::save, onSwitch = vm.rideKit::resetSaved, onBack = onBack)
}

@Composable
private fun Field(label: String, value: String, number: Boolean, onChange: (String) -> Unit) =
    OutlinedTextField(value, { onChange(it.take(7)) }, singleLine = true, label = { Text(label) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text))

@Composable
private fun Result(value: String, unit: String, what: String, diff: String?, better: Boolean) = Column(Modifier.padding(top = 12.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RideNumber(value, unit, TextUnit(44f, TextUnitType.Sp), modifier = Modifier.weight(1f))
        diff?.let { Pill(it, if (better) RecGreen else TextSecondary) }
    }
    RideText(what)
}

@Composable
internal fun TestDayContent(start: String, old: TestOld, suggestion: RideKit.Suggestion?, saved: String?, onSave: (String, JSONObject) -> Unit, onSwitch: () -> Unit = {},
                            preset: List<String> = listOf("", ""), onBack: () -> Unit) = ExtraFrame(t("Testtag", "Test day"), onBack) {
    var sport by rememberSaveable { mutableStateOf(start) }
    var a by rememberSaveable(sport) { mutableStateOf(preset[0]) }
    var b by rememberSaveable(sport) { mutableStateOf(preset[1]) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    SegmentedTabs(listOf(t("Rad", "Bike"), t("Laufen", "Run"), t("Schwimmen", "Swim")), sports.indexOf(sport), { sport = sports[it]; onSwitch() }, Modifier.fillMaxWidth())
    DarkCard {
        RideTitle(when (sport) { "run" -> t("30-Minuten-Test", "30-minute test"); "swim" -> t("400 m und 200 m", "400 m and 200 m"); else -> t("20-Minuten-Test", "20-minute test") })
        Spacer(Modifier.height(12.dp))
        val steps = TestDay.steps(sport)
        val spoken = steps.joinToString(", ") { "${it.label} ${it.minutes} min" }
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
            Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                steps.forEach { Box(Modifier.weight(it.minutes.coerceAtLeast(7).toFloat()).fillMaxHeight(it.height).clip(RoundedCornerShape(4.dp)).background(if (it.hard) RecYellow else Track)) }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                steps.forEach {
                    Column(Modifier.weight(it.minutes.coerceAtLeast(7).toFloat()), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(it.label, color = TextPrimary, fontSize = TextSize.Label, maxLines = 1, softWrap = false)
                        if (sport != "swim") Text("${it.minutes} min", color = TextSecondary, fontSize = TextSize.Label, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        RideText(when (sport) {
            "run" -> t("Lauf die 30 Minuten allein, so schnell du sie gleichmäßig durchhältst. Für den Puls zählen die letzten 20 Minuten.", "Run the 30 minutes solo, as fast as you can hold evenly. Heart rate counts over the last 20 minutes.")
            "swim" -> t("Beide Strecken so schnell wie möglich, dazwischen gut erholen.", "Swim both distances as fast as possible and recover well in between.")
            else -> t("Die 20 Minuten gleichmäßig so hart, wie du sie durchhältst.", "Ride the 20 minutes evenly, as hard as you can sustain.")
        })
        RideText(t("Nur gut aufgewärmt und gesund testen.", "Only test when warmed up and healthy."), Modifier.padding(top = 6.dp), color = TextPrimary)
    }

    // Aus den Eingaben: Werkzeug und Werte zum Speichern, dazu die Zeilen für die Rückfrage
    fun pace(s: Int) = Segments.clock(s)
    val ftpNew = if (sport == "ride") a.replace(',', '.').toDoubleOrNull()?.let { TestDay.ftp(it) } else null
    val paceNew = if (sport == "run" && (':' in a || '.' in a)) TestDay.seconds(a)?.let { TestDay.pace(it.toDouble()) } else null
    val hrNew = if (sport == "run") b.toDoubleOrNull()?.let { TestDay.lthr(it) } else null
    val cssNew = if (sport == "swim") TestDay.seconds(a)?.let { x -> TestDay.seconds(b)?.let { y -> TestDay.css(x, y) } } else null
    val tool = if (sport == "ride") "set_ftp" else "set_thresholds"
    val args = JSONObject(); val lines = mutableListOf<String>()
    ftpNew?.let { args.put("ftp_watts", it); lines += "FTP $it W" }
    paceNew?.let { args.put("threshold_pace_sec_per_km", it); lines += t("Schwellenpace ${pace(it)} /km", "Threshold pace ${pace(it)} /km") }
    hrNew?.let { args.put("lthr_bpm_run", it); lines += t("Schwellenpuls Laufen $it bpm", "Run threshold heart rate $it bpm") }
    cssNew?.let { args.put("swim_threshold_pace_sec_per_100m", it); lines += "CSS ${pace(it)} /100 m" }
    DarkCard {
        Caps(t("Ergebnis", "Result"))
        when (sport) {
            "ride" -> {
                Field(t("Schnitt über 20 min (Watt)", "20 min average (watts)"), a, true) { a = it; onSwitch() }
                suggestion?.let { s -> TextButton(onClick = { a = "${s.watts}"; onSwitch() }) { Text(t("Aus „${s.name}“ (${dayMonth(s.date)}): ${s.watts} W übernehmen", "Use ${s.watts} W from “${s.name}” (${dayMonth(s.date)})"), color = Accent) } }
                ftpNew?.let { f ->
                    Result("$f", "W", t("neue Schwelle (FTP) = 95 %", "new threshold (FTP) = 95 %") + (old.ftp?.let { t(" · bisher $it W", " · previously $it W") } ?: ""), old.ftp?.let { "${if (f >= it) "+" else ""}${f - it} W" }, old.ftp != null && f > old.ftp)
                }
            }
            "run" -> {
                Field(t("Schnittpace der 30 min (min:sek je km)", "Average pace of the 30 min (min:sec per km)"), a, false) { a = it; onSwitch() }
                Field(t("Schnittpuls der letzten 20 min", "Average heart rate, last 20 min"), b, true) { b = it; onSwitch() }
                paceNew?.let { p ->
                    Result(pace(p), "/km", t("neue Schwellenpace", "new threshold pace") + (old.pace?.let { t(" · bisher ${pace(it)}", " · previously ${pace(it)}") } ?: ""), old.pace?.let { Segments.diff(p - it) }, old.pace != null && p < old.pace)
                }
                hrNew?.let { h ->
                    Result("$h", "bpm", t("neuer Schwellenpuls", "new threshold heart rate") + (old.lthr?.let { t(" · bisher $it", " · previously $it") } ?: ""), old.lthr?.let { "${if (h >= it) "+" else ""}${h - it}" }, false)
                }
            }
            else -> {
                Field(t("Zeit 400 m (min:sek)", "400 m time (min:sec)"), a, false) { a = it; onSwitch() }
                Field(t("Zeit 200 m (min:sek)", "200 m time (min:sec)"), b, false) { b = it; onSwitch() }
                cssNew?.let { c ->
                    Result(pace(c), "/100 m", t("neue Schwimm-Schwelle (CSS)", "new swim threshold (CSS)") + (old.css?.let { t(" · bisher ${pace(it)}", " · previously ${pace(it)}") } ?: ""), old.css?.let { Segments.diff(c - it) }, old.css != null && c < old.css)
                }
            }
        }
        if (lines.isEmpty()) RideText(if (a.isBlank() && b.isBlank()) t("Trag nach dem Test deine Werte ein.", "Enter your results after the test.") else t("Daraus lässt sich noch kein plausibler Wert berechnen.", "No plausible value from these entries yet."), Modifier.padding(top = 8.dp))
    }
    ftpNew?.let { f ->
        DarkCard {
            Caps(t("Neue Zonen", "New zones"))
            Spacer(Modifier.height(6.dp))
            TestDay.zones(f).forEachIndexed { i, (n, r) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(5.dp).height(22.dp).clip(RoundedCornerShape(3.dp)).background(ZoneColors[i + 1])); Spacer(Modifier.width(12.dp))
                    Text(n, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    Text(r, color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    AppButton(onClick = { confirm = true }, enabled = lines.isNotEmpty() && saved != "", modifier = Modifier.fillMaxWidth()) {
        Text(if (sport == "ride") t("Zonen übernehmen", "Apply zones") else t("Werte übernehmen", "Apply values"))
    }
    if (saved == "") RideHint(t("Gespeichert bei athletedata.", "Saved to athletedata."), RecGreen)
    else if (saved != null) RideHint(t("Nicht gespeichert: $saved", "Not saved: $saved"), RecRed, Sym.Warning)
    RideText(t("Erst wenn du bestätigst, wird bei athletedata etwas geändert.", "Nothing changes at athletedata until you confirm."))
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, containerColor = CardBg, title = { Text(t("Werte speichern?", "Save values?"), color = TextPrimary) },
        text = { Text(lines.joinToString("\n") + t("\n\nWird bei athletedata geändert.", "\n\nThis changes your athletedata profile."), color = TextSecondary) },
        confirmButton = { TextButton(onClick = { confirm = false; onSave(tool, args) }) { Text(t("Ja, speichern", "Yes, save")) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("Abbrechen", "Cancel")) } })
}
