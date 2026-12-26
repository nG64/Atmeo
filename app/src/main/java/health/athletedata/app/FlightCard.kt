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
    private class Move(d: RideStream.Data?, val f: Flight, /** So viel länger als üblich: Derselbe Flug läuft langsamer oder schneller. */ private val slow: Double) : Play(d) {
        var t = 0.0; private set
        override fun seek(s: Double) { t = s / slow; now = t; val w = f.way(t); at = if (w >= 1f) 1f else moment(f.real(w)); rest = if (w >= 1f) 1f else 0f; whole = (t / f.seconds).toFloat().coerceIn(0f, 1f) }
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
            IntArray(Flight.N) { i -> val x = f.real(i / (Flight.N - 1f)).toDouble(); if (e == null) base else at(if (known) e.byKm((a.routeFromM + x * f.ridden) / 1000) else e.at(x)) } }
    }
    /** Auf Luftbildern gehen gedeckte Töne unter: heller und kräftiger, der Farbton bleibt. */
    internal fun vivid(c: Int): Int { val v = FloatArray(3); android.graphics.Color.colorToHSV(c, v); v[1] = (v[1] * 1.25f).coerceAtMost(0.85f); v[2] = maxOf(v[2] * 1.1f, 0.86f).coerceAtMost(1f); return android.graphics.Color.HSVToColor(v) }

    /** Platz am Fuß für Quellen, Legende und Höhenprofil. */
    private fun profileH(h: Int) = if (h >= 1600) 84f else if (h >= 1200) 60f else 44f
    private fun flight(a: ActivityShare, h: Int) = Flight(a.route.orEmpty(), W, h, headEnd(h), if (a.film.marks && a.trace?.let { it.has(it.alt) } == true) h - 196f - profileH(h) else h * 0.9f)
    /** Was außer der Strecke im Bild steht. */
    internal class Extras(ctx: Context, a: ActivityShare, f: Flight, h: Int) {
        /** Entsteht erst beim Zeichnen: Die Höhen verändern den Blick. */
        val places by lazy { if (a.film.places) Places.around(Places.all(ctx), f).takeIf { it.isNotEmpty() }?.let { Places.Board(it, f, W.toFloat(), headEnd(h) + 12f, h - 210f - profileH(h), scale(h)) } else null }
        val marks = if (a.film.marks) FlightMarks.of(a, f.ridden).map { it.copy(at = f.spot(it.at)) } else emptyList()
        val profile = if (a.film.marks) FlightMarks.profile(a, f.ridden, 160) else null
        val shots = FlightMarks.shots(a, a.film.photos, f.ridden).map { it.copy(at = f.spot(it.at)) }
    }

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
        val f = flight(a, height); val tint = Tint(a, f); val more = Extras(ctx, a, f, height); val src = FlightTiles.source(ctx, a.route.orEmpty()); var gl: FlightGl? = null
        return ShareFilm(Move(a.trace, f, a.film.length.f), f.seconds * a.film.length.f, steady = false,
            prepare = { step -> if (gl == null) { val tiles = load(src, f, f::cams, 300, step); gl = gl(src, f, tiles) } },
            close = { gl?.close(); gl = null }) { p ->
            p as Move; val bmp = p.sheet ?: Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888).also { p.sheet = it }
            val c = f.cam(p.t); checkNotNull(gl) { "not prepared" }.draw(c, bmp); front(ctx, a, bmp, f, tint, c, f.way(p.t), f.out(p.t).toFloat(), p, src.used, more, p.t); bmp
        }
    }

    /** Wie viele der gewählten Fotos an ihrer echten Stelle liegen; null ohne Fotos. */
    fun placed(a: ActivityShare): String? {
        if (a.film.photos.isEmpty() || a.route.isNullOrEmpty()) return null
        val n = a.film.photos.size; val sure = FlightMarks.shots(a, a.film.photos, flight(a, Share.H).ridden).count { it.sure }
        return when (sure) {
            n -> if (n == 1) t("Das Foto liegt dort, wo du es aufgenommen hast.", "The photo sits where you took it.") else t("Alle Fotos liegen dort, wo du sie aufgenommen hast.", "All photos sit where you took them.")
            0 -> t("Die Aufnahmezeit passt nicht zu dieser Einheit oder fehlt. Die Fotos sind gleichmäßig verteilt.", "The time the photos were taken is missing or doesn't match this session. The photos are spread evenly.")
            else -> t("$sure von $n Fotos liegen an ihrer echten Stelle, die übrigen sind verteilt, weil ihre Aufnahmezeit nicht passt.", "$sure of $n photos sit where you took them, the rest are spread out because their time doesn't match.")
        }
    }

    // ---------- Einzelbild ----------

    /** Wovon der Endblick außer Strecke und Format noch abhängt. */
    private fun f0(a: ActivityShare) = a.film.marks
    private class Kept(val key: Any, val f: Flight, val bmp: Bitmap, val used: List<String>)
    private var kept: Kept? = null

    /** Der Blick am Ende des Flugs; ohne [air] oder ohne Netz auf gezeichnetem Grund. */
    fun still(ctx: Context, a: ActivityShare, height: Int, air: Boolean, /** Für kleine Bilder: nur nehmen, was schon geladen ist. */ keptOnly: Boolean = false): Bitmap {
        val back = if (keptOnly) kept?.takeIf { air && it.key == listOf(a.route, height, f0(a)) } else if (air) synchronized(this) {
            val key = listOf(a.route, height, f0(a)); kept?.takeIf { it.key == key } ?: try {
                val f = flight(a, height); val src = FlightTiles.source(ctx, a.route.orEmpty()); val tiles = load(src, f, { listOf(f.cam(f.seconds)) }, 90) { true }
                val b = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888); gl(src, f, tiles).use { it.draw(f.cam(f.seconds), b) }
                FlightTiles.failed.value = false; Kept(key, f, b, src.used).also { kept = it }
            } catch (e: Exception) { android.util.Log.w("atmeo", "aerial", e); FlightTiles.failed.value = true; null }
        } else null
        val f = back?.f ?: flight(a, height); val bmp = back?.bmp?.copy(Bitmap.Config.ARGB_8888, true) ?: Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888).also { plain(it, f) }
        front(ctx, a, bmp, f, Tint(a, f), f.cam(f.seconds), 1f, 1f, null, back?.used, Extras(ctx, a, f, height), f.seconds)
        return bmp
    }

    /** Ein Augenblick [t] (Sekunden) des Flugs auf gezeichnetem Grund, zum Prüfen ohne Netz und Grafikchip. */
    internal fun sketch(ctx: Context, a: ActivityShare, height: Int, f: Flight, more: Extras, t: Double): Bitmap {
        val cam = f.cam(t); val b = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888); plain(b, f, cam); front(ctx, a, b, f, Tint(a, f), cam, f.way(t), f.out(t).toFloat(), null, null, more, t); return b
    }
    internal fun flightOf(a: ActivityShare, h: Int) = flight(a, h)

    /** Gezeichneter Grund ohne Netz: dunkle Ebene mit Gitter bis zum Horizont. */
    private fun plain(b: Bitmap, f: Flight, cam: Flight.Cam = f.cam(f.seconds)) {
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val h = b.height.toFloat()
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF0E1626.toInt(), 0xFF1B2A33.toInt(), 0xFF16241D.toInt()), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W.toFloat(), h, p); p.shader = null
        val r = (cam.dist * 1.6).toFloat(); val s = r / 14; val u = FloatArray(3); val v = FloatArray(3); p.strokeWidth = 2f
        for (i in -14..14) for (j in -14 until 14) for (turn in 0..1) {
            val a = i * s; val q = j * s; if (turn == 0) { cam.at(a, q, 0f, u); cam.at(a, q + s, 0f, v) } else { cam.at(q, a, 0f, u); cam.at(q + s, a, 0f, v) }
            if (u[2] < 10 || v[2] < 10) continue
            p.color = ((0x46 * (1.35f - (u[2] / cam.dist.toFloat()) * 0.6f).coerceIn(0f, 1f)).toInt() shl 24) or 0x8FD9B4; c.drawLine(u[0], u[1], v[0], v[1], p)
        }
    }

    // ---------- Strecke, Werte und Quellen darüber ----------

    private fun front(ctx: Context, a: ActivityShare, bmp: Bitmap, f: Flight, tint: Tint, cam: Flight.Cam, way: Float, out: Float, play: Play?, /** Bildquellen; null = ohne Luftbild. */ used: List<String>?, more: Extras, /** Zeit im Film. */ t: Double) {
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

        val busy = signs(g, f, cam, way, out, more, q, h) + floatArrayOf(head[0] - 34f * q, head[1] - 34f * q, head[0] + 34f * q, head[1] + 34f * q, 1f)
        more.places?.let { places(g, it, cam, t, busy, q) }
        val y = top(h); val mid = W / 2f; val name = 56f * q; val nw = g.width("atmeo", name, g.semi); val sign = 60f * q
        g.logo(mid - (nw + sign) / 2 - 4f * q, y + 4f * q, sign, -1); g.text("atmeo", mid - (nw + sign) / 2 + sign + 2f * q, y + 54f * q, name, -1, g.semi)
        g.text(listOf(MyLook.name, a.title).filter { it.isNotBlank() }.joinToString(" · "), mid, y + 122f * q, 38f * q, SOFT, g.semi, Paint.Align.CENTER, maxW = W - 120f)
        val (heroes, rest) = ShareReport.split(a); val stats = (heroes + rest).filter { it.label.isNotBlank() && it.value.isNotBlank() }.distinctBy { it.label }.take(3)
        stats.forEachIndexed { i, s -> val x = mid + (i - (stats.size - 1) / 2f) * 336f
            g.caps(s.label, x, y + 222f * q, 24f * q, SOFT, Paint.Align.CENTER, maxW = 320f)
            // Lange Werte schrumpfen, gemessen am fertigen Wert, damit beim Zählen nichts springt
            val size = (112f * q).let { z -> val wide = g.width(s.value, z, g.num); if (wide > 310f) z * 310f / wide else z }
            g.text(g.shown(s), x, y + 326f * q, size, -1, g.num, Paint.Align.CENTER); g.text(s.unit, x, y + 374f * q, 32f * q, SOFT, g.semi, Paint.Align.CENTER) }
        // Quellen, an den Trennpunkten umbrochen
        val credits = used?.let { u -> val out = mutableListOf(""); (FlightTiles.credit(u) + if (more.places != null) t(" · Orte: ", " · Places: ") + Places.CREDIT else "").split(" · ").forEach { w -> val l = if (out.last().isEmpty()) w else out.last() + " · " + w; if (g.width(l, 17f, g.med) <= W - 52f) out[out.lastIndex] = l else out += w }; out.filter { it.isNotEmpty() } }.orEmpty()
        // Was die Farben bedeuten, unten links über der Quelle.
        tint.effort?.let { e -> val ly = h - 52f - 22f * credits.size.coerceAtLeast(1);
            val wide = 20f + g.capsWidth(e.label, 21f) + 20f + g.capsWidth(e.lo, 20f) + 144f + g.capsWidth(e.hi, 20f) + 20f
            // Liegt dort am Ende die Strecke, wechselt sie nach rechts; entschieden am Schlussbild, damit im Film nichts springt
            val last = f.cam(f.seconds); fun over(x: Float) = (0 until Flight.N step 3).count { i -> last.at(f.px[i], f.py[i], f.pz[i], p); p[0] > x - 20f && p[0] < x + wide + 20f && p[1] > ly - 54f && p[1] < ly + 38f }
            val left = over(26f); val x = if (left > 0 && over(W - 26f - wide) < left) W - 26f - wide else 26f
            g.fill(0x8C080E1A.toInt()); c.drawRoundRect(android.graphics.RectF(x, ly - 34f, x + wide, ly + 18f), 26f, 26f, g.p)
            val n = g.caps(e.label, x + 20f, ly, 21f, -1); SharePoster.legendAt(g, e, x + 20f + n + 20f, ly, tint::at, SOFT) }
        more.profile?.let { v -> profile(g, v, f.real(way), h - 52f - 22f * credits.size.coerceAtLeast(1) - (if (tint.effort != null) 60f else -10f), profileH(h), tint.base) }
        credits.asReversed().forEachIndexed { i, l -> g.text(l, W - 26f, h - 22f - i * 22f, 17f, 0xD0FFFFFF.toInt(), g.med, Paint.Align.RIGHT) }
    }

    /** Höhenprofil der ganzen Strecke; der zurückgelegte Teil ist hell. */
    private fun profile(g: SharePoster.Kit, v: FloatArray, way: Float, y1: Float, tall: Float, color: Int) {
        val c = g.c; val l = 26f; val r = W - 26f
        fun x(i: Int) = l + (r - l) * i / (v.size - 1)
        fun y(i: Int) = y1 - 6f - v[i] * (tall - 18f)
        g.fill(0x8C080E1A.toInt()); c.drawRoundRect(android.graphics.RectF(l, y1 - tall - 6f, r, y1 + 6f), 20f, 20f, g.p)
        c.save(); c.clipPath(Path().apply { addRoundRect(android.graphics.RectF(l, y1 - tall - 6f, r, y1 + 6f), 20f, 20f, Path.Direction.CW) })
        val line = Path().apply { v.indices.forEach { if (it == 0) moveTo(x(it), y(it)) else lineTo(x(it), y(it)) } }; val area = Path(line).apply { lineTo(r, y1 + 6f); lineTo(l, y1 + 6f); close() }
        g.fill(0x26FFFFFF); c.drawPath(area, g.p); val here = l + (r - l) * way
        c.save(); c.clipRect(l, 0f, here, g.height.toFloat()); g.fill(color); g.p.alpha = 0x70; c.drawPath(area, g.p); c.restore()
        g.stroke(0x8CFFFFFF.toInt(), 2.5f); c.drawPath(line, g.p); c.save(); c.clipRect(l, 0f, here, g.height.toFloat()); g.stroke(-1, 4f); c.drawPath(line, g.p); c.restore(); c.restore()
        val q = way * (v.size - 1); val i = q.toInt().coerceAtMost(v.size - 2); val hy = y(i) + (y(i + 1) - y(i)) * (q - i); val hx = here.coerceIn(l + 12f, r - 12f)
        g.fill(-1); c.drawCircle(hx, hy, 11f, g.p); g.fill(color); c.drawCircle(hx, hy, 7f, g.p)
    }

    /** Schilder und Fotos an ihrer Stelle der Strecke: im Vorbeiflug nacheinander, am Ende alle zusammen. */
    private fun signs(g: SharePoster.Kit, f: Flight, cam: Flight.Cam, way: Float, out: Float, more: Extras, q: Float, h: Int): List<FloatArray> {
        val used = mutableListOf<FloatArray>(); val c = g.c; val p = FloatArray(3); val taken = mutableListOf<android.graphics.RectF>(); val roof = headEnd(h) + 12f; val floor = h - 210f - profileH(h)
        // So lange (in Sekunden Flugzeit) ist ein Schild vor und nach dem Vorbeiflug zu sehen
        fun near(at: Float, before: Double, after: Double): Float { val s = (way - at) * f.run; return if (s < -before || s > after) 0f else Play.ease(minOf(((s + before) / 0.35), ((after - s) / 0.35)).toFloat()) * (1 - out) }
        fun spot(at: Float): Boolean { val i = f.point(at); cam.at(i[0], i[1], i[2], p); return p[2] > cam.dist * 0.05 && p[0] in 0f..W.toFloat() && p[1] in roof..h.toFloat() }
        fun pole(x: Float, y: Float, y0: Float, a: Float) { g.stroke(-1, 3f); g.p.alpha = (a * 220).toInt(); c.drawLine(x, y, x, y0, g.p); g.fill(-1); g.p.alpha = (a * 255).toInt(); c.drawCircle(x, y, 7f, g.p) }

        // Am Ende die Fotos als kleine runde Bilder, damit die Strecke frei bleibt
        for (s in more.shots) { val a = Play.ease((out - 0.5f) * 2); if (a <= 0f || !spot(s.at)) continue
            val r = 50f * q; val x = p[0].coerceIn(r + 20f, W - r - 20f); val y = (p[1] - 96f * q).coerceIn(roof + r, floor); val box = android.graphics.RectF(x - r, y - r, x + r, y + r)
            if (taken.any { android.graphics.RectF.intersects(it, box) }) continue
            taken += box; used += floatArrayOf(box.left, box.top, box.right, p[1], a); pole(p[0], p[1], y + r, a); picture(g, s.bmp, box, r, a) }
        for (m in more.marks) { val a = maxOf(near(m.at, 1.1, 1.0), Play.ease((out - 0.5f) * 2)); if (a <= 0f || !spot(m.at)) continue
            // Während ein Foto groß im Bild steht, wartet das Schild auf den Schlussblick
            if (out < 0.5f && more.shots.any { near(it.at, 0.9, 1.4) > 0f }) continue
            val z = 1f * q.coerceAtLeast(0.82f); val vw = g.width(m.value, 46f * z, g.num); val lw = g.capsWidth(m.label, 18f * z); val w = maxOf(vw, lw) + 40f * z; val t = 92f * z
            val x = (p[0] - w / 2).coerceIn(20f, W - 20f - w)
            // Freien Platz suchen: erst darüber in wachsender Höhe, sonst kein Schild
            val top = listOf(70f, 160f, 250f, 340f).map { p[1] - it * z - t }.firstOrNull { y -> y >= roof && taken.none { android.graphics.RectF.intersects(it, android.graphics.RectF(x - 10f, y - 10f, x + w + 10f, y + t + 10f)) } } ?: continue
            val box = android.graphics.RectF(x, top, x + w, top + t); taken += box; used += floatArrayOf(box.left, box.top, box.right, box.bottom, a); pole(p[0], p[1], top + t, a)
            g.fill(0x080E1A); g.p.alpha = (a * 214).toInt(); c.drawRoundRect(box, 20f * z, 20f * z, g.p)
            val ink = { k: Int -> (k and 0xFFFFFF) or ((a * 255).toInt() shl 24) }
            g.caps(m.label, x + 20f * z, top + 30f * z, 18f * z, ink(SOFT)); g.text(m.value, x + 20f * z, top + 76f * z, 46f * z, ink(-1), g.num) }
        // Das Foto des Augenblicks groß und mittig über dem Punkt
        for (s in more.shots) { val a = near(s.at, 0.9, 1.4); if (a <= 0f || !spot(s.at)) continue
            val wide = s.bmp.width.toFloat() / s.bmp.height; val room = (p[1] - 60f * q - roof - 20f).coerceAtLeast(120f); var bw = (if (wide > 1) 620f else 430f) * q; var bh = bw / wide
            if (bh > room) { bh = room; bw = bh * wide }
            val grow = 0.86f + 0.14f * a; bw *= grow; bh *= grow; val x = (p[0]).coerceIn(bw / 2 + 24f, W - bw / 2 - 24f); val y1 = p[1] - 60f * q
            val box = android.graphics.RectF(x - bw / 2, y1 - bh, x + bw / 2, y1); used += floatArrayOf(box.left, box.top, box.right, box.bottom, a); pole(p[0], p[1], y1, a); picture(g, s.bmp, box, 22f * q, a) }
        return used
    }
    /** Ortsnamen wie auf einer Karte: weiß mit dunklem Rand und einem Punkt am Ort. */
    private fun places(g: SharePoster.Kit, board: Places.Board, cam: Flight.Cam, t: Double, busy: List<FloatArray>, q: Float) {
        for (l in board.at(t, cam, busy) { s, z -> g.width(s, z, g.semi) }) {
            val a = (l.alpha * 235).toInt(); val edge = (a * 0.8f).toInt() shl 24 or 0x06140D
            g.fill(edge); g.c.drawCircle(l.x, l.y, 8f * q, g.p); g.fill(a shl 24 or 0xFFFFFF); g.c.drawCircle(l.x, l.y, 5f * q, g.p)
            g.width(l.spot.name, l.size, g.semi); g.p.textAlign = Paint.Align.CENTER; val y = l.y - 16f * q
            g.p.style = Paint.Style.STROKE; g.p.strokeJoin = Paint.Join.ROUND; g.p.strokeWidth = l.size * 0.2f; g.p.color = edge; g.c.drawText(l.spot.name, l.x, y, g.p)
            g.p.style = Paint.Style.FILL; g.p.color = a shl 24 or 0xFFFFFF; g.c.drawText(l.spot.name, l.x, y, g.p); g.p.reset() }
    }
    /** Foto mit weißem Rahmen und runden Ecken; quadratische Rahmen zeigen die Mitte. */
    private fun picture(g: SharePoster.Kit, b: Bitmap, box: android.graphics.RectF, r: Float, a: Float) {
        val e = 7f; val alpha = (a * 255).toInt(); g.fill(-1); g.p.alpha = alpha; g.c.drawRoundRect(android.graphics.RectF(box.left - e, box.top - e, box.right + e, box.bottom + e), r + e, r + e, g.p)
        val s = maxOf(box.width() / b.width, box.height() / b.height); val m = android.graphics.Matrix().apply { setScale(s, s); postTranslate(box.centerX() - b.width * s / 2, box.centerY() - b.height * s / 2) }
        g.fill(-1); g.p.isFilterBitmap = true; g.p.alpha = alpha; g.p.shader = android.graphics.BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }; g.c.drawRoundRect(box, r, r, g.p); g.p.shader = null
    }
    private const val SOFT = 0xFFDDE5F0.toInt()
}
