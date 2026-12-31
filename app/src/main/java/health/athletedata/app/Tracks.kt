package health.athletedata.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

/**
 * Aufzeichnungen aus dem Garmin-Export. athletedata speichert Strecken erst ab der Verbindung; für ältere Einheiten springt die
 * eigene Kopie ein. Alles bleibt im privaten Speicher der App. Der Dateiname trägt alles zum Zuordnen, ein Verzeichnis braucht es nicht.
 */
object Tracks {
    /** Eine gespeicherte Aufzeichnung mit GPS. */
    class Entry(val start: Long, val seconds: Int, val meters: Int, val sport: String, val file: File)
    /** Was die Antworten von athletedata über eine Einheit verraten. */
    private class Known(val start: Long, val meters: Double)
    data class Result(/** Einheiten mit Strecke in der Datei. */ val found: Int, /** Davon neu. */ val added: Int, /** Gelesene FIT-Dateien. */ val files: Int, val broken: Boolean = false)

    private val state = MutableStateFlow<List<Entry>>(emptyList())
    /** Nach Startzeit sortiert. */
    val entries: StateFlow<List<Entry>> = state
    private val known = ConcurrentHashMap<String, Known>()
    private var dir: File? = null

    fun load(ctx: Context) = load(File(ctx.filesDir, "tracks"))
    @Synchronized internal fun load(d: File) { dir = d; known.clear(); state.value = d.listFiles().orEmpty().mapNotNull(::entry).sortedBy { it.start } }
    private fun entry(f: File): Entry? { val p = f.name.removeSuffix(".trk").split("_"); if (!f.name.endsWith(".trk") || p.size != 4) return null
        return Entry(p[0].toLongOrNull() ?: return null, p[1].toIntOrNull() ?: return null, p[2].toIntOrNull() ?: return null, p[3], f) }
    @Synchronized fun clear() { dir?.listFiles()?.forEach { it.delete() }; state.value = emptyList() }

    /** Merkt sich Startzeit und Länge der Einheiten aus garmin_get_activities und get_activity_detail. */
    fun note(o: JSONObject?) {
        o ?: return
        fun add(id: String?, start: Double, m: Double) { if (!id.isNullOrBlank() && start > 0) known[id] = Known(start.toLong(), if (m.isNaN()) 0.0 else m) }
        o.optJSONObject("activity")?.let { add(it.optString("sourceActivityId"), it.optDouble("startTimeSec"), it.optDouble("distanceMeters")) }
        o.optJSONArray("activities").objects().forEach { add(GarminRow.id(it), it.optDouble("startTimeInSeconds"), it.optDouble("distanceInMeters"))
            // Zeilen aus terra_get_activities
            if (it.has("sourceActivityId")) add(it.optString("sourceActivityId"), it.optDouble("startTimeSec"), it.optDouble("distanceMeters")) }
    }

    fun of(id: String?, list: List<Entry> = state.value): Entry? = id?.let { known[it] }?.let { find(it.start, it.meters, list) }

    /** Dieselbe Einheit hat denselben Start. Andere Apps runden ihn anders; dann muss dafür die Länge genau passen. */
    internal fun find(start: Long, meters: Double, list: List<Entry> = state.value): Entry? {
        fun off(e: Entry) = if (meters < 100 || e.meters < 100) 0.0 else abs(e.meters - meters) / meters
        return list.filter { e -> val d = abs(e.start - start); d <= 60 && off(e) < 0.25 || d <= 300 && meters >= 1000 && off(e) < 0.03 }.minByOrNull { abs(it.start - start) + off(it) * 1000 }
    }

    // ---------- Antwort wie vom Server ----------

    private val LACKS = setOf("no_stream", "no_data")
    /** Die Antwort [res] auf get_activity_stream, oder die eigene Aufzeichnung, wenn athletedata keine hat. */
    fun fill(args: JSONObject, res: JSONObject): JSONObject = if (res.optString("status") in LACKS) answer(args) ?: res else res

    /** Eigene Aufzeichnung im Format von get_activity_stream; null = keine da. */
    fun answer(args: JSONObject): JSONObject? {
        val e = of(args.optString("source_activity_id")) ?: return null; val d = open(e) ?: return null
        val want = args.optString("channels").split(",").map { it.trim() }.toSet(); val step = args.optInt("sample_seconds", 5).coerceAtLeast(1); val out = JSONArray()
        var i = 0
        while (i < d.n) {
            val k = d.t[i] / step; var j = i; while (j < d.n && d.t[j] / step == k) j++
            fun mean(c: Array<Float?>): Float? { var s = 0.0; var m = 0; for (q in i until j) c[q]?.let { s += it; m++ }; return if (m > 0) (s / m).toFloat() else null }
            fun <T> last(c: Array<T?>): T? { for (q in j - 1 downTo i) c[q]?.let { return it }; return null }
            out.put(buildString {
                append("t=").append(d.t[i])
                fun add(ch: String, v: Number?, f: String) { if (ch in want && v != null) append(' ').append(String.format(Locale.ROOT, f, v)) }
                add("watts", mean(d.watts), "%.0fW"); add("hr", mean(d.hr), "hr%.0f"); add("cadence", mean(d.cad), "cad%.0f"); add("velocity", mean(d.kmh), "%.1fkm/h"); add("distance", last(d.km), "%.3fkm"); add("altitude", last(d.alt), "alt%.1fm")
                if ("lat" in want) last(d.pos)?.let { append(String.format(Locale.ROOT, " pos%.5f,%.5f", it.lat, it.lng)) }
            }); i = j
        }
        return JSONObject().put("status", "ok").put("stream", JSONObject().put("recorded_by", "garmin_export").put("samples", out))
    }

    // ---------- Ablage ----------

    private const val VERSION = 1
    /** So viele Messpunkte bleiben je Einheit. */
    private const val KEEP = 1500

    internal class Data(val n: Int) { val t = IntArray(n); val pos = arrayOfNulls<RouteShape.Point>(n); val watts = arrayOfNulls<Float>(n); val hr = arrayOfNulls<Float>(n); val cad = arrayOfNulls<Float>(n); val kmh = arrayOfNulls<Float>(n); val km = arrayOfNulls<Float>(n); val alt = arrayOfNulls<Float>(n) }

    /** Fasst die Messpunkte auf höchstens [KEEP] Stücke zusammen. null = zu wenig GPS für eine Strecke. */
    internal fun pack(a: Fit.Activity): Data? {
        val r = a.rows; if ((0 until r.size).count { !r.lat[it].isNaN() } < 20) return null
        val t0 = r.t[0]; val step = maxOf(1L, (r.t[r.size - 1] - t0) / KEEP + 1); val cuts = ArrayList<Int>()
        for (i in 0 until r.size) if (i == 0 || (r.t[i] - t0) / step > (r.t[cuts.last()] - t0) / step) cuts += i
        val d = Data(cuts.size)
        cuts.forEachIndexed { k, from -> val to = cuts.getOrElse(k + 1) { r.size }
            fun mean(c: DoubleArray): Float? { var s = 0.0; var m = 0; for (q in from until to) if (!c[q].isNaN()) { s += c[q]; m++ }; return if (m > 0) (s / m).toFloat() else null }
            fun first(c: DoubleArray): Int = (from until to).firstOrNull { !c[it].isNaN() } ?: -1
            d.t[k] = (r.t[from] - t0).toInt(); first(r.lat).let { if (it >= 0) d.pos[k] = RouteShape.Point(r.lat[it], r.lng[it]) }
            d.watts[k] = mean(r.watts); d.hr[k] = mean(r.hr); d.cad[k] = mean(r.cad); d.kmh[k] = mean(r.kmh); first(r.km).let { if (it >= 0) d.km[k] = r.km[it].toFloat() }; first(r.alt).let { if (it >= 0) d.alt[k] = r.alt[it].toFloat() } }
        // Ohne eigene Streckenmessung zählt die Strecke aus den Punkten
        if (d.km.all { it == null }) { val at = (0 until d.n).filter { d.pos[it] != null }; val way = RouteShape.way(at.map { d.pos[it]!! }); at.forEachIndexed { q, k -> d.km[k] = (way[q] / 1000).toFloat() } }
        return d
    }

    private fun name(a: Fit.Activity) = "${a.start}_${a.seconds.coerceAtLeast(0)}_${a.meters.toInt().coerceAtLeast(0)}_${a.sport}.trk"

    /** true = neu gespeichert, false = war schon da, null = keine Strecke. */
    private fun save(to: File, a: Fit.Activity): Boolean? {
        val f = File(to, name(a)); if (f.exists()) return false
        val d = pack(a) ?: return null; val tmp = File(to, f.name + ".tmp")
        try {
            DataOutputStream(GZIPOutputStream(tmp.outputStream()).buffered()).use { o -> o.writeByte(VERSION); o.writeInt(d.n)
                for (t in d.t) o.writeInt(t)
                for (p in d.pos) o.writeInt(if (p == null) Int.MIN_VALUE else Math.round(p.lat * 1e6).toInt()); for (p in d.pos) o.writeInt(if (p == null) Int.MIN_VALUE else Math.round(p.lng * 1e6).toInt())
                for (c in listOf(d.watts, d.hr, d.cad, d.kmh, d.km, d.alt)) for (v in c) o.writeFloat(v ?: Float.NaN) }
            if (!tmp.renameTo(f)) throw java.io.IOException("rename")
        } finally { tmp.delete() }
        return true
    }

    internal fun open(e: Entry): Data? = runCatching {
        DataInputStream(GZIPInputStream(e.file.inputStream()).buffered()).use { s -> if (s.readByte().toInt() != VERSION) return null; val n = s.readInt(); if (n !in 1..100_000) return null; val d = Data(n)
            for (i in 0 until n) d.t[i] = s.readInt()
            val lat = IntArray(n) { s.readInt() }; for (i in 0 until n) { val x = s.readInt(); if (lat[i] != Int.MIN_VALUE && x != Int.MIN_VALUE) d.pos[i] = RouteShape.Point(lat[i] / 1e6, x / 1e6) }
            for (c in listOf(d.watts, d.hr, d.cad, d.kmh, d.km, d.alt)) for (i in 0 until n) c[i] = s.readFloat().takeIf { !it.isNaN() }
            d }
    }.getOrNull()

    // ---------- Einlesen ----------

    /** Eine einzelne FIT-Datei ist selten über 10 MB groß. */
    private const val MAX_FIT = 80 * 1024 * 1024

    private class Counting(s: InputStream, val on: (Long) -> Unit) : FilterInputStream(s) {
        override fun read(): Int = super.read().also { if (it >= 0) on(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) on(it.toLong()) }
        override fun skip(n: Long): Long = super.skip(n).also { on(it) }
    }
    /** Lässt das umgebende Archiv offen, wenn das innere fertig ist. */
    private class Open(s: InputStream) : FilterInputStream(s) { override fun close() {} }

    /** Dasselbe Archiv über sein Inhaltsverzeichnis, ohne es zu kopieren. */
    fun zip(fd: android.os.ParcelFileDescriptor): java.util.zip.ZipFile = try { object : java.util.zip.ZipFile(File("/proc/self/fd/${fd.fd}")) { override fun close() { super.close(); fd.close() } } } catch (e: java.io.IOException) { fd.close(); throw e }

    /**
     * Liest [input]: den Garmin-Export (ZIP mit weiteren ZIPs), ein einzelnes Teilarchiv oder eine FIT-Datei. Alles wird im Durchlauf gelesen,
     * nichts entpackt abgelegt. [read] meldet gelesene Bytes, [found] die Zahl der Strecken; [active] = false bricht ab. Bereits Gelesenes bleibt.
     */
    fun import(input: InputStream, read: (Long) -> Unit = {}, found: (Int) -> Unit = {}, active: () -> Boolean = { true }, /** Zweiter Weg, falls sich das Archiv nicht der Reihe nach lesen lässt. */ whole: () -> java.util.zip.ZipFile? = { null }): Result {
        val to = checkNotNull(dir).apply { mkdirs() }; var files = 0; val hits = HashSet<String>(); var added = 0; var broken = false
        fun fit(b: ByteArray) { files++; Fit.read(b).forEach { a -> save(to, a)?.let { hits += name(a); if (it) added++; found(hits.size) } } }
        fun bytes(s: InputStream): ByteArray? { val o = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); while (true) { val n = s.read(buf); if (n < 0) return o.toByteArray(); if (o.size() + n > MAX_FIT) return null; o.write(buf, 0, n) } }
        fun walk(s: InputStream, depth: Int) {
            val p = java.io.BufferedInputStream(s, 64 * 1024); p.mark(16); val h = ByteArray(12); var n = 0; while (n < 12) { val k = p.read(h, n, 12 - n); if (k < 0) break; n += k }; p.reset()
            when {
                n >= 4 && h[0] == 'P'.code.toByte() && h[1] == 'K'.code.toByte() -> { if (depth > 2) return; val z = ZipInputStream(p)
                    while (active()) { val e = z.nextEntry ?: break; val name = e.name.lowercase(Locale.ROOT); if (!e.isDirectory && (name.endsWith(".zip") || name.endsWith(".fit") || name.endsWith(".fit.gz")))
                        // Ein beschädigtes Teilarchiv soll die übrigen nicht verhindern
                        try { walk(Open(z), depth + 1) } catch (x: java.io.IOException) { if (depth == 0 && !name.endsWith(".zip")) throw x; broken = true } } }
                n >= 2 && h[0] == 0x1F.toByte() && h[1] == 0x8B.toByte() -> bytes(GZIPInputStream(p))?.let(::fit)
                n >= 12 && String(h, 8, 4, Charsets.US_ASCII) == ".FIT" -> bytes(p)?.let(::fit)
            }
        }
        fun safe(f: () -> Unit) { try { f() } catch (_: java.io.IOException) { broken = true } catch (_: IllegalArgumentException) { broken = true } }
        try {
            safe { walk(Counting(input, read), 0) }
            if (broken && active()) whole()?.use { z -> broken = false; for (e in z.entries()) if (active() && !e.isDirectory) safe { val n = e.name.lowercase(Locale.ROOT); if (n.endsWith(".zip") || n.endsWith(".fit") || n.endsWith(".fit.gz")) z.getInputStream(e).use { walk(it, 1) } } }
        }
        finally { synchronized(this) { state.value = to.listFiles().orEmpty().mapNotNull(::entry).sortedBy { it.start } } }
        return Result(hits.size, added, files, broken)
    }
}
