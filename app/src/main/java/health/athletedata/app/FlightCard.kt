package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/** Teilen-Stil „Überflug“: als Film der Flug über die Strecke, als Bild der Blick auf die ganze Strecke. */
object FlightCard {
    private const val W = Share.W
    private const val EDGE = 0xFF06140D.toInt()

    /** Spielt nach zurückgelegter Strecke: Die Werte oben passen immer zu dem Punkt, über dem die Kamera gerade fliegt. */
    private class Move(d: RideStream.Data?, val f: Flight) : Play(d) {
        var t = 0.0; private set
        override fun seek(s: Double) { t = s; val w = f.way(s); at = if (w >= 1f) 1f else moment(w); rest = if (w >= 1f) 1f else 0f; whole = (s / f.seconds).toFloat().coerceIn(0f, 1f) }
    }

    private fun scale(h: Int) = if (h >= 1600) 1f else if (h >= 1200) 0.85f else 0.74f
    private fun top(h: Int) = if (h >= 1600) 190f else if (h >= 1200) 60f else 42f
    private fun headEnd(h: Int) = top(h) + 425f * scale(h)
    /** Farben der Strecke: je Sportart eine Farbwelt, darin von locker nach hart (Rad mit FTP: Leistungszonen), für jeden Punkt des Flugs. */
    internal class Tint(a: ActivityShare, f: Flight) {
        val effort = Effort.of(a.sport, a.trace); val look = SharePoster.Look(false, a.sport, Ramps.zones(a.sport, false))
        private val paint = SharePoster.painter(a, effort, look)
        fun at(x: Float) = vivid(SharePoster.paintF(effort, look, paint, x))
        /** Ohne Messwerte einfarbig in der Farbe der Sportart. */
        val base = vivid(Ramps.base(a.sport, false) ?: look.ramp[2])
        val line = effort.let { e -> val known = (a.trace?.km?.count { it != null } ?: 0) >= 20
            IntArray(Flight.N) { i -> val x = i / (Flight.N - 1.0); if (e == null) base else at(if (known) e.byKm((a.routeFromM + x * f.length) / 1000) else e.at(x)) } }
    }
    /** Auf Luftbildern gehen gedeckte Töne unter: heller und kräftiger, der Farbton bleibt. */
    internal fun vivid(c: Int): Int { val v = FloatArray(3); android.graphics.Color.colorToHSV(c, v); v[1] = (v[1] * 1.25f).coerceAtMost(0.85f); v[2] = maxOf(v[2] * 1.1f, 0.86f).coerceAtMost(1f); return android.graphics.Color.HSVToColor(v) }

    private fun flight(a: ActivityShare, h: Int) = Flight(a.route.orEmpty(), W, h, headEnd(h))

    // ---------- Laden ----------

    /** Holt Höhen und Luftbilder für [cams]; gibt die Kacheln zurück. [step] bekommt den Fortschritt 0..1 und bricht mit false ab. */
    private fun load(src: FlightTiles.Source, f: Flight, cams: () -> List<Flight.Cam>, max: Int, step: (Float) -> Boolean): List<MapTiles.Tile> {
        fun heights(area: DoubleArray, n: Int, top: Int, from: Float) = Heights.of(area, n, top) { list ->
            list.zip(FlightTiles.all(list, { step(from + 0.05f * it / list.size) }) { src.height(it) }).mapNotNull { (t, h) -> h?.let { t to it } }.toMap() }
        val near = heights(f.nearArea, 16, 13, 0f); val far = heights(f.farArea, 12, 11, 0.05f)
        f.ground(near, far)
        val tiles = f.tiles(cams(), max)
        val state = FlightTiles.all(tiles, { step(0.1f + 0.9f * it / tiles.size) }) { t -> src.photo(t)?.let { p -> p.bmp.recycle(); p.blank to p.down } }
        if (state.count { it == null } > tiles.size * 0.3) throw FlightTiles.Unavailable(false)
        // Liegt die Strecke selbst zu einem guten Teil auf leeren Flächen, lohnt der Flug nicht
        val empty = tiles.zip(state).filter { (_, s) -> s == null || s.first > 0.9f }.map { (t, s) -> f.world(t) to (s?.second ?: true) }
        val lost = (0 until Flight.N step 10).mapNotNull { i -> empty.firstOrNull { (b, _) -> f.px[i] >= b[0] && f.px[i] < b[2] && f.py[i] >= b[1] && f.py[i] < b[3] } }
        if (lost.size > Flight.N / 10 * 0.4) throw FlightTiles.Unavailable(away = lost.count { it.second } < lost.size / 2)
        src.seal()
        return tiles
    }
    private fun gl(src: FlightTiles.Source, f: Flight, tiles: List<MapTiles.Tile>) = FlightGl(f, tiles) { t -> src.photo(t)?.bmp }

    /** Der Film; Bilder werden erst beim Erstellen geladen. */
    fun film(ctx: Context, a: ActivityShare, height: Int): ShareFilm {
        val f = flight(a, height); val tint = Tint(a, f); val src = FlightTiles.source(ctx, a.route.orEmpty()); var gl: FlightGl? = null
        return ShareFilm(Move(a.trace, f), f.seconds, steady = false,
            prepare = { step -> if (gl == null) { val tiles = load(src, f, f::cams, 300, step); gl = gl(src, f, tiles) } },
            close = { gl?.close(); gl = null }) { p ->
            p as Move; val bmp = p.sheet ?: Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888).also { p.sheet = it }
            val c = f.cam(p.t); checkNotNull(gl) { "not prepared" }.draw(c, bmp); front(ctx, a, bmp, f, tint, c, f.way(p.t), f.out(p.t).toFloat(), p, src.used); bmp
        }
    }

    // ---------- Einzelbild ----------

    private class Kept(val key: Any, val f: Flight, val bmp: Bitmap, val used: List<String>)
    private var kept: Kept? = null

    /** Der Blick am Ende des Flugs; ohne [air] oder ohne Netz auf gezeichnetem Grund. */
    fun still(ctx: Context, a: ActivityShare, height: Int, air: Boolean): Bitmap {
        val back = if (air) synchronized(this) {
            val key = listOf(a.route, height); kept?.takeIf { it.key == key } ?: try {
                val f = flight(a, height); val src = FlightTiles.source(ctx, a.route.orEmpty()); val tiles = load(src, f, { listOf(f.cam(f.seconds)) }, 90) { true }
                val b = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888); gl(src, f, tiles).use { it.draw(f.cam(f.seconds), b) }
                FlightTiles.failed.value = false; Kept(key, f, b, src.used).also { kept = it }
            } catch (e: Exception) { android.util.Log.w("atmeo", "aerial", e); FlightTiles.failed.value = true; null }
        } else null
        val f = back?.f ?: flight(a, height); val bmp = back?.bmp?.copy(Bitmap.Config.ARGB_8888, true) ?: Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888).also { plain(it, f) }
        front(ctx, a, bmp, f, Tint(a, f), f.cam(f.seconds), 1f, 1f, null, back?.used)
        return bmp
    }

    /** Gezeichneter Grund ohne Netz: dunkle Ebene mit Gitter bis zum Horizont. */
    private fun plain(b: Bitmap, f: Flight) {
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val h = b.height.toFloat(); val cam = f.cam(f.seconds)
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF0E1626.toInt(), 0xFF1B2A33.toInt(), 0xFF16241D.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W.toFloat(), h, p); p.shader = null
        val r = (cam.dist * 1.6).toFloat(); val s = r / 14; val u = FloatArray(3); val v = FloatArray(3); p.strokeWidth = 2f
        for (i in -14..14) for (j in -14 until 14) for (turn in 0..1) {
            val a = i * s; val q = j * s; if (turn == 0) { cam.at(a, q, 0f, u); cam.at(a, q + s, 0f, v) } else { cam.at(q, a, 0f, u); cam.at(q + s, a, 0f, v) }
            if (u[2] < 10 || v[2] < 10) continue
            p.color = ((0x46 * (1.35f - (u[2] / cam.dist.toFloat()) * 0.6f).coerceIn(0f, 1f)).toInt() shl 24) or 0x8FD9B4; c.drawLine(u[0], u[1], v[0], v[1], p)
        }
    }

    // ---------- Strecke, Werte und Quellen darüber ----------

    private fun front(ctx: Context, a: ActivityShare, bmp: Bitmap, f: Flight, tint: Tint, cam: Flight.Cam, way: Float, out: Float, play: Play?, /** Bildquellen; null = ohne Luftbild. */ used: List<String>?) {
        val g = SharePoster.Kit(ctx, bmp, tint.look, bmp.height, play); val c = g.c; val h = bmp.height; val q = scale(h)
        // Bis zum Punkt; hinter Bergen nur angedeutet
        val end = (way * (Flight.N - 1)).toInt(); val p = FloatArray(3); val open = Path(); val hidden = Path(); var ox = 0f; var oy = 0f; var had = false; var clear = true
        // Sichtbare Stücke gleicher Farbe hintereinander
        val runs = ArrayList<Pair<Int, Path>>(); var tone = tint.line[0]
        fun add(x: Float, y: Float) {
            if (!had) { open.moveTo(x, y); hidden.moveTo(x, y); runs += tone to Path().apply { moveTo(x, y) } } else {
                (if (clear) open else hidden).lineTo(x, y)
                if (clear) { if (runs.lastOrNull()?.first != tone) runs += tone to Path().apply { moveTo(ox, oy) }; runs.last().second.lineTo(x, y) }
            }
            ox = x; oy = y; had = true
        }
        for (i in 0..end) {
            cam.at(f.px[i], f.py[i], f.pz[i], p)
            // Hinter der Kamera gibt es keinen Bildpunkt
            if (p[2] < cam.dist * 0.05) { had = false; continue }
            tone = tint.line[i]
            if (i % 6 == 0) { val now = f.clear(cam, i); if (now != clear) { clear = now; if (now) runs += tone to Path().apply { moveTo(ox, oy) }; (if (now) open else hidden).moveTo(ox, oy) } }
            add(p[0], p[1])
        }
        val head = cam.let { val e = f.point(way); it.at(e[0], e[1], e[2]) }
        if (had) add(head[0], head[1])
        fun line(path: Path, wd: Float, color: Int, alpha: Int) { g.stroke(color, wd * q); g.p.alpha = alpha; c.drawPath(path, g.p) }
        line(hidden, 17f, EDGE, 70); line(hidden, 10f, tint.base, 90); line(open, 19f, EDGE, 150); runs.forEach { (color, path) -> line(path, 12f, color, 255) }

        // Oben dunkler, damit die Werte auf jedem Bild lesbar bleiben
        val e = headEnd(h) + 230f * q
        g.p.reset(); g.p.shader = LinearGradient(0f, 0f, 0f, e, intArrayOf(0xBF080E1A.toInt(), 0x80080E1A.toInt(), 0x00080E1A), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W.toFloat(), e, g.p); g.p.shader = null

        fun dot(x: Float, y: Float, r: Float, color: Int, alpha: Int) { for ((o, w) in listOf(r + 6f to 0x000000, r to 0xFFFFFF, r * 0.62f to color)) { g.fill(w or (0xFF shl 24)); g.p.alpha = if (w == 0) alpha / 4 else alpha; c.drawCircle(x, y, o * q, g.p) } }
        if (out > 0.02f) { cam.at(f.px[0], f.py[0], f.pz[0], p); dot(p[0], p[1], 15f, 0x0B0F0D, (out * 255).toInt()) }
        dot(head[0], head[1], 22f, tint.line[end], 255)

        val y = top(h); val mid = W / 2f; val name = 56f * q; val nw = g.width("atmeo", name, g.semi); val sign = 60f * q
        g.logo(mid - (nw + sign) / 2 - 4f * q, y + 4f * q, sign, -1); g.text("atmeo", mid - (nw + sign) / 2 + sign + 2f * q, y + 54f * q, name, -1, g.semi)
        g.text(a.title, mid, y + 122f * q, 38f * q, SOFT, g.semi, Paint.Align.CENTER, maxW = W - 120f)
        val (heroes, rest) = ShareReport.split(a); val stats = (heroes + rest).filter { it.label.isNotBlank() && it.value.isNotBlank() }.distinctBy { it.label }.take(3)
        stats.forEachIndexed { i, s -> val x = mid + (i - (stats.size - 1) / 2f) * 336f
            g.caps(s.label, x, y + 222f * q, 24f * q, SOFT, Paint.Align.CENTER, maxW = 320f)
            // Lange Werte schrumpfen, gemessen am fertigen Wert, damit beim Zählen nichts springt
            val size = (112f * q).let { z -> val wide = g.width(s.value, z, g.num); if (wide > 310f) z * 310f / wide else z }
            g.text(g.shown(s), x, y + 326f * q, size, -1, g.num, Paint.Align.CENTER); g.text(s.unit, x, y + 374f * q, 32f * q, SOFT, g.semi, Paint.Align.CENTER) }
        // Quellen, an den Trennpunkten umbrochen
        val credits = used?.let { u -> val out = mutableListOf(""); FlightTiles.credit(u).split(" · ").forEach { w -> val l = if (out.last().isEmpty()) w else out.last() + " · " + w; if (g.width(l, 17f, g.med) <= W - 52f) out[out.lastIndex] = l else out += w }; out.filter { it.isNotEmpty() } }.orEmpty()
        // Was die Farben bedeuten, unten links über der Quelle.
        tint.effort?.let { e -> val ly = h - 52f - 22f * credits.size.coerceAtLeast(1);
            val wide = 20f + g.capsWidth(e.label, 21f) + 20f + g.capsWidth(e.lo, 20f) + 144f + g.capsWidth(e.hi, 20f) + 20f
            // Liegt dort am Ende die Strecke, wechselt sie nach rechts; entschieden am Schlussbild, damit im Film nichts springt
            val last = f.cam(f.seconds); fun over(x: Float) = (0 until Flight.N step 3).count { i -> last.at(f.px[i], f.py[i], f.pz[i], p); p[0] > x - 20f && p[0] < x + wide + 20f && p[1] > ly - 54f && p[1] < ly + 38f }
            val left = over(26f); val x = if (left > 0 && over(W - 26f - wide) < left) W - 26f - wide else 26f
            g.fill(0x8C080E1A.toInt()); c.drawRoundRect(android.graphics.RectF(x, ly - 34f, x + wide, ly + 18f), 26f, 26f, g.p)
            val n = g.caps(e.label, x + 20f, ly, 21f, -1); SharePoster.legendAt(g, e, x + 20f + n + 20f, ly, tint::at, SOFT) }
        credits.asReversed().forEachIndexed { i, l -> g.text(l, W - 26f, h - 22f - i * 22f, 17f, 0xD0FFFFFF.toInt(), g.med, Paint.Align.RIGHT) }
    }
    private const val SOFT = 0xFFDDE5F0.toInt()
}
