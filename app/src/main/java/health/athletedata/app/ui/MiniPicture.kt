package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import health.athletedata.app.MiniArt
import health.athletedata.app.Ramps
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Zeichnet das kleine Bild einer Einheit; solange (oder wenn) es keins gibt, das ruhige Zeichen der Sportart. */
@Composable
fun MiniPicture(art: MiniArt?, sportKey: String, height: Dp = 54.dp) {
    val st = sport(sportKey)
    val width = height * MiniArt.RATIO
    if (art == null || art.kind == MiniArt.Kind.NONE) {
        Box(Modifier.size(width, height), contentAlignment = Alignment.Center) { Icon(st.icon, st.name, tint = st.color.copy(alpha = 0.75f), modifier = Modifier.size(height * 0.44f)) }
        return
    }
    val light = ThemeState.light
    val ramp = remember(sportKey, light) { Ramps.of(sportKey, light) }
    fun tone(f: Float) = Color(Ramps.tone(ramp, 0.08f + 0.92f * f))
    Canvas(Modifier.size(width, height)) {
        when (art.kind) {
            MiniArt.Kind.ROUTE -> {
                val n = art.a.size / 2; fun p(i: Int) = Offset(art.a[i * 2] * size.width, art.a[i * 2 + 1] * size.height)
                for (i in 1 until n) drawLine(tone(art.b.getOrElse(i - 1) { 0.6f }), p(i - 1), p(i), 2.6.dp.toPx(), StrokeCap.Round)
            }
            MiniArt.Kind.DIAL -> {
                val r1 = size.minDimension / 2 - 1.dp.toPx(); val r0 = r1 * 0.5f; val n = art.a.size
                val w = (2 * PI * r0 / n * 0.62).toFloat().coerceIn(1.2.dp.toPx(), 2.6.dp.toPx())
                art.a.forEachIndexed { i, len ->
                    val an = (i + 0.5) / n * 2 * PI - PI / 2; val c = cos(an).toFloat(); val s = sin(an).toFloat(); val out = r0 + (r1 - r0) * len.coerceIn(0.05f, 1f)
                    drawLine(tone(art.b.getOrElse(i) { 0.6f }), center + Offset(c * r0, s * r0), center + Offset(c * out, s * out), w, StrokeCap.Round)
                }
            }
            MiniArt.Kind.SETS -> {
                val rows = art.b.map { it.toInt() }; val rh = size.height / 5; val gap = 3.dp.toPx(); val h = minOf(rh * 0.56f, 6.dp.toPx())
                val most = rows.maxOrNull()?.coerceAtLeast(1) ?: 1; val unit = ((size.width - gap * (most - 1)) / most).coerceAtMost(size.width / 3.2f)
                var k = 0; val top = (size.height - rows.size * rh) / 2 + (rh - h) / 2
                rows.forEachIndexed { j, cnt -> var x = 0f
                    repeat(cnt) { val w = unit * art.a.getOrElse(k++) { 0.6f }
                        drawRoundRect(st.color.copy(alpha = 0.95f - 0.11f * j), Offset(x, top + j * rh), Size(w, h), CornerRadius(1.5.dp.toPx())); x += w + gap } }
            }
            MiniArt.Kind.NONE -> {}
        }
    }
}
