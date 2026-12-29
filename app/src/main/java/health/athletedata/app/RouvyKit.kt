package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.time.LocalDate

/** Automatik für Rouvy: hält die Radeinheiten des Plans im Kalender von Intervals.icu aktuell. Läuft nur, wenn sie eingeschaltet ist. */
class RouvyKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    /** [missing] = Intervals.icu ist nicht mit athletedata verbunden; [there] = Einheiten, die im Kalender stehen; [at] = letzter Abgleich. */
    data class State(val on: Boolean = false, val busy: Boolean = false, val missing: Boolean = false, val error: String? = null, val there: Set<String> = emptySet(), val at: Long? = null)

    private val _state = MutableStateFlow(State(on = prefs.getBoolean(ON, false)))
    val state: StateFlow<State> = _state
    private val lock = Mutex()
    /** Zuletzt abgeglichener Plan, damit nicht jedes Laden wieder alles prüft. */
    private var done: Pair<Int, Long>? = null

    init { scope.launch { vm.plan.collect { p -> if (p is Load.Ok && !p.refreshing && _state.value.on) sync(p.value.sessions) } } }

    private val sessions get() = (vm.plan.value as? Load.Ok)?.value?.sessions.orEmpty()

    fun turnOn() {
        if (_state.value.busy) return
        scope.launch { sync(sessions, first = true) }
    }

    /** Schon Eingetragenes bleibt stehen, es kommt nur nichts mehr dazu. */
    fun turnOff() { prefs.edit().putBoolean(ON, false).apply(); done = null; _state.value = State() }

    fun retry() { done = null; scope.launch { sync(sessions, first = !_state.value.on) } }

    fun reset() { prefs.edit().remove(ON).remove(OWN).apply(); done = null; _state.value = State() }

    private suspend fun sync(plan: List<JSONObject>, first: Boolean = false, today: LocalDate = LocalDate.now()) = lock.withLock {
        val rides = plan.filter { Rouvy.offers(it, today, vm.ftp()) }
        val print = (rides.map { Rouvy.key(it) to Rouvy.hash(it) } to today).hashCode()
        if (!first && done?.let { it.first == print && System.currentTimeMillis() - it.second < 6 * 3600_000L } == true) return@withLock
        _state.update { it.copy(busy = true, error = null) }
        try {
            val until = plan.maxOfOrNull { it.optString("date").take(10) }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today.plusDays(13)
            val events = Rouvy.events(vm.client.callTool("intervals_get_events", JSONObject().put("oldest", today.toString()).put("newest", maxOf(until, today).toString()).put("category", "WORKOUT")))
                ?: throw McpException(t("Der Kalender von Intervals.icu ließ sich nicht lesen. Es wurde nichts eingetragen.", "Couldn't read the Intervals.icu calendar. Nothing was added."))
            if (first) { prefs.edit().putBoolean(ON, true).apply(); _state.update { it.copy(on = true, missing = false) } }
            var own = Rouvy.parseOwn(prefs.getString(OWN, null)).filterValues { it.date >= today.toString() }
            fun keep(m: Map<String, Rouvy.Own>) { own = m; prefs.edit().putString(OWN, Rouvy.ownJson(m)).apply() }
            val todo = Rouvy.todo(plan, rides, events, own, today, until)
            val there = todo.there.toMutableSet()
            suspend fun write(s: JSONObject, id: String?) {
                val answer = vm.client.callToolText("intervals_upsert_workout", Rouvy.args(s).apply { id?.let { put("session_id", it) } })
                val saved = Rouvy.savedId(answer) ?: throw McpException(answer.removePrefix("Error:").trim().take(300))
                keep(own + (Rouvy.key(s) to Rouvy.Own(saved, s.optString("date").take(10), Rouvy.hash(s)))); there += Rouvy.key(s)
            }
            for (k in todo.delete) {
                val answer = vm.client.callToolText("intervals_delete_workout", JSONObject().put("session_id", own.getValue(k).id))
                if (answer.startsWith("Error")) throw McpException(answer.removePrefix("Error:").trim().take(300))
                keep(own - k)
            }
            for ((s, id) in todo.update) write(s, id)
            for (s in todo.create) write(s, null)
            done = print to System.currentTimeMillis()
            _state.update { it.copy(busy = false, there = there, at = System.currentTimeMillis()) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            val missing = e.message?.contains("not connected", true) == true
            _state.update { it.copy(busy = false, missing = missing, error = if (missing) null else e.message ?: t("Das hat nicht geklappt.", "That didn't work.")) }
        }
    }

    private companion object { const val ON = "rouvy_auto"; const val OWN = "rouvy_events" }
}
