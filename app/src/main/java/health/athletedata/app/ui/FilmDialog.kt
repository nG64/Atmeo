package health.athletedata.app.ui

import android.graphics.Bitmap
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import health.athletedata.app.Share
import health.athletedata.app.ShareFilm
import health.athletedata.app.ShareFormat
import health.athletedata.app.VideoMaker
import health.athletedata.app.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

/** Stand der Video-Erstellung. */
internal sealed interface FilmState {
    data class Working(val part: Float) : FilmState
    data class Ready(val file: File) : FilmState
    data object Failed : FilmState
}

/** Erstellt das Video und zeigt dabei jedes Bild, das gerade entsteht; danach speichern oder teilen. [onReady] bekommt „speichern?“. */
@Composable
internal fun FilmDialog(film: ShareFilm, format: ShareFormat, onDismiss: () -> Unit, onReady: (File, Boolean) -> Unit) {
    val ctx = LocalContext.current; val view = LocalView.current
    var state by remember(film) { mutableStateOf<FilmState>(FilmState.Working(0f)) }
    var img by remember(film) { mutableStateOf<ImageBitmap?>(null) }
    DisposableEffect(Unit) { val was = view.keepScreenOn; view.keepScreenOn = true; onDispose { view.keepScreenOn = was } }
    LaunchedEffect(film) {
        val scope = this
        state = withContext(Dispatchers.Default) {
            try {
                val f = VideoMaker.make(film, Share.videoFile(ctx)) { i, b ->
                    if (i % 4 == 0 || i == VideoMaker.FRAMES - 1) { img = Bitmap.createScaledBitmap(b, 432, 432 * b.height / b.width, true).asImageBitmap(); state = FilmState.Working((i + 1f) / VideoMaker.FRAMES) }
                    scope.isActive
                }
                FilmState.Ready(f)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { android.util.Log.w("atmeo", "video", e); FilmState.Failed }
        }
    }
    Dialog(onDismissRequest = { if (state !is FilmState.Working) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        FilmContent(state, img, format, onDismiss) { save -> (state as? FilmState.Ready)?.let { onReady(it.file, save) } }
    }
}

@Composable
internal fun FilmContent(state: FilmState, img: ImageBitmap?, format: ShareFormat, onDismiss: () -> Unit, onReady: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 28.dp, vertical = 24.dp).clip(RoundedCornerShape(Corner.Card)).background(CardBg).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Das Bild gibt nach, wenn wenig Platz ist (quer): Die Knöpfe bleiben immer sichtbar
        Box(Modifier.weight(1f, fill = false).heightIn(max = 420.dp).aspectRatio(format.ratio, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)) {
            img?.let { Image(it, t("Vorschau", "Preview"), Modifier.fillMaxSize()) }
        }
        val pct = ((state as? FilmState.Working)?.part ?: 1f).coerceIn(0f, 1f)
        Text(when (state) {
            is FilmState.Working -> t("Video wird erstellt · ${(pct * 100).toInt()} %", "Creating video · ${(pct * 100).toInt()}%")
            is FilmState.Ready -> t("Dein Video ist fertig", "Your video is ready")
            FilmState.Failed -> t("Das Video ließ sich auf diesem Handy nicht erstellen", "The video couldn't be created on this phone")
        }, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
        when (state) {
            is FilmState.Working -> {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(4.dp).clip(RoundedCornerShape(Corner.Bar)).background(Track).semantics { contentDescription = "${(pct * 100).toInt()} %" }) {
                    Box(Modifier.fillMaxWidth(pct).height(4.dp).background(RecGreen)) }
                TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 6.dp)) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
            }
            is FilmState.Ready -> Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (Share.canSave) AppOutlinedButton(onClick = { onReady(true) }, modifier = Modifier.weight(1f)) { Text(t("Speichern", "Save"), color = TextPrimary, maxLines = 1) }
                AppButton(onClick = { onReady(false) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = OnText)) { Text(t("Teilen", "Share"), fontWeight = FontWeight.Bold, maxLines = 1) }
            }
            FilmState.Failed -> Text(t("Als Bild kannst du die Karte weiterhin teilen.", "You can still share the card as an image."), color = TextSecondary, fontSize = TextSize.Body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        }
        if (state !is FilmState.Working) TextButton(onClick = onDismiss, modifier = Modifier.padding(top = 4.dp)) { Text(t("Schließen", "Close"), color = TextSecondary) }
    }
}
