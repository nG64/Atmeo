package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Zustand und Abläufe zu: Muskelkarte, Einkaufsliste, Einsprechen, gemerkte Einheiten, Mitteilungen. */
class EverydayKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {

    // ---------- Muskelkarte ----------
    private val _workouts = MutableStateFlow<Load<JSONArray>>(Load.Idle)
    val workouts: StateFlow<Load<JSONArray>> = _workouts

    /** Nimmt die schon geladenen Krafteinheiten, sonst holt sie bis zu 30 der letzten. */
    fun loadWorkouts(force: Boolean = false) {
        (vm.strength.value as? Load.Ok)?.value?.optJSONArray("workouts")?.takeIf { !force }?.let { _workouts.value = Load.Ok(it); return }
        if (_workouts.value is Load.Loading || (!force && _workouts.value is Load.Ok)) return
        _workouts.value = Load.Loading
        scope.launch {
            _workouts.value = runCatching {
                val all = JSONArray()
                for (page in 1..6) {
                    val r = vm.ask("hevy_muscles_$page", "hevy_get_workouts", JSONObject().put("page", page).put("pageSize", 5))
                    r.optJSONArray("workouts").objects().forEach { all.put(it) }
                    if (page >= r.optInt("page_count", 1)) break
                }
                all
            }.fold({ Load.Ok(it) }, { Load.Error(t("Die Krafteinheiten ließen sich nicht laden.", "Couldn't load your strength sessions.")) })
        }
    }

    fun reset() { _workouts.value = Load.Idle }

    // ---------- Einkaufsliste ----------
    private val _done = MutableStateFlow(Shopping.done(prefs.getString("shopping_done", null), LocalDate.now()))
    val done: StateFlow<Set<String>> = _done
    private val _own = MutableStateFlow(Shopping.own(prefs.getString("shopping_own", null)))
    val own: StateFlow<List<String>> = _own

    fun refreshShopping() { _done.value = Shopping.done(prefs.getString("shopping_done", null), LocalDate.now()) }

    fun toggle(id: String) {
        _done.value = if (id in _done.value) _done.value - id else _done.value + id
        prefs.edit().putString("shopping_done", Shopping.doneJson(_done.value, LocalDate.now())).apply()
    }

    private fun saveOwn(list: List<String>) { _own.value = list; prefs.edit().putString("shopping_own", JSONArray(list).toString()).apply() }
    fun addOwn(text: String) = saveOwn(Shopping.add(_own.value, text))
    fun removeOwn(title: String) = saveOwn(_own.value - title)

    // ---------- Gemerkte Einheiten ----------
    private val _marks = MutableStateFlow(Starred.load(prefs.getString("session_marks", null)))
    val marks: StateFlow<Map<String, Starred.Mark>> = _marks

    fun mark(m: Starred.Mark) {
        _marks.value = Starred.put(_marks.value, m)
        prefs.edit().putString("session_marks", Starred.save(_marks.value)).apply()
    }

    // ---------- Mitteilungen ----------
    private val demo get() = vm.demo.value
    private val _inbox = MutableStateFlow(if (demo) Inbox.demo(LocalDate.now()) else Inbox.load(prefs.getString(Inbox.KEY, null)))
    val inbox: StateFlow<List<Inbox.Entry>> = _inbox

    // Neue Meldungen aus dem Hintergrund sofort zeigen (die Referenz muss gehalten werden)
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == Inbox.KEY && !demo) _inbox.value = Inbox.load(p.getString(Inbox.KEY, null))
    }
    init { prefs.registerOnSharedPreferenceChangeListener(listener) }

    private fun saveInbox(list: List<Inbox.Entry>) {
        _inbox.value = list
        if (!demo) prefs.edit().putString(Inbox.KEY, Inbox.json(list)).apply()
    }
    fun markRead() { if (_inbox.value.any { !it.read }) saveInbox(_inbox.value.map { it.copy(read = true) }) }
    fun clearInbox() = saveInbox(emptyList())
}
