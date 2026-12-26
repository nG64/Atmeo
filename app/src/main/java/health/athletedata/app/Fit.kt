package health.athletedata.app

import kotlin.math.abs

/** Liest Einheiten aus Garmins FIT-Dateien: nur die Kanäle, die atmeo zeigt. Kaputte oder fremde Dateien ergeben eine leere Liste. */
object Fit {
    /** Zeit in Sekunden seit 1970, danach je Messpunkt eine Zeile; NaN = kein Messwert. */
    class Rows(val t: LongArray, val lat: DoubleArray, val lng: DoubleArray, val alt: DoubleArray, val hr: DoubleArray, val cad: DoubleArray, val kmh: DoubleArray, val watts: DoubleArray, val km: DoubleArray) { val size get() = t.size }
    class Activity(val start: Long, val seconds: Int, val meters: Double, val sport: String, val rows: Rows)

    private const val EPOCH = 631_065_600L
    private const val SEMI = 180.0 / 2147483648.0
    private const val MAX_ROWS = 400_000

    private class Field(val num: Int, val size: Int)
    private class Def(val global: Int, val big: Boolean, val fields: List<Field>, val extra: Int)
    private class Session(val start: Long, val seconds: Double, val meters: Double, val sport: Int)

    /** Wachsende Spalte ohne Objekte je Messwert. */
    private class Col { var a = DoubleArray(4096); var n = 0; fun add(v: Double) { if (n == a.size) a = a.copyOf(n * 2); a[n++] = v } }

    fun read(b: ByteArray): List<Activity> = runCatching { parse(b) }.getOrDefault(emptyList())

    private fun parse(b: ByteArray): List<Activity> {
        fun u8(i: Int) = b[i].toInt() and 0xFF
        if (b.size < 14 || String(b, 8, 4, Charsets.US_ASCII) != ".FIT") return emptyList()
        val head = u8(0); val length = (0..3).sumOf { u8(4 + it).toLong() shl (8 * it) }; val end = minOf(b.size.toLong(), head + length).toInt()
        val defs = arrayOfNulls<Def>(16); var i = head; var stamp = 0L; val cols = Array(9) { Col() }; val sessions = ArrayList<Session>(); val v = LongArray(256)
        // Bricht die Datei mittendrin ab, zählt alles bis dahin
        try { while (i < end) {
            val h = u8(i++); val short = h and 0x80 != 0
            if (!short && h and 0x40 != 0) {
                val big = u8(i + 1) == 1; val global = if (big) (u8(i + 2) shl 8) or u8(i + 3) else (u8(i + 3) shl 8) or u8(i + 2)
                val n = u8(i + 4); i += 5; val f = List(n) { k -> Field(u8(i + 3 * k), u8(i + 3 * k + 1)) }; i += 3 * n
                var extra = 0; if (h and 0x20 != 0) { val m = u8(i++); repeat(m) { extra += u8(i + 1); i += 3 } }
                defs[h and 0x0F] = Def(global, big, f, extra); continue
            }
            val def = defs[if (short) (h shr 5) and 3 else h and 0x0F] ?: return emptyList()
            // Kurzer Kopf: nur die letzten fünf Bit der Zeit
            if (short) { val o = (h and 0x1F).toLong(); stamp += (o - (stamp and 0x1F)) and 0x1F }
            v.fill(NONE)
            for (f in def.fields) {
                if (i + f.size > end) throw IndexOutOfBoundsException()
                if (f.size == 1 || f.size == 2 || f.size == 4) {
                    var x = 0L; for (k in 0 until f.size) x = x or (u8(if (def.big) i + f.size - 1 - k else i + k).toLong() shl (8 * k))
                    if (x != (1L shl (8 * f.size)) - 1) v[f.num] = x
                }
                i += f.size
            }
            i += def.extra
            if (v[253] != NONE) stamp = v[253]
            fun n(k: Int, scale: Double = 1.0) = if (v[k] == NONE) Double.NaN else v[k] / scale
            // Koordinaten haben ein Vorzeichen und einen eigenen Platzhalter für „fehlt“
            fun deg(k: Int) = if (v[k] == NONE || v[k] == 0x7FFFFFFFL) Double.NaN else v[k].toInt() * SEMI
            when (def.global) {
                0 -> if (v[0] != NONE && v[0] != 4L) return emptyList()
                18 -> if (v[2] != NONE) sessions += Session(v[2] + EPOCH, n(7, 1000.0).let { if (it.isNaN()) n(8, 1000.0) else it }, n(9, 100.0), if (v[5] == NONE) -1 else v[5].toInt())
                20 -> if (cols[0].n < MAX_ROWS && stamp > 0) {
                    var y = deg(0); var x = deg(1); if (y.isNaN() || x.isNaN() || abs(y) > 90 || abs(x) > 180 || y == 0.0 && x == 0.0) { y = Double.NaN; x = Double.NaN }
                    val high = n(78, 5.0).let { if (it.isNaN()) n(2, 5.0) else it } - 500; val fast = n(73, 1000.0).let { if (it.isNaN()) n(6, 1000.0) else it } * 3.6
                    doubleArrayOf((stamp + EPOCH).toDouble(), y, x, high, n(3), n(4), fast, n(7), n(5, 100_000.0)).forEachIndexed { k, d -> cols[k].add(d) }
                }
            }
        } } catch (_: IndexOutOfBoundsException) { }
        if (cols[0].n < 2) return emptyList()
        val first = cols[0].a[0].toLong(); val last = cols[0].a[cols[0].n - 1].toLong()
        val all = sessions.ifEmpty { listOf(Session(first, (last - first).toDouble(), Double.NaN, -1)) }
        return all.mapNotNull { s ->
            // Triathlon: Eine Datei enthält mehrere Einheiten, jede bekommt ihre eigenen Messpunkte
            val to = if (all.size == 1) Long.MAX_VALUE else s.start + (if (s.seconds.isNaN()) 0L else Math.ceil(s.seconds).toLong())
            val pick = (0 until cols[0].n).filter { k -> val at = cols[0].a[k].toLong(); all.size == 1 || at in s.start..to }; if (pick.size < 2) return@mapNotNull null
            fun c(k: Int, f: Double = 1.0) = DoubleArray(pick.size) { cols[k].a[pick[it]] * f }
            val run = s.sport == 1; val km = c(8); val base = if (all.size > 1) km.firstOrNull { !it.isNaN() } ?: 0.0 else 0.0
            val rows = Rows(LongArray(pick.size) { cols[0].a[pick[it]].toLong() }, c(1), c(2), c(3), c(4), c(5, if (run) 2.0 else 1.0), c(6), c(7), DoubleArray(km.size) { km[it] - base })
            val sec = if (s.seconds.isNaN()) (rows.t.last() - rows.t.first()).toDouble() else s.seconds
            Activity(s.start, sec.toInt(), s.meters.let { if (it.isNaN()) (rows.km.lastOrNull { k -> !k.isNaN() } ?: 0.0) * 1000 else it }, when (s.sport) { 1 -> "run"; 2, 21 -> "ride"; else -> "other" }, rows)
        }
    }
    private const val NONE = Long.MIN_VALUE
}
