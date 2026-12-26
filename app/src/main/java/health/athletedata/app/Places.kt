package health.athletedata.app

import android.content.Context
import kotlin.math.ln
import kotlin.math.pow

/**
 * Städte und größere Orte in Deutschland und knapp dahinter für die Beschriftung des Überflugs.
 * Die Liste liegt in der App (GeoNames, CC BY 4.0), es wird nichts nachgeladen.
 */
object Places {
    class Place(val name: String, val lat: Double, val lng: Double, val people: Int)
    const val CREDIT = "GeoNames"
    @Volatile private var all: List<Place>? = null

    fun all(ctx: Context): List<Place> = all ?: runCatching { ctx.assets.open("places.tsv").bufferedReader().useLines { parse(it) } }.getOrDefault(emptyList()).also { all = it }
    internal fun parse(lines: Sequence<String>): List<Place> = lines.mapNotNull { l -> val c = l.split('\t'); if (c.size < 4) return@mapNotNull null
        Place(c[0], (c[1].toIntOrNull() ?: return@mapNotNull null) / 1000.0, (c[2].toIntOrNull() ?: return@mapNotNull null) / 1000.0, (c[3].toIntOrNull() ?: return@mapNotNull null) * 100) }.toList()

    /** Ein Ort in der Welt des Flugs; [weight] = Einwohner, Orte an der Strecke zählen mehr. */
    class Spot(val name: String, val x: Float, val y: Float, val people: Int, val weight: Double)

    /** Orte in Sichtweite, wichtigste zuerst. */
    fun around(all: List<Place>, f: Flight): List<Spot> {
        val b = f.farArea
        return all.mapNotNull { p -> val mx = Merc.x(p.lng); val my = Merc.y(p.lat); if (mx < b[0] || mx > b[2] || my < b[1] || my > b[3]) return@mapNotNull null
            val x = ((mx - f.cx) * f.k).toFloat(); val y = ((my - f.cy) * f.k).toFloat(); var d = Float.MAX_VALUE
            for (i in 0 until Flight.N step 3) d = minOf(d, (f.px[i] - x) * (f.px[i] - x) + (f.py[i] - y) * (f.py[i] - y))
            Spot(p.name, x, y, p.people, p.people * if (d < 1500f * 1500f) 3.0 else 1.0) }.sortedByDescending { it.weight }
    }

    private fun smooth(x: Double): Float { val v = x.coerceIn(0.0, 1.0); return (v * v * (3 - 2 * v)).toFloat() }
    /** Aus [meters] Entfernung sind nur noch größere Orte wichtig genug für einen Namen (0 = nicht zu sehen, 1 = ganz). */
    fun worth(weight: Double, meters: Double) = smooth(ln(weight / (420 * (meters / 1000).coerceAtLeast(0.5).pow(0.6))) / ln(2.0) / 0.6)

    /** Ein Name im Bild: Mitte unten [x]/[y] am Ort, Schriftgröße und Deckkraft. */
    class Label(val spot: Spot, val x: Float, val y: Float, val size: Float, val alpha: Float, val box: FloatArray)

    /**
     * Die Namen eines Flugs. Bei Platzmangel gewinnt der größere Ort; alles blendet über eine knappe Sekunde ein und aus, damit im Film nichts springt.
     * Namen bleiben zwischen [roof] und [floor]. Erst nach dem Laden der Höhen benutzen.
     */
    class Board(private val spots: List<Spot>, private val f: Flight, private val w: Float, private val roof: Float, private val floor: Float, private val scale: Float) {
        private val count = Math.ceil(f.seconds * STEPS).toInt(); private val kept = HashMap<Int, Map<Spot, Float>>()

        private fun label(s: Spot, cam: Flight.Cam, p: FloatArray, width: (String, Float) -> Float): Label? {
            cam.at(s.x, s.y, f.height(s.x.toDouble(), s.y.toDouble()), p); val d = p[2]; if (d < cam.dist * 0.2) return null
            val size = scale * (if (s.people >= 100_000) 44f else if (s.people >= 20_000) 37f else 32f) * (cam.dist / d).pow(0.3).toFloat().coerceIn(0.88f, 1.1f); val half = width(s.name, size) / 2
            val top = p[1] - 16f * scale - size * 0.8f; val foot = p[1] + 8f * scale
            // Knapp vor der Kamera und an den Werten oben oder dem Profil unten blendet der Name aus
            val a = smooth((d / cam.dist - 0.2) / 0.3) * smooth((top - roof + 20) / 40.0) * smooth((floor + 20 - foot) / 40.0)
            return Label(s, p[0], p[1], size, a, floatArrayOf(p[0] - half, top, p[0] + half, foot))
        }
        private fun free(a: FloatArray, b: FloatArray) = smooth((maxOf(maxOf(b[0] - a[2], a[0] - b[2]), maxOf(b[1] - a[3], a[1] - b[3])) - 10.0 * scale) / (40.0 * scale))

        /** Welche Namen zum Zeitpunkt [k] Platz hätten. */
        private fun sample(k: Int, width: (String, Float) -> Float) = kept.getOrPut(k) {
            val cam = f.cam(f.seconds * k / count); val p = FloatArray(3); val taken = ArrayList<FloatArray>(); val out = LinkedHashMap<Spot, Float>()
            for (s in spots) { if (out.size >= 12) break
                cam.at(s.x, s.y, 0f, p); val d = p[2]; if (d < cam.dist * 0.3 || d > cam.dist * 3.4 || p[0] < -200 || p[0] > w + 200) continue
                var a = worth(s.weight, d.toDouble()) * smooth((3.4 - d / cam.dist) / 0.8) * smooth((d / cam.dist - 0.3) / 0.2); if (a < 0.02f) continue
                val l = label(s, cam, p, width) ?: continue; val b = l.box
                a *= smooth((minOf(b[0], w - b[2]) - 14.0) / 50) * smooth((b[1] - roof) / 60.0) * smooth((floor - b[3]) / 60.0)
                for (o in taken) a *= 1 - o[4] * (1 - free(b, o)); if (a < 0.02f) continue
                taken += b + a; out[s] = a }
            out }

        /** Wie weit die Namen des Schlussbilds zum Zeitpunkt [k] schon da sind. */
        private fun closing(k: Int, width: (String, Float) -> Float) = ends.getOrPut(k) { val t = f.seconds * k / count; val o = f.out(t).toFloat(); if (o <= 0f) emptyMap() else { val cam = f.cam(t); val p = FloatArray(3); end.associateWith { o * (label(it, cam, p, width)?.alpha ?: 0f) } } }
        private val ends = HashMap<Int, Map<Spot, Float>>()

        /** Der Schlussblick steht still: dort ein Name ganz oder gar nicht. */
        private var end: Set<Spot> = emptySet(); private var ready = false

        /** Die Namen zur Zeit [t]; [busy] = schon belegte Flächen (links, oben, rechts, unten, Deckkraft). */
        fun at(t: Double, cam: Flight.Cam, busy: List<FloatArray>, width: (String, Float) -> Float): List<Label> {
            if (!ready) { end = sample(count, width).filterValues { it >= 0.5f }.keys; ready = true }
            val x = t / f.seconds * count; val r = SOFT * STEPS; val all = HashMap<Spot, Float>(); val late = HashMap<Spot, Float>(); var sum = 0f
            for (k in Math.ceil(x - r).toInt()..Math.floor(x + r).toInt()) { val v = (1 - Math.abs(k - x) / r).toFloat(); if (v <= 0f) continue; sum += v; sample(k.coerceIn(0, count), width).forEach { (s, a) -> all[s] = (all[s] ?: 0f) + a * v }
                closing(k.coerceIn(0, count), width).forEach { (s, a) -> late[s] = (late[s] ?: 0f) + a * v } }
            val o = f.out(t).toFloat(); late.keys.forEach { all.putIfAbsent(it, 0f) }
            for (m in listOf(kept.keys, ends.keys)) m.removeAll { it < x - r - 2 }
            val p = FloatArray(3)
            return all.entries.sortedByDescending { it.key.weight }.mapNotNull { (s, v) -> val l = label(s, cam, p, width) ?: return@mapNotNull null
                var a = smooth((v / sum - 0.3) / 0.45)
                a = a * (1 - o) + (late[s] ?: 0f) / sum; var room = 1f; for (b in busy) room *= 1 - b[4] * (1 - free(l.box, b))
                // Neben einem Schild: unterwegs weich, im stehenden Schlussbild ganz oder gar nicht
                a *= smooth((room - 0.5) / (1 - 0.98 * o) + 0.5); if (a < 0.02f) null else Label(s, l.x, l.y, l.size, a, l.box) }
        }
    }
    private const val STEPS = 12; private const val SOFT = 0.9
}
