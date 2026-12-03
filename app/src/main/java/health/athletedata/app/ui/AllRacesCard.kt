package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Distances
import health.athletedata.app.Race
import health.athletedata.app.t
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Symbol der Sportart eines Rennens. */
fun sportEmoji(d: Distances?) = when (d?.sport) {
    "tri" -> "🏊🚴🏃"; "run" -> "🏃"; "ride" -> "🚴"; "swim" -> "🏊"; else -> "🏁"
}

/** Alle kommenden Rennen nach Datum – auch nach dem Zielrennen –, mit Priorität, Countdown und Distanz. */
@Composable
fun AllRacesCard(
    races: List<Race>, today: LocalDate,
    distances: Map<Race, Distances?> = emptyMap(),
    onDistances: (Race, Distances?) -> Unit = { _, _ -> },
) {
    if (races.isEmpty()) return
    DarkCard {
        Caps(t("Alle Rennen", "All races"), info = Info.ALL_RACES)
        races.forEach { r ->
            val d = distances[r]
            val days = ChronoUnit.DAYS.between(today, r.date)
            var edit by remember(r) { mutableStateOf(false) }
            val color = if (r.priority == "A") RecGreen else RecYellow
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Text(r.priority, color = color, fontSize = 18.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(t("${prettyDate(r.date.toString())} ${r.date.year} · ", "${prettyDate(r.date.toString())} ${r.date.year} · ") +
                        when (days) { 0L -> t("heute", "today"); 1L -> t("morgen", "tomorrow"); else -> t("noch $days Tage", "$days days to go") },
                        color = TextSecondary, fontSize = 12.sp)
                    Text("${sportEmoji(d)}  " + (d?.text ?: t("Distanz wählen", "Choose distance")),
                        color = if (d == null) RecGreen else TextPrimary, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(8.dp)).clickable { edit = !edit }.padding(vertical = 2.dp))
                }
            }
            if (edit) DistancePicker(d, Modifier.padding(start = 52.dp, top = 8.dp)) { nd -> onDistances(r, nd); edit = false }
        }
        Spacer(Modifier.height(12.dp))
        Text(t("Neues Rennen? Trag es bei athletedata ein, z. B. im Chat mit deinem Coach: „Trag den Stadtlauf am 12. April als B-Rennen ein.“ atmeo zeigt es danach hier.",
            "New race? Add it in athletedata, e.g. in the chat with your coach: “Add the city run on 12 April as a B race.” atmeo then shows it here."),
            color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
    }
}
