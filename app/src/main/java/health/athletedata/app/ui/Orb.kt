package health.athletedata.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.sin

/** Positionen der Bläschen (x 0..1, Startversatz 0..1, Radius-Faktor, Tempo). */
private val bubbles = listOf(
    floatArrayOf(0.22f, 0.10f, 1.0f, 1.0f), floatArrayOf(0.38f, 0.55f, 0.6f, 1.4f), floatArrayOf(0.52f, 0.30f, 0.8f, 0.8f),
    floatArrayOf(0.66f, 0.80f, 0.5f, 1.2f), floatArrayOf(0.78f, 0.45f, 0.9f, 0.9f), floatArrayOf(0.30f, 0.72f, 0.5f, 1.6f),
    floatArrayOf(0.60f, 0.05f, 0.7f, 1.1f), floatArrayOf(0.45f, 0.90f, 0.4f, 1.3f),
)

/**
 * Glaskugel, die bis [fraction] mit sprudelnder Flüssigkeit gefüllt ist:
 * sanfte Welle an der Oberfläche, aufsteigende Bläschen, Glanzlicht oben links.
 */
@Composable
fun LiquidOrb(
    fraction: Float,
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    val target = fraction.coerceIn(0f, 1f)
    val level = remember { Animatable(if (Motion.enabled) 0f else target) }
    LaunchedEffect(target) {
        if (Motion.enabled) level.animateTo(target, tween(1400, easing = FastOutSlowInEasing)) else level.snapTo(target)
    }
    val t = if (Motion.enabled) {
        val inf = rememberInfiniteTransition(label = "orb")
        inf.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "t").value
    } else 0.35f

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }

            // Leeres Glas: dunkel mit leichtem Schimmer der Farbe
            drawCircle(Brush.radialGradient(listOf(Color(0xFF1E232B), Color(0xFF0A0C10)), center = c - Offset(r * 0.3f, r * 0.35f), radius = r * 1.4f), r, c)

            clipPath(circle) {
                val p = level.value
                val top = c.y + r - 2 * r * p
                val amp = if (p in 0.02f..0.98f) r * 0.045f else 0f
                val phase = t * 2 * PI.toFloat()
                // Hintere, hellere Welle
                val back = Path().apply {
                    moveTo(c.x - r, c.y + r)
                    var x = c.x - r
                    while (x <= c.x + r + 1) {
                        lineTo(x, top + amp * sin((x - c.x) / r * 3.1f - phase * 1.3f + 1.7f)); x += 3f
                    }
                    lineTo(c.x + r, c.y + r); close()
                }
                drawPath(back, color.copy(alpha = 0.35f))
                // Vordere Welle mit Farbverlauf (unten kräftiger)
                val front = Path().apply {
                    moveTo(c.x - r, c.y + r)
                    var x = c.x - r
                    while (x <= c.x + r + 1) {
                        lineTo(x, top + amp * sin((x - c.x) / r * 2.4f + phase)); x += 3f
                    }
                    lineTo(c.x + r, c.y + r); close()
                }
                drawPath(front, Brush.verticalGradient(listOf(lerp(color, Color.White, 0.18f), color, lerp(color, Color.Black, 0.35f)), startY = top, endY = c.y + r))
                // Helle Oberflächenlinie
                if (p in 0.02f..0.98f) {
                    val surface = Path().apply {
                        var x = c.x - r; moveTo(x, top + amp * sin((x - c.x) / r * 2.4f + phase))
                        while (x <= c.x + r + 1) { lineTo(x, top + amp * sin((x - c.x) / r * 2.4f + phase)); x += 3f }
                    }
                    drawPath(surface, Color.White.copy(alpha = 0.45f), style = Stroke(width = r * 0.025f))
                }
                // Bläschen steigen vom Boden bis zur Oberfläche
                if (p > 0.05f) bubbles.forEach { b ->
                    val prog = (b[1] + t * b[3]) % 1f
                    val y = c.y + r - (c.y + r - top) * prog
                    val x = c.x - r + 2 * r * b[0] + r * 0.03f * sin(prog * 12f + b[0] * 9f)
                    drawCircle(Color.White.copy(alpha = 0.45f * (1f - prog * 0.6f)), r * 0.035f * b[2], Offset(x, y))
                }
            }

            // Glanzlicht und Rand
            drawOval(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), startY = c.y - r * 0.9f, endY = c.y - r * 0.3f),
                topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.88f), size = Size(r * 0.9f, r * 0.5f),
            )
            drawCircle(color.copy(alpha = 0.55f), r - r * 0.02f, c, style = Stroke(width = r * 0.04f))
        }
        center()
    }
}
