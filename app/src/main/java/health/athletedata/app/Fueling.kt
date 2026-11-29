package health.athletedata.app

import kotlin.math.ceil
import kotlin.math.roundToInt

/** Richtwerte für Essen & Trinken bei langen Einheiten. */
object Fueling {
    data class Product(val name: String, val carbsG: Double?, val sodiumMg: Double?)
    data class Advice(val headline: String, val lines: List<String>)

    /** Eigene Verpflegung aus den Einstellungen: ein Kohlenhydrat-Produkt und ein Elektrolyt-Produkt. */
    data class Settings(val carbName: String = "", val carbG: String = "", val saltName: String = "", val saltMg: String = "", val sweatNa: String = "") {
        /** Natrium im Schweiß (mg/l) aus einem Labortest; null = Durchschnitt. */
        val sweatSodium: Double? get() = sweatNa.replace(',', '.').toDoubleOrNull()?.takeIf { it in 200.0..3000.0 }
        val products: List<Product> get() = listOfNotNull(
            carbG.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && carbName.isNotBlank() }?.let { Product(carbName.trim(), it, null) },
            saltMg.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && saltName.isNotBlank() }?.let { Product(saltName.trim(), null, it) },
        )
    }

    fun load(p: android.content.SharedPreferences) = Settings(
        p.getString("fuel_carb_name", "").orEmpty(), p.getString("fuel_carb_g", "").orEmpty(),
        p.getString("fuel_salt_name", "").orEmpty(), p.getString("fuel_salt_mg", "").orEmpty(),
        p.getString("fuel_sweat_na", "").orEmpty(),
    )

    fun save(p: android.content.SharedPreferences, s: Settings) = p.edit()
        .putString("fuel_carb_name", s.carbName).putString("fuel_carb_g", s.carbG)
        .putString("fuel_salt_name", s.saltName).putString("fuel_salt_mg", s.saltMg).putString("fuel_sweat_na", s.sweatNa).apply()

    private fun round10(v: Double) = ((v / 10).roundToInt() * 10)
    private fun hm(min: Double): String { val m = min.roundToInt(); return if (m < 60) "$m min" else "${m / 60}:${"%02d".format(m % 60)} h" }

    /** Empfehlung für eine geplante Einheit; null, wenn sie zu kurz ist oder Essen keinen Sinn ergibt. */
    fun advice(sport: String?, title: String?, durationMin: Double?, products: List<Product> = emptyList()): Advice? {
        val min = durationMin ?: return null
        val s = sport?.lowercase().orEmpty()
        val t = title?.lowercase().orEmpty()
        if (s.contains("strength") || s.contains("rest") || s.contains("mobil") || t.contains("mobilität")) return null
        if (s.contains("swim")) {
            return if (min >= 75) Advice(t("Vorher gut essen", "Eat well beforehand"),
                listOf(t("1–2 h vorher eine kohlenhydratreiche Mahlzeit, eine Flasche am Beckenrand.", "A carb-rich meal 1–2 h before, a bottle at the poolside."))) else null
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
            t("Kohlenhydrate: $lo–$hi g pro Stunde → ca. $totalCarbs g für ${hm(min)}", "Carbs: $lo–$hi g per hour → about $totalCarbs g for ${hm(min)}"),
            t("Trinken: $fLo–$fHi ml pro Stunde → ca. ${String.format(I18n.locale, "%.1f", (fLo + fHi) / 2.0 * h / 1000)} l", "Drink: $fLo–$fHi ml per hour → about ${String.format(I18n.locale, "%.1f", (fLo + fHi) / 2.0 * h / 1000)} l") +
                if (indoor) t(" (drinnen schwitzt man mehr)", " (you sweat more indoors)") else "",
        )
        if (min >= 90) lines += t("Salz: ca. 300–600 mg Natrium pro Stunde, bei viel Schweiß mehr", "Salt: about 300–600 mg sodium per hour, more if you sweat a lot")
        products.firstOrNull { it.carbsG != null }?.let { p ->
            val n = ceil(totalCarbs / p.carbsG!!).toInt()
            lines += t("≈ $n Portionen ${p.name} (je ${p.carbsG.roundToInt()} g)", "≈ $n servings of ${p.name} (${p.carbsG.roundToInt()} g each)")
        }
        products.firstOrNull { it.sodiumMg != null }?.let { p ->
            lines += t("1 Stick ${p.name} = ${p.sodiumMg!!.roundToInt()} mg Natrium", "1 serving of ${p.name} = ${p.sodiumMg!!.roundToInt()} mg sodium")
        }
        lines += t("Ab der ersten halben Stunde regelmäßig alle 15–20 min etwas nehmen.", "From the first half hour on, take something every 15–20 min.")
        return Advice(t("Ca. $totalCarbs g Kohlenhydrate · ${String.format(I18n.locale, "%.1f", (fLo + fHi) / 2.0 * h / 1000)} l", "About $totalCarbs g carbs · ${String.format(I18n.locale, "%.1f", (fLo + fHi) / 2.0 * h / 1000)} l"), lines)
    }
}
