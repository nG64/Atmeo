package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import health.athletedata.app.SharePoster.Kit
import health.athletedata.app.SharePoster.M
import health.athletedata.app.SharePoster.W
import health.athletedata.app.SharePoster.alpha
import health.athletedata.app.SharePoster.small
import health.athletedata.app.SharePoster.story

/** Weitere Motive im Stil der Poster: Strecke im Raum, früher und heute, alle Strecken, Koppeltag. */
object PosterCards {

    // ---------- Strecke im Raum ----------

    /** Farben von flach bis steil, in den Tönen der Leistungszonen. */
    private fun steep(g: Kit, sport: String): IntArray { val z = Ramps.zones(sport, g.k.paper); return intArrayOf(Ramps.mix(g.k.bg, g.k.sport(sport), if (g.k.paper) 0.75f else 0.62f), z[2], z[3], z[4], z[5], z[6]) }
    private const val WALL = 0.09f

    /** Geht für diese Einheit überhaupt ein Relief? Dafür braucht es Strecke und Höhen. */
    fun hasRelief(a: ActivityShare) = a.route != null && Relief.of(a.route, a.trace, a.routeFromM) != null

    fun relief(ctx: Context, a: ActivityShare, paper: Boolean = false, height: Int = Share.H, play: Play? = null): Bitmap {
        val r = play?.keep as? Relief ?: Relief.of(a.route.orEmpty(), a.trace, a.routeFromM)?.also { play?.keep = it } ?: return SharePoster.activity(ctx, a, paper, height, play = play)
        val (heroes, rest) = ShareReport.split(a)
        val up = rest.firstOrNull { it.label == t("Anstieg", "Ascent") }
        val peak = t("Höchster Punkt", "Highest point"); val steepest = t("Steilste Stelle", "Steepest part")
        val stats = listOfNotNull(up, ShareReport.Stat(peak, "${Math.round(r.high)}", "m"), ShareReport.Stat(steepest, "${Math.round(r.steepest)}", "%"), heroes.getOrNull(1))
        play?.let { p -> val n = r.way.count { it <= p.way }.coerceAtLeast(1)
            p.own = mapOf(peak to "${Math.round(r.low + r.z.take(n).max())}", steepest to "${Math.round(r.slope.take(n).max().coerceAtLeast(0f) * 100)}") }
        return SharePoster.poster(ctx, a.sport, paper, height, a.sportName.ifBlank { Share.sportNames[a.sport] ?: "" }, a.dateLine, a.title, heroes.first(), stats, badges = a.badges, play = play) { g, t, b ->
            val low = b - if (g.small) 26f else 54f
            // Beim Abspielen dreht sich der Blick langsam bis zur Lage auf der fertigen Karte
            scene(g, r, a, t + (if (g.small) 40f else 90f), low - 40f, t, b, 24f - 58f * (1f - Play.ease(play?.whole?.div(0.86f) ?: 1f)))
            val c = steep(g, a.sport)
            SharePoster.legend(g, Effort(t("Steigung", "Gradient"), "0 %", "${Math.round(WALL * 100)} %", { 0f }, { 0f }), W - M, b - 2f) { Ramps.tone(c, it) }
        }
    }

    private fun scene(g: Kit, r: Relief, a: ActivityShare, t: Float, b: Float, clipT: Float, clipB: Float, turn: Float) {
        val k = g.k; val v = r.View(turn, W - 2 * M + 30f, b - t); val cx = W / 2; val cy = (t + b) / 2; val tones = steep(g, a.sport)
        fun px(s: Relief.Spot) = cx + s.x
        fun py(s: Relief.Spot) = cy + s.y
        // Boden: Linien laufen nach außen und an den Rändern aus
        val y0 = clipT - 20f; val y1 = clipB + 30f
        g.c.saveLayer(0f, y0, W, y1, null)
        r.ground.forEach { l ->
            val p = l.pts; val out = FloatArray(p.size); var q = 0; var i = 0
            while (i + 3 < p.size) { val s = v.at(p[i], p[i + 1]); val e = v.at(p[i + 2], p[i + 3])
                if (s.depth < 3f && e.depth < 3f) { out[q++] = px(s); out[q++] = py(s); out[q++] = px(e); out[q++] = py(e) }; i += 4 }
            g.stroke(alpha(if (k.paper) k.ramp[2] else k.ramp[1], ((if (l.major) 0x66 else 0x38) * l.fade * l.fade).toInt()), if (l.major) 2.2f else 1.5f); g.c.drawLines(out, 0, q, g.p)
        }
        fun fade(from: Float, to: Float) { g.p.reset(); g.p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); g.p.shader = LinearGradient(0f, from, 0f, to, 0xFF000000.toInt(), 0, Shader.TileMode.CLAMP); g.c.drawRect(0f, minOf(from, to), W, maxOf(from, to), g.p) }
        fade(y0, clipT + 120f); fade(y1, clipB - 90f); g.c.restore()

        val way = if (g.at >= 1f) 1f else g.play!!.way
        val tops = Array(r.n) { v.top(it) }; val feet = Array(r.n) { v.foot(it) }
        val last = (0 until r.n).lastOrNull { r.way[it] <= way } ?: 0
        // Schatten der Strecke am Boden, beim Abspielen schon ganz zu sehen
        val shade = Path().apply { feet.forEachIndexed { i, s -> if (i == 0) moveTo(px(s), py(s)) else lineTo(px(s), py(s)) } }
        g.stroke(if (k.paper) 0x331A212C else 0x99000000.toInt(), 16f); g.p.maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL); g.c.drawPath(shade, g.p)
        g.stroke(alpha(k.ink, 0x40), 2.5f); g.c.drawPath(shade, g.p)
        // Wände von hinten nach vorne
        val quad = Path()
        (1..last).sortedBy { tops[it].depth + tops[it - 1].depth }.forEach { i ->
            val f = (r.slope[i] / WALL).coerceIn(0f, 1f); val color = Ramps.tone(tones, f)
            val ax = px(tops[i - 1]); val ay = py(tops[i - 1]); val bx = px(tops[i]); val by = py(tops[i]); val fx = px(feet[i]); val fy = py(feet[i]); val ex = px(feet[i - 1]); val ey = py(feet[i - 1])
            quad.rewind(); quad.moveTo(ax, ay); quad.lineTo(bx, by); quad.lineTo(fx, fy); quad.lineTo(ex, ey); quad.close()
            g.fill(alpha(k.bg, 0xA8)); g.c.drawPath(quad, g.p)
            val hi = if (k.paper) 0x70 else 0x78; val lo = if (k.paper) 0x14 else 0x0C
            g.fill(color); g.p.shader = LinearGradient(0f, minOf(ay, by), 0f, maxOf(fy, ey), alpha(color, hi), alpha(color, lo), Shader.TileMode.CLAMP); g.c.drawPath(quad, g.p)
            // Feine senkrechte Striche wie im Höhenprofil
            if (i % 3 == 0) { g.stroke(color, 2.2f, Paint.Cap.BUTT); g.p.shader = LinearGradient(0f, by, 0f, fy, alpha(color, 0xB0), alpha(color, 0x10), Shader.TileMode.CLAMP); g.c.drawLine(bx, by, fx, fy, g.p) }
            g.p.shader = null
            g.stroke(color, if (g.small) 7f else 9f); g.c.drawLine(ax, ay, bx, by, g.p)
        }
        // Kuppen mit Höhe
        r.peaks(if (g.small) 1 else 3).filter { it <= last }.forEach { i ->
            val x = px(tops[i]); val y = py(tops[i]); val up = if (g.small) 34f else 52f
            g.stroke(k.ink, 2.5f); g.c.drawLine(x, y - 10f, x, y - up, g.p)
            g.text("${Math.round(r.low + r.z[i])} m", x, y - up - 12f, if (g.small) 26f else 32f, k.ink, g.semi, Paint.Align.CENTER)
        }
        if (g.play != null) { val n = minOf(last + 1, r.n - 1); val f = if (n > last) ((way - r.way[last]) / (r.way[n] - r.way[last]).coerceAtLeast(1e-6f)).coerceIn(0f, 1f) else 0f
            SharePoster.rider(g, px(tops[last]) + (px(tops[n]) - px(tops[last])) * f, py(tops[last]) + (py(tops[n]) - py(tops[last])) * f, if (g.small) 9f else 12f) }
    }

    // ---------- Früher und heute ----------

    fun versus(ctx: Context, v: Versus, paper: Boolean = false, height: Int = Share.H): Bitmap {
        val a = v.now; val head = v.headline(); val old = v.old
        return SharePoster.poster(ctx, a.sport, paper, height, t("Früher und heute", "Then and now"), v.apart, a.title,
            ShareReport.Stat("", head.value, head.unit), v.rows().take(if (height < 1200) 2 else 4), badges = emptyList()) { g, t, b ->
            val k = g.k; val chart = if (g.small) 0f else 640f
            val route = a.route?.takeIf { it.size >= 2 && height !in 1200..1599 }; val top = if (route != null) b - chart - (if (g.small) 30f else 60f) else t
            if (route != null) SharePoster.route(g, route, a.copy(trace = a.trace), null, null, t, top - 20f, top, legend = false, paint = { k.accent })
            // Satz zur großen Zahl
            g.text(head.text, M, b + (if (g.small) 8f else 24f), if (g.small) 34f else 46f, k.ink, g.semi, maxW = W - 2 * M)
            if (chart > 0f) lines(g, v, (if (route != null) top else t) + 50f, b - 70f)
        }
    }

    /** Beide Verläufe übereinander: Wo heute mehr geleistet wurde, ist die Fläche dazwischen gefüllt; darunter der Puls. */
    private fun lines(g: Kit, v: Versus, t: Float, b: Float) {
        val k = g.k; val r = W - M; val c = v.curves(140); val pulse = c.hrNow.count { it != null } > 20 && c.hrThen.count { it != null } > 20
        val lw = g.caps(c.label, M, t, 21f, k.ink)
        // Farberklärung rechts: heute kräftig, früher grau
        val nw = g.caps(v.labelNow, r, t, 20f, k.ink, Paint.Align.RIGHT); g.stroke(k.accent, 6f); g.c.drawLine(r - nw - 44f, t - 7f, r - nw - 16f, t - 7f, g.p)
        val x1 = r - nw - 74f; val ow = g.caps(v.labelThen, x1, t, 20f, k.sub, Paint.Align.RIGHT); g.stroke(k.sub, 4f); if (x1 - ow - 44f > M + lw) g.c.drawLine(x1 - ow - 44f, t - 7f, x1 - ow - 16f, t - 7f, g.p)
        val split = if (pulse) t + 30f + (b - t - 30f) * 0.66f else b
        val dx = (r - M) / (c.now.size - 1)
        fun draw(now: List<Double?>, then: List<Double?>, y0: Float, y1: Float, fill: Boolean, color: Int, least: Double) {
            val all = (now + then).filterNotNull(); if (all.isEmpty()) return
            val mid = (all.min() + all.max()) / 2; val half = maxOf((all.max() - all.min()) / 2, least)
            fun y(q: Double) = (y1 - (q - (mid - half)) / (2 * half) * (y1 - y0)).toFloat()
            fun path(s: List<Double?>) = Path().apply { var on = false; s.forEachIndexed { i, q -> if (q == null) on = false else { if (on) lineTo(M + i * dx, y(q)) else moveTo(M + i * dx, y(q)); on = true } } }
            if (fill) for (i in 0 until now.size) { val p = now[i] ?: continue; val q = then[i] ?: continue; if (p <= q) continue
                g.stroke(color, dx * 0.52f, Paint.Cap.BUTT); g.p.shader = LinearGradient(0f, y(p), 0f, y(q), alpha(color, 0xF0), alpha(color, 0x70), Shader.TileMode.CLAMP); g.c.drawLine(M + i * dx, y(p), M + i * dx, y(q), g.p); g.p.shader = null }
            g.stroke(k.sub, 3.5f); g.c.drawPath(path(then), g.p)
            g.stroke(k.bg, 11f); g.c.drawPath(path(now), g.p); g.stroke(color, 6f); g.c.drawPath(path(now), g.p)
        }
        draw(c.now, c.then, t + 44f, split - 24f, true, k.accent, c.least)
        if (pulse) { g.caps(t("Puls", "Heart rate"), M, split + 22f, 21f, k.ink); draw(c.hrNow, c.hrThen, split + 40f, b, false, k.ink, 14.0) }
    }

    // ---------- Alle Strecken ----------

    fun routes(ctx: Context, s: RouteSet, paper: Boolean = false, height: Int = Share.H, play: Play? = null): Bitmap {
        // Im Film kommt eine Strecke nach der anderen dazu, die Kilometer zählen mit
        val reel = play?.takeIf { it.at < 1f && s.legs.isNotEmpty() }?.let { Season(s, it.at) }
        play?.own = reel?.let { mapOf("" to ShareReport.int(it.km)) + s.stats.associate { x -> x.label to Count.at(x.value, it.share) } }.orEmpty()
        return SharePoster.poster(ctx, s.sport, paper, height, t("Alle Strecken", "Every route"), s.period, s.title, ShareReport.Stat("", ShareReport.int(s.km), "km"), s.stats, s.keys, play = play) { g, t, b ->
            val k = g.k; val pic = s.parts(W, b - t + 60f, if (g.small) 30f else 44f); val y0 = t - 20f
            val thin = if (g.small) 2.2f else 2.8f
            // Oft gefahrene Wege werden durch das Übereinander von selbst heller (auf Papier dunkler)
            g.c.saveLayer(0f, 0f, W, g.height.toFloat(), null)
            pic.forEach { part -> val part1 = reel?.part(part.leg) ?: 1f; if (part1 <= 0f) return@forEach; val xy = part.xy.take((part.xy.size * part1).toInt().coerceAtLeast(2))
                val path = Path().apply { xy.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y0 + y) else lineTo(x, y0 + y) } }
                val color = k.sport(part.sport)
                // Die neueste Strecke leuchtet kurz auf
                reel?.glow(part.leg)?.takeIf { it > 0f }?.let { f -> g.stroke(alpha(color, (f * 0xD0).toInt()), thin * 1.8f); g.c.drawPath(path, g.p) }
                if (!k.paper) { g.stroke(alpha(color, 0x07), thin * 4f, Paint.Cap.BUTT); g.p.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD); g.c.drawPath(path, g.p) }
                g.stroke(alpha(color, if (k.paper) 0x58 else 0x40), thin); if (!k.paper) g.p.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                g.c.drawPath(path, g.p)
            }
            // Was über den Ausschnitt hinausführt, läuft weich aus, statt durch Titel und Zahlen zu gehen
            val fade = 70f; val y1 = b + 40f; val yh = (y1 - y0 + 2 * fade)
            g.fill(0); g.p.shader = android.graphics.LinearGradient(0f, y0 - fade, 0f, y1 + fade, intArrayOf(0, -1, -1, 0), floatArrayOf(0f, fade / yh, 1 - fade / yh, 1f), android.graphics.Shader.TileMode.CLAMP)
            g.p.color = -1; g.p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN); g.c.drawRect(0f, 0f, W, g.height.toFloat(), g.p); g.p.shader = null; g.p.xfermode = null
            g.c.restore()
            reel?.let { g.text(it.month, W - M, b + 30f, if (g.small) 40f else 60f, k.ink, g.semi, Paint.Align.RIGHT) }
        }
    }

    /** Stand des Films „Alle Strecken“: Jede Einheit bekommt gleich viel Zeit, bei wenigen zeichnet sie sich sichtbar Stück für Stück. */
    internal class Season(s: RouteSet, at: Float) {
        private val n = s.legs.size; private val x = at * n
        /** Gezeichneter Anteil der Einheit [leg]; bei vielen Einheiten laufen mehrere gleichzeitig. */
        private val span = maxOf(1f, n / 24f)
        fun part(leg: Int) = ((x - leg * (n - span) / maxOf(1, n - 1)) / span).coerceIn(0f, 1f)
        fun glow(leg: Int): Float { val p = part(leg); if (p < 1f) return if (p > 0f) 1f else 0f; val since = (x - leg * (n - span) / maxOf(1, n - 1)) / span - 1f; return (1f - since / 1.5f).coerceIn(0f, 1f) }
        val km = s.legs.withIndex().sumOf { (i, l) -> l.second * part(i) }
        val share = (km / s.legs.sumOf { it.second }.coerceAtLeast(1e-6)).toFloat()
        val month: String = s.legs[(0 until n).lastOrNull { part(it) > 0f } ?: 0].first.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", I18n.locale))
    }

    // ---------- Koppeltag ----------

    fun brick(ctx: Context, d: Brick, paper: Boolean = false, height: Int = Share.H): Bitmap {
        val legs = d.legs
        return SharePoster.poster(ctx, legs.first().share.sport, paper, height, d.kicker, d.date, d.title, ShareReport.Stat("", Share.hm(d.total), "h"),
            legs.map { ShareReport.Stat(Share.sportNames[it.share.sport] ?: "", Share.hm(it.minutes), "h") } + (if (d.race && d.gaps.isNotEmpty()) listOf(ShareReport.Stat(t("Wechsel", "Transition"), RideStream.clock(d.gaps.sum().toDouble()), "")) else listOfNotNull(d.pause?.let { ShareReport.Stat(t("Wechsel", "Transition"), "$it", "min") })),
            legs.map { it.share.sport }) { g, t, b ->
            val k = g.k; val strip = if (g.small) 0f else if (g.story) 330f else 230f; val room = b - strip - t - (if (strip > 0) 50f else 0f); 
            // Im Feed ist zu wenig Höhe für zwei Reihen: dort stehen die Einheiten nebeneinander
            val beside = !g.small && !g.story; val h = if (beside) room else room / legs.size; val cw = (W - 2 * M + 30f) / legs.size
            val shapes = legs.mapIndexed { i, leg -> val r = leg.share.route?.takeIf { it.size >= 2 }; val xl = if (beside) cw * 0.50f else if (g.small) 520f else 660f
                val x0 = if (beside) M + i * cw + cw - 30f - xl else W - M - xl + 40f; val y0 = t + (if (beside) 0f else i * h)
                r?.let { p -> RouteShape.project(p, xl, h - 24f, if (beside) 6f else 22f).map { (x, y) -> x0 + x to y0 + 12f + y } } }
            if (g.story) SharePoster.land(g, shapes.filterNotNull().flatten(), t - 70f, t + 70f, t + room + 20f)
            legs.forEachIndexed { i, leg -> val a = leg.share; val y0 = t + (if (beside) 0f else i * h); val y1 = y0 + h; val x0 = if (beside) M + i * cw else M; val c = k.sport(a.sport); val ramp = Ramps.of(a.sport, k.paper); val e = Effort.of(a.sport, a.trace)
                val route = a.route.orEmpty(); val xy = shapes[i]
                if (xy != null) {
                    val path = Path().apply { xy.forEachIndexed { q, (x, y) -> if (q == 0) moveTo(x, y) else lineTo(x, y) } }
                    if (!k.paper) { g.stroke(alpha(c, 0x4A), 22f); g.p.maskFilter = BlurMaskFilter(24f, BlurMaskFilter.Blur.NORMAL); g.c.drawPath(path, g.p) }
                    val cum = DoubleArray(route.size); for (q in 1 until route.size) cum[q] = cum[q - 1] + RouteShape.meters(route[q - 1], route[q])
                    for (q in 1 until xy.size) { val f = e?.byKm?.invoke((a.routeFromM + cum[q]) / 1000) ?: 0.66f; g.stroke(Ramps.tone(ramp, f), if (g.story) 10f else 7f); g.c.drawLine(xy[q - 1].first, xy[q - 1].second, xy[q].first, xy[q].second, g.p) }
                }
                // Werte links neben der Strecke
                val my = (y0 + y1) / 2; val z = if (g.story) 104f else 74f
                g.caps(a.sportName.ifBlank { Share.sportNames[a.sport] ?: "" }, x0, my - z * 0.62f, if (g.story) 23f else 18f, c)
                g.value(a.big, a.unit, x0 - 3f, my + z * 0.32f, z, z * 0.36f)
                leg.pace?.let { g.value(it.first, it.second, x0, my + z * 0.32f + (if (g.story) 58f else 40f), if (g.story) 42f else 32f, if (g.story) 24f else 18f) }
            }
            if (strip > 0) timeline(g, d, b - strip, b - 10f)
        }
    }

    /** Alle Einheiten des Tages auf einer Zeitachse; die Pausen dazwischen sind verkürzt. */
    private fun timeline(g: Kit, d: Brick, t: Float, b: Float) {
        val k = g.k; val gap = 34f; val w = W - 2 * M - gap * (d.legs.size - 1); val total = d.minutes; var x = M; val base = b - 44f; val top = t + 56f
        g.caps(t("Anstrengung", "Effort"), M, t + 20f, 21f, k.ink)
        d.legs.forEachIndexed { i, leg ->
            val a = leg.share; val lw = (w * leg.minutes / total).toFloat(); val n = (lw / 5.85f).toInt().coerceAtLeast(8); val dx = lw / n; val e = Effort.of(a.sport, a.trace); val ramp = Ramps.of(a.sport, k.paper)
            for (q in 0 until n) { val f = e?.at?.invoke((q + 0.5) / n) ?: 0.5f; val c = Ramps.tone(ramp, f); val y = base - (0.14f + 0.86f * f) * (base - top); val px = x + (q + 0.5f) * dx
                g.stroke(c, dx * 0.52f); g.p.shader = LinearGradient(0f, y, 0f, base, c, alpha(c, if (k.paper) 0x50 else 0x38), Shader.TileMode.CLAMP); g.c.drawLine(px, y, px, base, g.p); g.p.shader = null }
            g.caps(leg.start, x, b, 19f)
            if (i == d.legs.lastIndex) g.caps(leg.end, W - M, b, 19f, k.sub, Paint.Align.RIGHT)
            x += lw + gap
        }
    }

    // ---------- Woche aus Ringen ----------

    /** Sieben Tagesringe: Nacht, Training und Uhrzeiten jedes Tages; in der Mitte die Trainingszeit. */
    fun weekRings(ctx: Context, w: WeekShare, days: List<DayRing.Day>, paper: Boolean = false, height: Int = Share.H): Bitmap {
        val sports = w.sports.filter { it.second > 0 }; val nights = days.mapNotNull { it.asleep }
        val sleep = nights.takeIf { it.size >= 3 }?.let { ShareReport.Stat(t("Ø Schlaf", "Avg sleep"), Share.hm(it.average()), "h") }
        val shown = sports.take(if (sleep == null) 4 else 3)
        return SharePoster.poster(ctx, "ride", paper, height, t("Woche ${w.weekNo}", "Week ${w.weekNo}"), w.range, t("Meine Woche in Ringen", "My week in rings"), ShareReport.Stat("", Share.hm(w.hours * 60), "h"),
            shown.map { ShareReport.Stat(Share.sportNames[it.first] ?: "", Share.hm(it.second * 60), "h") } + listOfNotNull(sleep), shown.map { it.first } + "", w.badges) { g, t, b ->
            val k = g.k; val colors = if (k.paper) RingArt.Colors(0xFFDDD7CB.toInt(), 0xFFC2BAAB.toInt(), k.ink, k.sub, 0xFFA5A1D0.toInt(), true) else RingArt.Colors(0xFF20262E.toInt(), 0xFF3C4450.toInt(), k.ink, k.sub, 0xFF5F5D93.toInt(), false)
            // Hochkant 2–3–2 wie Waben, sonst 4–3
            val rows = if (g.story) listOf(2, 3, 2) else listOf(4, 3); val label = if (g.story) 44f else 32f
            val most = rows.max(); val cell = minOf((W - 2 * M + 36f) / most, (b - t + 10f) / (rows.size * (if (g.story) 0.98f else 1.16f)))
            val r = cell / 2 - (if (g.story) 14f else 16f); val sy = if (g.story) cell * 0.90f + 14f else 2 * r + label + 18f
            var i = 0; val y0 = (t + b) / 2 - (rows.size - 1) * sy / 2 - label * 0.3f
            rows.forEachIndexed { row, n -> for (q in 0 until n) { val d = days.getOrNull(i++) ?: return@forEachIndexed
                val cx = W / 2 + (q - (n - 1) / 2f) * cell; val cy = y0 + row * sy
                RingArt.draw(g.c, cx, cy, r, d, colors, n = 72, inner = 0.70f, hand = false)
                val name = d.date.format(java.time.format.DateTimeFormatter.ofPattern("EE", I18n.locale)).trimEnd('.').take(3)
                g.caps(name, cx, cy - r * 0.24f, r * 0.155f, k.sub, Paint.Align.CENTER)
                val v = if (d.trained > 0) Share.hm(d.trained.toDouble()) else "–"
                g.text(v, cx, cy + r * 0.24f, r * 0.46f, if (d.trained > 0) k.ink else k.sub, g.num, Paint.Align.CENTER)
            } }
        }
    }
}
