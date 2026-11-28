package health.athletedata.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    data class Error(val message: String) : Load<Nothing>
    data class Ok<T>(val value: T, val refreshing: Boolean = false, val savedAt: Long? = null) : Load<T>
}

data class ToolsData(val tools: List<ToolInfo>, val connected: Set<String>)

data class TodayData(
    val readiness: JSONObject?,
    val pmc: JSONObject?,
    val sleep: JSONObject?,
    val errors: List<String>,
    /** Antwort von get_activity_detail(date = heute): alle Einheiten des Tages. */
    val activities: JSONObject? = null,
    /** Antwort von get_planned_workouts für heute bis in 7 Tagen. */
    val plan: JSONObject? = null,
)

/** Eine Chat-Nachricht für die Anzeige. */
data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val tools: List<String> = emptyList(),
    /** Hinweiszeile (z. B. „Gespräch zusammengefasst“) statt Sprechblase. */
    val note: Boolean = false,
    val time: Long = System.currentTimeMillis(),
)

data class CoachState(
    val messages: List<ChatMessage> = emptyList(),
    val busy: Boolean = false,
    /** Gerade abgefragte athletedata-Funktion (für „schaut in …“). */
    val currentTool: String? = null,
    val error: String? = null,
    /** Wann das Gespräch begonnen hat (für „Gedächtnis seit …“). */
    val since: Long? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("athletedata", Context.MODE_PRIVATE)
    private val cache = DiskCache(app)

    val apiKey = MutableStateFlow(prefs.getString("api_key", "").orEmpty())
    val client = McpClient(apiKeyProvider = { apiKey.value }, sessionStore = PrefsSessionStore(prefs))

    private val _today = MutableStateFlow<Load<TodayData>>(Load.Idle)
    val today: StateFlow<Load<TodayData>> = _today

    private val _sleep = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val sleep: StateFlow<Load<JSONObject>> = _sleep
    val sleepDays = MutableStateFlow(7)

    private val _training = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val training: StateFlow<Load<JSONObject>> = _training
    val trainingDays = MutableStateFlow(28)

    private val _tools = MutableStateFlow<Load<ToolsData>>(Load.Idle)
    val tools: StateFlow<Load<ToolsData>> = _tools

    private val _toolResult = MutableStateFlow<Load<String>>(Load.Idle)
    val toolResult: StateFlow<Load<String>> = _toolResult

    private val _daily = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    /** get_daily_metrics der letzten 7 Tage – für die Verläufe der wichtigen Werte. */
    val daily: StateFlow<Load<JSONObject>> = _daily

    private val _night = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    /** Garmin-Schlafdatensatz einer Nacht inkl. Phasenverlauf. */
    val night: StateFlow<Load<JSONObject>> = _night
    private val nightCache = mutableMapOf<String, JSONObject>()

    private val _season = MutableStateFlow<Load<Season>>(Load.Idle)
    /** Zielrennen, Fitness-Verlauf, Soll-Kurve und Phasen. */
    val season: StateFlow<Load<Season>> = _season

    private val _activity = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val activity: StateFlow<Load<JSONObject>> = _activity
    private val activityCache = mutableMapOf<String, JSONObject>()

    val notifySettings = MutableStateFlow(health.athletedata.app.notify.NotifySettings.load(prefs))

    fun saveSettings(key: String, ns: health.athletedata.app.notify.NotifySettings) {
        if (key.trim() != apiKey.value) saveApiKey(key)
        ns.save(prefs)
        notifySettings.value = ns
        health.athletedata.app.notify.Notifier.schedule(getApplication(), ns)
    }

    /** Zeigt sofort ein echtes Morgen-Briefing (bzw. einen Hinweis), um Benachrichtigungen zu testen. */
    fun sendTestNotification() {
        viewModelScope.launch {
            val today = java.time.LocalDate.now().toString()
            val r = runCatching { client.callTool("get_readiness_today") }.getOrNull()
            val p = runCatching {
                client.callTool("get_planned_workouts", JSONObject().put("start_date", today).put("end_date", today))
            }.getOrNull()
            val msg = health.athletedata.app.notify.NotificationPlanner.morning(r, p, today)
                ?: health.athletedata.app.notify.Message(
                    health.athletedata.app.notify.Channels.MORNING, 999, "Benachrichtigungen funktionieren ✓",
                    "Deine Bereitschaft für heute ist noch nicht berechnet.",
                )
            health.athletedata.app.notify.Notifier.show(getApplication(), msg)
        }
    }

    // ---------- Coach ----------

    val claudeKey = MutableStateFlow(prefs.getString("claude_key", "").orEmpty())
    private val coach = health.athletedata.app.coach.CoachClient({ claudeKey.value }, { apiKey.value })
    private val coachHistory = mutableListOf<com.anthropic.models.beta.messages.BetaMessageParam>()
    private val _coach = MutableStateFlow(CoachState())
    val coachState: StateFlow<CoachState> = _coach

    fun saveClaudeKey(key: String) {
        prefs.edit().putString("claude_key", key.trim()).apply()
        claudeKey.value = key.trim()
    }

    private val coachFile = java.io.File(app.filesDir, "coach_chat.json")

    init {
        // Gespeichertes Gespräch laden
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    if (!coachFile.exists()) return@runCatching null
                    val o = JSONObject(coachFile.readText())
                    val hist = health.athletedata.app.coach.CoachHistoryJson.read(o.getJSONArray("history").toString())
                    val d = o.getJSONArray("display")
                    val msgs = (0 until d.length()).map { i ->
                        val m = d.getJSONObject(i)
                        val t = m.optJSONArray("tools")
                        ChatMessage(
                            m.getBoolean("user"), m.getString("text"),
                            (0 until (t?.length() ?: 0)).map { t!!.getString(it) },
                            m.optBoolean("note"), m.optLong("time"),
                        )
                    }
                    Triple(hist, msgs, o.optLong("since"))
                }.getOrNull()
            }
            if (loaded != null && _coach.value.messages.isEmpty()) {
                coachHistory.clear(); coachHistory += loaded.first
                _coach.value = CoachState(loaded.second, since = loaded.third.takeIf { it > 0 })
            }
        }
    }

    private suspend fun saveCoach() {
        val st = _coach.value
        val hist = coachHistory.toList()
        withContext(Dispatchers.IO) {
            runCatching {
                val display = JSONArray(st.messages.map { m ->
                    JSONObject().put("user", m.fromUser).put("text", m.text).put("tools", JSONArray(m.tools))
                        .put("note", m.note).put("time", m.time)
                })
                val o = JSONObject()
                    .put("since", st.since ?: System.currentTimeMillis())
                    .put("display", display)
                    .put("history", JSONArray(health.athletedata.app.coach.CoachHistoryJson.write(hist)))
                val tmp = java.io.File(coachFile.parentFile, coachFile.name + ".tmp")
                tmp.writeText(o.toString())
                tmp.renameTo(coachFile)
            }
        }
    }

    fun resetCoach() {
        if (_coach.value.busy) return
        coachHistory.clear()
        _coach.value = CoachState()
        runCatching { coachFile.delete() }
    }

    fun askCoach(question: String) {
        val q = question.trim()
        if (q.isEmpty() || _coach.value.busy) return
        val now = java.time.LocalDateTime.now()
        val stamp = health.athletedata.app.ui.prettyDate(now.toLocalDate().toString()) + " ${now.year}, " +
            "%02d:%02d Uhr".format(now.hour, now.minute)
        // Datum mitschicken, damit der Coach weiß, was „heute“ ist (steht in der Nachricht, nicht im System-Prompt → Cache bleibt gültig).
        val userParam = com.anthropic.models.beta.messages.BetaMessageParam.ofUser("[Heute ist $stamp]\n$q")
        val before = _coach.value.messages
        val since = _coach.value.since ?: System.currentTimeMillis()
        _coach.value = CoachState(before + ChatMessage(true, q) + ChatMessage(false, ""), busy = true, since = since)
        viewModelScope.launch {
            val tools = mutableListOf<String>()
            val answer = StringBuilder()
            var compacted = false
            fun update(tool: String? = _coach.value.currentTool) {
                val msgs = _coach.value.messages.dropLast(1) + ChatMessage(false, answer.toString(), tools.toList())
                _coach.value = _coach.value.copy(messages = msgs, currentTool = tool)
            }
            runCatching {
                coach.reply(coachHistory + userParam) { ev ->
                    viewModelScope.launch {
                        when (ev) {
                            is health.athletedata.app.coach.CoachEvent.Text -> { answer.append(ev.delta); update(null) }
                            is health.athletedata.app.coach.CoachEvent.ToolCall -> { tools += ev.toolName; update(ev.toolName) }
                            health.athletedata.app.coach.CoachEvent.Compacted -> compacted = true
                        }
                    }
                }
            }.onSuccess { added ->
                coachHistory += userParam
                coachHistory += added
                update(null)
                var msgs = _coach.value.messages
                if (compacted) {
                    msgs = msgs.dropLast(1) + ChatMessage(false, "Ältere Teile des Gesprächs wurden zusammengefasst – der Coach erinnert sich an das Wichtigste.", note = true) + msgs.last()
                }
                _coach.value = _coach.value.copy(messages = msgs, busy = false, currentTool = null)
                saveCoach()
            }.onFailure { e ->
                // Fehlgeschlagene Frage nicht im Verlauf behalten
                _coach.value = CoachState(before, busy = false, error = errMsg(e), since = _coach.value.since.takeIf { before.isNotEmpty() })
            }
        }
    }

    fun saveApiKey(key: String) {
        prefs.edit().putString("api_key", key.trim()).apply()
        apiKey.value = key.trim()
        client.reset()
        cache.clear()
        activityCache.clear()
        _today.value = Load.Idle
        _sleep.value = Load.Idle
        _training.value = Load.Idle
        _tools.value = Load.Idle
    }

    private fun errMsg(t: Throwable) = t.message ?: t.javaClass.simpleName

    /** Ruft ein Tool auf und speichert die Antwort im Cache. */
    private suspend fun fetch(cacheKey: String, name: String, args: JSONObject = JSONObject()): JSONObject {
        val res = client.callTool(name, args)
        withContext(Dispatchers.IO) { cache.put(cacheKey, res.toString()) }
        return res
    }

    private suspend fun cached(key: String): Pair<JSONObject, Long>? = withContext(Dispatchers.IO) {
        cache.get(key)?.let { (txt, t) -> runCatching { JSONObject(txt) to t }.getOrNull() }
    }

    // ---------- Heute ----------

    private fun updateToday(refreshing: Boolean? = null, f: (TodayData) -> TodayData) {
        val cur = _today.value as? Load.Ok
        val base = cur?.value ?: TodayData(null, null, null, emptyList())
        _today.value = Load.Ok(f(base), refreshing ?: cur?.refreshing ?: true, cur?.savedAt)
    }

    private var todayJob: Job? = null

    fun loadToday(force: Boolean = false) {
        if (!force && (_today.value is Load.Ok || todayJob?.isActive == true)) return
        todayJob?.cancel()
        todayJob = viewModelScope.launch {
            // 1. Sofort die zuletzt gespeicherten Daten zeigen.
            if (_today.value !is Load.Ok) {
                val r = cached("readiness"); val p = cached("pmc"); val s = cached("sleep1")
                val a = cached("activities"); val pl = cached("plan")
                if (r != null || p != null) {
                    _today.value = Load.Ok(
                        TodayData(r?.first, p?.first, s?.first?.optJSONArray("nights")?.optJSONObject(0), emptyList(), a?.first, pl?.first),
                        refreshing = true, savedAt = listOfNotNull(r?.second, p?.second).minOrNull(),
                    )
                } else {
                    _today.value = Load.Loading
                }
            } else {
                updateToday(refreshing = true) { it }
            }

            // 2. Alles parallel neu laden; jede Karte aktualisiert sich, sobald ihre Daten da sind.
            val day = java.time.LocalDate.now()
            val errors = mutableListOf<String>()
            fun part(block: suspend () -> Unit) = launch {
                runCatching { block() }.onFailure { errors += errMsg(it) }
            }
            val jobs = listOf(
                part { val v = fetch("readiness", "get_readiness_today"); updateToday { it.copy(readiness = v) } },
                part { val v = fetch("pmc", "get_pmc_status"); updateToday { it.copy(pmc = v) } },
                part {
                    val v = fetch("sleep1", "get_sleep", JSONObject().put("days", 1))
                    updateToday { it.copy(sleep = v.optJSONArray("nights")?.optJSONObject(0)) }
                },
                part {
                    val v = fetch("plan", "get_planned_workouts",
                        JSONObject().put("start_date", day.toString()).put("end_date", day.plusDays(7).toString()))
                    updateToday { it.copy(plan = v) }
                },
                part {
                    val v = fetch("activities", "get_activity_detail", JSONObject().put("date", day.toString()))
                    updateToday { it.copy(activities = v) }
                },
            )
            jobs.joinAll()
            val cur = (_today.value as? Load.Ok)?.value
            if (cur == null || (cur.readiness == null && cur.pmc == null && errors.isNotEmpty())) {
                _today.value = Load.Error(errors.firstOrNull() ?: "Keine Daten")
            } else {
                _today.value = Load.Ok(cur.copy(errors = errors.distinct().take(2)), refreshing = false, savedAt = null)
                prefetch()
            }
        }
    }

    /** Lädt die anderen Tabs leise im Hintergrund vor. */
    private fun prefetch() {
        if (_daily.value is Load.Idle) loadDaily()
        if (_season.value is Load.Idle) loadSeason()
        if (_sleep.value is Load.Idle) loadSleep()
        if (_training.value is Load.Idle) loadTraining()
    }

    // ---------- Saison / Zielrennen ----------

    /** Eigene Angaben aus den Einstellungen (leer = aus athletedata übernehmen). */
    data class SeasonOverrides(val name: String, val date: String, val targetCtl: String)

    fun seasonOverrides() = SeasonOverrides(
        prefs.getString("season_name", "").orEmpty(),
        prefs.getString("season_date", "").orEmpty(),
        prefs.getString("season_target", "").orEmpty(),
    )

    fun saveSeasonOverrides(o: SeasonOverrides) {
        prefs.edit().putString("season_name", o.name.trim()).putString("season_date", o.date.trim())
            .putString("season_target", o.targetCtl.trim()).apply()
        loadSeason(force = true)
    }

    private fun buildSeason(goals: JSONObject?, history: List<JSONObject>, plan: JSONObject?): Season? {
        val g = Season.parseGoal(goals)
        val o = seasonOverrides()
        val date = o.date.takeIf { it.isNotBlank() }?.let { parseUserDate(it) } ?: g.date ?: return null
        val name = o.name.ifBlank { g.name ?: "Zielrennen" }
        val target = o.targetCtl.replace(',', '.').toDoubleOrNull() ?: g.targetCtl ?: return null
        val points = Season.dayPoints(history)
        val today = java.time.LocalDate.now()
        // Saisonstart einmal festhalten, damit die Soll-Kurve stabil bleibt.
        val start = prefs.getString("season_start", null)?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            ?: Season.monday(today).also { prefs.edit().putString("season_start", it.toString()).apply() }
        val startCtl = prefs.getString("season_start_ctl", null)?.toDoubleOrNull()
            ?: points.lastOrNull { !it.date.isAfter(start) && it.ctl != null }?.ctl?.also {
                prefs.edit().putString("season_start_ctl", it.toString()).apply()
            } ?: points.lastOrNull { it.ctl != null }?.ctl ?: return null
        return Season(name, g.type, date, target, start, startCtl, points, Season.plannedWeekly(plan))
    }

    private fun parseUserDate(s: String): java.time.LocalDate? = runCatching {
        if (s.contains('.')) {
            val (d, m, y) = s.split('.').map { it.trim().toInt() }
            java.time.LocalDate.of(if (y < 100) 2000 + y else y, m, d)
        } else java.time.LocalDate.parse(s)
    }.getOrNull()

    private fun rowsOf(o: JSONObject?): List<JSONObject> {
        val arr = o?.optJSONArray("rows") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    fun loadSeason(force: Boolean = false) {
        if (!force && _season.value !is Load.Idle && _season.value !is Load.Error) return
        viewModelScope.launch {
            // Sofort aus dem Cache
            if (_season.value !is Load.Ok) {
                val g = cached("goals")?.first
                val h = cached("history")?.first
                val p = cached("plan120")?.first
                val s = h?.let { buildSeason(g, rowsOf(it), p) }
                _season.value = if (s != null) Load.Ok(s, refreshing = true) else Load.Loading
            }
            runCatching {
                val today = java.time.LocalDate.now()
                val goals = fetch("goals", "get_athlete_context",
                    JSONObject().put("include_metrics", false).put("topics", JSONArray().put("goals")))
                val plan = fetch("plan120", "get_planned_workouts",
                    JSONObject().put("start_date", today.toString()).put("end_date", today.plusDays(120).toString()))
                // Fitness-Verlauf der letzten ~13 Wochen (mehrere Seiten)
                val from = today.minusDays(91)
                val all = mutableListOf<JSONObject>()
                var cursor: String? = null
                var pages = 0
                do {
                    val args = JSONObject().put("start", from.toString()).put("end", today.toString())
                    cursor?.let { args.put("cursor", it) }
                    val page = client.callTool("get_daily_metrics", args)
                    all += rowsOf(page)
                    cursor = page.optString("next_cursor").takeIf { it.isNotBlank() && it != "null" }
                    pages++
                } while (cursor != null && pages < 8)
                val histJson = JSONObject().put("rows", JSONArray(all.map { r ->
                    JSONObject().put("date", r.optString("date")).put("ctl", r.opt("ctl")).put("dailyLoad", r.opt("dailyLoad"))
                }))
                withContext(Dispatchers.IO) { cache.put("history", histJson.toString()) }
                buildSeason(goals, rowsOf(histJson), plan)
                    ?: throw McpException("Kein Zielrennen gefunden. Du kannst es in den Einstellungen eintragen.")
            }.onSuccess { _season.value = Load.Ok(it) }
                .onFailure { e ->
                    val cur = _season.value
                    _season.value = if (cur is Load.Ok) cur.copy(refreshing = false) else Load.Error(errMsg(e))
                }
        }
    }

    // ---------- Verläufe & Nacht im Detail ----------

    fun loadDaily(force: Boolean = false) {
        if (!force && _daily.value !is Load.Idle && _daily.value !is Load.Error) return
        loadCached(_daily, "daily7", force) { fetch("daily7", "get_daily_metrics", JSONObject().put("days", 7)) }
    }

    /** Lädt den Phasenverlauf einer Nacht (nur Garmin liefert ihn). [date] = Aufwachdatum. */
    fun loadNight(date: String) {
        nightCache[date]?.let { _night.value = Load.Ok(it); return }
        _night.value = Load.Loading
        viewModelScope.launch {
            _night.value = runCatching {
                val res = client.callTool(
                    "garmin_get_sleep",
                    JSONObject().put("start_date", date).put("end_date", date).put("include_stage_timeline", true),
                )
                val rec = res.optJSONArray("records")?.let { arr ->
                    (0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { it.optString("calendarDate") == date }
                } ?: throw McpException("Kein Garmin-Schlafverlauf für diese Nacht")
                rec.also { nightCache[date] = it }
            }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    // ---------- Einheit im Detail ----------

    fun loadActivity(id: String, source: String?) {
        activityCache[id]?.let { _activity.value = Load.Ok(it); return }
        _activity.value = Load.Loading
        viewModelScope.launch {
            _activity.value = runCatching {
                val args = JSONObject().put("source_activity_id", id)
                if (source != null) args.put("source", source)
                client.callTool("get_activity_detail", args).also { activityCache[id] = it }
            }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    // ---------- Schlaf, Training ----------

    private fun loadCached(
        flow: MutableStateFlow<Load<JSONObject>>, key: String, force: Boolean, call: suspend () -> JSONObject,
    ) {
        viewModelScope.launch {
            val hadData = flow.value is Load.Ok
            if (!hadData) {
                val c = cached(key)
                flow.value = if (c != null) Load.Ok(c.first, refreshing = true, savedAt = c.second) else Load.Loading
            } else {
                flow.value = (flow.value as Load.Ok).copy(refreshing = true)
            }
            runCatching { call() }
                .onSuccess { flow.value = Load.Ok(it) }
                .onFailure { e ->
                    val cur = flow.value
                    flow.value = if (cur is Load.Ok) cur.copy(refreshing = false) else Load.Error(errMsg(e))
                }
        }
    }

    fun loadSleep(days: Int = sleepDays.value, force: Boolean = false) {
        if (!force && days == sleepDays.value && _sleep.value !is Load.Idle && _sleep.value !is Load.Error) return
        if (days != sleepDays.value) _sleep.value = Load.Loading
        sleepDays.value = days
        loadCached(_sleep, "sleep_$days", force) { fetch("sleep_$days", "get_sleep", JSONObject().put("days", days)) }
    }

    fun loadTraining(days: Int = trainingDays.value, force: Boolean = false) {
        if (!force && days == trainingDays.value && _training.value !is Load.Idle && _training.value !is Load.Error) return
        if (days != trainingDays.value) _training.value = Load.Loading
        trainingDays.value = days
        loadCached(_training, "training_$days", force) {
            fetch("training_$days", "get_analytics_summary", JSONObject().put("days", days))
        }
    }

    // ---------- Tools ----------

    fun loadTools(force: Boolean = false) {
        if (!force && _tools.value !is Load.Idle && _tools.value !is Load.Error) return
        viewModelScope.launch {
            if (_tools.value !is Load.Ok) {
                val c = cached("tools")?.first?.let(::toolsFromJson)
                _tools.value = if (c != null) Load.Ok(c, refreshing = true) else Load.Loading
            }
            runCatching {
                val list = client.listTools()
                val connected = runCatching {
                    ToolCatalog.parseConnected(client.callToolText("athletedata_subscription_status"))
                }.getOrDefault(emptySet())
                ToolsData(list, connected)
            }.onSuccess { d ->
                _tools.value = Load.Ok(d)
                withContext(Dispatchers.IO) { cache.put("tools", toolsToJson(d).toString()) }
            }.onFailure { e ->
                val cur = _tools.value
                _tools.value = if (cur is Load.Ok) cur.copy(refreshing = false) else Load.Error(errMsg(e))
            }
        }
    }

    private fun toolsToJson(d: ToolsData) = JSONObject()
        .put("connected", JSONArray(d.connected.toList()))
        .put("tools", JSONArray(d.tools.map {
            JSONObject().put("name", it.name).put("description", it.description).put("inputSchema", it.inputSchema)
        }))

    private fun toolsFromJson(o: JSONObject): ToolsData? = runCatching {
        val arr = o.getJSONArray("tools")
        val conn = o.optJSONArray("connected")
        ToolsData(
            (0 until arr.length()).map { i ->
                val t = arr.getJSONObject(i)
                ToolInfo(t.getString("name"), t.optString("description"), t.optJSONObject("inputSchema"))
            },
            (0 until (conn?.length() ?: 0)).map { conn!!.getString(it) }.toSet(),
        )
    }.getOrNull()

    fun runTool(name: String, argsJson: String) {
        _toolResult.value = Load.Loading
        viewModelScope.launch {
            _toolResult.value = runCatching {
                val args = if (argsJson.isBlank()) JSONObject() else JSONObject(argsJson)
                prettyJson(client.callToolText(name, args))
            }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    fun clearToolResult() { _toolResult.value = Load.Idle }
}

fun prettyJson(text: String): String = runCatching {
    when (val v = org.json.JSONTokener(text).nextValue()) {
        is JSONObject -> v.toString(2)
        is org.json.JSONArray -> v.toString(2)
        else -> text
    }
}.getOrDefault(text)
