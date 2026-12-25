package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Teilen-Karte als Poster: Die Messwerte selbst sind das Bild. Strecke mit Färbung nach Anstrengung, feine Linien
 * als Höhenlinien, Zifferblätter aus Strichen. Eine Farbfamilie je Sportart, wenige große Zahlen, viel Ruhe.
 * [Look.paper] = heller Druck auf Papier, sonst dunkel.
 */
object SharePoster {
    internal const val W = Share.W.toFloat()
    internal const val M = 84f

    // ---------- Farben ----------

    internal class Look(val paper: Boolean, sport: String, val zone: IntArray? = null) {
        val bg = if (paper) 0xFFF4F0E8.toInt() else 0xFF0A0D12.toInt()
        val ink = if (paper) 0xFF1A212C.toInt() else 0xFFF3F5F8.toInt()
        val sub = if (paper) 0xFF7B7569.toInt() else 0xFF8792A2.toInt()
        val hair = if (paper) 0x2E1A212C else 0x2BFFFFFF
        /** Von locker nach hart: gleiche Farbfamilie, auf dunklem Grund heller, auf Papier dunkler werdend. */
        val ramp: IntArray = MyLook.ramp(paper) ?: Ramps.of(if (sport in MAIN) sport else "ride", paper)
        val accent = MyLook.accent(paper) ?: ramp[2]
        fun sport(key: String) = Ramps.base(key.takeIf { it in MAIN } ?: "", paper) ?: if (paper) 0xFFA39C8E.toInt() else 0xFF6B7686.toInt()
        fun tone(f: Float): Int = if (zone == null) Ramps.tone(ramp, f) else Ramps.tone(zone.copyOf(6), f)
        /** Farbe der Zone [i] von [n]; mit fünf Pulszonen fallen Orange und Violett weg. */
        fun zone(i: Int, n: Int): Int = if (zone == null || n > zone.size) tone(i / (n - 1f)) else zone[if (n == 5) intArrayOf(0, 1, 2, 3, 5)[i] else i]
    }
    internal val MAIN = setOf("ride", "run", "swim", "strength")

    internal fun alpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    // ---------- Zeichenstift ----------

    internal class Kit(ctx: Context, val bmp: Bitmap, val k: Look, val height: Int, val play: Play? = null) {
        val c = Canvas(bmp)
        val at get() = play?.at ?: 1f
        /** Zwischenstand eines Werts beim Abspielen, sonst der Wert selbst. */
        fun shown(s: ShareReport.Stat) = play?.value(s.label, s.value) ?: s.value
        val num: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.barlow_condensed_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val semi: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.barlow_condensed_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val med: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun set(size: Float, font: Typeface, spacing: Float) { p.reset(); p.isAntiAlias = true; p.isSubpixelText = true; p.typeface = font; p.textSize = size; p.letterSpacing = spacing; if (play != null) p.fontFeatureSettings = "tnum" }
        fun width(s: String, size: Float, font: Typeface, spacing: Float = 0f): Float { set(size, font, spacing); return p.measureText(s) }
        fun text(s: String, x: Float, y: Float, size: Float, color: Int = k.ink, font: Typeface = num, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f, spacing: Float = 0f): Float {
            set(size, font, spacing); p.color = color; p.textAlign = align
            var t = s
            if (maxW > 0) while (t.length > 1 && p.measureText(t) > maxW) t = t.dropLast(if (t.endsWith("…")) 2 else 1).trimEnd() + "…"
            c.drawText(t, x, y, p)
            return p.measureText(t)
        }
        /** Kleine Beschriftung in gesperrten Großbuchstaben. */
        fun caps(s: String, x: Float, y: Float, size: Float = 23f, color: Int = k.sub, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f) =
            text(s.uppercase(I18n.locale), x, y, size, color, med, align, maxW, CAPS)
        fun capsWidth(s: String, size: Float = 23f) = width(s.uppercase(I18n.locale), size, med, CAPS)

        fun fill(color: Int) { p.reset(); p.isAntiAlias = true; p.color = color }
        fun stroke(color: Int, w: Float, cap: Paint.Cap = Paint.Cap.ROUND) {
            p.reset(); p.isAntiAlias = true; p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = cap; p.strokeJoin = Paint.Join.ROUND
        }
        fun hair(y: Float, l: Float = M, r: Float = W - M) { fill(k.hair); c.drawRect(l, y, r, y + 2f, p) }
        /** Zahl groß, Einheit klein daneben; gibt die Breite zurück. */
        fun value(v: String, unit: String, x: Float, y: Float, size: Float, unitSize: Float, center: Boolean = false, color: Int = k.ink): Float {
            val vw = width(v, size, num); val gap = if (unit.isEmpty()) 0f else unitSize * 0.24f
            val uw = if (unit.isEmpty()) 0f else width(unit, unitSize, semi)
            val x0 = if (center) x - (vw + gap + uw) / 2 else x
            text(v, x0, y, size, color, num)
            if (unit.isNotEmpty()) text(unit, x0 + vw + gap, y, unitSize, k.sub, semi)
            return vw + gap + uw
        }
        fun valueWidth(v: String, unit: String, size: Float, unitSize: Float) = width(v, size, num) + if (unit.isEmpty()) 0f else unitSize * 0.24f + width(unit, unitSize, semi)
        fun logo(x: Float, y: Float, size: Float, color: Int) {
            val s = size / 108f; val pts = listOf(54f to 22f, 86f to 80f, 22f to 80f)
            stroke(color, 9f * s); c.drawPath(Path().apply { pts.forEachIndexed { i, (a, b) -> if (i == 0) moveTo(x + a * s, y + b * s) else lineTo(x + a * s, y + b * s) }; close() }, p)
            stroke(color, 6f * s)
            c.drawPath(Path().apply { listOf(30f to 60f, 44f to 60f, 49f to 50f, 56f to 70f, 61f to 56f, 78f to 56f).forEachIndexed { i, (px, py) ->
                if (i == 0) moveTo(x + px * s, y + py * s) else lineTo(x + px * s, y + py * s) } }, p)
        }
    }
    private const val CAPS = 0.13f

    /** Eigener Name oder Verein unten auf der Karte. */
    internal fun sign(g: Kit) {
        val s = MyLook.name; if (s.isBlank()) return
        val y = g.height - if (g.small) 26f else 34f; val z = if (g.small) 19f else 22f
        g.fill(g.k.accent); g.c.drawRoundRect(RectF(M, y - z * 0.74f, M + 7f, y + 1f), 3.5f, 3.5f, g.p)
        g.caps(s, M + 20f, y, z, g.k.ink, maxW = W - 2 * M - 20f)
    }

    /** Leeres Blatt; beim Abspielen immer dasselbe. */
    internal fun sheet(height: Int, play: Play?): Bitmap = play?.sheet?.takeIf { it.height == height } ?: Bitmap.createBitmap(Share.W, height, Bitmap.Config.ARGB_8888).also { play?.sheet = it }

    /** Grundfarbe mit ganz schwachem Lichtschein in der Farbe der Sportart; beim Abspielen der fertige Grund. */
    internal fun ground(g: Kit, cy: Float) {
        g.play?.ground?.let { g.p.reset(); g.c.drawBitmap(it, 0f, 0f, null); return }
        val k = g.k; val h = g.height; g.c.drawColor(k.bg); val i = if (k.paper) 0 else 1; val color = k.ramp[i]
        g.fill(k.bg); g.p.shader = RadialGradient(W / 2, h * cy, W * 0.95f, alpha(color, if (k.paper) 0x30 else 0x2C), alpha(color, 0), Shader.TileMode.CLAMP)
        g.c.drawRect(0f, 0f, W, h.toFloat(), g.p); g.p.shader = null
    }
    /** Zeichnet den ruhenden Teil des Motivs, beim Abspielen nur beim ersten Bild. */
    internal fun still(g: Kit, draw: () -> Unit) { val p = g.play; if (p == null) draw() else if (p.ground == null) { draw(); p.ground = g.bmp.copy(Bitmap.Config.ARGB_8888, false) } }

    // ---------- Gerüst ----------

    internal val Kit.small get() = height < 1200
    internal val Kit.story get() = height >= 1600

    /** Grund, Kopfzeile und Titel; [art] zeichnet das Motiv zwischen den beiden Grenzen, [stats] stehen am Fuß. */
    internal fun poster(ctx: Context, sport: String, paper: Boolean, height: Int, kicker: String, date: String, title: String,
        giant: ShareReport.Stat?, stats: List<ShareReport.Stat>, keys: List<String> = emptyList(), badges: List<String> = emptyList(), play: Play? = null, art: (Kit, Float, Float) -> Unit): Bitmap {
        val bmp = sheet(height, play)
        val g = Kit(ctx, bmp, Look(paper, sport), height, play); val k = g.k
        ground(g, 0.44f)

        val top = if (g.small) 92f else 118f
        // Fuß: Werte in Spalten, darüber die große Zahl
        val foot = height - (if (g.small) 78f else 104f)
        val list = stats.take(if (g.small) 3 else 4)
        val row = if (list.isEmpty()) 0f else if (g.small) 0f else 146f
        val gs = if (g.small) 170f else if (g.story) 270f else 210f
        val giantH = if (giant == null) 0f else gs * 0.72f
        val size = titleSize(g, title); val lines = wrap(g, title, size)
        val award = badges.take(2).joinToString("  ·  ")
        val artTop = top + 34f + lines.size * size * 0.98f + (if (award.isEmpty()) 20f else 58f)
        val artBottom = foot - (if (g.small) maxOf(giantH, if (list.isEmpty()) 0f else 100f) else row + giantH) - (if (g.small) 34f else 56f)
        art(g, artTop, artBottom)

        // Kopf nach dem Motiv, damit er über Karte und Linien liegt
        g.fill(k.accent)
        val kw = g.caps(kicker, M, top, 25f, k.accent)
        g.caps(date, M + kw + 20f, top, 25f, k.sub)
        val lw = g.width("atmeo", 42f, g.num); g.text("atmeo", W - M - lw, top + 4f, 42f, k.ink, g.num); g.logo(W - M - lw - 52f, top - 33f, 46f, k.ink)
        var ty = top + 34f + size * 0.84f
        lines.forEach { g.text(it, M - 3f, ty, size, k.ink, g.num, maxW = W - 2 * M); ty += size * 0.98f }
        if (award.isNotEmpty()) {
            var z = 23f; while (g.capsWidth(award, z) > W - 2 * M && z > 17f) z -= 1f
            g.caps(award, M, ty - size * 0.84f + 42f, z, k.accent, maxW = W - 2 * M)
        }

        if (g.small) {
            // Quadrat: große Zahl links, Werte rechts daneben in einer Zeile
            var x = M
            giant?.let { g.value(g.shown(it), it.unit, M - 4f, foot, gs, gs * 0.34f); x += g.valueWidth(it.value, it.unit, gs, gs * 0.34f) + 56f }
            if (list.isNotEmpty()) columns(g, list, x, W - M, foot, 52f, keys)
        } else {
            giant?.let { s -> val fit = min(gs, gs * (W - 2 * M) / (g.width(s.value, gs, g.num) + g.width(s.unit, gs * 0.3f, g.semi) + gs * 0.08f)); g.value(g.shown(s), s.unit, M - 6f, foot - row - 2f, fit, fit * 0.3f) }
            if (list.isNotEmpty()) { g.hair(foot - 104f); columns(g, list, M, W - M, foot, 60f, keys) }
        }
        sign(g)
        return bmp
    }

    /** Werte in gleichmäßigen Spalten: kleine Beschriftung oben, Zahl darunter auf der Grundlinie [base]; [keys] = Sportart je Spalte für die Farberklärung. */
    internal fun columns(g: Kit, list: List<ShareReport.Stat>, l: Float, r: Float, base: Float, size: Float, keys: List<String>) {
        var z = size; var cap = 20f
        fun w(s: ShareReport.Stat) = maxOf(g.width(s.value, z, g.num) + (if (s.unit.isEmpty()) 0f else g.width(s.unit, z * 0.5f, g.semi) + z * 0.12f), g.capsWidth(s.label, cap) + if (keys.isEmpty()) 0f else 18f, if (s.was == null) 0f else g.capsWidth(t("vorher ", "was ") + s.was, 19f))
        while (list.sumOf { w(it).toDouble() } + 26f * (list.size - 1) > r - l && z > 34f) { z -= 2f; cap = (cap - 0.4f).coerceAtLeast(15f) }
        val ws = list.map { w(it) }
        val gap = if (list.size > 1) ((r - l - ws.sum()) / (list.size - 1)) else 0f
        var x = l
        list.forEachIndexed { i, s ->
            val dot = keys.getOrNull(i)?.takeIf { it.isNotEmpty() }?.let { g.fill(g.k.sport(it)); g.c.drawRoundRect(RectF(x, base - z * 0.72f - 18f - cap * 0.72f, x + 8f, base - z * 0.72f - 18f), 4f, 4f, g.p); 18f } ?: 0f
            g.caps(s.label, x + dot, base - z * 0.72f - 18f, cap)
            g.value(g.shown(s), s.unit, x - 1f, base, z, z * 0.5f)
            if (s.was != null) g.caps(t("vorher ", "was ") + s.was, x, base + 36f, 19f)
            x += ws[i] + gap
        }
    }

    internal fun titleSize(g: Kit, title: String): Float {
        val big = if (g.small) 76f else 104f
        return if (g.width(title, big, g.num) <= W - 2 * M) big else big * 0.82f
    }
    internal fun wrap(g: Kit, s: String, size: Float): List<String> {
        val out = mutableListOf<String>(); var line = ""
        s.split(" ").forEach { w -> val next = if (line.isEmpty()) w else "$line $w"
            if (line.isNotEmpty() && g.width(next, size, g.num) > W - 2 * M) { out += line; line = w } else line = next }
        if (line.isNotEmpty()) out += line
        val max = if (g.small) 1 else 2
        return if (out.size <= max) out else out.take(max - 1) + out.drop(max - 1).joinToString(" ")
    }

    // ---------- Anstrengung ----------

    /** Farberklärung: kurzer Verlauf mit kleinstem und größtem Wert, rechtsbündig bei [r]. */
    internal fun legend(g: Kit, e: Effort, r: Float, y: Float, paint: (Float) -> Int = g.k::tone) {
        val hw = g.caps(e.hi, r, y, 20f, g.k.sub, Paint.Align.RIGHT); val x1 = r - hw - 14f; val x0 = x1 - 120f
        for (i in 0 until 24) { g.fill(paint(i / 23f)); g.c.drawRect(x0 + i * 5f, y - 11f, x0 + i * 5f + 3f, y - 1f, g.p) }
        val lw = g.caps(e.lo, x0 - 14f, y, 20f, g.k.sub, Paint.Align.RIGHT)
        g.caps(e.label, x0 - 14f - lw - 18f, y, 20f, g.k.ink, Paint.Align.RIGHT)
    }

    // ---------- Einheit ----------

    fun activity(ctx: Context, a: ActivityShare, paper: Boolean = false, height: Int = Share.H, tiles: MapTiles.Source? = null, play: Play? = null): Bitmap {
        val (heroes, rest) = ShareReport.split(a)
        val stats = heroes.drop(1) + rest
        val route = a.route?.takeIf { it.size >= 2 }
        val roll = route == null && a.exercises.isNotEmpty()
        return poster(ctx, a.sport, paper, height, a.sportName.ifBlank { Share.sportNames[a.sport] ?: "" }, a.dateLine, a.title,
            // Im Zifferblatt steht die große Zahl in der Mitte
            heroes.firstOrNull()?.takeIf { route != null || roll }, stats, badges = a.badges, play = play) { g, t, b ->
            val e = Effort.of(a.sport, a.trace)
            when {
                route != null -> {
                    val ridge = a.trace?.takeIf { height >= 1300 }
                    val rh = if (ridge == null) 0f else if (g.story) 250f else 150f
                    // Ohne Höhenprofil steht die Farberklärung unter der Strecke
                    route(g, route, a, e, tiles, t, b - (if (ridge == null && e != null) 44f else rh), b - rh, legend = ridge == null)
                    if (ridge != null) ridge(g, ridge, a, e, b - rh, b - 34f)
                }
                roll -> roll(g, a.exercises, t + 30f, b - 10f)
                else -> clock(g, a, e, heroes.first(), t, b)
            }
        }
    }

    /** Zifferblatt für Einheiten ohne Strecke: Bahnen, Verlauf oder Zonen im Kreis um die große Zahl. */
    private fun clock(g: Kit, a: ActivityShare, e: Effort?, mid: ShareReport.Stat, t: Float, b: Float, paint: ((Float) -> Int)? = null, legend: Boolean = true) {
        val sw = a.swim?.takeIf { it.lengths.size >= 4 }
        val pz = a.powerZones.takeIf { a.sport == "ride" && it.sum() > 0 }; val z = pz ?: a.hrZones.takeIf { it.sum() > 0 }
        when {
            sw != null -> dial(g, t, b, lengths(sw, a.sets), mid, t("${sw.lengths.size} Bahnen", "${sw.lengths.size} lengths"), swimLegend(sw))
            a.trace != null && e != null -> dial(g, t, b, (0 until 180).map { val f = e.at(it / 180.0); Tick((it + 0.5f) / 180, 0.12f + 0.88f * f, f, paint?.invoke(f)) }, mid, mid.label, e.takeIf { legend }, a.trace.duration, paint = paint)
            z == null -> plain(g, t, b, mid)
            else -> {
                val ends = z.runningFold(0.0) { x, v -> x + v / z.sum() }.drop(1)
                val ticks = List(180) { i -> val f = (i + 0.5) / 180; val n = ends.indexOfFirst { f <= it }.coerceAtLeast(0); val q = n / (z.size - 1f); Tick(f.toFloat(), 0.25f + 0.75f * q, q, if (paint == null) null else g.k.zone(n, z.size)) }
                dial(g, t, b, ticks, mid, mid.label, Effort(if (pz != null) t("Leistungszonen", "Power zones") else t("Pulszonen", "Heart rate zones"), "Z1", "Z${z.size}", { 0f }, { 0f }).takeIf { legend })
            }
        }
    }

    // ---------- Komplett: Motiv wie beim Poster, Details wie im Bericht ----------

    /** Ein Abschnitt unter dem Motiv; [draw] bekommt seine Oberkante. */
    private class Part(val gap: Float, val height: Float, val draw: (Float) -> Unit)

    /** Ein Block im letzten Abschnitt (Intervall, Kilometer, Schwimm-Serie); [f] = 0 langsam bis 1 schnell. */
    private class Cell(val head: String, val f: Float, val foot: String, val color: Int)

    /**
     * Strecke groß (mit [tiles] auf dem Straßennetz), darunter Werte, Verlauf mit Puls, Zonen und Intervalle, alles in Zonenfarben.
     * Abschnitte ohne Daten entfallen, in kleineren Formaten die hinteren; das Motiv füllt den übrigen Platz.
     */
    fun full(ctx: Context, a: ActivityShare, paper: Boolean = false, height: Int = Share.H, tiles: MapTiles.Source? = null, play: Play? = null): Bitmap {
        val bmp = sheet(height, play)
        val g = Kit(ctx, bmp, Look(paper, a.sport, if (a.sport == "strength") null else Ramps.zones(a.sport, paper)), height, play); val k = g.k; val r = W - M
        ground(g, 0.30f)
        val e = Effort.of(a.sport, a.trace); val (heroes, rest) = ShareReport.split(a); val route = a.route?.takeIf { it.size >= 2 }
        val lift = a.exercises.isNotEmpty() && route == null; val ring = route == null && !lift
        // Ein einzelner Wert rückt mit in die große Zeile, statt allein darunter zu stehen
        val lead = heroes.drop(1) + rest.take(if (ring) (if (rest.size == 2) 2 else 1) else if (rest.size == 1) 1 else 0); val facts = heroes.drop(1).plus(rest).drop(lead.size).take(4)
        val paint = painter(a, e, k); fun paintF(f: Float): Int = paintF(e, k, paint, f)

        // Kopfmaße
        val top = if (g.small) 88f else 104f; val big = if (g.story) 92f else if (g.small) 68f else 78f
        val size = if (g.width(a.title, big, g.num) <= W - 2 * M) big else big * 0.82f; val lines = wrap(g, a.title, size)
        val award = a.badges.firstOrNull()
        val artTop = top + 34f + lines.size * size * 0.98f + (if (award == null) 16f else 64f)

        // Welche Abschnitte haben Daten, und wie viele passen, ohne das Motiv zu klein zu machen?
        val gs = if (g.story) 196f else if (g.small) 140f else 160f; val over = gs * 0.72f + 36f
        val trace = a.trace?.takeIf { e != null }
        val zones = (a.powerZones.takeIf { a.sport == "ride" && it.sum() > 0 } ?: a.hrZones.takeIf { it.sum() > 0 })?.takeIf { it.size in 2..8 }
        // Ohne Strecke zeigt das Zifferblatt den Verlauf schon selbst, in kleinen Formaten entfällt er deshalb darunter
        val parts = listOfNotNull(
            if (trace != null && (g.story || !ring)) 1 to Part(62f, 240f) { course(g, trace, e!!, it, ::paintF) } else null,
            if (facts.isNotEmpty()) 0 to Part(0f, 100f) { columns(g, facts, M, r, it + 100f, 52f, emptyList()) } else null,
            if (zones != null) 2 to Part(50f, 103f) { strip(g, zones, a.sport == "ride" && a.powerZones.sum() > 0, it + 14f) } else null,
            last(g, a, paint)?.let { 3 to it },
        )
        val room = height - 78f - 34f - over - artTop - (if (g.story) 420f else if (ring) 400f else if (g.small) 270f else 330f)
        var used = 0f; val shown = parts.takeWhile { (_, p) -> used += p.gap + p.height; used <= room }.sortedBy { it.first }.map { it.second }
        val base = height - 78f - 34f - shown.sumOf { (it.gap + it.height).toDouble() }.toFloat()

        // Motiv
        when {
            route != null -> route(g, route, a, e, tiles, artTop, base - over, base - over + 26f, legend = false, paint = ::paintF, edge = 46f)
            lift -> roll(g, a.exercises, artTop + 24f, base - over - 10f)
            else -> clock(g, a, e, heroes.first(), artTop, base - (if (g.small) 128f else 150f), ::paintF, legend = !g.story)
        }

        // Kopf nach dem Motiv, damit er über der Karte liegt
        val kw = g.caps(a.sportName.ifBlank { Share.sportNames[a.sport] ?: "" }, M, top, 25f, k.accent); g.caps(a.dateLine, M + kw + 20f, top, 25f, k.sub)
        val lw = g.width("atmeo", 42f, g.num); g.text("atmeo", r - lw, top + 4f, 42f, k.ink, g.num); g.logo(r - lw - 52f, top - 33f, 46f, k.ink)
        var ty = top + 34f + size * 0.84f
        lines.forEach { g.text(it, M - 3f, ty, size, k.ink, g.num, maxW = W - 2 * M); ty += size * 0.98f }
        if (award != null) g.caps(award, M, ty - size * 0.84f + 40f, 22f, k.accent, maxW = W - 2 * M)

        // Die großen Werte auf einer Linie; im Zifferblatt steht der erste schon in der Mitte
        val first = heroes.first()
        val x = if (ring) M else { val fit = min(gs, gs * (W - 2 * M) * 0.62f / (g.width(first.value, gs, g.num) + g.width(first.unit, gs * 0.32f, g.semi))); g.value(g.shown(first), first.unit, M - 5f, base, fit, fit * 0.32f); M + g.valueWidth(first.value, first.unit, fit, fit * 0.32f) + 64f }
        columns(g, lead, x, r, base, if (g.story) 88f else 76f, emptyList())
        if (shown.isNotEmpty()) g.hair(base + 34f)
        var y = base + 34f; shown.forEach { it.draw(y + it.gap); y += it.gap + it.height }
        sign(g)
        return bmp
    }

    /** Messwert → Farbe. Rad mit bekannter FTP: echte Leistungszonen, sonst fließend von locker nach hart. */
    internal fun painter(a: ActivityShare, e: Effort?, k: Look): (Double) -> Int {
        val ftp = a.ftp?.takeIf { it > 0 && a.sport == "ride" && a.trace?.has(a.trace.watts) == true }
        return { v -> if (ftp != null) k.zone(Share.powerZone(v, ftp), 7) else if (e == null) Ramps.tone(k.ramp, 0.66f) else k.tone(((v - e.from) / (e.to - e.from)).toFloat()) }
    }
    /** Dasselbe für die Anstrengung [f] von 0 bis 1; ohne Messwerte die Farbe der Sportart. */
    internal fun paintF(e: Effort?, k: Look, paint: (Double) -> Int, f: Float): Int = if (e == null) Ramps.tone(k.ramp, 0.66f) else paint(e.from + f * (e.to - e.from))

    /** Verlauf: Striche für die Anstrengung, darüber der Puls als Linie. */
    private fun course(g: Kit, d: RideStream.Data, e: Effort, y0: Float, paint: (Float) -> Int) {
        val k = g.k; val r = W - M; val n = 156; val dx = (r - M) / n; val b = y0 + 208f; val pulse = !e.pulse && d.has(d.hr); val st = y0 + if (pulse) 104f else 44f
        val lab = g.caps(e.label, M, y0 + 8f, 21f, k.ink); legendAt(g, e, M + lab + 22f, y0 + 8f, paint)
        for (i in 0 until n) if ((i + 0.5f) / n <= g.at) { val f = e.at((i + 0.5) / n); bar(g, M + (i + 0.5f) * dx, b - (0.10f + 0.90f * f) * (b - st), b, dx, paint(f)) }
        if (pulse) {
            val raw = RideStream.buckets(d, d.hr, n); val s = raw.indices.map { i -> (i - 2..i + 2).mapNotNull { raw.getOrNull(it) }.takeIf { it.isNotEmpty() }?.average() }
            val v = s.filterNotNull(); val lo = v.minOrNull() ?: 0.0; val hi = v.maxOrNull() ?: 0.0; val t0 = y0 + 40f; val t1 = y0 + 112f
            fun yOf(h: Double) = (t1 - (h - lo) / (hi - lo).coerceAtLeast(1.0) * (t1 - t0)).toFloat()
            val path = Path(); var on = false
            s.forEachIndexed { i, h -> if (h == null || (i + 0.5f) / n > g.at) on = false else { val px = M + (i + 0.5f) * dx; if (on) path.lineTo(px, yOf(h)) else path.moveTo(px, yOf(h)); on = true } }
            g.stroke(k.bg, 11f); g.c.drawPath(path, g.p); g.stroke(k.ink, 4.5f); g.c.drawPath(path, g.p)
            val im = s.indexOfFirst { it == hi }
            if (im >= 0 && (im + 0.5f) / n <= g.at) { val px = M + (im + 0.5f) * dx; g.fill(k.bg); g.c.drawCircle(px, yOf(hi), 10f, g.p); g.fill(k.ink); g.c.drawCircle(px, yOf(hi), 7f, g.p) }
            val max = Math.round(d.hr.filterNotNull().max()); val pw = g.caps(t("Puls max. $max", "Max HR $max"), r, y0 + 8f, 20f, k.ink, Paint.Align.RIGHT)
            g.fill(k.ink); g.c.drawCircle(r - pw - 16f, y0 + 1f, 6f, g.p)
        }
        g.caps("0:00", M, b + 32f, 19f); g.caps(RideStream.clock(d.duration / 2.0), (M + r) / 2, b + 32f, 19f, k.sub, Paint.Align.CENTER); g.caps(RideStream.clock(d.duration.toDouble()), r, b + 32f, 19f, k.sub, Paint.Align.RIGHT)
    }

    /** Zonen als hundert Striche, einer je Prozent. */
    private fun strip(g: Kit, z: List<Double>, power: Boolean, y: Float) {
        val k = g.k; val w = W - 2 * M; val dx = w / 100; val pct = z.map { it / z.sum() * 100 }; val ends = pct.runningFold(0.0) { q, v -> q + v }.drop(1)
        g.caps(if (power) t("Leistungszonen", "Power zones") else t("Pulszonen", "Heart rate zones"), M, y - 14f, 20f, k.ink)
        for (i in 0 until 100) if (i < g.at * 100) { val q = ends.indexOfFirst { i + 0.5 <= it }.let { if (it < 0) z.lastIndex else it }; g.stroke(k.zone(q, z.size), dx * 0.5f); g.c.drawLine(M + (i + 0.5f) * dx, y + 10f, M + (i + 0.5f) * dx, y + 42f, g.p) }
        pct.forEachIndexed { i, v -> val x = M + i * w / z.size
            g.fill(k.zone(i, z.size)); g.c.drawRoundRect(RectF(x, y + 68f, x + 8f, y + 88f), 4f, 4f, g.p)
            val zw = g.caps("Z${i + 1}", x + 18f, y + 88f, 20f); g.text("${Math.round(v * g.at)} %", x + 28f + zw, y + 89f, 30f, k.ink, g.num) }
    }

    /** Letzter Abschnitt: Intervalle, sonst Schwimm-Serien, sonst Kilometer beim Laufen, sonst das Höhenprofil. */
    private fun last(g: Kit, a: ActivityShare, paint: (Double) -> Int): Part? {
        val k = g.k; val d = a.trace; val run = a.sport == "run"
        fun cells(v: List<Double>, head: (Int) -> String, foot: (Int) -> String, color: ((Int) -> Int)? = null): List<Cell> {
            val lo = v.min(); val span = (v.max() - lo).coerceAtLeast(1e-6)
            return v.indices.map { i -> val f = ((v[i] - lo) / span).toFloat(); Cell(head(i), f, foot(i), color?.invoke(i) ?: k.tone(0.25f + 0.75f * f)) }
        }
        val reps = a.reps?.reps?.takeIf { x -> x.size in 2..10 && x.all { (if (run) it.kmh else it.watts) != null } }
        if (reps != null) {
            val v = reps.map { (if (run) it.kmh else it.watts) ?: 0.0 }
            return blocks(g, t("Intervalle", "Intervals"), a.reps.label, if (run) "/km" else "Watt",
                cells(v, { if (run) RideStream.pace(v[it]) else "${Math.round(v[it])}" }, { i -> reps[i].hr?.let { "${Math.round(it)} bpm" } ?: "" }, { paint(v[it]) }))
        }
        val sets = a.sets.filter { it.per100 != null && it.per100 > 0 }.takeIf { it.size in 2..8 }
        if (sets != null) return blocks(g, t("Serien", "Sets"), "", "/100 m", cells(sets.map { -it.per100!! }, { RideStream.clock(sets[it].per100!!) }, { "${sets[it].count} × ${sets[it].meters}" }))
        val km = if (run && d != null) RideStream.splits(d).filter { it.km > 0 && it.sec > 0 } else emptyList()
        if (km.size >= 2) {
            val step = listOf(1, 2, 3, 5, 10).firstOrNull { km.size <= it * 12 } ?: 20
            val groups = km.chunked(step); val v = groups.map { x -> x.sumOf { it.km } / x.sumOf { it.sec } * 3600 }
            return blocks(g, t("Kilometer", "Kilometres"), if (step == 1) "" else t("je $step km", "every $step km"), "/km", cells(v, { RideStream.pace(v[it]) }, { "${groups[it].last().index}" }, { paint(v[it]) }))
        }
        val alt = d?.alt?.filterNotNull().orEmpty()
        if (d == null || !d.has(d.alt) || alt.max() - alt.min() < 15) return null
        return Part(57f, 188f) { y ->
            val n = 156; val dx = (W - 2 * M) / n; val b = y + 154f; val st = y + 40f; val col = Ramps.tone(k.ramp, 0.55f)
            val raw = RideStream.buckets(d, d.alt, n); val s = raw.indices.map { i -> (i - 1..i + 1).mapNotNull { raw.getOrNull(it) }.takeIf { it.isNotEmpty() }?.average() }
            val v = s.filterNotNull(); val lo = v.minOrNull() ?: 0.0; val hi = v.maxOrNull() ?: 0.0
            g.caps(t("Höhe", "Elevation"), M, y, 21f, k.ink); g.caps("${Math.round(lo)}–${Math.round(hi)} m", W - M, y, 20f, k.sub, Paint.Align.RIGHT)
            s.forEachIndexed { i, h -> if (h != null && (i + 0.5f) / n <= g.at) bar(g, M + (i + 0.5f) * dx, b - (0.15f + 0.85f * ((h - lo) / (hi - lo).coerceAtLeast(1.0)).toFloat()) * (b - st), b, dx, col) }
            val far = d.km.filterNotNull().lastOrNull(); g.caps("0", M, b + 32f, 19f); if (far != null) g.caps("${ShareReport.f1(far)} km", W - M, b + 32f, 19f, k.sub, Paint.Align.RIGHT)
        }
    }

    /** Strichblöcke nebeneinander: je höher, desto schneller; der beste Wert in der Akzentfarbe. */
    private fun blocks(g: Kit, title: String, label: String, unit: String, cells: List<Cell>) = Part(57f, 188f) { y ->
        val k = g.k; val r = W - M; val b = y + 154f; val gap = if (cells.size > 8) 20f else 26f; val w = min((r - M - gap * (cells.size - 1)) / cells.size, 200f)
        val tw = g.caps(title, M, y, 21f, k.ink); if (label.isNotEmpty()) g.caps(label, M + tw + 18f, y, 21f, k.accent)
        g.caps(unit, r, y, 20f, k.sub, Paint.Align.RIGHT)
        val best = cells.indices.maxBy { cells[it].f }; val fs = min(46f, w * 0.40f); val st = y + 40f + fs; val m = (w / 9f).toInt().coerceAtLeast(4); val dx = w / m
        cells.forEachIndexed { i, cell ->
            val l = M + i * (w + gap); val y1 = b - (0.35f + 0.65f * cell.f) * (b - st)
            if (g.at < 1f && (i + 1f) / cells.size > g.at + 1e-3f) return@forEachIndexed
            for (j in 0 until m) bar(g, l + (j + 0.5f) * dx, y1, b, dx, cell.color)
            g.text(cell.head, l + w / 2, y1 - 16f, fs, if (i == best) k.accent else k.ink, g.num, Paint.Align.CENTER)
            if (cell.foot.isNotEmpty()) { var z = 19f; while (g.capsWidth(cell.foot, z) > w + gap - 8f && z > 12f) z -= 1f; g.caps(cell.foot, l + w / 2, b + 34f, z, k.sub, Paint.Align.CENTER) }
        }
    }

    /** Ein senkrechter Strich, der nach unten ausläuft. */
    private fun bar(g: Kit, x: Float, y: Float, b: Float, dx: Float, color: Int) {
        g.stroke(color, dx * 0.52f); g.p.shader = LinearGradient(0f, y, 0f, b, color, alpha(color, if (g.k.paper) 0x50 else 0x38), Shader.TileMode.CLAMP)
        g.c.drawLine(x, y, x, b, g.p); g.p.shader = null
    }

    internal fun legendAt(g: Kit, e: Effort, x: Float, y: Float, paint: (Float) -> Int, color: Int = g.k.sub) {
        val lw = g.caps(e.lo, x, y, 20f, color); val x0 = x + lw + 12f
        for (i in 0 until 24) { g.fill(paint(i / 23f)); g.c.drawRect(x0 + i * 5f, y - 13f, x0 + i * 5f + 3f, y - 1f, g.p) }
        g.caps(e.hi, x0 + 132f, y, 20f, color)
    }

    internal fun contours(g: Kit, xy: List<Pair<Float, Float>>, t: Float, b: Float) = Contours.of(xy, W, t, b).forEach { l ->
        g.stroke(alpha(if (g.k.paper) g.k.ramp[2] else g.k.ramp[1], ((if (l.major) 0x70 else 0x40) * l.fade * l.fade).toInt()), if (l.major) 2.2f else 1.6f)
        g.c.drawLines(l.pts, g.p)
    }

    /** Höhenlinien um [xy] zwischen [y0] und [y1], oben bis [soft] und unten weich eingeblendet. */
    internal fun land(g: Kit, xy: List<Pair<Float, Float>>, y0: Float, soft: Float, y1: Float) {
        g.c.saveLayer(0f, y0, W, y1, null); contours(g, xy, y0, y1)
        fun fade(a: Float, z: Float) { g.p.reset(); g.p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
            g.p.shader = LinearGradient(0f, a, 0f, z, 0xFF000000.toInt(), 0, Shader.TileMode.CLAMP); g.c.drawRect(0f, minOf(a, z), W, maxOf(a, z), g.p) }
        fade(y0, soft); fade(y1, y1 - 110f); g.c.restore()
    }

    internal fun route(g: Kit, pts: List<RouteShape.Point>, a: ActivityShare, e: Effort?, tiles: MapTiles.Source?, t: Float, b: Float, clip: Float, legend: Boolean, paint: (Float) -> Int = g.k::tone, edge: Float? = null) {
        val k = g.k; val pad = edge ?: if (g.small) 40f else 70f
        // Karte über die ganze Breite, läuft oben und unten in den Grund aus
        val mt = 0f; val mb = clip + 40f
        val view = if (tiles != null) MapTiles.view(pts, W, b - t, if (edge != null) edge else pad + 40f) else null
        val full = view?.taller(t - mt, mb - mt)
        val ready = g.play?.xy
        val images = if (ready != null) null else full?.let { v -> tiles?.load(v.tiles)?.takeIf { it.isNotEmpty() && it.size == v.tiles.size } }
        val xy = ready ?: (if (images != null && view != null) pts.map { view.at(it) } else RouteShape.project(pts, W - 2 * M + 40f, b - t, pad).map { (x, y) -> x + M - 20f to y }).map { (x, y) -> x to t + y }
        if (xy.size < 2) return
        g.play?.let { it.xy = xy; if (ready == null) it.mapped = images != null }
        val mapped = g.play?.mapped ?: (images != null)
        still(g) { if (images != null && full != null) {
            g.p.reset(); g.p.isFilterBitmap = true; g.p.colorFilter = ShareReport.mapFilter(!k.paper)
            images.forEach { (tile, img) -> fun px(v: Float) = Math.round(v)
                g.c.drawBitmap(img, null, android.graphics.Rect(px(full.edgeX(tile.x)), px(mt + full.edgeY(tile.y)), px(full.edgeX(tile.x + 1)), px(mt + full.edgeY(tile.y + 1))), g.p) }
            fun veil(y0: Float, y1: Float, a0: Int, a1: Int) { g.fill(k.bg); g.p.shader = LinearGradient(0f, y0, 0f, y1, alpha(k.bg, a0), alpha(k.bg, a1), Shader.TileMode.CLAMP); g.c.drawRect(0f, y0, W, y1, g.p); g.p.shader = null }
            g.fill(alpha(k.bg, 0x30)); g.c.drawRect(0f, mt, W, mb, g.p)
            veil(0f, t * 0.55f, 0xFF, 0xF0); veil(t * 0.55f, t + 120f, 0xF0, 0); veil(b - 170f, mb, 0, 0xFF)
            g.fill(k.bg); g.c.drawRect(0f, mb, W, g.height.toFloat(), g.p)
        } else {
            // Linien laufen oben und unten weich aus, statt an einer Kante zu enden
            land(g, xy, t - 70f, t + 70f, clip + 20f)
        } }
        val lw = if (g.small) 9f else 12f
        val cum = DoubleArray(pts.size); for (i in 1 until pts.size) cum[i] = cum[i - 1] + RouteShape.meters(pts[i - 1], pts[i])
        // Beim Abspielen: bis hierher ist die Strecke gefahren, der Rest ist nur angedeutet
        val done = if (g.at >= 1f) cum.last() else g.play!!.way * (a.trace?.km?.lastOrNull { it != null }?.times(1000) ?: (cum.last() + 2 * a.routeFromM)) - a.routeFromM
        val here = xy.indices.last { it == 0 || cum[it] <= done }
        val tip = xy.getOrNull(here + 1)?.takeIf { done > 0 }?.let { n -> val f = ((done - cum[here]) / (cum[here + 1] - cum[here]).coerceAtLeast(1e-6)).toFloat().coerceIn(0f, 1f); xy[here].first + (n.first - xy[here].first) * f to xy[here].second + (n.second - xy[here].second) * f }
        val line = xy.take(here + 1) + listOfNotNull(tip)
        fun trace(p: List<Pair<Float, Float>>) = Path().apply { moveTo(p[0].first, p[0].second); p.drop(1).forEach { (x, y) -> lineTo(x, y) } }
        if (here < xy.lastIndex) { g.stroke(alpha(k.ink, 0x38), 3f); g.c.drawPath(trace(xy), g.p) }
        val path = trace(line)
        if (!k.paper) { g.stroke(alpha(k.ramp[2], 0x5A), lw * 2.2f); g.p.maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL); g.c.drawPath(path, g.p) }
        g.stroke(k.bg, lw * 2f); g.c.drawPath(path, g.p)
        for (i in 1 until line.size) {
            val f = e?.byKm?.invoke((a.routeFromM + (cum[i] + cum[i - 1]) / 2) / 1000) ?: 0.66f
            g.stroke(paint(f), lw); g.c.drawLine(line[i - 1].first, line[i - 1].second, line[i].first, line[i].second, g.p)
        }
        // Kilometer als feine Striche quer zur Strecke mit kleiner Zahl außen
        val km = (a.routeFromM + cum.last()) / 1000
        val step = listOf(1, 2, 5, 10, 20, 25, 50, 100).firstOrNull { km / it <= 7.5 } ?: 200
        val cx = xy.map { it.first }.average().toFloat(); val cy = xy.map { it.second }.average().toFloat()
        for (m in step..km.toInt() step step) {
            val at = m * 1000 - a.routeFromM; if (at < 0 || at > done) continue
            val i = cum.indexOfFirst { it >= at }.takeIf { it > 0 } ?: continue
            val f = ((at - cum[i - 1]) / (cum[i] - cum[i - 1]).coerceAtLeast(1e-6)).toFloat()
            val x = xy[i - 1].first + (xy[i].first - xy[i - 1].first) * f; val y = xy[i - 1].second + (xy[i].second - xy[i - 1].second) * f
            val i0 = maxOf(0, i - 3); val i1 = min(xy.lastIndex, i + 3); var nxv = -(xy[i1].second - xy[i0].second); var nyv = xy[i1].first - xy[i0].first
            val n = hypot(nxv, nyv).coerceAtLeast(1e-3f); nxv /= n; nyv /= n
            if (nxv * (x - cx) + nyv * (y - cy) < 0) { nxv = -nxv; nyv = -nyv }
            val tx = x + nxv * 46f; val ty = y + nyv * 46f
            if (xy.any { hypot(it.first - tx, it.second - ty) < 22f }) continue
            g.stroke(k.ink, 2.5f); g.c.drawLine(x + nxv * 12f, y + nyv * 12f, x + nxv * 26f, y + nyv * 26f, g.p)
            g.text("$m", tx, ty + 9f, 27f, k.ink, g.semi, Paint.Align.CENTER)
        }
        if (a.routeMarkers) {
            g.fill(k.bg); g.c.drawCircle(xy[0].first, xy[0].second, lw * 1.5f, g.p); g.stroke(k.ink, 4f); g.c.drawCircle(xy[0].first, xy[0].second, lw * 1.3f, g.p)
        }
        if (g.play != null) rider(g, line.last().first, line.last().second, lw)
        if (legend && e != null) legend(g, e, W - M, clip - 2f)
        // Pflicht-Hinweis der Kartendaten
        if (mapped) g.text(MapTiles.credit, W - M, clip - (if (legend && e != null) 34f else 20f), 19f, k.sub, Typeface.create("sans-serif", Typeface.NORMAL), Paint.Align.RIGHT)
    }

    /** Der helle Punkt, der beim Abspielen mitfährt; verschwindet, wenn die Karte fertig ist. */
    internal fun rider(g: Kit, x: Float, y: Float, lw: Float) {
        val a = 1f - (g.play?.rest ?: 1f); if (a <= 0f) return
        fun v(x: Int) = (x * a).toInt()
        g.fill(alpha(g.k.ink, v(0x66))); g.p.maskFilter = BlurMaskFilter(lw * 1.6f, BlurMaskFilter.Blur.NORMAL); g.c.drawCircle(x, y, lw * 2f, g.p)
        g.fill(alpha(g.k.bg, v(0xFF))); g.c.drawCircle(x, y, lw * 1.35f, g.p); g.fill(alpha(g.k.ink, v(0xFF))); g.c.drawCircle(x, y, lw * 1.0f, g.p)
    }

    /** Höhenprofil aus Strichen über die ganze Breite, gefärbt nach Anstrengung; ohne Höhen zeigt die Länge die Anstrengung. */
    private fun ridge(g: Kit, d: RideStream.Data, a: ActivityShare, e: Effort?, t: Float, b: Float) {
        val k = g.k; val n = 156; val dx = (W - 2 * M) / n
        val alt = d.alt.filterNotNull(); val hills = d.has(d.alt) && alt.max() - alt.min() >= 15
        val s = if (hills) RideStream.buckets(d, d.alt, n).let { x -> x.indices.map { i -> (i - 1..i + 1).mapNotNull { x.getOrNull(it) }.takeIf { it.isNotEmpty() }?.average() } } else (0 until n).map { (e?.at?.invoke(it / n.toDouble()) ?: 0.5f).toDouble() }
        val v = s.filterNotNull(); if (v.isEmpty()) return
        val lo = v.min(); val hi = v.max(); val top = t + 56f
        s.forEachIndexed { i, x ->
            val y = x?.takeIf { (i + 0.5f) / n <= g.at } ?: return@forEachIndexed
            val h = ((y - lo) / (hi - lo).coerceAtLeast(1e-6)).toFloat() * 0.80f + 0.20f; val f = e?.at?.invoke((i + 0.5) / n) ?: 0.6f
            val px = M + (i + 0.5f) * dx; val y1 = b - h * (b - top)
            g.stroke(k.tone(f), dx * 0.52f)
            g.p.shader = LinearGradient(0f, y1, 0f, b, k.tone(f), alpha(k.tone(f), if (k.paper) 0x50 else 0x38), Shader.TileMode.CLAMP)
            g.c.drawLine(px, y1, px, b, g.p); g.p.shader = null
        }
        g.caps(if (hills) t("Höhe ${Math.round(lo)}–${Math.round(hi)} m", "Elevation ${Math.round(lo)}–${Math.round(hi)} m") else t("Verlauf", "Timeline"), M, t + 22f, 20f)
        if (e != null) legend(g, e, W - M, t + 22f)
    }

    // ---------- Zifferblatt ----------

    /** Ein Strich im Zifferblatt: Lage [at] 0..1 im Uhrzeigersinn ab oben, Länge [len] 0..1, Farbton [tone] 0..1 oder feste [color]. */
    private class Tick(val at: Float, val len: Float, val tone: Float, val color: Int? = null, val stack: List<Pair<Int, Float>> = emptyList())

    private fun swimLegend(sw: SwimWave.Trace): Effort {
        val p = sw.lengths.map { it.per100 }.sorted()
        return Effort("Pace", RideStream.clock(p[(p.size * 0.95).toInt().coerceAtMost(p.lastIndex)]), RideStream.clock(p[(p.size * 0.03).toInt()]) + if (sw.yards) " /100 yd" else " /100 m", { 0f }, { 0f })
    }

    /** Eine Bahn = ein Strich; Serien durch kleine Lücken getrennt. */
    private fun lengths(sw: SwimWave.Trace, sets: List<SwimWave.SetRow>): List<Tick> {
        val n = sw.lengths.size; val p = sw.lengths.map { it.per100 }; val q = p.sorted()
        val fast = q[(n * 0.03).toInt()]; val slow = q[(n * 0.95).toInt().coerceAtMost(n - 1)]; val span = (slow - fast).coerceAtLeast(6.0)
        val meters = sets.sumOf { it.count * it.meters }; val per = meters / n.toDouble()
        val breaks = if (meters == 0) emptySet() else buildSet { var x = 0.0; sets.forEach { s -> repeat(s.count) { x += s.meters / per; add(Math.round(x).toInt()) } } } - n
        val gap = if (breaks.size in 1..40) 0.9f else 0f
        val total = n + gap * (breaks.size + 1)
        var x = 0f
        return p.mapIndexed { i, s -> if (i in breaks) x += gap; val f = ((slow - s) / span).toFloat().coerceIn(0f, 1f); Tick((x + 0.5f) / total, 0.22f + 0.78f * f, f).also { x += 1f } }
    }

    private fun dial(g: Kit, top: Float, b: Float, ticks: List<Tick>, mid: ShareReport.Stat, label: String, e: Effort? = null, seconds: Int? = null, inner: Float = 0.66f, paint: ((Float) -> Int)? = null) {
        val k = g.k; val low = if (e != null) 48f else 0f; val t = top + if (g.small) 16f else 0f
        val r1 = min((b - t - low) / 2 - 6f, (W - 2 * M) / 2 + 26f); val cx = W / 2; val cy = t + (b - low - t) / 2; val r0 = r1 * inner
        val w = (2 * PI * r0 / (1f / ticks.zipWithNext { a, c -> c.at - a.at }.filter { it > 0 }.ifEmpty { listOf(0.02f) }.min())).toFloat() * 0.5f
        g.stroke(k.hair, 2f); g.c.drawCircle(cx, cy, r0 - 22f, g.p)
        ticks.forEach { q ->
            if (q.at > g.at) return@forEach
            val an = q.at * 2 * PI - PI / 2; val c = cos(an).toFloat(); val s = sin(an).toFloat()
            if (q.stack.isEmpty()) {
                val out = r0 + (r1 - r0) * q.len
                g.stroke(q.color ?: k.tone(q.tone), w.coerceIn(3f, 16f)); g.c.drawLine(cx + c * r0, cy + s * r0, cx + c * out, cy + s * out, g.p)
            } else {
                var from = r0
                q.stack.forEach { (color, len) -> val to = from + (r1 - r0) * len
                    if (to - from > 1.5f) { g.stroke(color, w.coerceIn(3f, 16f), Paint.Cap.BUTT); g.c.drawLine(cx + c * from, cy + s * from, cx + c * (to - 2f), cy + s * (to - 2f), g.p) }; from = to }
            }
        }
        // Zeitmarken innen
        if (seconds != null) {
            val every = listOf(300, 600, 900, 1800, 3600, 7200).firstOrNull { seconds / it <= 6 } ?: 14400
            for (m in 0 until seconds step every) { val an = m / seconds.toDouble() * 2 * PI - PI / 2
                g.stroke(k.ink, 3f); g.c.drawLine(cx + (cos(an) * (r0 - 32f)).toFloat(), cy + (sin(an) * (r0 - 32f)).toFloat(), cx + (cos(an) * (r0 - 22f)).toFloat(), cy + (sin(an) * (r0 - 22f)).toFloat(), g.p)
                if (!g.small && r0 >= 175f) g.text(if (every >= 3600) "${m / 3600} h" else "${m / 60}", cx + (cos(an) * (r0 - 56f)).toFloat(), cy + (sin(an) * (r0 - 56f)).toFloat() + 8f, 24f, k.sub, g.semi, Paint.Align.CENTER) }
        }
        val room = (r0 - 22f) * 2 * (if (seconds != null) 0.66f else 0.80f)
        var size = r0 * 0.78f
        while (g.width(mid.value, size, g.num) + (if (mid.unit.isEmpty()) 0f else g.width(mid.unit, size * 0.28f, g.semi) + size * 0.07f) > room) size -= 4f
        g.value(g.shown(mid), mid.unit, cx, cy + size * 0.30f, size, size * 0.28f, center = true)
        // Beschriftung so schmal, dass sie an dieser Stelle in den Kreis passt
        val dy = size * 0.30f + (if (g.small) 40f else 54f); val chord = 2 * sqrt(((r0 - 22f) * (r0 - 22f) - dy * dy).coerceAtLeast(3600f)) * 0.82f
        var ls = if (g.small) 19f else 24f; while (g.capsWidth(label, ls) > chord && ls > 14f) ls -= 1f
        g.caps(label, cx, cy + dy, ls, k.sub, Paint.Align.CENTER, chord)
        if (e != null) { val total = g.capsWidth(e.label, 20f) + g.capsWidth(e.lo, 20f) + g.capsWidth(e.hi, 20f) + 166f; legend(g, e, cx + total / 2, b - 4f, paint ?: g.k::tone) }
    }

    /** Ohne Verlauf und Strecke: die große Zahl in ruhigen Ringen. */
    private fun plain(g: Kit, t: Float, b: Float, mid: ShareReport.Stat) {
        val cy = (t + b) / 2; val r = min((b - t) / 2, W / 2 - 60f)
        for (i in 0 until 16) { g.stroke(alpha(g.k.ramp[1], (0x90 * (1 - i / 17f)).toInt()), 2f); g.c.drawCircle(W / 2, cy, r * (0.62f + i * 0.025f), g.p) }
        val size = r * 0.44f; g.value(mid.value, mid.unit, W / 2, cy + size * 0.3f, size, size * 0.3f, center = true)
    }

    // ---------- Kraft ----------

    /** Übungen wie eine Notenrolle: jeder Satz ein Strich, Länge = Wiederholungen (oder Sekunden), Farbe = Gewicht. */
    private fun roll(g: Kit, all: List<ActivityShare.Exercise>, top: Float, b: Float) {
        val k = g.k; val fit = ((b - top) / 68f).toInt().coerceAtLeast(2); val list = if (all.size <= fit) all else all.take(fit - 1)
        val more = all.size - list.size; val lines = list.size + if (more > 0) 0.6f else 0f
        val row = ((b - top) / lines).coerceAtMost(128f); val y0 = top + ((b - top) - row * lines) / 2
        if (more > 0) g.caps(t("+ $more weitere", "+ $more more"), M, y0 + row * list.size + 26f, 21f)
        val gap = 12f; val widest = list.maxOf { e -> e.sets.sumOf { it.amount.toDouble() } }.toFloat(); val most = list.maxOf { it.sets.size }
        val unit = (W - 2 * M - gap * (most - 1)) / widest
        val kgs = list.flatMap { it.sets.mapNotNull { s -> s.kg } }; val lo = kgs.minOrNull() ?: 0.0; val hi = kgs.maxOrNull() ?: 0.0
        fun kg(v: Double) = (if (v % 1 == 0.0) "${v.toInt()}" else ShareReport.f1(v)) + " kg"
        list.forEachIndexed { i, e ->
            val y = y0 + i * row; val max = e.sets.mapNotNull { it.kg }.maxOrNull()?.takeIf { it > 0 }
            val rw = if (max != null) g.text(kg(max), W - M, y + 30f, 32f, k.sub, g.semi, Paint.Align.RIGHT) else 0f
            g.text(e.name, M, y + 30f, 32f, k.ink, g.semi, maxW = W - 2 * M - rw - 30f)
            var x = M; val h = (row - 62f).coerceIn(12f, 40f); val inside = h >= 26f
            e.sets.forEach { s ->
                val w = (s.amount * unit).coerceAtLeast(if (inside) h * 1.25f else h)
                val f = if (hi > lo) 0.18f + 0.58f * (((s.kg ?: lo) - lo) / (hi - lo)).toFloat() else 0.6f
                g.fill(k.tone(f)); g.c.drawRoundRect(RectF(x, y + 44f, x + w, y + 44f + h), 8f, 8f, g.p)
                // Zahl der Wiederholungen im Balken: Kräftige Töne tragen die Grundfarbe der Karte, schwache die Schriftfarbe
                if (inside) g.text("${s.amount}", x + 12f, y + 44f + h / 2 + h * 0.25f, h * 0.70f, if (f > 0.42f) k.bg else k.ink, g.num)
                x += w + gap
            }
        }
    }

    // ---------- Woche ----------

    /** Sieben Bögen, außen Montag: Länge = Trainingszeit, Farbe = Sportart. */
    fun week(ctx: Context, w: WeekShare, paper: Boolean = false, height: Int = Share.H): Bitmap = poster(ctx, "ride", paper, height, t("Woche ${w.weekNo}", "Week ${w.weekNo}"), w.range, t("Meine Trainingswoche", "My training week"), null,
        w.sports.filter { it.second > 0 }.take(4).map { ShareReport.Stat(Share.sportNames[it.first] ?: "", Share.hm(it.second * 60), "h") }, w.sports.filter { it.second > 0 }.map { it.first }, w.badges) { g, t0, b ->
        val t = t0 + if (g.story) 0f else 22f
        val k = g.k; val r1 = min((b - t) / 2, (W - 2 * M) / 2 + 10f) - 8f; val cx = W / 2; val cy = (t + b) / 2
        val max = (w.days.maxOfOrNull { it.second.values.sum() } ?: 0.0).coerceAtLeast(60.0); val gap = r1 * 0.076f; val lw = gap * 0.52f
        w.days.take(7).forEachIndexed { i, (name, m) ->
            val r = r1 - i * gap - lw / 2; val sum = m.values.sum(); val oval = RectF(cx - r, cy - r, cx + r, cy + r)
            g.stroke(k.hair, 2f); g.c.drawArc(oval, -90f, 270f, false, g.p)
            var at = -90f
            listOf("ride", "run", "swim", "strength", "other").forEach { key -> val v = m[key]?.takeIf { it > 0 } ?: return@forEach
                val sweep = (v / max * 262).toFloat(); g.stroke(k.sport(key), lw, Paint.Cap.BUTT); g.c.drawArc(oval, at, (sweep - 0.8f).coerceAtLeast(1.5f), false, g.p); at += sweep }
            val ty = cy - r + 8f
            val vw = g.text(if (sum > 0) Share.hm(sum) else "–", cx - 20f, ty, if (g.small) 22f else 29f, if (sum > 0) k.ink else k.sub, g.semi, Paint.Align.RIGHT)
            g.caps(name, cx - 20f - maxOf(vw, 50f) - 14f, ty - 1f, if (g.small) 15f else 19f, k.sub, Paint.Align.RIGHT)
        }
        val r0 = r1 - 7 * gap; var size = r0 * 0.86f; val v = Share.hm(w.hours * 60)
        while (g.width(v, size, g.num) + g.width("h", size * 0.3f, g.semi) + size * 0.07f > r0 * 1.62f) size -= 3f
        g.value(v, "h", cx, cy + size * 0.28f, size, size * 0.3f, center = true)
        g.caps(t("${w.sessions} Einheiten", "${w.sessions} sessions"), cx, cy + size * 0.28f + (if (g.small) 34f else 50f), if (g.small) 16f else 22f, k.sub, Paint.Align.CENTER, r0 * 1.5f)
    }

    // ---------- Jahr ----------

    /** Zwölf Monate als Zifferblatt: jeder Monat ein Bündel gleich langer Striche, gestapelt nach Sportart. */
    fun year(ctx: Context, d: YearShare, paper: Boolean = false, height: Int = Share.H): Bitmap = poster(ctx, "ride", paper, height, t("Jahresrückblick", "Year in review"), "${d.year}", t("Mein Sportjahr ${d.year}", "My ${d.year} in sport"), null,
        d.sports.filter { it.second > 0 }.take(4).map { ShareReport.Stat(Share.sportNames[it.first] ?: "", ShareReport.int(it.second), "h") }, d.sports.filter { it.second > 0 }.map { it.first }) { g, t, b ->
        val k = g.k; val per = 12; val max = (d.months.maxOfOrNull { it.values.sum() } ?: 0.0).coerceAtLeast(1.0)
        val slots = 12 * (per + 2)
        val ticks = d.months.take(12).flatMapIndexed { m, v -> List(per) { i ->
            Tick((m * (per + 2) + i + 1.5f) / slots, 1f, 1f, k.hair, listOf("ride", "run", "swim", "strength", "other").mapNotNull { key -> v[key]?.takeIf { it > 0 }?.let { k.sport(key) to (it / max).toFloat() } }) } }
        val lift = if (g.small) 26f else 44f
        dial(g, t + lift, b - lift, ticks, ShareReport.Stat("", ShareReport.int(d.hours), "h"), t("${d.sessions} Einheiten", "${d.sessions} sessions"), inner = 0.46f)
        val r1 = min((b - t - 2 * lift) / 2 - 6f, (W - 2 * M) / 2 + 26f); val cy = (t + b) / 2
        d.months.take(12).forEachIndexed { m, v -> val an = (m + 0.5) / 12 * 2 * PI - PI / 2
            val r = r1 * 0.46f + (r1 * 0.54f) * (v.values.sum() / max).toFloat() + (if (g.small) 20f else 30f)
            g.text("JFMAMJJASOND"[m].toString(), W / 2 + (cos(an) * r).toFloat(), cy + (sin(an) * r).toFloat() + 10f, if (g.small) 22f else 28f, k.sub, g.semi, Paint.Align.CENTER) }
    }

    // ---------- Rennergebnis ----------

    fun result(ctx: Context, r: Analysis.RaceResult, event: String, year: Int, paper: Boolean = false, height: Int = Share.H): Bitmap {
        val sportOf = mapOf("swim" to "swim", "bike" to "ride", "run" to "run")
        val parts = r.splits.mapNotNull { s -> ShareReport.seconds(s.time)?.takeIf { it > 0 }?.let { s to it } }
        val main = parts.filter { it.first.name.lowercase() in sportOf }
        val legs = main.map { (s, _) -> ShareReport.Stat(Analysis.splitLabel(s.name), s.time, "") }
        val place = r.placement.firstOrNull()?.let { (key, v) -> t("Platz ", "Place ") + v + ". " + Analysis.placementLabel(key) }
        return poster(ctx, "ride", paper, height, t("Offizielles Ergebnis", "Official result"), "$year", event, null, legs, main.map { sportOf.getValue(it.first.name.lowercase()) }) { g, t, b ->
            val k = g.k; val n = 240; val total = parts.sumOf { it.second }.toFloat()
            val ends = parts.runningFold(0f) { x, p -> x + p.second / total }.drop(1)
            val ticks = List(n) { i -> val f = (i + 0.5f) / n; val q = ends.indexOfFirst { f <= it }; val key = parts.getOrNull(q)?.first?.name?.lowercase()?.let { sportOf[it] }
                Tick(f, if (key != null) 1f else 0.42f, 1f, key?.let { k.sport(it) } ?: k.sport("other")) }
            dial(g, t, b, ticks, ShareReport.Stat("", r.finish ?: "–", ""), listOfNotNull(place, r.name.takeIf { place == null }).joinToString(" · "), inner = 0.80f)
        }
    }

    // ---------- Countdown ----------

    /** Jeder Tag bis zum Rennen ein Punkt, eine oder mehrere Wochen je Zeile; der letzte ist der Renntag. */
    fun countdown(ctx: Context, race: String, date: java.time.LocalDate, days: Long, stats: List<Pair<String, String>>, paper: Boolean = false, height: Int = Share.H): Bitmap =
        poster(ctx, "ride", paper, height, "Countdown", date.format(java.time.format.DateTimeFormatter.ofPattern(if (I18n.en) "d MMMM yyyy" else "d. MMMM yyyy", I18n.locale)), race,
            ShareReport.Stat("", "$days", if (days == 1L) t("Tag", "day") else t("Tage", "days")), stats.take(4).map { ShareReport.Stat(it.first, it.second, "") }) { g, t, b ->
            val k = g.k; val n = days.toInt().coerceIn(1, 800) + 1
            val top = t + 30f; val h = b - top - 30f; val w = W - 2 * M
            val cols = listOf(7, 14, 21, 28, 35, 42).maxBy { c -> min(w / c, h / ((n + c - 1) / c)).coerceAtMost(104f) - c * 0.01f }
            val rows = (n + cols - 1) / cols; val sx = w / cols; val sy = min(h / rows, sx * 1.05f); val r = min(sx, sy) * 0.27f
            val y0 = top + (h - sy * rows) / 2; val start = date.minusDays((n - 1).toLong())
            for (i in 0 until n) {
                val x = M + (i % cols + 0.5f) * sx; val y = y0 + (i / cols + 0.5f) * sy; val day = start.plusDays(i.toLong())
                when {
                    i == n - 1 -> { if (!k.paper) { g.fill(alpha(k.ramp[2], 0x70)); g.p.maskFilter = BlurMaskFilter(r * 1.6f, BlurMaskFilter.Blur.NORMAL); g.c.drawCircle(x, y, r * 1.8f, g.p) }
                        g.fill(k.tone(1f)); g.c.drawCircle(x, y, r * 1.25f, g.p); g.stroke(k.tone(1f), 3f); g.c.drawCircle(x, y, r * 1.72f, g.p) }
                    day.dayOfMonth == 1 && r > 11f -> g.text(day.format(java.time.format.DateTimeFormatter.ofPattern("MMM", I18n.locale)).trimEnd('.').take(3).uppercase(I18n.locale), x, y + r * 0.42f, (r * 1.22f).coerceAtLeast(17f), k.ink, g.num, Paint.Align.CENTER)
                    i == 0 -> { g.stroke(k.ink, 3.5f); g.c.drawCircle(x, y, r, g.p) }
                    else -> { g.fill(k.tone(0.05f + 0.62f * i / n)); g.c.drawCircle(x, y, r * (0.62f + 0.38f * i / n), g.p) }
                }
            }
        }
}
