package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import health.athletedata.app.SharePoster.Kit
import health.athletedata.app.SharePoster.M
import health.athletedata.app.SharePoster.W
import health.athletedata.app.SharePoster.alpha
import health.athletedata.app.SharePoster.small
import health.athletedata.app.SharePoster.story

/**
 * Bilderreihe zum Wischen (Instagram): drei Seiten und das eigene Foto als vierte. Alle Seiten sind Ausschnitte eines einzigen breiten
 * Bildes: Die Strecke läuft von Seite 1 auf Seite 2, der Verlauf der Einheit unten über alle Seiten.
 */
object SeriesCards {
    fun count(photo: Boolean) = if (photo) 4 else 3

    fun pages(ctx: Context, a: ActivityShare, height: Int, photo: Bitmap?, paper: Boolean = false): List<Bitmap> {
        val n = count(photo != null)
        return (0 until n).map { page(ctx, a, height, photo, it, n, paper) }
    }

    private fun page(ctx: Context, a: ActivityShare, height: Int, photo: Bitmap?, i: Int, n: Int, paper: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(Share.W, height, Bitmap.Config.ARGB_8888)
        val g = Kit(ctx, bmp, SharePoster.Look(paper, a.sport, Ramps.zones(a.sport, paper)), height); val k = g.k
        val e = Effort.of(a.sport, a.trace); val paint = SharePoster.painter(a, e, k); fun tone(f: Float) = SharePoster.paintF(e, k, paint, f)
        SharePoster.ground(g, 0.44f)
        val top = if (g.small) 92f else 118f; val strip = if (e == null) 60f else if (g.story) 300f else if (g.small) 170f else 230f; val low = height - 96f - strip
        val (heroes, rest) = ShareReport.split(a); val route = a.route?.takeIf { it.size >= 2 }
        if (i == 3 && photo != null) {
            g.p.reset(); g.p.isFilterBitmap = true
            val s = maxOf(W / photo.width, height.toFloat() / photo.height); val pw = photo.width * s; val ph = photo.height * s
            g.c.drawBitmap(photo, null, RectF((W - pw) / 2, (height - ph) / 2, (W + pw) / 2, (height + ph) / 2), g.p)
            veil(g, 0f, 260f, 0xB0, 0); veil(g, low - 420f, low - 40f, 0, 0xD0); veil(g, low - 40f, height.toFloat(), 0xD0, 0xF4)
        }
        // Die Strecke über den Rand zwischen Seite 1 und 2
        if (route != null && i < 2) way(g, a, route, i, top + 250f, if (g.small) low - 60f else low - 210f, e, ::tone)
        if (e != null) ribbon(g, a, e, i, n, low + 40f, height - 96f, ::tone)

        when (i) {
            0 -> {
                val kw = g.caps(a.sportName.ifBlank { Share.sportNames[a.sport] ?: "" }, M, top, 25f, k.accent); g.caps(a.dateLine, M + kw + 20f, top, 25f, k.sub)
                val size = SharePoster.titleSize(g, a.title); var y = top + 34f + size * 0.84f
                SharePoster.wrap(g, a.title, size).forEach { g.text(it, M - 3f, y, size, k.ink, g.num, maxW = W - 2 * M); y += size * 0.98f }
                heroes.firstOrNull()?.let { h -> val z = if (g.story) 270f else if (g.small) 150f else 210f; val fit = minOf(z, z * (W - 2 * M) / g.valueWidth(h.value, h.unit, z, z * 0.3f)); g.value(h.value, h.unit, M - 6f, low, fit, fit * 0.3f) }
            }
            1 -> {
                g.caps(t("Strecke und Werte", "Route and numbers"), M, top, 25f, k.accent)
                SharePoster.columns(g, (heroes.drop(1) + rest).filter { it.label.isNotBlank() }.distinctBy { it.label }.take(if (g.small) 3 else 4), M, W - M, low, if (g.story) 72f else 60f, emptyList())
            }
            2 -> zones(g, a, top, low, ::tone)
            else -> { g.caps(a.title, M, top, 25f, -1, maxW = W - 2 * M - 220f)
                val light = Kit(ctx, bmp, SharePoster.Look(false, a.sport, Ramps.zones(a.sport, false)), height)
                SharePoster.columns(light, heroes.filter { it.label.isNotBlank() }.ifEmpty { heroes }.plus(rest).distinctBy { it.label }.take(3), M, W - M, low, if (g.small) 60f else 84f, emptyList()) }
        }
        val ink = if (i == 3) -1 else k.ink; val lw = g.width("atmeo", 42f, g.num); g.text("atmeo", W - M - lw, top + 4f, 42f, ink, g.num); g.logo(W - M - lw - 52f, top - 33f, 46f, ink)
        SharePoster.sign(g)
        // Wo man in der Reihe ist
        for (q in 0 until n) { g.fill(alpha(ink, if (q == i) 0xFF else 0x50)); g.c.drawCircle(W - M - (n - 1 - q) * 24f - 6f, height - 41f, if (q == i) 7f else 5f, g.p) }
        return bmp
    }

    private fun veil(g: Kit, y0: Float, y1: Float, a0: Int, a1: Int) { val c = 0x0A0D12; g.fill(-1); g.p.shader = LinearGradient(0f, y0, 0f, y1, (a0 shl 24) or c, (a1 shl 24) or c, Shader.TileMode.CLAMP); g.c.drawRect(0f, y0, W, y1, g.p); g.p.shader = null }

    private fun way(g: Kit, a: ActivityShare, pts: List<RouteShape.Point>, page: Int, t: Float, b: Float, e: Effort?, tone: (Float) -> Int) {
        val k = g.k; val wide = W * 1.62f; val x0 = W - wide / 2 - page * W
        val xy = RouteShape.project(pts, wide, b - t, 30f).map { (x, y) -> x + x0 to y + t }; if (xy.size < 2) return
        SharePoster.land(g, xy, t - 160f, t + 60f, b + 120f)
        val path = Path().apply { xy.forEachIndexed { q, (x, y) -> if (q == 0) moveTo(x, y) else lineTo(x, y) } }; val lw = if (g.small) 11f else 15f
        if (!k.paper) { g.stroke(alpha(k.ramp[2], 0x55), lw * 2.2f); g.p.maskFilter = BlurMaskFilter(28f, BlurMaskFilter.Blur.NORMAL); g.c.drawPath(path, g.p) }
        g.stroke(k.bg, lw * 2f); g.c.drawPath(path, g.p)
        var cum = 0.0
        for (q in 1 until xy.size) { val d = RouteShape.meters(pts[q - 1], pts[q]); val f = e?.byKm?.invoke((a.routeFromM + cum + d / 2) / 1000) ?: 0.66f; cum += d
            g.stroke(tone(f), lw); g.c.drawLine(xy[q - 1].first, xy[q - 1].second, xy[q].first, xy[q].second, g.p) }
    }

    /** Verlauf der ganzen Einheit über alle Seiten; jede Seite zeigt ihren Teil. */
    private fun ribbon(g: Kit, a: ActivityShare, e: Effort, page: Int, n: Int, t: Float, b: Float, tone: (Float) -> Int) {
        val k = g.k; val d = a.trace ?: return; val wide = n * W - 2 * M; val total = n * 150; val dx = wide / total; val base = b - 40f
        val alt = d.takeIf { it.has(it.alt) }?.let { RideStream.buckets(it, it.alt, total) }; val v = alt?.filterNotNull().orEmpty(); val hills = v.isNotEmpty() && v.max() - v.min() >= 15
        for (i in 0 until total) { val x = M + (i + 0.5f) * dx - page * W; if (x < -dx || x > W + dx) continue
            val f = e.at((i + 0.5) / total); val h = if (hills) alt!![i]?.let { 0.22f + 0.78f * ((it - v.min()) / (v.max() - v.min())).toFloat() } ?: continue else 0.14f + 0.86f * f
            val y = base - h * (base - t); val c = tone(f)
            g.stroke(c, dx * 0.52f); g.p.shader = LinearGradient(0f, y, 0f, base, c, alpha(c, if (k.paper) 0x50 else 0x38), Shader.TileMode.CLAMP); g.c.drawLine(x, y, x, base, g.p); g.p.shader = null }
        val step = listOf(300, 600, 900, 1800, 3600, 7200).firstOrNull { d.duration / it <= n * 3 } ?: 14400
        for (s in 0..d.duration step step) { val x = M + wide * s / d.duration - page * W; if (x < 20f || x > W - 90f) continue
            g.caps(if (s == 0) "0:00" else RideStream.clock(s.toDouble()), x, b - 6f, 19f, if (page == 3) 0xB4FFFFFF.toInt() else k.sub) }
    }

    private fun zones(g: Kit, a: ActivityShare, top: Float, low: Float, tone: (Float) -> Int) {
        val k = g.k; val power = a.sport == "ride" && a.powerZones.sum() > 0; val z = (if (power) a.powerZones else a.hrZones).takeIf { it.sum() > 0 && it.size in 2..8 }
        g.caps(if (z == null) t("Alle Werte", "All numbers") else if (power) t("Leistungszonen", "Power zones") else t("Pulszonen", "Heart rate zones"), M, top, 25f, k.accent)
        val t0 = top + 70f; val reps = a.reps?.reps?.takeIf { x -> x.size in 2..10 && !g.small && x.all { (if (a.sport == "run") it.kmh else it.watts) != null } }
        val split = if (reps != null) t0 + (low - t0) * 0.60f else low
        if (z != null) { val pct = z.map { it / z.sum() * 100 }; val row = (split - t0) / z.size; val most = pct.max(); val zh = minOf(row * 0.34f, 34f); val fs = minOf(row * 0.56f, 64f)
            pct.forEachIndexed { i, v -> val y = t0 + (z.size - 1 - i + 0.5f) * row; val c = k.zone(i, z.size); val l = M + 96f; val r = W - M - 150f
                g.text("Z${i + 1}", M, y + fs * 0.34f, fs, c, g.num); g.fill(k.hair); g.c.drawRoundRect(RectF(l, y - zh / 2, r, y + zh / 2), zh / 2, zh / 2, g.p)
                if (v >= 0.5) { g.fill(c); g.c.drawRoundRect(RectF(l, y - zh / 2, l + ((r - l) * (v / most)).toFloat().coerceAtLeast(zh), y + zh / 2), zh / 2, zh / 2, g.p) }
                g.text("${Math.round(v)} %", W - M, y + fs * 0.34f, fs, k.ink, g.num, Paint.Align.RIGHT) }
        } else { val (h, r) = ShareReport.split(a); (h + r).filter { it.label.isNotBlank() }.distinctBy { it.label }.take(5).let { l -> val row = (split - t0) / l.size.coerceAtLeast(1)
            l.forEachIndexed { i, s -> val y = t0 + (i + 0.66f) * row; g.caps(s.label, M, y, 26f); val vw = g.valueWidth(s.value, s.unit, 96f, 40f); g.value(s.value, s.unit, W - M - vw, y, 96f, 40f); if (i < l.lastIndex) g.hair(y + row * 0.3f) } } }
        if (reps != null) { val run = a.sport == "run"; val v = reps.map { (if (run) it.kmh else it.watts) ?: 0.0 }; val lo = v.min(); val span = (v.max() - lo).coerceAtLeast(1e-6); val y0 = split + 60f; val b = low - 44f
            val tw = g.caps(t("Intervalle", "Intervals"), M, y0, 21f, k.ink); g.caps(a.reps.label, M + tw + 18f, y0, 21f, k.accent); g.caps(if (run) "/km" else "Watt", W - M, y0, 20f, k.sub, Paint.Align.RIGHT)
            val gap = 22f; val w = minOf((W - 2 * M - gap * (v.size - 1)) / v.size, 220f); val fs = minOf(56f, w * 0.40f); val e = Effort.of(a.sport, a.trace)
            v.forEachIndexed { i, x -> val f = ((x - lo) / span).toFloat(); val l = M + i * (w + gap); val y = b - (0.4f + 0.6f * f) * (b - y0 - 40f - fs); val c = e?.let { tone(((x - it.from) / (it.to - it.from)).toFloat()) } ?: k.tone(f)
                g.fill(c); g.p.shader = LinearGradient(0f, y, 0f, b, c, alpha(c, 0x50), Shader.TileMode.CLAMP); g.c.drawRoundRect(RectF(l, y, l + w, b), 12f, 12f, g.p); g.p.shader = null
                g.text(if (run) RideStream.pace(x) else "${Math.round(x)}", l + w / 2, y - 14f, fs, k.ink, g.num, Paint.Align.CENTER)
                reps[i].hr?.let { g.caps("${Math.round(it)} bpm", l + w / 2, b + 32f, minOf(18f, w * 0.13f), k.sub, Paint.Align.CENTER) } } }
    }

    /** Übersicht für das Studio: je zwei Seiten nahtlos nebeneinander, dazu der Platz fürs eigene Foto. */
    fun sheet(ctx: Context, a: ActivityShare, format: ShareFormat, photo: Bitmap?, paper: Boolean = false): Bitmap {
        val out = Bitmap.createBitmap(format.w, format.h, Bitmap.Config.ARGB_8888); val c = Canvas(out); val g = Kit(ctx, out, SharePoster.Look(paper, a.sport), format.h); c.drawColor(Ramps.mix(g.k.bg, g.k.ink, 0.07f))
        val list = pages(ctx, a, format.h, photo, paper); val gap = 26f; val rh = (format.h - 3 * gap) / 2; val pw = rh * format.w / format.h; val x0 = (format.w - 2 * pw) / 2
        for (i in 0 until 4) { val x = x0 + (i % 2) * pw; val y = gap + (i / 2) * (rh + gap); val box = RectF(x, y, x + pw, y + rh)
            list.getOrNull(i)?.let { g.p.reset(); g.p.isFilterBitmap = true; c.drawBitmap(it, null, box, g.p) } ?: run {
                box.inset(14f, 14f); g.stroke(g.k.sub, 3f); g.p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 12f), 0f); c.drawRoundRect(box, 24f, 24f, g.p)
                g.text("+", box.centerX(), box.centerY() - 4f, 120f, g.k.sub, g.semi, Paint.Align.CENTER); g.text(t("Dein Foto", "Your photo"), box.centerX(), box.centerY() + 62f, 40f, g.k.sub, g.semi, Paint.Align.CENTER) } }
        list.forEach { it.recycle() }
        return out
    }
}
