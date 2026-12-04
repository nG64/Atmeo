package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.t

/** Gelber Hinweis oben im Demo-Modus: Beispieldaten, nichts wird gesendet. */
@Composable
fun DemoBar(onEnd: () -> Unit, modifier: Modifier = Modifier, statusBar: Boolean = true) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        (if (statusBar) modifier.statusBarsPadding() else modifier).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp)
            .clip(shape).background(RecYellow.copy(alpha = 0.12f)).border(1.dp, RecYellow.copy(alpha = 0.35f), shape)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("DEMO", color = Color(0xFF1A1300), fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(RecYellow).padding(horizontal = 7.dp, vertical = 2.dp))
        Spacer(Modifier.width(10.dp))
        Text(t("Beispieldaten · nichts wird gesendet", "Sample data · nothing is sent"), color = TextPrimary, fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(t("Beenden", "Exit"), color = RecYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onEnd).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}
