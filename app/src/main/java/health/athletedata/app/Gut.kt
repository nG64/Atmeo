package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Was dein Magen verträgt: nach langen Einheiten festgehalten, wie viel Kohlenhydrate pro Stunde es waren, woraus sie kamen
 * und wie es dem Magen ging. Daraus folgt, was der Rennplan höchstens vorsieht.
 */
object Gut {
    private const val KEY = "gut_log"
    enum class Feel(val de: String, val en: String) { GOOD("Gut", "Good"), QUEASY("Flau", "Queasy"), BAD("Schlecht", "Bad"); val title get() = if (I18n.en) en else de }
    enum class Food(val de: String, val en: String) { GEL("Gel", "Gel"), DRINK("Iso-Getränk", "Sports drink"), BAR("Riegel", "Bar"), CHEWS("Gummis", "Chews"), COLA("Cola", "Cola"), BANANA("Banane", "Banana"), SOLID("Brot, Kuchen", "Bread, cake"), SALTY("Salziges", "Something salty");
        val title get() = if (I18n.en) en else de }
    /** [sport] = „ride“ oder „run“, [rate] = g Kohlenhydrate pro Stunde (null = unbekannt). */
    data class Entry(val id: String, val date: LocalDate, val sport: String, val minutes: Int, val rate: Int?, val foods: Set<Food>, val feel: Feel)

    /** Lang genug, dass Essen unterwegs eine Rolle spielt. */
    fun asks(sport: String?, minutes: Double?) = (sport == "ride" || sport == "run") && (minutes ?: 0.0) >= (if (sport == "run") 75 else 90)

    private val state = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = state
    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)) }
    fun put(p: SharedPreferences, e: Entry) = set(p, state.value.filterNot { it.id == e.id } + e)
    fun remove(p: SharedPreferences, id: String) = set(p, state.value.filterNot { it.id == id })
    private fun set(p: SharedPreferences, l: List<Entry>) { state.value = l.sortedByDescending { it.date }.take(200); p.edit().putString(KEY, format(state.value)).apply() }
    internal fun format(l: List<Entry>): String = JSONArray(l.map { e -> JSONObject().put("id", e.id).put("d", e.date.toString()).put("s", e.sport).put("m", e.minutes).put("f", e.feel.name).put("x", JSONArray(e.foods.map { it.name })).apply { e.rate?.let { put("r", it) } } }).toString()
    internal fun parse(s: String?): List<Entry> = runCatching { JSONArray(s ?: return emptyList()) }.getOrNull().objects().mapNotNull { o -> runCatching {
        Entry(o.getString("id"), LocalDate.parse(o.getString("d")), o.getString("s"), o.optInt("m"), if (o.has("r")) o.getInt("r").coerceIn(0, 200) else null, o.optJSONArray("x").strings().mapNotNull { n -> Food.entries.firstOrNull { it.name == n } }.toSet(), Feel.valueOf(o.getString("f"))) }.getOrNull() }.sortedByDescending { it.date }

    /** [good] = höchste Menge, die gut ging; [bad] = kleinste Menge, die Ärger gemacht hat (nur, wenn sie über [good] liegt). */
    class Summary(val sport: String, val count: Int, val good: Int?, val bad: Int?, /** Machten öfter Ärger als nicht. */ val avoid: List<Food>, /** Immer gut vertragen, mindestens zweimal. */ val trust: List<Food>) {
        /** Höchstens so viel sieht der Rennplan vor; null = keine Einschränkung bekannt. */
        val limit: Int? get() = bad?.let { b -> (good ?: ((b - 10) / 5 * 5)).coerceIn(30, 120) }
    }
    fun summary(l: List<Entry>, sport: String): Summary? {
        val e = l.filter { it.sport == sport }.sortedByDescending { it.date }.take(20); if (e.isEmpty()) return null
        val good = e.filter { it.feel == Feel.GOOD }.mapNotNull { it.rate }.maxOrNull()
        val bad = e.filter { it.feel != Feel.GOOD }.mapNotNull { it.rate }.filter { good == null || it > good }.minOrNull()
        val by = Food.entries.map { f -> f to e.filter { f in it.foods } }.filter { it.second.isNotEmpty() }
        return Summary(sport, e.size, good, bad, by.filter { (_, x) -> x.count { it.feel != Feel.GOOD } * 2 > x.size }.map { it.first }, by.filter { (_, x) -> x.size >= 2 && x.all { it.feel == Feel.GOOD } }.map { it.first })
    }

    /** Was das für die geplante Menge [rate] im Rennen heißt. */
    fun advice(s: Summary, rate: Int): String {
        val good = s.good; val bad = s.bad
        val head = when {
            bad != null && rate >= bad -> t("Ab $bad g pro Stunde hatte dein Magen zuletzt Ärger. Übe die Menge im Training oder plane weniger.", "From $bad g per hour your stomach has recently been in trouble. Practise that amount in training or plan less.")
            good == null -> t("Noch weißt du nicht, welche Menge du gut verträgst. Probier in langen Einheiten 40 bis 50 g pro Stunde.", "You don't know yet which amount you tolerate well. Try 40 to 50 g per hour in long sessions.")
            rate <= good -> t("$rate g pro Stunde hast du im Training schon gut vertragen.", "You've already tolerated $rate g per hour well in training.")
            else -> t("Gut ging bisher bis $good g pro Stunde, der Plan sieht $rate g vor. Steigere dich in langen Einheiten um etwa 10 g.", "So far up to $good g per hour went well, the plan calls for $rate g. Build up by about 10 g in long sessions.")
        }
        val avoid = s.avoid.takeIf { it.isNotEmpty() }?.let { f -> t(" Machte Ärger: ", " Caused trouble: ") + f.joinToString(", ") { it.title } + "." }.orEmpty()
        val trust = s.trust.takeIf { it.isNotEmpty() }?.let { f -> t(" Immer gut: ", " Always fine: ") + f.joinToString(", ") { it.title } + "." }.orEmpty()
        return head + trust + avoid
    }

    /** g pro Stunde aus dem Protokoll, auf 5 g gerundet. */
    fun rate(e: TrainingFuel.Eval?): Int? = e?.takeIf { it.items.isNotEmpty() && it.carbs > 0 }?.let { (it.carbsPerHour / 5).roundToInt() * 5 }
}
