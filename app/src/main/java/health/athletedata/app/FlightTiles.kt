package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Luftbilder und Höhen für den Überflug. Geladen wird nur, wenn der Schalter an ist, und nur, was im Bild vorkommt.
 * Luftbilder: amtliche Dienste der Bundesländer ([AirState]), wo sie nichts zeigen das Satellitenbild Sentinel-2 cloudless 2016 (EOX). Höhen: Terrain Tiles auf AWS.
 */
object FlightTiles {
    /** Hier gibt es keine Luftbilder oder der Dienst antwortet nicht. [away] = Gegend ohne Bilder. */
    class Unavailable(val away: Boolean) : Exception(if (away) "no aerial images here" else "aerial service not reachable")

    /** Woher Bilder und Höhen kommen; Tests setzen hier etwas anderes ein. */
    interface Source { fun photo(t: MapTiles.Tile): Photo?; fun height(t: MapTiles.Tile): FloatArray?
        /** Quellen der Bilder, die wirklich verwendet wurden. */ val used: List<String> get() = emptyList()
        /** Ab jetzt nichts mehr aus dem Netz holen: Beim Zeichnen darf nichts warten. */ fun seal() {} }
    /** Bild einer Kachel. [blank] = Anteil, für den es kein brauchbares Bild gibt; [down] = dabei hat ein Dienst nicht geantwortet. */
    class Photo(val bmp: Bitmap, val blank: Float, val down: Boolean = false)

    const val SIZE = 512
    fun credit(used: List<String>) = t("Luftbild (bearbeitet): ", "Aerial images (edited): ") + used.joinToString(" · ") + t(" · Höhen: ", " · Elevation: ") + "Terrain Tiles (Copernicus, SRTM)"
    /** Der letzte Versuch für die Vorschau ist gescheitert (Hinweis im Teilen-Studio). */
    val failed = MutableStateFlow(false)

    // ---------- Wo gibt es Bilder? ----------

    internal fun inside(p: RouteShape.Point) = AirState.entries.any { it.has(p.lat, p.lng) }
    /** Liegt die Strecke (fast) ganz im Gebiet mit Luftbildern und ist sie lang genug für einen Flug? */
    fun covers(route: List<RouteShape.Point>?): Boolean {
        if (route == null || route.size < 10) return false
        var m = 0.0; for (i in 1 until route.size) m += RouteShape.meters(route[i - 1], route[i])
        return m >= 800 && route.count(::inside) >= route.size * 0.85
    }

    // ---------- Laden ----------

    internal fun heightUrl(t: MapTiles.Tile) = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/${t.z}/${t.x}/${t.y}.png"

    /** Höhen stecken in den Farben: Rot · 256 + Grün + Blau / 256 − 32768 Meter. */
    internal fun heights(b: Bitmap): FloatArray { val p = IntArray(Heights.SIZE * Heights.SIZE); b.getPixels(p, 0, Heights.SIZE, 0, 0, Heights.SIZE, Heights.SIZE)
        return FloatArray(p.size) { val c = p[it]; ((c shr 16 and 255) * 256 + (c shr 8 and 255) + (c and 255) / 256f - 32768f).coerceIn(-500f, 9000f) } }

    /** Ton für Flächen, für die es keine Bilder gibt (hinter der Landesgrenze). */
    internal const val LAND = 0xFF5F6550.toInt()

    private const val CELLS = 64
    /** Felder ohne Bild: Die Dienste liefern dort reines Weiß, manche auch Schwarz ([black]). null = alles da. */
    private fun holes(b: Bitmap, black: Boolean): Pair<BooleanArray, Float>? {
        val n = CELLS; val w = b.width; val cell = w / n; val row = IntArray(w * cell); val white = BooleanArray(n * n); var c = 0
        for (y in 0 until n) { b.getPixels(row, 0, w, 0, y * cell, w, cell)
            for (x in 0 until n) { var hi = true; var lo = black
                loop@ for (j in 0 until cell) for (i in 0 until cell) { val p = row[j * w + x * cell + i]; val r = p shr 16 and 255; val g = p shr 8 and 255; val u = p and 255
                    if (r < 250 || g < 250 || u < 250) hi = false; if (r > 4 || g > 4 || u > 4) lo = false; if (!hi && !lo) break@loop }
                if (hi || lo) { white[y * n + x] = true; c++ } } }
        // Einzelne helle Dächer sind kein fehlendes Bild
        return if (c < n * n / 50) null else white to c.toFloat() / (n * n)
    }
    /** Maske der Löcher, eine Spur größer und mit weichem Rand. */
    private fun mask(white: BooleanArray, color: Int): Bitmap { val n = CELLS
        return Bitmap.createBitmap(IntArray(n * n) { i -> val x = i % n; val y = i / n
            if ((-2..2).any { j -> (-2..2).any { k -> val u = x + k; val v = y + j; u in 0 until n && v in 0 until n && white[v * n + u] } }) color else color and 0xFFFFFF }, n, n, Bitmap.Config.ARGB_8888) }

    /** Anteil der Fläche ohne Bild; solche Stellen bekommen mit weichem Rand den Landschaftston. */
    internal fun cover(b: Bitmap): Float {
        val (white, part) = holes(b, false) ?: return 0f; val m = mask(white, LAND)
        Canvas(b).drawBitmap(m, null, Rect(0, 0, b.width, b.height), Paint(Paint.FILTER_BITMAP_FLAG)); m.recycle()
        return part
    }
    /** Legt [under] unter die Löcher von [top]; [top] ist danach verbraucht. */
    private fun fill(top: Bitmap, white: BooleanArray, under: Bitmap): Bitmap {
        val m = mask(white, -1); top.setHasAlpha(true); val all = Rect(0, 0, top.width, top.height)
        Canvas(top).drawBitmap(m, null, all, Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) }); m.recycle()
        val out = if (under.isMutable) under else under.copy(Bitmap.Config.ARGB_8888, true).also { under.recycle() }
        Canvas(out).drawBitmap(top, null, all, null); top.recycle(); return out
    }

    /** Antwort eines Dienstes: Bild, eine Absage (Fehlertext statt Bild) oder gar nichts. */
    internal sealed interface Got { class Image(val bmp: Bitmap) : Got; data object Refused : Got; data object Down : Got }

    /** Was sich über einen Dienst herausgestellt hat; gilt für einen Flug. */
    private class Health { @Volatile var from = 0; @Volatile var good = 0; private var fine = 99; private val miss = IntArray(32); private var bad = 0;
        /** Stufe [z] zeigt etwas. */ @Synchronized fun shows(z: Int) { fine = minOf(fine, z) }
        /** Stufe [z] blieb leer: Erst beim zweiten Mal gilt sie als nicht vorhanden, und nie, wenn schon eine so grobe etwas gezeigt hat. */
        @Synchronized fun lacks(z: Int) { if (z < fine && ++miss[z] >= 2) from = maxOf(from, z + 1) } private var until = 0L
        @Synchronized fun up() { bad = 0 }
        @Synchronized fun fail(now: Long) { if (++bad >= 8) { until = now + 45_000; bad = 0 } }
        @Synchronized fun out(now: Long) = now < until }

    /**
     * Setzt eine Kachel zusammen: zuerst das Land mit dem größten Anteil, dessen Lücken füllen die Nachbarländer und zuletzt das Satellitenbild.
     * Grobe Übersichten kommen nur von den Ländern der Strecke ([home]), damit nicht halb Deutschland gefragt wird.
     */
    internal class Mixer(private val home: List<AirState>, private val now: () -> Long = System::currentTimeMillis, private val get: (name: String, url: String, net: Boolean) -> Got) {
        /** Beim Zeichnen nur noch, was schon da ist. */ @Volatile var sealed = false
        private val state = AirState.entries.associateWith { Health() }; private val space = Health(); private val seen = java.util.concurrent.ConcurrentHashMap.newKeySet<AirState>(); @Volatile private var sat = false
        val used: List<String> get() = (home.filter { it in seen } + AirState.entries.filter { it in seen && it !in home }).map { it.credit } + if (sat) listOf(SAT) else emptyList()

        /** Antwortet ein Dienst mehrmals nicht, bekommt er eine Pause; schon Geladenes gibt es trotzdem. */
        private fun ask(h: Health, name: String, url: String): Got { val net = !sealed && !h.out(now())
            return get(name, url, net).also { if (net) { if (it is Got.Down) h.fail(now()) else h.up() } } }

        /** Bild vom Dienst des Landes. Zeigt er grobe Stufen nicht, merkt sich die App das und setzt sie aus feineren zusammen, wenn es wenige sind. */
        private fun official(s: AirState, t: MapTiles.Tile, share: Float, deep: Int = 0): Got {
            val h = state.getValue(s)
            if (sealed || t.z >= h.from) {
                var got: Got = Got.Refused; val first = h.good
                for (n in s.services.indices) { val i = (first + n) % s.services.size; got = ask(h, "${s.name}${i}_${t.z}_${t.x}_${t.y}.jpg", s.url(t, i)); if (got is Got.Image) { h.good = i; break } }
                val empty = got is Got.Refused || got is Got.Image && share >= 0.3f && (holes(got.bmp, true)?.second ?: 0f) > 0.98f
                if (got is Got.Image && !empty) h.shows(t.z)
                if (!(empty || sealed && got is Got.Down) || t.z > 15) return got
                if (!sealed) h.lacks(t.z); (got as? Got.Image)?.bmp?.recycle()
            }
            // Nur eine Stufe tiefer: Sonst wären es für lange Strecken Hunderte Bilder. Gröberes übernimmt das Satellitenbild
            if (t.z !in 14..15 || deep >= 1) return Got.Refused
            val b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(-1); val q = SIZE / 2; var n = 0; var down = false
            for (i in 0..1) for (j in 0..1) when (val g = official(s, MapTiles.Tile(t.z + 1, t.x * 2 + i, t.y * 2 + j), 1f, deep + 1)) {
                is Got.Image -> { c.drawBitmap(g.bmp, null, Rect(i * q, j * q, i * q + q, j * q + q), Paint(Paint.FILTER_BITMAP_FLAG)); g.bmp.recycle(); n++ }
                Got.Down -> down = true; Got.Refused -> {} }
            return if (n > 0) Got.Image(b) else { b.recycle(); if (down) Got.Down else Got.Refused }
        }

        /** Satellitenbild, 10 m je Punkt; feinere Kacheln sind ein vergrößerter Ausschnitt. */
        private fun satellite(t: MapTiles.Tile): Bitmap? {
            val up = (t.z - SATZ).coerceAtLeast(0); val p = MapTiles.Tile(t.z - up, t.x shr up, t.y shr up); val b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888); val c = Canvas(b); val q = SIZE / 2
            for (i in 0..1) for (j in 0..1) { val x = p.x * 2 + i; val y = p.y * 2 + j; val g = ask(space, "S_${p.z + 1}_${x}_$y.jpg", satUrl(p.z + 1, x, y)) as? Got.Image ?: run { b.recycle(); return null }
                c.drawBitmap(g.bmp, null, Rect(i * q, j * q, i * q + q, j * q + q), BRIGHT); g.bmp.recycle() }
            sat = true; if (up == 0) return b
            val n = 1 shl up; val s = SIZE.toFloat() / n; val x = (t.x and (n - 1)) * s; val y = (t.y and (n - 1)) * s; val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            Canvas(out).apply { scale(n.toFloat(), n.toFloat()); translate(-x, -y); drawBitmap(b, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG)) }; b.recycle(); return out
        }

        fun photo(t: MapTiles.Tile): Photo? {
            var top: Bitmap? = null; var gap = 1f; var down = false; var white: BooleanArray? = null
            val shares = AirState.shares(t); val inland = shares.sumOf { it.second.toDouble() } >= 0.999
            for ((s, share) in shares) { if (t.z <= 11 && s !in home) continue
                val b = when (val g = official(s, t, share)) { is Got.Image -> g.bmp; Got.Down -> { down = true; continue }; Got.Refused -> continue }
                val own = holes(b, !inland || shares.size > 1); if ((own?.second ?: 0f) > 0.98f) { b.recycle(); continue }
                seen += s; val w = white; val old = top; top = if (old == null || w == null) b else fill(old, w, b)
                val rest = holes(top, !inland || shares.size > 1); white = rest?.first; gap = rest?.second ?: 0f; if (rest == null) break }
            if (gap > 0f) satellite(t)?.let { b -> val old = top; val w = white; top = if (old == null || w == null) b else fill(old, w, b); if (t.z <= SATZ + 1) gap = 0f; white = null }
            val out = top ?: return null
            val w = white; return Photo(if (w == null) out else fill(out, w, Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).apply { eraseColor(LAND) }), gap, down)
        }
    }
    private const val SAT = "Sentinel-2 cloudless – s2maps.eu by EOX IT Services GmbH (Contains modified Copernicus Sentinel data 2016 & 2017), CC BY 4.0"
    /** Feinste Stufe, in der das Satellitenbild noch scharf ist; eine darüber geht es noch durch. */
    private const val SATZ = 13
    /** Das Satellitenbild ist nur halb so hell wie die Luftbilder und grünlich; das gleicht es an, damit der Übergang nicht auffällt. */
    private val BRIGHT get() = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(2f, 0f, 0f, 0f, 30f, 0f, 1.8f, 0f, 0f, 16f, 0f, 0f, 1.8f, 0f, 20f, 0f, 0f, 0f, 1f, 0f)) }
    internal fun satUrl(z: Int, x: Int, y: Int) = "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/g/$z/$y/$x.jpg"

    /** Lädt aus dem Netz und behält die Dateien auf dem Handy, höchstens [KEEP] Bytes. */
    private class Online(val dir: File, val agent: String, route: List<RouteShape.Point>) : Source {
        private val mixer = Mixer(AirState.along(route)) { name, url, net -> file(name, url, net) { f -> BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inMutable = true })?.takeIf { it.width == it.height && it.width >= 256 } } }
        override val used get() = mixer.used
        override fun seal() { mixer.sealed = true }
        private fun file(name: String, url: String, net: Boolean, read: (File) -> Bitmap?): Got {
            val f = File(dir, name); if (f.length() > 0) { read(f)?.let { f.setLastModified(System.currentTimeMillis()); return Got.Image(it) }; f.delete() }
            if (!net) return Got.Down
            var wait = 400L; var got: Got = Got.Down
            for (n in 0..2) { if (Thread.currentThread().isInterrupted) return Got.Down
                try {
                    HTTP.newCall(Request.Builder().url(url).header("User-Agent", agent).build()).execute().use { r ->
                        val body = r.body; val image = body != null && body.contentType()?.type == "image"
                        if (r.isSuccessful && image) { val part = File(dir, "$name.${Thread.currentThread().id}"); part.outputStream().use { o -> body!!.byteStream().copyTo(o) }
                            if (part.renameTo(f)) read(f)?.let { return Got.Image(it) }; part.delete(); f.delete(); got = Got.Refused }
                        // Zu viele Anfragen: kurz Luft lassen; Absagen brauchen keinen zweiten Versuch
                        else if (r.code == 429 || r.code == 503) wait = 1500L
                        else if (r.isSuccessful || r.code == 400 || r.code == 404) return Got.Refused }
                } catch (_: java.io.IOException) { if (n == 1) return Got.Down }
                if (n < 2) try { Thread.sleep(wait) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); return Got.Down } }
            return got
        }
        override fun photo(t: MapTiles.Tile) = mixer.photo(t)
        override fun height(t: MapTiles.Tile): FloatArray? = (file("h_${t.z}_${t.x}_${t.y}.png", heightUrl(t), true) { f ->
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false })?.takeIf { it.width == Heights.SIZE && it.height == Heights.SIZE } } as? Got.Image)?.let { heights(it.bmp) }
    }
    private val HTTP by lazy { OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS).build() }
    private const val KEEP = 150L * 1024 * 1024
    internal var test: Source? = null

    /** Für jeden Flug eine eigene Quelle: Sie weiß, durch welche Länder [route] führt und welche Bilder verwendet wurden. */
    fun source(ctx: Context, route: List<RouteShape.Point>): Source = test ?: run {
        val app = ctx.applicationContext; val dir = File(app.cacheDir, "luftbild").apply { mkdirs() }
        // Älteste Dateien zuerst weg
        var sum = 0L; dir.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { sum += it.length(); if (sum > KEEP) it.delete() }
        val v = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
        Online(dir, MapTiles.userAgent(v), route) }

    /** Erledigt [work] für alle Teile auf mehreren Leitungen; [step] bekommt die Zahl der fertigen und bricht mit false ab. */
    fun <A, B> all(parts: List<A>, step: (Int) -> Boolean, work: (A) -> B): List<B> {
        val pool = Executors.newFixedThreadPool(6)
        try {
            val f = parts.map { p -> pool.submit(Callable { work(p) }) }
            while (true) { val n = f.count { it.isDone }; if (!step(n)) throw VideoMaker.Stopped(); if (n == f.size) break; Thread.sleep(60) }
            return f.map { it.get() }
        } finally { pool.shutdownNow() }
    }

    // ---------- Schalter ----------

    fun enabled(p: android.content.SharedPreferences) = p.getBoolean(ALLOW, false)
    fun setEnabled(p: android.content.SharedPreferences, on: Boolean) { p.edit().putBoolean(ALLOW, on).apply() }
    // Neuer Name seit 3.52.0: Mit den anderen Ländern kamen neue Server dazu, deshalb fragt die App noch einmal
    private const val ALLOW = "share_air_de"
}
