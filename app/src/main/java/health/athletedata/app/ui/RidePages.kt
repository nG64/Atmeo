package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.t
import org.json.JSONObject

/** Anstiege, eigene Abschnitte, Reifendruck, Wind auf der Runde, Testtag. */
internal val ridePages: Map<String, ExtraPage> = mapOf(
    "segments" to { vm, _, back -> SegmentsScreen(vm, back) },
    "segment" to { vm, arg, back -> SegmentScreen(vm, arg, back) },
    "newsegment" to { vm, arg, back -> NewSegmentScreen(vm, arg, back) },
    "tyres" to { vm, _, back -> TyreScreen(vm, back) },
    "wind" to { vm, arg, back -> WindScreen(vm, arg, back) },
    "rouvy" to { vm, arg, back -> RouvyScreen(vm, arg, back) },
    "testday" to { vm, arg, back -> TestDayScreen(vm, arg, back) },
)

internal fun rideHits(): List<ExtraHit> = listOf(
    ExtraHit(t("Eigene Abschnitte", "My segments"), "segment abschnitt bestzeit strecke zeit anstieg", Icons.Filled.Flag, Teal, "segments"),
    ExtraHit(t("Reifendruck", "Tyre pressure"), "reifen druck bar tubeless schlauch tyre pressure", Icons.Filled.Speed, Teal, "tyres"),
    ExtraHit(t("Wind auf deiner Runde", "Wind on your loop"), "wind gegenwind rückenwind runde wetter startzeit", Sym.Wind, LoadBlue, "wind"),
    ExtraHit(t("Für Rouvy", "For ROUVY"), "rouvy zwift workout datei zwo rolle indoor intervals.icu senden export", Icons.Filled.DirectionsBike, Teal, "rouvy"),
    ExtraHit(t("Testtag", "Test day"), "test ftp schwelle css zonen leistungstest threshold", Sym.Lab, RecYellow, "testday"),
)

// ---------- Einbauplätze ----------
/** In einer erledigten Einheit; [json] = Antwort von get_activity_detail. */
@Composable internal fun RideActivitySlot(vm: AppViewModel, json: JSONObject) = RideActivityCards(vm, json)

/** In einer geplanten Einheit [s]. */
@Composable internal fun RideSessionSlot(vm: AppViewModel, s: JSONObject) {
    if (health.athletedata.app.Rouvy.offers(s, java.time.LocalDate.now(), vm.ftp())) EntryRow(Icons.Filled.DirectionsBike, Teal, t("Für Rouvy", "For ROUVY"), t("Als Workout-Datei oder automatisch", "As a workout file or automatically")) {
        vm.openExtra("rouvy:" + health.athletedata.app.Rouvy.key(s))
    }
    val title = s.optString("title")
    if (!s.optString("sport").equals("Ride", true) || s.optString("status") != "planned" || s.optString("date").take(10) != java.time.LocalDate.now().toString()) return
    if (Regex("(?i)rolle|indoor|zwift|rouvy|trainer").containsMatchIn(title)) return
    EntryRow(Sym.Wind, LoadBlue, t("Wind auf deiner Runde", "Wind on your loop"), t("Richtung und Startzeit für draußen", "Direction and start time for outdoors")) { vm.openExtra("wind") }
}

/** Oben auf „Fortschritt → Material“. */
@Composable internal fun RideGearSlot(vm: AppViewModel) {
    EntryRow(Icons.Filled.Speed, Teal, t("Reifendruck", "Tyre pressure"), t("Startwert für vorne und hinten", "Starting point for front and rear")) { vm.openExtra("tyres") }
}

/** Oben auf „Fortschritt → Strecken“. */
@Composable internal fun RideRoutesSlot(vm: AppViewModel) {
    EntryRow(Icons.Filled.Flag, Teal, t("Eigene Abschnitte", "My segments"), t("Deine Zeiten auf markierten Stücken", "Your times on marked stretches")) { vm.openExtra("segments") }
    EntryRow(Sym.Wind, LoadBlue, t("Wind auf deiner Runde", "Wind on your loop"), t("Welche Richtung heute besser ist", "Which direction is better today")) { vm.openExtra("wind") }
}

/** Oben auf „Fortschritt → Bestwerte“. */
@Composable internal fun RideBestsSlot(vm: AppViewModel) {
    EntryRow(Sym.Lab, RecYellow, t("Testtag", "Test day"), t("Schwellen messen und Zonen anpassen", "Measure thresholds and update zones")) { vm.openExtra("testday") }
}

// ---------- Kleine Bausteine dieses Pakets ----------

@Composable internal fun RideTitle(text: String) = Text(text, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
@Composable internal fun RideText(text: String, modifier: Modifier = Modifier, color: Color = TextSecondary) = Text(text, color = color, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = modifier)
@Composable internal fun RideNumber(value: String, unit: String = "", size: TextUnit = 34.sp, color: Color = TextPrimary, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.Bottom) {
    Text(value, color = color, fontSize = size, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
    if (unit.isNotEmpty()) Text(unit, color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(start = 5.dp, bottom = 4.dp))
}
@Composable internal fun RideChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(Corner.Tile)).background(if (on) TextPrimary else CardBg2)
        .selectable(selected = on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
    }
@Composable internal fun RideHint(text: String, color: Color = Accent, icon: androidx.compose.ui.graphics.vector.ImageVector = Sym.Idea) =
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(12.dp)) { IconLine(icon, text, TextPrimary, iconColor = color, lineHeight = 19.sp) }
