package health.athletedata.app

import java.time.LocalDate
import java.time.LocalTime

/** Versteht einen gesprochenen Satz: Befinden, Wasser/Tee und Essen. Nährwerte nur aus bekannten Speisen. */
object Spoken {
    data class Drink(val ml: Int, val name: String)
    /** [known] = passende bekannte Speise (eine Portion), [count] = Anzahl Portionen. */
    data class Food(val name: String, val count: Double, val known: Nutrition.Favorite?) {
        val total: Nutrition.Favorite? get() = known?.let {
            if (count == 1.0) it else Nutrition.Favorite("${amount(count)} × ${it.name}", it.kcal * count, it.protein * count, it.carbs * count, it.fat * count)
        }
    }
    data class Result(val meal: String, val foods: List<Food>, val drinks: List<Drink>, val notes: List<Notes.Note>) {
        val empty get() = foods.isEmpty() && drinks.isEmpty() && notes.isEmpty()
    }

    fun amount(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(I18n.locale, "%.1f", v)

    fun mealName(m: String) = when (m) { "breakfast" -> t("Frühstück", "Breakfast"); "lunch" -> t("Mittagessen", "Lunch"); "dinner" -> t("Abendessen", "Dinner"); else -> "Snack" }

    private fun has(s: String, pattern: String) = Regex(pattern).containsMatchIn(s)

    private val areaWords = listOf("Achillessehne" to "achilles", "Wade" to "\\bwaden?\\b|\\bcal(f|ves)\\b", "Knie" to "\\bknie\\b|\\bknees?\\b",
        "Schienbein" to "schienbein|\\bshins?\\b", "Fuß" to "\\bfu(ß|ss)\\b|\\bfüße\\b|\\bfoot\\b|\\bfeet\\b", "Hüfte" to "hüfte|\\bhips?\\b",
        "Oberschenkel" to "oberschenkel|\\bthighs?\\b", "Rücken" to "rücken|\\bback\\b", "Nacken" to "nacken|\\bneck\\b", "Schulter" to "schultern?\\b|\\bshoulders?\\b")
    private const val PAIN = "zwick|\\bweh\\b|schmerz|\\bzieht\\b|\\bhurts?\\b|\\bsore\\b|\\bpain|niggl|\\bache|\\btut\\b"
    private const val ILL = "\\bkrank\\b|erkält|fieber|halsschmerz|halsweh|\\bsick\\b|\\bi'?m ill\\b|\\bfever\\b|sore throat|have a cold"
    private const val TIRED = "\\bmüde\\b|schlapp|erschöpft|\\btired\\b|exhausted"
    private const val NEGATED = "\\bkeine?n?\\b|\\bnicht\\b|\\bno\\b|\\bnot\\b"

    private fun severity(s: String) = when {
        has(s, "bisschen|leicht|\\bwenig\\b|\\betwas\\b|slight|a bit|a little|mild") -> 2
        has(s, "stark|heftig|\\bsehr\\b|richtig|schlimm|severe|badly|\\bvery\\b|really") -> 4
        else -> 3
    }

    private val numbers = mapOf("ein" to 1.0, "eine" to 1.0, "einen" to 1.0, "einem" to 1.0, "einer" to 1.0, "zwei" to 2.0, "drei" to 3.0, "vier" to 4.0, "fünf" to 5.0,
        "sechs" to 6.0, "sieben" to 7.0, "acht" to 8.0, "halbe" to 0.5, "halben" to 0.5, "halber" to 0.5, "halbes" to 0.5,
        "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0, "six" to 6.0, "half" to 0.5)

    /** Füllwörter am Anfang eines Satzteils. */
    private val filler = Regex("^(ich|habe|hab|hatte|heute|gerade|eben|noch|dann|außerdem|dazu|auch|gab|es|gegessen|getrunken|und|and|also|i|had|ate|drank|just|today|then|" +
        "(zum|am|beim|for|at) (frühstück|mittag|mittagessen|abend|abendessen|snack|breakfast|lunch|dinner)|frühstück|mittags?|mittagessen|abends|abendessen|morgens|zwischendurch|breakfast|lunch|dinner|snack)(?![\\p{L}])[\\s:]*")
    private val tail = Regex("\\s*(?<![\\p{L}])(gegessen|getrunken|gehabt|gefrühstückt|zum frühstück|zum mittag(essen)?|zum abend(essen)?|for breakfast|for lunch|for dinner)$")

    private fun clean(s: String): String {
        var v = s.trim()
        while (true) { val n = v.replace(filler, "").replace(tail, "").trim(); if (n == v) return v; v = n }
    }

    /** Wörter auf einen Stamm gebracht, damit „Äpfel“ den „Apfel“ und „Bananen“ die „Banane“ findet. */
    private fun stem(s: String): List<String> = s.lowercase().replace('ä', 'a').replace('ö', 'o').replace('ü', 'u')
        .split(Regex("[^\\p{L}\\p{Nd}]+")).filter { it.isNotEmpty() }.map { w -> if (w.length > 3) w.replace(Regex("(en|n|e|s)$"), "") else w }

    private fun drink(s: String): Drink? {
        val what = Regex("(?<![\\p{L}])(wasser|mineralwasser|sprudel|water|tee|tea)$").find(s)?.value ?: return null
        val rest = s.removeSuffix(what).trim()
        val name = if (what == "tee" || what == "tea") t("Tee", "Tea") else t("Wasser", "Water")
        Regex("^(\\d+(?:[.,]\\d+)?)\\s*(ml|milliliter|l|liter|litre)s?$").find(rest)?.let { m ->
            val v = m.groupValues[1].replace(',', '.').toDouble() * if (m.groupValues[2].startsWith("m")) 1.0 else 1000.0
            return v.toInt().takeIf { it in 50..3000 }?.let { Drink(it, name) }
        }
        val words = rest.split(' ').filter { it.isNotEmpty() && it !in listOf("of", "großes", "große", "kleines") }
        val n = words.firstOrNull()?.let { numbers[it] ?: it.toIntOrNull()?.toDouble() }
        val vessel = words.drop(if (n != null) 1 else 0).joinToString(" ")
        val ml = when {
            vessel.isEmpty() || vessel.startsWith("gl") -> 200
            vessel.startsWith("tasse") || vessel.startsWith("cup") -> 150
            vessel.startsWith("becher") || vessel.startsWith("mug") -> 300
            vessel.startsWith("flasche") || vessel.startsWith("bottle") -> 500
            vessel.startsWith("radflasche") -> 750
            vessel.startsWith("liter") || vessel.startsWith("litre") -> 1000
            else -> return null
        }
        return (ml * (n ?: 1.0)).toInt().takeIf { it in 50..3000 }?.let { Drink(it, name) }
    }

    private fun food(s: String, known: List<Nutrition.Favorite>): Food {
        fun match(v: String) = stem(v).let { st -> known.firstOrNull { stem(it.name) == st } }
        match(s)?.let { return Food(it.name, 1.0, it) }
        val first = s.substringBefore(' '); val rest = s.substringAfter(' ', "").trim()
        val n = numbers[first] ?: first.removeSuffix("x").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 12 }
        // „200 g Reis“ ist eine Menge, keine Anzahl Portionen
        if (n != null && rest.isNotEmpty() && !has(rest, "^(g|gramm|ml)\\b")) {
            val name = rest.removePrefix("x ").removePrefix("mal ")
            val k = match(name)
            return Food(k?.name ?: name.replaceFirstChar { it.uppercase() }, n, k)
        }
        return Food(s.replaceFirstChar { it.uppercase() }, 1.0, null)
    }

    private fun meal(low: String, time: LocalTime) = when {
        has(low, "frühstück|breakfast") -> "breakfast"
        has(low, "mittag|lunch") -> "lunch"
        has(low, "abendessen|abendbrot|\\babends\\b|zum abend|dinner") -> "dinner"
        has(low, "snack|zwischendurch") -> "snack"
        else -> Nutrition.mealFor(time)
    }

    fun parse(text: String, known: List<Nutrition.Favorite>, today: LocalDate, time: LocalTime, id: Long = System.currentTimeMillis()): Result {
        var low = text.lowercase().replace('„', ' ').replace('“', ' ')
        // Bekannte Speisen mit „und“ oder Komma im Namen dürfen nicht zerschnitten werden
        val kept = known.filter { has(it.name.lowercase(), " und | and |,") }.sortedByDescending { it.name.length }
        kept.forEachIndexed { i, f -> low = low.replace(f.name.lowercase(), "§$i§") }
        val parts = low.split(Regex("(?<!\\d),|,(?!\\d)|[;!?]|\\.(?!\\d)|(?<![\\p{L}])(und|and|sowie)(?![\\p{L}])"))
            .map { p -> kept.foldIndexed(p) { i, acc, f -> acc.replace("§$i§", f.name.lowercase()) }.trim() }.filter { it.isNotEmpty() }

        val foods = mutableListOf<Food>(); val drinks = mutableListOf<Drink>(); val notes = mutableListOf<Notes.Note>()
        var open = ""   // Körperstellen ohne eigenes „tut weh“ gehören zum nächsten Satzteil („Knie und Wade tun weh“)
        fun note(kind: Notes.Kind, area: String?, sev: Int, words: String, side: String = "") {
            notes += Notes.Note("${id + notes.size}", today.toString(), kind, area, sev, words, side = side)
        }
        parts.forEach { raw ->
            val part = "$open $raw".trim()
            val areas = areaWords.filter { has(part, it.second) }.map { it.first }
            val pain = has(part, PAIN); val ill = has(part, ILL); val tired = has(part, TIRED)
            val words = part.replaceFirstChar { it.uppercase() }.take(200)
            if ((pain || ill || tired) && has(part, NEGATED)) { open = ""; return@forEach }
            if (ill) note(Notes.Kind.ILL, null, severity(part), words)
            if (tired) note(Notes.Kind.TIRED, null, severity(part), words)
            if (pain && !ill) {
                val side = when { has(part, "\\blink(s|e|en|er|es)?\\b|\\bleft\\b") -> "L"; has(part, "\\brecht(s|e|en|er|es)?\\b|\\bright\\b") -> "R"; else -> "" }
                areas.ifEmpty { listOf("Sonstiges") }.forEach { a -> note(Notes.Kind.PAIN, a, severity(part), words, if (Notes.paired(a)) side else "") }
            }
            if (pain || ill || tired) { open = ""; return@forEach }
            if (areas.isNotEmpty() && part.split(' ').size <= 3) { open = part; return@forEach }
            open = ""
            val c = clean(raw)
            if (c.length < 2) return@forEach
            drink(c)?.let { drinks += it } ?: run { foods += food(c, known) }
        }
        return Result(meal(text.lowercase(), time), foods, drinks, notes)
    }
}
