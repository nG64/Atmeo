package health.athletedata.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Ab dieser Fensterbreite steht die Navigation links (Tablet, Handy im Querformat). */
private const val RAIL_FROM_DP = 600
private val RailWidth = 80.dp

/** So breit muss der Platz für Karten sein, damit zwei Spalten nebeneinander passen. */
private val TwoColumns = 640.dp
/** Breiter werden zwei Spalten nicht – sonst wirken Karten auf großen Tablets leer. */
private val MaxCards = 1160.dp
/** Größte Breite für eine einzelne Spalte aus Zeilen oder Text. */
private val MaxReadable = 640.dp

@Composable
fun railNavigation(): Boolean = LocalConfiguration.current.screenWidthDp >= RAIL_FROM_DP

/** Platz neben der Navigation, abzüglich Seitenrand. */
@Composable
private fun contentWidth(): Dp = LocalConfiguration.current.screenWidthDp.dp - (if (railNavigation()) RailWidth else 0.dp) - 32.dp

/** Ob Karten auf dem Bildschirm in zwei Spalten stehen – für Seiten, die sonst eine Lazy-Liste sind. */
@Composable
fun twoColumns(): Boolean = contentWidth() >= TwoColumns

/** Rand einer einspaltigen Liste: auf dem Handy 16 dp, auf breiten Bildschirmen mittig mit angenehmer Zeilenlänge. */
@Composable
fun listPadding(top: Dp = 0.dp, bottom: Dp = 24.dp): PaddingValues {
    val side = 16.dp + ((contentWidth() - MaxReadable) / 2).coerceAtLeast(0.dp)
    return PaddingValues(start = side, end = side, top = top, bottom = bottom)
}

/** Einspaltiger Inhalt (Formulare, Text): mittig und nicht breiter als gut lesbar. */
fun Modifier.readable(max: Dp = MaxReadable): Modifier = wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max)

private object FullSpan : ParentDataModifier { override fun Density.modifyParentData(parentData: Any?): Any = FullSpan }

/** In [CardColumn] über beide Spalten. */
fun Modifier.fullSpan(): Modifier = this then FullSpan

/** Scrollende Seite aus Karten: auf dem Handy untereinander, auf breiten Bildschirmen in zwei Spalten. */
@Composable
fun CardScroll(modifier: Modifier = Modifier, spacing: Dp = 12.dp, vertical: Dp = 0.dp, state: androidx.compose.foundation.ScrollState = rememberScrollState(), content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().verticalScroll(state), contentAlignment = Alignment.TopCenter) {
        CardColumn(Modifier.widthIn(max = MaxCards + 32.dp).padding(horizontal = 16.dp, vertical = vertical), spacing, content = content)
    }
}

/**
 * Karten untereinander; ist genug Platz, in zwei Spalten, jede Karte in die gerade kürzere.
 * Klappt eine Karte auf, bleiben die anderen in ihrer Spalte – neu verteilt wird nur, wenn Karten dazukommen oder wegfallen.
 */
@Composable
fun CardColumn(modifier: Modifier = Modifier, spacing: Dp = 12.dp, columns: Int = 2, content: @Composable () -> Unit) {
    val memory = remember { ColumnMemory() }
    Layout(content, modifier) { ms, c ->
        val gap = spacing.roundToPx()
        val two = columns == 2 && c.hasBoundedWidth && c.maxWidth >= TwoColumns.roundToPx()
        val half = (c.maxWidth - gap) / 2
        val full = ms.map { !two || it.isFull }
        val ps = ms.mapIndexed { i, m -> m.measure(Constraints(maxWidth = if (full[i]) c.maxWidth else half)) }
        // Leere Bausteine (Karte ohne Inhalt) bekommen keinen Abstand
        val col = if (two) memory.columns(ps.map { it.height }, full, gap) else null
        val y = intArrayOf(0, 0); val at = IntArray(ps.size); val x = IntArray(ps.size)
        ps.forEachIndexed { i, p ->
            if (p.height == 0) { at[i] = minOf(y[0], y[1]); return@forEachIndexed }
            val side = if (full[i]) -1 else col!![i]
            val from = if (side < 0) maxOf(y[0], y[1]) else y[side]
            at[i] = from; x[i] = if (side == 1) half + gap else 0
            val to = from + p.height + gap
            if (side < 0) { y[0] = to; y[1] = to } else y[side] = to
        }
        val h = (maxOf(y[0], y[1]) - gap).coerceAtLeast(0)
        layout(c.maxWidth, h.coerceAtLeast(c.minHeight)) { ps.forEachIndexed { i, p -> p.placeRelative(x[i], at[i]) } }
    }
}

private val Measurable.isFull get() = parentData === FullSpan

private class ColumnMemory {
    private var shape: List<Int>? = null
    private var cols = IntArray(0)

    fun columns(heights: List<Int>, full: List<Boolean>, gap: Int): IntArray {
        val s = heights.indices.map { if (heights[it] == 0) 0 else if (full[it]) 2 else 1 }
        if (s != shape) { shape = s; cols = assign(heights, full, gap) }
        return cols
    }
}

/** Spalte (0/1) je Karte: immer die kürzere, bei Gleichstand links. */
internal fun assign(heights: List<Int>, full: List<Boolean>, gap: Int): IntArray {
    val y = intArrayOf(0, 0)
    return IntArray(heights.size) { i ->
        when {
            heights[i] == 0 -> 0
            full[i] -> { val m = maxOf(y[0], y[1]) + heights[i] + gap; y[0] = m; y[1] = m; 0 }
            else -> { val c = if (y[1] < y[0]) 1 else 0; y[c] += heights[i] + gap; c }
        }
    }
}
