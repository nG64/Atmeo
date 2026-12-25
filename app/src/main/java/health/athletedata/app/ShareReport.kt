package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Teilen-Karte im Bericht-Stil: große Zahlen, Strecke, Verläufe mit gemeinsamer Zeitachse und eine kurze Tabelle.
 * Ruhiger Hintergrund (hell oder dunkel), Farbe nur für Daten. Die Karte füllt jedes Format selbst aus:
 * Was im kleineren Format keinen Platz hat, fällt von unten nach Wichtigkeit weg.
 */
object ShareReport {
    private const val L = 72f
    private const val R = Share.W - 72f

    /**
     * Farben einer Karte: neutraler Grund, dunkle Schrift und genau eine gedeckte Akzentfarbe je Sportart.
     * Zonen sind Abstufungen dieser Farbe (hell = locker, kräftig = hart), kein Regenbogen.
     */
    private class Look(val dark: Boolean, sport: String) {
        val bg = if (dark) 0xFF0D1117.toInt() else 0xFFFFFFFF.toInt()
        val panel = if (dark) 0xFF151B23.toInt() else 0xFFF5F7F9.toInt()
        val ink = if (dark) 0xFFF1F4F8.toInt() else 0xFF111C30.toInt()
        val sub = if (dark) 0xFF8E99A8.toInt() else 0xFF6A768A.toInt()
        val line = if (dark) 0xFF252D38.toInt() else 0xFFE4E8EE.toInt()
        private val sports = if (dark) mapOf("ride" to 0xFF4DB58A, "run" to 0xFFE58A5A, "swim" to 0xFF5BA8CF, "strength" to 0xFFA08BD8)
            else mapOf("ride" to 0xFF1F7A58, "run" to 0xFFC4561F, "swim" to 0xFF1F6F9C, "strength" to 0xFF5F4B9E)
        fun sport(key: String) = sports[key]?.toInt() ?: sub
        val accent = MyLook.accent(!dark) ?: sport(sport)
        val hr = if (dark) 0xFFD9727A.toInt() else 0xFFB23A48.toInt()
        val alt = if (dark) 0xFF7C8899.toInt() else 0xFF8C97A8.toInt()

        /** Abstufung [i] von [n]: vom hellen Ton zur vollen Akzentfarbe. */
        fun tone(i: Int, n: Int): Int = mix(bg, accent, if (n <= 1) 1f else 0.30f + 0.70f * i / (n - 1f))
        private fun mix(a: Int, b: Int, f: Float): Int {
            fun ch(sh: Int) = (((a ushr sh) and 0xFF) * (1 - f) + ((b ushr sh) and 0xFF) * f).toInt() shl sh
            return 0xFF000000.toInt() or ch(16) or ch(8) or ch(0)
        }
    }

    private fun alpha(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)

    /** Zeichenstift: schmale Zahlen-Schrift der App für Titel und Werte, Systemschrift für Beschriftungen. */
    private class Kit(ctx: Context, val c: Canvas, val k: Look) {
        val num: Typeface = runCatching { ResourcesCompat.getFont(ctx, health.athletedata.app.R.font.barlow_condensed_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val numSemi: Typeface = runCatching { ResourcesCompat.getFont(ctx, health.athletedata.app.R.font.barlow_condensed_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val sans: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        val med: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun set(size: Float, font: Typeface) { p.reset(); p.isAntiAlias = true; p.isSubpixelText = true; p.typeface = font; p.textSize = size }
        fun width(s: String, size: Float, font: Typeface): Float { set(size, font); return p.measureText(s) }
        fun text(s: String, x: Float, y: Float, size: Float, color: Int = k.ink, font: Typeface = sans, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f): Float {
            set(size, font); p.color = color; p.textAlign = align
            var t = s
            if (maxW > 0) while (t.length > 1 && p.measureText(t) > maxW) t = t.dropLast(if (t.endsWith("…")) 2 else 1).trimEnd() + "…"
            c.drawText(t, x, y, p)
            return p.measureText(t)
        }

        fun fill(color: Int) { p.reset(); p.isAntiAlias = true; p.color = color }
        fun stroke(color: Int, w: Float) {
            p.reset(); p.isAntiAlias = true; p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = w
            p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        }
        fun round(l: Float, t: Float, r: Float, b: Float, color: Int, radius: Float = 28f) { fill(color); c.drawRoundRect(RectF(l, t, r, b), radius, radius, p) }
        fun rule(y: Float, l: Float = L, r: Float = ShareReport.R) { fill(k.line); c.drawRect(l, y, r, y + 2f, p) }
        fun dashed(y: Float, l: Float, r: Float, color: Int) { fill(color); var x = l; while (x < r) { c.drawRect(x, y - 1.5f, minOf(x + 12f, r), y + 1.5f, p); x += 24f } }

        /** Wert groß, Einheit klein und grau daneben; gibt die Breite zurück. [align] RIGHT = endet bei [x]. */
        fun value(v: String, unit: String, x: Float, y: Float, size: Float, unitSize: Float, right: Boolean = false, color: Int = k.ink): Float {
            val vw = width(v, size, num); val gap = if (unit.isEmpty()) 0f else unitSize * 0.22f
            val uw = if (unit.isEmpty()) 0f else width(unit, unitSize, numSemi)
            val x0 = if (right) x - vw - gap - uw else x
            text(v, x0, y, size, color, num)
            if (unit.isNotEmpty()) text(unit, x0 + vw + gap, y, unitSize, k.sub, numSemi)
            return vw + gap + uw
        }

        /** Tri·Pulse-Logo der App, einfarbig. */
        fun logo(x: Float, y: Float, size: Float) {
            val s = size / 108f
            val pts = listOf(54f to 22f, 86f to 80f, 22f to 80f)
            for (i in 0..2) {
                val (a, b) = pts[i] to pts[(i + 1) % 3]
                stroke(k.ink, 9f * s); c.drawLine(x + a.first * s, y + a.second * s, x + b.first * s, y + b.second * s, p)
            }
            stroke(k.ink, 6f * s)
            c.drawPath(Path().apply { listOf(30f to 60f, 44f to 60f, 49f to 50f, 56f to 70f, 61f to 56f, 78f to 56f).forEachIndexed { i, (px, py) ->
                if (i == 0) moveTo(x + px * s, y + py * s) else lineTo(x + px * s, y + py * s) } }, p)
        }
    }

    // ---------- Aufteilung ----------

    /** Ein Bereich der Karte. [prio] niedrig = fällt zuerst weg; [draw] bekommt Oberkante und Höhe. */
    private class Block(val prio: Int, val min: Float, val ideal: Float, val max: Float, val gap: Float = 44f, val axis: Boolean = false, val draw: (Float, Float) -> Unit)

    /** Verteilt die Bereiche auf den Platz zwischen [top] und [bottom]; zu wenig Platz: unwichtige weglassen. */
    private fun layout(all: List<Block>, top: Float, bottom: Float) {
        val keep = all.toMutableList()
        fun need() = keep.sumOf { (it.min + it.gap * 0.72f).toDouble() }.toFloat()
        // Die Zeitachse gehört zum letzten Diagramm: ohne Diagramm (Priorität < 50 und Achse) fällt sie mit weg
        while (keep.size > 1 && need() > bottom - top) {
            val low = keep.filter { !it.axis }.minBy { it.prio }
            keep.remove(low)
            if (keep.none { it.chart }) keep.removeAll { it.axis }
        }
        var room = bottom - top - need()
        val h = FloatArray(keep.size) { keep[it].min }
        fun grow(limit: (Block) -> Float) {
            val want = keep.indices.sumOf { (limit(keep[it]) - h[it]).coerceAtLeast(0f).toDouble() }.toFloat()
            if (want <= 0 || room <= 0) return
            val f = minOf(1f, room / want)
            keep.indices.forEach { val d = (limit(keep[it]) - h[it]).coerceAtLeast(0f) * f; h[it] += d; room -= d }
        }
        grow { it.ideal }
        val gaps = keep.sumOf { it.gap.toDouble() }.toFloat()
        val open = minOf(room, gaps * 0.28f); room -= open
        grow { it.max }
        // Rest auf die Abstände verteilen, aber nur so weit, dass die Karte zusammenhängend wirkt
        val g = 0.72f + open / gaps + minOf(room / gaps, 0.55f)
        var y = top
        keep.forEachIndexed { i, b -> y += if (i == 0) 0f else b.gap * g; b.draw(y, h[i]); y += h[i] }
    }
    private val Block.chart get() = prio in 40..49

    // ---------- Werte ----------

    /** [was] = früherer Wert für Vergleichskarten. */
    internal data class Stat(val label: String, val value: String, val unit: String, val was: String? = null)

    /** Kurze Beschriftung und Einheit zu einem Wert der Einheit („Ø Watt“ 187 → „Ø Leistung“ 187 W). */
    internal fun stat(label: String, value: String): Stat = when (label) {
        t("Zeit", "Time") -> if (value.endsWith(" min")) Stat(label, value.removeSuffix(" min"), "min") else Stat(label, value, "h")
        t("Ø Watt", "Avg watts") -> Stat(t("Ø Leistung", "Avg power"), value, "W")
        "NP" -> Stat("NP", value, "W")
        t("Ø Puls", "Avg HR") -> Stat(label, value, "bpm")
        t("Schnitt", "Speed") -> Stat(t("Ø Tempo", "Avg speed"), value, "km/h")
        "Pace /100 m" -> Stat(t("Ø Pace", "Avg pace"), value, "/100 m")
        "Pace" -> Stat(t("Ø Pace", "Avg pace"), value, "/km")
        t("Höhenm.", "Elev.") -> Stat(t("Anstieg", "Ascent"), value, "m")
        t("Last", "Load") -> Stat(t("Belastung", "Load"), value, "")
        "kcal" -> Stat(t("Energie", "Energy"), value, "kcal")
        t("Volumen", "Volume") -> value.lastIndexOf(' ').let { i -> if (i > 0) Stat(label, value.take(i), value.drop(i + 1)) else Stat(label, value, "") }
        else -> Stat(label, value, "")
    }

    /** Welche Werte nach vorne gehören: erst Zeit und das Tempo der Sportart, dann der Rest in gewählter Reihenfolge. */
    internal fun split(a: ActivityShare): Pair<List<Stat>, List<Stat>> {
        val lead = when (a.sport) {
            "ride" -> listOf(t("Zeit", "Time"), t("Schnitt", "Speed"), t("Ø Watt", "Avg watts"))
            "run" -> listOf(t("Zeit", "Time"), "Pace")
            "swim" -> listOf(t("Zeit", "Time"), "Pace /100 m")
            else -> listOf(t("Sätze", "Sets"), t("Volumen", "Volume"), t("Zeit", "Time"))
        }
        // Selbst sortierte Werte bleiben in der gewählten Reihenfolge
        val first = if (a.ownOrder) emptyList() else a.stats.filter { it.first in lead }.sortedBy { lead.indexOf(it.first) }
        val order = (first + a.stats.filter { it !in first })
        val big = Stat(when (a.unit) { "km", "m" -> t("Distanz", "Distance"); "h", "min" -> t("Zeit", "Time"); else -> "" }, a.big, a.unit)
        val stats = order.map { stat(it.first, it.second) }
        return (listOf(big) + stats.take(2)) to stats.drop(2)
    }

    // ---------- Einheit ----------

    /** Leere Karte in den Farben von [sport]; [fill] trägt die Bereiche ein und gibt Quelle und Zeile für den Fuß zurück. */
    private fun card(ctx: Context, sport: String, dark: Boolean, height: Int, fill: (Kit, MutableList<Block>) -> Pair<String, String?>): Bitmap {
        val bmp = Bitmap.createBitmap(Share.W, height, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val g = Kit(ctx, c, Look(dark, sport))
        c.drawColor(g.k.bg)
        val blocks = mutableListOf<Block>()
        val (source, note) = fill(g, blocks)
        layout(blocks, 92f, height - 128f)
        footer(g, source, height, note)
        return bmp
    }

    /** [tiles] = Karte hinter der Strecke; null = ruhiges Punktraster. */
    fun activity(ctx: Context, a: ActivityShare, dark: Boolean = false, height: Int = Share.H, tiles: MapTiles.Source? = null): Bitmap = card(ctx, a.sport, dark, height) { g, blocks ->
        val k = g.k
        blocks += header(g, a.sportName.ifBlank { Share.sportNames[a.sport] ?: "" }, a.dateLine, a.title, a.badges)
        val (heroes, rest) = split(a)
        blocks += heroes(g, heroes)
        if (rest.isNotEmpty()) blocks += facts(g, rest)

        val trace = a.trace
        val zones = zones(a, k)
        val strokes = a.swim?.strokes?.takeIf { it.size >= 2 }
        val route = a.route?.takeIf { it.size >= 2 }
        // Kein Verlauf und keine Tabelle: Strecke groß über die ganze Breite, Zonen darunter
        val airy = trace == null && a.swim == null && a.extras.isEmpty() && a.reps == null && height >= 1350
        when {
            airy && (route != null || zones != null) -> {
                if (route != null) blocks += Block(60, 300f, 620f, 860f) { y, h -> route(g, route, a, tiles, L, y, R, y + h) }
                if (zones != null) blocks += Block(55, 260f, 340f, 420f, 28f) { y, h -> zonePanel(g, zones, L, y, R, y + h) }
            }
            route != null && zones != null -> blocks += Block(60, 250f, 330f, 470f) { y, h ->
                val mid = L + (R - L) * 0.58f
                route(g, route, a, tiles, L, y, mid - 12f, y + h); zonePanel(g, zones, mid + 12f, y, R, y + h)
            }
            route != null -> blocks += Block(60, 260f, 360f, 560f) { y, h -> route(g, route, a, tiles, L, y, R, y + h) }
            strokes != null && zones != null -> blocks += Block(45 + 15, 250f, 300f, 380f) { y, h ->
                val mid = (L + R) / 2
                strokePanel(g, a.swim, strokes, L, y, mid - 12f, y + h); zonePanel(g, zones, mid + 12f, y, R, y + h)
            }
            zones != null -> blocks += Block(60, 170f, 180f, 210f) { y, h -> zoneStrip(g, zones, y, h) }
        }

        a.swim?.let { sw -> blocks += Block(48, 210f, 300f, 460f) { y, h -> wave(g, sw, y, h) } }
        if (trace != null) {
            // Mit Intervall-Tabelle reichen zwei Verläufe, sonst wird es eng
            val charts = charts(a, trace, k).take(if (a.reps != null) 2 else 3)
            charts.forEachIndexed { i, ch -> blocks += Block(47 - i * 2, 128f, 176f, 300f, if (i == 0) 44f else 26f) { y, h -> chart(g, ch, y, h) } }
            if (charts.isNotEmpty()) blocks += Block(90, 30f, 30f, 30f, 12f, axis = true) { y, _ -> timeAxis(g, trace.duration, y) }
        }

        table(a, trace, k, g)?.let { blocks += it }
        a.footer.substringAfter(" · ", "") to null
    }

    private fun footer(g: Kit, source: String, height: Int, note: String? = null) {
        val y = height - 58f; val w = g.width("atmeo", 46f, g.num)
        listOfNotNull(MyLook.name.takeIf { it.isNotBlank() }, note ?: source.takeIf { it.isNotBlank() }?.let { t("Daten: $it", "Data: $it") }).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { g.text(it, L, y, 26f, g.k.sub, g.sans, maxW = R - L - w - 100f) }
        g.text("atmeo", R - w, y + 2f, 46f, g.k.ink, g.num)
        g.logo(R - w - 58f, y - 39f, 50f)
    }

    private fun header(g: Kit, sport: String, date: String, title: String, badges: List<String>): Block {
        val k = g.k
        val size = if (g.width(title, 96f, g.num) <= R - L) 96f else 82f
        val lines = wrap(title, g, size, R - L).take(2)
        val h = 58f + 22f + lines.size * size * 1.0f + (if (badges.isNotEmpty()) 74f else 0f)
        return Block(100, h, h, h) { y, _ ->
            g.fill(k.accent); g.c.drawRect(L, y + 14f, L + 8f, y + 44f, g.p)
            val sw = g.text(sport, L + 24f, y + 40f, 32f, k.ink, g.med)
            g.text(date, L + 24f + sw + 18f, y + 40f, 32f, k.sub, g.sans)
            var ty = y + 58f + 10f + size * 0.92f
            lines.forEach { g.text(it, L, ty, size, k.ink, g.num, maxW = R - L); ty += size }
            if (badges.isNotEmpty()) {
                val by = ty - size + 32f; var bx = L
                badges.take(2).forEach { b ->
                    val w = g.width(b, 27f, g.med) + 44f
                    if (bx > L && bx + w > R) return@forEach
                    val r = RectF(bx + 1f, by + 1f, minOf(bx + w, R) - 1f, by + 49f)
                    g.stroke(k.line, 2.5f); g.c.drawRoundRect(r, 10f, 10f, g.p)
                    g.text(b, bx + 22f, by + 35f, 27f, k.ink, g.med, maxW = R - L - 44f)
                    bx += w + 14f
                }
            }
        }
    }

    /** Die drei wichtigsten Zahlen nebeneinander. */
    private fun heroes(g: Kit, stats: List<Stat>): Block = Block(99, 168f, 186f, 200f, 34f) { y, h ->
        val total = R - L; val gap = 40f
        // Breite nach Inhalt, damit „2.306 kg“ und „46 min“ gleich groß bleiben
        var size = 148f
        fun w(s: Stat, z: Float) = maxOf(g.width(s.value, z, g.num) + (if (s.unit.isEmpty()) 0f else g.width(s.unit, z * 0.36f, g.numSemi) + z * 0.08f), g.width(s.label, 30f, g.sans))
        while (size > 80f && stats.sumOf { w(it, size).toDouble() } + gap * (stats.size - 1) > total) size -= 4f
        val ws = stats.map { w(it, size) }
        val free = if (stats.size > 1) ((total - ws.sum()) / (stats.size - 1)).coerceAtMost(total / 3) else 0f
        // Gleichmäßige Spalten, wenn sie passen, sonst nach Inhalt
        val col = total / 3; val even = ws.dropLast(1).all { it <= col - 24f } && ws.last() <= col
        var x = L
        stats.forEachIndexed { i, s ->
            val sx = if (even) L + i * col else x
            g.value(s.value, s.unit, sx - 3f, y + h - 58f, size, size * 0.36f)
            g.text(s.label, sx, y + h - 8f, 30f, g.k.sub, g.sans)
            x += ws[i] + free
        }
    }

    /** Weitere Werte in einer Zeile zwischen zwei feinen Linien. */
    private fun facts(g: Kit, stats: List<Stat>, prio: Int = 80): Block = Block(prio, 84f, 88f, 92f, 32f) { y, h ->
        val k = g.k
        g.rule(y); g.rule(y + h - 2f)
        var list = stats.take(5)
        fun w(s: Stat, z: Float) = g.width(s.label, z, g.sans) + 12f + g.width(s.value, z * 1.24f, g.num) + (if (s.unit.isEmpty()) 0f else 6f + g.width(s.unit, z, g.sans))
        var z = 31f
        fun total() = list.sumOf { w(it, z).toDouble() }.toFloat() + 30f * (list.size - 1)
        while (total() > R - L && z > 25f) z -= 1f
        while (total() > R - L && list.size > 1) list = list.dropLast(1)
        val gap = if (list.size > 1) ((R - L - total()) / (list.size - 1)).coerceAtMost(60f) + 30f else 0f
        var x = L; val by = y + h / 2 + z * 0.4f
        list.forEach { s ->
            x += g.text(s.label, x, by, z, k.sub, g.sans) + 12f
            x += g.text(s.value, x, by + 1f, z * 1.24f, k.ink, g.num)
            if (s.unit.isNotEmpty()) x += 6f + g.text(s.unit, x + 6f, by, z, k.sub, g.sans)
            x += gap
        }
    }

    // ---------- Woche ----------

    fun week(ctx: Context, w: WeekShare, dark: Boolean = false, height: Int = Share.H): Bitmap = card(ctx, "ride", dark, height) { g, blocks ->
        blocks += header(g, t("Woche ${w.weekNo}", "Week ${w.weekNo}"), w.range, t("Meine Trainingswoche", "My training week"), w.badges)
        blocks += heroes(g, buildList {
            add(Stat(t("Trainingszeit", "Training time"), Share.hm(w.hours * 60), "h"))
            add(Stat(t("Einheiten", "Sessions"), "${w.sessions}", ""))
            if (w.planPct != null) add(Stat(if (w.planTotal != null) t("Plan · ${w.planDone} von ${w.planTotal}", "Plan · ${w.planDone} of ${w.planTotal}") else t("Plan erfüllt", "Plan done"), "${w.planPct}", "%"))
            else w.sleepAvgMin?.let { add(Stat(t("Ø Schlaf", "Avg sleep"), Share.hm(it), "h")) }
        })
        val facts = buildList {
            if (w.planPct != null) w.sleepAvgMin?.let { add(Stat(t("Ø Schlaf", "Avg sleep"), Share.hm(it), "h")) }
            w.ctl?.let { add(Stat("Fitness", f0(it), "")) }
            w.ramp?.let { add(Stat(t("Veränderung", "Change"), (if (it >= 0) "+" else "–") + f1(abs(it)), "")) }
        }
        if (facts.isNotEmpty()) blocks += facts(g, facts, 65)
        if (w.days.isNotEmpty()) blocks += Block(70, 260f, 430f, 640f) { y, h ->
            stack(g, t("Tag für Tag", "Day by day"), w.days, if (height < 1600) w.sports.filter { it.second > 0 }.map { it.first } else emptyList(), y, h, 30.0) { Share.hm(it) }
        }
        val sum = w.sports.sumOf { it.second }
        sports(g, w.sports, 100f) { _, h -> "${Math.round(h / sum * 100)}" to "%" }?.let { blocks += it }
        if (w.highlightLabel != null && w.highlightKm != null) blocks += Block(50, 128f, 136f, 150f) { y, h ->
            g.round(L, y, R, y + h, g.k.panel)
            g.text(t("Highlight der Woche", "Highlight of the week"), L + 32f, y + h / 2 - 14f, 26f, g.k.sub, g.sans)
            g.text(w.highlightLabel, L + 32f, y + h / 2 + 32f, 36f, g.k.ink, g.med, maxW = R - L - 380f)
            val (v, u) = unit(Share.hlDist(w))
            g.value(v, u, R - 32f, y + h / 2 + 24f, 72f, 36f, right = true)
        }
        "" to if (w.raceName != null && w.daysToRace != null && w.daysToRace > 0) t("Noch ${w.daysToRace} Tage bis ${w.raceName}", "${w.daysToRace} days to ${w.raceName}") else null
    }

    /** „182 km“ → „182“ und „km“. */
    private fun unit(s: String) = s.lastIndexOf(' ').let { i -> if (i > 0) s.take(i) to s.drop(i + 1) else s to "" }
    internal fun f1(v: Double) = String.format(I18n.locale, "%.1f", v)
    internal fun int(v: Double) = String.format(I18n.locale, "%,d", Math.round(v))

    /** Zeit je Sportart als Balken; [last] = Wert ganz rechts (Anteil, Kilometer) in einer Spalte der Breite [lastW]. */
    private fun sports(g: Kit, all: List<Pair<String, Double>>, lastW: Float, hours: (Double) -> String = { Share.hm(it * 60) }, last: (String, Double) -> Pair<String, String>?): Block? {
        val k = g.k; val list = all.filter { it.second > 0 }.take(5); val n = list.size
        if (n == 0) return null
        val sum = all.sumOf { it.second }
        return Block(60, 60f + n * 50f, 60f + n * 64f, 60f + n * 78f) { y, h ->
            g.text(t("Sportarten", "Sports"), L, y + 28f, 30f, k.ink, g.med)
            val row = (h - 60f) / n; val x0 = L + 190f; val x1 = R - lastW - 150f
            list.forEachIndexed { i, (key, v) ->
                val cy = y + 60f + row * i + row / 2
                g.text(Share.sportNames[key] ?: "", L, cy + 10f, 29f, k.sub, g.sans, maxW = 180f)
                g.round(x0, cy - 9f, x1, cy + 9f, k.line, 9f)
                g.round(x0, cy - 9f, x0 + ((x1 - x0) * (v / sum).toFloat()).coerceAtLeast(18f), cy + 9f, k.sport(key), 9f)
                g.value(hours(v), "h", R - lastW, cy + 13f, 38f, 27f, right = true)
                last(key, v)?.let { (a, u) -> g.value(a, u, R, cy + 13f, 34f, 27f, right = true, color = k.sub) }
            }
        }
    }

    /** Gestapelte Säulen je Tag oder Monat (Sportart → Menge) mit der Summe darüber; [legend] = Sportarten für die Farberklärung. */
    private fun stack(g: Kit, title: String, cols: List<Pair<String, Map<String, Double>>>, legend: List<String>, y: Float, h: Float, atLeast: Double, label: (Double) -> String) {
        val k = g.k
        // Im kleinen Format fehlt die Liste der Sportarten: Farben dann hier erklären
        var lx = R
        legend.reversed().forEach { key ->
            val n = Share.sportNames[key] ?: ""; lx -= g.width(n, 25f, g.sans); g.text(n, lx, y + 27f, 25f, k.sub, g.sans)
            g.fill(k.sport(key)); g.c.drawCircle(lx - 16f, y + 18f, 7f, g.p); lx -= 46f
        }
        g.text(title, L, y + 28f, 30f, k.ink, g.med)
        val top = y + 92f; val b = y + h - 44f
        val max = cols.maxOf { it.second.values.sum() }.coerceAtLeast(atLeast)
        val col = (R - L) / cols.size; val bw = col * 0.56f
        g.fill(k.line); g.c.drawRect(L, b, R, b + 2f, g.p)
        cols.forEachIndexed { i, (name, m) ->
            val cx = L + col * i + col / 2; val sum = m.values.sum()
            g.text(name, cx, y + h - 6f, 27f, if (sum > 0) k.ink else k.sub, g.sans, Paint.Align.CENTER)
            if (sum <= 0) return@forEachIndexed
            val full = (sum / max * (b - top)).toFloat().coerceAtLeast(8f)
            g.c.save(); g.c.clipPath(Path().apply { addRoundRect(RectF(cx - bw / 2, b - full, cx + bw / 2, b), floatArrayOf(10f, 10f, 10f, 10f, 0f, 0f, 0f, 0f), Path.Direction.CW) })
            var by = b
            listOf("ride", "run", "swim", "strength", "other").forEach { key ->
                val v = m[key]?.takeIf { it > 0 } ?: return@forEach
                val sh = (v / sum * full).toFloat()
                g.fill(k.sport(key)); g.c.drawRect(cx - bw / 2, by - sh, cx + bw / 2, by - (if (by < b) 3f else 0f), g.p); by -= sh
            }
            g.c.restore()
            g.text(label(sum), cx, b - full - 14f, 31f, k.ink, g.num, Paint.Align.CENTER)
        }
    }

    // ---------- Jahr ----------

    fun year(ctx: Context, d: YearShare, dark: Boolean = false, height: Int = Share.H): Bitmap = card(ctx, "ride", dark, height) { g, blocks ->
        val k = g.k
        fun dist(sport: String, km: Double) = if (sport == "swim") unit(Units.meters(km)) else (if (km >= 100) int(km) else f1(km)) to "km"
        blocks += header(g, t("Jahresrückblick", "Year in review"), "${d.year}", t("Mein Sportjahr ${d.year}", "My ${d.year} in sport"), emptyList())
        blocks += heroes(g, buildList {
            add(Stat(t("Trainingszeit", "Training time"), int(d.hours), "h"))
            add(Stat(t("Einheiten", "Sessions"), int(d.sessions.toDouble()), ""))
            if (d.totalKm > 0) add(Stat(t("Distanz", "Distance"), int(d.totalKm), "km"))
        })
        val facts = buildList {
            d.hoursPerWeek?.let { add(Stat(t("Pro Woche", "Per week"), f1(it), "h")) }
            d.sleepAvgMin?.let { add(Stat(t("Ø Schlaf", "Avg sleep"), Share.hm(it), "h")) }
            d.hrvAvg?.let { add(Stat("HRV", f0(it), "ms")) }
            d.best20W?.let { add(Stat(t("Beste 20 min", "Best 20 min"), f0(it), "W")) }
        }
        if (facts.isNotEmpty()) blocks += facts(g, facts, 65)
        if (d.months.isNotEmpty()) blocks += Block(70, 260f, 400f, 560f) { y, h ->
            stack(g, t("Monat für Monat", "Month by month"), d.months.mapIndexed { i, m -> "JFMAMJJASOND".getOrElse(i) { ' ' }.toString() to m },
                if (height < 1600) d.sports.filter { it.second > 0 }.map { it.first } else emptyList(), y, h, 1.0) { f0(it) + " h" }
        }
        val km = d.km.toMap()
        sports(g, d.sports, 210f, { int(it) }) { key, _ -> km[key]?.takeIf { it > 0 }?.let { dist(key, it) } }?.let { blocks += it }
        val tiles = buildList {
            if (d.longestKm != null) add(Triple(t("Längster Tag", "Longest day") + (d.longestSport?.let { s -> Share.sportNames[s] }?.let { " · $it" } ?: ""), dist(d.longestSport ?: "", d.longestKm).first, dist(d.longestSport ?: "", d.longestKm).second))
            d.bestWeekHours?.let { add(Triple(t("Stärkste Woche", "Biggest week"), f1(it), "h")) }
            if (d.ctlStart != null && d.ctlEnd != null) add(Triple("Fitness", "${f0(d.ctlStart)} → ${f0(d.ctlEnd)}", ""))
        }
        if (tiles.isNotEmpty()) blocks += Block(50, 138f, 146f, 160f) { y, h ->
            val gap = 24f; val w = (R - L - gap * (tiles.size - 1)) / tiles.size
            tiles.forEachIndexed { i, (label, v, u) ->
                val x = L + i * (w + gap)
                g.round(x, y, x + w, y + h, k.panel)
                g.text(label, x + 28f, y + h / 2 - 20f, 25f, k.sub, g.sans, maxW = w - 40f)
                g.value(v, u, x + 28f, y + h / 2 + 44f, 60f, 32f)
            }
        }
        "" to t("Jahresrückblick ${d.year}", "Year in review ${d.year}")
    }

    // ---------- Rennergebnis und Countdown ----------

    /** Eine einzige sehr große Zahl mit Beschriftung darunter. */
    private fun giant(g: Kit, value: String, unit: String, label: String): Block {
        // Ziffern sind 0,72-mal so hoch wie die Schriftgröße; darunter 82 für die Beschriftung
        val fit = 100f * (R - L) / (g.width(value, 100f, g.num) + (if (unit.isEmpty()) 0f else g.width(unit, 30f, g.numSemi) + 7f))
        fun high(size: Float) = 82f + 0.72f * minOf(size, fit)
        return Block(99, high(290f), high(410f), high(500f), 40f) { y, h ->
            val size = (h - 82f) / 0.72f
            g.value(value, unit, L - size * 0.02f, y + h - 72f, size, size * 0.3f)
            g.text(label, L, y + h - 12f, 34f, g.k.sub, g.sans, maxW = R - L)
        }
    }

    /** „9:42:13“ bzw. „3:45“ in Sekunden. */
    internal fun seconds(s: String): Int? = s.trim().split(":").map { it.toIntOrNull() ?: return null }.takeIf { it.size in 2..3 }?.fold(0) { a, v -> a * 60 + v }

    /** Offizielles Ergebnis: Endzeit, Platzierungen, Aufteilung der Zeit und Abschnitte. */
    fun result(ctx: Context, r: Analysis.RaceResult, event: String, year: Int, dark: Boolean = false, height: Int = Share.H): Bitmap = card(ctx, "ride", dark, height) { g, blocks ->
        val k = g.k
        blocks += header(g, t("Offizielles Ergebnis", "Official result"), "$year", event, emptyList())
        blocks += giant(g, r.finish ?: "–", "", listOf(t("Endzeit", "Finish time"), r.name).filter { it.isNotBlank() }.joinToString(" · "))
        val places = r.placement.take(3).map { (key, v) -> Stat(t("Platz ", "Place ") + Analysis.placementLabel(key), "$v.", "") }
        if (places.isNotEmpty()) blocks += facts(g, places)
        val sportOf = mapOf("swim" to "swim", "bike" to "ride", "run" to "run")
        val parts = r.splits.mapNotNull { s -> seconds(s.time)?.takeIf { it > 0 }?.let { s to it } }
        val total = parts.sumOf { it.second }.toFloat()
        if (parts.count { it.first.name.lowercase() in sportOf } >= 2) blocks += Block(60, 150f, 160f, 190f) { y, h ->
            g.text(t("So verteilt sich die Zeit", "Where the time went"), L, y + 28f, 30f, k.ink, g.med)
            val top = y + 54f; val bh = (h - 104f).coerceIn(36f, 72f)
            g.c.save(); g.c.clipPath(Path().apply { addRoundRect(RectF(L, top, R, top + bh), 14f, 14f, Path.Direction.CW) })
            var x = L
            parts.forEach { (s, sec) ->
                val w = sec / total * (R - L); val key = sportOf[s.name.lowercase()]
                g.fill(key?.let { k.sport(it) } ?: k.alt); g.c.drawRect(x, top, x + w - 3f, top + bh, g.p)
                x += w
            }
            g.c.restore()
            x = L
            parts.forEach { (s, sec) -> val w = sec / total * (R - L)
                if (s.name.lowercase() in sportOf && w > 90f) g.text("${Math.round(sec / total * 100)} %", x + w / 2, top + bh + 38f, 28f, k.sub, g.numSemi, Paint.Align.CENTER)
                x += w }
        }
        // Im kleinen Format zählen die Disziplinen, nicht die Wechsel
        val legs = r.splits.filter { it.name.lowercase() in sportOf }.takeIf { height < 1600 && it.size >= 2 } ?: r.splits
        if (legs.isNotEmpty()) {
            val pos = legs.any { it.pos != null }
            val cols = listOf(Col(t("Abschnitt", "Leg"), 3f, true), Col(t("Zeit", "Time"), 2f)) + if (pos) listOf(Col(t("Platz", "Place"), 1.4f)) else emptyList()
            blocks += rows(g, t("Abschnitte", "Legs"), "${legs.size}", cols, legs.map { s -> listOf(Analysis.splitLabel(s.name), s.time) + if (pos) listOf(s.pos?.let { "$it." } ?: "–") else emptyList() }, null, 70, 92f, full = legs.size <= 3)
        }
        "" to t("Offizielle Zeitnahme", "Official timing")
    }

    /** Countdown bis zum Zielrennen mit dem Verlauf der Fitness; [target] = Ziel-Fitness als gestrichelte Linie. */
    fun countdown(ctx: Context, race: String, date: java.time.LocalDate, days: Long, stats: List<Pair<String, String>>, ctl: List<Double>, target: Double? = null,
        dark: Boolean = false, height: Int = Share.H): Bitmap = card(ctx, "ride", dark, height) { g, blocks ->
        val k = g.k
        blocks += header(g, "Countdown", date.format(java.time.format.DateTimeFormatter.ofPattern(if (I18n.en) "EEEE, d MMMM yyyy" else "EEEE, d. MMMM yyyy", I18n.locale)), race, emptyList())
        blocks += giant(g, "$days", if (days == 1L) t("Tag", "day") else t("Tage", "days"), t("bis zum Rennen", "to race day"))
        if (stats.isNotEmpty()) blocks += facts(g, stats.take(4).map { Stat(it.first, it.second, "") })
        if (ctl.size >= 2) {
            val lo = ctl.min(); val hi = maxOf(ctl.max(), target ?: 0.0).coerceAtLeast(lo + 1)
            val ch = Chart(t("Mein Weg dorthin: Fitness", "My road there: fitness"), k.accent, f0(ctl.last()), "", ctl, lo - (hi - lo) * 0.12, hi + (hi - lo) * 0.06, f0(lo), f0(hi),
                target, target?.let { t("Ziel ${f0(it)}", "Target ${f0(it)}") } ?: "", t("heute", "today"))
            blocks += Block(48, 260f, 460f, 700f) { y, h -> chart(g, ch, y, h) }
            blocks += Block(90, 30f, 30f, 30f, 12f, axis = true) { y, _ ->
                g.text(t("vor ${ctl.size} Tagen", "${ctl.size} days ago"), L + AXIS, y + 24f, 25f, k.sub, g.sans)
                g.text(t("heute", "today"), R, y + 24f, 25f, k.sub, g.sans, Paint.Align.RIGHT)
            }
        }
        "" to t("Mein Weg zum Rennen", "My road to race day")
    }

    // ---------- Strecke ----------

    /** Karte blasser und ruhiger, damit die Strecke im Vordergrund steht; im dunklen Stil umgekehrt. */
    internal fun mapFilter(dark: Boolean): ColorMatrixColorFilter {
        val m = ColorMatrix().apply { setSaturation(if (dark) 0f else 0.35f) }
        m.postConcat(ColorMatrix(if (dark) floatArrayOf(-0.62f, 0f, 0f, 0f, 176f, 0f, -0.62f, 0f, 0f, 183f, 0f, 0f, -0.62f, 0f, 193f, 0f, 0f, 0f, 1f, 0f)
            else floatArrayOf(0.72f, 0f, 0f, 0f, 70f, 0f, 0.72f, 0f, 0f, 71f, 0f, 0f, 0.72f, 0f, 73f, 0f, 0f, 0f, 1f, 0f)))
        return ColorMatrixColorFilter(m)
    }

    private fun route(g: Kit, pts: List<RouteShape.Point>, a: ActivityShare, tiles: MapTiles.Source?, l: Float, t: Float, r: Float, b: Float) {
        val k = g.k
        g.round(l, t, r, b, k.panel)
        val view = if (tiles != null) MapTiles.view(pts, r - l, b - t, 54f) else null
        // Nur mit vollständiger Karte; fehlt eine Kachel (kein Netz), bleibt es beim Punktraster
        val images = view?.let { v -> tiles?.load(v.tiles)?.takeIf { it.isNotEmpty() && it.size == v.tiles.size } }
        g.c.save(); g.c.clipPath(Path().apply { addRoundRect(RectF(l, t, r, b), 28f, 28f, Path.Direction.CW) })
        if (images != null) {
            g.p.reset(); g.p.isFilterBitmap = true; g.p.colorFilter = mapFilter(k.dark)
            images.forEach { (tile, img) ->
                // Ganze Bildpunkte, damit zwischen den Kacheln keine Fugen bleiben
                fun px(v: Float, o: Float) = Math.round(o + v)
                g.c.drawBitmap(img, null, android.graphics.Rect(px(view.edgeX(tile.x), l), px(view.edgeY(tile.y), t), px(view.edgeX(tile.x + 1), l), px(view.edgeY(tile.y + 1), t)), g.p)
            }
        } else {
        // feines Punktraster wie auf Kartenpapier
        g.fill(if (k.dark) 0xFF222A35.toInt() else 0xFFDDE4ED.toInt())
        var gy = t + 22f; while (gy < b) { var gx = l + 22f; while (gx < r) { g.c.drawCircle(gx, gy, 2f, g.p); gx += 30f }; gy += 30f }
        }
        g.c.restore()
        val xy = (if (images != null) pts.map { view.at(it) } else RouteShape.project(pts, r - l, b - t, 46f)).map { (x, y) -> l + x to t + y }
        if (xy.size < 2) return
        val path = Path().apply { moveTo(xy[0].first, xy[0].second); xy.drop(1).forEach { (x, y) -> lineTo(x, y) } }
        g.stroke(k.panel, 24f); g.c.drawPath(path, g.p)
        g.stroke(k.accent, 11f); g.c.drawPath(path, g.p)

        // Kilometer-Marken (höchstens etwa acht) und Richtungspfeile dazwischen
        val cum = DoubleArray(pts.size); for (i in 1 until pts.size) cum[i] = cum[i - 1] + RouteShape.meters(pts[i - 1], pts[i])
        val km = (a.routeFromM + cum.last()) / 1000
        val step = listOf(1, 2, 5, 10, 20, 25, 50, 100).firstOrNull { km / it <= 8.5 } ?: 200
        val placed = mutableListOf(xy.first(), xy.last())
        fun free(x: Float, y: Float, d: Float) = placed.all { hypot(it.first - x, it.second - y) >= d }
        val marks = (step..km.toInt() step step).mapNotNull { m ->
            val at = m * 1000 - a.routeFromM
            if (at < 0) return@mapNotNull null
            val i = cum.indexOfFirst { it >= at }.takeIf { it > 0 } ?: return@mapNotNull null
            val f = ((at - cum[i - 1]) / (cum[i] - cum[i - 1]).coerceAtLeast(1e-6)).toFloat()
            val x = xy[i - 1].first + (xy[i].first - xy[i - 1].first) * f; val y = xy[i - 1].second + (xy[i].second - xy[i - 1].second) * f
            if (!free(x, y, 46f)) null else { placed += x to y; Triple(m, x, y) }
        }
        var len = 0f; var next = 70f
        for (i in 1 until xy.size) {
            val (x0, y0) = xy[i - 1]; val (x1, y1) = xy[i]; len += hypot(x1 - x0, y1 - y0)
            if (len < next) continue
            if (free(x1, y1, 40f)) {
                val an = atan2(y1 - y0, x1 - x0)
                g.stroke(0xFFFFFFFF.toInt(), 3.2f); g.c.save(); g.c.translate(x1, y1); g.c.rotate(Math.toDegrees(an.toDouble()).toFloat())
                g.c.drawPath(Path().apply { moveTo(-3f, -3.8f); lineTo(1.6f, 0f); lineTo(-3f, 3.8f) }, g.p); g.c.restore()
                next = len + 62f
            }
        }
        marks.forEach { (m, x, y) ->
            val w = maxOf(34f, g.width("$m", 22f, g.num) + 18f)
            g.round(x - w / 2 - 3f, y - 20f, x + w / 2 + 3f, y + 20f, k.accent, 20f)
            g.round(x - w / 2, y - 17f, x + w / 2, y + 17f, if (k.dark) k.bg else 0xFFFFFFFF.toInt(), 17f)
            g.text("$m", x, y + 8f, 22f, k.ink, g.num, Paint.Align.CENTER)
        }
        fun dot(p: Pair<Float, Float>, color: Int) {
            g.fill(0xFFFFFFFF.toInt()); g.c.drawCircle(p.first, p.second, 15f, g.p); g.fill(color); g.c.drawCircle(p.first, p.second, 10f, g.p)
        }
        if (a.routeMarkers) { dot(xy.last(), if (k.dark) k.bg else k.ink); dot(xy.first(), k.accent) }
        if (images == null) g.text("km", r - 24f, b - 22f, 22f, k.sub, g.med, Paint.Align.RIGHT)
        else {
            // Pflicht-Hinweis der Kartendaten, immer sichtbar in der Ecke
            val w = g.width(MapTiles.credit, 20f, g.sans) + 24f
            g.round(r - w - 10f, b - 42f, r - 10f, b - 10f, alpha(k.bg, 0xD8), 10f)
            g.text(MapTiles.credit, r - 22f, b - 19f, 20f, k.ink, g.sans, Paint.Align.RIGHT)
        }
    }

    // ---------- Zonen ----------

    private fun tones(k: Look, n: Int) = List(n) { k.tone(it, n) }
    private class Zones(val title: String, val share: List<Double>, val colors: List<Int>)

    /** Rad mit Leistung: Leistungszonen, sonst Pulszonen; Anteile 0..1. */
    private fun zones(a: ActivityShare, k: Look): Zones? {
        val ftp = a.ftp?.takeIf { it > 0 }
        val w = a.trace?.watts?.filterNotNull()?.takeIf { a.sport == "ride" && ftp != null && it.size >= 20 && it.any { x -> x > 0 } }
        if (w != null) return Zones(t("Leistungszonen", "Power zones"), List(7) { z -> w.count { Share.powerZone(it, ftp!!) == z }.toDouble() / w.size }, tones(k, 7))
        val pz = a.powerZones.takeIf { a.sport == "ride" && it.sum() > 0 }
        if (pz != null) return Zones(t("Leistungszonen", "Power zones"), pz.map { it / pz.sum() }, tones(k, 7))
        val hz = a.hrZones.takeIf { it.sum() > 0 } ?: return null
        return Zones(t("Pulszonen", "Heart rate zones"), hz.map { it / hz.sum() }, tones(k, 5))
    }

    private fun zonePanel(g: Kit, z: Zones, l: Float, t: Float, r: Float, b: Float) {
        val k = g.k
        g.round(l, t, r, b, k.panel)
        g.text(z.title, l + 28f, t + 46f, 28f, k.ink, g.med)
        val n = z.share.size; val top = t + 66f; val row = (b - 18f - top) / n
        val top1 = z.share.max(); val x0 = l + 74f; val x1 = r - 92f
        val bh = (row * 0.46f).coerceIn(10f, 26f); val ts = (row * 0.62f).coerceIn(20f, 27f)
        z.share.forEachIndexed { i, f ->
            val cy = top + row * i + row / 2
            g.text("Z${i + 1}", l + 28f, cy + ts * 0.36f, ts, k.sub, g.med)
            g.round(x0, cy - bh / 2, x1, cy + bh / 2, k.line, bh / 2)
            if (f > 0.004) g.round(x0, cy - bh / 2, x0 + ((x1 - x0) * (f / top1).toFloat()).coerceAtLeast(bh), cy + bh / 2, z.colors[i], bh / 2)
            g.text("${Math.round(f * 100)} %", r - 24f, cy + ts * 0.4f, ts * 1.16f, k.ink, g.num, Paint.Align.RIGHT)
        }
    }

    /** Zonen als ein Balken über die ganze Breite, Anteile darunter (wenn es keine Strecke gibt). */
    private fun zoneStrip(g: Kit, z: Zones, y: Float, h: Float) {
        val k = g.k
        g.text(z.title, L, y + 28f, 30f, k.ink, g.med)
        val top = y + 54f; val bh = (h - 120f).coerceIn(34f, 60f)
        g.c.save(); g.c.clipPath(Path().apply { addRoundRect(RectF(L, top, R, top + bh), 14f, 14f, Path.Direction.CW) })
        var x = L
        z.share.forEachIndexed { i, f -> val w = (f * (R - L)).toFloat(); if (w > 0) { g.fill(z.colors[i]); g.c.drawRect(x, top, x + w - 3f, top + bh, g.p); x += w } }
        g.c.restore()
        val slot = (R - L) / z.share.size
        z.share.forEachIndexed { i, f ->
            val sx = L + i * slot; val by = top + bh + 42f
            g.fill(z.colors[i]); g.c.drawCircle(sx + 9f, by - 9f, 9f, g.p)
            val lw = g.text("Z${i + 1}", sx + 28f, by, 26f, k.sub, g.med)
            g.text("${Math.round(f * 100)} %", sx + 28f + lw + 10f, by, 30f, k.ink, g.num)
        }
    }

    // ---------- Verläufe ----------

    private class Chart(val title: String, val color: Int, val value: String, val unit: String, val series: List<Double?>,
        val lo: Double, val hi: Double, val loLabel: String, val hiLabel: String, val avg: Double?, val avgLabel: String = "", val prefix: String = "Ø")

    private const val N = 180
    /** Platz für die Achsen-Beschriftung links; bei allen Diagrammen gleich, damit die Zeit übereinander passt. */
    private const val AXIS = 74f

    private fun smooth(s: List<Double?>, r: Int): List<Double?> = s.indices.map { i -> if (s[i] == null) null else (i - r..i + r).mapNotNull { s.getOrNull(it) }.average() }
    private fun f0(v: Double) = Math.round(v).toString()

    private fun charts(a: ActivityShare, d: RideStream.Data, k: Look): List<Chart> = buildList {
        val hr = RideStream.buckets(d, d.hr, N)
        fun value(label: String) = a.stats.firstOrNull { it.first == label }?.second
        if (a.sport == "ride" && d.has(d.watts)) {
            val w = smooth(RideStream.buckets(d, d.watts, N), 1); val v = w.filterNotNull()
            if (v.any { it > 0 }) {
                val ftp = a.ftp?.takeIf { it > 0 }; val hi = v.max()
                add(Chart(t("Leistung", "Power"), k.accent, value(t("Ø Watt", "Avg watts")) ?: f0(d.watts.filterNotNull().average()), "W", w, 0.0, hi * 1.04, "0", f0(hi),
                    ftp?.takeIf { it < hi } ?: v.average(), if (ftp != null && ftp < hi) "FTP ${f0(ftp)}" else ""))
            }
        }
        if (a.sport == "run" && d.has(d.speed)) {
            // Pace: gleichmäßig in Sekunden je km, schnell = oben; Stehen (unter 3 km/h) bleibt eine Lücke
            val s = smooth(RideStream.buckets(d, d.speed, N).map { it?.takeIf { v -> v >= 3 } }, 1).map { it?.let { v -> -3600 / v } }
            val v = s.filterNotNull().sorted()
            if (v.size >= 10) {
                val fast = v.last(); val slow = v[(v.size * 0.03).toInt()].coerceAtLeast(fast * 2)
                val avg = value("Pace")
                val moving = d.speed.filterNotNull().filter { it >= 3 }.average()
                add(Chart("Pace", k.accent, avg ?: RideStream.pace(moving), "/km", s, slow - (fast - slow) * 0.12, fast + (fast - slow) * 0.04, RideStream.clock(-slow), RideStream.clock(-fast),
                    -3600 / moving))
            }
        }
        if (d.has(d.hr)) {
            val s = smooth(hr, 1); val v = s.filterNotNull(); val lo = v.min(); val hi = v.max()
            add(Chart(t("Herzfrequenz", "Heart rate"), k.hr, value(t("Ø Puls", "Avg HR")) ?: f0(d.hr.filterNotNull().average()), "bpm", s,
                lo - (hi - lo).coerceAtLeast(10.0) * 0.15, hi + 1, f0(lo), f0(hi), v.average()))
        }
        val altitude = d.alt.filterNotNull()
        if (d.has(d.alt) && altitude.max() - altitude.min() >= 15) {
            val s = smooth(RideStream.buckets(d, d.alt, N), 2); val v = s.filterNotNull(); val lo = v.min(); val hi = v.max()
            val up = value(t("Höhenm.", "Elev."))
            add(Chart(t("Höhe", "Elevation"), k.alt, if (up != null) "↑ $up" else f0(hi), "m", s, lo - (hi - lo) * 0.25, hi + (hi - lo) * 0.05, f0(lo), f0(hi), null))
        } else if (a.sport == "ride" && d.has(d.speed)) {
            val s = smooth(RideStream.buckets(d, d.speed, N), 2); val hi = s.filterNotNull().max()
            add(Chart(t("Tempo", "Speed"), k.accent, value(t("Schnitt", "Speed")) ?: f0(d.speed.filterNotNull().average()), "km/h", s, 0.0, hi * 1.04, "0", f0(hi), null))
        }
    }

    private fun titleRow(g: Kit, title: String, color: Int, y: Float, value: String, unit: String, prefix: String = "Ø") {
        g.fill(color); g.c.drawCircle(L + 9f, y + 20f, 9f, g.p)
        g.text(title, L + 30f, y + 30f, 29f, g.k.ink, g.med)
        val w = g.value(value, unit, R, y + 31f, 40f, 27f, right = true)
        if (prefix.isNotEmpty() && !value.startsWith("↑")) g.text(prefix, R - w - 12f, y + 30f, 27f, g.k.sub, g.sans, Paint.Align.RIGHT)
    }

    private fun chart(g: Kit, ch: Chart, y: Float, h: Float) {
        val k = g.k
        titleRow(g, ch.title, ch.color, y, ch.value, ch.unit, ch.prefix)
        val l = L + AXIS; val t = y + 48f; val b = y + h
        fun yOf(v: Double) = (b - ((v - ch.lo) / (ch.hi - ch.lo)).coerceIn(0.0, 1.0) * (b - t)).toFloat()
        val sorted = ch.series.filterNotNull()
        g.text(ch.hiLabel, l - 16f, t + 18f, 23f, k.sub, g.sans, Paint.Align.RIGHT)
        g.text(ch.loLabel, l - 16f, b - 2f, 23f, k.sub, g.sans, Paint.Align.RIGHT)
        if (sorted.isEmpty()) return
        val n = ch.series.size; val dx = (R - l) / n
        // Fläche unter der Linie, danach die Linie selbst – je zusammenhängendem Stück ohne Lücke
        var i = 0
        while (i < n) {
            if (ch.series[i] == null) { i++; continue }
            var j = i; while (j + 1 < n && ch.series[j + 1] != null) j++
            val from = i; val to = j
            fun px(q: Int) = l + (q + 0.5f) * dx
            val line = Path().apply { for (q in from..to) if (q == from) moveTo(px(q), yOf(ch.series[q]!!)) else lineTo(px(q), yOf(ch.series[q]!!)) }
            val area = Path(line).apply { lineTo(px(to), b); lineTo(px(from), b); close() }
            g.fill(ch.color); g.p.shader = LinearGradient(0f, t, 0f, b, alpha(ch.color, if (k.dark) 0x48 else 0x2E), alpha(ch.color, 0x06), Shader.TileMode.CLAMP)
            g.c.drawPath(area, g.p); g.p.shader = null
            g.stroke(ch.color, 4f); g.c.drawPath(line, g.p)
            i = j + 1
        }
        ch.avg?.let { v -> g.dashed(yOf(v), l, R, alpha(k.ink, 0x60))
            if (ch.avgLabel.isNotEmpty()) {
                val w = g.width(ch.avgLabel, 22f, g.med) + 20f
                g.round(l + 8f, yOf(v) - 17f, l + 8f + w, yOf(v) + 17f, k.bg, 10f); g.text(ch.avgLabel, l + 18f, yOf(v) + 8f, 22f, k.ink, g.med)
            }
        }
        g.fill(k.line); g.c.drawRect(l, b, R, b + 2f, g.p)
    }

    private fun timeAxis(g: Kit, sec: Int, y: Float) {
        val l = L + AXIS
        listOf(0f to Paint.Align.LEFT, 0.5f to Paint.Align.CENTER, 1f to Paint.Align.RIGHT).forEach { (f, al) ->
            g.text(if (f == 0f) "0:00" else RideStream.clock(sec * f.toDouble()), l + (R - l) * f, y + 24f, 25f, g.k.sub, g.sans, al)
        }
    }

    // ---------- Schwimmen ----------

    private fun strokePanel(g: Kit, sw: SwimWave.Trace, strokes: List<Pair<String, Int>>, l: Float, t: Float, r: Float, b: Float) {
        val k = g.k
        g.round(l, t, r, b, k.panel)
        g.text(t("Lagen", "Strokes"), l + 28f, t + 46f, 28f, k.ink, g.med)
        val list = strokes.take(5); val top = t + 66f; val row = (b - 18f - top) / maxOf(list.size, 3)
        val max = list.maxOf { it.second }; val bh = (row * 0.32f).coerceIn(10f, 22f)
        val x0 = l + 148f; val x1 = r - 138f
        list.forEachIndexed { i, (s, m) ->
            val cy = top + row * i + row / 2
            g.text(SwimWave.name(s), l + 28f, cy + 9f, 26f, k.sub, g.med, maxW = 112f)
            g.round(x0, cy - bh / 2, x1, cy + bh / 2, k.line, bh / 2)
            g.round(x0, cy - bh / 2, x0 + ((x1 - x0) * m / max).coerceAtLeast(bh), cy + bh / 2, k.accent, bh / 2)
            g.value(String.format(I18n.locale, "%,d", m), if (sw.yards) "yd" else "m", r - 24f, cy + 11f, 31f, 24f, right = true)
        }
    }

    /** Pace je Bahn als Welle im Becken: oben = schneller, ruhig in einer Farbe. */
    private fun wave(g: Kit, sw: SwimWave.Trace, y: Float, h: Float) {
        val k = g.k; val unit = if (sw.yards) "/100 yd" else "/100 m"
        val paces = sw.lengths.map { it.per100 }
        val best = sw.best100
        titleRow(g, t("Pace je Bahn", "Pace per length"), k.accent, y, RideStream.clock(best ?: paces.min()), unit, if (best != null) t("Beste 100 m", "Best 100 m") else t("Schnellste", "Fastest"))
        val l = L + AXIS; val top = y + 62f; val b = y + h - 40f
        val n = sw.lengths.size
        val sm = paces.indices.map { i -> if (i == 0 || i == n - 1) paces[i] else (paces[i - 1] + 2 * paces[i] + paces[i + 1]) / 4 }
        val fast = sm.min(); val slow = sm.max(); val span = (slow - fast).coerceAtLeast(8.0)
        fun yOf(s: Double) = (top + (s - fast) / span * (b - top) * 0.62).toFloat()
        val pts = sm.mapIndexed { i, s -> (l + (R - l) * (if (n == 1) 0.5f else i / (n - 1f))) to yOf(s) }
        g.text(RideStream.clock(fast), l - 16f, yOf(fast) + 9f, 23f, k.sub, g.sans, Paint.Align.RIGHT)
        g.text(RideStream.clock(slow), l - 16f, yOf(slow) + 9f, 23f, k.sub, g.sans, Paint.Align.RIGHT)
        fun seg(path: Path, i: Int) {
            val p0 = pts[maxOf(i - 1, 0)]; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts[minOf(i + 2, n - 1)]
            path.cubicTo(p1.first + (p2.first - p0.first) / 6, p1.second + (p2.second - p0.second) / 6,
                p2.first - (p3.first - p1.first) / 6, p2.second - (p3.second - p1.second) / 6, p2.first, p2.second)
        }
        val crest = Path().apply { moveTo(pts[0].first, pts[0].second); for (i in 0 until n - 1) seg(this, i) }
        g.c.save(); g.c.clipRect(l, top - 20f, R, b)
        // hintere, blassere Welle für Tiefe
        val shift = (R - l) / maxOf(n - 1, 1) * 1.6f
        g.c.save(); g.c.translate(-shift, 22f)
        g.fill(alpha(k.accent, 0x1C)); g.c.drawPath(Path(crest).apply { lineTo(R + shift * 2, pts.last().second); lineTo(R + shift * 2, b); lineTo(l, b); close() }, g.p)
        g.c.restore()
        g.fill(k.accent); g.p.shader = LinearGradient(0f, top, 0f, b, alpha(k.accent, 0x70), alpha(k.accent, 0x10), Shader.TileMode.CLAMP)
        g.c.drawPath(Path(crest).apply { lineTo(R, b); lineTo(l, b); close() }, g.p); g.p.shader = null
        g.c.restore()
        g.stroke(k.accent, 5f); g.c.drawPath(crest, g.p)
        g.fill(k.line); g.c.drawRect(l, b, R, b + 2f, g.p)
        g.text(t("1. Bahn", "Length 1"), l, y + h - 6f, 25f, k.sub, g.sans)
        g.text(t("$n Bahnen", "$n lengths"), R, y + h - 6f, 25f, k.sub, g.sans, Paint.Align.RIGHT)
    }

    // ---------- Tabelle ----------

    private class Col(val head: String, val weight: Float, val left: Boolean = false)

    /** Unterer Teil: Intervalle, Serien, Übungen oder – ohne Struktur – die Kilometer. */
    private fun table(a: ActivityShare, trace: RideStream.Data?, k: Look, g: Kit): Block? {
        val reps = a.reps
        if (a.extras.isNotEmpty()) {
            val cells = a.extras.map { (name, v) -> val p = v.split(" · ", limit = 2); listOf(name, p[0], p.getOrNull(1) ?: "–") }
            return rows(g, t("Übungen", "Exercises"), "${cells.size}", listOf(Col(t("Übung", "Exercise"), 5.2f, true), Col(t("Sätze × Wdh.", "Sets × reps"), 2.4f), Col(t("Gewicht", "Weight"), 1.8f)), cells, null, 70, 104f)
        }
        if (reps != null && reps.reps.size <= 8) {
            val run = a.sport == "run"
            val best = if (run) reps.reps.withIndex().maxByOrNull { it.value.kmh ?: 0.0 }?.index else reps.reps.withIndex().maxByOrNull { it.value.watts ?: it.value.kmh ?: 0.0 }?.index
            val cells = reps.reps.mapIndexed { i, r ->
                listOf("${i + 1}", RideStream.clock(r.sec), r.meters?.let { if (it >= 1000) String.format(I18n.locale, "%.2f km", it / 1000) else "${Math.round(it)} m" } ?: "–",
                    if (run) r.kmh?.let { RideStream.pace(it) + " /km" } ?: "–" else r.watts?.let { f0(it) + " W" } ?: "–", r.hr?.let { f0(it) } ?: "–")
            }
            return rows(g, t("Intervalle", "Intervals"), reps.label, listOf(Col(t("Wdh.", "Rep"), 1f, true), Col(t("Zeit", "Time"), 1.3f), Col(t("Distanz", "Distance"), 1.6f),
                Col(if (run) "Pace" else t("Leistung", "Power"), 1.7f), Col(t("Puls", "HR"), 1f)), cells, best, 44, 62f, full = true)
        }
        if (a.sets.size >= 2) {
            val cells = a.sets.map { s -> listOf((if (s.count > 1) "${s.count} × " else "") + "${s.meters} m", SwimWave.name(s.stroke), s.per100?.let { RideStream.clock(it) } ?: "–", s.rest?.let { "${Math.round(it)} s" } ?: "–") }
            return rows(g, t("Serien", "Sets"), "${a.sets.size}", listOf(Col(t("Serie", "Set"), 2f, true), Col(t("Lage", "Stroke"), 1.6f), Col("Pace /100 m", 1.6f), Col(t("Pause", "Rest"), 1.2f)), cells, null, 42, 62f, full = cells.size <= 6)
        }
        // Kilometer als Balken
        val sp = trace?.takeIf { a.sport == "run" }?.let { RideStream.splits(it) }?.takeIf { it.size >= 2 } ?: return null
        val step = listOf(1, 2, 5, 10).first { sp.size / it.toFloat() <= 12.5f || it == 10 }
        val groups = sp.chunked(step).map { c -> Triple("${c.last().index}", c.sumOf { it.sec } / c.sumOf { it.km }, c.sumOf { it.km }) }
        return Block(42, 170f, 210f, 280f) { y, h -> bars(g, if (step == 1) t("Kilometer", "Kilometres") else t("Je $step km", "Per $step km"), groups, y, h) }
    }

    private fun rows(g: Kit, title: String, tag: String, cols: List<Col>, cells: List<List<String>>, best: Int?, prio: Int, maxRow: Float, full: Boolean = false): Block {
        val head = 92f; val n = cells.size; val few = if (full) n else minOf(n, 3)
        return Block(prio, head + few * 46f, head + n * 54f, head + n * maxRow, 40f) { y, h ->
            val k = g.k
            g.text(title, L, y + 30f, 32f, k.ink, g.med)
            val tw = g.width(title, 32f, g.med)
            val pw = g.width(tag, 28f, g.num) + 28f
            g.round(L + tw + 16f, y + 1f, L + tw + 16f + pw, y + 39f, alpha(k.accent, if (k.dark) 0x33 else 0x24), 19f)
            g.text(tag, L + tw + 30f, y + 30f, 28f, k.ink, g.num)
            val sum = cols.sumOf { it.weight.toDouble() }.toFloat()
            var shown = minOf(n, ((h - head) / 45.9f).toInt())
            val more = n - shown
            if (more > 0) shown -= 1
            val rowH = (h - head) / (shown + (if (more > 0) 1 else 0)).coerceAtLeast(1)
            val size = (rowH * 0.6f).coerceIn(30f, 40f)
            var x = L
            val edges = cols.map { val x0 = x; x += (R - L) * it.weight / sum; x0 to x }
            cols.forEachIndexed { i, col -> g.text(col.head, if (col.left) edges[i].first else edges[i].second, y + 78f, 25f, k.sub, g.sans, if (col.left) Paint.Align.LEFT else Paint.Align.RIGHT) }
            for (r in 0 until shown) {
                val top = y + head + r * rowH; val by = top + rowH / 2 + size * 0.34f
                if (r == best) g.round(L - 16f, top + 3f, R + 16f, top + rowH - 1f, alpha(k.accent, if (k.dark) 0x26 else 0x1A), 14f)
                g.rule(top)
                cells[r].forEachIndexed { i, s ->
                    val col = cols[i]
                    if (col.left && cells[r].size == 3) g.text(s, edges[i].first, by, size * 0.86f, k.ink, g.med, maxW = edges[i].second - edges[i].first - 20f)
                    else g.text(s, if (col.left) edges[i].first else edges[i].second, by, size, if (col.left) k.sub else k.ink, if (r == best || i > 0) g.num else g.numSemi, if (col.left) Paint.Align.LEFT else Paint.Align.RIGHT)
                }
            }
            if (more > 0) { val top = y + head + shown * rowH; g.rule(top); g.text(t("+ ${more + 1} weitere", "+ ${more + 1} more"), L, top + rowH / 2 + 10f, 28f, k.sub, g.sans) }
        }
    }

    /** Pace je Kilometer als Balken: schneller = höher, der schnellste volle Kilometer kräftig. */
    private fun bars(g: Kit, title: String, list: List<Triple<String, Double, Double>>, y: Float, h: Float) {
        val k = g.k
        val best = list.filter { it.third > 0.5 }.minBy { it.second }
        titleRow(g, title, k.accent, y, RideStream.clock(best.second), "/km", t("schnellster", "fastest"))
        val b = y + h - 34f; val top = y + 90f
        val slow = list.maxOf { it.second }; val fast = list.minOf { it.second }; val span = (slow - fast).coerceAtLeast(20.0)
        val gap = 10f; val total = list.sumOf { maxOf(it.third / list.maxOf { x -> x.third }, 0.5) }
        val unit = ((R - L) - gap * (list.size - 1)) / total.toFloat()
        var x = L
        list.forEach { e ->
            val w = unit * maxOf(e.third / list.maxOf { it.third }, 0.5).toFloat()
            val bh = ((b - top) * (0.35 + 0.65 * (slow - e.second) / span)).toFloat()
            g.round(x, b - bh, x + w, b, if (e === best) k.accent else alpha(k.accent, if (k.dark) 0x60 else 0x55), 10f)
            val fs = minOf(30f, w * 0.44f)
            g.text(RideStream.clock(e.second), x + w / 2, b - bh - 10f, fs, k.ink, if (e === best) g.num else g.numSemi, Paint.Align.CENTER)
            g.text(e.first, x + w / 2, b + 30f, 24f, k.sub, g.sans, Paint.Align.CENTER)
            x += w + gap
        }
    }

    private fun wrap(s: String, g: Kit, size: Float, maxW: Float): List<String> {
        val out = mutableListOf<String>(); var line = ""
        s.split(" ").forEach { w ->
            val next = if (line.isEmpty()) w else "$line $w"
            if (line.isNotEmpty() && g.width(next, size, g.num) > maxW) { out += line; line = w } else line = next
        }
        if (line.isNotEmpty()) out += line
        // Mehr als zwei Zeilen: Rest an die zweite hängen, sie wird beim Zeichnen mit … gekürzt
        return if (out.size <= 2) out else listOf(out[0], out.drop(1).joinToString(" "))
    }
}
