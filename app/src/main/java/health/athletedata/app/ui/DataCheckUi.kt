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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.DataCheck
import health.athletedata.app.t

fun levelColor(l: DataCheck.Level): Color = when (l) {
    DataCheck.Level.OK -> RecGreen
    DataCheck.Level.INFO -> TextSecondary
    DataCheck.Level.WARN -> RecYellow
    DataCheck.Level.BAD -> RecRed
}

/** Hinweis auf „Heute“, nur wenn eine Quelle schweigt oder neu verbunden werden muss. */
@Composable
fun DataCheckBanner(r: DataCheck.Result, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val alerts = r.alerts
    if (alerts.isEmpty()) return
    val c = levelColor(alerts.maxOf { it.level })
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(c.copy(alpha = 0.12f))
            .clickable(onClickLabel = t("Datenquellen ansehen", "View data sources"), onClick = onOpen)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(t("Daten-Check", "Data check"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(alerts.first().text + if (alerts.size > 1) t(" (+${alerts.size - 1} weitere)", " (+${alerts.size - 1} more)") else "",
                color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
        }
        Text("✕", color = TextSecondary, fontSize = TextSize.Headline, modifier = Modifier.clip(CircleShape)
            .clickable(onClickLabel = t("Ausblenden", "Hide"), onClick = onDismiss).padding(10.dp))
    }
}

/** Liste aller Quellen mit Ampel und letztem Datenstand. */
@Composable
fun DataSourcesList(r: DataCheck.Result?, loading: Boolean = false) {
    if (r == null) {
        Text(if (loading) t("Wird geprüft …", "Checking …") else t("Noch nicht geprüft.", "Not checked yet."), color = TextSecondary, fontSize = TextSize.Footnote)
        return
    }
    r.issues.forEach { i ->
        Row(Modifier.padding(vertical = 4.dp)) {
            Text("•", color = levelColor(i.level), fontSize = TextSize.Body, modifier = Modifier.width(14.dp))
            Text(i.text, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
        }
    }
    if (r.issues.isNotEmpty()) Spacer(Modifier.height(6.dp))
    r.sources.forEachIndexed { idx, s ->
        if (idx > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(levelColor(s.level)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.label, color = TextPrimary, fontSize = TextSize.Body)
                s.detail?.let { Text(it, color = TextSecondary, fontSize = TextSize.Label) }
            }
            Text(s.status, color = if (s.level == DataCheck.Level.OK) TextSecondary else levelColor(s.level), fontSize = TextSize.Caption)
        }
    }
    if (r.issues.isEmpty()) Text(t("Alles in Ordnung – alle Quellen liefern wie gewohnt.", "All good – every source delivers as usual."),
        color = RecGreen, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun DataSourcesDialog(r: DataCheck.Result?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = CardBg,
        title = { Text(t("Datenquellen", "Data sources"), color = TextPrimary) },
        text = { Column { DataSourcesList(r) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("OK", "OK"), color = TextPrimary) } },
    )
}
