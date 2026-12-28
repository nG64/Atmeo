package health.athletedata.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import health.athletedata.app.Detail
import health.athletedata.app.appPrefs
import health.athletedata.app.t

/** Einstellungen → Anzeige: Fachwerte ein- oder ausblenden. */
@Composable
fun DetailCard() {
    val prefs = appPrefs(LocalContext.current)
    SegmentedTabs(listOf(t("Einfach", "Simple"), t("Ausführlich", "Detailed")), if (Detail.simple) 0 else 1, { Detail.save(prefs, it == 0) })
    DarkCard {
        Text(if (Detail.simple) t("Das Wichtigste in klaren Worten.", "The essentials in plain words.") else t("Alle Werte, auch die für Trainer.", "Every value, including the ones for coaches."),
            color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        listOf(
            t("Trainingszustand", "Training status") to t("Skala und Satz bleiben. Die Zahlen für Fitness, Ermüdung und Form gibt es nur unter „Ausführlich“.", "The scale and sentence stay. The numbers for fitness, fatigue and form are only in “Detailed”."),
            t("Radfahrten", "Rides") to t("Leistung und Puls bleiben. NP, Intensität (IF), Spitzenleistung und Leistungskurve gibt es nur unter „Ausführlich“.", "Power and heart rate stay. NP, intensity (IF), peak power and the power curve are only in “Detailed”."),
            t("Fortschritt", "Progress") to t("Locker gegen hart bleibt. Belastungsbalance und Effizienz-Trend gibt es nur unter „Ausführlich“.", "Easy versus hard stays. Load balance and efficiency trend are only in “Detailed”."),
            t("Heute", "Today") to t("Die Punkte bei „Deine Erholung“ und die Zonentabelle gibt es nur unter „Ausführlich“.", "The points under “Your recovery” and the zone table are only in “Detailed”."),
        ).forEachIndexed { i, (title, text) ->
            if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                Icon(if (Detail.simple) Icons.Filled.Remove else Icons.Filled.Check, null, tint = if (Detail.simple) TextSecondary else Accent, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                    Text(text, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp))
                }
            }
        }
    }
    Text(t("Teilen-Karten ändern sich nicht. Dort wählst du die Werte weiter selbst.", "Share cards don't change. You still choose the values there yourself."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(horizontal = 4.dp))
}
