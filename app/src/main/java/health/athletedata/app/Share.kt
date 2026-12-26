package health.athletedata.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.util.Locale

/** Inhalt der Teilen-Karte einer Einheit. */
data class ActivityShare(
    val sport: String,          // ride, run, swim, strength, other
    val kicker: String,         // "RADFAHREN · SA, 28. NOV"
    val title: String,
    val big: String, val unit: String,
    val stats: List<Pair<String, String>>,
    val hrZones: List<Double>,
    val powerZones: List<Double>,
    val feel: String?,
    val footer: String,
    /** Zusätzliche Zeilen, z. B. Kraftübungen ("Kurzhantelrudern" to "3 × 10–15 · 10 kg"). */
    val extras: List<Pair<String, String>> = emptyList(),
    /** GPS-Spur (schon gekürzt, falls gewünscht); null/leer = keine Strecke zeigen. */
    val route: List<RouteShape.Point>? = null,
    /** Start-Punkt und Zielflagge zeichnen (aus, wenn Start und Ziel ausgeblendet sind, wirkt trotzdem gut). */
    val routeMarkers: Boolean = true,
    /** Auszeichnungen, z. B. „Längste Radfahrt seit 4 Wochen“ (ohne Emoji). */
    val badges: List<String> = emptyList(),
    /** FTP für die Leistungszonen. */
    val ftp: Double? = null,
    /** Schwimmen im Becken: Bahnen für die Wellen-Grafik. */
    val swim: SwimWave.Trace? = null,
    /** Name der Sportart und Datum für den Kopf der Bericht-Karte („Laufen“, „Sa, 28. Nov“). */
    val sportName: String = "",
    val dateLine: String = "",
    /** Meter, die am Anfang der Strecke abgeschnitten sind (für die Kilometer-Marken). */
    val routeFromM: Double = 0.0,
    /** Verlauf der Einheit für die Diagramme der Bericht-Karte. */
    val trace: RideStream.Data? = null,
    /** Wiederholungen aus den Runden der Uhr. */
    val reps: LapReps.Result? = null,
    /** Serien beim Schwimmen: „8 × 100 m Kraul“, Pace je 100, Pause danach (Sekunden). */
    val sets: List<SwimWave.SetRow> = emptyList(),
    /** Werte wurden selbst umsortiert: die ersten beiden stehen groß neben der Distanz. */
    val ownOrder: Boolean = false,
    /** Alle Werte der Einheit, auch die nicht ausgewählten. */
    val every: List<Pair<String, String>> = emptyList(),
    /** Kraftübungen Satz für Satz (ohne Aufwärmsätze) für die Poster-Karte. */
    val exercises: List<Exercise> = emptyList(),
    /** Beginn in Sekunden seit 1970, um eigene Fotos der Strecke zuzuordnen. */
    val startSec: Long? = null,
    /** Einstellungen fürs Video. */
    val film: FilmOpts = FilmOpts(),
) {
    /** Ein Satz: Wiederholungen oder Sekunden, Gewicht in kg. */
    data class Lift(val amount: Int, val kg: Double?)
    data class Exercise(val name: String, val sets: List<Lift>)
}

/** Teilen-Stil für eine Einheit oder Woche: die bisherige Karte oder ein Overlay mit transparentem Hintergrund. */
enum class OverlayStyle(private val de: String, private val en: String, private val subDe: String, private val subEn: String) {
    CARD("Karte", "Card", "Mit Hintergrund", "With background"),
    STACK("Overlay", "Overlay", "Werte untereinander, Mitte", "Stacked values, centred"),
    BAR("Leiste", "Bar", "Werte unten am Rand", "Values along the bottom"),
    STICKER("Sticker", "Sticker", "Kleine Glas-Karte", "Small glass card");
    val title: String get() = t(de, en)
    val sub: String get() = t(subDe, subEn)
    val transparent: Boolean get() = this != CARD
}

/** Inhalt eines Overlays – aus einer Einheit oder einer Woche. */
data class OverlayData(
    val kicker: String,
    val title: String?,
    val big: String, val unit: String, val bigLabel: String,
    val stats: List<Pair<String, String>>,
    val accent: Int,
    val route: List<RouteShape.Point>? = null,
    val routeMarkers: Boolean = true,
    /** Eine Auszeichnung als Plakette, z. B. „Längste Radfahrt seit 4 Wochen“. */
    val badge: String? = null,
    /** Im Film: Anteil der Strecke, der schon zurückgelegt ist. */ val way: Float = 1f,
    /** Im Film: gleich breite Ziffern, damit beim Zählen nichts zittert. */ val steady: Boolean = false,
) {
    companion object {
        /** Die wichtigsten drei Werte einer Einheit. */
        fun of(a: ActivityShare) = OverlayData(
            kicker = a.kicker, title = a.title, big = a.big, unit = a.unit,
            bigLabel = when (a.unit) { "km", "m" -> t("Distanz", "Distance"); "h", "min" -> t("Zeit", "Time"); else -> "" },
            stats = a.stats.take(3), accent = Share.sportColors[a.sport] ?: 0xFF1ED67A.toInt(),
            route = a.route, routeMarkers = a.routeMarkers, badge = a.badges.firstOrNull(),
        )

        fun of(w: WeekShare) = OverlayData(
            kicker = t("WOCHE ${w.weekNo}", "WEEK ${w.weekNo}") + " · ${w.range}".uppercase(), title = null,
            big = Share.hm(w.hours * 60), unit = "h", bigLabel = t("Trainingszeit", "Training time"),
            stats = buildList {
                add(t("Einheiten", "Sessions") to w.sessions.toString())
                if (w.highlightLabel != null && w.highlightKm != null)
                    add(w.highlightLabel to (if (w.highlightSport == "swim") Units.meters(w.highlightKm) else "${String.format(I18n.locale, "%.1f", w.highlightKm).removeSuffix(".0")} km"))
                if (w.planPct != null) add(t("Plan erfüllt", "Plan done") to "${w.planPct} %")
                else w.sports.firstOrNull()?.let { add((Share.sportNames[it.first] ?: "") to Share.hm(it.second * 60) + " h") }
            }.take(3),
            accent = 0xFF1ED67A.toInt(),
        )
    }
}

/** Zeichnet Story-Seiten und durchsichtige Overlays (1080 × 1920), speichert und teilt Bilder. Die Karten selbst: [ShareReport]. */
object Share {
    const val W = 1080
    const val H = 1920

    val sportColors = mapOf(
        "ride" to 0xFF1ED67A.toInt(), "run" to 0xFFFF8A3D.toInt(), "swim" to 0xFF3FC1E8.toInt(),
        "strength" to 0xFFB07CFF.toInt(), "other" to 0xFF8B929C.toInt(),
    )
    val sportNames get() = mapOf("ride" to t("Rad", "Bike"), "run" to t("Laufen", "Run"), "swim" to t("Schwimmen", "Swim"), "strength" to t("Kraft", "Strength"), "other" to t("Sonstiges", "Other"))

    private const val GREEN = 0xFF1ED67A.toInt()
    private const val GREY = 0xFF9AA3AD.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    fun hm(min: Double): String { val m = Math.round(min).toInt(); return "${m / 60}:${"%02d".format(m % 60)}" }
    private fun f1(v: Double) = String.format(I18n.locale, "%.1f", v).removeSuffix(".0")

    // ---------- Zeichen-Helfer ----------

    private class Pen(ctx: Context, val c: Canvas) {
        val bold: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.barlow_condensed_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val semi: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.barlow_condensed_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        /** Schatten unter Text (für Overlays auf Fotos); 0 = keiner. */
        var shadow = 0
        var steady = false

        fun text(s: String, x: Float, y: Float, size: Float, color: Int = WHITE, font: Typeface = bold,
                 spacing: Float = 0f, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f): Float {
            p.reset(); p.isAntiAlias = true
            if (shadow != 0) p.setShadowLayer(size * 0.06f + 4f, 0f, size * 0.02f + 1f, shadow)
            p.typeface = font; p.textSize = size; p.color = color; p.letterSpacing = spacing; p.textAlign = align; if (steady) p.fontFeatureSettings = "tnum"
            var t = s
            if (maxW > 0) while (t.length > 1 && p.measureText(t) > maxW) t = t.dropLast(2) + "…"
            c.drawText(t, x, y, p)
            return p.measureText(t)
        }

        fun measure(s: String, size: Float, font: Typeface = bold, spacing: Float = 0f): Float {
            p.reset(); p.typeface = font; p.textSize = size; p.letterSpacing = spacing; return p.measureText(s)
        }

        fun tile(l: Float, t: Float, r: Float, b: Float, fill: Int = 0x10FFFFFF, stroke: Int = 0x16FFFFFF) {
            p.reset(); p.isAntiAlias = true
            p.color = fill
            c.drawRoundRect(RectF(l, t, r, b), 36f, 36f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = stroke
            c.drawRoundRect(RectF(l, t, r, b), 36f, 36f, p)
            p.style = Paint.Style.FILL
        }

        /** Getöntes Glas: heller Glanz oben und eine Lichtkante, die oben links hell und unten rechts schwach leuchtet. */
        fun glass(l: Float, t: Float, r: Float, b: Float, radius: Float, tint: Shader, base: Int) {
            val rect = RectF(l, t, r, b)
            val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
            c.save(); c.clipPath(clip)
            p.reset(); p.isAntiAlias = true
            p.shader = tint; c.drawRect(rect, p); p.shader = null
            p.color = base; c.drawRect(rect, p)
            // Glanz: oben hell, läuft zur Mitte aus
            p.shader = LinearGradient(0f, t, 0f, t + (b - t) * 0.55f, 0x2CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(rect, p)
            // leichtes Leuchten an der Unterkante (Lichtbrechung)
            p.shader = LinearGradient(0f, b - minOf(60f, (b - t) * 0.3f), 0f, b, 0x00FFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(rect, p); p.shader = null
            c.restore()
            // Lichtkante
            p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeWidth = 3f
            p.shader = LinearGradient(l, t, r, b, intArrayOf(0xCCFFFFFF.toInt(), 0x30FFFFFF, 0x10FFFFFF, 0x70FFFFFF), floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(l + 1.5f, t + 1.5f, r - 1.5f, b - 1.5f), radius, radius, p)
            p.shader = null; p.strokeWidth = 1.5f; p.color = 0x14FFFFFF
            c.drawRoundRect(RectF(l + 5f, t + 5f, r - 5f, b - 5f), radius - 4f, radius - 4f, p)
            p.style = Paint.Style.FILL
        }

        fun round(l: Float, t: Float, r: Float, b: Float, color: Int, radius: Float = (b - t) / 2) {
            p.reset(); p.isAntiAlias = true; p.color = color
            c.drawRoundRect(RectF(l, t, r, b), radius, radius, p)
        }

        /** Tri·Pulse-Logo: Dreieck aus drei Disziplin-Farben mit Puls. */
        fun logo(x: Float, y: Float, size: Float, alpha: Int = 255, mono: Boolean = false, monoColor: Int = WHITE) {
            val s = size / 108f
            fun px(v: Float) = x + v * s
            fun py(v: Float) = y + v * s
            p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = 9f * s
            val cols = if (mono) listOf(monoColor, monoColor, monoColor) else listOf(0xFF1ED67A.toInt(), 0xFFFF8A3D.toInt(), 0xFF3FC1E8.toInt())
            val pts = listOf(54f to 22f, 86f to 80f, 22f to 80f)
            for (i in 0..2) {
                p.color = cols[i]; p.alpha = alpha
                val (a, b) = pts[i] to pts[(i + 1) % 3]
                c.drawLine(px(a.first), py(a.second), px(b.first), py(b.second), p)
            }
            p.color = if (mono) monoColor else WHITE; p.alpha = alpha; p.strokeWidth = 6f * s
            val pulse = Path().apply {
                moveTo(px(30f), py(60f)); lineTo(px(44f), py(60f)); lineTo(px(49f), py(50f))
                lineTo(px(56f), py(70f)); lineTo(px(61f), py(56f)); lineTo(px(78f), py(56f))
            }
            c.drawPath(pulse, p)
            p.style = Paint.Style.FILL
        }

        /** Plakette (abgerundet) mit Text; [x] links bzw. Mitte bei [center]; gibt die Breite zurück. */
        fun pill(s: String, x: Float, top: Float, size: Float, fill: Int, fg: Int, center: Boolean = false, maxW: Float = 0f): Float {
            val padX = size * 0.7f; val h = size * 1.9f
            var tw = measure(s, size, semi); if (maxW > 0) tw = tw.coerceAtMost(maxW - 2 * padX)
            val w = tw + 2 * padX
            val l = if (center) x - w / 2 else x
            val sh = shadow; shadow = 0
            round(l, top, l + w, top + h, fill)
            text(s, l + padX, top + h / 2 + size * 0.36f, size, fg, semi, maxW = tw + 1f)
            shadow = sh
            return w
        }

        fun radial(cx: Float, cy: Float, r: Float, color: Int) {
            p.reset(); p.isAntiAlias = true
            p.shader = RadialGradient(cx, cy, r, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p); p.shader = null
        }

        fun brand(x: Float, y: Float) {
            logo(x, y - 54f, 68f)
            text("atmeo", x + 82f, y - 6f, 64f)
            text("ATHLETE METRICS", x + 84f, y + 26f, 20f, GREY, semi, 0.3f)
        }
    }

    private fun canvas(): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        return b to Canvas(b)
    }

    private fun countdown(w: WeekShare) =
        if (w.daysToRace != null && w.raceName != null) t("noch ${w.daysToRace} Tage bis ${w.raceName}", "${w.daysToRace} days to ${w.raceName}") else t("getrackt mit atmeo", "tracked with atmeo")

    // ---------- Woche: Bild für die Benachrichtigung ----------

    /** Vorwochen-Vergleich als Plakette (grün bei mehr, grau bei weniger). */
    private fun deltaPill(g: Pen, w: WeekShare, x: Float, top: Float, size: Float): Float {
        val d = w.delta ?: return 0f
        val up = d.startsWith("+")
        return g.pill(d, x, top, size, if (up) 0x331ED67A else 0x22FFFFFF, if (up) 0xFF5CF0A6.toInt() else 0xFFCFD6DD.toInt())
    }

    /** Querformat-Vorschau (2:1) für die Benachrichtigung: Stunden, Vergleich, Tage, ein Abzeichen. */
    fun weekBanner(ctx: Context, w: WeekShare): Bitmap {
        val bw = 1080; val bh = 540
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val g = Pen(ctx, c)
        c.drawColor(0xFF06080B.toInt())
        g.p.reset(); g.p.isAntiAlias = true
        g.p.shader = RadialGradient(bw * 0.9f, 0f, bw * 0.8f, 0x991D6B4A.toInt(), 0x001D6B4A, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), g.p); g.p.shader = null
        val l = 60f
        g.text(t("WOCHE ${w.weekNo}", "WEEK ${w.weekNo}") + " · ${w.range}", l, 84f, 32f, GREY, g.semi, 0.12f)
        val hw = g.text(hm(w.hours * 60), l - 4f, 270f, 190f)
        g.text("h", l + hw + 10f, 262f, 64f, GREEN)
        g.text(t("${w.sessions} Einheiten", "${w.sessions} sessions"), l, 330f, 38f, 0xFFCFD6DD.toInt(), g.semi)
        if (w.delta != null) deltaPill(g, w, l, 362f, 30f)
        w.badges.firstOrNull()?.let { g.pill("★ $it", l, 440f, 28f, 0x33FFC53D, 0xFFFFD873.toInt(), maxW = 520f) }
        // Tage
        val x0 = 600f; val x1 = bw - 50f; val base = 440f; val maxH = 300f
        val maxMin = w.days.maxOfOrNull { it.second.values.sum() }?.coerceAtLeast(30.0) ?: 30.0
        val colW = (x1 - x0) / 7f; val barW = colW * 0.6f
        w.days.forEachIndexed { i, (name, m) ->
            val cx = x0 + colW * i + colW / 2
            val total = m.values.sum()
            if (total <= 0) g.round(cx - barW / 2, base - 10f, cx + barW / 2, base, 0xFF2A2F37.toInt(), 5f)
            else {
                var y = base
                listOf("ride", "run", "swim", "strength", "other").forEach { k ->
                    val v = m[k] ?: return@forEach
                    val h = (v / maxMin * maxH).toFloat().coerceAtLeast(8f)
                    g.round(cx - barW / 2, y - h, cx + barW / 2, y, sportColors.getValue(k), 10f); y -= h + 3f
                }
            }
            g.text(name, cx, base + 44f, 26f, if (total > 0) WHITE else GREY, g.semi, align = Paint.Align.CENTER)
        }
        g.text("atmeo", bw - 50f, 84f, 32f, 0xFF7D8590.toInt(), g.semi, 0.06f, Paint.Align.RIGHT)
        return bmp
    }

    /** Highlight-Distanz: Schwimmen in Metern. */
    internal fun hlDist(w: WeekShare) = w.highlightKm?.let { if (w.highlightSport == "swim") Units.meters(it) else "${f1(it)} km" } ?: ""

    // ---------- Einzelne Story-Karte ----------

    fun page(ctx: Context, page: RecapPage, w: WeekShare?, footer: String? = null): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        val accent = page.color.toInt()
        c.drawColor(0xFF06080B.toInt())
        g.radial(W * 0.5f, 0f, H * 0.75f, (accent and 0x00FFFFFF) or 0x88000000.toInt())
        g.logo(W - 260f, H - 760f, 700f, alpha = 14, mono = true)
        val l = 84f; val r = W - 84f
        g.brand(l, 170f)
        g.text(page.kicker.uppercase(), l, 420f, 40f, accent, g.semi, 0.12f, maxW = r - l)
        val bigSize = if (page.big.length > 5) 260f else 340f
        val bw = g.measure(page.big, bigSize)
        var y = 880f
        g.text(page.big, l - 8f, 760f, bigSize)
        if (bw + 20f + g.measure(page.unit, 84f) <= r - l) g.text(page.unit, l + bw + 20f, 740f, 84f, accent)
        else { g.text(page.unit, l, 850f, 64f, accent, maxW = r - l); y = 960f }
        // Text in bis zu drei Zeilen
        wrap(page.text, g, 52f, r - l).take(3).forEach { g.text(it, l, y, 52f, WHITE, g.semi); y += 66f }
        page.delta?.let { d ->
            val good = page.deltaGood
            g.pill(d, l, y - 10f, 38f, when (good) { true -> 0x331ED67A; false -> 0x33FF8A3D; null -> 0x22FFFFFF },
                when (good) { true -> 0xFF5CF0A6.toInt(); false -> 0xFFFFB27A.toInt(); null -> 0xFFCFD6DD.toInt() }, maxW = r - l)
            y += 72f
        }
        y += 40f
        page.chart?.let { ch ->
            val bottom = y + 340f
            g.tile(l, y, r, bottom)
            drawChart(g, ch, l + 36f, y + 40f, r - 36f, bottom - 30f, accent)
            y = bottom + 30f
        }
        page.lines.take(5).forEach { (lab, v) ->
            if (y + 130f > H - 150f) return@forEach
            g.tile(l, y, r, y + 130f)
            if (lab == "★") {
                g.text("★", l + 36f, y + 84f, 52f, 0xFFFFC53D.toInt())
                g.text(v, l + 100f, y + 82f, 46f, WHITE, g.semi, maxW = r - l - 136f)
            } else {
                val vw = g.measure(v, 60f)
                g.text(lab, l + 36f, y + 82f, 44f, GREY, g.semi, maxW = (r - l - 108f - vw).coerceAtLeast(120f))
                g.text(v, r - 36f, y + 86f, 60f, align = Paint.Align.RIGHT)
            }
            y += 150f
        }
        g.text(footer ?: w?.let { t("Woche ${it.range} · ", "Week ${it.range} · ") + countdown(it) } ?: t("getrackt mit atmeo", "tracked with atmeo"), l, H - 90f, 34f, 0xFF7D8590.toInt(), g.semi, maxW = r - l)
        return bmp
    }

    /** Grafik einer Story-Seite in das Rechteck zeichnen (Beschriftung unten inklusive). */
    private fun drawChart(g: Pen, ch: RecapChart, l: Float, top: Float, r: Float, bottom: Float, accent: Int) {
        val labelY = bottom
        val base = bottom - 48f
        when (ch) {
            is RecapChart.Bars -> {
                val n = ch.values.size.coerceAtLeast(1)
                val max = (ch.values.maxOrNull() ?: 0.0).coerceAtLeast(0.1)
                val colW = (r - l) / n; val bw = colW * 0.6f
                ch.values.forEachIndexed { i, v ->
                    val cx = l + colW * i + colW / 2
                    val h = ((v / max) * (base - top - 44f)).toFloat().coerceAtLeast(8f)
                    val hi = i == ch.highlight
                    g.round(cx - bw / 2, base - h, cx + bw / 2, base, if (hi) ch.color.toInt() else 0x33FFFFFF, 10f)
                    if (hi) g.text(hm(v * 60), cx, base - h - 12f, 30f, WHITE, g.semi, align = Paint.Align.CENTER)
                    if (n <= 8 || i % 2 == n % 2 || hi) g.text(ch.labels.getOrElse(i) { "" }, cx, labelY, 24f, if (hi) WHITE else GREY, g.semi, align = Paint.Align.CENTER)
                }
            }
            is RecapChart.Days -> {
                val maxMin = ch.days.maxOfOrNull { it.second.values.sum() }?.coerceAtLeast(30.0) ?: 30.0
                val colW = (r - l) / 7f; val bw = colW * 0.6f
                ch.days.forEachIndexed { i, (name, m) ->
                    val cx = l + colW * i + colW / 2
                    val total = m.values.sum()
                    if (total <= 0) g.round(cx - bw / 2, base - 12f, cx + bw / 2, base, 0xFF2A2F37.toInt(), 6f)
                    else {
                        var y = base
                        listOf("ride", "run", "swim", "strength", "other").forEach { k ->
                            val v = m[k] ?: return@forEach
                            val h = (v / maxMin * (base - top - 10f)).toFloat().coerceAtLeast(10f)
                            g.round(cx - bw / 2, y - h, cx + bw / 2, y, sportColors.getValue(k), 12f)
                            y -= h + 4f
                        }
                    }
                    g.text(name, cx, labelY, 26f, if (total > 0) WHITE else GREY, g.semi, align = Paint.Align.CENTER)
                }
            }
            is RecapChart.Split -> {
                val mid = (top + base) / 2
                var x = l; val gap = 8f; val avail = r - l - gap * (ch.parts.count { it.second > 0 } - 1).coerceAtLeast(0)
                ch.parts.filter { it.second > 0 }.forEach { (_, f, col) ->
                    val w = (f * avail).toFloat().coerceAtLeast(16f)
                    g.round(x, mid - 34f, x + w, mid + 34f, col.toInt(), 18f); x += w + gap
                }
                val colW = (r - l) / ch.parts.size
                ch.parts.forEachIndexed { i, (name, f, col) ->
                    val x0 = l + colW * i
                    g.round(x0, labelY - 22f, x0 + 18f, labelY - 4f, col.toInt(), 9f)
                    g.text("$name ${Math.round(f * 100)} %", x0 + 28f, labelY, 28f, WHITE, g.semi, maxW = colW - 34f)
                }
            }
            is RecapChart.Line -> {
                val vals = ch.values
                val present = vals.filterNotNull() + listOfNotNull(ch.baseline)
                if (present.isEmpty()) return
                val lo = present.min(); val hi = present.max(); val span = (hi - lo).coerceAtLeast(1.0)
                val n = vals.size.coerceAtLeast(2)
                fun px(i: Int) = l + (r - l) * i / (n - 1)
                fun py(v: Double) = (base - 20f - (v - lo) / span * (base - top - 60f)).toFloat()
                ch.baseline?.let { b ->
                    g.p.reset(); g.p.isAntiAlias = true; g.p.style = Paint.Style.STROKE; g.p.strokeWidth = 3f; g.p.color = 0x55FFFFFF
                    g.p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 12f), 0f)
                    g.c.drawLine(l, py(b), r, py(b), g.p); g.p.pathEffect = null; g.p.style = Paint.Style.FILL
                }
                val path = Path(); var started = false
                vals.forEachIndexed { i, v -> if (v != null) { if (!started) path.moveTo(px(i), py(v)) else path.lineTo(px(i), py(v)); started = true } }
                g.p.reset(); g.p.isAntiAlias = true; g.p.style = Paint.Style.STROKE; g.p.strokeWidth = 8f; g.p.strokeCap = Paint.Cap.ROUND; g.p.strokeJoin = Paint.Join.ROUND
                g.p.color = ch.color.toInt(); g.c.drawPath(path, g.p); g.p.style = Paint.Style.FILL
                vals.forEachIndexed { i, v -> if (v != null) { g.p.color = ch.color.toInt(); g.c.drawCircle(px(i), py(v), 10f, g.p) } }
                vals.lastIndex.takeIf { it >= 0 }?.let { i -> vals.lastOrNull { it != null }?.let { v -> g.text("${Math.round(v)}", px(vals.indexOfLast { it != null }), py(v) - 24f, 32f, WHITE, g.semi, align = Paint.Align.CENTER) } }
                ch.labels.forEachIndexed { i, s -> g.text(s, px(i), labelY, 24f, GREY, g.semi, align = if (i == 0) Paint.Align.LEFT else if (i == ch.labels.lastIndex) Paint.Align.RIGHT else Paint.Align.CENTER) }
            }
        }
    }

    // ---------- Einheit ----------

    /** Darunter zählt ein Wert beim Laufen als Pause (Ampel, Schuh binden). */
    private const val MOVING_KMH = 3.0

    /** Coggan-Zone 1–7 (Index 0–6) für [w] Watt. */
    fun powerZone(w: Double, ftp: Double): Int {
        val p = w / ftp
        return listOf(0.55, 0.75, 0.90, 1.05, 1.20, 1.50).indexOfFirst { p < it }.let { if (it < 0) 6 else it }
    }

    /** Strecke als Linie mit Schein, Start-Punkt und Zielflagge. */
    private fun drawRoute(g: Pen, pts: List<RouteShape.Point>, l: Float, t: Float, r: Float, b: Float, color: Int, markers: Boolean, way: Float = 1f) {
        val xy = RouteShape.project(pts, r - l, b - t, 30f).map { (x, y) -> l + x to t + y }
        if (xy.size < 2) return
        val path = Path().apply { moveTo(xy[0].first, xy[0].second); xy.drop(1).forEach { (x, y) -> lineTo(x, y) } }
        val p = g.p
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        p.color = (color and 0x00FFFFFF) or 0x40000000; p.strokeWidth = 22f; g.c.drawPath(path, p)
        if (way < 1f) {
            // Unterwegs: der zurückgelegte Teil mit einem Punkt an der Spitze
            val m = android.graphics.PathMeasure(path, false); val part = Path(); m.getSegment(0f, m.length * way, part, true)
            p.color = color; p.strokeWidth = 8f; g.c.drawPath(part, p); val e = FloatArray(2); m.getPosTan(m.length * way, e, null)
            p.style = Paint.Style.FILL; p.color = WHITE; g.c.drawCircle(e[0], e[1], 13f, p); return
        }
        p.color = color; p.strokeWidth = 8f; g.c.drawPath(path, p)
        p.style = Paint.Style.FILL
        if (markers) {
            val (sx, sy) = xy.first()
            p.color = 0xFF07090C.toInt(); g.c.drawCircle(sx, sy, 14f, p)
            p.color = WHITE; g.c.drawCircle(sx, sy, 10f, p)
            val (ex, ey) = xy.last()
            // Zielflagge: Stab und kariertes Fähnchen
            p.color = WHITE; g.c.drawRect(ex - 2f, ey - 40f, ex + 2f, ey, p)
            val dir = if (ex + 32f > r) -1f else 1f   // am rechten Rand Fähnchen nach links
            for (i in 0..2) for (j in 0..1) {
                p.color = if ((i + j) % 2 == 0) WHITE else 0xFF07090C.toInt()
                val x0 = ex + dir * (2f + i * 9f)
                g.c.drawRect(minOf(x0, x0 + dir * 9f), ey - 40f + j * 9f, maxOf(x0, x0 + dir * 9f), ey - 31f + j * 9f, p)
            }
        }
    }

    // ---------- Overlays mit transparentem Hintergrund ----------

    /**
     * Statistik zum Drüberlegen über ein eigenes Foto oder Video (PNG mit Transparenz).
     * [dark] = schwarze Schrift für helle Fotos. Sticker ist eine eigene, kleinere Glas-Karte.
     */
    fun overlay(ctx: Context, d: OverlayData, style: OverlayStyle, dark: Boolean = false): Bitmap = when (style) {
        OverlayStyle.STACK -> overlayStack(ctx, d, dark)
        OverlayStyle.BAR -> overlayBar(ctx, d, dark)
        OverlayStyle.STICKER -> overlaySticker(ctx, d)
        OverlayStyle.CARD -> error("Karten zeichnet ShareReport")
    }

    private fun ink(dark: Boolean) = if (dark) 0xFF0B0D10.toInt() else WHITE
    private fun sub(dark: Boolean) = if (dark) 0xCC0B0D10.toInt() else 0xE6FFFFFF.toInt()
    private fun shade(dark: Boolean) = if (dark) 0x40FFFFFF else 0x8C000000.toInt()

    private fun overlayStack(ctx: Context, d: OverlayData, dark: Boolean): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c); g.shadow = shade(dark); g.steady = d.steady
        val cx = W / 2f; val fg = ink(dark); val lab = sub(dark)
        val hasRoute = (d.route?.size ?: 0) >= 2
        val rows = listOf(d.bigLabel.ifBlank { " " } to (d.big + " " + d.unit).trim()) + d.stats
        val block = 90f + (if (hasRoute) 420f else 0f) + rows.size * 230f + 150f
        var y = (H - block - (if (d.badge != null) 100f else 0f)) / 2f
        d.badge?.let { g.pill("★ $it", cx, y, 34f, if (dark) 0x33000000 else (d.accent and 0x00FFFFFF) or 0xCC000000.toInt(), if (dark) fg else 0xFF06080B.toInt(), center = true, maxW = W - 160f); y += 100f }
        g.text(d.kicker, cx, y + 40f, 32f, if (dark) fg else d.accent, g.semi, 0.14f, Paint.Align.CENTER, maxW = W - 120f)
        y += 90f
        if (hasRoute) { drawRoute(g, d.route!!, cx - 260f, y, cx + 260f, y + 360f, if (dark) fg else d.accent, d.routeMarkers, d.way); y += 420f }
        rows.forEach { (l, v) ->
            g.text(l.uppercase(), cx, y + 44f, 36f, lab, g.semi, 0.16f, Paint.Align.CENTER)
            g.text(v, cx, y + 180f, 140f, fg, align = Paint.Align.CENTER, maxW = W - 120f)
            y += 230f
        }
        overlayBrand(g, cx, y + 70f, dark, center = true)
        return bmp
    }

    private fun overlayBar(ctx: Context, d: OverlayData, dark: Boolean): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c); g.shadow = shade(dark); g.steady = d.steady
        val l = 76f; val r = W - 76f; val fg = ink(dark); val lab = sub(dark)
        val base = H - 150f
        // Unten: drei Werte nebeneinander
        val colW = (r - l) / 3
        d.stats.take(3).forEachIndexed { i, (k, v) ->
            val x = l + i * colW
            g.text(k.uppercase(), x, base - 96f, 30f, lab, g.semi, 0.14f, maxW = colW - 20f)
            g.text(v, x, base, 84f, fg, maxW = colW - 20f)
        }
        // Darüber: große Zahl, rechts daneben die Strecke
        val bigBase = base - 190f
        val bw = g.text(d.big, l - 6f, bigBase, 260f, fg)
        val uw = g.text(d.unit, l + bw + 14f, bigBase, 80f, if (dark) fg else d.accent, g.semi)
        d.route?.takeIf { it.size >= 2 }?.let { pts ->
            val left = l + bw + uw + 60f
            if (r - left >= 180f) drawRoute(g, pts, left, bigBase - 230f, r, bigBase + 10f, if (dark) fg else d.accent, d.routeMarkers, d.way)
        }
        var y = bigBase - 250f
        d.title?.let { g.text(it, l, y, 56f, fg, g.semi, maxW = r - l); y -= 70f }
        g.text(d.kicker, l, y, 32f, lab, g.semi, 0.12f, maxW = r - l)
        d.badge?.let { g.pill("★ $it", l, y - 110f, 34f, if (dark) 0x33000000 else (d.accent and 0x00FFFFFF) or 0xCC000000.toInt(), if (dark) fg else 0xFF06080B.toInt(), maxW = r - l) }
        overlayBrand(g, l, H - 70f, dark, center = false)
        return bmp
    }

    /** Kleine Karte mit halbdurchsichtigem dunklem Glas – auf jedem Foto lesbar. Nur so groß wie nötig. */
    private fun overlaySticker(ctx: Context, d: OverlayData): Bitmap {
        val w = 1000; val hasRoute = (d.route?.size ?: 0) >= 2
        val h = if (d.badge != null) 650 else 560
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val g = Pen(ctx, c)
        // Getöntes Glas mit Glanz und Lichtkante – das Foto dahinter bleibt sichtbar, die Schrift lesbar
        g.glass(0f, 0f, w.toFloat(), h.toFloat(), 64f,
            LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), (d.accent and 0x00FFFFFF) or 0x38000000, 0x1AFFFFFF, Shader.TileMode.CLAMP), base = 0x470B0D10)
        g.shadow = 0x8C000000.toInt(); g.steady = d.steady
        val l = 60f; val r = w - 60f
        g.logo(l, 44f, 56f)
        g.text(d.kicker, l + 72f, 86f, 30f, d.accent, g.semi, 0.12f, maxW = r - l - 72f)
        val bw = g.text(d.big, l - 4f, 300f, 200f)
        g.text(d.unit, l + bw + 12f, 300f, 64f, d.accent, g.semi)
        if (hasRoute) drawRoute(g, d.route!!, w - 380f, 110f, r, 320f, d.accent, d.routeMarkers, d.way)
        val colW = (r - l) / 3
        d.stats.take(3).forEachIndexed { i, (k, v) ->
            val x = l + i * colW
            g.text(k.uppercase(), x, 410f, 26f, GREY, g.semi, 0.12f, maxW = colW - 16f)
            g.text(v, x, 488f, 66f, maxW = colW - 16f)
        }
        d.badge?.let { g.pill("★ $it", l, 540f, 32f, (d.accent and 0x00FFFFFF) or 0x40000000, d.accent, maxW = r - l) }
        return bmp
    }

    private fun overlayBrand(g: Pen, x: Float, y: Float, dark: Boolean, center: Boolean) {
        val fg = ink(dark)
        val tw = g.measure("atmeo", 44f)
        val start = if (center) x - (52f + 12f + tw) / 2 else x
        g.logo(start, y - 46f, 52f, mono = dark, monoColor = fg)
        g.text("atmeo", start + 64f, y, 44f, fg)
    }

    private fun wrap(text: String, g: Pen, size: Float, max: Float): List<String> {
        val lines = mutableListOf<String>(); var cur = ""
        text.split(" ").forEach { w ->
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (g.measure(t, size, g.semi) <= max) cur = t else { if (cur.isNotEmpty()) lines += cur; cur = w }
        }
        if (cur.isNotEmpty()) lines += cur
        return lines
    }

    /** true, wenn das Bild durchsichtige Stellen hat (Overlay) – dann PNG, sonst JPEG. Prüft ein grobes Raster. */
    fun hasAlpha(b: Bitmap): Boolean {
        if (!b.hasAlpha()) return false
        val step = (minOf(b.width, b.height) / 40).coerceAtLeast(1)
        var y = 0
        while (y < b.height) { var x = 0; while (x < b.width) { if ((b.getPixel(x, y) ushr 24) < 250) return true; x += step }; y += step }
        return false
    }

    // ---------- Rennergebnis und Countdown ----------

    fun raceResultOverlay(r: Analysis.RaceResult, event: String, year: Int, stats: List<Pair<String, String>>) = OverlayData(
        kicker = "$event · $year".uppercase(), title = r.name, big = r.finish ?: "–", unit = "", bigLabel = t("Endzeit", "Finish"),
        stats = stats, accent = 0xFFFFC53D.toInt(),
    )

    fun countdownOverlay(race: String, date: java.time.LocalDate, days: Long, stats: List<Pair<String, String>>) = OverlayData(
        kicker = t("COUNTDOWN · ", "COUNTDOWN · ") + race.uppercase(), title = race, big = days.toString(),
        unit = if (days == 1L) t("Tag", "day") else t("Tage", "days"), bigLabel = t("bis zum Rennen", "to race day"), stats = stats, accent = GREEN,
    )

    /** Galerie-Speichern geht ohne Berechtigung erst ab Android 10. */
    val canSave: Boolean get() = android.os.Build.VERSION.SDK_INT >= 29

    /** Legt das Bild als PNG (mit Transparenz) unter Bilder/atmeo ab. */
    fun saveToGallery(ctx: Context, bmp: Bitmap): Boolean {
        if (!canSave) return false
        val r = ctx.contentResolver
        val jpg = !hasAlpha(bmp)
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "atmeo-${System.currentTimeMillis()}." + if (jpg) "jpg" else "png")
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, if (jpg) "image/jpeg" else "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/atmeo")
            put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = r.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return runCatching {
            r.openOutputStream(uri)!!.use { if (jpg) bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) else bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            r.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            true
        }.getOrElse { r.delete(uri, null, null); false }
    }

    /** Mehrere Bilder auf einmal teilen (Karussell, z. B. für Instagram). */
    fun shareMany(ctx: Context, bmps: List<Bitmap>, text: String? = null) {
        if (bmps.size == 1) return share(ctx, bmps[0], text)
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val uris = ArrayList<android.net.Uri>()
        bmps.forEachIndexed { i, b ->
            val f = File(dir, "atmeo-${i + 1}.jpg")
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            uris += FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)
        }
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .apply { text?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_TEXT, it) } }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, t("Teilen", "Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Speichert das Bild und öffnet den Android-Teilen-Dialog. */
    fun share(ctx: Context, bmp: Bitmap, text: String? = null) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val jpg = !hasAlpha(bmp)
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, if (jpg) "atmeo.jpg" else "atmeo.png")
        f.outputStream().use { if (jpg) bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) else bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f)
        val send = Intent(Intent.ACTION_SEND).setType(if (jpg) "image/jpeg" else "image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .apply { text?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_TEXT, it) } }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, t("Teilen", "Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Ziel für das fertige Video; ein eigener Ordner, damit geteilte Bilder es nicht wegräumen. */
    fun videoFile(ctx: Context): File = File(ctx.cacheDir, "share/film").apply { mkdirs(); listFiles()?.forEach { it.delete() } }.let { File(it, "atmeo.mp4") }

    fun shareVideo(ctx: Context, f: File, text: String? = null) {
        val send = Intent(Intent.ACTION_SEND).setType("video/mp4")
            .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, ctx.packageName + ".share", f))
            .apply { text?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_TEXT, it) } }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, t("Teilen", "Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Legt das Video unter Filme/atmeo ab. */
    fun saveVideo(ctx: Context, f: File): Boolean {
        if (!canSave) return false
        val r = ctx.contentResolver; val store = android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val uri = r.insert(store, android.content.ContentValues().apply {
            put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, "atmeo-${System.currentTimeMillis()}.mp4")
            put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, "Movies/atmeo")
            put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
        }) ?: return false
        return runCatching {
            r.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
            r.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            true
        }.getOrElse { r.delete(uri, null, null); false }
    }
}
