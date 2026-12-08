package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Nur die Objekte einer Liste – Einträge anderer Art (Text, Zahl, null) werden übersprungen.
 * athletedata ändert gelegentlich das Format einer Antwort (z. B. Kalender als Textzeilen); dann bleibt eine Karte
 * leer, statt dass die App abstürzt.
 */
fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** Nur die Texte einer Liste. */
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { (opt(it) as? String) }

/** Zahlenpaar [a, b] aus einer Liste, sonst null. */
fun JSONArray?.range(): Pair<Double, Double>? {
    if (this == null || length() < 2) return null
    val a = optDouble(0); val b = optDouble(1)
    return if (a.isNaN() || b.isNaN()) null else a to b
}
