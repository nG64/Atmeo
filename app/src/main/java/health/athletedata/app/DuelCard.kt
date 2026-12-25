package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Path
import health.athletedata.app.SharePoster.M
import health.athletedata.app.SharePoster.W
import health.athletedata.app.SharePoster.alpha
import health.athletedata.app.SharePoster.small
import health.athletedata.app.SharePoster.story
import kotlin.math.abs

/** Zwei Einheiten auf derselben Strecke, die zur selben Zeit losfahren: Wer liegt wo, und wie groß ist der Abstand? */
class Duel(val now: RideStream.Data, val then: RideStream.Data) {
    /** Zurückgelegter Anteil nach Zeit und umgekehrt; die Gesamtlänge ist bei beiden 1, weil GPS nie ganz gleich misst. */
    private class Line(d: RideStream.Data) {
        private val pts = d.t.indices.mapNotNull { i -> d.km[i]?.let { (d.t[i] - d.start).toDouble() to it } }
        val seconds = d.duration.toDouble(); val km = pts.lastOrNull()?.second ?: 0.0; val ok = pts.size >= 20 && km > 0.5
        private val sec = DoubleArray(pts.size) { pts[it].first }; private val way = DoubleArray(pts.size).also { w -> var top = 0.0; pts.forEachIndexed { i, p -> top = maxOf(top, p.second / km.coerceAtLeast(1e-6)); w[i] = top } }
        private fun look(x: DoubleArray, y: DoubleArray, v: Double): Double { if (x.isEmpty()) return 0.0; var lo = 0; var hi = x.lastIndex; if (v <= x[0]) return y[0]; if (v >= x[hi]) return y[hi]
            while (hi - lo > 1) { val m = (lo + hi) / 2; if (x[m] <= v) lo = m else hi = m }; return y[lo] + (y[hi] - y[lo]) * ((v - x[lo]) / (x[hi] - x[lo]).coerceAtLeast(1e-9)) }
        fun at(s: Double) = if (s >= seconds) 1.0 else look(sec, way, s)
        fun whenAt(f: Double) = if (f >= 1.0) seconds else look(way, sec, f)
    }
    private val a = Line(now); private val b = Line(then)
    val ok get() = a.ok && b.ok
    val km get() = a.km
    /** So lange, bis auch der Langsamere im Ziel ist. */
    val seconds get() = maxOf(a.seconds, b.seconds)
    fun wayNow(s: Double) = a.at(s)
    fun wayThen(s: Double) = b.at(s)
    /** Rückstand (+) oder Vorsprung (−) in Sekunden an der Stelle, an der man heute gerade ist. */
    fun gap(s: Double): Double = if (s >= a.seconds) a.seconds - b.seconds else s - b.whenAt(a.at(s))
    fun gapAt(f: Double) = a.whenAt(f) - b.whenAt(f)
    /** Heute vorn? Abstand in Metern auf der Strecke. */
    fun meters(s: Double) = (a.at(s) - b.at(s)) * a.km * 1000
    val lead: Double by lazy { (0..200).maxOf { meters(seconds * it / 200) } }
    val timeNow get() = a.seconds
    val timeThen get() = b.seconds
}

object DuelCard {
    private const val RUN = 10.0; private const val LEAD = 0.6; private const val HOLD = 2.6

    /** Läuft gleichmäßig, damit der Abstand ehrlich wirkt; nur Start und Ziel sind weich. */
    private class Clock(private val f: Double) : Play(null, 1.0) {
        val total get() = LEAD + RUN * f + HOLD
        override fun seek(s: Double) { now = s; val x = ((s - LEAD) / (RUN * f)).coerceIn(0.0, 1.0); val e = 0.04
            at = (if (x < e) x * x / (2 * e) else if (x > 1 - e) 1 - e - (1 - x) * (1 - x) / (2 * e) else x - e / 2).div(1 - e).toFloat().coerceIn(0f, 1f); if (x >= 1.0) at = 1f
            rest = ease(((s - LEAD - RUN * f) / 0.7).toFloat()); whole = (s / total).toFloat().coerceIn(0f, 1f) }
    }

    fun film(ctx: Context, v: Versus, paper: Boolean, height: Int): ShareFilm? { val d = duel(v) ?: return null; val p = Clock(v.now.film.length.f); return ShareFilm(p, p.total) { q -> card(ctx, v, paper, height, q, d) } }
    fun duel(v: Versus): Duel? = v.now.trace?.let { a -> v.old.trace?.let { b -> Duel(a, b).takeIf { it.ok } } }

    private fun clock(s: Double) = RideStream.clock(Math.round(s).toDouble())
    private fun sign(s: Double) = Math.round(s).let { (if (it < 0) "−" else if (it > 0) "+" else "±") + clock(abs(it).toDouble()) }

    fun card(ctx: Context, v: Versus, paper: Boolean, height: Int, play: Play? = null, duel: Duel? = duel(v)): Bitmap {
        val a = v.now; val d = duel ?: return PosterCards.versus(ctx, v, paper, height); val at = play?.at ?: 1f; val s = d.seconds * at; val end = d.gap(d.seconds)
        val lead = t("Größter Vorsprung", "Biggest lead"); val metres = d.lead >= 10; val live = t("Abstand", "Gap")
        val stats = listOfNotNull(ShareReport.Stat(v.labelNow, clock(d.timeNow), ""), ShareReport.Stat(v.labelThen, clock(d.timeThen), ""), if (metres) ShareReport.Stat(lead, "${Math.round(d.lead / 10) * 10}", "m") else null)
        if (at < 1f) play?.own = mapOf("" to sign(d.gap(s)), v.labelNow to clock(minOf(s, d.timeNow)), v.labelThen to clock(minOf(s, d.timeThen)), lead to "${Math.round((0..40).maxOf { d.meters(s * it / 40) }.coerceAtLeast(0.0) / 10) * 10}")
        return SharePoster.poster(ctx, a.sport, paper, height, t("Duell", "Duel"), v.apart, a.title, ShareReport.Stat("", sign(end), if (abs(end) >= 3600) "h" else "min"), stats, play = play) { g, t, b ->
            val k = g.k; val chart = if (g.small) 0f else if (g.story) 300f else 190f; val low = b - chart - (if (g.small) 40f else 60f)
            val pts = a.route.orEmpty(); val grey = Ramps.mix(k.bg, k.ink, 0.62f)
            if (pts.size >= 2) {
                val xy = RouteShape.project(pts, W - 2 * M + 40f, low - t, if (g.small) 40f else 66f).map { (x, y) -> x + M - 20f to y + t }
                SharePoster.still(g) { SharePoster.land(g, xy, t - 70f, t + 70f, low + 40f) }
                val cum = DoubleArray(pts.size); for (i in 1 until pts.size) cum[i] = cum[i - 1] + RouteShape.meters(pts[i - 1], pts[i])
                fun spot(f: Double): Pair<Int, Pair<Float, Float>> { val m = (f * d.km * 1000 - a.routeFromM).coerceIn(0.0, cum.last()); var i = cum.indexOfFirst { it >= m }.coerceAtLeast(1); if (i > cum.lastIndex) i = cum.lastIndex
                    val u = ((m - cum[i - 1]) / (cum[i] - cum[i - 1]).coerceAtLeast(1e-6)).toFloat(); return i to (xy[i - 1].first + (xy[i].first - xy[i - 1].first) * u to xy[i - 1].second + (xy[i].second - xy[i - 1].second) * u) }
                fun path(p: List<Pair<Float, Float>>) = Path().apply { p.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) } }
                val lw = if (g.small) 9f else 12f; val (i1, me) = spot(d.wayNow(s)); val (_, old) = spot(d.wayThen(s))
                g.stroke(k.bg, lw * 2f); g.c.drawPath(path(xy), g.p); g.stroke(alpha(k.ink, 0x50), 4f); g.c.drawPath(path(xy), g.p)
                val done = path(xy.take(i1) + me)
                if (!paper) { g.stroke(alpha(k.accent, 0x5A), lw * 2.2f); g.p.maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL); g.c.drawPath(done, g.p) }
                g.stroke(k.accent, lw); g.c.drawPath(done, g.p)
                if (at < 1f) {
                    g.fill(k.bg); g.c.drawCircle(old.first, old.second, 21f, g.p); g.fill(grey); g.c.drawCircle(old.first, old.second, 16f, g.p); g.fill(k.bg); g.c.drawCircle(old.first, old.second, 8f, g.p)
                    if (!paper) { g.fill(alpha(k.accent, 0x80)); g.p.maskFilter = BlurMaskFilter(22f, BlurMaskFilter.Blur.NORMAL); g.c.drawCircle(me.first, me.second, 26f, g.p) }
                    g.fill(k.bg); g.c.drawCircle(me.first, me.second, 25f, g.p); g.fill(k.ink); g.c.drawCircle(me.first, me.second, 20f, g.p); g.fill(k.accent); g.c.drawCircle(me.first, me.second, 13f, g.p)
                }
            }
            val text = if (at < 1f) d.meters(s).let { m -> val r = Math.round(abs(m) / 10) * 10; if (r < 10) t("gleichauf", "level") else if (m > 0) t("$r m vorn", "$r m ahead") else t("$r m zurück", "$r m behind") }
                else if (end < -0.5) t("schneller als beim letzten Mal", "faster than last time") else if (end > 0.5) t("länger als beim letzten Mal", "longer than last time") else t("genauso schnell wie beim letzten Mal", "just as fast as last time")
            if (chart > 0f) gapLine(g, d, v, at, s, low + 34f, b - 56f, live, grey)
            g.text(text, M, b + (if (g.small) 8f else 24f), if (g.small) 34f else 46f, k.ink, g.semi, maxW = W - 2 * M)
        }
    }

    /** Abstand über die Strecke: über der Mittellinie heute vorn, darunter zurück. */
    private fun gapLine(g: SharePoster.Kit, d: Duel, v: Versus, at: Float, s: Double, t: Float, b: Float, label: String, grey: Int) {
        val k = g.k; val n = 150; val dx = (W - 2 * M) / n; val y0 = t + 40f; val gaps = DoubleArray(n) { -d.gapAt((it + 0.5) / n) }; val hi = maxOf(gaps.max(), 0.0); val lo = minOf(gaps.min(), 0.0); val span = maxOf(hi - lo, 20.0)
        val zero = (y0 + (hi + (span - (hi - lo)) / 2) / span * (b - y0)).toFloat(); val here = if (at >= 1f) 1.0 else d.wayNow(s)
        g.caps(label, M, t + 6f, 21f, k.ink)
        val w2 = g.caps(v.labelThen, W - M, t + 6f, 20f, k.sub, Paint.Align.RIGHT); g.fill(grey); g.c.drawCircle(W - M - w2 - 18f, t - 1f, 7f, g.p)
        val w1 = g.caps(v.labelNow, W - M - w2 - 56f, t + 6f, 20f, k.ink, Paint.Align.RIGHT); g.fill(k.accent); g.c.drawCircle(W - M - w2 - 56f - w1 - 18f, t - 1f, 7f, g.p)
        g.hair(zero)
        gaps.forEachIndexed { i, x -> if ((i + 0.5) / n > here) return@forEachIndexed; val h = (x / span * (b - y0)).toFloat(); if (abs(h) < 1.5f) return@forEachIndexed
            g.stroke(if (x >= 0) k.accent else grey, dx * 0.56f, Paint.Cap.BUTT); g.c.drawLine(M + (i + 0.5f) * dx, zero, M + (i + 0.5f) * dx, zero - h, g.p) }
    }
}
