package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Schuhe, Kette und Rad: Kilometer zählen und rechtzeitig an Ersatz oder Wartung erinnern. Bleibt nur auf dem Gerät. */
object Gear {
    enum class Kind(val titleDe: String, val titleEn: String, /** Übliche Laufleistung als Vorschlag. */ val limit: Int, val sport: String) {
        SHOE("Laufschuhe", "Running shoes", 700, "run"), CHAIN("Kette", "Chain", 3000, "ride"), BIKE("Rad (Wartung)", "Bike (service)", 5000, "ride");
        val title get() = t(titleDe, titleEn)
    }

    /** [start] = Kilometer, die schon vor [from] darauf waren; [until] = nicht mehr im Einsatz seit. */
    data class Item(val id: String, val kind: Kind, val name: String, val start: Double, val limit: Int, val from: LocalDate, val until: LocalDate? = null) {
        fun active(d: LocalDate) = d >= from && (until == null || d < until)
    }
    /** Eine Fahrt oder ein Lauf, der zählt. */
    class Trip(val date: LocalDate, val sport: String, val km: Double)
    class Use(val item: Item, val km: Double, /** Kilometer pro Woche im Schnitt der letzten vier Wochen. */ val perWeek: Double, val trips: Int) {
        val part get() = if (item.limit > 0) km / item.limit else 0.0
        val left get() = item.limit - km
        /** Ab 90 % der Laufleistung erinnern. */
        val due get() = item.until == null && part >= 0.9
        val over get() = item.until == null && part >= 1.0
        /** So viele Wochen reicht es noch bei gleichem Training; null, wenn sich das nicht sagen lässt. */
        val weeks get() = if (left > 0 && perWeek >= 1) Math.round(left / perWeek).toInt() else null
    }

    fun trips(sessions: List<Progress.Session>): List<Trip> = sessions.mapNotNull { s ->
        val sport = WeekShareBuilder.sportKey(s.sport ?: return@mapNotNull null).takeIf { it == "run" || it == "ride" } ?: return@mapNotNull null
        Trip(runCatching { LocalDate.parse(s.date.take(10)) }.getOrNull() ?: return@mapNotNull null, sport, s.km?.takeIf { it > 0 } ?: return@mapNotNull null)
    }

    /** Sind mehrere Paare gleichzeitig im Einsatz, teilen sie sich jeden Lauf zu gleichen Teilen; Ketten und Räder ebenso. */
    fun use(items: List<Item>, trips: List<Trip>, today: LocalDate): List<Use> = items.map { i ->
        val mine = trips.filter { it.sport == i.kind.sport && i.active(it.date) }
        fun share(x: Trip) = x.km / items.count { it.kind == i.kind && it.active(x.date) }.coerceAtLeast(1)
        Use(i, i.start + mine.sumOf(::share), mine.filter { it.date > today.minusDays(28) }.sumOf(::share) / 4, mine.size)
    }

    /** Kilometerstand von Hand setzen: Die gezählten Fahrten bleiben, nur der Anfangsstand rückt nach. */
    fun corrected(u: Use, km: Double) = u.item.copy(start = u.item.start + km - u.km)

    fun hint(u: Use): String { val km = ShareReport.int(u.km); val n = u.item.name
        return if (u.over) when (u.item.kind) { Kind.SHOE -> t("$n: $km km, Zeit für neue Schuhe", "$n: $km km, time for new shoes"); Kind.CHAIN -> t("$n: $km km, Zeit für eine neue Kette", "$n: $km km, time for a new chain"); Kind.BIKE -> t("$n: $km km, Wartung fällig", "$n: $km km, service due") }
        else t("$n: noch ${ShareReport.int(u.left)}\u00a0km", "$n: ${ShareReport.int(u.left)}\u00a0km left") }

    private const val KEY = "gear_items"
    private val state = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = state
    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)) }
    fun save(p: SharedPreferences, i: Item) = set(p, if (state.value.any { it.id == i.id }) state.value.map { if (it.id == i.id) i else it } else state.value + i)
    fun remove(p: SharedPreferences, id: String) = set(p, state.value.filterNot { it.id == id })
    private fun set(p: SharedPreferences, l: List<Item>) { state.value = l; p.edit().putString(KEY, format(l)).apply() }

    fun format(l: List<Item>): String = JSONArray(l.map { i -> JSONObject().put("id", i.id).put("kind", i.kind.name).put("name", i.name).put("start", i.start).put("limit", i.limit).put("from", i.from.toString()).apply { i.until?.let { put("until", it.toString()) } } }).toString()
    fun parse(s: String?): List<Item> = runCatching { JSONArray(s ?: return emptyList()) }.getOrNull().objects().mapNotNull { o -> runCatching {
        Item(o.getString("id"), Kind.valueOf(o.getString("kind")), o.getString("name"), o.getDouble("start"), o.getInt("limit"), LocalDate.parse(o.getString("from")), o.optString("until").takeIf { it.isNotBlank() }?.let(LocalDate::parse)) }.getOrNull() }
}
