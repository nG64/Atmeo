package health.athletedata.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.res.ResourcesCompat
import health.athletedata.app.R
import kotlin.math.sin

/** Gefüllte Glaskugel als Bild (für Widgets, die kein Compose-Canvas können). */
object OrbBitmap {
    private fun mix(a: Int, b: Int, f: Float): Int {
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1 - f) + ((b shr s) and 0xFF) * f).toInt() shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    fun render(ctx: Context, fraction: Float, color: Int, sizePx: Int, value: String, unit: String?): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = sizePx / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(r * 0.7f, r * 0.65f, r * 1.4f, 0xFF1E232B.toInt(), 0xFF0A0C10.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(r, r, r, p); p.shader = null
        c.save()
        c.clipPath(Path().apply { addCircle(r, r, r, Path.Direction.CW) })
        val f = fraction.coerceIn(0f, 1f)
        val top = 2 * r - 2 * r * f
        val amp = if (f in 0.02f..0.98f) r * 0.05f else 0f
        val wave = Path().apply {
            moveTo(0f, 2 * r); var x = 0f
            while (x <= 2 * r) { lineTo(x, top + amp * sin((x - r) / r * 2.4f + 0.8f)); x += 2f }
            lineTo(2 * r, 2 * r); close()
        }
        p.shader = LinearGradient(0f, top, 0f, 2 * r, intArrayOf(mix(color, 0xFFFFFFFF.toInt(), 0.18f), color, mix(color, 0xFF000000.toInt(), 0.35f)),
            null, Shader.TileMode.CLAMP)
        c.drawPath(wave, p); p.shader = null
        p.color = 0x73FFFFFF
        listOf(0.25f to 0.8f, 0.45f to 0.6f, 0.62f to 0.85f, 0.75f to 0.7f, 0.35f to 0.9f).forEach { (bx, by) ->
            val y = top + (2 * r - top) * (by - 0.1f)
            if (y > top + r * 0.1f) c.drawCircle(bx * 2 * r, y, r * 0.035f, p)
        }
        c.restore()
        p.shader = LinearGradient(0f, r * 0.12f, 0f, r * 0.7f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawOval(RectF(r * 0.38f, r * 0.12f, r * 1.28f, r * 0.62f), p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.04f; p.color = (color and 0x00FFFFFF) or 0x8C000000.toInt()
        c.drawCircle(r, r, r * 0.98f, p); p.style = Paint.Style.FILL

        val font = runCatching { ResourcesCompat.getFont(ctx, R.font.barlow_condensed_bold) }.getOrNull()
        p.typeface = font; p.color = 0xFFFFFFFF.toInt(); p.textAlign = Paint.Align.CENTER
        p.textSize = r * 0.85f
        p.setShadowLayer(r * 0.06f, 0f, r * 0.02f, 0x66000000)
        val vw = p.measureText(value)
        val unitSize = r * 0.3f
        val uw = if (unit != null) { val q = Paint(p).apply { textSize = unitSize }; q.measureText(unit) } else 0f
        val baseline = r + p.textSize * 0.35f
        c.drawText(value, r - uw / 2, baseline, p)
        if (unit != null) {
            p.textSize = unitSize; p.textAlign = Paint.Align.LEFT; p.color = 0xCCFFFFFF.toInt()
            c.drawText(unit, r - uw / 2 + vw / 2 + r * 0.03f, baseline, p)
        }
        return bmp
    }
}
