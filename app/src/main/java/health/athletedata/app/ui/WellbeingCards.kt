package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Infection
import health.athletedata.app.SleepRegularity
import health.athletedata.app.t

/** Infekt-Frühwarnung auf „Heute“ – erscheint nur, wenn mehrere Zeichen zusammenkommen. */
@Composable
fun InfectionCard(w: Infection.Warning, onNote: (() -> Unit)? = null, noted: Boolean = false) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card))
        .background(Brush.linearGradient(listOf(RecRed.copy(alpha = 0.22f), CardBg))).padding(18.dp)) {
        Caps(t("Anzeichen für einen Infekt", "Signs of an infection"), color = RecRed, info = Info.INFECTION)
        Spacer(Modifier.height(6.dp))
        Text(t("Heute lieber locker oder Pause", "Better easy or rest today"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (w.byAthletedata) Text(t("athletedata meldet ein Krankheits-Signal.", "athletedata reports an illness signal."), color = TextPrimary, fontSize = TextSize.Footnote)
        w.signals.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(s.label, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                Text(s.value, color = if (s.strong) RecRed else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(t("Oft zeigt sich ein Infekt so 1–2 Tage, bevor man ihn merkt. Viel trinken, früh ins Bett, keine harten Einheiten. Fühlst du dich gut und sind die Werte morgen normal, ist alles in Ordnung.",
            "An infection often shows like this 1–2 days before you notice it. Drink plenty, go to bed early, no hard sessions. If you feel fine and the values are normal tomorrow, all is well."),
            color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
        onNote?.let {
            if (noted) Text(t("✓ Notiz für heute angelegt", "✓ Note added for today"), color = RecGreen, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(Corner.Tile)).clickable(onClick = it).padding(vertical = 8.dp))
            else Text(t("Notiz anlegen", "Add a note"), color = OnText, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(Corner.Tile)).background(TextPrimary).clickable(onClick = it).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

