package health.athletedata.app.ui

import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import health.athletedata.app.t

/** Zugang zum ViewModel für die Einbauplätze (Slots) in Seiten, die es sonst nicht kennen; null in Vorschauen und Bild-Tests. */
val LocalVm = staticCompositionLocalOf<AppViewModel?> { null }

/** Eine zusätzliche Seite: bekommt das ViewModel, das Argument hinter dem Doppelpunkt und „Zurück“. */
typealias ExtraPage = @Composable (vm: AppViewModel, arg: String, onBack: () -> Unit) -> Unit
/** Eintrag für die Suche: Titel, Suchwörter, Symbol, Farbe, Schlüssel der Seite. */
class ExtraHit(val title: String, val words: String, val icon: ImageVector, val color: Color, val key: String)

private val extraPages: Map<String, ExtraPage> by lazy { trainingPages + ridePages + racePages + everydayPages + indoorPages }
internal fun extraHits() = trainingHits() + rideHits() + raceHits() + everydayHits()

/** Zusätzliche Seiten liegen über dem aktuellen Tab; „Zurück“ führt genau dorthin, wo man war. */
@Composable
fun ExtraHost(vm: AppViewModel) {
    val stack by vm.extra.collectAsState(); val key = stack.lastOrNull() ?: return; val states = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(Bg).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }.windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
        androidx.activity.compose.BackHandler { vm.closeExtra() }
        val name = key.substringBefore(":"); val arg = key.substringAfter(":", "")
        androidx.compose.runtime.key(key) { states.SaveableStateProvider(key) {
            if (name == "session") arg.split("|", limit = 2).let { ActivityByDateScreen(vm, it[0], it.getOrElse(1) { "" }) { vm.closeExtra() } }
            else extraPages[name]?.invoke(vm, arg) { vm.closeExtra() }
        } }
    }
}

/** Gerüst einer zusätzlichen Seite: Zurück-Pfeil, Titel und scrollbare Karten. */
@Composable
fun ExtraFrame(title: String, onBack: () -> Unit, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
        Caps(title, Modifier.weight(1f))
    }
    CardScroll(spacing = 12.dp, content = content)
}

/** Eingang als Kachel, zwei nebeneinander. */
@Composable
fun EntryTile(icon: ImageVector, color: Color, title: String, sub: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Column(modifier.card().clickable(role = Role.Button, onClick = onClick).padding(14.dp)) {
        IconBadge(icon, color); Spacer(Modifier.height(10.dp))
        Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
        Text(sub, color = TextSecondary, fontSize = TextSize.Caption)
    }

/** Zeile zum Auf- und Zuklappen innerhalb einer Karte. */
@Composable
fun InlineFold(title: String, open: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Row(modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) t("Zuklappen", "Collapse") else t("Aufklappen", "Expand"), onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary, modifier = Modifier.rotate(if (open) 180f else 0f))
    }

/** Eingang zu einer zusätzlichen Seite: Symbol, Titel, eine Zeile Erklärung. */
@Composable
fun EntryRow(icon: ImageVector, color: Color, title: String, sub: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Row(modifier.fillMaxWidth().card().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, color); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp))
        }
        Chevron()
    }
