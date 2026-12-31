package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Sammlung der eigenen Strecken für das gemeinsame Bild „Alle Strecken“. Gespeichert wird jede Strecke nur ohne Anfang und Ende. */
object RouteBook {
    data class Item(val id: String, val source: String?, val date: LocalDate, val sport: String, val name: String, val km: Double, val seconds: Double, val up: Double, /** Rolle oder Laufband: zählt nur mit, wenn es eine Strecke gibt. */ val indoor: Boolean = false,
        /** Beginn in Sekunden, wenn die Quelle ihn nennt. */ val start: Long? = null)
    enum class Span { QUARTER, YEAR, TWELVE }

    data class State(val span: Span? = null, val items: List<Item> = emptyList(), /** Teilstücke je Einheit; leer = nichts zu zeichnen. */ val ways: Map<String, List<List<RouteShape.Point>>> = emptyMap(),
        /** Davon: Einheiten, zu denen es keine GPS-Aufzeichnung gibt. */ val none: Set<String> = emptySet(),
        val listing: Boolean = false, val error: String? = null, /** Bei so vielen Einheiten ging das Laden schief. */ val failed: Int = 0,
        /** Namen eigener Rennen nach Tag, für die Höhepunkte im Film. */ val races: Map<LocalDate, String> = emptyMap()) {
        val done get() = items.count { it.id in ways }
        val busy get() = listing || done + failed < items.size
        /** Mit GPS, aber ganz im ausgeblendeten Bereich um Start und Ziel. */
        val close get() = items.count { it.id !in none && ways[it.id]?.isEmpty() == true && !it.indoor }
        val missing get() = items.count { it.id in none && !it.indoor }
        /** Tag der ersten aufgezeichneten Einheit, wenn die meisten ohne GPS davor liegen. */
        val since: LocalDate? get() { val first = items.filter { it.id in ways && it.id !in none }.minOfOrNull { it.date } ?: return null; return first.takeIf { items.count { i -> i.id in none && !i.indoor && i.date < first } * 2 > missing } }
        fun with(id: String, w: Way) = copy(ways = ways + (id to w.parts), none = if (w.recorded) none - id else none + id)
    }

    /** Eine gespeicherte Strecke ohne Anfang und Ende. [recorded] = false: Zu der Einheit gibt es keine GPS-Aufzeichnung. */
    data class Way(val parts: List<List<RouteShape.Point>>, val recorded: Boolean = true)

    fun range(span: Span, today: LocalDate): Pair<LocalDate, LocalDate> = when (span) {
        Span.QUARTER -> today.minusMonths(3).plusDays(1) to today
        // Im Januar ist „dieses Jahr“ noch leer: dann zählt das alte Jahr
        Span.YEAR -> year(today).let { y -> LocalDate.of(y, 1, 1) to minOf(today, LocalDate.of(y, 12, 31)) }
        Span.TWELVE -> today.minusYears(1).plusDays(1) to today
    }
    fun year(today: LocalDate) = if (today.monthValue == 1) today.year - 1 else today.year

    /** Lange Zeiträume in Stücken abfragen, weil eine Antwort höchstens 500 Einheiten enthält. */
    fun chunks(from: LocalDate, to: LocalDate): List<Pair<LocalDate, LocalDate>> = generateSequence(to) { it.minusMonths(3) }.takeWhile { it >= from }
        .map { end -> maxOf(from, end.minusMonths(3).plusDays(1)) to end }.toList()

    fun items(list: JSONObject?, /** Auch Rolle und Laufband. */ inside: Boolean = false): List<Item> = list?.optJSONArray("activities").objects().mapNotNull { o ->
        val sport = (if (inside) GarminRow.sport(o) else GarminRow.outdoor(o)) ?: return@mapNotNull null; val id = GarminRow.id(o) ?: return@mapNotNull null
        val d = runCatching { LocalDate.parse(o.optString("local_date").take(10)) }.getOrNull() ?: return@mapNotNull null
        fun n(k: String) = o.optDouble(k).takeIf { !it.isNaN() } ?: 0.0
        val km = n("distanceInMeters") / 1000; if (km < 2) return@mapNotNull null
        Item(id, "garmin", d, sport, GarminRow.name(o), km, n("durationInSeconds"), n("totalElevationGainInMeters"), GarminRow.inside(o), n("startTimeInSeconds").toLong().takeIf { it > 0 })
    }.distinctBy { it.id }.sortedByDescending { it.date }

    /** Apps für die Rolle, die ihre Einheiten nicht über Garmin weitergeben. */
    val APPS = listOf("rouvy", "zwift")
    /** Einheiten aus terra_get_activities, ohne die, die schon in [known] stehen (dieselbe Fahrt kam auch über Garmin). */
    fun ofApp(list: JSONObject?, app: String, known: List<Item>): List<Item> = list?.optJSONArray("activities").objects().mapNotNull { o ->
        val sport = WeekShareBuilder.sportKey(o.optString("sportType")).takeIf { it == "ride" || it == "run" } ?: return@mapNotNull null
        val id = o.optString("sourceActivityId").ifBlank { return@mapNotNull null }; val d = runCatching { LocalDate.parse(o.optString("date").take(10)) }.getOrNull() ?: return@mapNotNull null
        fun n(k: String) = o.optDouble(k).takeIf { !it.isNaN() } ?: 0.0
        val km = n("distanceMeters") / 1000
        if (km < 2 || known.any { it.id == id || it.date == d && it.sport == sport && kotlin.math.abs(it.km - km) < 0.03 * km }) null else Item(id, app, d, sport, o.optString("name"), km, n("durationSec"), n("elevationGainM"), true, n("startTimeSec").toLong().takeIf { it > 0 })
    }.distinctBy { it.id }

    /** Ohne Garmin: Tage mit Fahrten oder Läufen aus der allgemeinen Einheiten-Liste; Kennungen kommen dann je Tag. */
    fun days(sessions: JSONObject?): List<LocalDate> = sessions?.optJSONArray("sessions").objects().filter { o ->
        WeekShareBuilder.sportKey(o.optString("sport")).let { it == "ride" || it == "run" } && (Units.km(o.optString("distance")) ?: 0.0) >= 2
    }.mapNotNull { runCatching { LocalDate.parse(it.optString("date").take(10)) }.getOrNull() }.distinct()

    /** Fahrten und Läufe eines Tages aus get_activity_detail. */
    fun ofDay(day: JSONObject, date: LocalDate, /** Auch Rolle und Laufband. */ inside: Boolean = false): List<Item> {
        fun item(id: String, source: String, sport: String, name: String, km: Double?, sec: Double?, up: Double): Item? {
            val k = WeekShareBuilder.sportKey(sport).takeIf { it == "ride" || it == "run" }
            val virtual = sport.lowercase().startsWith("virtual")
            return if (k == null || id.isBlank() || km == null || km < 2 || virtual && !inside) null else Item(id, source.ifBlank { null }, date, k, name, km, sec ?: (km * 180), up,
                virtual || source in APPS || GarminRow.inside(JSONObject().put("activityName", name)))
        }
        val a = day.optJSONObject("activity")
        val main = a?.let { item(it.optString("sourceActivityId"), it.optString("source"), it.optString("sportType"), it.optString("name"), it.optDouble("distanceMeters").takeIf { m -> !m.isNaN() }?.div(1000), Units.seconds(it),
            it.optDouble("elevationGainM").takeIf { m -> !m.isNaN() } ?: 0.0) }
        return listOfNotNull(main) + day.optJSONArray("other_activities_on_date").objects().mapNotNull { o ->
            item(o.optString("source_activity_id"), o.optString("source"), o.optString("sport_type"), o.optString("name"), Units.km(o.optString("distance_display")), null, 0.0) }
    }

    fun key(id: String) = "way_$id"
    /** Grobe Abtastung reicht: Im gemeinsamen Bild ist jede Strecke nur wenige Zentimeter groß. */
    fun sampleSeconds(sec: Double) = (sec / 180).toInt().coerceIn(4, 120)

    /**
     * Antwort von get_activity_stream. null = gerade nicht zu bekommen, später noch einmal versuchen. Nur eindeutige Antworten zählen
     * als „ohne GPS“, sonst bliebe eine Einheit nach einer Störung für immer aus dem Bild.
     */
    fun way(o: JSONObject, id: String): Way? = when {
        o.optJSONObject("stream")?.optJSONArray("samples") != null -> RouteShape.parse(o).let { p -> if (p.size < 3) Way(emptyList(), false) else Way(cut(p, id)) }
        o.optString("status") in setOf("no_stream", "no_data") -> Way(emptyList(), false)
        else -> null
    }

    fun toJson(w: Way): JSONObject = JSONObject().put("gps", w.recorded).put("w", JSONArray(w.parts.map { p ->
        p.joinToString(";") { "%.5f,%.5f".format(java.util.Locale.ROOT, it.lat, it.lng) } }))
    /** Leere Strecken aus der Zeit vor 3.50.1 („gps“ fehlt) können von einer Störung stammen: null, also neu laden. */
    fun parse(o: JSONObject?): Way? {
        val a = o?.optJSONArray("w") ?: return null
        val parts = (0 until a.length()).map { i -> a.optString(i).split(";").mapNotNull { p -> val (x, y) = p.split(",").takeIf { it.size == 2 } ?: return@mapNotNull null
            RouteShape.Point(x.toDoubleOrNull() ?: return@mapNotNull null, y.toDoubleOrNull() ?: return@mapNotNull null) } }.filter { it.size > 1 }
        return if (parts.isEmpty() && !o.has("gps")) null else Way(parts, o.optBoolean("gps", true))
    }

    /** Anfang und Ende weg, je Einheit unterschiedlich weit (siehe [RouteSet.hideHome]). */
    fun cut(points: List<RouteShape.Point>, id: String) = RouteSet.hideHome(points, id.hashCode())

    fun sports(s: State) = listOf("ride", "run").filter { k -> s.items.any { it.sport == k && !s.ways[it.id].isNullOrEmpty() } }

    /** Bild aus allen bisher geladenen Strecken; [sport] null = Rad und Laufen zusammen. null, solange nichts da ist. */
    fun set(s: State, sport: String?, today: LocalDate, hidden: (Item) -> Boolean = { false }): RouteSet? {
        val span = s.span ?: return null
        val list = s.items.filter { !s.ways[it.id].isNullOrEmpty() && (sport == null || it.sport == sport) && !hidden(it) }
        if (list.isEmpty()) return null
        // Gezeichnet werden nur Einheiten mit Strecke, gezählt auch alle übrigen draußen: sonst stünde im Jahresbild ein Bruchteil der Kilometer
        val every = s.items.filter { (sport == null || it.sport == sport) && !hidden(it) && (!it.indoor || !s.ways[it.id].isNullOrEmpty()) }
        val by = listOf("ride", "run").map { k -> k to every.count { it.sport == k } }.filter { it.second > 0 }
        fun unit(k: String, n: Int) = if (k == "ride") (if (n == 1) t("Fahrt", "ride") else t("Fahrten", "rides")) else (if (n == 1) t("Lauf", "run") else t("Läufe", "runs"))
        val up = every.sumOf { it.up }; val far = every.maxOf { it.km }
        val stats = by.map { (k, n) -> ShareReport.Stat(Share.sportNames[k] ?: k, "$n", unit(k, n)) } +
            listOfNotNull(up.takeIf { it >= 50 }?.let { ShareReport.Stat(t("Anstieg", "Ascent"), ShareReport.int(it), "m") }, ShareReport.Stat(t("Längste", "Longest"), ShareReport.int(far), "km"))
        val (from, to) = range(span, today)
        fun month(d: LocalDate) = d.format(java.time.format.DateTimeFormatter.ofPattern("MMM", I18n.locale)).trimEnd('.')
        val title = when (span) {
            Span.YEAR -> t("Mein Jahr auf der Straße", "My year on the road")
            Span.TWELVE -> t("Zwölf Monate unterwegs", "Twelve months on the move")
            Span.QUARTER -> t("Drei Monate unterwegs", "Three months on the move")
        }
        val a = from
        val period = if (span == Span.YEAR) "${from.year}" else if (a.year == to.year) (if (a.month == to.month) "" else "${month(a)} – ") + "${month(to)} ${to.year}" else "${month(a)} ${a.year} – ${month(to)} ${to.year}"
        val all = list.flatMap { i -> s.ways.getValue(i.id).map { i.sport to it } }; val frame = RouteSet.frame(all.map { it.second })
        val rank = list.sortedBy { it.date }.withIndex().associate { (n, i) -> i.id to n }
        fun leg(i: Item) = YearFilm.Leg(i.date, i.sport, i.km, i.seconds / 60, i.up, s.ways[i.id]?.maxByOrNull { it.size }.orEmpty())
        val drawn = list.map { it.id }.toSet(); val others = every.filter { it.id !in drawn }
        val film = if (list.size < YearFilm.LEAST) null else YearFilm.Year(if (span == Span.YEAR) "${from.year}" else period, list.map(::leg), s.races, if (span == Span.YEAR) t("Mein Jahr im Sport", "My year in sport") else title, others.map(::leg), firsts = span == Span.YEAR,
            name = if (span == Span.QUARTER) t("Streckenfilm", "Route film") else t("Jahresfilm", "Year film"))
        return RouteSet(by.first().first, title, period, every.sumOf { it.km }, all, stats, sports(s).filter { k -> list.any { it.sport == k } }.let { if (it.size > 1) it else emptyList() }, list.count { i -> frame != null && s.ways.getValue(i.id).none(frame::sees) },
            order = list.flatMap { i -> s.ways.getValue(i.id).map { rank.getValue(i.id) } }, legs = list.sortedBy { it.date }.map { it.date to it.km }, year = film)
    }
}
