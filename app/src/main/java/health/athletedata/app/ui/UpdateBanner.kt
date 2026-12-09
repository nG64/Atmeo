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
fun UpdateBanner(state: UpdateState, onUpdate: () -> Unit, onLater: () -> Unit, onRestart: () -> Unit, modifier: Modifier = Modifier, onRetry: () -> Unit = onUpdate) {
    val show = state is UpdateState.Available || state is UpdateState.Downloading || state is UpdateState.Ready ||
        state is UpdateState.Install || state == UpdateState.Failed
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
                is UpdateState.Install -> Triple("✓", t("atmeo ${state.versionName} geladen", "atmeo ${state.versionName} downloaded"),
                    t("Android fragt, ob du installieren möchtest – deine Daten bleiben", "Android asks whether to install – your data stays"))
                UpdateState.Failed -> Triple("!", t("Update konnte nicht geladen werden", "Update could not be downloaded"), t("Prüfe die Verbindung und versuche es nochmal", "Check your connection and try again"))
                is UpdateState.Available -> Triple("↓", state.versionName?.let { t("atmeo $it ist da", "atmeo $it is here") } ?: t("Update verfügbar", "Update available"),
                    state.title ?: t("Neue Funktionen und Korrekturen", "New features and fixes"))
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
            // Kurzer Changelog (Version von GitHub)
            if (state is UpdateState.Available && state.notes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                state.notes.take(4).forEach { n ->
                    Row(Modifier.padding(vertical = 1.dp)) {
                        Text("•", color = RecGreen, fontSize = 12.sp, modifier = Modifier.width(12.dp))
                        Text(n, color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
                if (state.notes.size > 4) Text(t("+ ${state.notes.size - 4} weitere", "+ ${state.notes.size - 4} more"), color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(start = 12.dp, top = 2.dp))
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
                    Button(onClick = when (state) { UpdateState.Ready, is UpdateState.Install -> onRestart; UpdateState.Failed -> onRetry; else -> onUpdate },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = Color(0xFF06140C))) {
                        Text(when (state) {
                            UpdateState.Ready -> t("Neu starten", "Restart")
                            is UpdateState.Install -> t("Installieren", "Install")
                            UpdateState.Failed -> t("Nochmal", "Retry")
                            else -> t("Aktualisieren", "Update")
                        }, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
