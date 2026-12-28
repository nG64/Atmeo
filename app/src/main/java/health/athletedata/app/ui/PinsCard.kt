package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Pins
import health.athletedata.app.t

private fun colorOf(k: Pins.Key) = when (k) {
    Pins.Key.HOURS -> LoadBlue; Pins.Key.RIDE -> sport("ride").color; Pins.Key.RUN -> sport("run").color; Pins.Key.SWIM -> sport("swim").color
    Pins.Key.FITNESS -> LoadBlue; Pins.Key.SLEEP -> SleepPurple; Pins.Key.HRV -> RecGreen; Pins.Key.RHR -> RecRed; Pins.Key.WEIGHT -> Teal; Pins.Key.FTP -> RecYellow
}

/** Die angepinnten Werte, zwei nebeneinander, jeder mit dem Verlauf der letzten zwölf Wochen. */
@Composable
fun PinsCard(values: List<Pair<Pins.Key, Pins.Value?>>, onEdit: () -> Unit, onOpen: (Pins.Key) -> Unit) = DarkCard(Modifier.fullSpan()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Caps(t("Deine Werte", "Your values"), Modifier.weight(1f))
        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) { Icon(Sym.Tune, t("Werte auswählen", "Choose values"), tint = TextSecondary, modifier = Modifier.size(18.dp)) }
    }
    if (values.isEmpty()) Text(t("Tippe auf das Symbol und wähle bis zu vier Werte.", "Tap the icon and choose up to four values."), color = TextSecondary, fontSize = TextSize.Body, modifier = Modifier.padding(top = 6.dp))
    values.chunked(if (twoColumns()) 4 else 2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (k, v) -> PinTile(k, v, Modifier.weight(1f).fillMaxHeight()) { onOpen(k) } }
            if (row.size == 1 && values.size > 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun PinTile(k: Pins.Key, v: Pins.Value?, modifier: Modifier, onClick: () -> Unit) {
    val c = colorOf(k)
    Column(modifier.clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(k.title, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v?.text ?: "–", color = TextPrimary, fontSize = 27.sp, lineHeight = 32.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            if (v != null && v.unit.isNotEmpty()) Text(" ${v.unit}", color = TextSecondary, fontSize = 15.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 3.dp))
        }
        if (v != null && v.line.size >= 3 && v.line.any { it > 0 }) Canvas(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(26.dp)) {
            val lo = v.line.min(); val hi = v.line.max().coerceAtLeast(lo + 1e-6); val r = 3.dp.toPx()
            fun p(i: Int) = Offset(r + (size.width - 2 * r) * i / v.line.lastIndex, (size.height - r - (size.height - 2 * r) * ((v.line[i] - lo) / (hi - lo))).toFloat())
            val path = Path().apply { moveTo(p(0).x, p(0).y); for (i in 1..v.line.lastIndex) lineTo(p(i).x, p(i).y) }
            drawPath(path, c.copy(alpha = 0.75f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); drawCircle(c, r, p(v.line.lastIndex))
        } else Spacer(Modifier.height(4.dp))
        Text(v?.sub ?: if (v == null) t("noch keine Daten", "no data yet") else "", color = when (v?.good) { true -> RecGreen; false -> RecYellow; null -> TextSecondary }, fontSize = TextSize.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Auswahl der angepinnten Werte. */
@Composable
fun PinsDialog(chosen: List<Pins.Key>, onToggle: (Pins.Key) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, containerColor = CardBg,
    title = { Text(t("Deine Werte", "Your values"), color = TextPrimary, fontWeight = FontWeight.Bold) },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(if (chosen.size >= Pins.MAX) t("Vier sind gewählt. Löse einen, um zu tauschen.", "Four are chosen. Unpin one to swap.") else t("Bis zu vier stehen im Fortschritt ganz oben.", "Up to four are shown at the top of Progress."), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(bottom = 6.dp))
        Pins.Key.entries.forEach { k ->
            val on = k in chosen; val free = on || chosen.size < Pins.MAX
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).toggleable(on, enabled = free, role = Role.Checkbox) { onToggle(k) }.alpha(if (free) 1f else 0.4f).padding(horizontal = 4.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(k.title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                Icon(if (on) Icons.Filled.PushPin else Icons.Outlined.PushPin, null, tint = if (on) Accent else TextSecondary, modifier = Modifier.size(20.dp))
            }
        }
    } },
    confirmButton = { TextButton(onClick = onDismiss) { Text(t("Fertig", "Done"), color = Accent, fontWeight = FontWeight.Bold) } },
)
