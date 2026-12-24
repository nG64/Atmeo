package health.athletedata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

/**
 * Kartenhintergrund für die Strecke auf der Teilen-Karte: Kacheln von OpenStreetMap, nur wenn der Schalter an ist.
 * Regeln der Kachel-Server: eigener User-Agent, Kacheln zwischenspeichern, nur laden, was gerade gezeigt wird,
 * und den Hinweis auf OpenStreetMap sichtbar ins Bild schreiben ([credit]).
 */
object MapTiles {
    data class Tile(val z: Int, val x: Int, val y: Int)
    fun interface Source { /** Fehlende Kacheln stehen nicht im Ergebnis. */ fun load(tiles: List<Tile>): Map<Tile, Bitmap> }

    val credit get() = t("© OpenStreetMap-Mitwirkende", "© OpenStreetMap contributors")
    /** Der letzte Versuch, die Karte zu laden, ist gescheitert (Hinweis im Teilen-Studio). */
    val failed = MutableStateFlow(false)

    private const val SIZE = 256
    private const val MAX_ZOOM = 17.0
    private const val MAX_TILES = 48

    // ---------- Ausschnitt ----------

    private fun worldX(lng: Double) = (lng + 180) / 360
    private fun worldY(lat: Double): Double {
        val r = lat.coerceIn(-85.05, 85.05) * PI / 180
        return (1 - ln(tan(r) + 1 / kotlin.math.cos(r)) / PI) / 2
    }

    /** Kartenausschnitt für eine Fläche w × h: [scale] = Bildpunkte je Weltpixel der Stufe [z]. */
    class View internal constructor(val z: Int, private val left: Double, private val top: Double, val scale: Double, private val w: Float, private val h: Float) {
        private val world = SIZE * 2.0.pow(z)
        fun at(p: RouteShape.Point): Pair<Float, Float> = ((worldX(p.lng) * world - left) * scale).toFloat() to ((worldY(p.lat) * world - top) * scale).toFloat()
        /** Gleicher Ausschnitt, oben um [up] Bildpunkte größer und insgesamt [height] hoch. */
        fun taller(up: Float, height: Float) = View(z, left, top - up / scale, scale, w, height)
        /** Linke obere Ecke der Kachelspalte bzw. -zeile auf der Fläche. */
        fun edgeX(x: Int) = ((x * SIZE - left) * scale).toFloat()
        fun edgeY(y: Int) = ((y * SIZE - top) * scale).toFloat()
        val tiles: List<Tile> get() {
            val n = 1 shl z
            val xs = floor(left / SIZE).toInt()..floor((left + w / scale - 1e-6) / SIZE).toInt()
            val ys = floor(top / SIZE).toInt().coerceAtLeast(0)..floor((top + h / scale - 1e-6) / SIZE).toInt().coerceAtMost(n - 1)
            return ys.flatMap { y -> xs.map { x -> Tile(z, x, y) } }
        }
    }

    /** Ausschnitt, in dem die Strecke mit Rand [pad] ganz zu sehen ist; null bei zu wenig Punkten. */
    fun view(points: List<RouteShape.Point>, w: Float, h: Float, pad: Float): View? {
        if (points.size < 2) return null
        val xs = points.map { worldX(it.lng) }; val ys = points.map { worldY(it.lat) }
        val spanX = (xs.max() - xs.min()).coerceAtLeast(1e-9); val spanY = (ys.max() - ys.min()).coerceAtLeast(1e-9)
        val fit = min((w - 2 * pad) / spanX, (h - 2 * pad) / spanY)          // Bildpunkte für die ganze Welt
        val zoom = min(ln(fit / SIZE) / ln(2.0), MAX_ZOOM).coerceAtLeast(1.0)
        val z = floor(zoom + 0.2).toInt()                                    // Kacheln höchstens 1,7-fach vergrößern
        val world = SIZE * 2.0.pow(z); val scale = 2.0.pow(zoom - z)
        val cx = (xs.min() + xs.max()) / 2 * world; val cy = (ys.min() + ys.max()) / 2 * world
        return View(z, cx - w / scale / 2, cy - h / scale / 2, scale, w, h)
    }

    // ---------- Laden ----------

    /** Adresse der Kachel-Server; nur Tests setzen hier etwas anderes. */
    internal var base = "https://tile.openstreetmap.org"
    /** Name der App und Projektseite, damit die Betreiber uns erreichen; nichts über die Person oder das Gerät. */
    internal fun userAgent(version: String) = "atmeo/$version (Android app; +https://github.com/nG64/Atmeo)"
    internal fun url(t: Tile): String { val n = 1 shl t.z; return "$base/${t.z}/${((t.x % n) + n) % n}/${t.y}.png" }

    @Volatile private var client: OkHttpClient? = null
    private val memory = object : LinkedHashMap<Tile, Bitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Tile, Bitmap>) = size > 60
    }

    private fun client(ctx: Context) = client ?: synchronized(this) {
        client ?: OkHttpClient.Builder()
            // Speichert so lange, wie der Server es vorgibt, und fragt danach nur nach Änderungen
            .cache(Cache(File(ctx.cacheDir, "osm"), 20L * 1024 * 1024))
            .connectTimeout(6, TimeUnit.SECONDS).callTimeout(10, TimeUnit.SECONDS).build().also { client = it }
    }

    /** Lädt über das Netz (nicht im Hauptthread aufrufen); gleiche Kacheln für mehrere Vorschauen nur einmal. */
    fun online(ctx: Context): Source {
        val app = ctx.applicationContext
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
        return Source { tiles ->
            if (tiles.size > MAX_TILES) return@Source emptyMap()
            synchronized(memory) {
                repeat(2) { fetch(client(app), userAgent(version), tiles.filter { it !in memory.keys }) }
                val got = tiles.mapNotNull { t -> memory[t]?.let { t to it } }.toMap()
                failed.value = got.size < tiles.size
                got
            }
        }
    }

    private fun fetch(http: OkHttpClient, agent: String, tiles: List<Tile>) {
        if (tiles.isEmpty()) return
        val done = java.util.concurrent.ConcurrentHashMap<Tile, Bitmap>()
        val latch = CountDownLatch(tiles.size)
        val calls = tiles.map { tile ->
            http.newCall(Request.Builder().url(url(tile)).header("User-Agent", agent).build()).also { c ->
                c.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) = latch.countDown()
                    override fun onResponse(call: Call, response: Response) {
                        try {
                            response.use { r ->
                                val b = if (r.isSuccessful) r.body?.bytes() else null
                                if (b != null) BitmapFactory.decodeByteArray(b, 0, b.size)?.let { done[tile] = it }
                            }
                        } catch (_: Exception) {
                        } finally { latch.countDown() }
                    }
                })
            }
        }
        if (!latch.await(12, TimeUnit.SECONDS)) calls.forEach { it.cancel() }
        memory.putAll(done)
    }

    // ---------- Schalter ----------

    /** Hat jemand den Schalter schon einmal bedient oder die Frage beantwortet? */
    fun decided(p: android.content.SharedPreferences) = p.contains("share_map")
    fun enabled(p: android.content.SharedPreferences) = p.getBoolean("share_map", false)
    fun setEnabled(p: android.content.SharedPreferences, on: Boolean) { p.edit().putBoolean("share_map", on).apply() }
}
