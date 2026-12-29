package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/** Eigene Abschnitte: speichern und Durchfahrten messen. Alles bleibt auf dem Handy. */
object Segments {
    /** Punkt einer Aufzeichnung: Sekunde und Ort. */
    data class Fix(val t: Double, val at: RouteShape.Point)
    data class Try(val date: String, val activityId: String, val seconds: Int)
    data class Segment(val id: String, val name: String, val sport: String, val points: List<RouteShape.Point>, val km: Double, val tries: List<Try>) {
        val best get() = tries.minByOrNull { it.seconds }
        /** Versuch eintragen; je Einheit zählt nur einer. */
        fun with(t: Try) = copy(tries = (tries.filter { it.activityId != t.activityId } + t).sortedBy { it.date })
    }

    private val tRe = Regex("(?:^|\\s)t=(\\d+)")
    private val posRe = Regex("pos(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)")

    fun fixes(stream: JSONObject?): List<Fix> {
        val arr = stream?.optJSONObject("stream")?.optJSONArray("samples") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val s = arr.optString(i)
            val t = tRe.find(s)?.groupValues?.get(1)?.toDoubleOrNull() ?: return@mapNotNull null
            val m = posRe.find(s) ?: return@mapNotNull null
            val p = RouteShape.Point(m.groupValues[1].toDouble(), m.groupValues[2].toDouble())
            if (p.lat == 0.0 && p.lng == 0.0) null else Fix(t, p)
        }.sortedBy { it.t }
    }

    fun cum(p: List<RouteShape.Point>): DoubleArray {
        val out = DoubleArray(p.size); for (i in 1 until p.size) out[i] = out[i - 1] + RouteShape.meters(p[i - 1], p[i]); return out
    }

    private fun at(p: List<RouteShape.Point>, c: DoubleArray, m: Double): RouteShape.Point {
        var i = c.indexOfFirst { it >= m }; if (i < 0) return p.last(); if (i == 0) return p.first()
        val f = if (c[i] > c[i - 1]) (m - c[i - 1]) / (c[i] - c[i - 1]) else 1.0
        return RouteShape.Point(p[i - 1].lat + (p[i].lat - p[i - 1].lat) * f, p[i - 1].lng + (p[i].lng - p[i - 1].lng) * f)
    }

    /** Ausschnitt zwischen zwei Meter-Marken, gleichmäßig auf höchstens [max] Punkte verteilt. */
    fun cut(p: List<RouteShape.Point>, from: Double, to: Double, max: Int = 60): List<RouteShape.Point> {
        if (p.size < 2 || to <= from) return emptyList()
        val c = cum(p); return (0 until max).map { at(p, c, from + (to - from) * it / (max - 1)) }
    }

    /** Abstand (m) zur Kante a–b und Lage (0..1) des nächsten Punkts darauf. */
    private fun near(p: RouteShape.Point, a: RouteShape.Point, b: RouteShape.Point): Pair<Double, Double> {
        val k = cos(p.lat * PI / 180); val m = 111_195.0
        val ax = (a.lng - p.lng) * k * m; val ay = (a.lat - p.lat) * m
        val dx = (b.lng - a.lng) * k * m; val dy = (b.lat - a.lat) * m
        val l = dx * dx + dy * dy
        val u = if (l == 0.0) 0.0 else (-(ax * dx + ay * dy) / l).coerceIn(0.0, 1.0)
        return hypot(ax + u * dx, ay + u * dy) to u
    }

    private fun off(p: RouteShape.Point, line: List<RouteShape.Point>) = (1 until line.size).minOf { near(p, line[it - 1], line[it]).first }

    private class Pass(val m: Double, val t: Double)

    /** Jede Annäherung an [p] auf höchstens 40 m, je Vorbeifahrt nur die nächste Stelle. */
    private fun passes(f: List<Fix>, c: DoubleArray, p: RouteShape.Point): List<Pass> {
        val out = mutableListOf<Pass>(); var best: Pass? = null; var bestD = 0.0
        for (i in 1 until f.size) {
            val (d, u) = near(p, f[i - 1].at, f[i].at)
            if (d <= 40) {
                if (best == null || d < bestD) { bestD = d; best = Pass(c[i - 1] + u * (c[i] - c[i - 1]), f[i - 1].t + u * (f[i].t - f[i - 1].t)) }
            } else { best?.let { out += it }; best = null }
        }
        best?.let { out += it }
        return out
    }

    /** Beste Zeit (Sekunden) einer Durchfahrt in Richtung des Abschnitts; null = nicht gefahren. */
    fun time(track: List<Fix>, segment: List<RouteShape.Point>): Double? {
        if (track.size < 2 || segment.size < 2) return null
        val pts = track.map { it.at }; val c = cum(pts); val sc = cum(segment); val len = sc.last()
        if (len <= 0) return null
        val ends = passes(track, c, segment.last())
        var best: Double? = null
        for (s in passes(track, c, segment.first())) for (e in ends) {
            val l = e.m - s.m
            if (l > len * 1.1) break
            if (l < len * 0.9) continue
            val way = (0..40).map { at(pts, c, s.m + l * it / 40) }
            val follows = way.count { off(it, segment) <= 50 } >= way.size * 0.85 &&
                (0..40).count { off(at(segment, sc, len * it / 40), way) <= 50 } >= 41 * 0.85
            // Richtung: Auf Rundkursen liegen Start und Ziel beieinander, darum auch die Zwischenpunkte prüfen
            val order = listOf(10, 20, 30).all { RouteShape.meters(way[it], at(segment, sc, len * it / 40)) <= maxOf(80.0, len * 0.12) }
            if (follows && order) { val t = e.t - s.t; if (t > 0 && (best == null || t < best)) best = t; break }
        }
        return best
    }

    fun clock(sec: Int) = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)
    fun diff(sec: Int) = if (abs(sec) == 0) "±0:00" else (if (sec > 0) "+" else "−") + clock(abs(sec))

    fun toJson(l: List<Segment>): String = JSONArray(l.map { s ->
        JSONObject().put("id", s.id).put("name", s.name).put("sport", s.sport).put("km", s.km)
            .put("pts", JSONArray(s.points.map { JSONArray().put(it.lat).put(it.lng) }))
            .put("tries", JSONArray(s.tries.map { JSONArray().put(it.date).put(it.activityId).put(it.seconds) }))
    }).toString()

    fun parse(text: String?): List<Segment> {
        val a = runCatching { JSONArray(text ?: "[]") }.getOrNull() ?: return emptyList()
        return a.objects().mapNotNull { o ->
            val p = o.optJSONArray("pts") ?: return@mapNotNull null
            val pts = (0 until p.length()).mapNotNull { i -> p.optJSONArray(i)?.let { RouteShape.Point(it.optDouble(0), it.optDouble(1)) } }
            if (pts.size < 2 || o.optString("id").isBlank()) return@mapNotNull null
            val t = o.optJSONArray("tries")
            val tries = (0 until (t?.length() ?: 0)).mapNotNull { i -> t!!.optJSONArray(i)?.let { Try(it.optString(0), it.optString(1), it.optInt(2)) } }
            Segment(o.optString("id"), o.optString("name"), o.optString("sport"), pts, o.optDouble("km", 0.0), tries)
        }
    }
}
