package health.athletedata.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import health.athletedata.app.FilmJob
import health.athletedata.app.Share
import health.athletedata.app.ShareFilm
import health.athletedata.app.ShareFormat
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Stand der Video-Erstellung. */
internal sealed interface FilmState {
    data class Working(val part: Float, /** Erst werden Bilder aus dem Netz geholt. */ val loading: Boolean = false) : FilmState
    data class Ready(val file: File) : FilmState
    data class Failed(val why: String? = null) : FilmState
}

/** Erstellt das Video und zeigt dabei jedes Bild, das gerade entsteht; danach speichern oder teilen. [onReady] bekommt „speichern?“. Es entsteht auch weiter, wenn man die App verlässt. */
@Composable
internal fun FilmDialog(film: ShareFilm, format: ShareFormat, caption: String? = null, onDismiss: () -> Unit, onReady: (File, Boolean) -> Unit) {
    val ctx = LocalContext.current; val view = LocalView.current
    LaunchedEffect(film) { FilmJob.start(ctx, film, format, caption) }
    val now = FilmJob.now.collectAsState().value?.takeIf { it.film === film }
    val state = now?.state ?: FilmState.Working(0f)
    DisposableEffect(state is FilmState.Working) { val was = view.keepScreenOn; if (state is FilmState.Working) view.keepScreenOn = true; onDispose { view.keepScreenOn = was } }
    androidx.lifecycle.compose.LifecycleResumeEffect(film) { FilmJob.watch(ctx, true); onPauseOrDispose { FilmJob.watch(ctx, false) } }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { onDismiss() }
    fun close() { FilmJob.stop(); onDismiss() }
    Dialog(onDismissRequest = { if (state !is FilmState.Working) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        FilmContent(state, now?.img, format, ::close, onLeave = {
            if (health.athletedata.app.notify.Notifier.canPost(ctx)) {
                android.widget.Toast.makeText(ctx, t("Du bekommst eine Nachricht, wenn das Video fertig ist", "You'll get a notification when the video is ready"), android.widget.Toast.LENGTH_LONG).show(); onDismiss()
            } else ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }) { save -> (state as? FilmState.Ready)?.let { onReady(it.file, save) } }
    }
}

/** Das im Hintergrund erstellte Video, geöffnet aus der Benachrichtigung. */
@Composable
internal fun FilmDone(onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val n = FilmJob.now.collectAsState().value; val scope = androidx.compose.runtime.rememberCoroutineScope()
    if (n == null) { LaunchedEffect(Unit) { android.widget.Toast.makeText(ctx, t("Das Video ist nicht mehr da. Erstelle es bitte noch einmal.", "The video is gone. Please create it again."), android.widget.Toast.LENGTH_LONG).show(); onDismiss() }; return }
    FilmDialog(n.film, n.format, n.caption, onDismiss) { file, save ->
        if (save) scope.launch { saveFilm(ctx, file) } else runCatching { Share.shareVideo(ctx, file, n.caption) }
    }
}

internal suspend fun saveFilm(ctx: android.content.Context, file: File) {
    val ok = withContext(Dispatchers.IO) { runCatching { Share.saveVideo(ctx, file) }.getOrDefault(false) }
    android.widget.Toast.makeText(ctx, if (ok) t("In der Galerie gespeichert (Filme/atmeo)", "Saved to gallery (Movies/atmeo)") else t("Speichern fehlgeschlagen", "Saving failed"), android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
internal fun FilmContent(state: FilmState, img: ImageBitmap?, format: ShareFormat, onDismiss: () -> Unit, /** Fenster zu, der Film entsteht weiter. */ onLeave: (() -> Unit)? = null, onReady: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 28.dp, vertical = 24.dp).clip(RoundedCornerShape(Corner.Card)).background(CardBg).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Das Bild gibt nach, wenn wenig Platz ist (quer): Die Knöpfe bleiben immer sichtbar
        Box(Modifier.weight(1f, fill = false).heightIn(max = 420.dp).aspectRatio(format.ratio, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)) {
            img?.let { Image(it, t("Vorschau", "Preview"), Modifier.fillMaxSize()) }
        }
        val pct = ((state as? FilmState.Working)?.part ?: 1f).coerceIn(0f, 1f)
        Text(when (state) {
            is FilmState.Working -> if (state.loading) t("Luftbilder werden geladen · ${(pct * 100).toInt()} %", "Loading aerial images · ${(pct * 100).toInt()}%") else t("Video wird erstellt · ${(pct * 100).toInt()} %", "Creating video · ${(pct * 100).toInt()}%")
            is FilmState.Ready -> t("Dein Video ist fertig", "Your video is ready")
            is FilmState.Failed -> state.why ?: t("Das Video ließ sich auf diesem Handy nicht erstellen", "The video couldn't be created on this phone")
        }, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
        when (state) {
            is FilmState.Working -> {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(4.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track).semantics { contentDescription = "${(pct * 100).toInt()} %" }) {
                    Box(Modifier.fillMaxWidth(pct).height(4.dp).background(RecGreen)) }
                if (onLeave != null) Text(t("Du kannst die App solange verlassen.", "You can leave the app in the meantime."), color = TextSecondary, fontSize = TextSize.Footnote, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary, maxLines = 1) }
                    if (onLeave != null) TextButton(onClick = onLeave) { Text(t("Im Hintergrund weiter", "Continue in background"), color = RecGreen, fontWeight = FontWeight.Bold, maxLines = 1) }
                }
            }
            is FilmState.Ready -> Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (Share.canSave) AppOutlinedButton(onClick = { onReady(true) }, modifier = Modifier.weight(1f)) { Text(t("Speichern", "Save"), color = TextPrimary, maxLines = 1) }
                AppButton(onClick = { onReady(false) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) { Text(t("Teilen", "Share"), fontWeight = FontWeight.Bold, maxLines = 1) }
            }
            is FilmState.Failed -> Text(t("Als Bild kannst du die Karte weiterhin teilen.", "You can still share the card as an image."), color = TextSecondary, fontSize = TextSize.Body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
        if (state !is FilmState.Working) TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 4.dp)) { Text(t("Schließen", "Close"), color = TextSecondary) }
    }
}
