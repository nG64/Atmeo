package health.athletedata.app

import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Richtwerte für Essen & Trinken bei langen Einheiten. */
object Fueling {
    data class Product(val name: String, val carbsG: Double?, val sodiumMg: Double?)
    data class Advice(val headline: String, val lines: List<String>)

    /** Produkte aus dem Ernährungs-Gedächtnis (z. B. „ESN Cyclic Dextrin … 58 g carbohydrate“). */
    fun products(context: JSONObject?): List<Product> {
        val files = context?.optJSONObject("memory")?.optJSONArray("files") ?: return emptyList()
        val text = (0 until files.length()).map { files.getJSONObject(it) }
            .firstOrNull { it.optString("slug") == "nutrition" }?.optString("content") ?: return emptyList()
        val out = mutableListOf<Product>()
        if (text.contains("Cyclic Dextrin", true)) {
            val g = Regex("(\\d+)\\s*g carbohydrate").find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 58.0
            out += Product("ESN Cyclic Dextrin", g, null)
        }
        if (text.contains("Hydration Helper", true)) {
            val mg = Regex("(\\d+)\\s*mg sodium").find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 115.0
            out += Product("Hydration Helper", null, mg)
        }
        return out
    }

    private fun round10(v: Double) = ((v / 10).roundToInt() * 10)
    private fun hm(min: Double): String { val m = min.roundToInt(); return if (m < 60) "$m min" else "${m / 60}:${"%02d".format(m % 60)} h" }

    /** Empfehlung für eine geplante Einheit; null, wenn sie zu kurz ist oder Essen keinen Sinn ergibt. */
    fun advice(sport: String?, title: String?, durationMin: Double?, products: List<Product> = emptyList()): Advice? {
        val min = durationMin ?: return null
        val s = sport?.lowercase().orEmpty()
        val t = title?.lowercase().orEmpty()
        if (s.contains("strength") || s.contains("rest") || s.contains("mobil") || t.contains("mobilität")) return null
        if (s.contains("swim")) {
            return if (min >= 75) Advice("Vorher gut essen",
                listOf("1–2 h vorher eine kohlenhydratreiche Mahlzeit, eine Flasche am Beckenrand.")) else null
        }
        if (min < 75) return null
        val h = min / 60
        val run = s.contains("run")
        val (lo, hi) = when {
            min < 120 -> 30 to 60
            run -> 50 to 70
            else -> 60 to 90
        }
        val indoor = t.contains("indoor") || t.contains("rolle") || t.contains("rouvy") || t.contains("zwift")
        val (fLo, fHi) = if (indoor) 750 to 1000 else 500 to 750
        val totalCarbs = round10((lo + hi) / 2.0 * h)
        val lines = mutableListOf(
            "Kohlenhydrate: $lo–$hi g pro Stunde → ca. $totalCarbs g für ${hm(min)}",
            "Trinken: $fLo–$fHi ml pro Stunde → ca. ${String.format(java.util.Locale.GERMANY, "%.1f", (fLo + fHi) / 2.0 * h / 1000)} l" +
                if (indoor) " (drinnen schwitzt man mehr)" else "",
        )
        if (min >= 90) lines += "Salz: ca. 300–600 mg Natrium pro Stunde, bei viel Schweiß mehr"
        products.firstOrNull { it.carbsG != null }?.let { p ->
            val n = ceil(totalCarbs / p.carbsG!!).toInt()
            lines += "≈ $n Portionen ${p.name} (je ${p.carbsG.roundToInt()} g)"
        }
        products.firstOrNull { it.sodiumMg != null }?.let { p ->
            lines += "1 Stick ${p.name} = ${p.sodiumMg!!.roundToInt()} mg Natrium"
        }
        lines += "Ab der ersten halben Stunde regelmäßig alle 15–20 min etwas nehmen."
        return Advice("Ca. $totalCarbs g Kohlenhydrate · ${String.format(java.util.Locale.GERMANY, "%.1f", (fLo + fHi) / 2.0 * h / 1000)} l", lines)
    }
}
