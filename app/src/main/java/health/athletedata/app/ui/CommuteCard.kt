package health.athletedata.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Weather
import health.athletedata.app.t
import java.time.LocalDate

/** Wetter für die Arbeitswege (bis 9 Uhr heute, danach morgen) mit Kleidungstipp, als Karte auf „Heute“. */
@Composable
fun CommuteCard(w: Weather.Commute, today: LocalDate) {
    val d = runCatching { LocalDate.parse(w.date) }.getOrNull() ?: return
    if (d.isBefore(today)) return
    DarkCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Caps(listOfNotNull(t("Pendel-Wetter", "Commute weather"), dayLabel(d, today), w.location).joinToString(" · "), info = Info.WEATHER)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                w.windows.forEach { x ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(x.label, color = TextSecondary, fontSize = TextSize.Caption)
                        Text(Weather.temps(x.tempMin, x.tempMax), color = TextPrimary, fontSize = 22.sp, lineHeight = 26.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                        Text(t("gefühlt ${x.feelsMin.fmt()} °C", "feels like ${x.feelsMin.fmt()} °C"), color = TextSecondary, fontSize = TextSize.Caption)
                        IconLine(Sym.Drop, "${x.rainProb} %" + (if (x.rainMm >= 0.1) " · ${x.rainMm.fmt(1)} mm" else ""), if (x.rainProb >= 50) LoadBlue else TextSecondary,
                            Modifier.padding(top = 2.dp), TextSize.Caption, iconColor = LoadBlue, lineHeight = 18.sp)
                        IconLine(Sym.Wind, t("${x.windMax.fmt()} km/h · Böen ${x.gustMax.fmt()}", "${x.windMax.fmt()} km/h · gusts ${x.gustMax.fmt()}"), TextSecondary, fontSize = TextSize.Caption, lineHeight = 18.sp)
                    }
                }
            }
            val wear = w.wear.joinToString("\n")
            IconLine(Sym.Clothes, wear, TextPrimary, Modifier.semantics(mergeDescendants = true) { contentDescription = t("Anziehen", "What to wear") + ": " + wear },
                TextSize.Caption, iconColor = TextSecondary, lineHeight = 18.sp)
            // Die Regenjacke steht schon beim Anziehen
            val notes = w.hints.filterNot { it == Weather.rainHint } + listOfNotNull(w.lightHint?.removePrefix("🔦 "))
            if (notes.isNotEmpty()) Text(notes.joinToString(" · "), color = RecYellow, fontSize = TextSize.Caption, lineHeight = 18.sp)
        }
    }
}
