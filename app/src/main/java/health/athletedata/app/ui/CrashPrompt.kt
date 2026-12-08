package health.athletedata.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import health.athletedata.app.CrashLog
import health.athletedata.app.appPrefs
import health.athletedata.app.t

/** Nach einem Absturz beim nächsten Start: Bericht teilen? (Einmal pro Absturz; nichts geht automatisch raus.) */
@Composable
fun CrashPrompt() {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf(runCatching { CrashLog.pending(ctx) }.getOrNull()) }
    val recovered = remember { appPrefs(ctx).getBoolean(CrashLog.RECOVERED, false) }
    val r = report ?: return
    fun done() { CrashLog.markSeen(ctx); appPrefs(ctx).edit().remove(CrashLog.RECOVERED).apply(); report = null }
    AlertDialog(
        onDismissRequest = { done() },
        containerColor = CardBg,
        title = { Text(t("atmeo ist abgestürzt", "atmeo crashed"), color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                t("Tut uns leid! Ein Fehlerbericht liegt auf deinem Handy. Er enthält nur App-Version, Android-Version, Gerät und den Fehler – keine Trainings- oder Gesundheitsdaten. Möchtest du ihn teilen, damit der Fehler behoben werden kann?",
                    "Sorry! An error report is on your phone. It only contains the app version, Android version, device and the error – no training or health data. Would you like to share it so the bug can be fixed?") +
                    if (recovered) t("\n\nDie App ist mehrmals direkt beim Start abgestürzt. Zwischengespeicherte Daten wurden deshalb geleert und werden neu geladen.",
                        "\n\nThe app crashed several times right at start-up, so cached data was cleared and is being reloaded.") else "",
                color = TextSecondary,
            )
        },
        confirmButton = { TextButton(onClick = { CrashLog.share(ctx, r); done() }) { Text(t("Teilen", "Share"), color = RecGreen, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { done() }) { Text(t("Nicht jetzt", "Not now"), color = TextSecondary) } },
    )
}
