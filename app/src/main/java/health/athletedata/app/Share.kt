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
    /** Leistungsverlauf in Watt, gleichmäßig über [powerSec] Sekunden verteilt; null/leer = kein Graph. */
    val power: List<Double>? = null,
    val powerSec: Int = 0,
    /** FTP für die Zonenfarben im Leistungsgraphen. */
    val ftp: Double? = null,
    /** Laufen: Tempo in km/h (null = kein Wert, unter 3 = Pause) und Puls je Wert, gleichmäßig über [paceSec] Sekunden. */
    val speed: List<Double?>? = null,
    val speedHr: List<Double?>? = null,
    val paceSec: Int = 0,
    /** Obergrenzen der Laufpuls-Zonen Z1–Z4 in bpm; färben den Pace-Graphen. null = einfarbig. */
    val hrBounds: List<Double>? = null,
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
)

/** Stil der Wochen-Zusammenfassung. */
enum class WeekStyle(private val de: String, private val en: String) {
    DASHBOARD("Dashboard", "Dashboard"), POSTER("Poster", "Poster"), COMPACT("Kompakt", "Compact");
    val title: String get() = t(de, en)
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

/** Zeichnet die Teilen-Karten im Story-Format (1080 × 1920) und teilt sie. */
object Share {
    const val W = 1080
    const val H = 1920

    val sportColors = mapOf(
        "ride" to 0xFF1ED67A.toInt(), "run" to 0xFFFF8A3D.toInt(), "swim" to 0xFF3FC1E8.toInt(),
        "strength" to 0xFFB07CFF.toInt(), "other" to 0xFF8B929C.toInt(),
    )
    val sportNames get() = mapOf("ride" to t("Rad", "Bike"), "run" to t("Laufen", "Run"), "swim" to t("Schwimmen", "Swim"), "strength" to t("Kraft", "Strength"), "other" to t("Sonstiges", "Other"))
    private val emojis = mapOf("ride" to "🚴", "run" to "🏃", "swim" to "🏊", "strength" to "🏋️")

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
        /** Liquid Glass: unscharfe Kopie des Hintergrunds – Kacheln zeigen sie wie Milchglas. null = flache Kacheln. */
        var glassSrc: Bitmap? = null

        fun text(s: String, x: Float, y: Float, size: Float, color: Int = WHITE, font: Typeface = bold,
                 spacing: Float = 0f, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f): Float {
            p.reset(); p.isAntiAlias = true
            if (shadow != 0) p.setShadowLayer(size * 0.06f + 4f, 0f, size * 0.02f + 1f, shadow)
            p.typeface = font; p.textSize = size; p.color = color; p.letterSpacing = spacing; p.textAlign = align
            var t = s
            if (maxW > 0) while (t.length > 1 && p.measureText(t) > maxW) t = t.dropLast(2) + "…"
            c.drawText(t, x, y, p)
            return p.measureText(t)
        }

        fun measure(s: String, size: Float, font: Typeface = bold, spacing: Float = 0f): Float {
            p.reset(); p.typeface = font; p.textSize = size; p.letterSpacing = spacing; return p.measureText(s)
        }

        fun tile(l: Float, t: Float, r: Float, b: Float, fill: Int = 0x10FFFFFF, stroke: Int = 0x16FFFFFF, shader: Shader? = null) {
            glassSrc?.let { glass(l, t, r, b, 44f, it, shader); return }
            p.reset(); p.isAntiAlias = true
            if (shader != null) p.shader = shader else p.color = fill
            c.drawRoundRect(RectF(l, t, r, b), 36f, 36f, p)
            p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = stroke
            c.drawRoundRect(RectF(l, t, r, b), 36f, 36f, p)
            p.style = Paint.Style.FILL
        }

        /**
         * Glas-Kachel: weicher Schatten, darunter liegender Hintergrund unscharf durchscheinend,
         * heller Glanz oben und eine Lichtkante, die oben links hell und unten rechts schwach leuchtet.
         * Ohne [src] (transparente Sticker) nur getöntes Glas.
         */
        fun glass(l: Float, t: Float, r: Float, b: Float, radius: Float, src: Bitmap?, tint: Shader? = null, base: Int = 0x14FFFFFF) {
            val rect = RectF(l, t, r, b)
            val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
            // Schatten
            p.reset(); p.isAntiAlias = true; p.color = 0xFF000000.toInt()
            p.setShadowLayer(48f, 0f, 22f, 0x73000000)
            if (src != null) c.drawRoundRect(rect, radius, radius, p)
            p.clearShadowLayer()
            c.save(); c.clipPath(clip)
            if (src != null) { p.reset(); p.isFilterBitmap = true; c.drawBitmap(src, 0f, 0f, p) }
            p.reset(); p.isAntiAlias = true
            if (tint != null) { p.shader = tint; c.drawRect(rect, p); p.shader = null }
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

    /** Liquid-Glass-Hintergrund: dunkel mit großen, weichen Farbflächen (Sportfarbe, Blau, Violett). */
    private fun glassBackdrop(g: Pen, accent: Int) {
        g.c.drawColor(0xFF05070A.toInt())
        fun blob(cx: Float, cy: Float, r: Float, color: Int, alpha: Int) = g.radial(cx, cy, r, (color and 0x00FFFFFF) or (alpha shl 24))
        blob(W * 0.15f, H * 0.12f, W * 0.95f, accent, 0xB0)
        blob(W * 0.95f, H * 0.42f, W * 0.8f, 0xFF3D6BFF.toInt(), 0x90)
        blob(W * 0.10f, H * 0.78f, W * 0.85f, 0xFF9B4DFF.toInt(), 0x80)
        blob(W * 0.85f, H * 0.98f, W * 0.7f, accent, 0x70)
    }

    /** Stark weichgezeichnete Kopie (verkleinern und wieder vergrößern – schnell und ohne RenderScript). */
    private fun blurred(src: Bitmap): Bitmap {
        val small = Bitmap.createScaledBitmap(src, src.width / 40, src.height / 40, true)
        val mid = Bitmap.createScaledBitmap(small, src.width / 10, src.height / 10, true)
        return Bitmap.createScaledBitmap(mid, src.width, src.height, true).also { small.recycle(); mid.recycle() }
    }

    /** Hintergrund für Glas-Karten zeichnen und die Kacheln auf Glas umstellen. */
    private fun startGlass(g: Pen, bmp: Bitmap, accent: Int) {
        glassBackdrop(g, accent)
        g.glassSrc = blurred(bmp)
    }

    /** Neue Karten im Liquid-Glass-Stil; false = bisheriger flacher Stil. */
    var glassStyle = true

    private fun canvas(): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        return b to Canvas(b)
    }

    private fun countdown(w: WeekShare) =
        if (w.daysToRace != null && w.raceName != null) t("noch ${w.daysToRace} Tage bis ${w.raceName}", "${w.daysToRace} days to ${w.raceName}") else t("getrackt mit atmeo", "tracked with atmeo")

    // ---------- Woche: Abzeichen und Vergleich ----------

    /** Abzeichen als Reihe von Plaketten (bricht in eine zweite Zeile um); gibt die Unterkante zurück. */
    private fun badgeRow(g: Pen, badges: List<String>, l: Float, r: Float, top: Float, size: Float = 32f, rows: Int = 2): Float {
        if (badges.isEmpty()) return top
        var x = l; var y = top; var row = 1
        val h = size * 1.9f
        for (b in badges) {
            val s = "★ $b"
            val w = g.measure(s, size, g.semi) + size * 1.4f
            if (x > l && x + w > r) { if (row >= rows) break; row++; x = l; y += h + 14f }
            x += g.pill(s, x, y, size, 0x33FFC53D, 0xFFFFD873.toInt(), maxW = r - l) + 14f
        }
        return y + h
    }

    /** Vorwochen-Vergleich als Plakette (grün bei mehr, grau bei weniger). */
    private fun deltaPill(g: Pen, w: WeekShare, x: Float, top: Float, size: Float, right: Boolean = false): Float {
        val d = w.delta ?: return 0f
        val up = d.startsWith("+")
        val pw = g.measure(d, size, g.semi) + size * 1.4f
        return g.pill(d, if (right) x - pw else x, top, size, if (up) 0x331ED67A else 0x22FFFFFF, if (up) 0xFF5CF0A6.toInt() else 0xFFCFD6DD.toInt())
    }

    // ---------- Woche: Dashboard ----------

    fun weekDashboard(ctx: Context, w: WeekShare): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        if (glassStyle) startGlass(g, bmp, GREEN) else {
            c.drawColor(0xFF06080B.toInt())
            g.radial(W * 0.85f, 0f, W * 1.1f, 0x991D6B4A.toInt())
            g.radial(0f, H.toFloat(), W * 1.0f, 0x991B3A6B.toInt())
        }
        if (!glassStyle) g.logo(W - 300f, 520f, 760f, alpha = 18, mono = true)

        val l = 76f; val r = W - 76f
        g.brand(l, 136f)
        g.text(t("MEINE WOCHE", "MY WEEK") + " · ${w.range}", l, 236f, 34f, GREY, g.semi, 0.15f)
        deltaPill(g, w, r, 92f, 32f, right = true)
        val hw = g.text(hm(w.hours * 60), l - 6f, 520f, 300f)
        g.text("h", l + hw + 14f, 510f, 90f, GREEN)
        g.text(t("${w.sessions} Einheiten", "${w.sessions} sessions") + (w.daysToRace?.let { t(" · noch $it Tage bis ${w.raceName ?: "zum Rennen"} 🏁", " · $it days to ${w.raceName ?: "race day"} 🏁") } ?: ""),
            l, 600f, 42f, 0xFFCFD6DD.toInt(), g.semi, maxW = r - l)

        // Tag für Tag
        var top = 650f
        g.tile(l, top, r, top + 320f)
        g.text(t("TAG FÜR TAG", "DAY BY DAY"), l + 36f, top + 58f, 28f, GREY, g.semi, 0.15f)
        val maxMin = w.days.maxOf { it.second.values.sum() }.coerceAtLeast(30.0)
        val colW = (r - l - 72f) / 7f
        val base = top + 250f; val maxH = 160f
        w.days.forEachIndexed { i, (name, m) ->
            val cx = l + 36f + colW * i + colW / 2; val bw = colW * 0.62f
            val total = m.values.sum()
            if (total <= 0) g.round(cx - bw / 2, base - 14f, cx + bw / 2, base, 0xFF2A2F37.toInt(), 7f)
            else {
                var y = base
                listOf("ride", "run", "swim", "strength", "other").forEach { k ->
                    val v = m[k] ?: return@forEach
                    val h = (v / maxMin * maxH).toFloat().coerceAtLeast(10f)
                    g.round(cx - bw / 2, y - h, cx + bw / 2, y, sportColors.getValue(k), 14f)
                    y -= h + 4f
                }
            }
            g.text(name, cx, base + 48f, 28f, if (total > 0) WHITE else GREY, g.semi, align = Paint.Align.CENTER)
        }

        // Sportarten-Ring und Plan-Kugel
        top += 344f
        val mid = (l + r) / 2
        g.tile(l, top, mid - 12f, top + 220f)
        g.tile(mid + 12f, top, r, top + 220f)
        val totalH = w.sports.sumOf { it.second }.coerceAtLeast(0.01)
        val ring = RectF(l + 30f, top + 46f, l + 158f, top + 174f)
        g.p.reset(); g.p.isAntiAlias = true; g.p.style = Paint.Style.STROKE; g.p.strokeWidth = 22f
        g.p.color = 0xFF2A2F37.toInt(); c.drawOval(ring, g.p)
        var ang = -90f
        w.sports.forEach { (k, h) ->
            val sw = (h / totalH * 360).toFloat()
            g.p.color = sportColors.getValue(k); c.drawArc(ring, ang, (sw - 3f).coerceAtLeast(1f), false, g.p); ang += sw
        }
        g.p.style = Paint.Style.FILL
        g.text(t("SPORTARTEN", "SPORTS"), l + 186f, top + 60f, 26f, GREY, g.semi, 0.12f)
        w.sports.take(3).forEachIndexed { i, (k, h) ->
            val y = top + 106f + i * 38f
            g.round(l + 186f, y - 18f, l + 202f, y - 2f, sportColors.getValue(k), 8f)
            g.text("${sportNames[k]} ${hm(h * 60)}", l + 214f, y, 30f, WHITE, g.semi, maxW = mid - l - 240f)
        }
        // Plan als Kugel
        val ox = mid + 102f; val oy = top + 110f; val or = 74f
        drawOrb(g, ox, oy, or, ((w.planPct ?: 0) / 100f), 0xFFFF8A3D.toInt())
        g.text(w.planPct?.let { "$it%" } ?: "–", ox, oy + 16f, 46f, WHITE, align = Paint.Align.CENTER)
        g.text("PLAN", mid + 200f, top + 92f, 26f, GREY, g.semi, 0.12f)
        g.text(if (w.planTotal != null) t("${w.planDone} von ${w.planTotal}", "${w.planDone} of ${w.planTotal}") else t("kein Plan", "no plan"), mid + 200f, top + 152f, 58f)

        // Highlight
        top += 244f
        if (w.highlightLabel != null && w.highlightKm != null) {
            g.tile(l, top, r, top + 150f, shader = LinearGradient(l, 0f, r, 0f, 0x3A1ED67A, 0x0A1ED67A, Shader.TileMode.CLAMP))
            g.text("🏅", l + 34f, top + 104f, 74f, font = Typeface.DEFAULT)
            g.text("HIGHLIGHT", l + 140f, top + 56f, 26f, GREY, g.semi, 0.12f)
            g.text("${w.highlightLabel} · ${hlDist(w)}", l + 140f, top + 116f, 58f, maxW = r - l - 170f)
            top += 174f
        }

        // Schlaf und Fitness
        g.tile(l, top, mid - 12f, top + 176f)
        g.tile(mid + 12f, top, r, top + 176f)
        g.text(t("Ø SCHLAF", "AVG SLEEP"), l + 32f, top + 56f, 26f, GREY, g.semi, 0.12f)
        g.text(w.sleepAvgMin?.let { hm(it) + " h" } ?: "–", l + 32f, top + 136f, 68f)
        g.text("FITNESS", mid + 44f, top + 56f, 26f, GREY, g.semi, 0.12f)
        val fw = g.text(w.ctl?.let { Math.round(it).toString() } ?: "–", mid + 44f, top + 136f, 68f)
        val up = (w.ramp ?: 0.0) >= 0
        val sx = mid + 70f + fw; val sw2 = r - 40f - sx
        val spark = Path().apply {
            val y0 = top + (if (up) 140f else 80f); val y1 = top + (if (up) 80f else 140f)
            moveTo(sx, y0); cubicTo(sx + sw2 * 0.35f, y0, sx + sw2 * 0.55f, (y0 + y1) / 2, sx + sw2, y1)
        }
        g.p.reset(); g.p.isAntiAlias = true; g.p.style = Paint.Style.STROKE; g.p.strokeWidth = 6f; g.p.strokeCap = Paint.Cap.ROUND
        g.p.color = if (up) 0xFF3D8BFF.toInt() else 0xFFFFC53D.toInt(); c.drawPath(spark, g.p)
        g.p.style = Paint.Style.FILL; c.drawCircle(sx + sw2, top + (if (up) 80f else 140f), 9f, g.p)
        badgeRow(g, w.badges, l, r, top + 206f, rows = if (top + 206f + 150f < H - 110f) 2 else 1)

        g.text(countdown(w), l, H - 56f, 32f, 0xFF7D8590.toInt(), g.semi, 0.04f)
        g.text("atmeo", r, H - 56f, 32f, 0xFF7D8590.toInt(), g.semi, 0.06f, Paint.Align.RIGHT)
        return bmp
    }

    /** Sprudelnde Kugel wie in der App. */
    private fun drawOrb(g: Pen, cx: Float, cy: Float, r: Float, fraction: Float, color: Int) {
        val c = g.c; val p = g.p
        p.reset(); p.isAntiAlias = true; p.color = 0xFF12151A.toInt(); c.drawCircle(cx, cy, r, p)
        c.save(); c.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
        val top = cy + r - 2 * r * fraction.coerceIn(0f, 1f)
        val wave = Path().apply {
            moveTo(cx - r, cy + r); var x = cx - r
            while (x <= cx + r) { lineTo(x, top + r * 0.06f * kotlin.math.sin((x - cx) / r * 2.6f)); x += 3f }
            lineTo(cx + r, cy + r); close()
        }
        p.shader = LinearGradient(0f, top, 0f, cy + r, color or 0x00303030, color, Shader.TileMode.CLAMP)
        c.drawPath(wave, p); p.shader = null
        p.color = 0x88FFFFFF.toInt()
        listOf(0.3f to 0.75f, 0.55f to 0.85f, 0.7f to 0.7f).forEach { (bx, by) ->
            val y = cy - r + 2 * r * by
            if (y > top + 8f) c.drawCircle(cx - r + 2 * r * bx, y, r * 0.05f, p)
        }
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = (color and 0x00FFFFFF) or 0x99000000.toInt()
        c.drawCircle(cx, cy, r - 2f, p); p.style = Paint.Style.FILL
    }

    // ---------- Woche: Poster ----------

    fun weekPoster(ctx: Context, w: WeekShare): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        g.p.shader = LinearGradient(0f, 0f, W * 0.6f, H.toFloat(), intArrayOf(0xFF0F2A1F.toInt(), 0xFF06080B.toInt(), 0xFF0B1A33.toInt()),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), g.p); g.p.shader = null

        // Band in den drei Disziplin-Farben
        val band = LinearGradient(0f, 0f, W.toFloat(), 0f, intArrayOf(0xFF3FC1E8.toInt(), GREEN, 0xFFFF8A3D.toInt()), null, Shader.TileMode.CLAMP)
        listOf(0f to 20f, 50f to 4f).forEach { (dy, sw) ->
            g.p.reset(); g.p.isAntiAlias = true; g.p.style = Paint.Style.STROKE; g.p.strokeWidth = sw; g.p.shader = band
            g.p.alpha = if (sw > 10) 230 else 90
            c.drawPath(Path().apply {
                moveTo(-40f, 1040f + dy); cubicTo(240f, 880f + dy, 400f, 1200f + dy, 660f, 1000f + dy)
                cubicTo(860f, 850f + dy, 1000f, 900f + dy, 1120f, 940f + dy)
            }, g.p)
        }
        g.p.reset()

        val l = 80f; val r = W - 80f
        g.text(t("atmeo · WOCHE ${w.weekNo}", "atmeo · WEEK ${w.weekNo}"), l, 190f, 34f, GREEN, g.semi, 0.15f)
        deltaPill(g, w, r, 150f, 30f, right = true)
        w.motto.split("\n").forEachIndexed { i, line -> g.text(line, l, 400f + i * 170f, 196f, maxW = r - l) }
        val stats = listOf(hm(w.hours * 60) to t("TRAINING", "TRAINING"), w.sessions.toString() to t("EINHEITEN", "SESSIONS"), (w.ctl?.let { Math.round(it).toString() } ?: "–") to t("FITNESS", "FITNESS"))
        var x = l
        stats.forEach { (v, lab) ->
            val vw = g.text(v, x, 790f, 128f)
            g.text(lab, x, 840f, 28f, GREY, g.semi, 0.15f)
            x += maxOf(vw, g.measure(lab, 28f, g.semi, 0.15f)) + 60f
        }

        val hlSport = w.highlightSport
        if (w.highlightKm != null && hlSport != null) {
            g.text("${emojis[hlSport] ?: ""} ${w.highlightLabel?.uppercase()}", l, 1290f, 32f, GREY, g.semi, 0.12f)
            val kw = g.text(f1(w.highlightKm), l - 4f, 1520f, 250f, sportColors.getValue(hlSport))
            g.text("km", l + kw + 16f, 1510f, 84f)
        } else {
            g.text(t("TRAININGSZEIT", "TRAINING TIME"), l, 1290f, 32f, GREY, g.semi, 0.12f)
            val kw = g.text(hm(w.hours * 60), l - 4f, 1520f, 250f, GREEN)
            g.text("h", l + kw + 16f, 1510f, 84f)
        }
        // Sportarten-Balken
        val total = w.sports.sumOf { it.second }.coerceAtLeast(0.01)
        var bx = l; val gap = 14f; val avail = r - l - gap * (w.sports.size - 1).coerceAtLeast(0)
        w.sports.forEach { (k, h) ->
            val bw = (h / total * avail).toFloat().coerceAtLeast(24f)
            g.round(bx, 1572f, bx + bw, 1600f, sportColors.getValue(k)); bx += bw + gap
        }
        val legend = w.sports.joinToString(" · ") { "${sportNames[it.first]} ${hm(it.second * 60)}" }
        g.text(legend, l, 1656f, 32f, GREY, g.semi, maxW = r - l)
        badgeRow(g, w.badges, l, r, 1696f, 30f, rows = 1)

        g.logo(l, H - 112f, 56f)
        g.text(countdown(w) + t(" · getrackt mit atmeo", " · tracked with atmeo"), l + 74f, H - 70f, 32f, GREY, g.semi, maxW = r - l - 74f)
        return bmp
    }

    // ---------- Woche: Kompakt ----------

    fun weekCompact(ctx: Context, w: WeekShare): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        c.drawColor(0xFF000000.toInt())
        g.p.shader = LinearGradient(0f, 0f, W.toFloat(), H * 0.7f, 0x8C1ED67A.toInt(), 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), g.p); g.p.shader = null
        val l = 84f; val r = W - 84f
        g.brand(l, 200f)
        g.text(t("DEINE WOCHE", "YOUR WEEK") + " · ${w.range}", l, 290f, 40f, GREY, g.semi, 0.08f)
        val hw = g.text(hm(w.hours * 60), l - 8f, 640f, 320f)
        g.text("h", l + hw + 18f, 640f, 90f, GREEN, g.semi)
        g.text(t("Trainingszeit diese Woche", "Training time this week"), l, 760f, 64f, WHITE, g.semi)
        deltaPill(g, w, r, 236f, 34f, right = true)
        val stats = buildList {
            add(t("EINHEITEN", "SESSIONS") to w.sessions.toString())
            if (w.highlightLabel != null && w.highlightKm != null) add(w.highlightLabel.uppercase() to hlDist(w))
            if (w.planPct != null) add(t("PLAN ERFÜLLT", "PLAN DONE") to "${w.planPct} %")
            w.sleepAvgMin?.let { add(t("Ø SCHLAF", "AVG SLEEP") to hm(it) + " h") }
            w.ctl?.let { add(t("FITNESS", "FITNESS") to "${Math.round(it)} CTL") }
            w.sports.firstOrNull()?.let { add((sportNames[it.first] ?: "").uppercase() to hm(it.second * 60) + " h") }
        }.take(6)
        val colW = (r - l - 30f) / 2
        stats.forEachIndexed { i, (lab, v) ->
            val x = l + (i % 2) * (colW + 30f); val y = 880f + (i / 2) * 190f
            g.tile(x, y, x + colW, y + 160f, fill = 0xFF121418.toInt(), stroke = 0x00000000)
            g.text(lab, x + 32f, y + 56f, 32f, GREY, g.semi, 0.08f, maxW = colW - 50f)
            g.text(v, x + 32f, y + 128f, 66f, maxW = colW - 50f)
        }
        badgeRow(g, w.badges, l, r, 880f + ((stats.size + 1) / 2) * 190f + 10f, 34f)
        g.round(l, H - 230f, l + 90f, H - 222f, GREEN, 4f)
        g.text(countdown(w), l, H - 160f, 38f, GREY, g.semi, 0.04f)
        g.text(t("getrackt mit atmeo", "tracked with atmeo"), l, H - 108f, 32f, 0xFF6B7280.toInt(), g.semi)
        return bmp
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

    fun week(ctx: Context, w: WeekShare, style: WeekStyle) = when (style) {
        WeekStyle.DASHBOARD -> weekDashboard(ctx, w)
        WeekStyle.POSTER -> weekPoster(ctx, w)
        WeekStyle.COMPACT -> weekCompact(ctx, w)
    }

    // ---------- Jahr ----------

    /** Highlight-Distanz: Schwimmen in Metern. */
    internal fun hlDist(w: WeekShare) = w.highlightKm?.let { if (w.highlightSport == "swim") Units.meters(it) else "${f1(it)} km" } ?: ""

    private fun int(v: Double) = String.format(I18n.locale, "%,d", Math.round(v))

    fun yearDashboard(ctx: Context, y: YearShare): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        c.drawColor(0xFF06080B.toInt())
        g.radial(W * 0.85f, 0f, W * 1.1f, 0x991D6B4A.toInt())
        g.radial(0f, H.toFloat(), W * 1.0f, 0x991B3A6B.toInt())
        val l = 76f; val r = W - 76f
        g.brand(l, 136f)
        g.text(t("MEIN JAHR · ${y.year}", "MY YEAR · ${y.year}"), l, 236f, 34f, GREY, g.semi, 0.15f)
        val hw = g.text(int(y.hours), l - 6f, 500f, 280f)
        g.text("h", l + hw + 14f, 490f, 90f, GREEN)
        g.text(listOfNotNull(t("${y.sessions} Einheiten", "${y.sessions} sessions"), y.totalKm.takeIf { it > 0 }?.let { "${int(it)} km" },
            y.hoursPerWeek?.let { t("${f1(it)} h pro Woche", "${f1(it)} h per week") }).joinToString(" · "), l, 580f, 42f, 0xFFCFD6DD.toInt(), g.semi, maxW = r - l)

        // Monat für Monat
        var top = 630f
        g.tile(l, top, r, top + 360f)
        g.text(t("MONAT FÜR MONAT", "MONTH BY MONTH"), l + 36f, top + 58f, 28f, GREY, g.semi, 0.15f)
        val maxH = y.months.maxOf { it.values.sum() }.coerceAtLeast(1.0)
        val colW = (r - l - 72f) / 12f
        val base = top + 300f; val barMax = 200f
        val letters = if (I18n.en) "JFMAMJJASOND" else "JFMAMJJASOND"
        y.months.forEachIndexed { i, m ->
            val cx = l + 36f + colW * i + colW / 2; val bw = colW * 0.66f
            var yy = base
            if (m.values.sum() <= 0) g.round(cx - bw / 2, base - 8f, cx + bw / 2, base, 0xFF2A2F37.toInt(), 4f)
            listOf("ride", "swim", "run", "strength", "other").forEach { k ->
                val v = m[k] ?: return@forEach
                val h = (v / maxH * barMax).toFloat().coerceAtLeast(4f)
                g.round(cx - bw / 2, yy - h, cx + bw / 2, yy, sportColors.getValue(k), 6f)
                yy -= h + 3f
            }
            g.text(letters[i].toString(), cx, base + 40f, 26f, GREY, g.semi, align = Paint.Align.CENTER)
        }

        // Sportarten und Fitness
        top += 384f
        val mid = (l + r) / 2
        g.tile(l, top, mid - 12f, top + 260f)
        g.tile(mid + 12f, top, r, top + 260f)
        g.text(t("SPORTARTEN", "SPORTS"), l + 32f, top + 58f, 26f, GREY, g.semi, 0.12f)
        y.sports.take(4).forEachIndexed { i, (k, h) ->
            val yy = top + 110f + i * 40f
            g.round(l + 32f, yy - 18f, l + 48f, yy - 2f, sportColors.getValue(k), 8f)
            g.text("${sportNames[k]} ${int(h)} h", l + 62f, yy, 32f, WHITE, g.semi, maxW = mid - l - 90f)
        }
        g.text("FITNESS", mid + 44f, top + 58f, 26f, GREY, g.semi, 0.12f)
        if (y.ctlStart != null && y.ctlEnd != null) {
            g.text("${Math.round(y.ctlStart)} → ${Math.round(y.ctlEnd)}", mid + 44f, top + 140f, 64f)
            val up = y.ctlEnd >= y.ctlStart
            val sx = mid + 44f; val sw = r - 40f - sx
            val y0 = top + (if (up) 230f else 180f); val y1 = top + (if (up) 180f else 230f)
            g.p.reset(); g.p.isAntiAlias = true; g.p.style = Paint.Style.STROKE; g.p.strokeWidth = 6f; g.p.strokeCap = Paint.Cap.ROUND
            g.p.color = if (up) 0xFF3D8BFF.toInt() else 0xFFFFC53D.toInt()
            c.drawPath(Path().apply { moveTo(sx, y0); cubicTo(sx + sw * 0.35f, y0, sx + sw * 0.55f, (y0 + y1) / 2, sx + sw, y1) }, g.p)
            g.p.style = Paint.Style.FILL; c.drawCircle(sx + sw, y1, 9f, g.p)
        } else g.text("–", mid + 44f, top + 140f, 64f)

        // Längster Tag und stärkste Woche
        top += 284f
        g.tile(l, top, mid - 12f, top + 176f)
        g.tile(mid + 12f, top, r, top + 176f)
        g.text(t("LÄNGSTER TAG", "LONGEST DAY"), l + 32f, top + 56f, 26f, GREY, g.semi, 0.12f)
        val swimLong = y.longestSport == "swim"
        val lw = g.text(y.longestKm?.let { if (swimLong) Units.bigUnit(it, "swim").first else f1(it) } ?: "–", l + 32f, top + 136f, 68f)
        y.longestSport?.let { val u = if (swimLong) "m" else "km"; g.text("$u ${sportNames[it]}", l + 44f + lw, top + 136f, 32f, GREY, g.semi, maxW = mid - l - lw - 70f) }
        g.text(t("STÄRKSTE WOCHE", "BIGGEST WEEK"), mid + 44f, top + 56f, 26f, GREY, g.semi, 0.12f)
        val bw = g.text(y.bestWeekHours?.let { f1(it) } ?: "–", mid + 44f, top + 136f, 68f)
        g.text("h", mid + 56f + bw, top + 136f, 32f, GREY, g.semi)

        // Erholung
        if (y.sleepAvgMin != null) {
            top += 200f
            g.tile(l, top, r, top + 176f)
            g.text(t("ERHOLUNG", "RECOVERY"), l + 32f, top + 56f, 26f, GREY, g.semi, 0.12f)
            val sw = g.text(hm(y.sleepAvgMin) + " h", l + 32f, top + 136f, 68f)
            g.text(t("pro Nacht", "per night") + (y.hrvAvg?.let { " · HRV ${Math.round(it)} ms" } ?: ""), l + 56f + sw, top + 132f, 36f, GREY, g.semi, maxW = r - l - sw - 90f)
        }

        val foot = y.best20W?.let { t("Bestwert 20 min · ${Math.round(it)} W", "Best 20 min · ${Math.round(it)} W") } ?: t("getrackt mit atmeo", "tracked with atmeo")
        g.text(foot, l, H - 56f, 32f, 0xFF7D8590.toInt(), g.semi, 0.04f)
        g.text("atmeo", r, H - 56f, 32f, 0xFF7D8590.toInt(), g.semi, 0.06f, Paint.Align.RIGHT)
        return bmp
    }

    fun yearPoster(ctx: Context, y: YearShare): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        g.p.shader = LinearGradient(0f, 0f, W * 0.4f, H.toFloat(), intArrayOf(GREEN, 0xFF0F6B40.toInt(), 0xFF06080B.toInt()),
            floatArrayOf(0f, 0.38f, 0.75f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), g.p); g.p.shader = null
        val l = 80f; val r = W - 80f
        g.brand(l, 150f)
        g.text(t("MEIN JAHR ${y.year}", "MY YEAR ${y.year}"), l, 260f, 40f, 0xFFE6FFF1.toInt(), g.semi, 0.15f)
        g.text(int(y.hours), l - 12f, 760f, 470f)
        g.text(t("Stunden Sport", "hours of sport"), l, 870f, 90f)
        var top = 1000f
        y.km.sortedByDescending { it.second }.forEach { (k, v) ->
            g.round(l, top, r, top + 8f, sportColors.getValue(k), 4f)
            g.text(sportNames[k] ?: k, l, top + 80f, 58f)
            g.text(if (k == "swim") Units.meters(v) else "${int(v)} km", r, top + 80f, 58f, align = Paint.Align.RIGHT)
            top += 130f
        }
        if (y.totalKm > 0) g.text(t("Das sind ${f1(y.totalKm / 40075 * 100)} % einmal um die Erde.", "That's ${f1(y.totalKm / 40075 * 100)} % of the way around the Earth."),
            l, top + 40f, 44f, 0xFFDFE3E8.toInt(), g.semi, maxW = r - l)
        g.text(t("${y.sessions} Einheiten", "${y.sessions} sessions"), l, H - 70f, 32f, GREY, g.semi)
        g.text("atmeo", r, H - 70f, 32f, GREY, g.semi, 0.06f, Paint.Align.RIGHT)
        return bmp
    }

    fun yearCompact(ctx: Context, y: YearShare): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        c.drawColor(0xFF000000.toInt())
        g.p.shader = LinearGradient(0f, 0f, W.toFloat(), H * 0.7f, 0x8C1ED67A.toInt(), 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), g.p); g.p.shader = null
        val l = 84f; val r = W - 84f
        g.brand(l, 200f)
        g.text(t("MEIN JAHR · ${y.year}", "MY YEAR · ${y.year}"), l, 290f, 40f, GREY, g.semi, 0.08f)
        val stats = buildList {
            add(t("STUNDEN", "HOURS") to int(y.hours))
            add(t("EINHEITEN", "SESSIONS") to y.sessions.toString())
            if (y.totalKm > 0) add(t("KILOMETER", "KILOMETRES") to int(y.totalKm))
            if (y.longestKm != null) add(t("LÄNGSTER TAG", "LONGEST DAY") to (if (y.longestSport == "swim") Units.meters(y.longestKm) else "${f1(y.longestKm)} km"))
            y.bestWeekHours?.let { add(t("STÄRKSTE WOCHE", "BIGGEST WEEK") to "${f1(it)} h") }
            if (y.ctlStart != null && y.ctlEnd != null) add("FITNESS" to (if (y.ctlEnd >= y.ctlStart) "+" else "") + Math.round(y.ctlEnd - y.ctlStart))
        }.take(6)
        val colW = (r - l - 30f) / 2
        stats.forEachIndexed { i, (lab, v) ->
            val x = l + (i % 2) * (colW + 30f); val yy = 380f + (i / 2) * 290f
            g.tile(x, yy, x + colW, yy + 260f, fill = 0xFF121418.toInt(), stroke = 0x00000000)
            g.text(lab, x + 36f, yy + 66f, 32f, GREY, g.semi, 0.08f, maxW = colW - 50f)
            g.text(v, x + 36f, yy + 200f, 110f, if (lab == "FITNESS") GREEN else WHITE, maxW = colW - 60f)
        }
        val ry = 380f + 3 * 290f
        if (y.sleepAvgMin != null) {
            g.tile(l, ry, r, ry + 200f, fill = 0xFF121418.toInt(), stroke = 0x00000000)
            g.text(t("ERHOLUNG", "RECOVERY"), l + 36f, ry + 64f, 32f, GREY, g.semi, 0.08f)
            val sw = g.text(hm(y.sleepAvgMin) + " h", l + 36f, ry + 160f, 84f)
            g.text(t("pro Nacht", "per night") + (y.hrvAvg?.let { " · HRV ${Math.round(it)} ms" } ?: ""), l + 60f + sw, ry + 156f, 40f, GREY, g.semi, maxW = r - l - sw - 90f)
        }
        g.round(l, H - 230f, l + 90f, H - 222f, GREEN, 4f)
        g.text(t("Jahresrückblick ${y.year}", "Year in review ${y.year}"), l, H - 160f, 38f, GREY, g.semi, 0.04f)
        g.text(t("getrackt mit atmeo", "tracked with atmeo"), l, H - 108f, 32f, 0xFF6B7280.toInt(), g.semi)
        return bmp
    }

    fun year(ctx: Context, y: YearShare, style: WeekStyle) = when (style) {
        WeekStyle.DASHBOARD -> yearDashboard(ctx, y)
        WeekStyle.POSTER -> yearPoster(ctx, y)
        WeekStyle.COMPACT -> yearCompact(ctx, y)
    }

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

    fun activity(ctx: Context, a: ActivityShare): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        val accent = sportColors[a.sport] ?: GREEN
        if (glassStyle) startGlass(g, bmp, accent) else {
            c.drawColor(0xFF06080B.toInt())
            g.radial(W * 0.5f, 0f, H * 0.62f, (accent and 0x00FFFFFF) or 0x77000000)
        }
        val l = 76f; val r = W - 76f
        g.text("${emojis[a.sport] ?: "•"} ", l, 186f, 38f, font = Typeface.DEFAULT)
        g.text(a.kicker, l + 64f, 184f, 36f, accent, g.semi, 0.12f, maxW = r - l - 260f)
        g.logo(r - 180f, 134f, 64f)
        g.text("atmeo", r, 184f, 44f, GREY, align = Paint.Align.RIGHT)
        var y = 280f
        wrap(a.title, g, 62f, r - l).take(2).forEach { g.text(it, l, y, 62f, WHITE, g.semi); y += 72f }
        if (a.badges.isNotEmpty()) {
            var bx = l
            a.badges.take(2).forEach { b ->
                val w = g.measure(b, 34f, g.semi) + 48f
                if (bx > l && bx + w > r) return@forEach
                bx += g.pill("★ $b", bx, y - 24f, 34f, (accent and 0x00FFFFFF) or 0x33000000, accent, maxW = r - l) + 16f
            }
            y += 70f
        }
        val bw = g.text(a.big, l - 8f, y + 280f, 340f)
        val uw = g.text(a.unit, l + bw + 16f, y + 270f, 96f, accent)
        // Streckenverlauf rechts neben der großen Zahl
        a.route?.takeIf { it.size >= 2 }?.let { pts ->
            val left = l + bw + uw + 56f
            if (r - left >= 200f) drawRoute(g, pts, left, y + 10f, r, y + 300f, accent, a.routeMarkers)
        }
        y += 340f
        // Kennzahlen 3 × 2
        val colW = (r - l - 40f) / 3
        a.stats.take(6).forEachIndexed { i, (lab, v) ->
            val x = l + (i % 3) * (colW + 20f); val ty = y + (i / 3) * 190f
            g.tile(x, ty, x + colW, ty + 170f)
            g.text(lab.uppercase(), x + 30f, ty + 56f, 28f, GREY, g.semi, 0.1f, maxW = colW - 44f)
            g.text(v, x + 30f, ty + 136f, 66f, maxW = colW - 44f)
        }
        y += if (a.stats.size > 3) 400f else 210f
        fun zoneTile(title: String, zones: List<Double>, colors: List<Int>) {
            val total = zones.sum().takeIf { it > 0 } ?: return
            g.tile(l, y, r, y + 210f)
            g.text(title, l + 36f, y + 58f, 28f, GREY, g.semi, 0.12f)
            var x = l + 36f; val avail = r - l - 72f
            zones.forEachIndexed { i, z ->
                val w = (z / total * avail).toFloat()
                if (w > 0) { g.round(x, y + 90f, x + w, y + 126f, colors[i % colors.size], if (w < 36f) w / 2 else 18f); x += w }
            }
            val top = zones.withIndex().maxByOrNull { it.value }!!
            g.text(t("Meiste Zeit in Zone ${top.index + 1} · ${Math.round(top.value / total * 100)} %", "Most time in zone ${top.index + 1} · ${Math.round(top.value / total * 100)} %"), l + 36f, y + 178f, 34f, colors[top.index % colors.size], g.semi)
            y += 234f
        }
        val hz = listOf(0xFF8B929C.toInt(), 0xFF3D8BFF.toInt(), GREEN, 0xFFFFC53D.toInt(), 0xFFFF4D57.toInt())
        // Laufen: Pace-Graph in Pulszonen-Farben; dessen Legende ersetzt dann den Pulszonen-Balken
        val speed = a.speed?.takeIf { a.sport == "run" && it.count { v -> (v ?: 0.0) >= MOVING_KMH } >= 20 && y + 420f < H - 130f }
        val bounds = a.hrBounds?.takeIf { it.size == 4 && a.speedHr?.any { h -> h != null } == true }
        if (speed == null || bounds == null) zoneTile(t("PULSZONEN", "HR ZONES"), a.hrZones, hz)
        if (speed != null && y + 400f < H - 130f) y += drawPaceGraph(g, speed, a.speedHr, bounds, a.paceSec, a.hrZones, hz, accent, l, y, r) + 24f
        // Schwimmen: Pace je Bahn als Welle (passt sich dem Platz an, ab 330 hoch)
        a.swim?.takeIf { a.sport == "swim" }?.let { sw ->
            val room = H - 130f - y
            if (room >= 330f) y += drawSwimWave(g, sw, l, y, r, minOf(440f, room)) + 24f
        }
        val pz = listOf(0xFF8B929C.toInt(), 0xFF3D8BFF.toInt(), GREEN, 0xFFFFC53D.toInt(), 0xFFFF8A3D.toInt(), 0xFFFF4D57.toInt(), 0xFFB04DFF.toInt())
        val ftp = a.ftp?.takeIf { it > 0 }
        // Nur Rad: Die FTP ist ein Rad-Wert, Laufleistung läge damit fast komplett in Zone 5–7
        val watts = a.power?.takeIf { a.sport == "ride" && it.size >= 20 && ftp != null && it.any { w -> w > 0 } }
        if (watts != null && ftp != null) { drawPowerGraph(g, watts, a.powerSec, ftp, pz, l, y, r); y += 444f }
        else zoneTile(t("LEISTUNGSZONEN", "POWER ZONES"), a.powerZones, pz)
        if (a.extras.isNotEmpty()) {
            val n = a.extras.size.coerceAtMost(((H - 300f - y - 90f) / 80f).toInt()).coerceAtLeast(0)
            if (n > 0) {
                g.tile(l, y, r, y + 90f + n * 80f)
                g.text(t("ÜBUNGEN", "EXERCISES"), l + 36f, y + 58f, 28f, GREY, g.semi, 0.12f)
                a.extras.take(n).forEachIndexed { i, (name, v) ->
                    val ly = y + 128f + i * 80f
                    val vw = g.measure(v, 40f)
                    g.text(name, l + 36f, ly, 40f, WHITE, g.semi, maxW = r - l - 110f - vw)
                    g.text(v, r - 36f, ly, 40f, accent, align = Paint.Align.RIGHT)
                }
                y += 114f + n * 80f
            }
        }
        if (a.feel != null && y < H - 340f) {
            g.tile(l, y, r, y + 140f)
            g.text(t("GEFÜHL", "FEEL"), l + 36f, y + 56f, 28f, GREY, g.semi, 0.12f)
            g.text(a.feel, l + 36f, y + 112f, 44f, WHITE, g.semi, maxW = r - l - 72f)
        }
        g.text(a.footer, l, H - 70f, 32f, 0xFF7D8590.toInt(), g.semi, 0.04f)
        return bmp
    }

    /** Darunter zählt ein Wert beim Laufen als Pause (Ampel, Schuh binden). */
    private const val MOVING_KMH = 3.0

    /** Pulszone 1–5 (Index 0–4) aus den Obergrenzen Z1–Z4. */
    fun hrZone(hr: Double, bounds: List<Double>): Int = bounds.indexOfFirst { hr < it }.let { if (it < 0) bounds.size else it }

    /** „6:54“ aus km/h. */
    fun paceLabel(kmh: Double): String { val s = Math.round(3600 / kmh).toInt(); return "%d:%02d".format(s / 60, s % 60) }

    /**
     * Tempo über die Zeit als Balken (schneller = höher), gefärbt nach Pulszone, wenn [bounds] da sind.
     * Pausen bleiben Lücken. Pace-Achse rechts, gestrichelte Linie beim Schnitt. Gibt die Höhe zurück.
     */
    private fun drawPaceGraph(g: Pen, speed: List<Double?>, hr: List<Double?>?, bounds: List<Double>?, sec: Int, zones: List<Double>,
                              colors: List<Int>, accent: Int, l: Float, y: Float, r: Float): Float {
        val h = if (bounds != null) 420f else 350f
        g.tile(l, y, r, y + h)
        val moving = speed.filterNotNull().filter { it >= MOVING_KMH }
        val avg = moving.average()
        g.text("PACE", l + 36f, y + 58f, 28f, GREY, g.semi, 0.12f)
        val axisW = 76f
        val cl = l + 36f; val cr = r - 36f - axisW; val ct = y + 84f; val cb = y + 296f
        val n = ((cr - cl) / 4f).toInt().coerceAtMost(speed.size)
        fun bucket(i: Int) = (i * speed.size / n) until ((i + 1) * speed.size / n).coerceAtLeast(i * speed.size / n + 1)
        val bars = (0 until n).map { i -> bucket(i).mapNotNull { speed[it] }.takeIf { it.isNotEmpty() }?.average() }
        val hrBars = (0 until n).map { i -> hr?.let { list -> bucket(i).mapNotNull { list.getOrNull(it) }.takeIf { it.isNotEmpty() }?.average() } }
        // Achse gleichmäßig in Pace (s/km): unten langsam, oben schnell
        val sorted = moving.sorted()
        fun pct(q: Double) = sorted[(sorted.size * q).toInt().coerceIn(0, sorted.lastIndex)]
        val slowSec = 3600 / pct(0.05) * 1.25
        val movingBars = bars.filterNotNull().filter { it >= MOVING_KMH }
        val fastest = movingBars.maxOrNull() ?: pct(0.99)
        val fastSec = 3600 / fastest * 0.95
        g.text(t("Schnellste ${paceLabel(fastest)} /km", "Fastest ${paceLabel(fastest)} /km"), r - 36f, y + 58f, 28f, GREY, g.semi, align = Paint.Align.RIGHT)
        fun yOf(v: Double) = (cb - ((slowSec - 3600 / v) / (slowSec - fastSec)).coerceIn(0.0, 1.0) * (cb - ct)).toFloat()
        val p = g.p
        p.reset(); p.isAntiAlias = false; p.style = Paint.Style.FILL
        // Pace-Achse: 3–4 runde Werte (Schritt 30 s, 1 min oder 2 min)
        val step = listOf(30, 60, 120, 300).first { (slowSec - fastSec) / it <= 4 }
        val shown = ((fastSec / step).toInt() + 1..(slowSec / step).toInt()).map { it * step }.filter { it > fastSec && it < slowSec }
        shown.forEach { s ->
            val gy = yOf(3600.0 / s)
            p.color = 0x14FFFFFF; g.c.drawRect(cl, gy - 1f, cr, gy + 1f, p)
            g.text("%d:%02d".format(s / 60, s % 60), r - 36f, gy + 9f, 24f, GREY, align = Paint.Align.RIGHT)
        }
        p.reset(); p.isAntiAlias = false; p.style = Paint.Style.FILL
        val bw = (cr - cl) / n
        bars.forEachIndexed { i, v ->
            if (v == null || v < MOVING_KMH) return@forEachIndexed   // Pause: Lücke
            val zh = hrBars[i]
            p.color = if (bounds != null && zh != null) colors[hrZone(zh, bounds)] else accent
            g.c.drawRect(cl + i * bw, minOf(yOf(v), cb - 4f), cl + (i + 1) * bw + 1f, cb, p)
        }
        p.isAntiAlias = true
        // Schnitt gestrichelt
        val ay = yOf(avg)
        p.color = WHITE; p.alpha = 220
        var x = cl
        while (x < cr) { g.c.drawRect(x, ay - 2f, minOf(x + 18f, cr), ay + 2f, p); x += 30f }
        p.alpha = 255
        g.text("Ø", cl + 8f, ay - 12f, 24f, WHITE, g.semi)
        fun clock(s: Int) = if (s >= 3600) "%d:%02d h".format(s / 3600, s % 3600 / 60) else "%d min".format(s / 60)
        if (sec > 0) {
            g.text("0", cl, cb + 40f, 26f, GREY)
            g.text(clock(sec / 2), (cl + cr) / 2, cb + 40f, 26f, GREY, align = Paint.Align.CENTER)
            g.text(clock(sec), cr, cb + 40f, 26f, GREY, align = Paint.Align.RIGHT)
        }
        if (bounds != null) {
            // Zeit in Zonen: wie überall in der App aus den Zonendaten der Einheit, sonst aus dem Verlauf
            val share = zones.takeIf { it.size == 5 && it.sum() > 0 }?.let { z -> z.map { it / z.sum() } }
                ?: hr.orEmpty().filterNotNull().let { list -> List(5) { z -> list.count { hrZone(it, bounds) == z }.toDouble() / list.size.coerceAtLeast(1) } }
            val slot = (r - l - 72f) / 5
            share.forEachIndexed { z, f ->
                val x0 = l + 36f + z * slot
                val col = colors[z % colors.size]
                g.round(x0, y + 360f, x0 + 18f, y + 378f, if (f > 0) col else (col and 0x00FFFFFF) or 0x55000000, 5f)
                g.text(t("Puls Z${z + 1}", "HR Z${z + 1}"), x0 + 26f, y + 378f, 26f, if (f > 0) WHITE else GREY, g.semi)
                g.text("${Math.round(f * 100)}%", x0 + 26f, y + 404f, 22f, GREY)
            }
        }
        return h
    }

    /**
     * Pace je Bahn als Welle: oben = schneller. Weiche Linie durch alle gültigen Bahnen, darunter Wasser mit Verlauf,
     * eine zweite, blassere Welle für Tiefe; Punkte in der Farbe der Lage. Pace-Achse rechts, Lagen mit Metern unten.
     */
    private fun drawSwimWave(g: Pen, sw: SwimWave.Trace, l: Float, y: Float, r: Float, h: Float): Float {
        g.tile(l, y, r, y + h)
        val unit = if (sw.yards) "/100 yd" else "/100 m"
        g.text(t("PACE JE BAHN", "PACE PER LENGTH"), l + 36f, y + 58f, 28f, GREY, g.semi, 0.12f)
        fun mmss(s: Double) = Math.round(s).toInt().let { "%d:%02d".format(it / 60, it % 60) }
        val head = sw.best100?.let { t("Beste 100 m ${mmss(it)}", "Best 100 m ${mmss(it)}") }
            ?: t("Schnellste ${mmss(sw.lengths.minOf { it.per100 })} $unit", "Fastest ${mmss(sw.lengths.minOf { it.per100 })} $unit")
        g.text(head, r - 36f, y + 58f, 28f, GREY, g.semi, align = Paint.Align.RIGHT)
        val axisW = 76f
        val cl = l + 44f; val cr = r - 36f - axisW; val ct = y + 100f; val cb = y + h - 120f
        val paces = sw.lengths.map { it.per100 }
        val fastSec = paces.min() * 0.96; val slowSec = paces.max() * 1.08 + 5
        fun yOf(sec: Double) = (cb - ((slowSec - sec) / (slowSec - fastSec)).coerceIn(0.0, 1.0) * (cb - ct) * 0.88f).toFloat()
        val n = sw.lengths.size
        // Leicht geglättet (1-2-1), damit es nach Welle aussieht und nicht nach Messrauschen
        val smooth = paces.indices.map { i -> if (i == 0 || i == n - 1) paces[i] else (paces[i - 1] + 2 * paces[i] + paces[i + 1]) / 4 }
        val pts = smooth.mapIndexed { i, sec -> (cl + (cr - cl) * (if (n == 1) 0.5f else i / (n - 1f))) to yOf(sec) }
        val p = g.p
        // Pace-Achse: runde Werte, Schritt 15 s, 30 s oder 1 min
        p.reset(); p.isAntiAlias = false; p.style = Paint.Style.FILL
        val step = listOf(15, 30, 60, 120).first { (slowSec - fastSec) / it <= 4 }
        ((fastSec / step).toInt() + 1..(slowSec / step).toInt()).map { it * step }.filter { it > fastSec && it < slowSec }.forEach { sec ->
            val gy = yOf(sec.toDouble())
            p.color = 0x14FFFFFF; g.c.drawRect(cl, gy - 1f, cr, gy + 1f, p)
            g.text(mmss(sec.toDouble()), r - 36f, gy + 9f, 24f, GREY, align = Paint.Align.RIGHT)
        }
        // Weiche Kurve (Catmull-Rom als kubische Bézier-Stücke)
        fun wave(dx: Float, dy: Float): Path = Path().apply {
            val q = pts.map { (x, yy) -> x + dx to yy + dy }
            moveTo(q[0].first, q[0].second)
            for (i in 0 until q.size - 1) {
                val p0 = q[maxOf(i - 1, 0)]; val p1 = q[i]; val p2 = q[i + 1]; val p3 = q[minOf(i + 2, q.size - 1)]
                cubicTo(p1.first + (p2.first - p0.first) / 6, p1.second + (p2.second - p0.second) / 6,
                    p2.first - (p3.first - p1.first) / 6, p2.second - (p3.second - p1.second) / 6, p2.first, p2.second)
            }
        }
        fun water(path: Path, dx: Float, top: Int, bottom: Int) {
            val fill = Path(path).apply { lineTo(pts.last().first + dx, cb); lineTo(pts.first().first + dx, cb); close() }
            p.reset(); p.isAntiAlias = true; p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, ct, 0f, cb, top, bottom, Shader.TileMode.CLAMP)
            g.c.drawPath(fill, p); p.shader = null
        }
        // Hintere, blassere Welle (leicht versetzt) und vordere Welle
        g.c.save(); g.c.clipRect(cl, ct - 20f, cr, cb)
        val back = -(cr - cl) / maxOf(n - 1, 1) * 0.5f
        water(wave(back, 18f), back, 0x553DA9FF, 0x081B4DFF)
        g.c.restore()
        val front = wave(0f, 0f)
        water(front, 0f, 0xCC3DD6FF.toInt(), 0x221B4DFF)
        // Wellenkrone in der Farbe der Lage: Schein, Farbband, weiße Schaumlinie
        fun piece(i: Int): Path = Path().apply {
            val p0 = pts[maxOf(i - 1, 0)]; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts[minOf(i + 2, n - 1)]
            moveTo(p1.first, p1.second)
            cubicTo(p1.first + (p2.first - p0.first) / 6, p1.second + (p2.second - p0.second) / 6,
                p2.first - (p3.first - p1.first) / 6, p2.second - (p3.second - p1.second) / 6, p2.first, p2.second)
        }
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        for (pass in 0..1) for (i in 0 until n - 1) {
            // Wechsel der Lage in der Mitte zwischen zwei Bahnen: Farbe der Bahn, zu der das Stück mehr gehört
            val col = SwimWave.color(sw.lengths[i + 1].stroke)
            if (pass == 0) { p.color = (col and 0x00FFFFFF) or 0x55000000; p.strokeWidth = 22f }
            else { p.color = col; p.strokeWidth = 9f }
            g.c.drawPath(piece(i), p)
        }
        p.color = 0xDDFFFFFF.toInt(); p.strokeWidth = 2.5f; g.c.drawPath(front, p)
        if (n <= 40) {
            p.style = Paint.Style.FILL
            sw.lengths.forEachIndexed { i, len ->
                val (x, yy) = pts[i]
                p.color = 0xFF07131F.toInt(); g.c.drawCircle(x, yy, 10f, p)
                p.color = SwimWave.color(len.stroke); g.c.drawCircle(x, yy, 7f, p)
            }
        }
        // Achse unten: erste und letzte Bahn
        g.text(t("1. Bahn", "Length 1"), cl, cb + 40f, 26f, GREY)
        g.text(t("$n Bahnen", "$n lengths"), cr, cb + 40f, 26f, GREY, align = Paint.Align.RIGHT)
        // Lagen mit Metern
        var lx = l + 36f
        sw.strokes.take(4).forEach { (stroke, m) ->
            val label = SwimWave.name(stroke)
            val dist = if (sw.yards) "$m yd" else "%,d m".format(java.util.Locale.GERMANY, m)
            val w = 30f + g.measure(label, 30f, g.semi) + 12f + g.measure(dist, 30f) + 40f
            if (lx + w > r - 20f) return@forEach
            p.color = SwimWave.color(stroke); g.c.drawCircle(lx + 10f, y + h - 46f, 10f, p)
            g.text(label, lx + 30f, y + h - 35f, 30f, WHITE, g.semi)
            g.text(dist, lx + 30f + g.measure(label, 30f, g.semi) + 12f, y + h - 35f, 30f, GREY)
            lx += w
        }
        return h
    }

    /** Coggan-Zone 1–7 (Index 0–6) für [w] Watt. */
    fun powerZone(w: Double, ftp: Double): Int {
        val p = w / ftp
        return listOf(0.55, 0.75, 0.90, 1.05, 1.20, 1.50).indexOfFirst { p < it }.let { if (it < 0) 6 else it }
    }

    /** Leistung über die Zeit als Balken in Zonenfarben, gestrichelte FTP-Linie, Zeitachse. Höhe 420. */
    private fun drawPowerGraph(g: Pen, watts: List<Double>, sec: Int, ftp: Double, colors: List<Int>, l: Float, y: Float, r: Float) {
        g.tile(l, y, r, y + 420f)
        g.text(t("LEISTUNG", "POWER"), l + 36f, y + 58f, 28f, GREY, g.semi, 0.12f)
        g.text("FTP ${Math.round(ftp)} W", r - 36f, y + 58f, 28f, GREY, g.semi, align = Paint.Align.RIGHT)
        val cl = l + 36f; val cr = r - 36f; val ct = y + 84f; val cb = y + 296f
        val n = ((cr - cl) / 4f).toInt().coerceAtMost(watts.size)
        val bars = (0 until n).map { i ->
            val a = i * watts.size / n; val b = ((i + 1) * watts.size / n).coerceAtLeast(a + 1)
            watts.subList(a, b).average()
        }
        val sorted = bars.sorted()
        // Skala nach dem 95. Perzentil, damit kurze Sprints den Graphen nicht platt drücken (sie werden oben gekappt)
        val top = maxOf(sorted[(sorted.size * 0.95).toInt().coerceAtMost(sorted.size - 1)] * 1.2, ftp * 1.3)
        val bw = (cr - cl) / n
        val p = g.p
        p.reset(); p.isAntiAlias = false; p.style = Paint.Style.FILL
        // Raster
        p.color = 0x14FFFFFF
        for (k in 1..3) { val gy = cb - (cb - ct) * k / 4f; g.c.drawRect(cl, gy - 1f, cr, gy + 1f, p) }
        bars.forEachIndexed { i, w ->
            val h = ((w / top).coerceIn(0.0, 1.0) * (cb - ct)).toFloat()
            if (h <= 0f) return@forEachIndexed
            p.color = colors[powerZone(w, ftp)]
            g.c.drawRect(cl + i * bw, cb - h, cl + (i + 1) * bw + 1f, cb, p)
        }
        p.isAntiAlias = true
        // FTP-Linie gestrichelt
        val fy = (cb - (ftp / top) * (cb - ct)).toFloat()
        p.color = WHITE; p.alpha = 220
        var x = cl
        while (x < cr) { g.c.drawRect(x, fy - 2f, minOf(x + 18f, cr), fy + 2f, p); x += 30f }
        p.alpha = 255
        g.text("FTP", cl + 8f, fy - 12f, 24f, WHITE, g.semi, 0.08f)
        // Zeitachse
        fun clock(s: Int) = if (s >= 3600) "%d:%02d h".format(s / 3600, s % 3600 / 60) else "%d min".format(s / 60)
        if (sec > 0) {
            g.text("0", cl, cb + 40f, 26f, GREY)
            g.text(clock(sec / 2), (cl + cr) / 2, cb + 40f, 26f, GREY, align = Paint.Align.CENTER)
            g.text(clock(sec), cr, cb + 40f, 26f, GREY, align = Paint.Align.RIGHT)
        }
        // Legende: Anteil je Zone, aus demselben Verlauf wie der Graph (passt so immer zusammen)
        val share = List(7) { z -> watts.count { powerZone(it, ftp) == z }.toDouble() / watts.size }
        val slot = (cr - cl) / 7
        share.forEachIndexed { z, f ->
            val x0 = cl + z * slot
            val col = colors[z % colors.size]
            g.round(x0, y + 360f, x0 + 18f, y + 378f, if (f > 0) col else (col and 0x00FFFFFF) or 0x55000000, 5f)
            g.text("Z${z + 1}", x0 + 26f, y + 378f, 26f, if (f > 0) WHITE else GREY, g.semi)
            g.text("${Math.round(f * 100)}%", x0 + 26f, y + 404f, 22f, GREY)
        }
    }

    /** Strecke als Linie mit Schein, Start-Punkt und Zielflagge. */
    private fun drawRoute(g: Pen, pts: List<RouteShape.Point>, l: Float, t: Float, r: Float, b: Float, color: Int, markers: Boolean) {
        val xy = RouteShape.project(pts, r - l, b - t, 30f).map { (x, y) -> l + x to t + y }
        if (xy.size < 2) return
        val path = Path().apply { moveTo(xy[0].first, xy[0].second); xy.drop(1).forEach { (x, y) -> lineTo(x, y) } }
        val p = g.p
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        p.color = (color and 0x00FFFFFF) or 0x40000000; p.strokeWidth = 22f; g.c.drawPath(path, p)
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
        OverlayStyle.CARD -> error("Karte wird über activity()/week() gezeichnet")
    }

    private fun ink(dark: Boolean) = if (dark) 0xFF0B0D10.toInt() else WHITE
    private fun sub(dark: Boolean) = if (dark) 0xCC0B0D10.toInt() else 0xE6FFFFFF.toInt()
    private fun shade(dark: Boolean) = if (dark) 0x40FFFFFF else 0x8C000000.toInt()

    private fun overlayStack(ctx: Context, d: OverlayData, dark: Boolean): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c); g.shadow = shade(dark)
        val cx = W / 2f; val fg = ink(dark); val lab = sub(dark)
        val hasRoute = (d.route?.size ?: 0) >= 2
        val rows = listOf(d.bigLabel.ifBlank { " " } to (d.big + " " + d.unit).trim()) + d.stats
        val block = 90f + (if (hasRoute) 420f else 0f) + rows.size * 230f + 150f
        var y = (H - block - (if (d.badge != null) 100f else 0f)) / 2f
        d.badge?.let { g.pill("★ $it", cx, y, 34f, if (dark) 0x33000000 else (d.accent and 0x00FFFFFF) or 0xCC000000.toInt(), if (dark) fg else 0xFF06080B.toInt(), center = true, maxW = W - 160f); y += 100f }
        g.text(d.kicker, cx, y + 40f, 32f, if (dark) fg else d.accent, g.semi, 0.14f, Paint.Align.CENTER, maxW = W - 120f)
        y += 90f
        if (hasRoute) { drawRoute(g, d.route!!, cx - 260f, y, cx + 260f, y + 360f, if (dark) fg else d.accent, d.routeMarkers); y += 420f }
        rows.forEach { (l, v) ->
            g.text(l.uppercase(), cx, y + 44f, 36f, lab, g.semi, 0.16f, Paint.Align.CENTER)
            g.text(v, cx, y + 180f, 140f, fg, align = Paint.Align.CENTER, maxW = W - 120f)
            y += 230f
        }
        overlayBrand(g, cx, y + 70f, dark, center = true)
        return bmp
    }

    private fun overlayBar(ctx: Context, d: OverlayData, dark: Boolean): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c); g.shadow = shade(dark)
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
            if (r - left >= 180f) drawRoute(g, pts, left, bigBase - 230f, r, bigBase + 10f, if (dark) fg else d.accent, d.routeMarkers)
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
        if (glassStyle) {
            // Getöntes Glas mit Glanz und Lichtkante – das Foto dahinter bleibt sichtbar, die Schrift lesbar
            g.glass(0f, 0f, w.toFloat(), h.toFloat(), 64f, null,
                LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), (d.accent and 0x00FFFFFF) or 0x38000000, 0x1AFFFFFF, Shader.TileMode.CLAMP), base = 0x470B0D10)
            g.shadow = 0x8C000000.toInt()
        } else {
            g.round(0f, 0f, w.toFloat(), h.toFloat(), 0xB80B0D10.toInt(), 56f)
            g.p.style = Paint.Style.STROKE; g.p.strokeWidth = 3f; g.p.color = 0x33FFFFFF
            c.drawRoundRect(RectF(1.5f, 1.5f, w - 1.5f, h - 1.5f), 56f, 56f, g.p); g.p.style = Paint.Style.FILL
        }
        val l = 60f; val r = w - 60f
        g.logo(l, 44f, 56f)
        g.text(d.kicker, l + 72f, 86f, 30f, d.accent, g.semi, 0.12f, maxW = r - l - 72f)
        val bw = g.text(d.big, l - 4f, 300f, 200f)
        g.text(d.unit, l + bw + 12f, 300f, 64f, d.accent, g.semi)
        if (hasRoute) drawRoute(g, d.route!!, w - 380f, 110f, r, 320f, d.accent, d.routeMarkers)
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

    /** Karte mit offiziellem Ergebnis: Endzeit, Platzierungen und Splits. */
    fun raceResult(ctx: Context, r: Analysis.RaceResult, event: String, year: Int): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        val accent = 0xFFFFC53D.toInt()
        if (glassStyle) startGlass(g, bmp, accent) else c.drawColor(0xFF06080B.toInt())
        val l = 76f; val rr = W - 76f
        g.text(t("OFFIZIELLES ERGEBNIS · $year", "OFFICIAL RESULT · $year"), l, 184f, 36f, accent, g.semi, 0.12f, maxW = rr - l - 260f)
        g.logo(rr - 180f, 134f, 64f)
        g.text("atmeo", rr, 184f, 44f, GREY, align = Paint.Align.RIGHT)
        var y = 290f
        wrap(event, g, 72f, rr - l).take(2).forEach { g.text(it, l, y, 72f, WHITE, g.semi); y += 84f }
        g.text(r.name, l, y, 44f, GREY, g.semi, maxW = rr - l); y += 40f
        val fin = r.finish ?: "–"
        g.text(fin, l - 8f, y + 300f, (300f * (rr - l) / g.measure(fin, 300f)).coerceAtMost(300f))
        y += 360f
        if (r.placement.isNotEmpty()) {
            var x = l
            r.placement.take(3).forEach { (k, v) ->
                x += g.pill("${Analysis.placementLabel(k)} $v.", x, y, 40f, 0x22FFFFFF, WHITE) + 18f
            }
            y += 130f
        }
        val legs = r.splits.take(7)
        if (legs.isNotEmpty()) {
            g.tile(l, y, rr, y + 70f + legs.size * 96f)
            legs.forEachIndexed { i, sp ->
                val ly = y + 96f + i * 96f
                g.text(Analysis.splitLabel(sp.name), l + 40f, ly, 46f, WHITE, g.semi)
                val main = sp.name.lowercase() in setOf("swim", "bike", "run")
                g.text(sp.time, rr - 200f, ly, 56f, if (main) WHITE else GREY, align = Paint.Align.RIGHT)
                sp.pos?.let { g.text("#$it", rr - 40f, ly, 38f, accent, g.semi, align = Paint.Align.RIGHT) }
            }
        }
        g.text(t("Offizielle Zeitnahme · geteilt mit atmeo", "Official timing · shared with atmeo"), l, H - 70f, 32f, 0xFF7D8590.toInt(), g.semi, 0.04f)
        return bmp
    }

    fun raceResultOverlay(r: Analysis.RaceResult, event: String, year: Int, stats: List<Pair<String, String>>) = OverlayData(
        kicker = "$event · $year".uppercase(), title = r.name, big = r.finish ?: "–", unit = "", bigLabel = t("Endzeit", "Finish"),
        stats = stats, accent = 0xFFFFC53D.toInt(),
    )

    /** Countdown bis zum Zielrennen mit Fitness-Verlauf. */
    fun countdownCard(ctx: Context, race: String, date: java.time.LocalDate, days: Long, stats: List<Pair<String, String>>, ctl: List<Double>): Bitmap {
        val (bmp, c) = canvas(); val g = Pen(ctx, c)
        val accent = GREEN
        if (glassStyle) startGlass(g, bmp, accent) else c.drawColor(0xFF06080B.toInt())
        val l = 76f; val r = W - 76f
        g.text(t("COUNTDOWN", "COUNTDOWN"), l, 184f, 36f, accent, g.semi, 0.12f)
        g.logo(r - 180f, 134f, 64f)
        g.text("atmeo", r, 184f, 44f, GREY, align = Paint.Align.RIGHT)
        var y = 330f
        val bw = g.text(days.toString(), l - 10f, y + 360f, 460f)
        g.text(if (days == 1L) t("Tag", "day") else t("Tage", "days"), l + bw + 20f, y + 350f, 110f, accent)
        y += 470f
        wrap(t("bis $race", "to $race"), g, 72f, r - l).take(2).forEach { g.text(it, l, y, 72f, WHITE, g.semi); y += 84f }
        g.text(date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", I18n.locale)), l, y, 44f, GREY, g.semi); y += 70f
        if (ctl.size >= 2) {
            g.tile(l, y, r, y + 380f)
            g.text(t("FITNESS (CTL)", "FITNESS (CTL)"), l + 36f, y + 58f, 28f, GREY, g.semi, 0.12f)
            val lo = ctl.min(); val hi = ctl.max().coerceAtLeast(lo + 1)
            val top = y + 100f; val bot = y + 340f; val left = l + 36f; val right = r - 36f
            val path = Path()
            ctl.forEachIndexed { i, v ->
                val px = left + (right - left) * i / (ctl.size - 1); val py = (bot - (bot - top) * (v - lo) / (hi - lo)).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            val p = g.p; p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE; p.strokeWidth = 8f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            p.color = accent; g.c.drawPath(path, p); p.style = Paint.Style.FILL
            y += 410f
        }
        val colW = (r - l - 40f) / 3
        stats.take(3).forEachIndexed { i, (lab, v) ->
            val x = l + i * (colW + 20f)
            g.tile(x, y, x + colW, y + 170f)
            g.text(lab.uppercase(), x + 30f, y + 56f, 28f, GREY, g.semi, 0.1f, maxW = colW - 44f)
            g.text(v, x + 30f, y + 136f, 66f, maxW = colW - 44f)
        }
        g.text(t("Mein Weg zum Rennen · atmeo", "My road to race day · atmeo"), l, H - 70f, 32f, 0xFF7D8590.toInt(), g.semi, 0.04f)
        return bmp
    }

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
}
