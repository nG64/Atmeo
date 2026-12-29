package health.athletedata.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.*

@Composable internal fun WhenTrainContent(data: WhenTrain.Data) {
    if (data.times.isEmpty()) {
        DarkCard { RaceNote(if (data.rows == 0) t("In den letzten 12 Monaten wurden keine Einheiten gefunden.", "No sessions found in the last 12 months.")
            else t("Zu deinen Einheiten ist keine Uhrzeit gespeichert.", "No start times are stored for your sessions.")) }
        return
    }
    val grid = remember(data) { WhenTrain.grid(data.times) }
    var sel by remember(data) { mutableStateOf<Pair<Int, Int>?>(null) }
    val dayNames = (1..7).map { java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT, I18n.locale).trimEnd('.') }
    DarkCard {
        Text(WhenTrain.title(grid), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
        Text(if (data.times.size < data.rows) t("Letzte 12 Monate: ${data.times.size} von ${data.rows} Einheiten haben eine Uhrzeit.", "Last 12 months: ${data.times.size} of ${data.rows} sessions have a start time.")
            else t("Alle ${data.rows} Einheiten der letzten 12 Monate", "All ${data.rows} sessions of the last 12 months"), color = TextSecondary, fontSize = TextSize.Footnote)
        Spacer(Modifier.height(14.dp))
        val accent = Accent
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            grid.cells.forEachIndexed { d, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(dayNames[d], color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.width(26.dp))
                    row.forEachIndexed { i, v ->
                        Box(Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(6.dp)).background(if (v == 0) CardBg2 else accent.copy(alpha = 0.18f + 0.82f * v / grid.max))
                            .clickable { sel = d to i }.semantics { contentDescription = "${dayNames[d]} ${grid.hours[i]}–${(grid.hours[i] + 2) % 24} ${t("Uhr", "h")}: $v" })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Spacer(Modifier.width(26.dp))
                grid.hours.forEach { Text(it.toString(), color = TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        RaceNote(sel?.let { (d, i) -> val n = grid.cells[d][i]; val h = grid.hours[i]
            "${dayNames[d]}, $h–${(h + 2) % 24} ${t("Uhr", "h")}: $n " + if (n == 1) t("Einheit", "session") else t("Einheiten", "sessions") }
            ?: t("Startzeit in Uhr. Tipp auf ein Feld zeigt die Anzahl.", "Start hour. Tap a field to see the count."))
    }
}
