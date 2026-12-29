package health.athletedata.app

import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Zustand und Abläufe zu: Trainings-Begleiter, Einheit nachtragen, Monatsplan, Soll und Ist, Planänderungen. */
class TrainingKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {

    // ---------- Trainings-Begleiter ----------

    data class Companion(val key: String, val title: String, val sport: String, val session: JSONObject,
                         val clock: CompanionLogic.Clock = CompanionLogic.Clock(), val spoken: Int = -1)
    private val _companion = MutableStateFlow<Companion?>(null)
    val companion: StateFlow<Companion?> = _companion
    val voice = MutableStateFlow(prefs.getBoolean("companion_voice", true))
    fun setVoice(on: Boolean) { voice.value = on; prefs.edit().putBoolean("companion_voice", on).apply() }

    fun keyOf(s: JSONObject) = s.optString("session_id").ifBlank { CalendarPlan.key(s) }
    /** Einheit vormerken; läuft schon dieselbe, bleibt ihre Zeit. */
    fun prepare(s: JSONObject) {
        val key = keyOf(s)
        if (_companion.value?.key != key) _companion.value = Companion(key, s.optString("title"), s.optString("sport"), s)
    }
    private fun clock(change: (CompanionLogic.Clock) -> CompanionLogic.Clock) = _companion.update { it?.copy(clock = change(it.clock)) }
    private fun now() = SystemClock.elapsedRealtime()
    fun toggle() = clock { if (it.running) it.pause(now()) else it.start(now()) }
    fun jump(steps: List<CompanionLogic.Step>, forward: Boolean) = clock {
        it.seek(CompanionLogic.jump(steps, it.elapsed(now(), CompanionLogic.total(steps)), forward), now())
    }
    fun spoke(index: Int) = _companion.update { it?.copy(spoken = index) }
    fun stop() { _companion.value = null }

    // ---------- Einheit nachtragen ----------

    data class Log(val form: LogSession.Form, val sending: Boolean = false, val reply: LogSession.Reply? = null) {
        val saved get() = reply?.ok == true
    }
    private val _log = MutableStateFlow(Log(LogSession.Form(date = LocalDate.now())))
    val log: StateFlow<Log> = _log
    fun edit(change: (LogSession.Form) -> LogSession.Form) = _log.update { if (it.sending || it.saved) it else Log(change(it.form)) }
    fun newEntry() { if (!_log.value.sending) _log.value = Log(LogSession.Form(date = LocalDate.now())) }

    /** Schreibt nur auf Tippen; während des Sendens und nach Erfolg passiert nichts. */
    fun send(separate: Boolean = false) {
        val cur = _log.value
        if (cur.sending || cur.saved || LogSession.problem(cur.form, LocalDate.now()) != null) return
        _log.value = cur.copy(sending = true, reply = null)
        scope.launch {
            val reply = runCatching { LogSession.reply(vm.client.callTool("log_completed_workout", LogSession.args(cur.form, separate)).toString()) }
                .getOrElse { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    val msg = e.message.orEmpty()
                    if (msg.startsWith("Error:")) LogSession.reply(msg)
                    else LogSession.Reply(false, t("Keine Antwort vom Server. Ob die Einheit gespeichert ist, ist unklar – nochmal senden legt sie nicht doppelt an.", "No answer from the server. It is unclear whether the session was saved – sending again will not duplicate it."), false)
                }
            _log.value = cur.copy(sending = false, reply = reply)
            if (reply.ok) { vm.loadPlan(force = true); vm.loadAllSessions(force = true) }
        }
    }

    // ---------- Monatsplan ----------

    private val _months = MutableStateFlow<Map<YearMonth, Load<MonthPlan.Grid>>>(emptyMap())
    val months: StateFlow<Map<YearMonth, Load<MonthPlan.Grid>>> = _months
    fun loadMonth(ym: YearMonth, today: LocalDate = LocalDate.now()) {
        if (_months.value[ym].let { it is Load.Loading }) return
        if (_months.value[ym] !is Load.Ok) _months.update { it + (ym to Load.Loading) }
        scope.launch {
            val (from, to) = MonthPlan.range(ym, today)
            runCatching {
                val res = vm.ask("month_$ym", "get_planned_workouts", JSONObject().put("start_date", from.toString()).put("end_date", to.toString()))
                val list = res.optJSONArray("sessions") ?: throw McpException(t("Der Plan kam in unbekannter Form an.", "The plan arrived in an unknown format."))
                MonthPlan.grid(ym, list.objects(), today)
            }.fold({ g -> _months.update { it + (ym to Load.Ok(g)) } }, { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (_months.value[ym] !is Load.Ok) _months.update { it + (ym to Load.Error(t("Der Monat ließ sich nicht laden. Bitte später noch einmal.", "Could not load the month. Please try again later."))) }
            })
        }
    }

    // ---------- Planänderungen ----------

    data class Changes(val list: List<PlanDiff.Change>, val weekBefore: Int, val weekNow: Int, val monday: LocalDate)
    private val _changes = MutableStateFlow<Changes?>(null)
    val changes: StateFlow<Changes?> = _changes
    /** In der Demo nur im Speicher, damit sie den echten Stand nicht überschreibt. */
    private var demoSeen: String? = null
    private var current: PlanDiff.Snapshot? = null
    private var seen: String?
        get() = if (vm.demo.value) demoSeen else prefs.getString("plan_seen", null)
        set(v) { if (vm.demo.value) demoSeen = v else prefs.edit().putString("plan_seen", v).apply() }

    init {
        scope.launch { vm.plan.collect { p -> if (p is Load.Ok && !p.refreshing) observe(p.value.sessions) } }
    }

    fun observe(sessions: List<JSONObject>, today: LocalDate = LocalDate.now()) {
        val snap = PlanDiff.snapshot(sessions, today) ?: return
        current = snap
        val old = PlanDiff.parse(seen)
        val list = old?.let { PlanDiff.diff(it, sessions, today) }.orEmpty()
        if (old == null || list.isEmpty()) { seen = PlanDiff.format(snap); _changes.value = null; return }
        val monday = Season.monday(list.first().date)
        val (a, b) = PlanDiff.weekMinutes(old, sessions, today, monday)
        _changes.value = Changes(list, a, b, monday)
    }

    /** Anderes Konto: nichts vom alten zeigen. */
    fun reset() { prefs.edit().remove("plan_seen").apply(); demoSeen = null; current = null; _changes.value = null; _months.value = emptyMap(); _companion.value = null }

    /** „Verstanden“: der jetzige Plan ist der neue Stand. */
    fun accept() { current?.let { seen = PlanDiff.format(it) }; _changes.value = null }
}
