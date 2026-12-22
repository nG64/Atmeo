package health.athletedata.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.SessionSwap
import health.athletedata.app.t
import org.json.JSONObject

/** Tausch-Status und Aktion; [reason] erklärt, warum atmeo den Tausch von selbst vorschlägt. */
class SwapUi(val status: String? = null, val reason: String? = null, val onSwap: (JSONObject, JSONObject) -> Unit = { _, _ -> })

@Composable
fun SwapCard(old: JSONObject, ui: SwapUi, onCancel: (() -> Unit)? = null) {
    val alts = remember(old.toString()) { SessionSwap.alternatives(old) }
    var sel by remember { mutableIntStateOf(0) }
    DarkCard {
        Caps(t("Einheit tauschen", "Swap session"), info = Info.SWAP)
        Spacer(Modifier.height(6.dp))
        Text(t("Geplant: ", "Planned: ") + old.optString("title"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
        ui.reason?.let { Text(it, color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            alts.forEachIndexed { i, a ->
                val on = i == sel
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile))
                    .border(1.dp, if (on) RecGreen else Track, RoundedCornerShape(Corner.Tile))
                    .clickable { sel = i }.padding(10.dp)) {
                    Text(a.title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
                    Text("${a.detail} · ≈ ${a.kcal} kcal", color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        when (ui.status) {
            "ok" -> Text(t("✓ Getauscht – die neue Einheit ist nach dem nächsten Sync auf der Uhr", "✓ Swapped – the new session is on your watch after the next sync"), color = RecGreen, fontSize = TextSize.Footnote)
            "sending" -> IconLine(Sym.Watch, t("Wird gesendet …", "Sending …"), TextSecondary)
            else -> {
                Row {
                    AppButton(onClick = { alts.getOrNull(sel)?.let { ui.onSwap(old, it.session) } }) { Text(t("Auf die Uhr senden", "Send to watch")) }
                    onCancel?.let { Spacer(Modifier.width(8.dp)); AppOutlinedButton(onClick = it) { Text(t("Abbrechen", "Cancel")) } }
                }
                ui.status?.let { Text(it, color = RecRed, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        Text(t("Dein Plan bei athletedata bleibt unverändert, nur die Uhr bekommt die neue Einheit.", "Your athletedata plan stays as it is, only your watch gets the new session."),
            color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
    }
}
