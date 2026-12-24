package health.athletedata.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.sin

/** Erfundene Landkarte in den Farben von OpenStreetMap, damit Tests und Vorschaubilder nichts aus dem Netz laden. */
class FakeTiles(private val missing: Int = 0) : MapTiles.Source {
    var asked = listOf<MapTiles.Tile>()
    override fun load(tiles: List<MapTiles.Tile>): Map<MapTiles.Tile, Bitmap> {
        asked = tiles
        val x0 = tiles.minOf { it.x }; val y0 = tiles.minOf { it.y }
        return tiles.drop(missing).associateWith { draw((it.x - x0) * 256f, (it.y - y0) * 256f) }
    }

    /** Alle Kacheln zeigen Ausschnitte desselben großen Bildes, deshalb passen die Kanten zusammen. */
    private fun draw(ox: Float, oy: Float): Bitmap {
        val b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFFF2EFE9.toInt()); c.translate(-ox, -oy)
        fun blob(x: Float, y: Float, r: Float, color: Int) { p.color = color; p.style = Paint.Style.FILL
            c.drawPath(Path().apply { for (i in 0..36) { val a = i * Math.PI / 18; val q = r * (1 + 0.22f * sin(a * 3 + x).toFloat() + 0.1f * sin(a * 7 + y).toFloat())
                val px = x + q * Math.cos(a).toFloat() * 1.3f; val py = y + q * Math.sin(a).toFloat(); if (i == 0) moveTo(px, py) else lineTo(px, py) } }, p) }
        blob(180f, 160f, 130f, 0xFFADD19E.toInt()); blob(760f, 640f, 190f, 0xFFADD19E.toInt()); blob(980f, 120f, 120f, 0xFFCDEBB0.toInt())
        blob(420f, 520f, 110f, 0xFFE0DFDF.toInt()); blob(620f, 230f, 140f, 0xFFE0DFDF.toInt())
        fun line(w: Float, color: Int, f: (Float) -> Pair<Float, Float>) { p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeJoin = Paint.Join.ROUND
            c.drawPath(Path().apply { var q = -100f; var first = true; while (q < 1900f) { val (x, y) = f(q); if (first) moveTo(x, y) else lineTo(x, y); first = false; q += 12f } }, p) }
        line(26f, 0xFFAAD3DF.toInt()) { it to 420f + 70f * sin(it / 170f) + 40f * sin(it / 61f) }
        for (i in 0 until 14) line(3f, 0xFFFFFFFF.toInt()) { it to i * 96f + 26f * sin(it / 120f + i * 1.7f) }
        for (i in 0 until 18) line(3f, 0xFFFFFFFF.toInt()) { i * 104f + 30f * sin(it / 140f + i * 2.1f) to it }
        line(9f, 0xFFA06B00.toInt()) { it to 300f + 0.28f * it + 30f * sin(it / 210f) }; line(7f, 0xFFFCD6A4.toInt()) { it to 300f + 0.28f * it + 30f * sin(it / 210f) }
        line(8f, 0xFF707D05.toInt()) { 520f + 60f * sin(it / 190f) to it }; line(6f, 0xFFF7FABF.toInt()) { 520f + 60f * sin(it / 190f) to it }
        p.style = Paint.Style.FILL; p.color = 0xFF333333.toInt(); p.textSize = 17f
        listOf("Musterstadt" to (560f to 215f), "Beispielheim" to (330f to 540f), "Mühlbach" to (780f to 330f), "Stadtwald" to (720f to 650f)).forEach { (s, xy) -> c.drawText(s, xy.first, xy.second, p) }
        return b
    }
}
