package health.athletedata.app

import android.graphics.Bitmap

/** Tempo eines Videos: immer derselbe Ablauf, [f]-mal so lang. Eigene Videos im Hintergrund werden stattdessen gekürzt ([title]). */
enum class FilmLength(val f: Double, private val de: String, private val en: String) {
    SHORT(1 / 1.25, "Kurz", "Short"), NORMAL(1.0, "Normal", "Normal"), LONG(1 / 0.75, "Lang", "Long");
    val title get() = t(de, en)
    val tempo get() = when (this) { SHORT -> t("Schnell", "Fast"); NORMAL -> title; LONG -> t("Langsam", "Slow") }
}

/** Eigenes Foto für den Überflug. [taken] = Aufnahmezeit in Sekunden seit 1970, wenn das Bild sie kennt. */
class WayPhoto(val bmp: Bitmap, val taken: Long?)

/** Einstellungen fürs Video: Länge, Schilder an der Strecke mit Höhenprofil, Ortsnamen, eigene Fotos. */
data class FilmOpts(val length: FilmLength = FilmLength.NORMAL, val marks: Boolean = true, /** Ortsnamen im Überflug. */ val places: Boolean = true, val photos: List<WayPhoto> = emptyList())

/** Besondere Stellen einer Einheit und die Lage der Fotos, jeweils als Anteil (0..1) der gezeigten Strecke. */
object FlightMarks {
    data class Mark(val at: Float, val label: String, val value: String)
    data class Shot(val at: Float, val bmp: Bitmap, /** false: Aufnahmezeit fehlt oder passt nicht, die Lage ist nur verteilt. */ val sure: Boolean)

    /** Kilometer der Aufzeichnung → Anteil der gezeigten Strecke; null im gekürzten Bereich. */
    private fun place(km: Double, total: Double, fromM: Double, length: Double): Float? =
        if (total <= 0) null else ((km / total * (length + 2 * fromM) - fromM) / length).takeIf { it in 0.0..1.0 }?.toFloat()

    /** Umgekehrt: Anteil [x] der gezeigten Strecke → Anteil der ganzen Einheit. Karte und Messgerät sind selten genau gleich lang. */
    fun part(a: ActivityShare, x: Double, length: Double): Double = if (length <= 0) x else ((a.routeFromM + x * length) / (length + 2 * a.routeFromM)).coerceIn(0.0, 1.0)

    /** Höchster Punkt, schnellster Kilometer, beim Rad außerdem die stärksten fünf Minuten; höchstens drei. */
    fun of(a: ActivityShare, length: Double): List<Mark> {
        val d = a.trace ?: return emptyList(); val total = SessionCompare.totalKm(d); if (total < 1.5 || length < 1) return emptyList()
        fun mark(km: Double?, label: String, value: String) = km?.let { place(it, total, a.routeFromM, length) }?.let { Mark(it, label, value) }
        val out = mutableListOf<Mark>()
        if (d.has(d.alt)) { val v = d.alt.filterNotNull(); val i = d.alt.indices.filter { d.alt[it] != null }.maxByOrNull { d.alt[it]!! }
            // Im Flachen ist der höchste Punkt keine Besonderheit
            if (i != null && v.max() - v.min() >= 25) mark(d.km[i], t("Höchster Punkt", "Highest point"), "${ShareReport.int(d.alt[i]!!)} m")?.let { out += it } }
        if (a.sport == "ride" || a.sport == "run") fastest(d)?.let { (km, sec) ->
            mark(km, t("Schnellster Kilometer", "Fastest kilometre"), if (a.sport == "run") "%d:%02d /km".format(Math.round(sec).toInt() / 60, Math.round(sec).toInt() % 60) else "${ShareReport.f1(3600 / sec)} km/h")?.let { out += it } }
        if (a.sport == "ride" && d.has(d.watts)) strongest(d, 300)?.let { (km, w) -> mark(km, t("Stärkste 5 Minuten", "Strongest 5 minutes"), "${ShareReport.int(w)} W")?.let { out += it } }
        return out.sortedBy { it.at }
    }

    /** Mitte (km) und Dauer (s) des schnellsten Kilometers. */
    internal fun fastest(d: RideStream.Data): Pair<Double, Double>? {
        val p = d.t.indices.mapNotNull { i -> d.km[i]?.let { d.t[i].toDouble() to it } }; if (p.size < 20 || p.last().second - p.first().second < 2) return null
        var j = 0; var best: Pair<Double, Double>? = null
        for (i in p.indices) { while (j < p.size && p[j].second - p[i].second < 1.0) j++; if (j >= p.size) break
            // Auf genau einen Kilometer umgerechnet, weil die Messpunkte ihn selten treffen
            val sec = (p[j].first - p[i].first) / (p[j].second - p[i].second)
            if (sec > 20 && (best == null || sec < best.second)) best = (p[i].second + p[j].second) / 2 to sec }
        // Bei gleichmäßigem Tempo ist kein Kilometer besonders
        return best?.takeIf { it.second < (p.last().first - p.first().first) / (p.last().second - p.first().second) * 0.97 }
    }

    /** Mitte (km) und Mittelwert der stärksten [sec] Sekunden. */
    internal fun strongest(d: RideStream.Data, sec: Int): Pair<Double, Double>? {
        if (d.duration < sec * 2) return null
        var j = 0; var sum = 0.0; var best = -1.0; var at = 0
        for (i in d.t.indices) { sum += d.watts[i] ?: 0.0; while (d.t[i] - d.t[j] > sec) { sum -= d.watts[j] ?: 0.0; j++ }
            if (d.t[i] - d.t[j] >= sec * 0.9) { val m = sum / (i - j + 1); if (m > best) { best = m; at = (i + j) / 2 } } }
        val km = (at downTo 0).firstNotNullOfOrNull { d.km[it] } ?: return null
        return if (best > 0) km to best else null
    }

    /**
     * Wo die Fotos entstanden: aus der Aufnahmezeit, dem Beginn der Einheit und dem Kilometerstand. Den Ort im Foto braucht es dafür nicht.
     * Ohne passende Zeit werden sie gleichmäßig über die Strecke verteilt. Nie zwei an derselben Stelle.
     */
    fun shots(a: ActivityShare, photos: List<WayPhoto>, length: Double): List<Shot> {
        val d = a.trace; val total = d?.let { SessionCompare.totalKm(it) } ?: 0.0
        fun known(p: WayPhoto): Float? { val at = p.taken ?: return null; val from = a.startSec ?: return null; val s = at - from; d ?: return null
            if (s < -300 || s > d.duration + 300) return null
            val i = d.t.indexOfLast { it - d.start <= s }.coerceAtLeast(0); val km = (i downTo 0).firstNotNullOfOrNull { d.km[it] } ?: 0.0
            return place(km, total, a.routeFromM, length) ?: if (km < total / 2) 0f else 1f }
        val spots = photos.map { it to known(it) }; val lost = spots.count { it.second == null }; var n = 0
        val all = spots.map { (p, at) -> Shot(at ?: ((++n) / (lost + 1f)), p.bmp, at != null) }.sortedBy { it.at }
        // Abstand halten, damit jedes Bild seinen Moment bekommt
        val gap = if (all.size < 2) 0f else minOf(0.13f, 0.9f / all.size); val at = FloatArray(all.size) { all[it].at.coerceIn(0.05f, 0.95f) }
        for (i in 1 until at.size) at[i] = maxOf(at[i], at[i - 1] + gap)
        for (i in at.indices.reversed()) at[i] = minOf(at[i], if (i == at.lastIndex) 0.95f else at[i + 1] - gap)
        return all.mapIndexed { i, s -> s.copy(at = at[i]) }
    }

    /** Höhenverlauf der gezeigten Strecke als [n] Werte 0..1; flache Strecken bleiben sichtbar flach. null ohne Höhen. */
    fun profile(a: ActivityShare, length: Double, n: Int): FloatArray? {
        val d = a.trace?.takeIf { it.has(it.alt) } ?: return null; val total = SessionCompare.totalKm(d); if (total <= 0) return null
        val all = SessionCompare.byKm(d, d.alt, total, n * 2); if (all.count { it != null } < n) return null
        val whole = length + 2 * a.routeFromM
        val v = DoubleArray(n) { i -> val x = (a.routeFromM + length * i / (n - 1)) / whole * (all.size - 1); val k = Math.round(x).toInt().coerceIn(0, all.lastIndex)
            all[k] ?: (1..all.size).firstNotNullOfOrNull { q -> all.getOrNull(k - q) ?: all.getOrNull(k + q) } ?: 0.0 }
        val s = DoubleArray(n) { i -> (i - 1..i + 1).map { v[it.coerceIn(0, n - 1)] }.average() }; val lo = s.min(); val span = maxOf(s.max() - lo, 60.0)
        return FloatArray(n) { ((s[it] - lo) / span).toFloat() }
    }

    /** Aufnahmezeit aus den Bilddaten; ohne Zeitzone gilt die des Handys. */
    fun taken(input: java.io.InputStream): Long? = runCatching {
        val x = android.media.ExifInterface(input); val s = x.getAttribute("DateTimeOriginal") ?: x.getAttribute("DateTime") ?: return null
        val at = java.time.LocalDateTime.parse(s.trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss"))
        val zone = x.getAttribute("OffsetTimeOriginal")?.trim()?.let { o -> runCatching { java.time.ZoneOffset.of(o) }.getOrNull() } ?: java.time.ZoneId.systemDefault()
        at.atZone(zone).toEpochSecond()
    }.getOrNull()
}
