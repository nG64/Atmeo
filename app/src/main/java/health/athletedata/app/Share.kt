package health.athletedata.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File

/** Inhalt einer Teilen-Karte (z. B. eine Einheit oder die Woche). */
data class ShareCard(
    val kicker: String,
    val big: String,
    val unit: String,
    val title: String,
    val stats: List<Pair<String, String>>,
    val accent: Int,
    val footer: String,
)

object Share {
    const val W = 1080
    const val H = 1350

    private fun font(ctx: Context, id: Int, fallback: Typeface) =
        runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: fallback

    /** Zeichnet die Karte als Bild im Hochformat (4:5, passt für Instagram & Messenger). */
    fun render(ctx: Context, c: ShareCard): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val bold = font(ctx, R.font.barlow_condensed_bold, Typeface.DEFAULT_BOLD)
        val semi = font(ctx, R.font.barlow_condensed_semibold, Typeface.DEFAULT_BOLD)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Hintergrund: schwarz mit farbigem Schimmer oben
        cv.drawColor(0xFF000000.toInt())
        p.shader = LinearGradient(0f, 0f, W.toFloat(), H * 0.75f,
            (c.accent and 0x00FFFFFF) or 0x66000000, 0x00000000, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null

        val left = 84f
        // Kopf
        p.color = c.accent; p.typeface = bold; p.textSize = 44f; p.letterSpacing = 0.12f
        cv.drawText("ATHLETEDATA", left, 140f, p)
        p.color = 0xFF8B929C.toInt(); p.typeface = semi; p.textSize = 40f; p.letterSpacing = 0.08f
        cv.drawText(c.kicker.uppercase(), left, 200f, p)

        // Große Zahl
        p.letterSpacing = 0f
        p.color = 0xFFFFFFFF.toInt(); p.typeface = bold; p.textSize = 300f
        cv.drawText(c.big, left - 8f, 490f, p)
        val bigW = p.measureText(c.big)
        p.color = c.accent; p.typeface = semi; p.textSize = 84f
        cv.drawText(c.unit, left + bigW + 18f, 490f, p)

        // Titel (bis zu zwei Zeilen)
        p.color = 0xFFFFFFFF.toInt(); p.typeface = semi; p.textSize = 60f
        var y = 585f
        wrap(c.title, p, W - 2 * left).take(2).forEach { cv.drawText(it, left, y, p); y += 70f }

        // Kennzahlen im Raster (2 Spalten)
        val top = y + 30f
        val colW = (W - 2 * left - 30f) / 2
        c.stats.take(6).forEachIndexed { i, (label, value) ->
            val x = left + (i % 2) * (colW + 30f)
            val yy = top + (i / 2) * 160f
            p.color = 0xFF121418.toInt()
            cv.drawRoundRect(RectF(x, yy, x + colW, yy + 145f), 28f, 28f, p)
            p.color = 0xFF8B929C.toInt(); p.typeface = semi; p.textSize = 32f; p.letterSpacing = 0.08f
            cv.drawText(label.uppercase(), x + 30f, yy + 50f, p)
            p.color = 0xFFFFFFFF.toInt(); p.typeface = bold; p.textSize = 64f; p.letterSpacing = 0f
            cv.drawText(ellipsize(value, p, colW - 60f), x + 30f, yy + 118f, p)
        }

        // Fußzeile
        p.color = c.accent
        cv.drawRect(left, H - 100f, left + 90f, H - 92f, p)
        p.color = 0xFF8B929C.toInt(); p.typeface = semi; p.textSize = 36f; p.letterSpacing = 0.04f
        cv.drawText(c.footer, left, H - 44f, p)
        return bmp
    }

    private fun wrap(text: String, p: Paint, max: Float): List<String> {
        val lines = mutableListOf<String>(); var cur = ""
        text.split(" ").forEach { w ->
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (p.measureText(t) <= max) cur = t else { if (cur.isNotEmpty()) lines += cur; cur = w }
        }
        if (cur.isNotEmpty()) lines += cur
        if (lines.size > 2) lines[1] = ellipsize(lines.drop(1).joinToString(" "), p, max)
        return lines
    }

    private fun ellipsize(s: String, p: Paint, max: Float): String {
        if (p.measureText(s) <= max) return s
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > max) t = t.dropLast(1)
        return "$t…"
    }

    /** Speichert die Karte und öffnet den Android-Teilen-Dialog. */
    fun share(ctx: Context, c: ShareCard) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "athletedata.png")
        f.outputStream().use { render(ctx, c).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)
        val send = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
