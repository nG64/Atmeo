package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Strecken aus einer GPX- oder TCX-Datei für Einheiten ohne GPS, etwa von der Rolle: Viele Dienste geben
 * Leistung, Puls und Höhe weiter, aber keine Koordinaten. Die Datei bleibt auf dem Handy.
 */
object OwnRoute {
    /** [ids] = Einheiten auf dieser Strecke mit ihrer Länge in km (0 = unbekannt). Ohne Einheit gibt es keinen Eintrag. */
    class Entry(val name: String, val points: List<RouteShape.Point>, val ids: Map<String, Double>, /** Namen der Einheiten, die schon auf dieser Strecke waren; daran erkennt [Courses] den Kurs wieder. */ val titles: Set<String> = emptySet()) { val km by lazy { length(points) / 1000 } }
    class File(val name: String?, val points: List<RouteShape.Point>, /** Zeit des ersten Punkts in Sekunden, wenn die Datei Zeiten enthält. */ val start: Long? = null)

    private const val KEY = "own_routes"
    const val MAX = 40
    /** Größere Dateien werden nicht zu Ende gelesen. */
    private const val MAX_BYTES = 60L * 1024 * 1024
    private const val MAX_RAW = 400_000
    private const val KEEP = 900
    private val state = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = state

    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)) }
    fun of(id: String?, list: List<Entry> = state.value): Entry? = id?.let { list.firstOrNull { e -> it in e.ids } }
    /** Die Strecke, so weit wie die Einheit [id] ging. */
    fun route(id: String?): List<RouteShape.Point>? = of(id)?.let { e -> fit(e.points, e.ids.getValue(id!!)) }

    /** Ordnet [points] der Einheit zu; dieselbe Strecke wird nur einmal gespeichert. false = kein Platz mehr. */
    @Synchronized fun add(p: SharedPreferences, id: String, km: Double?, name: String, points: List<RouteShape.Point>, /** Name der Einheit. */ title: String? = null): Boolean {
        val rest = without(id); val line = encode(points); val same = rest.indexOfFirst { encode(it.points) == line }
        if (same < 0 && rest.size >= MAX) return false
        val ids = mapOf(id to (km ?: 0.0)); val said = setOfNotNull(title?.trim()?.take(80)?.ifBlank { null })
        save(p, if (same >= 0) rest.toMutableList().also { val e = it.removeAt(same); it.add(0, Entry(e.name, e.points, e.ids + ids, (said + e.titles).take(8).toSet())) } else listOf(Entry(name, decode(line), ids, said)) + rest); return true
    }
    @Synchronized fun remove(p: SharedPreferences, id: String) = save(p, without(id))
    private fun without(id: String) = state.value.mapNotNull { e -> if (id !in e.ids) e else Entry(e.name, e.points, e.ids - id, e.titles).takeIf { it.ids.isNotEmpty() } }
    private fun save(p: SharedPreferences, list: List<Entry>) {
        state.value = list
        p.edit().putString(KEY, JSONArray(list.map { e -> JSONObject().put("name", e.name).put("line", encode(e.points)).put("ids", JSONObject(e.ids)).apply { if (e.titles.isNotEmpty()) put("titles", JSONArray(e.titles)) } }).toString()).apply()
    }
    internal fun parse(s: String?): List<Entry> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i -> val o = a.optJSONObject(i) ?: return@mapNotNull null; val ids = o.optJSONObject("ids") ?: return@mapNotNull null
            Entry(o.optString("name"), decode(o.optString("line")), ids.keys().asSequence().associateWith { k -> ids.optDouble(k, 0.0) }, o.optJSONArray("titles")?.let { l -> (0 until l.length()).map { l.optString(it) } }.orEmpty().toSet()).takeIf { it.points.size >= 2 && it.ids.isNotEmpty() } }
    }.getOrDefault(emptyList())

    fun length(p: List<RouteShape.Point>): Double { var m = 0.0; for (i in 1 until p.size) m += RouteShape.meters(p[i - 1], p[i]); return m }

    /**
     * Passt die Strecke an die gefahrenen [km] an: Eine längere wird dort abgeschnitten, wo die Einheit endete, eine kürzere Runde wiederholt.
     * null = die Strecke ist kürzer als die Einheit und keine Runde.
     */
    fun fit(points: List<RouteShape.Point>, km: Double?): List<RouteShape.Point>? {
        if (points.size < 2) return null
        val want = (km ?: 0.0) * 1000; val all = length(points); if (want <= 0 || all <= 0 || abs(all - want) <= want * 0.03) return points
        if (all > want) return cut(points, want)
        if (all >= want * 0.9) return points
        if (RouteShape.meters(points.first(), points.last()) > maxOf(300.0, all * 0.03).coerceAtMost(1500.0) || want / all > 60) return null
        val out = ArrayList(points); var m = all
        while (m < want) { m += RouteShape.meters(out.last(), points.first()) + all; out.addAll(points) }
        return even(cut(out, want))
    }
    private fun cut(p: List<RouteShape.Point>, want: Double): List<RouteShape.Point> {
        val out = arrayListOf(p.first()); var m = 0.0
        for (i in 1 until p.size) { val d = RouteShape.meters(p[i - 1], p[i])
            if (m + d >= want) { if (d > 0) out += between(p[i - 1], p[i], (want - m) / d); return out }
            m += d; out += p[i] }
        return out
    }
    private fun between(a: RouteShape.Point, b: RouteShape.Point, f: Double) = RouteShape.Point(a.lat + (b.lat - a.lat) * f, a.lng + (b.lng - a.lng) * f)

    /** Höchstens [KEEP] Punkte in gleichen Abständen. */
    internal fun even(p: List<RouteShape.Point>): List<RouteShape.Point> {
        if (p.size <= KEEP) return p
        val step = length(p) / (KEEP - 1); if (step <= 0) return p.take(1)
        val out = arrayListOf(p.first()); var next = step; var m = 0.0
        for (i in 1 until p.size) { val d = RouteShape.meters(p[i - 1], p[i]); while (d > 0 && m + d >= next && out.size < KEEP - 1) { out += between(p[i - 1], p[i], (next - m) / d); next += step }; m += d }
        out += p.last(); return out
    }

    /** Punkte einer Datei, wie sie dort stehen; [alt] = Höhe je Punkt, NaN = nicht angegeben. */
    internal class Raw(val name: String?, val points: List<RouteShape.Point>, val alt: List<Double>, val start: Long? = null)

    /** Liest GPX (Spur oder Route) und TCX. null = keine brauchbare Strecke. */
    fun read(input: InputStream): File? = raw(input)?.let { File(it.name, even(it.points), it.start) }
    internal fun raw(input: InputStream): Raw? = runCatching {
        var left = MAX_BYTES
        val capped = object : java.io.FilterInputStream(input) {
            override fun read(): Int = if (left <= 0) throw java.io.IOException("zu groß") else super.read().also { left-- }
            override fun read(b: ByteArray, off: Int, len: Int): Int = if (left <= 0) throw java.io.IOException("zu groß") else super.read(b, off, len).also { if (it > 0) left -= it }
        }
        val x = android.util.Xml.newPullParser(); x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true); x.setInput(capped, null)
        val track = ArrayList<RouteShape.Point>(); val plan = ArrayList<RouteShape.Point>(); val up = java.util.IdentityHashMap<List<RouteShape.Point>, ArrayList<Double>>().apply { put(track, ArrayList()); put(plan, ArrayList()) }; var last: MutableList<RouteShape.Point> = track; var name: String? = null; val path = ArrayList<String>(); var start: Long? = null; var lat: Double? = null; var lng: Double? = null
        fun add(to: MutableList<RouteShape.Point>, a: Double?, b: Double?) { if (a != null && b != null && abs(a) <= 90 && abs(b) <= 180 && (a != 0.0 || b != 0.0) && to.size < MAX_RAW) RouteShape.Point(a, b).let { if (to.lastOrNull() != it) { to += it; up.getValue(to) += Double.NaN }; last = to } }
        while (true) when (x.next()) {
            XmlPullParser.END_DOCUMENT -> break
            XmlPullParser.START_TAG -> { path += x.name; val a = x.getAttributeValue(null, "lat")?.toDoubleOrNull(); val b = x.getAttributeValue(null, "lon")?.toDoubleOrNull()
                when (x.name) { "trkpt" -> add(track, a, b); "rtept" -> add(plan, a, b); "Position" -> { lat = null; lng = null } } }
            XmlPullParser.TEXT -> when (path.lastOrNull()) {
                "name" -> if (name == null && path.getOrNull(path.size - 2) in setOf("trk", "rte", "metadata")) name = x.text.trim().take(60).ifBlank { null }
                // Nur Zeiten an den Punkten: Die Zeit im Kopf sagt oft nur, wann die Datei entstand
                "time", "Time" -> if (start == null && path.getOrNull(path.size - 2) in setOf("trkpt", "Trackpoint")) start = instant(x.text.trim())
                "LatitudeDegrees" -> lat = x.text.trim().toDoubleOrNull() ?: lat
                "LongitudeDegrees" -> lng = x.text.trim().toDoubleOrNull() ?: lng
                "ele", "AltitudeMeters" -> x.text.trim().toDoubleOrNull()?.takeIf { it in -500.0..9000.0 }?.let { h -> up.getValue(last).let { if (it.isNotEmpty()) it[it.lastIndex] = h } }
            }
            XmlPullParser.END_TAG -> { if (x.name == "Position") add(if ("Trackpoint" in path) track else plan, lat, lng); path.removeLastOrNull() }
        }
        val best = if (track.size >= 2) track else plan
        if (best.size < 2 || length(best) < 300) null else Raw(name, best, up.getValue(best), start.takeIf { best === track })
    }.getOrNull()
    private fun instant(s: String): Long? = runCatching { java.time.OffsetDateTime.parse(s).toEpochSecond() }.recoverCatching { java.time.LocalDateTime.parse(s).toEpochSecond(java.time.ZoneOffset.UTC) }.getOrNull()

    /** Linie als kurzer Text (Googles „encoded polyline“, fünf Nachkommastellen, etwa 1 m genau). */
    fun encode(p: List<RouteShape.Point>): String = buildString {
        var a = 0; var b = 0
        fun put(v: Int) { var n = if (v < 0) (v shl 1).inv() else v shl 1; while (n >= 0x20) { append(((0x20 or (n and 0x1f)) + 63).toChar()); n = n shr 5 }; append((n + 63).toChar()) }
        p.forEach { val y = (it.lat * 1e5).roundToInt(); val x = (it.lng * 1e5).roundToInt(); put(y - a); put(x - b); a = y; b = x }
    }
    fun decode(s: String): List<RouteShape.Point> {
        val out = ArrayList<RouteShape.Point>(); var i = 0; var a = 0; var b = 0
        fun next(): Int? { var r = 0; var shift = 0; while (i < s.length) { val c = s[i++].code - 63; if (c < 0) return null; r = r or ((c and 0x1f) shl shift); shift += 5; if (c < 0x20) return if (r and 1 != 0) (r shr 1).inv() else r shr 1; if (shift > 30) return null }; return null }
        while (i < s.length) { a += next() ?: break; b += next() ?: break; out += RouteShape.Point(a / 1e5, b / 1e5) }
        return out
    }
}
