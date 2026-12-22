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
        state is UpdateState.Install || state == UpdateState.Failed || state is UpdateState.Rejected
    AnimatedVisibility(show, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 10.dp).fillMaxWidth()
                .clip(RoundedCornerShape(Corner.Card)).background(CardBg2).border(1.dp, Track, RoundedCornerShape(Corner.Card))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            val (icon, title, text) = when (state) {
                is UpdateState.Downloading -> Triple("↓", t("Update wird geladen … ${state.percent} %", "Downloading update … ${state.percent} %"),
                    t("Du kannst die App weiter benutzen", "You can keep using the app"))
                UpdateState.Ready -> Triple("✓", t("Update geladen", "Update downloaded"), t("Die App startet kurz neu, deine Daten bleiben", "The app restarts briefly, your data stays"))
                is UpdateState.Install -> Triple("✓", t("atmeo ${state.versionName} geladen", "atmeo ${state.versionName} downloaded"),
                    t("Android fragt, ob du installieren möchtest – deine Daten bleiben", "Android asks whether to install – your data stays"))
                UpdateState.Failed -> Triple("!", t("Update konnte nicht geladen werden", "Update could not be downloaded"), t("Prüfe die Verbindung und versuche es nochmal", "Check your connection and try again"))
                is UpdateState.Rejected -> Triple("!", t("Update ${state.versionName} passt nicht", "Update ${state.versionName} doesn't fit"),
                    if (state.notNewer) t("Die Datei auf GitHub ist nicht neuer als deine App – nichts installiert. Bitte über Feedback melden.",
                        "The file on GitHub is not newer than your app – nothing installed. Please report it via Feedback.")
                    else t("Die Datei auf GitHub ist nicht von atmeo signiert – nichts installiert. Bitte über Feedback melden.",
                        "The file on GitHub isn't signed by atmeo – nothing installed. Please report it via Feedback."))
                is UpdateState.Available -> Triple("↓", state.versionName?.let { t("atmeo $it ist da", "atmeo $it is here") } ?: t("Update verfügbar", "Update available"),
                    state.title ?: t("Neue Funktionen und Korrekturen", "New features and fixes"))
                else -> Triple("↓", t("Update verfügbar", "Update available"), t("Neue Funktionen und Korrekturen", "New features and fixes"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(Corner.Tile)).background(RecGreen.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Text(icon, color = RecGreen, fontWeight = FontWeight.Bold, fontSize = TextSize.Headline)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                    Text(text, color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
            // Kurzer Changelog (Version von GitHub)
            if (state is UpdateState.Available && state.notes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                state.notes.take(4).forEach { n ->
                    Row(Modifier.padding(vertical = 1.dp)) {
                        Text("•", color = RecGreen, fontSize = TextSize.Caption, modifier = Modifier.width(12.dp))
                        Text(n, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
                    }
                }
                if (state.notes.size > 4) Text(t("+ ${state.notes.size - 4} weitere", "+ ${state.notes.size - 4} more"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(start = 12.dp, top = 2.dp))
            }
            if (state is UpdateState.Downloading) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(progress = { state.percent / 100f }, Modifier.fillMaxWidth().height(4.dp), color = RecGreen,
                    trackColor = Track, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
            } else {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (state !is UpdateState.Rejected) {
                        TextButton(onClick = onLater) { Text(t("Später", "Later"), color = TextSecondary, fontWeight = FontWeight.SemiBold) }
                        Spacer(Modifier.width(6.dp))
                    }
                    AppButton(onClick = when (state) { UpdateState.Ready, is UpdateState.Install -> onRestart; UpdateState.Failed -> onRetry; is UpdateState.Rejected -> onLater; else -> onUpdate },
                        shape = RoundedCornerShape(Corner.Tile),
                        colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = Color(0xFF06140C))) {
                        Text(when (state) {
                            UpdateState.Ready -> t("Neu starten", "Restart")
                            is UpdateState.Install -> t("Installieren", "Install")
                            UpdateState.Failed -> t("Nochmal", "Retry")
                            is UpdateState.Rejected -> t("OK", "OK")
                            else -> t("Aktualisieren", "Update")
                        }, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Fenster beim Öffnen der App, wenn eine neue Version bereitsteht: Version, kurzer Changelog, „Später“ / „Jetzt aktualisieren“. */
@Composable
fun UpdateDialog(state: UpdateState.Available, onUpdate: () -> Unit, onLater: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onLater) { UpdateDialogContent(state, onUpdate, onLater) }
}

@Composable
fun UpdateDialogContent(state: UpdateState.Available, onUpdate: () -> Unit, onLater: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(CardBg2).border(1.dp, Track, RoundedCornerShape(Corner.Card))
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(Corner.Tile)).background(RecGreen.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Text("↓", color = RecGreen, fontWeight = FontWeight.Bold, fontSize = TextSize.Title)
        }
        Spacer(Modifier.height(12.dp))
        Text(state.versionName?.let { t("atmeo $it ist da", "atmeo $it is here") } ?: t("Neue Version verfügbar", "New version available"),
            color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
        state.title?.let { Spacer(Modifier.height(4.dp)); Text(it, color = TextSecondary, fontSize = TextSize.Body) }
        if (state.notes.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Caps(t("Neu", "What's new"))
            Spacer(Modifier.height(6.dp))
            state.notes.take(6).forEach { n ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text("•", color = RecGreen, fontSize = TextSize.Footnote, modifier = Modifier.width(14.dp))
                    Text(n, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(if (state.versionName != null) t("Die App lädt das Update und Android fragt dann, ob installiert werden soll. Deine Daten bleiben erhalten.",
                "The app downloads the update and Android then asks whether to install it. Your data stays.")
            else t("Das Update lädt im Hintergrund, danach startet die App kurz neu. Deine Daten bleiben erhalten.",
                "The update downloads in the background, then the app restarts briefly. Your data stays."),
            color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onLater) { Text(t("Später", "Later"), color = TextSecondary, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.width(8.dp))
            AppButton(onClick = onUpdate, shape = RoundedCornerShape(Corner.Tile),
                colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = Color(0xFF06140C))) {
                Text(t("Jetzt aktualisieren", "Update now"), fontWeight = FontWeight.Bold)
            }
        }
    }
}
