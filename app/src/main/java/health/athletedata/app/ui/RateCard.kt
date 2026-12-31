package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import health.athletedata.app.Load
import health.athletedata.app.t

/** Was die Karte „Wie war's?“ braucht; [done] = heute schon bewertet oder auf später verschoben. */
class RateUi(val done: Set<String>, val state: Load<String>, val onSave: (id: String, source: String?, rpe: Int, feel: Int?) -> Unit, val onLater: (String) -> Unit)

private val efforts get() = listOf(2 to t("leicht", "light"), 4 to t("locker", "easy"), 6 to t("fordernd", "solid"), 8 to t("hart", "hard"), 10 to t("maximal", "all out"))
/** Dieselbe Skala (1–5) wie auf der Seite der Einheit. */
private val feels get() = listOf(4 to t("gut", "good"), 3 to t("okay", "okay"), 2 to t("müde", "tired"))

/** Fragt nach dem Training einmal nach: Anstrengung antippen, wenn man mag das Gefühl dazu, sichern. */
@Composable
fun RateCard(s: Session, ui: RateUi) = DarkCard {
    val id = s.id ?: return@DarkCard; val haptic = LocalHapticFeedback.current; val busy = ui.state is Load.Loading
    var rpe by rememberSaveable(id) { mutableStateOf<Int?>(null) }; var feel by rememberSaveable(id) { mutableStateOf<Int?>(null) }
    val st = sport(s.sport)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(st.icon, st.color); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t("Wie war's?", "How was it?"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(s.name.ifBlank { st.name }, s.minutes?.let { prettyDuration(it) }).joinToString(" · "), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = { ui.onLater(id) }) { Text(t("Später", "Later"), color = TextSecondary, fontSize = TextSize.Footnote) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        efforts.forEach { (v, word) ->
            val on = rpe == v
            Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(if (on) TextPrimary else CardBg2)
                .selectable(on, enabled = !busy, role = Role.RadioButton) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); rpe = v }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$v", color = if (on) OnText else TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(word, color = if (on) OnText else TextSecondary, fontSize = TextSize.Label, maxLines = 1, softWrap = false)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t("Gefühl:", "Feeling:"), color = TextSecondary, fontSize = TextSize.Footnote)
        feels.forEach { (v, word) -> val on = feel == v
            Text(word, color = if (on) TextPrimary else TextSecondary, fontSize = TextSize.Footnote, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (on) CardBg2 else androidx.compose.ui.graphics.Color.Transparent)
                    .selectable(on, enabled = !busy, role = Role.RadioButton) { feel = if (on) null else v }.padding(horizontal = 9.dp, vertical = 10.dp)) }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { rpe?.let { ui.onSave(id, s.source, it, feel) } }, enabled = rpe != null && !busy) {
            Text(if (busy) t("Sichert …", "Saving …") else t("Sichern", "Save"), color = if (rpe != null && !busy) RecGreen else TextSecondary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold) }
    }
    (ui.state as? Load.Error)?.let { Text(it.message, color = RecRed, fontSize = TextSize.Caption) }
}
