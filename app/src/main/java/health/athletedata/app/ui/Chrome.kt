package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.Layout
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

/** Höhe der eingeklappten Leiste. */
private val BarHeight = 52.dp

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
        // Großer Titel und Knöpfe teilen sich eine Zeile; eingeklappt bleibt die kleine Leiste stehen
        Layout(
            modifier = Modifier.fillMaxWidth().windowInsetsPadding(windowInsets).clipToBounds(),
            content = {
                Box(Modifier.padding(start = 18.dp).graphicsLayer { alpha = ((collapsed() - 0.55f) / 0.45f).coerceIn(0f, 1f) }) {
                    Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = TextSize.Headline, maxLines = 1)
                }
                Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CompositionLocalProvider(LocalContentColor provides TextSecondary) { actions() }
                }
                if (showLarge) Box(Modifier.padding(start = 18.dp, top = 6.dp, bottom = 12.dp).graphicsLayer { alpha = (1f - collapsed() * 1.6f).coerceIn(0f, 1f) }) { large() }
            },
        ) { ms, c ->
            val bar = BarHeight.roundToPx()
            val act = ms[1].measure(Constraints(maxWidth = c.maxWidth, maxHeight = bar))
            val room = Constraints(maxWidth = (c.maxWidth - act.width).coerceAtLeast(0))
            val small = ms[0].measure(room.copy(maxHeight = bar))
            val big = ms.getOrNull(2)?.measure(room)
            val full = maxOf(big?.height ?: 0, bar)
            // Ganz ohne Weg gäbe es keinen Übergang zwischen großem und kleinem Titel
            val limit = if (big == null) 0f else -(full - bar).coerceAtLeast(1).toFloat()
            if (big != null && behavior.state.heightOffsetLimit != limit) behavior.state.heightOffsetLimit = limit
            val off = if (big != null) behavior.state.heightOffset.roundToInt() else 0
            layout(c.maxWidth, (full + off).coerceAtLeast(bar)) {
                big?.place(0, off)
                small.place(0, (bar - small.height) / 2)
                act.place(c.maxWidth - act.width, (bar - act.height) / 2)
            }
        }
        // Feine Linie, sobald Inhalt unter der Leiste liegt
        Box(Modifier.fillMaxWidth().height(0.5.dp).graphicsLayer { alpha = collapsed() }.background(Track))
    }
}
