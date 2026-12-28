package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.KeySessions
import health.athletedata.app.t
import java.time.temporal.ChronoUnit

/** Eingang unter „Bestwerte“. */
@Composable
fun KeySessionsRow(onClick: () -> Unit) = Row(Modifier.fullSpan().fillMaxWidth().card().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    IconBadge(Icons.Filled.Repeat, LoadBlue, 36.dp); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
        Text(t("Schlüsseleinheiten", "Key sessions"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
        Text(t("Gleiche Intervalle über Monate vergleichen", "Compare the same intervals over months"), color = TextSecondary, fontSize = TextSize.Caption)
    }
    Chevron()
}

@Composable
fun KeySessionsScreen(vm: AppViewModel, onBack: () -> Unit, onOpen: (KeySessions.Entry) -> Unit) {
    DetailBack(onBack = onBack); LaunchedEffect(Unit) { vm.loadKeySessions() }
    val st by vm.keySessions.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
            Caps(t("Schlüsseleinheiten", "Key sessions"), Modifier.weight(1f))
        }
        KeySessionsContent(st, onRetry = { vm.loadKeySessions(true) }, onOpen = onOpen)
    }
}

@Composable
fun KeySessionsContent(st: KeySessions.State, onRetry: () -> Unit = {}, onOpen: (KeySessions.Entry) -> Unit = {}) = CardScroll {
    val groups = remember(st.entries) { KeySessions.groups(st.entries) }
    Text(t("Gleich lange Intervalle nebeneinander, umgerechnet auf denselben Puls. So siehst du, ob du stärker geworden bist oder dich nur mehr angestrengt hast.", "Intervals of the same length side by side, converted to the same heart rate. That shows whether you've become stronger or just tried harder."),
        color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.fullSpan().padding(horizontal = 4.dp))
    if (st.loading) Column(Modifier.fullSpan().padding(horizontal = 4.dp)) { Text(if (st.total > 0) t("Einheiten werden durchgesehen: ${st.seen} von ${st.total}", "Going through sessions: ${st.seen} of ${st.total}") else t("Einheiten werden geladen …", "Loading sessions …"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(bottom = 6.dp)); LoadingBar() }
    if (st.error != null) EmptyCard(Icons.Filled.Repeat, t("Nicht geladen", "Not loaded"), st.error, t("Nochmal", "Retry") to onRetry)
    else if (groups.isEmpty() && !st.loading && st.started) EmptyCard(Icons.Filled.Repeat, t("Noch nichts zu vergleichen", "Nothing to compare yet"), t("Sobald du dieselben Intervalle ein zweites Mal gemacht hast, stehen sie hier. Deine Uhr muss dafür Runden aufzeichnen, zum Beispiel bei einem Training, das du auf sie geschickt hast.", "Once you've done the same intervals a second time, they show up here. Your watch needs to record laps for this, for example with a workout you sent to it."))
    groups.forEach { g -> GroupCard(g, onOpen) }
}

@Composable
private fun GroupCard(g: KeySessions.Group, onOpen: (KeySessions.Entry) -> Unit) = DarkCard {
    val c = sport(g.sport).color; val change = g.change
    Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(sport(g.sport).icon, c, 32.dp); Spacer(Modifier.width(10.dp)); Text(t("${g.title.replace(' ', '-')}-Intervalle", "${g.title} intervals"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold) }
    Text(KeySessions.line(g), color = if (change >= 1) RecGreen else if (change <= -1) RecYellow else TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
    g.pulse?.let { Text(t("Umgerechnet auf ${it.fmt()} Schläge", "Converted to ${it.fmt()} bpm"), color = TextSecondary, fontSize = TextSize.Caption) }
    if (g.entries.size >= 3) Curve(g, c)
    Spacer(Modifier.height(6.dp))
    g.entries.reversed().forEach { e ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable(role = Role.Button) { onOpen(e) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(prettyDate(e.date.toString()), color = TextPrimary, fontSize = TextSize.Body); Text("${e.reps} × ${g.title}", color = TextSecondary, fontSize = TextSize.Caption) }
            Column(horizontalAlignment = Alignment.End) {
                Text(KeySessions.show(g, e.value), color = TextPrimary, fontSize = 18.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                e.hr?.let { h -> Text("${h.fmt()} bpm" + if (g.pulse != null && KeySessions.show(g, g.fair(e)) != KeySessions.show(g, e.value)) " → " + KeySessions.show(g, g.fair(e)) else "", color = TextSecondary, fontSize = TextSize.Caption) }
            }
            Chevron(Modifier.padding(start = 4.dp))
        }
    }
}

/** Werte bei gleichem Puls über die Zeit. */
@Composable
private fun Curve(g: KeySessions.Group, c: androidx.compose.ui.graphics.Color) {
    val v = g.entries.map(g::fair); val label = KeySessions.line(g); val dim = TextSecondary; val grid = Track
    Canvas(Modifier.fillMaxWidth().padding(top = 12.dp).height(96.dp).semantics { contentDescription = label }) {
        val text = android.graphics.Paint().apply { isAntiAlias = true; textSize = 11.sp.toPx(); color = dim.toArgb() }; val nc = drawContext.canvas.nativeCanvas
        val left = 52.dp.toPx(); val right = size.width - 8.dp.toPx(); val top = 8.dp.toPx(); val low = size.height - 20.dp.toPx(); val lo = v.min(); val hi = v.max().coerceAtLeast(lo + 1e-6); val span = ChronoUnit.DAYS.between(g.entries.first().date, g.entries.last().date).coerceAtLeast(1)
        fun p(i: Int) = Offset(left + (right - left) * ChronoUnit.DAYS.between(g.entries.first().date, g.entries[i].date) / span, (low - (v[i] - lo) / (hi - lo) * (low - top)).toFloat())
        listOf(lo to low, hi to top).forEach { (x, y) -> drawLine(grid, Offset(left, y), Offset(right, y), 1f); nc.drawText(KeySessions.show(g, x).removeSuffix(" /km"), 0f, y + 4.dp.toPx(), text) }
        val path = Path().apply { moveTo(p(0).x, p(0).y); for (i in 1..v.lastIndex) lineTo(p(i).x, p(i).y) }; drawPath(path, c.copy(alpha = 0.6f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); v.indices.forEach { drawCircle(c, 4.dp.toPx(), p(it)) }
        val a = prettyDate(g.entries.first().date.toString()).substringAfter(", "); val b = prettyDate(g.entries.last().date.toString()).substringAfter(", "); nc.drawText(a, left, size.height - 4.dp.toPx(), text); nc.drawText(b, right - text.measureText(b), size.height - 4.dp.toPx(), text)
    }
}
