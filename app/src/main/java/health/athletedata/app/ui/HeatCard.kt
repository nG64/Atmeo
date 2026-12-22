package health.athletedata.app.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.HeatPrep
import health.athletedata.app.t
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val Heat = Color(0xFFFF7A45)

/** Hitze-Vorbereitung vor einem warmen Rennen (ab 10 Wochen vorher sichtbar). */
@Composable
fun HeatCard(h: AppViewModel.Heat?, today: LocalDate = LocalDate.now(), onAdd: (String) -> Unit = {}, onIndoor: (Boolean) -> Unit = {}) {
    if (h == null || ChronoUnit.DAYS.between(today, h.race.date) !in 0..70) return
    DarkCard {
        Caps(t("Hitze-Vorbereitung", "Heat preparation"), info = Info.HEAT)
        Spacer(Modifier.height(8.dp))
        if (today.isBefore(h.from)) {
            Text(t("Startet am ${prettyDate(h.from.toString())}", "Starts on ${prettyDate(h.from.toString())}"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
            Text(t("In den 5 Wochen vor ${h.race.name}: ${HeatPrep.TARGET} Einheiten bei Wärme – draußen ab ${HeatPrep.HOT_C.toInt()} °C, warm drinnen oder Sauna nach dem Training.",
                "In the 5 weeks before ${h.race.name}: ${HeatPrep.TARGET} sessions in the heat – outdoors from ${HeatPrep.HOT_C.toInt()} °C, warm indoors or a sauna after training."),
                color = TextSecondary, fontSize = TextSize.Footnote)
        } else {
            val n = h.sessions.size
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$n", color = TextPrimary, fontSize = 40.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(" / ${HeatPrep.TARGET}", color = Heat, fontSize = TextSize.Title, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                Spacer(Modifier.weight(1f))
                if (h.loading) Text(t("lädt …", "loading …"), color = TextSecondary, fontSize = TextSize.Label)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(HeatPrep.TARGET) { i -> Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(Corner.Bar)).background(if (i < n) Heat else Track)) }
            }
            val left = (HeatPrep.TARGET - n).coerceAtLeast(0)
            Text(if (left == 0) t("Geschafft – du bist an die Wärme gewöhnt. Bis zum Rennen hält das etwa 2–3 Wochen.", "Done – you're acclimatised. It lasts about 2–3 weeks until the race.")
                else t("Noch $left Hitze-Einheiten bis ${prettyDate(h.to.toString())}", "$left more heat sessions by ${prettyDate(h.to.toString())}"),
                color = if (left == 0) RecGreen else TextSecondary, fontSize = TextSize.Footnote)
            h.sessions.take(5).forEach { s ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Heat)); Spacer(Modifier.width(8.dp))
                    Text("${prettyDate(s.date)} · ${s.label}", color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(s.reason, color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(t("+ Sauna", "+ Sauna"), t("+ Warm trainiert", "+ Trained warm")).forEach { l ->
                    Text(l, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)
                        .clickable { onAdd(l.removePrefix("+ ")) }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Indoor-Einheiten zählen (warm, wenig Ventilator)", "Count indoor sessions (warm, little fan)"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
            Switch(h.indoor, onIndoor, colors = SwitchDefaults.colors(checkedTrackColor = Heat))
        }
    }
}
