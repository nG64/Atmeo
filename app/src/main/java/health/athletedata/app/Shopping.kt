package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Einkaufsliste für die langen Einheiten der nächsten sieben Tage. Nur, was die App weiß. */
object Shopping {
    data class Item(val id: String, val title: String, val amount: String = "", val note: String = "", val own: Boolean = false)
    data class Session(val date: String, val title: String, val sport: String, val minutes: Double) {
        val carbs: Int get() { val (lo, hi) = TrainingFuel.target(sport, minutes); return (((lo + hi) / 2.0 * minutes / 60) / 10).roundToInt() * 10 }
    }
    data class List7(val sessions: List<Session>, val fuel: List<Item>, val kitchen: List<Item>) {
        val items get() = fuel + kitchen
        val carbs get() = sessions.sumOf { it.carbs }
    }

    /** Offene lange Einheiten ab heute, sieben Tage: ab 90 Minuten, Läufe ab 75. */
    fun sessions(plan: kotlin.collections.List<JSONObject>, today: LocalDate): kotlin.collections.List<Session> = plan.mapNotNull { s ->
        val date = s.optString("date")
        val sport = s.optString("sport"); val key = sport.lowercase()
        val min = s.optDouble("targetDurationMin").takeIf { !it.isNaN() } ?: return@mapNotNull null
        if (s.optString("status") != "planned" || date < today.toString() || date > today.plusDays(6).toString()) return@mapNotNull null
        if (listOf("rest", "strength", "swim", "mobil").any { it in key }) return@mapNotNull null
        if (min < if ("run" in key) 75 else 90) null else Session(date, s.optString("title"), sport, min)
    }.sortedBy { it.date }

    private fun key(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{Nd}]+"), " ").trim()

    private fun why(list: kotlin.collections.List<Session>, value: (Session) -> String) =
        list.joinToString(", ") { s -> "${s.title.ifBlank { s.sport }} ${value(s)}" }

    fun build(plan: kotlin.collections.List<JSONObject>, today: LocalDate, products: kotlin.collections.List<Fueling.Product>,
              often: kotlin.collections.List<String>, own: kotlin.collections.List<String>): List7 {
        val long = sessions(plan, today)
        val fuel = mutableListOf<Item>()
        if (long.isNotEmpty()) {
            val carb = products.firstOrNull { (it.carbsG ?: 0.0) > 0 }
            fuel += if (carb != null) {
                val per = carb.carbsG!!
                fun n(s: Session) = ceil(s.carbs / per).toInt()
                Item("fuel:carb", carb.name, t("${long.sumOf { n(it) }} Portionen", "${long.sumOf { n(it) }} servings"), why(long) { "${n(it)}" })
            } else Item("fuel:carb", t("Gels, Riegel oder Getränkepulver", "Gels, bars or drink mix"),
                "${long.sumOf { it.carbs }} g", t("Kohlenhydrate: ", "Carbs: ") + why(long) { "${it.carbs} g" })
            val salty = long.filter { it.minutes >= 90 }
            if (salty.isNotEmpty()) {
                val mg = (salty.sumOf { 450 * it.minutes / 60 } / 50).roundToInt() * 50
                val p = products.firstOrNull { (it.sodiumMg ?: 0.0) > 0 }
                fuel += if (p != null) {
                    val n = ceil(mg / p.sodiumMg!!).toInt()
                    Item("fuel:salt", p.name, t("$n Portionen", "$n servings"), t("rund $mg mg Natrium", "about $mg mg sodium"))
                } else Item("fuel:salt", t("Elektrolyte", "Electrolytes"), "$mg mg", t("Natrium, bei viel Schweiß mehr", "sodium, more if you sweat a lot"))
            }
        }
        val mine = own.map { Item("own:" + key(it), it, own = true) }
        val taken = mine.map { key(it.title) }.toSet()
        val kitchen = often.filter { key(it).isNotBlank() && key(it) !in taken }.distinctBy { key(it) }
            .map { Item("food:" + key(it), it, note = t("isst du oft", "you eat this often")) }
        return List7(long, fuel, kitchen + mine)
    }

    // ---------- Häkchen und eigene Einträge ----------

    /** Häkchen gelten für eine Kalenderwoche; in der neuen Woche ist alles wieder offen. */
    fun done(json: String?, today: LocalDate): Set<String> = runCatching {
        val o = JSONObject(json ?: "{}")
        if (o.optString("week") != Season.monday(today).toString()) emptySet() else o.optJSONArray("ids").strings().toSet()
    }.getOrDefault(emptySet())

    fun doneJson(ids: Set<String>, today: LocalDate): String = JSONObject().put("week", Season.monday(today).toString()).put("ids", JSONArray(ids.sorted())).toString()

    fun own(json: String?): kotlin.collections.List<String> = runCatching { JSONArray(json ?: "[]").strings() }.getOrDefault(emptyList())

    /** Neuer eigener Eintrag (höchstens 40 Zeichen, 30 Stück, nichts doppelt). */
    fun add(own: kotlin.collections.List<String>, text: String): kotlin.collections.List<String> {
        val v = text.trim().take(40)
        return if (key(v).isEmpty() || own.size >= 30 || own.any { key(it) == key(v) }) own else own + v
    }

    /** Text zum Teilen: nur das noch Offene. */
    fun text(list: List7, done: Set<String>): String {
        fun block(title: String, items: kotlin.collections.List<Item>) = items.filter { it.id !in done }.takeIf { it.isNotEmpty() }
            ?.let { open -> "$title\n" + open.joinToString("\n") { "• ${it.title}" + if (it.amount.isBlank()) "" else " – ${it.amount}" } }
        return listOfNotNull(t("Einkaufsliste", "Shopping list"), block(t("Fürs Training", "For training"), list.fuel), block(t("Für die Küche", "For the kitchen"), list.kitchen))
            .joinToString("\n\n")
    }
}
