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
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Luftbilder und Höhen für den Überflug. Geladen wird nur, wenn der Schalter an ist, und nur, was im Bild vorkommt.
 * Luftbilder: Geobasis NRW (Digitale Orthophotos, Datenlizenz Deutschland Zero 2.0). Höhen: Terrain Tiles auf AWS.
 */
object FlightTiles {
    /** Hier gibt es keine Luftbilder oder der Dienst antwortet nicht. [away] = Gegend ohne Bilder. */
    class Unavailable(val away: Boolean) : Exception(if (away) "no aerial images here" else "aerial service not reachable")

    /** Woher Bilder und Höhen kommen; Tests setzen hier etwas anderes ein. */
    interface Source { fun photo(t: MapTiles.Tile): Bitmap?; fun height(t: MapTiles.Tile): FloatArray? }

    const val SIZE = 512
    val credit get() = t("Luftbild: Geobasis NRW · Höhen: Terrain Tiles (Copernicus, SRTM)", "Aerial images: Geobasis NRW · Elevation: Terrain Tiles (Copernicus, SRTM)")
    /** Der letzte Versuch für die Vorschau ist gescheitert (Hinweis im Teilen-Studio). */
    val failed = MutableStateFlow(false)

    // ---------- Wo gibt es Bilder? ----------

    /** Grober Umriss von Nordrhein-Westfalen (Länge, Breite). */
    private val NRW = doubleArrayOf(5.95, 51.84, 6.17, 51.91, 6.40, 51.83, 6.73, 51.90, 6.83, 51.99, 6.70, 52.08, 7.07, 52.24, 7.32, 52.28, 7.56, 52.39, 7.75, 52.40, 7.95, 52.29, 8.02, 52.20, 8.30, 52.12,
        8.47, 52.19, 8.30, 52.46, 8.65, 52.53, 9.00, 52.50, 9.13, 52.41, 9.05, 52.25, 9.02, 52.18, 9.28, 51.98, 9.46, 51.87, 9.44, 51.65, 9.21, 51.45, 8.95, 51.38, 8.72, 51.27, 8.76, 51.18, 8.55, 51.10, 8.50, 50.97, 8.30, 50.86,
        8.13, 50.69, 7.85, 50.80, 7.75, 50.94, 7.44, 50.80, 7.30, 50.72, 7.23, 50.62, 6.90, 50.54, 6.80, 50.36, 6.42, 50.32, 6.20, 50.51, 6.25, 50.63, 6.02, 50.75, 6.08, 50.92, 5.87, 51.03, 6.17, 51.16, 6.07, 51.24, 6.22, 51.36, 6.21, 51.50, 6.09, 51.65, 5.95, 51.75)

    internal fun inside(p: RouteShape.Point): Boolean {
        var hit = false; var j = NRW.size - 2
        for (i in NRW.indices step 2) { val x1 = NRW[i]; val y1 = NRW[i + 1]; val x2 = NRW[j]; val y2 = NRW[j + 1]
            if ((y1 > p.lat) != (y2 > p.lat) && p.lng < (x2 - x1) * (p.lat - y1) / (y2 - y1) + x1) hit = !hit; j = i }
        return hit
    }
    /** Liegt die Strecke (fast) ganz im Gebiet mit Luftbildern und ist sie lang genug für einen Flug? */
    fun covers(route: List<RouteShape.Point>?): Boolean {
        if (route == null || route.size < 10) return false
        var m = 0.0; for (i in 1 until route.size) m += RouteShape.meters(route[i - 1], route[i])
        return m >= 800 && route.count(::inside) >= route.size * 0.85
    }

    // ---------- Laden ----------

    internal fun photoUrl(t: MapTiles.Tile): String { val b = Merc.box(t)
        return "https://www.wms.nrw.de/geobasis/wms_nw_dop?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=nw_dop_rgb&STYLES=&CRS=EPSG:3857&WIDTH=$SIZE&HEIGHT=$SIZE&FORMAT=image/jpeg&BBOX=" +
            b.joinToString(",") { "%.3f".format(Locale.ROOT, it) } }
    internal fun heightUrl(t: MapTiles.Tile) = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/${t.z}/${t.x}/${t.y}.png"

    /** Höhen stecken in den Farben: Rot · 256 + Grün + Blau / 256 − 32768 Meter. */
    internal fun heights(b: Bitmap): FloatArray { val p = IntArray(Heights.SIZE * Heights.SIZE); b.getPixels(p, 0, Heights.SIZE, 0, 0, Heights.SIZE, Heights.SIZE)
        return FloatArray(p.size) { val c = p[it]; ((c shr 16 and 255) * 256 + (c shr 8 and 255) + (c and 255) / 256f - 32768f).coerceIn(-500f, 9000f) } }

    /** Ton für Flächen, für die es keine Bilder gibt (hinter der Landesgrenze). */
    internal const val LAND = 0xFF5F6550.toInt()

    /** Anteil der Fläche ohne Bild; der Dienst liefert dort reines Weiß. Solche Stellen bekommen mit weichem Rand den Landschaftston. */
    internal fun cover(b: Bitmap): Float {
        val n = 64; val w = b.width; val cell = w / n; val row = IntArray(w * cell); val white = BooleanArray(n * n); var c = 0
        for (y in 0 until n) { b.getPixels(row, 0, w, 0, y * cell, w, cell)
            for (x in 0 until n) { var all = true
                loop@ for (j in 0 until cell) for (i in 0 until cell) { val p = row[j * w + x * cell + i]; if ((p shr 16 and 255) < 250 || (p shr 8 and 255) < 250 || (p and 255) < 250) { all = false; break@loop } }
                if (all) { white[y * n + x] = true; c++ } } }
        // Einzelne helle Dächer sind kein fehlendes Bild
        if (c < n * n / 50) return 0f
        val mask = IntArray(n * n) { i -> val x = i % n; val y = i / n
            if ((-2..2).any { j -> (-2..2).any { k -> val u = x + k; val v = y + j; u in 0 until n && v in 0 until n && white[v * n + u] } }) LAND else LAND and 0xFFFFFF }
        val m = Bitmap.createBitmap(mask, n, n, Bitmap.Config.ARGB_8888)
        Canvas(b).drawBitmap(m, null, Rect(0, 0, w, b.height), Paint(Paint.FILTER_BITMAP_FLAG)); m.recycle()
        return c.toFloat() / (n * n)
    }

    /** Lädt aus dem Netz und behält die Dateien auf dem Handy, höchstens [KEEP] Bytes. */
    private class Online(val dir: File, val agent: String) : Source {
        private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS).build()
        private fun file(name: String, url: String): File? {
            val f = File(dir, name); if (f.length() > 0) { f.setLastModified(System.currentTimeMillis()); return f }
            repeat(2) { n -> if (Thread.currentThread().isInterrupted) return null
                try {
                    http.newCall(Request.Builder().url(url).header("User-Agent", agent).build()).execute().use { r ->
                        val body = r.body; if (r.isSuccessful && body != null && body.contentType()?.type == "image") {
                            val part = File(dir, "$name.${Thread.currentThread().id}"); part.outputStream().use { o -> body.byteStream().copyTo(o) }
                            if (part.renameTo(f)) return f; part.delete() } }
                } catch (_: java.io.IOException) { }
                if (n == 0) try { Thread.sleep(400) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); return null } }
            return null
        }
        override fun photo(t: MapTiles.Tile): Bitmap? {
            file("p_${t.z}_${t.x}_${t.y}.jpg", photoUrl(t))?.let { f -> decode(f)?.let { return it }; f.delete() }
            // Sehr grobe Übersichten setzt sich die App notfalls aus der nächsten Stufe zusammen
            if (t.z >= 11) return null
            val b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(-1); val h = SIZE / 2; var n = 0
            for (i in 0..1) for (j in 0..1) photo(MapTiles.Tile(t.z + 1, t.x * 2 + i, t.y * 2 + j))?.let { c.drawBitmap(it, null, Rect(i * h, j * h, i * h + h, j * h + h), Paint(Paint.FILTER_BITMAP_FLAG)); it.recycle(); n++ }
            return if (n == 0) null else b
        }
        private fun decode(f: File) = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inMutable = true })?.takeIf { it.width == SIZE && it.height == SIZE }
        override fun height(t: MapTiles.Tile): FloatArray? = file("h_${t.z}_${t.x}_${t.y}.png", heightUrl(t))?.let { f ->
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false })?.takeIf { it.width == Heights.SIZE && it.height == Heights.SIZE }?.let(::heights) ?: run { f.delete(); null } }
    }
    private const val KEEP = 150L * 1024 * 1024
    @Volatile private var online: Source? = null
    internal var test: Source? = null

    fun source(ctx: Context): Source = test ?: online ?: synchronized(this) { online ?: run {
        val app = ctx.applicationContext; val dir = File(app.cacheDir, "luftbild").apply { mkdirs() }
        // Älteste Dateien zuerst weg
        var sum = 0L; dir.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { sum += it.length(); if (sum > KEEP) it.delete() }
        val v = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
        Online(dir, MapTiles.userAgent(v)).also { online = it } } }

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

    fun enabled(p: android.content.SharedPreferences) = p.getBoolean("share_air", false)
    fun setEnabled(p: android.content.SharedPreferences, on: Boolean) { p.edit().putBoolean("share_air", on).apply() }
}
