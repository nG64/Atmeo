package health.athletedata.app

import kotlin.math.abs

/** Zwei Einheiten übereinander: passende Vorschläge, Verläufe über dieselbe Strecke und der Zeitabstand an jeder Stelle. */
object SessionCompare {
    /** Vorschläge: [similar] = gleicher Name oder fast gleiche Strecke, [others] = alle übrigen derselben Sportart, neueste zuerst. */
    data class Picks(val similar: List<Progress.Session>, val others: List<Progress.Session>)

    fun picks(list: List<Progress.Session>, sport: String, date: String?, name: String?, km: Double?, max: Int = 6): Picks {
        val same = list.filter { AllSessions.group(it) == sport && !(it.date.take(10) == date?.take(10) && it.name == name) }.sortedByDescending { it.date }
        fun off(s: Progress.Session) = if (km != null && km > 0 && s.km != null) abs(s.km - km) / km else 1.0
        val similar = same.filter { off(it) <= 0.10 || it.name == name && name.isNotBlank() && off(it) <= 0.25 }
            // gleicher Name zuerst, dann nach Nähe der Strecke in 5-%-Stufen, dann neueste
            .sortedWith(compareBy({ if (it.name == name) 0 else 1 }, { (off(it) / 0.05).toInt() })).take(max)
        return Picks(similar, same.filter { it !in similar })
    }

    fun totalKm(d: RideStream.Data): Double = d.km.lastOrNull { it != null } ?: 0.0

    /** Mittelwert eines Kanals je Streckenabschnitt: [n] Abschnitte von 0 bis [maxKm]; hinter dem Ende der Einheit null. */
    fun byKm(d: RideStream.Data, ch: List<Double?>, maxKm: Double, n: Int): List<Double?> {
        val sum = DoubleArray(n); val cnt = IntArray(n)
        d.t.indices.forEach { i ->
            val v = ch[i] ?: return@forEach; val km = d.km[i] ?: return@forEach
            val b = (km / maxKm * n).toInt().coerceIn(0, n - 1)
            sum[b] += v; cnt[b]++
        }
        return fill((0 until n).map { if (cnt[it] > 0) sum[it] / cnt[it] else null })
    }

    /** Wie [byKm], aber über die Zeit – für Einheiten ohne Strecke (Rolle, Becken). */
    fun byTime(d: RideStream.Data, ch: List<Double?>, maxSec: Int, n: Int): List<Double?> {
        val sum = DoubleArray(n); val cnt = IntArray(n)
        d.t.indices.forEach { i ->
            val v = ch[i] ?: return@forEach
            val b = ((d.t[i] - d.start).toDouble() / maxSec * n).toInt().coerceIn(0, n - 1)
            sum[b] += v; cnt[b]++
        }
        return fill((0 until n).map { if (cnt[it] > 0) sum[it] / cnt[it] else null })
    }

    /** Einzelne leere Abschnitte (Abtastung gröber als der Abschnitt) mit den Nachbarn füllen. */
    private fun fill(v: List<Double?>) = v.indices.map { i ->
        v[i] ?: run { val a = v.getOrNull(i - 1); val b = v.getOrNull(i + 1); if (a != null && b != null) (a + b) / 2 else null }
    }

    /** Zeit in Sekunden seit dem Start, wenn die Strecke [km] erreicht ist. */
    fun timeAt(d: RideStream.Data, km: Double): Double? {
        var pk = 0.0; var pt = 0.0
        d.t.indices.forEach { i ->
            val k = d.km[i] ?: return@forEach; val t = (d.t[i] - d.start).toDouble()
            if (k >= km) return if (k - pk < 1e-9) t else pt + (t - pt) * ((km - pk) / (k - pk)).coerceIn(0.0, 1.0)
            pk = k; pt = t
        }
        return null
    }

    /** Vorsprung von [a] vor [b] in Sekunden an [n] Stellen bis [maxKm]; positiv = a war hier früher. Nur, so weit beide reichen. */
    fun lead(a: RideStream.Data, b: RideStream.Data, maxKm: Double, n: Int): List<Double?> = (0 until n).map { i ->
        val km = maxKm * (i + 1) / n
        val ta = timeAt(a, km); val tb = timeAt(b, km)
        if (ta != null && tb != null) tb - ta else null
    }

    /** Ein Satz zum Vergleich: [out] = Veränderung der Leistung/des Tempos in Prozent (positiv = mehr), [hr] = Pulsunterschied. */
    fun verdict(out: Double?, hr: Double?, power: Boolean): String? {
        if (out == null) return null
        val more = if (power) t("Mehr Leistung", "More power") else t("Schneller", "Faster")
        val less = if (power) t("Weniger Leistung", "Less power") else t("Langsamer", "Slower")
        return when {
            abs(out) < 1.5 && (hr == null || abs(hr) < 2.5) -> t("Beide Einheiten liegen dicht beieinander.", "Both sessions are close together.")
            abs(out) < 1.5 && hr != null && hr <= -2.5 -> t("Gleiche Arbeit bei niedrigerem Puls – ein gutes Zeichen für deine Form.", "Same work at a lower heart rate – a good sign for your form.")
            abs(out) < 1.5 -> t("Gleiche Arbeit bei höherem Puls – Müdigkeit, Hitze oder Profil können dahinterstecken.", "Same work at a higher heart rate – fatigue, heat or terrain can be the reason.")
            hr == null -> if (out > 0) "$more." else "$less."
            out > 0 && hr <= 1 -> t("$more bei gleichem oder niedrigerem Puls – ein gutes Zeichen für deine Form.", "$more at the same or lower heart rate – a good sign for your form.")
            out > 0 -> t("$more, aber auch mit höherem Puls.", "$more, but also at a higher heart rate.")
            hr <= -2 -> t("$less und niedrigerer Puls: Diese Einheit war ruhiger.", "$less and a lower heart rate: this session was easier.")
            else -> t("$less trotz ähnlichem oder höherem Puls – Müdigkeit, Hitze, Wind oder Profil können dahinterstecken.", "$less despite a similar or higher heart rate – fatigue, heat, wind or terrain can be the reason.")
        }
    }
}
