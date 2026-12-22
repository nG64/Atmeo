package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Ob gerade eine Detailseite offen ist (dann kein großer Titel). [SlideNav] meldet das hierher. */
val LocalDetailOpen = staticCompositionLocalOf<MutableState<Boolean>?> { null }

/**
 * Scroll-Verbindung des großen Titels. [PullRefresh] legt sie zusätzlich direkt um den Inhalt,
 * damit beim Ziehen nach unten zuerst der Titel aufklappt und erst danach neu geladen wird.
 */
val LocalHeaderScroll = staticCompositionLocalOf<NestedScrollConnection?> { null }

/**
 * Kopfleiste mit großem Titel: oben steht der Titel groß, beim Scrollen schrumpft er weg und erscheint klein in der Leiste.
 * Auf Detailseiten ([showLarge] = false) gibt es nur die kleine Leiste.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LargeTitleBar(
    title: String,
    behavior: TopAppBarScrollBehavior,
    showLarge: Boolean,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    actions: @Composable RowScope.() -> Unit = {},
    large: @Composable () -> Unit = { Text(title, color = TextPrimary, fontSize = TextSize.Display, fontWeight = FontWeight.Black) },
) {
    // Nur in den Zeichen-/Layout-Phasen lesen: Scrollen löst kein Neuaufbauen der Leiste aus
    fun collapsed() = if (showLarge) behavior.state.collapsedFraction else 1f
    Column(Modifier.background(Bg)) {
        TopAppBar(
            windowInsets = windowInsets,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg, scrolledContainerColor = Bg, titleContentColor = TextPrimary, actionIconContentColor = TextSecondary),
            title = {
                Text(title, fontWeight = FontWeight.Bold, fontSize = TextSize.Headline,
                    modifier = Modifier.graphicsLayer { alpha = ((collapsed() - 0.55f) / 0.45f).coerceIn(0f, 1f) })
            },
            actions = actions,
        )
        if (showLarge) Box(
            Modifier.fillMaxWidth().clipToBounds().layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val limit = -p.height.toFloat()
                if (behavior.state.heightOffsetLimit != limit) behavior.state.heightOffsetLimit = limit
                val off = behavior.state.heightOffset.roundToInt()
                layout(p.width, (p.height + off).coerceAtLeast(0)) { p.place(0, off) }
            },
        ) {
            Box(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp).graphicsLayer { alpha = (1f - collapsed() * 1.6f).coerceIn(0f, 1f) }) { large() }
        }
        // Feine Linie, sobald Inhalt unter der Leiste liegt
        Box(Modifier.fillMaxWidth().height(0.5.dp).graphicsLayer { alpha = collapsed() }.background(Track))
    }
}
