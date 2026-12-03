package health.athletedata.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.UpdateState
import health.athletedata.app.t

/** Hinweis unten über der Navigationsleiste: Update verfügbar → lädt → Neu starten. */
@Composable
fun UpdateBanner(state: UpdateState, onUpdate: () -> Unit, onLater: () -> Unit, onRestart: () -> Unit, modifier: Modifier = Modifier) {
    val show = state is UpdateState.Available || state is UpdateState.Downloading || state is UpdateState.Ready
    AnimatedVisibility(show, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 10.dp).fillMaxWidth()
                .clip(RoundedCornerShape(16.dp)).background(CardBg2).border(1.dp, Track, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            val (icon, title, text) = when (state) {
                is UpdateState.Downloading -> Triple("↓", t("Update wird geladen … ${state.percent} %", "Downloading update … ${state.percent} %"),
                    t("Du kannst die App weiter benutzen", "You can keep using the app"))
                UpdateState.Ready -> Triple("✓", t("Update geladen", "Update downloaded"), t("Die App startet kurz neu, deine Daten bleiben", "The app restarts briefly, your data stays"))
                else -> Triple("↓", t("Update verfügbar", "Update available"), t("Neue Funktionen und Korrekturen", "New features and fixes"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(RecGreen.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Text(icon, color = RecGreen, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(text, color = TextSecondary, fontSize = 12.sp)
                }
            }
            if (state is UpdateState.Downloading) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { state.percent / 100f }, Modifier.fillMaxWidth().height(4.dp), color = RecGreen,
                    trackColor = Track, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
            } else {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onLater) { Text(t("Später", "Later"), color = TextSecondary, fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = if (state == UpdateState.Ready) onRestart else onUpdate, shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = Color(0xFF06140C))) {
                        Text(if (state == UpdateState.Ready) t("Neu starten", "Restart") else t("Aktualisieren", "Update"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
