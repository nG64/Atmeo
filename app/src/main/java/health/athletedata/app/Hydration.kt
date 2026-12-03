package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Trinken: Tagesziel aus Grundbedarf, Training (erledigt + geplant), Temperatur und eigenen Schweißtests.
 * Einträge bleiben auf dem Handy (athletedata hat kein Trinkprotokoll).
 */
object Hydration {
    data class Size(val key: String, val emoji: String, val de: String, val en: String, val ml: Int) {
        val name: String get() = t(de, en)
    }

    val sizes = listOf(
        Size("cup", "☕", "Tasse", "Cup", 150),
        Size("glass", "🥛", "Glas", "Glass", 200),
        Size("mug", "🥤", "Becher", "Tumbler", 300),
        Size("bottle", "🍶", "Flasche", "Bottle", 500),
        Size("bike", "🚴", "Radflasche", "Bike bottle", 750),
        Size("big", "🧴", "Groß", "Large", 1000),
    )

    data class Entry(val date: String, val at: Long, val ml: Int, val name: String)

    fun loadEntries(p: SharedPreferences): List<Entry> = runCatching {
        JSONArray(p.getString("drinks", "[]")).let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map { Entry(it.optString("d"), it.optLong("t"), it.optInt("ml"), it.optString("n")) }
        }
    }.getOrDefault(emptyList())

    /** Speichert; Einträge älter als 14 Tage fallen weg. */
    fun saveEntries(p: SharedPreferences, list: List<Entry>, today: LocalDate = LocalDate.now()) {
        val keep = today.minusDays(14).toString()
        p.edit().putString("drinks", JSONArray().apply {
            list.filter { it.date >= keep }.forEach { put(JSONObject().put("d", it.date).put("t", it.at).put("ml", it.ml).put("n", it.name)) }
        }.toString()).apply()
    }

    /** Eigene Größen (z. B. „Lieblingsflasche 650 ml“). */
    fun loadCustom(p: SharedPreferences): List<Size> = runCatching {
        JSONArray(p.getString("drink_sizes", "[]")).let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map { Size("c_" + it.optString("n"), "⭐", it.optString("n"), it.optString("n"), it.optInt("ml")) }
        }
    }.getOrDefault(emptyList())

    fun saveCustom(p: SharedPreferences, list: List<Size>) =
        p.edit().putString("drink_sizes", JSONArray().apply { list.forEach { put(JSONObject().put("n", it.de).put("ml", it.ml)) } }.toString()).apply()

    data class Goal(val ml: Int, val baseMl: Int, val trainingMl: Int, val reason: String)

    /**
     * Grundbedarf 35 ml pro kg (ohne Gewicht 2,5 l), dazu Schweißverlust im Training:
     * pro Stunde aus Temperatur, mit persönlichem Faktor aus Schweißtests; etwa 80 % davon nachtrinken.
     */
    fun goal(weightKg: Double?, trainingMin: Double, tempC: Double?, personalFactor: Double? = null): Goal {
        val base = ((weightKg?.let { it * 35 } ?: 2500.0) / 50).roundToInt() * 50
        val temp = tempC ?: 18.0
        val perHour = (0.6 + max(0.0, temp - 15) * 0.03).coerceIn(0.5, 1.4) * (personalFactor ?: 1.0)
        val train = ((trainingMin / 60 * perHour * 0.8 * 1000) / 50).roundToInt() * 50
        val reason = listOfNotNull(
            weightKg?.let { t("35 ml pro kg", "35 ml per kg") } ?: t("Grundbedarf 2,5 l", "base 2.5 l"),
            if (trainingMin > 0) t("Training ${trainingMin.roundToInt()} min", "training ${trainingMin.roundToInt()} min") else null,
            tempC?.let { "${it.roundToInt()} °C" },
            if (personalFactor != null) t("eigener Schweißtest", "your sweat test") else null,
        ).joinToString(" · ")
        return Goal(base + train, base, train, reason)
    }

    /** Tipp für die Einheit: wie viel pro Stunde. */
    fun sessionTip(trainingMin: Double, tempC: Double?, personalFactor: Double? = null): String? {
        if (trainingMin < 45) return null
        val perHour = (0.6 + max(0.0, (tempC ?: 18.0) - 15) * 0.03).coerceIn(0.5, 1.4) * (personalFactor ?: 1.0)
        val l = String.format(I18n.locale, "%.1f", (perHour * 0.8).coerceIn(0.4, 1.0))
        return t("Für die Einheit etwa $l l pro Stunde einplanen, danach mit etwas Salz auffüllen.",
            "Plan about $l l per hour for the session, then top up with a little salt afterwards.")
    }

    fun today(entries: List<Entry>, today: LocalDate = LocalDate.now()) = entries.filter { it.date == today.toString() }

    fun litres(ml: Int): String = String.format(I18n.locale, "%.1f", ml / 1000.0)
}
