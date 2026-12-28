package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Geplante Einheiten als Termine im Google Kalender: was atmeo eingetragen hat, bleibt gemerkt und lässt sich wieder entfernen. */
object CalendarPlan {
    /** [key] = Datum und Titel der Einheit, [id] = Termin bei Google (leer = nicht zurückgemeldet), [start] in Ortszeit. */
    class Entry(val key: String, val id: String, val title: String, val start: LocalDateTime, val minutes: Int) { val from get() = start.hour * 60 + start.minute }

    private const val KEY = "calendar_plan"
    private val state = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = state

    fun key(s: JSONObject) = "${s.optString("date").take(10)}|${s.optString("title")}"
    fun of(s: JSONObject): Entry? = key(s).let { k -> state.value.firstOrNull { it.key == k } }
    /** Stammt ein Termin von hier? Nach Kennung, sonst nach Titel und Beginn. */
    fun mine(id: String?, title: String, at: LocalDateTime) = state.value.any { e -> !id.isNullOrBlank() && id == e.id || e.title == title && e.start == at }

    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)) }
    /** Alte Einträge fallen nach zwei Monaten weg. */
    fun put(p: SharedPreferences, e: Entry, today: LocalDate = LocalDate.now()) = set(p, (state.value.filterNot { it.key == e.key } + e).filter { it.start.toLocalDate() >= today.minusMonths(2) })
    fun remove(p: SharedPreferences, key: String) = set(p, state.value.filterNot { it.key == key })
    private fun set(p: SharedPreferences, l: List<Entry>) { state.value = l; p.edit().putString(KEY, format(l)).apply() }

    fun format(l: List<Entry>): String = org.json.JSONArray(l.map { JSONObject().put("key", it.key).put("id", it.id).put("title", it.title).put("start", it.start.toString()).put("min", it.minutes) }).toString()
    fun parse(s: String?): List<Entry> = runCatching { org.json.JSONArray(s ?: return emptyList()) }.getOrNull().objects().mapNotNull { o ->
        runCatching { Entry(o.getString("key"), o.optString("id"), o.getString("title"), LocalDateTime.parse(o.getString("start")), o.getInt("min")) }.getOrNull() }

    private fun plain(s: String) = s.replace(Regex("""\s*\(\d+\s*(?:min|h)[^)]*\)\s*$"""), "").trim().lowercase()
    /** athletedata kann den Plan selbst in den Kalender schreiben. Uhrzeit, zu der [s] dort schon steht; null = nicht mit Uhrzeit eingetragen. */
    fun mirrored(events: JSONObject?, s: JSONObject): java.time.LocalTime? { val d = runCatching { LocalDate.parse(s.optString("date").take(10)) }.getOrNull() ?: return null
        return if (of(s) != null) null else DayCheck.events(events, d).firstOrNull { it.plan && plain(it.title) == plain(s.optString("title")) }?.start }

    /** Eingetragene Termine ab [today], deren Einheit nicht mehr so im Plan steht (verschoben oder gestrichen). [until] = so weit reicht der Plan. */
    fun orphans(list: List<Entry>, plan: List<JSONObject>, today: LocalDate, until: LocalDate): List<Entry> { val keys = plan.map(::key).toSet(); return if (plan.isEmpty()) emptyList() else list.filter { it.start.toLocalDate() in today..until && it.key !in keys }.sortedBy { it.start } }

    fun minutes(s: JSONObject) = s.optDouble("targetDurationMin").takeIf { !it.isNaN() && it > 0 }?.toInt()?.coerceIn(10, 900) ?: 45

    /** Eingabe für google_calendar_create_event; [start] = Minute des Tages. */
    fun args(s: JSONObject, start: Int, account: String? = null, zone: ZoneId = ZoneId.systemDefault()): JSONObject {
        val at = LocalDate.parse(s.optString("date").take(10)).atTime(start / 60, start % 60); fun iso(d: LocalDateTime) = d.atZone(zone).toOffsetDateTime().format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val text = listOf(s.optString("description").takeIf { it != "null" }.orEmpty().trim(), t("Eingetragen mit atmeo", "Added with atmeo")).filter { it.isNotEmpty() }.joinToString("\n\n")
        return JSONObject().put("summary", s.optString("title")).put("start_time", iso(at)).put("end_time", iso(at.plusMinutes(minutes(s).toLong()))).put("description", text).put("transparency", "opaque")
            .apply { if (account != null) put("account_email", account) }
    }

    /** Kennung des neuen Termins aus der Antwort; das Feld heißt je nach Antwort anders. */
    fun id(res: JSONObject?): String? {
        if (res == null) return null
        fun pick(o: JSONObject?): String? = listOf("id", "event_id", "eventId").firstNotNullOfOrNull { k -> o?.optString(k)?.takeIf { it.isNotBlank() && it != "null" } }
        return pick(res) ?: pick(res.optJSONObject("event")) ?: pick(res.optJSONObject("result")) ?: Regex("""\bid[:=]\s*"?([A-Za-z0-9_@.-]{5,})""", RegexOption.IGNORE_CASE).find(res.optString("text"))?.groupValues?.get(1)
    }

    /** Sucht den Termin in einer Antwort von google_calendar_get_events, falls beim Anlegen keine Kennung zurückkam. */
    fun find(events: JSONObject?, title: String, at: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): String? =
        DayCheck.events(events, at.toLocalDate(), zone).firstOrNull { it.title == title && it.start == at.toLocalTime() }?.id

    /** Bei mehreren Google-Konten das, in dem auch der Plan liegt. */
    fun account(events: JSONObject?): String? = events?.optJSONArray("accounts").objects().let { l -> (l.firstOrNull { it.optBoolean("planAccount") } ?: l.firstOrNull())?.optString("account_email")?.takeIf { it.isNotBlank() } }
}
