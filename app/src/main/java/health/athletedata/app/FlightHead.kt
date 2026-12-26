package health.athletedata.app

import android.graphics.Paint

/**
 * Werte über dem Überflug. Mit Leistungsmesser läuft unterwegs die aktuelle Leistung mit;
 * beim Herauszoomen machen ihr Zeit und NP Platz. Sonst stehen durchgehend dieselben drei Werte da.
 */
internal class FlightHead(private val a: ActivityShare, private val f: Flight) {
    val live = a.sport == "ride" && a.trace?.let { it.has(it.watts) } == true
    /** Unterwegs und im Schlussbild; Werte in beiden Listen wandern an ihren neuen Platz. */
    val fly: List<ShareReport.Stat>; val end: List<ShareReport.Stat>

    init {
        val (heroes, more) = ShareReport.split(a); val shown = (heroes + more).filter { it.label.isNotBlank() && it.value.isNotBlank() }.distinctBy { it.label }
        if (!live) { fly = shown.take(3); end = fly } else {
            // Auch abgewählte Werte: Zeit und NP gehören immer ins Schlussbild
            val all = (shown + a.every.map { ShareReport.stat(it.first, it.second) }).filter { it.value.isNotBlank() }.distinctBy { it.label }
            val way = shown.filter { it.label == t("Distanz", "Distance") }; val time = all.filter { it.label == t("Zeit", "Time") }
            val mean = t("Ø Leistung", "Avg power"); val power = all.filter { it.label == "NP" }.ifEmpty { all.filter { it.label == mean } }
            val third = shown.filter { it !in way && it !in time && it.label != "NP" && it.label != mean }.take(1)
            fly = way + ShareReport.Stat(NOW, "", "W") + third; end = way + time + power + third
        }
    }

    /** Leistung über dem Punkt, an dem der Film zur Sekunde [t] steht: Schnitt über das eben überflogene Stück, fünfmal je Sekunde neu, damit man sie lesen kann. */
    fun watts(play: Play, t: Double): Int? {
        val w = a.trace?.watts ?: return null; val k = Math.floor(t / TICK + 1e-6); fun i(s: Double) = (play.moment(FlightMarks.part(a, f.real(f.way(s)).toDouble(), f.ridden).toFloat()) * w.lastIndex).toInt().coerceIn(0, w.lastIndex)
        val b = i(k * TICK); val part = w.subList(i((k - 1) * TICK).coerceAtMost(b), b + 1).filterNotNull()
        return Math.round(if (part.isNotEmpty()) part.average() else w.subList(0, b + 1).lastOrNull { it != null } ?: return null).toInt()
    }

    /** Zeichnet die Werte ab [y]; [out] = wie weit herausgezoomt ist, [play] = null beim Einzelbild. */
    fun draw(g: SharePoster.Kit, y: Float, q: Float, out: Float, play: Play?, t: Double) {
        val mid = Share.W / 2f; val same = !live
        fun x(i: Int, n: Int) = mid + (i - (n - 1) / 2f) * (if (n > 3) 255f else 336f)
        // Lange Werte schrumpfen, gemessen am fertigen Wert, damit beim Zählen nichts springt
        fun fit(s: String, size: Float, room: Float): Float { val wide = g.width(s, size, g.num); return if (wide > room) size * room / wide else size }
        val small = if (end.size > 3) end.minOfOrNull { fit(it.value, 104f * q, 232f) } ?: 0f else 0f
        fun size(s: ShareReport.Stat, n: Int) = if (n > 3) small else fit(s.value.ifEmpty { "8888" }, 112f * q, 310f)
        val move = if (same) 1f else Play.ease((out - 0.1f) / 0.7f); val gone = 1 - Play.ease(out / 0.35f); val here = Play.ease((out - 0.45f) / 0.4f)
        for (s in (fly + end).distinctBy { it.label }) {
            val i = fly.indexOfFirst { it.label == s.label }; val j = end.indexOfFirst { it.label == s.label }
            val m = if (i < 0) 1f else if (j < 0) 0f else move; val alpha = if (same || i >= 0 && j >= 0) 1f else if (i >= 0) gone else here; if (alpha <= 0.01f) continue
            fun mix(p: Float, r: Float) = p + (r - p) * m
            val cx = mix(if (i < 0) 0f else x(i, fly.size), if (j < 0) 0f else x(j, end.size)); val z = mix(if (i < 0) 0f else size(s, fly.size), if (j < 0) 0f else size(s, end.size))
            fun ink(c: Int) = (c and 0xFFFFFF) or ((alpha * 255).toInt() shl 24)
            g.caps(s.label, cx, y + 222f * q, 24f * q, ink(SOFT), Paint.Align.CENTER, maxW = mix(320f, if (end.size > 3) 246f else 320f))
            g.text(if (s.label == NOW) play?.let { watts(it, t) }?.toString() ?: "–" else g.shown(s), cx, y + 326f * q, z, ink(-1), g.num, Paint.Align.CENTER)
            g.text(s.unit, cx, y + 374f * q, 32f * q, ink(SOFT), g.semi, Paint.Align.CENTER) }
    }

    companion object {
        private const val TICK = 0.2
        private const val SOFT = 0xFFDDE5F0.toInt()
        val NOW get() = t("Leistung", "Power")
    }
}
