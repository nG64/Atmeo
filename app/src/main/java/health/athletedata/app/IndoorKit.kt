package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.time.LocalDate

/** Zustand und Abläufe zu: Indoor-Strecken, wiedererkannte Kurse und der Vergleich auf demselben Kurs. */
class IndoorKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    /** [ways] = Umriss je Einheit; leer = noch keine Strecke, fehlt = wird noch nachgesehen. */
    data class State(val loading: Boolean = false, val items: List<RouteBook.Item> = emptyList(), val ways: Map<String, List<RouteShape.Point>> = emptyMap(), val error: String? = null, val done: Boolean = false)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var job: Job? = null

    /** Alle Einheiten der letzten zwölf Monate auf Rolle und Laufband. */
    fun load(force: Boolean = false, today: LocalDate = LocalDate.now()) {
        if (job?.isActive == true || !force && _state.value.done) return
        _state.update { it.copy(loading = true, error = null) }
        job = scope.launch {
            try {
                val all = vm.routeItems(today.minusYears(1).plusDays(1), today).filter { it.indoor }
                _state.update { it.copy(items = all) }; ways(all); recognise(all); _state.update { it.copy(loading = false, done = true) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _state.update { it.copy(loading = false, error = e.message ?: t("Laden hat nicht geklappt", "Loading failed")) } }
        }
    }
    private suspend fun ways(list: List<RouteBook.Item>) = coroutineScope { val gate = Semaphore(3)
        list.forEach { x -> launch { gate.withPermit { val w = way(x); _state.update { it.copy(ways = it.ways + (x.id to w)) } } } } }
    private suspend fun way(x: RouteBook.Item) = OwnRoute.route(x.id) ?: vm.routeWay(x)?.parts?.maxByOrNull { it.size }.orEmpty()
    /** Nach dem Zuordnen oder Entfernen einer Strecke: Umrisse neu holen, ohne die Liste neu zu laden. */
    fun refresh() { if (_state.value.items.isNotEmpty() && job?.isActive != true) job = scope.launch { try { ways(_state.value.items) } catch (e: CancellationException) { throw e } catch (_: Exception) {} } }

    // ---------- Kurse wiedererkennen ----------

    private val _fresh = MutableStateFlow(Courses.fresh(prefs))
    /** Von selbst eingetragene Strecken, die noch niemand bestätigt hat. */
    val fresh: StateFlow<List<Courses.Fresh>> = _fresh
    private val lock = Mutex(); private var checked = 0L

    /** Trägt bei Einheiten ohne Strecke die ein, die zu ihrem Kurs schon bekannt ist. */
    suspend fun recognise(items: List<RouteBook.Item>) = lock.withLock {
        if (vm.demo.value || OwnRoute.entries.value.isEmpty()) return@withLock
        val no = Courses.refused(prefs); val names = items.associate { it.id to it.name }; val hidden = Hidden.entries.value
        for (x in items) {
            if (!x.indoor || x.id in no || OwnRoute.of(x.id) != null || Tracks.of(x.id) != null || !_state.value.ways[x.id].isNullOrEmpty() || Hidden.isHidden(x.id, x.date.toString(), x.name, hidden)) continue
            val e = Courses.match(x, OwnRoute.entries.value) { e -> e.ids.keys.mapNotNull(names::get) } ?: continue
            val res = try { vm.assign(x, GpxMatch.File(e.name, OwnRoute.File(e.name, e.points))) } catch (c: CancellationException) { throw c } catch (_: Exception) { return@withLock }
            if (res == GpxMatch.State.ADDED) { set(listOf(Courses.Fresh(x.id, vm.twins[x.id], x.date, x.name, e.name, x.km, e.km > x.km * 1.03)) + _fresh.value.filter { it.id != x.id })
                _state.update { it.copy(ways = it.ways + (x.id to OwnRoute.route(x.id).orEmpty())) } }
            else if (res == GpxMatch.State.HAS) Courses.refuse(prefs, x.id) else return@withLock
        }
    }
    private fun set(l: List<Courses.Fresh>) { _fresh.value = l; Courses.save(prefs, l) }

    /** Von „Heute“ aus: Kam in den letzten Tagen ein bekannter Kurs dazu? Höchstens zweimal je Stunde. */
    fun look(now: Long = System.currentTimeMillis(), today: LocalDate = LocalDate.now()) {
        if (vm.demo.value || OwnRoute.entries.value.isEmpty() || now - checked < 30 * 60_000L) return
        checked = now
        scope.launch { try { recognise(vm.routeItems(today.minusDays(10), today)) } catch (e: CancellationException) { throw e } catch (_: Exception) { checked = 0 } }
    }
    fun confirm() = set(emptyList())
    fun undo(f: Courses.Fresh) { Courses.refuse(prefs, f.id); vm.unassign(f.id, f.twin); set(_fresh.value - f); _state.update { it.copy(ways = it.ways + (f.id to emptyList())) } }

    // ---------- Gleicher Kurs, neuer Versuch ----------

    private val _compare = MutableStateFlow<Map<String, CourseCompare?>>(emptyMap())
    /** Vergleich je Einheit; null = es gibt keine frühere Fahrt auf diesem Kurs. */
    val compare: StateFlow<Map<String, CourseCompare?>> = _compare
    private fun JSONObject.start() = optDouble("startTimeSec").takeIf { !it.isNaN() && it > 0 }
    private fun JSONObject.day() = runCatching { LocalDate.parse(optString("date").take(10)) }.getOrNull()

    /** Sucht die letzte frühere Fahrt auf derselben Strecke wie [a] und stellt beide gegenüber. */
    fun loadCompare(a: JSONObject, id: String) {
        val e = OwnRoute.of(id) ?: return; if (_compare.value.containsKey(id) || e.ids.size < 2) return
        scope.launch {
            val r = try { val day = a.day(); val at = a.start()
                val old = e.ids.keys.filter { it != id && it != vm.twins[id] }.mapNotNull { o -> vm.detail(o).optJSONObject("activity")?.let { o to it } }.filter { (o, b) -> val d = b.day()
                    d != null && day != null && !Hidden.isHidden(o, d.toString(), b.optString("name"), Hidden.entries.value) && (d < day || d == day && at != null && (b.start() ?: at) < at - 60) }.maxWithOrNull(compareBy({ it.second.day() }, { it.second.start() ?: 0.0 }))
                old?.let { (o, b) -> val was = vm.course(o, b.optString("source"), Units.seconds(b)); val now = vm.course(id, a.optString("source"), Units.seconds(a))
                    if (was == null || now == null) null else CourseCompare.of(e.name, b.day()!!, b.optString("name"), was, now) }
            } catch (c: CancellationException) { throw c } catch (_: Exception) { return@launch }
            _compare.update { it + (id to r) }
        }
    }
    /** Eine Strecke hat sich geändert: Vergleiche neu suchen. */
    fun changed() { _compare.value = emptyMap() }
}
