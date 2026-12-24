package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Der Tagesring als einfache Zeichnung: für Widget, kleine Ringe in der Wochenleiste und die Wochenkarte. */
object RingArt {
    /** [quiet] = noch vor uns, [past] = schon vorbei. */
    class Colors(val quiet: Int, val past: Int, val ink: Int, val sub: Int, val night: Int, val light: Boolean) {
        fun arc(a: DayRing.Arc): Int = if (a.kind == DayRing.Kind.SLEEP) night else WeekShareBuilder.sportKey(a.sport).let { Ramps.base(if (it == "other") a.sport.orEmpty().lowercase() else it, light) } ?: (if (light) 0xFF8A8F9C else 0xFF8B94A3).toInt()
    }
    val dark = Colors(0xFF262A30.toInt(), 0xFF565C69.toInt(), 0xFFFFFFFF.toInt(), 0xFF8B929C.toInt(), 0xFF8F8BE0.toInt(), false)
    val bright = Colors(0xFFDFE2E7.toInt(), 0xFFA9AFBC.toInt(), 0xFF14171C.toInt(), 0xFF5E6470.toInt(), 0xFF8A84DC.toInt(), true)

    /**
     * Zeichnet den Ring mit Außenradius [r]. [n] Striche rundherum (144 = alle zehn Minuten), [inner] = Anteil des Innenradius.
     * [build] 0..1 lässt ihn wachsen.
     */
    fun draw(c: Canvas, cx: Float, cy: Float, r: Float, d: DayRing.Day, k: Colors, n: Int = 144, inner: Float = 0.74f, build: Float = 1f, hand: Boolean = d.now != null, bold: Float = 0.54f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
        val r0 = r * inner; val room = r - r0; val step = DayRing.DAY / n; val half = step / 2; val first = d.sleep?.from ?: 0
        p.strokeWidth = (2 * PI * r0 / n * bold).toFloat()
        for (i in 0 until n) {
            val m = i * step + half; val an = m / DayRing.DAY.toDouble() * 2 * PI - PI / 2; val a = d.strokeAt(m, half); val over = d.now == null || m <= d.now
            val len = when (a?.kind) { DayRing.Kind.DONE -> 1f; DayRing.Kind.PLANNED -> 0.9f; DayRing.Kind.SLEEP -> 0.70f; null -> if (over) 0.22f else 0.16f }
            var color = if (a == null) (if (over) k.past else k.quiet) else k.arc(a)
            if (a?.kind == DayRing.Kind.PLANNED) color = (color and 0x00FFFFFF) or 0x80000000.toInt()
            if (a == null && over && k.light.not()) color = Ramps.mix(k.quiet, k.past, 0.7f)
            val g = DayRing.grown(build, m, first); if (g <= 0f) continue
            p.color = color; val x = cos(an).toFloat(); val y = sin(an).toFloat(); val out = r0 + room * len * g
            c.drawLine(cx + x * r0, cy + y * r0, cx + x * out, cy + y * out, p)
        }
        val now = d.now
        if (hand && now != null) {
            val an = now / DayRing.DAY.toDouble() * 2 * PI - PI / 2; val x = cos(an).toFloat(); val y = sin(an).toFloat(); val dot = r0 - room * 0.34f
            p.color = k.ink; p.strokeWidth = r * 0.022f; c.drawLine(cx + x * dot, cy + y * dot, cx + x * (r + r * 0.03f), cy + y * (r + r * 0.03f), p)
            p.style = Paint.Style.FILL; c.drawCircle(cx + x * dot, cy + y * dot, r * 0.045f, p)
        }
    }

    /** Ring fürs Widget: außen der Tag, innen die Uhr, in der Mitte die Bereitschaft. */
    fun widget(ctx: Context, d: DayRing.Day, score: Int?, px: Int): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b); val m = px / 2f; val r = m * 0.95f; val k = dark
        draw(c, m, m, r, d, k, inner = 0.76f)
        val num = runCatching { ResourcesCompat.getFont(ctx, R.font.barlow_condensed_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val semi = runCatching { ResourcesCompat.getFont(ctx, R.font.barlow_condensed_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = semi; color = k.sub; textSize = r * 0.135f }
        listOf(0, 6, 12, 18).forEach { h ->
            // Unter dem Zeiger bleibt die Uhrzeit weg
            if (d.now != null && Math.abs(Math.floorMod(d.now - h * 60 + 720, 1440) - 720) < 75) return@forEach
            val an = h / 24.0 * 2 * PI - PI / 2; val q = r * 0.605f; c.drawText("$h", m + (cos(an) * q).toFloat(), m + (sin(an) * q).toFloat() + p.textSize * 0.36f, p) }
        p.typeface = num; p.color = k.ink; p.textSize = r * 0.56f; c.drawText(score?.toString() ?: "–", m, m + r * 0.20f, p)
        return b
    }
}
