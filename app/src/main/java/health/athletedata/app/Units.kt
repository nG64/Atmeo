package health.athletedata.app

/** Distanzen anzeigen: Schwimmen in Metern (1.850 m), alles andere in Kilometern. */
object Units {
    /** Dauer einer Einheit in Sekunden. Rouvy und Hevy liefern „elapsedSec“ leer, dort steht sie nur als Text („2h18m20s“). */
    fun seconds(a: org.json.JSONObject?): Double? =
        a?.optDouble("elapsedSec")?.takeIf { !it.isNaN() && it > 0 } ?: health.athletedata.app.ui.durationToMin(a?.optString("durationDisplay"))?.times(60)?.takeIf { it > 0 }

    /** Schwimm-Sportart? Erkennt die Sport-Keys der App ("swim") und Server-Typen wie "lap_swimming" oder "Open Water Swimming". */
    fun isSwim(sport: String?): Boolean {
        val s = sport?.lowercase() ?: return false
        return "swim" in s || "schwimm" in s
    }

    /** Liest "1.85km", "1,85 km", "1850m" oder "1850 m" als Kilometer. */
    fun km(display: String?): Double? {
        val d = display?.trim()?.lowercase() ?: return null
        Regex("([\\d.,]+)\\s*km").find(d)?.let { return num(it.groupValues[1]) }
        Regex("([\\d.,]+)\\s*m\\b").find(d)?.let { m -> return num(m.groupValues[1])?.div(1000) }
        return null
    }

    private fun num(s: String): Double? {
        // „1,85“ oder „1.85“ als Dezimalzahl; „1.850“/„1,850“ mit drei Nachkommastellen als Tausender bei Metern ist selten – Server liefert Punkt als Dezimaltrenner
        return s.replace(",", ".").toDoubleOrNull()
    }

    /** Meter mit Tausender-Trennzeichen: „1.850 m“ (DE), „1,850 m“ (EN). */
    fun meters(km: Double): String = String.format(I18n.locale, "%,d m", Math.round(km * 1000))

    /** Kilometer wie bisher in der App: „6,2 km“, „42,2 km“, „180 km“. */
    fun kmText(km: Double, decimals: Int = if (km < 10) 2 else 1): String {
        val f = String.format(I18n.locale, "%.${decimals}f", km)
        val trimmed = if (f.contains(',') || f.contains('.')) f.trimEnd('0').trimEnd(',', '.') else f
        return "$trimmed km"
    }

    /** Distanz für eine Sportart: Schwimmen in Metern, sonst Kilometer. */
    fun dist(km: Double, sport: String?, decimals: Int = if (km < 10) 2 else 1): String =
        if (isSwim(sport)) meters(km) else kmText(km, decimals)

    /** Distanz-Text vom Server („1.85km“) für die Anzeige; null, wenn nichts Lesbares drinsteht. */
    fun display(raw: String?, sport: String?): String? {
        if (raw.isNullOrBlank()) return null
        val km = km(raw) ?: return raw
        return if (isSwim(sport)) meters(km) else I18n.decimal(raw).replace(Regex("(\\d)\\s*(km|m)$"), "$1 $2")
    }

    /** Große Zahl + Einheit für Teilen-Bilder: („1.850“, „m“) oder („42,2“, „km“). */
    fun bigUnit(km: Double, sport: String?): Pair<String, String> =
        if (isSwim(sport)) String.format(I18n.locale, "%,d", Math.round(km * 1000)) to "m"
        else String.format(I18n.locale, if (km >= 100) "%.0f" else if (km < 10) "%.2f" else "%.1f", km) to "km"
}
