package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import health.athletedata.app.SharePoster.Kit
import health.athletedata.app.SharePoster.M
import health.athletedata.app.SharePoster.W
import health.athletedata.app.SharePoster.alpha
import health.athletedata.app.SharePoster.small
import health.athletedata.app.SharePoster.story

/** Alle Einheiten eines Renntags oder Koppeltags in einem Film: jede Strecke nacheinander, dazwischen die Wechsel, die Gesamtzeit läuft durch. */
object RaceFilm {
    /** Ein Abschnitt des Films: Einheit [leg] oder der Wechsel danach, von [from] bis [to] Sekunden. */
    internal class Part(val leg: Int, val change: Boolean, val from: Double, val to: Double)
    private const val LEAD = 0.5; private const val CHANGE = 1.5; private const val END = 3.4; private const val FADE = 0.6

    internal fun parts(d: Brick, f: Double): List<Part> = buildList { var s = LEAD; val total = d.minutes
        d.legs.forEachIndexed { i, l -> val len = (2.6 + 5.0 * l.minutes / total) * f; add(Part(i, false, s, s + len)); s += len
            if (i < d.legs.lastIndex && (d.gaps.getOrNull(i) ?: 0) >= 5) { add(Part(i, true, s, s + CHANGE)); s += CHANGE } } }

    private class Run(val d: Brick, f: Double) : Play(null, 1.0) {
        val parts = parts(d, f); val end = parts.last().to; val total = end + END
        var part = parts.first(); private set
        /** 0..1 im Abschnitt. */ var x = 0f; private set
        /** 0..1: Übergang zum Schlussbild. */ var fade = 0f; private set
        override fun seek(s: Double) { now = s; part = parts.lastOrNull { s >= it.from } ?: parts.first(); val u = ((s - part.from) / (part.to - part.from)).toFloat().coerceIn(0f, 1f); x = if (part.change) u else ease(u)
            fade = ((s - end) / FADE).toFloat().coerceIn(0f, 1f); at = if (fade >= 1f) 1f else (s / total).toFloat().coerceIn(0f, 0.99f); rest = if (fade >= 1f) 1f else 0f; whole = (s / total).toFloat().coerceIn(0f, 1f) }
        /** Rennzeit in Minuten: alles davor und der Anteil dieses Abschnitts. */
        fun clock(): Double { var m = 0.0; for (i in d.legs.indices) { if (i == part.leg && !part.change) return m + d.legs[i].minutes * x; m += d.legs[i].minutes; val gap = if (d.race) (d.gaps.getOrNull(i) ?: 0) / 60.0 else 0.0; if (i == part.leg) return m + gap * x; m += gap }; return m }
    }

    fun film(ctx: Context, d: Brick, paper: Boolean, height: Int, length: FilmLength): ShareFilm { val run = Run(d, length.f)
        return ShareFilm(run, run.total) { p -> p as Run; frame(ctx, d, p, paper, height) } }

    private fun frame(ctx: Context, d: Brick, p: Run, paper: Boolean, height: Int): Bitmap {
        if (p.fade < 1f) running(ctx, d, p, paper, height)
        val out = p.sheet ?: Bitmap.createBitmap(W.toInt(), height, Bitmap.Config.ARGB_8888).also { p.sheet = it }
        if (p.fade > 0f) { val last = p.keep as? Bitmap ?: PosterCards.brick(ctx, d, paper, height).also { p.keep = it }
            Canvas(out).drawBitmap(last, 0f, 0f, Paint().apply { alpha = (Play.ease(p.fade) * 255).toInt() }) }
        return out
    }

    private fun running(ctx: Context, d: Brick, p: Run, paper: Boolean, height: Int) {
        val leg = d.legs[p.part.leg]; val a = leg.share; val total = d.total
        val names = d.legs.mapIndexed { i, l -> (Share.sportNames[l.share.sport] ?: "") + d.legs.take(i).count { it.share.sport == l.share.sport }.let { if (it > 0) " ${it + 1}" else "" } }
        val stats = d.legs.mapIndexed { i, it -> ShareReport.Stat(names[i], Share.hm(it.minutes), "h") }.toMutableList(); val change = t("Wechsel", "Transition"); val gaps = d.gaps.sum(); if (gaps >= 5) stats += ShareReport.Stat(change, RideStream.clock(gaps.toDouble()), "")
        // Jede Sportart zählt für sich; bei zwei gleichen (Duathlon) unterscheidet sie die Reihenfolge
        val shown = stats.mapIndexed { i, s -> if (i < d.legs.size) { val f = if (i < p.part.leg || i == p.part.leg && p.part.change) 1f else if (i == p.part.leg) p.x else 0f; s.copy(value = Share.hm(d.legs[i].minutes * f)) }
            else s.copy(value = RideStream.clock(d.gaps.indices.sumOf { q -> d.gaps[q] * (if (q < p.part.leg) 1.0 else if (q == p.part.leg && p.part.change) p.x.toDouble() else 0.0) })) }
        p.own = shown.associate { it.label to it.value } + ("" to Share.hm(p.clock()))
        SharePoster.poster(ctx, a.sport, paper, height, d.kicker, d.date, d.title, ShareReport.Stat("", Share.hm(total), "h"), shown, d.legs.map { it.share.sport }, play = Quiet(p)) { g, t, b ->
            val k = g.k; val strip = if (g.small) 0f else if (g.story) 250f else 170f; val low = b - strip - (if (strip > 0) 70f else 0f)
            if (p.part.change) {
                val next = d.legs[p.part.leg + 1].share; val my = (t + low) / 2; val z = if (g.small) 150f else 250f; val c = k.sport(next.sport)
                g.caps(change + (if (d.legs.size > 2) " ${p.part.leg + 1}" else ""), W / 2, my - z * 0.62f, 30f, k.sub, Paint.Align.CENTER)
                g.text(RideStream.clock(d.gaps[p.part.leg] * minOf(1f, p.x * 1.4f).toDouble()), W / 2, my + z * 0.34f, z, k.ink, g.num, Paint.Align.CENTER)
                g.caps(t("weiter mit ${Share.sportNames[next.sport]}", "on to ${Share.sportNames[next.sport]}"), W / 2, my + z * 0.34f + 64f, 28f, c, Paint.Align.CENTER)
            } else leg(g, leg, p.x, t, low)
            if (strip > 0f) timeline(g, d, p, b - strip, b)
        }.also { p.sheet = it }
    }

    /** Gibt nur die eigenen Zwischenwerte weiter; der Grund wird je Bild neu gezeichnet, weil die Farbe mit der Sportart wechselt. */
    private class Quiet(p: Run) : Play(null) { init { at = 0.5f; own = p.own; sheet = p.sheet } }

    private fun leg(g: Kit, leg: Brick.Leg, x: Float, t: Float, b: Float) {
        val k = g.k; val a = leg.share; val c = k.sport(a.sport); val ramp = Ramps.of(a.sport, k.paper); val e = Effort.of(a.sport, a.trace); val d = a.trace
        val way = d?.takeIf { it.km.count { v -> v != null } >= 20 }?.let { v -> val i = (x * (v.t.size - 1)).toInt(); val all = v.km.last { it != null }!!; ((v.km.take(i + 1).lastOrNull { it != null } ?: 0.0) / all).toFloat() } ?: x
        val z = if (g.small) 84f else 128f; val head = t + z + 60f
        g.caps(a.sportName.ifBlank { Share.sportNames[a.sport] ?: "" }, M, t + 26f, 26f, c)
        g.value(Count.at(a.big, way), a.unit, M - 4f, t + 26f + z, z, z * 0.36f)
        leg.pace?.let { val w = g.valueWidth(it.first, it.second, z * 0.5f, z * 0.26f); g.value(it.first, it.second, W - M - w, t + 26f + z, z * 0.5f, z * 0.26f) }
        val pts = a.route?.takeIf { it.size >= 2 }
        if (pts != null) {
            val xy = RouteShape.project(pts, W - 2 * M + 40f, b - head, 40f).map { (q, y) -> q + M - 20f to y + head }; val cum = DoubleArray(pts.size); for (i in 1 until pts.size) cum[i] = cum[i - 1] + RouteShape.meters(pts[i - 1], pts[i])
            val m = (way * (cum.last() + 2 * a.routeFromM) - a.routeFromM).coerceIn(0.0, cum.last()); val lw = if (g.small) 9f else 13f; var n = 1; while (n < xy.lastIndex && cum[n] < m) n++
            val u = ((m - cum[n - 1]) / (cum[n] - cum[n - 1]).coerceAtLeast(1e-6)).toFloat(); val tip = xy[n - 1].first + (xy[n].first - xy[n - 1].first) * u to xy[n - 1].second + (xy[n].second - xy[n - 1].second) * u
            fun path(p: List<Pair<Float, Float>>) = Path().apply { p.forEachIndexed { i, (q, y) -> if (i == 0) moveTo(q, y) else lineTo(q, y) } }
            g.stroke(alpha(k.ink, 0x38), 3f); g.c.drawPath(path(xy), g.p); val line = xy.take(n) + tip
            if (!k.paper) { g.stroke(alpha(c, 0x5A), lw * 2.2f); g.p.maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL); g.c.drawPath(path(line), g.p) }
            g.stroke(k.bg, lw * 2f); g.c.drawPath(path(line), g.p)
            for (i in 1 until line.size) { g.stroke(Ramps.tone(ramp, e?.byKm?.invoke((a.routeFromM + cum[i - 1]) / 1000) ?: 0.66f), lw); g.c.drawLine(line[i - 1].first, line[i - 1].second, line[i].first, line[i].second, g.p) }
            dot(g, tip.first, tip.second, c)
        } else {
            // Ohne GPS (Becken, Rolle): die Anstrengung als Balken über die ganze Breite
            val n = 90; val dx = (W - 2 * M) / n; val y1 = minOf(b, (head + b) / 2 + 260f); val y0 = maxOf(head, (head + b) / 2 - 260f)
            for (i in 0 until n) { val f = e?.at?.invoke((i + 0.5) / n) ?: 0.55f; val on = (i + 0.5f) / n <= x; val y = y1 - (0.15f + 0.85f * f) * (y1 - y0); val q = M + (i + 0.5f) * dx; val v = if (on) Ramps.tone(ramp, f) else alpha(k.ink, 0x22)
                g.stroke(v, dx * 0.55f); if (on) g.p.shader = LinearGradient(0f, y, 0f, y1, v, alpha(v, 0x40), Shader.TileMode.CLAMP); g.c.drawLine(q, y, q, y1, g.p); g.p.shader = null }
        }
    }
    private fun dot(g: Kit, x: Float, y: Float, c: Int) { g.fill(alpha(g.k.ink, 0x50)); g.p.maskFilter = BlurMaskFilter(20f, BlurMaskFilter.Blur.NORMAL); g.c.drawCircle(x, y, 24f, g.p); g.fill(g.k.bg); g.c.drawCircle(x, y, 20f, g.p); g.fill(g.k.ink); g.c.drawCircle(x, y, 15f, g.p); g.fill(c); g.c.drawCircle(x, y, 8f, g.p) }

    /** Das ganze Rennen als Leiste: Balken je Einheit, die Wechsel dazwischen; hell bis zur aktuellen Stelle. */
    private fun timeline(g: Kit, d: Brick, p: Run, t: Float, b: Float) {
        val k = g.k; val gap = 34f; val w = W - 2 * M - gap * (d.legs.size - 1); val least = 0.12f * w; val raw = d.legs.map { (it.minutes / d.minutes).toFloat() * w }
        // Kurze Einheiten (Schwimmen) bleiben erkennbar
        val small = raw.map { it < least }; val left = w - small.count { it } * least; val big = raw.filterIndexed { i, _ -> !small[i] }.sum(); var x = M; val base = b - 44f; val top = t + 10f
        d.legs.forEachIndexed { i, l -> val lw = if (small[i]) least else raw[i] / big * left; val n = (lw / 5.85f).toInt().coerceAtLeast(8); val dx = lw / n; val e = Effort.of(l.share.sport, l.share.trace); val ramp = Ramps.of(l.share.sport, k.paper)
            val done = if (i < p.part.leg || i == p.part.leg && p.part.change) 1f else if (i == p.part.leg) p.x else 0f
            for (q in 0 until n) { val f = e?.at?.invoke((q + 0.5) / n) ?: 0.5f; val on = (q + 0.5f) / n <= done; val c = if (on) Ramps.tone(ramp, f) else alpha(k.ink, 0x24); val y = base - (0.14f + 0.86f * f) * (base - top); g.stroke(c, dx * 0.52f); g.c.drawLine(x + (q + 0.5f) * dx, y, x + (q + 0.5f) * dx, base, g.p) }
            if (!small[i] || d.legs.size < 3 || i == 0) g.caps(l.start, x, b, 19f); if (i == d.legs.lastIndex) g.caps(l.end, W - M, b, 19f, k.sub, Paint.Align.RIGHT)
            x += lw + gap }
    }
}
