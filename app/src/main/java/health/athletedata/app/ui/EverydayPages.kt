package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.t
import org.json.JSONObject

private const val MUSCLES = "muscles"
private const val SHOPPING = "shopping"
private const val SPEAK = "speak"
private const val STARRED = "starred"
private const val INBOX = "inbox"

/** Muskelkarte, Einkaufsliste, Einsprechen, gemerkte Einheiten, Mitteilungen. */
internal val everydayPages: Map<String, ExtraPage> = mapOf(
    MUSCLES to { vm, _, back -> MusclesScreen(vm, back) },
    SHOPPING to { vm, _, back -> ShoppingScreen(vm, back) },
    SPEAK to { vm, _, back -> SpeakScreen(vm, back) },
    STARRED to { vm, _, back -> StarredScreen(vm, back) },
    INBOX to { vm, _, back -> InboxScreen(vm, back) },
)

internal fun everydayHits(): List<ExtraHit> = listOf(
    ExtraHit(t("Muskelkarte", "Muscle map"), "muskeln kraft sätze muscles strength", Icons.Filled.Accessibility, sport("strength").color, MUSCLES),
    ExtraHit(t("Einkaufsliste", "Shopping list"), "einkaufen gels riegel elektrolyte shopping groceries", Icons.Filled.ShoppingCart, Area.NUTRITION.color, SHOPPING),
    ExtraHit(t("Einfach einsprechen", "Just say it"), "sprache mikrofon diktieren essen eintragen voice speak", Icons.Filled.Mic, Accent, SPEAK),
    ExtraHit(t("Gemerkte Einheiten", "Saved sessions"), "stern favoriten schlagworte notiz star tags", Icons.Filled.Star, RecYellow, STARRED),
    ExtraHit(t("Mitteilungen", "Notifications"), "benachrichtigungen glocke inbox nachrichten", Sym.Bell, LoadBlue, INBOX),
)

// ---------- Einbauplätze ----------
/** Oben auf „Heute“, neben der Begrüßung. */
@Composable internal fun EverydayTodaySlot(vm: AppViewModel) {
    val list by vm.everydayKit.inbox.collectAsState()
    InboxBell(list.count { !it.read }) { vm.openExtra(INBOX) }
}
/** Auf „Ernährung → Heute“, ganz oben. */
@Composable internal fun EverydayFoodSlot(vm: AppViewModel) {
    EntryRow(Icons.Filled.Mic, Accent, t("Einfach einsprechen", "Just say it"), t("Essen, Trinken und Befinden in einem Satz", "Food, drink and how you feel in one sentence")) { vm.openExtra(SPEAK) }
}
/** Auf „Ernährung → Woche“, ganz oben. */
@Composable internal fun EverydayFoodWeekSlot(vm: AppViewModel) {
    EntryRow(Icons.Filled.ShoppingCart, Area.NUTRITION.color, t("Einkaufsliste", "Shopping list"), t("Für deine langen Einheiten der nächsten 7 Tage", "For your long sessions in the next 7 days")) { vm.openExtra(SHOPPING) }
}
/** In einer erledigten Einheit, direkt unter dem Kopf; [json] = Antwort von get_activity_detail. */
@Composable internal fun EverydayActivitySlot(vm: AppViewModel, json: JSONObject) {
    val base = remember(json) { markOf(json) } ?: return
    val marks by vm.everydayKit.marks.collectAsState()
    MarkRow(marks[base.key] ?: base, marks.values) { vm.everydayKit.mark(it) }
}
/** Oben auf „Fortschritt → Kraft“. */
@Composable internal fun EverydayStrengthSlot(vm: AppViewModel) {
    EntryRow(Icons.Filled.Accessibility, sport("strength").color, t("Muskelkarte", "Muscle map"), t("Welche Muskeln du trainiert hast", "Which muscles you've trained")) { vm.openExtra(MUSCLES) }
}
/** Über der Liste „Alle Einheiten“. */
@Composable internal fun EverydayListSlot(vm: AppViewModel) {
    val marks by vm.everydayKit.marks.collectAsState()
    if (marks.isEmpty()) return
    EntryRow(Icons.Filled.Star, RecYellow, t("Gemerkte Einheiten", "Saved sessions"), if (marks.size == 1) t("1 Einheit", "1 session") else t("${marks.size} Einheiten", "${marks.size} sessions")) { vm.openExtra(STARRED) }
}

// ---------- Gemeinsame Bausteine dieses Pakets ----------

/** Erklärender Text, grau. */
@Composable internal fun EvText(text: String, modifier: Modifier = Modifier) =
    Text(text, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = modifier)

/** Auswahl-Chip, 44 dp hoch. */
@Composable internal fun EvChip(text: String, on: Boolean, modifier: Modifier = Modifier, label: String? = null, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(Corner.Tile)).background(if (on) TextPrimary else CardBg2)
        .clickable(role = Role.Button, onClick = onClick).semantics { selected = on; if (label != null) contentDescription = label }
        .padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }

/** Runder Symbol-Knopf mit 48 dp Fläche. */
@Composable internal fun EvIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
    }

@Composable internal fun EvField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier.fillMaxWidth(), single: Boolean = true, number: Boolean = false) =
    OutlinedTextField(value, onValue, modifier, singleLine = single, label = { Text(label, fontSize = TextSize.Caption) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (number) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text))
