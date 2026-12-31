package health.athletedata.app

import android.content.Context
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sqrt

/** Ländergrenzen für die Weltkarte im Jahresrückblick, aus den gemeinfreien Daten von Natural Earth (1:50 Mio., vereinfacht). */
object World {
    /** [rings] = Umrisse als Länge, Breite, Länge, Breite … in Grad. */
    class Country(val code: String, val rings: List<FloatArray>)
    /** [code] fehlt bei Orten, die es nur in einer App gibt. */
    data class Spot(val name: String, val code: String?)

    @Volatile private var all: List<Country>? = null
    fun all(ctx: Context): List<Country> = all ?: runCatching { ctx.assets.open("world.txt").bufferedReader().useLines { parse(it) } }.getOrDefault(emptyList()).also { all = it }

    internal fun parse(lines: Sequence<String>) = lines.mapNotNull { l -> val p = l.split(' '); if (p.size < 2) null else Country(p[0], p.drop(1).map(::ring)) }.toList()
    /** Differenzen in Hundertstel Grad, gepackt wie Googles „encoded polyline“. */
    private fun ring(s: String): FloatArray { val out = ArrayList<Float>(); var i = 0; var y = 0; var x = 0
        fun next(): Int { var r = 0; var shift = 0; while (i < s.length) { val c = s[i++].code - 63; r = r or ((c and 0x1f) shl shift); shift += 5; if (c < 0x20) break }; return if (r and 1 != 0) (r shr 1).inv() else r shr 1 }
        while (i < s.length) { y += next(); x += next(); out += x / 100f; out += y / 100f }
        return out.toFloatArray() }

    /** Bekannte Inseln heißen wie im Urlaub, nicht wie das Land, zu dem sie gehören. */
    private class Region(val lat: ClosedFloatingPointRange<Double>, val lng: ClosedFloatingPointRange<Double>, val code: String?, val de: String, val en: String = de)
    private val regions = listOf(Region(18.0..23.0, -161.0..-154.0, "US", "Hawaii"), Region(27.5..29.5, -18.5..-13.0, "ES", "Kanaren", "Canary Islands"), Region(38.5..40.2, 1.0..4.5, "ES", "Balearen", "Balearics"),
        // Zwifts erfundene Insel liegt auf der Karte im Pazifik
        Region(-11.8..-11.55, 166.8..167.1, null, "Watopia"))

    fun spot(lat: Double, lng: Double, world: List<Country>): Spot? {
        regions.firstOrNull { lat in it.lat && lng in it.lng }?.let { return Spot(t(it.de, it.en), it.code) }
        val code = (world.firstOrNull { c -> c.rings.count { inside(it, lat, lng) } % 2 == 1 } ?: near(world, lat, lng))?.code?.takeIf { it != "-" } ?: return null
        return Spot(Locale("", code).getDisplayCountry(I18n.locale).ifBlank { code }, code)
    }
    private fun inside(r: FloatArray, lat: Double, lng: Double): Boolean { var on = false; var j = r.size - 2
        for (i in 0 until r.size - 1 step 2) { val yi = r[i + 1]; val yj = r[j + 1]; if ((yi > lat) != (yj > lat) && lng < (r[j] - r[i]) * (lat - yi) / (yj - yi) + r[i]) on = !on; j = i }
        return on }
    /** Strecken am Meer liegen wegen der vereinfachten Küste manchmal knapp daneben: das nächste Land im Umkreis von etwa 60 km. */
    private fun near(world: List<Country>, lat: Double, lng: Double): Country? { val k = cos(Math.toRadians(lat)); var best = 0.55; var hit: Country? = null
        world.forEach { c -> c.rings.forEach { r -> for (i in 0 until r.size - 1 step 2) { val dy = r[i + 1] - lat; if (dy > best || dy < -best) continue; val dx = (r[i] - lng) * k; val d = sqrt(dx * dx + dy * dy); if (d < best) { best = d; hit = c } } } }
        return hit }
}
