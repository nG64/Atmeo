package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Zustand und Abläufe zu: Anstiege, eigene Abschnitte, Reifendruck, Wind auf der Runde, Testtag. */
class RideKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {

    // ---------- Verlauf je Einheit (nur einmal geladen) ----------

    class Track(val ride: RideStream.Data?, val fixes: List<Segments.Fix>) { val points = fixes.map { it.at } }

    private val _tracks = MutableStateFlow<Map<String, Track>>(emptyMap())
    val tracks: StateFlow<Map<String, Track>> = _tracks.asStateFlow()

    internal fun put(id: String, stream: JSONObject): Track = Track(RideStream.parse(stream), Segments.fixes(stream)).also { tr -> _tracks.update { it + (id to tr) } }

    /** null, wenn gerade nicht zu bekommen. */
    suspend fun track(id: String, source: String?, seconds: Double?): Track? = _tracks.value[id] ?: try {
        val every = ((seconds ?: 3600.0) / 1500).toInt().coerceIn(2, 10)
        val o = vm.streamOf(id, source?.takeIf { it != "garmin" }, every)
        withContext(Dispatchers.Default) { put(id, o) }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    // ---------- Einheiten der letzten zwölf Monate ----------

    /** Draußen-Fahrten und -Läufe, neueste zuerst, als Antwort von garmin_get_activities. */
    suspend fun activities(): JSONObject {
        val today = LocalDate.now(); val all = JSONArray()
        RouteBook.chunks(today.minusYears(1).plusDays(1), today).forEach { (a, b) ->
            val o = vm.ask("ride_list_$a", "garmin_get_activities", JSONObject().put("start_date", a.toString()).put("end_date", b.toString()).put("limit", 500))
            o.optJSONArray("activities").objects().forEach { all.put(it) }
        }
        return JSONObject().put("activities", all)
    }

    private suspend fun items(sport: String): List<RouteBook.Item> {
        val garmin = try { RouteBook.items(activities()) } catch (e: CancellationException) { throw e } catch (e: McpException) { emptyList() }
        if (garmin.isNotEmpty()) return garmin.filter { it.sport == sport }
        // Ohne Garmin: Tage aus der allgemeinen Liste, Kennungen je Tag
        val today = LocalDate.now()
        val days = RouteBook.days(vm.ask("ride_days", "analyze_pattern", JSONObject().put("view", "sessions").put("start", today.minusYears(1).toString()).put("end", today.toString())))
        val out = mutableListOf<RouteBook.Item>()
        for (d in days.sortedDescending()) {
            if (out.size >= SEARCH_MAX) break
            try { out += RouteBook.ofDay(vm.detailOn(d.toString(), ""), d).filter { it.sport == sport } } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
        return out
    }

    // ---------- Eigene Abschnitte ----------

    private val _segments = MutableStateFlow(Segments.parse(prefs.getString("segments", null)))
    val segments: StateFlow<List<Segments.Segment>> = _segments.asStateFlow()

    private fun change(f: (List<Segments.Segment>) -> List<Segments.Segment>) {
        _segments.update(f); prefs.edit().putString("segments", Segments.toJson(_segments.value)).apply()
    }

    fun addSegment(s: Segments.Segment) = change { it + s }
    fun renameSegment(id: String, name: String) = change { l -> l.map { if (it.id == id && name.isNotBlank()) it.copy(name = name.trim()) else it } }
    fun deleteSegment(id: String) = change { l -> l.filter { it.id != id } }

    /** Alle Abschnitte dieser Sportart in einer Einheit messen und eintragen; Ergebnis: Abschnitt → Sekunden. */
    suspend fun check(sport: String, activityId: String, date: String, track: Track): List<Pair<String, Int>> {
        val hits = withContext(Dispatchers.Default) {
            _segments.value.filter { it.sport == sport }.mapNotNull { s -> Segments.time(track.fixes, s.points)?.let { s.id to Math.round(it).toInt() } }
        }
        if (hits.isNotEmpty()) change { l -> l.map { s -> hits.firstOrNull { it.first == s.id }?.let { s.with(Segments.Try(date, activityId, it.second)) } ?: s } }
        return hits
    }

    data class Search(val segment: String, val done: Int = 0, val total: Int = 0, val found: Int = 0, val running: Boolean = true, val error: Boolean = false)

    private val _search = MutableStateFlow<Search?>(null)
    val search: StateFlow<Search?> = _search.asStateFlow()
    private var job: Job? = null

    fun searchOld(id: String) {
        val seg = _segments.value.firstOrNull { it.id == id } ?: return
        job?.cancel(); _search.value = Search(id)
        job = scope.launch {
            try {
                val list = items(seg.sport).take(SEARCH_MAX)
                _search.update { it?.copy(total = list.size) }
                for (x in list) {
                    // Zu kurze Einheiten können den Abschnitt nicht enthalten
                    if (x.km >= seg.km * 0.9) {
                        val src = x.source?.takeIf { it != "garmin" }
                        val fixes = _tracks.value[x.id]?.fixes ?: try {
                            Segments.fixes(vm.streamOf(x.id, src, (x.seconds / 1500).toInt().coerceIn(2, 10), "lat,lng"))
                        } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
                        val sec = withContext(Dispatchers.Default) { Segments.time(fixes, seg.points) }
                        if (sec != null) {
                            change { l -> l.map { if (it.id == id) it.with(Segments.Try(x.date.toString(), x.id, Math.round(sec).toInt())) else it } }
                            _search.update { it?.copy(found = it.found + 1) }
                        }
                    }
                    _search.update { it?.copy(done = it.done + 1) }
                }
                _search.update { it?.copy(running = false) }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { _search.update { it?.copy(running = false, error = true) } }
        }
    }

    fun cancelSearch() { job?.cancel(); _search.update { it?.copy(running = false) } }

    // ---------- Gewicht, Reifendruck ----------

    /** Letzter Wert der Waage aus der Saison. */
    fun weight(): Double? = (vm.season.value as? Load.Ok)?.value?.history?.lastOrNull { it.weight != null }?.weight

    private val _tyres = MutableStateFlow(TyrePressure.parse(prefs.getString("tyre_setup", null)))
    val tyres: StateFlow<TyrePressure.Setup> = _tyres.asStateFlow()

    fun setTyres(s: TyrePressure.Setup) { _tyres.value = s; prefs.edit().putString("tyre_setup", TyrePressure.toJson(s)).apply() }

    // ---------- Wind ----------

    /** Vorhersage; in der Demo kommt die Windrichtung aus den erfundenen Werten in weather.json. */
    fun withWind(forecast: JSONObject?): JSONObject? {
        if (forecast == null || !vm.demo.value || WindLoop.current(forecast) != null) return forecast
        val c = runCatching { JSONObject(vm.getApplication<android.app.Application>().assets.open("demo/weather.json").bufferedReader().use { it.readText() }).optJSONObject("current") }.getOrNull() ?: return forecast
        return JSONObject(forecast.toString()).put("current", c)
    }

    // ---------- Testtag ----------

    data class Suggestion(val date: String, val name: String, val watts: Int)

    /** Bestes 20-Minuten-Mittel der letzten Radfahrt der letzten drei Tage, nur wenn es nach Test aussieht (≥ 90 % der bisherigen FTP). */
    suspend fun suggest20(): Suggestion? = try {
        val today = LocalDate.now()
        val o = vm.ask("ride_recent_$today", "garmin_get_activities", JSONObject().put("start_date", today.minusDays(3).toString()).put("end_date", today.toString()).put("limit", 30), 600_000L)
        val last = o.optJSONArray("activities").objects().filter { a -> GarminRow.type(a).let { "RID" in it || "CYCL" in it || "BIK" in it } && a.optString("local_date").take(10) >= today.minusDays(3).toString() }
            .maxByOrNull { it.optString("local_date") + "%012d".format(it.optLong("startTimeInSeconds")) }
        val id = last?.let { GarminRow.id(it) }
        val w = if (id == null) null else track(id, "garmin", last.optDouble("durationInSeconds").takeIf { !it.isNaN() })?.ride?.let { d -> withContext(Dispatchers.Default) { TestDay.best20(d) } }
        val old = vm.ftp()
        if (w == null || old != null && w < old * 0.9) null else Suggestion(last!!.optString("local_date").take(10), GarminRow.name(last), Math.round(w).toInt())
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /** null = noch nichts, "" = gespeichert, sonst Fehlertext. */
    private val _saved = MutableStateFlow<String?>(null)
    val saved: StateFlow<String?> = _saved.asStateFlow()

    fun resetSaved() { _saved.value = null }

    /** Nur nach ausdrücklicher Bestätigung aufrufen. */
    fun save(tool: String, args: JSONObject) {
        _saved.value = null
        scope.launch {
            try {
                vm.client.callTool(tool, args.put("athlete_directed", true))
                _saved.value = ""
                // Gespeicherte Antwort erneuern, sonst zeigt die App einen Tag lang den alten Wert
                runCatching { vm.ask("perf", "get_performance_estimates", maxAgeMs = 0) }
                vm.loadPerf()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _saved.value = e.message ?: t("Speichern ging nicht.", "Saving failed.") }
        }
    }

    companion object { const val SEARCH_MAX = 40 }
}
