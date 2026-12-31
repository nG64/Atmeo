package health.athletedata.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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

/** Trainingsplan (Montag dieser Woche bis +2 Wochen) und was davon auf der Uhr liegt ("datum|titel"). */
data class PlanData(val sessions: List<JSONObject>, val onWatch: Set<String>)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("athletedata", Context.MODE_PRIVATE)
    private val cache = DiskCache(app)

    val apiKey = MutableStateFlow(ApiKey.load(prefs))

    /** Demo-Modus: Beispieldaten statt athletedata, nichts wird gesendet oder zwischengespeichert. */
    val demo = MutableStateFlow(prefs.getBoolean(Demo.PREF, false))
    private val demoData by lazy { Demo.fromAssets(app) }
    val client = McpClient(apiKeyProvider = { apiKey.value }, sessionStore = PrefsSessionStore(prefs), demo = { if (demo.value) demoData else null })

    /** Startet die Demo. Danach die Activity mit frischem ViewModel neu aufbauen. */
    fun startDemo() {
        Demo.begin(prefs)
        demo.value = true
    }

    /** Beendet die Demo und stellt den Stand von vorher wieder her. Danach neu aufbauen. */
    fun endDemo() {
        Demo.end(prefs)
        demo.value = false
        onboarded.value = prefs.getBoolean("onboarded", false) || ApiKey.isSet(prefs)
    }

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
        // Eigener Key im Demo-Modus: Demo beenden, dann mit dem Key normal weiter
        if (demo.value && key.isNotBlank()) { endDemo(); prefs.edit().putBoolean("onboarded", true).apply(); onboarded.value = true }
        if (key.trim() != apiKey.value) saveApiKey(key)
        ns.save(prefs)
        notifySettings.value = ns
        health.athletedata.app.notify.Notifier.schedule(getApplication(), ns)
    }

    // ---------- Einrichtungs-Assistent ----------

    val onboarded = MutableStateFlow(prefs.getBoolean("onboarded", false) || ApiKey.isSet(prefs) || prefs.getBoolean(Demo.PREF, false))
    fun finishOnboarding() { prefs.edit().putBoolean("onboarded", true).apply(); onboarded.value = true }

    /** Kurze Tour auf „Heute“ nach der Einrichtung – einmalig. */
    /** Bestehende Nutzer sehen die neuen Seiten der Tour einmal nach dem Update. */
    private val tourUpdate = !prefs.getBoolean("tour_pending", false) && ApiKey.isSet(prefs) && prefs.getInt("tour_v", 0) < TOUR_VERSION
    val tourPending = MutableStateFlow(prefs.getBoolean("tour_pending", false) || tourUpdate)
    val tourOnlyNew = MutableStateFlow(tourUpdate)
    fun startTour() { prefs.edit().putBoolean("tour_pending", true).apply(); tourOnlyNew.value = false; tourPending.value = true }
    fun finishTour() { prefs.edit().putBoolean("tour_pending", false).putInt("tour_v", TOUR_VERSION).apply(); tourPending.value = false }

    /** Prüft einen API-Key, ohne ihn zu speichern: verbundene Apps oder Fehlermeldung. */
    fun checkKey(key: String, onResult: (Result<List<String>>) -> Unit) {
        viewModelScope.launch {
            val r = runCatching {
                val c = McpClient({ key.trim() })
                val text = c.callToolText("athletedata_subscription_status")
                Onboarding.connectedApps(text)
            }
            onResult(r.fold({ Result.success(it) }, { Result.failure(McpException(errMsg(it))) }))
        }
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
                    health.athletedata.app.notify.Channels.MORNING, 999, t("Benachrichtigungen funktionieren ✓", "Notifications are working ✓"),
                    t("Deine Bereitschaft für heute ist noch nicht berechnet.", "Your readiness for today hasn't been calculated yet."),
                )
            health.athletedata.app.notify.Notifier.show(getApplication(), msg)
        }
    }

    fun saveApiKey(key: String) {
        ApiKey.save(prefs, key)
        apiKey.value = key.trim()
        client.reset()
        cache.clear()
        activityCache.clear()
        _today.value = Load.Idle
        _sleep.value = Load.Idle
        _training.value = Load.Idle
        _tools.value = Load.Idle
        _allSessions.value = AllSessions.State()
        _minis.value = emptyMap()
        _lastNights.value = emptyMap(); nightKeys.clear()
        _ringItems.value = emptyMap(); _routeBook.value = RouteBook.State(); SeasonHistory.forgetRaces(prefs)
        trainingKit.reset(); raceKit.reset(); everydayKit.reset(); rouvyKit.reset()
    }

    private fun errMsg(t: Throwable) = t.message ?: t.javaClass.simpleName

    /** Ruft ein Tool auf und speichert die Antwort im Cache. */
    private suspend fun fetch(cacheKey: String, name: String, args: JSONObject = JSONObject()): JSONObject {
        val res = client.callTool(name, args)
        if (!demo.value) withContext(Dispatchers.IO) { cache.put(cacheKey, res.toString()) }
        return res
    }

    /** Verlauf einer Einheit; hat athletedata keinen, kommt er aus dem eigenen Garmin-Export. */
    private suspend fun stream(args: JSONObject): JSONObject { val res = client.callTool("get_activity_stream", args); return if (demo.value) res else withContext(Dispatchers.IO) { Tracks.fill(args, res) } }

    // ---------- Zusätzliche Seiten und ausgelagerte Funktionspakete ----------

    /** Stapel der zusätzlichen Seiten („name“ oder „name:argument“), die oberste ist sichtbar. */
    val extra = MutableStateFlow<List<String>>(emptyList())
    fun openExtra(key: String) = extra.update { if (it.lastOrNull() == key) it else it + key }
    fun closeExtra() = extra.update { it.dropLast(1) }
    fun closeExtras() { extra.value = emptyList() }
    val trainingKit by lazy { TrainingKit(this, prefs, viewModelScope) }
    val rideKit by lazy { RideKit(this, prefs, viewModelScope) }
    val rouvyKit by lazy { RouvyKit(this, prefs, viewModelScope) }
    val indoorKit by lazy { IndoorKit(this, prefs, viewModelScope) }
    val raceKit by lazy { RaceKit(this, prefs, viewModelScope) }
    val everydayKit by lazy { EverydayKit(this, prefs, viewModelScope) }

    /** Lesende Abfrage mit Zwischenspeicher; älter als [maxAgeMs] wird neu geholt. Ohne Netz gilt der alte Stand. */
    internal suspend fun ask(cacheKey: String, tool: String, args: JSONObject = JSONObject(), maxAgeMs: Long = 6 * 3600_000L): JSONObject {
        val old = cached(cacheKey); if (old != null && System.currentTimeMillis() - old.second < maxAgeMs) return old.first
        return try { fetch(cacheKey, tool, args) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { old?.first ?: throw e }
    }
    /** Einheit und Verlauf für die Funktionspakete; der Verlauf nutzt auch den eigenen Garmin-Export. */
    internal suspend fun detailOf(id: String, source: String?): JSONObject = detailById(id, source)
    internal suspend fun detailOn(date: String, name: String): JSONObject = detailByDate(date, name)
    internal suspend fun streamOf(id: String, source: String?, everySec: Int, channels: String = "lat,lng,watts,hr,cadence,velocity,altitude,distance"): JSONObject =
        stream(JSONObject().put("source_activity_id", id).put("channels", channels).put("sample_seconds", everySec).apply { source?.takeIf { it.isNotBlank() }?.let { put("source", it) } })

    private suspend fun cached(key: String): Pair<JSONObject, Long>? = if (demo.value) null else withContext(Dispatchers.IO) {
        cache.get(key)?.let { (txt, t) -> runCatching { JSONObject(txt) to t }.getOrNull() }
    }

    // ---------- Heute ----------

    private fun updateToday(refreshing: Boolean? = null, f: (TodayData) -> TodayData) {
        val cur = _today.value as? Load.Ok
        val base = cur?.value ?: TodayData(null, null, null, emptyList())
        _today.value = Load.Ok(f(base), refreshing ?: cur?.refreshing ?: true, cur?.savedAt)
    }

    private var todayJob: Job? = null

    /**
     * Der Plan meldet eine heutige Einheit als erledigt, die Einheiten-Liste kennt sie aber noch nicht
     * (z. B. Hevy kam zwischen den Abrufen an) → die Einheiten des Tages einmal neu laden.
     */
    private suspend fun refetchIfPlanAhead(day: java.time.LocalDate) {
        val d = (_today.value as? Load.Ok)?.value ?: return
        val missing = Today.linkedMissing(d.plan, d.activities, day.toString())
        if (missing.isEmpty() || missing.all { it in refetched }) return
        refetched += missing
        runCatching { fetch("activities", "get_activity_detail", JSONObject().put("date", day.toString())) }
            .onSuccess { v -> updateToday { it.copy(activities = v) } }
    }
    private val refetched = mutableSetOf<String>()

    /** Wann „Heute“ zuletzt frisch geladen wurde (0 = noch nie in dieser Sitzung). */
    private var todayLoadedAt = 0L

    /** Zurück in der App: „Heute“ still neu laden, wenn die Daten älter als [maxAgeMs] sind (z. B. neue Einheit seitdem). */
    fun refreshTodayIfStale(maxAgeMs: Long = 15 * 60_000L, now: Long = System.currentTimeMillis()) {
        if (todayLoadedAt == 0L || todayJob?.isActive == true || now - todayLoadedAt < maxAgeMs) return
        loadToday(force = true)
    }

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
            var fresh = false
            fun part(block: suspend () -> Unit) = launch {
                runCatching { block() }.onFailure { errors += errMsg(it) }
            }
            val jobs = listOf(
                part { val v = fetch("readiness", "get_readiness_today"); fresh = true; updateToday { it.copy(readiness = v) } },
                part { val v = fetch("pmc", "get_pmc_status"); fresh = true; updateToday { it.copy(pmc = v) } },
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
                    health.athletedata.app.widget.LastActivity.of(v)?.let { la ->
                        if (!Hidden.isHidden(la.id, la.date, la.name)) health.athletedata.app.widget.LastActivity.save(getApplication(), la)
                    }
                },
            )
            loadWarning()
            loadName()
            loadCalendar()
            loadWeather(force)
            jobs.joinAll()
            refetchIfPlanAhead(day)
            loadNutrition()
            loadMilestones()
            val last = (_today.value as? Load.Ok)
            val cur = last?.value
            if (cur == null || (cur.readiness == null && cur.pmc == null && errors.isNotEmpty())) {
                _today.value = Load.Error(errors.firstOrNull() ?: t("Keine Daten", "No data"))
            } else {
                if (fresh) todayLoadedAt = System.currentTimeMillis()
                _today.value = Load.Ok(cur.copy(errors = errors.distinct().take(2)), refreshing = false,
                    // Nichts Frisches geladen: Zeitstempel der gespeicherten Daten behalten, damit „Stand: …“ erscheint
                    savedAt = if (fresh) null else last.savedAt)
                scheduleMorningRetry(cur)
                prefetch()
                health.athletedata.app.widget.TodayWidget.refresh(getApplication())
            }
        }
    }

    private var morningRetry: Job? = null

    /** Fehlt die letzte Nacht noch oder ist sie vorläufig, lädt Heute nach einer Weile leise neu. */
    private fun scheduleMorningRetry(d: TodayData) {
        morningRetry?.cancel()
        val today = java.time.LocalDate.now()
        val min = MorningData.retryMinutes(MorningData.state(d.readiness, d.sleep, today.toString())) ?: return
        if (java.time.LocalTime.now().hour >= MorningData.GIVE_UP_HOUR) return // nachmittags kommt die Nacht nicht mehr
        morningRetry = viewModelScope.launch {
            kotlinx.coroutines.delay(min * 60_000)
            if (java.time.LocalDate.now() == today) loadToday(force = true)
        }
    }

    /** Lädt die anderen Tabs leise im Hintergrund vor. */
    private fun prefetch() {
        if (_daily.value is Load.Idle) loadDaily()
        if (_season.value is Load.Idle) loadSeason()
        if (_sleep.value is Load.Idle) loadSleep()
        if (_training.value is Load.Idle) loadTraining()
    }

    // ---------- Wetter & Frühwarnung ----------

    private val _weather = MutableStateFlow<Weather.Commute?>(null)
    /** Pendel-Wetter für heute (vor 9 Uhr) bzw. morgen. */
    val weather: StateFlow<Weather.Commute?> = _weather
    private val _warning = MutableStateFlow<Weather.Warning?>(null)
    /** Frühwarnung, nur wenn wirklich etwas auffällig ist. */
    val warning: StateFlow<Weather.Warning?> = _warning

    private val _forecast = MutableStateFlow<JSONObject?>(null)
    /** Vorhersage für zu Hause mit Stundenwerten, heute und morgen. */
    val forecast: StateFlow<JSONObject?> = _forecast

    private fun weatherDate(): String {
        val now = java.time.LocalDateTime.now()
        return (if (now.hour < 9) now.toLocalDate() else now.toLocalDate().plusDays(1)).toString()
    }

    private var weatherJob: Job? = null

    fun loadWeather(force: Boolean = false) {
        if (!force && (_weather.value != null || weatherJob?.isActive == true)) return
        weatherJob = viewModelScope.launch {
            cached("weather")?.first?.let { _forecast.value = it; _weather.value = Weather.commute(it, weatherDate()); _now.value = Greeting.now(it) }
            runCatching {
                val ctx = cached("location")?.first ?: fetch("location", "get_athlete_context",
                    JSONObject().put("include_metrics", false).put("topics", JSONArray().put("location")))
                val place = Weather.place(ctx) ?: return@runCatching
                val args = JSONObject().put("units", "metric").put("forecast_days", 2).put("include_hourly", true)
                if (place.lat != null && place.lon != null) args.put("latitude", place.lat).put("longitude", place.lon)
                else args.put("location", place.city)
                val f = fetch("weather", "get_weather_forecast", args); _forecast.value = f
                _weather.value = Weather.commute(f, weatherDate())
                _now.value = Greeting.now(f)
            }
        }
    }

    /** Warnung für heute ausblenden; eine andere Warnung oder ein neuer Tag zeigt sie wieder. */
    fun dismissWarning() {
        val w = _warning.value ?: return
        prefs.edit().putString("warn_dismissed", Weather.dismissKey(w, java.time.LocalDate.now().toString())).apply()
        _warning.value = null
    }

    fun loadWarning() {
        viewModelScope.launch {
            runCatching {
                val a = fetch("anomalies", "get_anomalies", JSONObject().put("days", 7))
                val today = java.time.LocalDate.now().toString()
                _warning.value = Weather.warning(a, today)?.takeUnless { prefs.getString("warn_dismissed", null) == Weather.dismissKey(it, today) }
            }
        }
    }

    // ---------- Plan ----------

    private val _plan = MutableStateFlow<Load<PlanData>>(Load.Idle)
    val plan: StateFlow<Load<PlanData>> = _plan

    private fun planData(plan: JSONObject?, watch: JSONObject?): PlanData {
        val arr = plan?.optJSONArray("sessions") ?: JSONArray()
        val w = watch?.optJSONArray("workouts") ?: JSONArray()
        return PlanData(
            arr.objects().sortedBy { it.optString("date") },
            w.objects().map { "${it.optString("date")}|${it.optString("title")}" }.toSet(),
        )
    }

    fun loadPlan(force: Boolean = false) {
        if (!force && _plan.value !is Load.Idle && _plan.value !is Load.Error) return
        viewModelScope.launch {
            if (_plan.value !is Load.Ok) {
                val p = cached("plan_weeks")?.first
                _plan.value = if (p != null) Load.Ok(planData(p, cached("watch")?.first), refreshing = true) else Load.Loading
            } else _plan.value = (_plan.value as Load.Ok).copy(refreshing = true)
            val today = java.time.LocalDate.now()
            val from = Season.monday(today)
            runCatching {
                val p = fetch("plan_weeks", "get_planned_workouts",
                    JSONObject().put("start_date", from.toString()).put("end_date", today.plusDays(13).toString()))
                val w = runCatching { fetch("watch", "list_workouts_on_watch") }.getOrNull()
                planData(p, w)
            }.onSuccess { _plan.value = Load.Ok(it); health.athletedata.app.widget.refreshWeekWidget(getApplication()) }
                .onFailure { e ->
                    val cur = _plan.value
                    _plan.value = if (cur is Load.Ok) cur.copy(refreshing = false) else Load.Error(errMsg(e))
                }
        }
    }

    // ---------- Hitze-Vorbereitung ----------

    data class Heat(val race: Race, val from: java.time.LocalDate, val to: java.time.LocalDate, val sessions: List<HeatPrep.Session>,
                    val indoor: Boolean, val loading: Boolean = false)
    private val _heat = MutableStateFlow<Heat?>(null)
    val heat: StateFlow<Heat?> = _heat
    private var heatManual = HeatPrep.loadManual(prefs)

    fun loadHeat(r: Race) {
        val today = java.time.LocalDate.now()
        val (from, to) = HeatPrep.window(r.date)
        val indoor = prefs.getBoolean("heat_indoor", false)
        val base = Heat(r, from, to, HeatPrep.sessions(null, emptyMap(), heatManual, from, to, indoor), indoor, loading = !today.isBefore(from))
        if (_heat.value?.race != r || _heat.value?.indoor != indoor) _heat.value = base
        if (today.isBefore(from) || today.isAfter(r.date)) { _heat.value = base.copy(loading = false); return }
        viewModelScope.launch {
            val end = minOf(today, to)
            val sessions = runCatching {
                fetch("heat_sessions", "analyze_pattern", JSONObject().put("view", "sessions").put("start", from.toString()).put("end", end.toString()))
            }.getOrNull()
            val place = runCatching { Weather.place(cached("location")?.first ?: fetch("location", "get_athlete_context",
                JSONObject().put("include_metrics", false).put("topics", JSONArray().put("location")))) }.getOrNull()
            val weather = place?.let { pl ->
                val args = JSONObject().put("start_date", from.toString()).put("end_date", end.toString()).put("units", "metric")
                if (pl.lat != null && pl.lon != null) args.put("latitude", pl.lat).put("longitude", pl.lon) else args.put("location", pl.city)
                runCatching { fetch("heat_weather", "get_historical_weather", args) }.getOrNull()
            }
            _heat.value = Heat(r, from, to, HeatPrep.sessions(sessions, HeatPrep.dailyMax(weather), heatManual, from, to, indoor), indoor)
        }
    }

    fun addHeatManual(label: String) {
        heatManual = heatManual + HeatPrep.Session(java.time.LocalDate.now().toString(), label, t("eingetragen", "logged"))
        HeatPrep.saveManual(prefs, heatManual); _heat.value?.race?.let { loadHeat(it) }
    }

    fun setHeatIndoor(on: Boolean) { prefs.edit().putBoolean("heat_indoor", on).apply(); _heat.value?.race?.let { loadHeat(it) } }

    // ---------- Rennbericht ----------

    private val _raceSessions = MutableStateFlow<Map<String, JSONObject>>(emptyMap())
    /** Einheiten am Renntag (analyze_pattern sessions), je Datum. */
    val raceSessions: StateFlow<Map<String, JSONObject>> = _raceSessions

    fun loadRaceSessions(races: List<Race>) {
        races.forEach { r ->
            val d = r.date.toString()
            if (_raceSessions.value.containsKey(d)) return@forEach
            viewModelScope.launch {
                runCatching {
                    cached("race_$d")?.first ?: fetch("race_$d", "analyze_pattern", JSONObject().put("view", "sessions").put("start", d).put("end", d))
                }.onSuccess { _raceSessions.value = _raceSessions.value + (d to it) }
            }
        }
    }

    // ---------- Wunschgewicht ----------

    /** Optionaler Bereich fürs Wunschgewicht (kg), lokal gespeichert. */
    val weightTarget = MutableStateFlow(prefs.getString("weight_target", null)?.split("-")?.mapNotNull { it.toDoubleOrNull() }
        ?.takeIf { it.size == 2 }?.let { it[0] to it[1] })
    fun saveWeightTarget(r: Pair<Double, Double>?) {
        prefs.edit().apply { if (r == null) remove("weight_target") else putString("weight_target", "${r.first}-${r.second}") }.apply()
        weightTarget.value = r
    }

    // ---------- Befinden (Notizen) ----------

    private val _notes = MutableStateFlow(Notes.load(prefs))
    val notes: StateFlow<List<Notes.Note>> = _notes

    /**
     * Speichert die Notiz lokal (ein Eintrag pro Thema und Tag – ein zweites Speichern ändert den heutigen) und schickt sie
     * auf Wunsch als Coaching-Notiz an athletedata, aber nur wenn sich Stärke oder Text wirklich geändert haben.
     */
    fun addNote(n: Notes.Note, send: Boolean) {
        val previous = Notes.previous(_notes.value, n)
        val (list, old) = Notes.upsert(_notes.value, n)
        val changed = Notes.changed(old, n)
        _notes.value = if (!changed && old?.synced == true) list.map { if (it.id == n.id) it.copy(synced = true) else it } else list
        Notes.save(prefs, _notes.value)
        if (!send || !changed) return
        viewModelScope.launch {
            runCatching { client.callTool("coaching_note_create", Notes.coachingArgs(n, previous)) }.onSuccess {
                _notes.value = _notes.value.map { if (it.id == n.id) it.copy(synced = true) else it }
                Notes.save(prefs, _notes.value)
            }
        }
    }

    fun removeNote(n: Notes.Note) { _notes.value = _notes.value - n; Notes.save(prefs, _notes.value) }

    // ---------- Auf die Uhr senden ----------

    private val _push = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Status je Einheit (Schlüssel WatchPush.key): "sending", "ok" oder eine Fehlermeldung. */
    val push: StateFlow<Map<String, String>> = _push

    fun pushToWatch(session: JSONObject) {
        val args = WatchPush.args(session) ?: return
        val key = WatchPush.key(session)
        if (_push.value[key] == "sending") return
        _push.value = _push.value + (key to "sending")
        viewModelScope.launch {
            val result = runCatching { client.callTool("push_workout_to_watch", args) }.recoverCatching { e ->
                if (!WatchPush.isFull(e.message)) throw e
                // Uhr voll: vergangene Workouts entfernen und noch einmal senden
                val old = client.callTool("list_workouts_on_watch", JSONObject().put("only_past", true))
                WatchPush.staleIds(old).forEach { (id, date) ->
                    runCatching { client.callTool("delete_workout_from_watch", JSONObject().put("workout_id", id).put("date", date)) }
                }
                client.callTool("push_workout_to_watch", args)
            }
            _push.value = _push.value + (key to result.fold({ "ok" }, { errMsg(it) }))
            if (result.isSuccess) loadPlan(force = true)
        }
    }

    /** Status des Tauschs je alter Einheit (WatchPush.key): "sending", "ok" oder Fehlermeldung. */
    val swapStatus = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Schickt die Alternative auf die Uhr und entfernt die alte Einheit dort; der Plan bei athletedata bleibt. */
    fun swapSession(old: JSONObject, alt: JSONObject) {
        val key = WatchPush.key(old)
        val args = WatchPush.args(alt) ?: return
        if (swapStatus.value[key] == "sending") return
        swapStatus.value = swapStatus.value + (key to "sending")
        viewModelScope.launch {
            val r = runCatching {
                client.callTool("push_workout_to_watch", args)
                val list = runCatching { client.callTool("list_workouts_on_watch") }.getOrNull()
                SessionSwap.watchId(list, old)?.let { id ->
                    runCatching { client.callTool("delete_workout_from_watch", JSONObject().put("workout_id", id).put("date", old.optString("date"))) }
                }
            }
            swapStatus.value = swapStatus.value + (key to r.fold({ "ok" }, { errMsg(it) }))
            if (r.isSuccess) loadPlan(force = true)
        }
    }

    // ---------- Fortschritt ----------

    /** Bereiche im Fortschritt-Tab; jeder lädt erst, wenn er geöffnet wird. */
    val progressSection = MutableStateFlow(0)
    /** Geöffneter Wert unter „Körper und Trends“ (Name aus Trend, „WEIGHT:edit“ = Wunschgewicht), null = Liste. */
    val trendOpen = MutableStateFlow<String?>(null)
    private val _sportSessions = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    /** Einheiten einer Sportart im Zeitraum (analyze_pattern sessions). */
    val sportSessions: StateFlow<Load<JSONObject>> = _sportSessions

    /** Welche Liste gerade in [sportSessions] steht und seit wann. */
    private var sportShown = "" to 0L

    /** Dieselbe Liste bleibt beim Zurückkommen aus einer Einheit stehen und lädt erst nach 2 Minuten oder mit [force] neu. */
    fun loadSportSessions(sport: String, days: Int, force: Boolean = false) {
        val key = "sessions_${sport}_$days"
        val shown = (_sportSessions.value as? Load.Ok)?.takeIf { sportShown.first == key }
        if (shown != null && !force && (shown.refreshing || System.currentTimeMillis() - sportShown.second < 120_000)) return
        sportShown = key to 0L
        _sportSessions.value = shown?.copy(refreshing = true) ?: Load.Loading
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            if (shown == null) cached(key)?.let { if (sportShown.first == key) _sportSessions.value = Load.Ok(it.first, refreshing = true) }
            val got = runCatching {
                fetch(key, "analyze_pattern", JSONObject().put("view", "sessions")
                    .put("group", JSONObject().put("sport", sport))
                    .put("start", today.minusDays(days.toLong() - 1).toString()).put("end", today.toString()))
            }
            // Inzwischen eine andere Sportart offen
            if (sportShown.first != key) return@launch
            _sportSessions.value = got.fold({ sportShown = key to System.currentTimeMillis(); Load.Ok(it) }, { e ->
                (_sportSessions.value as? Load.Ok)?.copy(refreshing = false) ?: Load.Error(errMsg(e))
            })
        }
    }
    // ---------- Alle Einheiten ----------

    private val _allSessions = MutableStateFlow(AllSessions.State())
    val allSessions: StateFlow<AllSessions.State> = _allSessions

    /**
     * Ohne [more]: die letzten 3 Monate (neu, wenn älter als 2 Minuten); ältere Abschnitte bleiben stehen.
     * Mit [more]: die 3 Monate vor dem ältesten geladenen Abschnitt dazu.
     */
    fun loadAllSessions(more: Boolean = false, force: Boolean = false) {
        val cur = _allSessions.value
        if (cur.loading || more && (cur.oldest == null || cur.done)) return
        if (!more && !force && cur.error == null && cur.oldest != null && System.currentTimeMillis() - cur.loadedAt < 120_000) return
        val (start, end) = AllSessions.chunk(if (more) cur.oldest!!.minusDays(1) else java.time.LocalDate.now())
        _allSessions.value = cur.copy(loading = true, error = null)
        viewModelScope.launch {
            val recentKey = "all_sessions_recent"
            if (!more && cur.list.isEmpty()) cached(recentKey)?.let { (c, _) ->
                _allSessions.value = _allSessions.value.copy(list = Progress.sessions(c), oldest = start)
            }
            val args = JSONObject().put("view", "sessions").put("start", start.toString()).put("end", end.toString())
            runCatching { if (more) client.callTool("analyze_pattern", args) else fetch(recentKey, "analyze_pattern", args) }.fold({ res ->
                val got = Progress.sessions(res)
                val now = _allSessions.value
                _allSessions.value = now.copy(
                    list = AllSessions.merge(if (more) now.list else cur.list, got, start, end),
                    oldest = minOf(now.oldest ?: start, start),
                    loading = false,
                    emptyRuns = if (!more) now.emptyRuns else if (got.isEmpty()) now.emptyRuns + 1 else 0,
                    loadedAt = if (more) now.loadedAt else System.currentTimeMillis(),
                )
            }, { e -> _allSessions.value = _allSessions.value.copy(loading = false, error = errMsg(e)) })
        }
    }

    // ---------- Schlüsseleinheiten ----------

    private val _keySessions = MutableStateFlow(KeySessions.State())
    val keySessions: StateFlow<KeySessions.State> = _keySessions
    private var keyJob: Job? = null

    /** Sieht Rad- und Laufeinheiten der letzten sechs Monate auf Intervalle durch; schon Bekanntes kommt aus dem Speicher. */
    fun loadKeySessions(force: Boolean = false) {
        if (keyJob?.isActive == true || _keySessions.value.started && !force) return
        keyJob = viewModelScope.launch {
            _keySessions.value = _keySessions.value.copy(loading = true, started = true, error = null)
            val known = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<KeySessions.Entry>>()
            withContext(Dispatchers.IO) { KeySessions.read(cached("key_sessions")?.first) }.forEach { (k, v) -> known[k] = java.util.Optional.ofNullable(v) }
            val today = java.time.LocalDate.now(); loadAllSessions()
            withTimeoutOrNull(30_000) { _allSessions.first { !it.loading } }
            // Sechs Monate Liste reichen; ältere Abschnitte nachladen
            repeat(2) { val s = _allSessions.value; if (s.error == null && !s.done && s.oldest?.isAfter(today.minusMonths(6)) == true) { loadAllSessions(more = true); withTimeoutOrNull(30_000) { _allSessions.first { !it.loading } } } }
            val all = _allSessions.value
            if (all.list.isEmpty() && all.error != null) { _keySessions.value = _keySessions.value.copy(loading = false, started = false, error = all.error); return@launch }
            val list = KeySessions.candidates(all.list.filterNot { Hidden.isHidden(null, it.date, it.name, Hidden.entries.value) }, today)
            fun key(s: Progress.Session) = "${s.date.take(10)}|${s.name}"
            fun show(loading: Boolean) { _keySessions.value = KeySessions.State(list.mapNotNull { known[key(it)]?.orElse(null) }.distinct(), list.count { known.containsKey(key(it)) }, list.size, loading, true) }
            show(true)
            val gate = kotlinx.coroutines.sync.Semaphore(3)
            coroutineScope { list.filter { !known.containsKey(key(it)) }.forEach { s -> launch { gate.withPermit {
                // Von heute fehlen Runden manchmal noch: erst ab morgen merken
                try { val d = detailByDate(s.date.take(10), s.name); known[key(s)] = java.util.Optional.ofNullable(withContext(Dispatchers.Default) { KeySessions.of(d) }); show(true) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
            } } } }
            show(false)
            withContext(Dispatchers.IO) { cache.put("key_sessions", KeySessions.save(known.filterKeys { !it.startsWith(today.toString()) }.mapValues { it.value.orElse(null) })) }
        }
    }

    // ---------- Wetter zur Einheit ----------

    private val _sessionWeather = MutableStateFlow<Map<String, SessionWeather.At?>>(emptyMap())
    val sessionWeather: StateFlow<Map<String, SessionWeather.At?>> = _sessionWeather

    /** Wetter am Start der Einheit; nur draußen mit GPS. */
    fun loadSessionWeather(a: JSONObject?) {
        val id = a?.optString("sourceActivityId")?.ifBlank { null } ?: return; if (id in _sessionWeather.value) return
        val lat = a.optDouble("startLat").takeIf { !it.isNaN() } ?: return; val lng = a.optDouble("startLng").takeIf { !it.isNaN() } ?: a.optDouble("startLon").takeIf { !it.isNaN() } ?: return
        val start = a.optDouble("startTimeSec").takeIf { !it.isNaN() && it > 0 }?.toLong() ?: return; val sec = Units.seconds(a) ?: return
        viewModelScope.launch {
            val day = java.time.Instant.ofEpochSecond(start).atZone(java.time.ZoneId.systemDefault()).toLocalDate(); val end = java.time.Instant.ofEpochSecond(start + sec.toLong()).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            // Auf etwa einen Kilometer gerundet: genauer muss der Wetterdienst nicht wissen, wo es losging
            val la = Math.round(lat * 100) / 100.0; val ln = Math.round(lng * 100) / 100.0; val key = "hour_weather_${day}_${la}_$ln"
            val j = try { cached(key)?.first ?: fetch(key, "get_historical_weather", JSONObject().put("start_date", day.toString()).put("end_date", end.toString()).put("latitude", la).put("longitude", ln).put("units", "metric").put("include_hourly", true)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
            _sessionWeather.update { it + (id to SessionWeather.of(j, start, sec)) }
        }
    }

    private val _curves = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val curves: StateFlow<Load<JSONObject>> = _curves
    private val _strength = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val strength: StateFlow<Load<JSONObject>> = _strength
    private val _routes = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val routes: StateFlow<Load<JSONObject>> = _routes
    /** Runde, die der Tab „Strecken“ gleich öffnen soll („Name|km“). */
    val routeOpen = MutableStateFlow<String?>(null)
    /** Das Streckenbuch, soweit es ohne Laden da ist; in der Demo immer. */
    suspend fun routeBook(): List<Progress.Route> = withContext(Dispatchers.Default) { runCatching {
        Progress.routes((_routes.value as? Load.Ok)?.value ?: cached("routes")?.first ?: if (demo.value) client.callTool("garmin_get_activities", JSONObject().put("start_date", java.time.LocalDate.now().minusYears(1).toString()).put("end_date", java.time.LocalDate.now().toString()).put("limit", 500)) else null)
    }.getOrDefault(emptyList()) }

    // ---------- Auswertungen: 80/20, Belastungsbalance, Effizienz ----------

    private val _analysis = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    /** {intensity, balance, efficiency} – jeder Teil fehlt, wenn sein Aufruf scheitert. */
    val analysis: StateFlow<Load<JSONObject>> = _analysis
    private var analysisDays = 0

    fun loadAnalysis(days: Int = trainingDays.value, force: Boolean = false) {
        if (!force && days == analysisDays && _analysis.value !is Load.Idle && _analysis.value !is Load.Error) return
        if (days != analysisDays) _analysis.value = Load.Idle
        analysisDays = days
        val key = "analysis_$days"
        loadCached(_analysis, key, force) {
            coroutineScope {
                val weeks = (days / 7).coerceIn(2, 52)
                val i = async { runCatching { client.callTool("get_intensity_distribution", JSONObject().put("weeks", weeks)) }.getOrNull() }
                val b = async { runCatching { client.callTool("get_load_balance", JSONObject().put("days", days.coerceIn(7, 90))) }.getOrNull() }
                val e = async { runCatching { client.callTool("get_efficiency_trend", JSONObject().put("weeks", weeks.coerceAtLeast(12))) }.getOrNull() }
                val o = JSONObject()
                i.await()?.let { o.put("intensity", it) }; b.await()?.let { o.put("balance", it) }; e.await()?.let { o.put("efficiency", it) }
                if (o.length() == 0) throw McpException(t("Keine Auswertung verfügbar", "No analysis available"))
                withContext(Dispatchers.IO) { cache.put(key, o.toString()) }
                o
            }
        }
    }

    // ---------- Was dir guttut: Muster vom Server ----------

    private val _patterns = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    /** {late, long, hard, strength, weekday, scatter} – jeder Teil fehlt, wenn sein Aufruf scheitert. */
    val patterns: StateFlow<Load<JSONObject>> = _patterns

    fun loadPatterns(force: Boolean = false) = loadCachedOnce(_patterns, "patterns", force) {
        coroutineScope {
            fun call(k: String, tool: String, a: JSONObject) = k to async { runCatching { client.callTool(tool, a) }.getOrNull() }
            fun y(f: String) = JSONObject().put("field", f)
            val calls = listOf(
                call("late", "analyze_pattern", JSONObject().put("view", "compare").put("days", 365).put("y", y("hrv"))
                    .put("group", JSONObject().put("kind", "late_bedtime").put("minutes_late", 60))),
                call("long", "analyze_pattern", JSONObject().put("view", "compare").put("days", 365).put("y", y("hrv"))
                    .put("group", JSONObject().put("min_minutes", 90)).put("lag_days", 1)),
                call("hard", "analyze_dose_response", JSONObject().put("stimulus_type", "high_intensity_session").put("response_metric", "hrv").put("lookback_days", 365)),
                call("strength", "analyze_dose_response", JSONObject().put("stimulus_type", "strength").put("response_metric", "hrv").put("lookback_days", 365)),
                call("weekday", "analyze_pattern", JSONObject().put("view", "weekday").put("days", 180).put("y", y("sleep_hours"))),
                call("scatter", "analyze_pattern", JSONObject().put("view", "scatter").put("days", 365).put("x", y("sleep_hours")).put("y", y("hrv"))),
            )
            val o = JSONObject()
            calls.forEach { (k, d) -> d.await()?.let { o.put(k, it) } }
            if (o.length() == 0) throw McpException(t("Keine Muster verfügbar", "No patterns available"))
            withContext(Dispatchers.IO) { cache.put("patterns", o.toString()) }
            o
        }
    }

    // ---------- Daten-Check ----------

    private val _dataCheck = MutableStateFlow<DataCheck.Result?>(null)
    /** Liefern alle Quellen noch? null = noch nicht geprüft. */
    val dataCheck: StateFlow<DataCheck.Result?> = _dataCheck
    private var dataCheckAt = 0L
    /** Ausgeblendeter Hinweis (Fingerabdruck der Warnungen) – kommt wieder, sobald sich etwas ändert. */
    val dataCheckHidden = MutableStateFlow(prefs.getString("data_check_hidden", "").orEmpty())
    fun dismissDataCheck(r: DataCheck.Result) {
        val k = dataCheckKey(r); prefs.edit().putString("data_check_hidden", k).apply(); dataCheckHidden.value = k
    }
    fun dataCheckKey(r: DataCheck.Result) = r.alerts.joinToString("|") { it.text }.hashCode().toString()

    fun loadDataCheck(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - dataCheckAt < 3 * 3_600_000L) return
        dataCheckAt = System.currentTimeMillis()
        viewModelScope.launch {
            coroutineScope {
                val s = async { runCatching { client.callTool("get_connection_status", JSONObject()) }.getOrNull() }
                val c = async { runCatching { client.callTool("get_data_coverage", JSONObject().put("days", 28)) }.getOrNull() }
                val st = s.await()
                if (st == null) { dataCheckAt = 0L; return@coroutineScope }
                _dataCheck.value = DataCheck.check(st, c.await(), java.time.LocalDate.now())
            }
        }
    }

    // ---------- Ziel-Check ----------

    private val _goalCheck = MutableStateFlow<Load<Analysis.GoalResult>>(Load.Idle)
    val goalCheck: StateFlow<Load<Analysis.GoalResult>> = _goalCheck

    fun checkGoal(m: Analysis.GoalMetric, current: Double, target: Double, weeks: Int) {
        _goalCheck.value = Load.Loading
        viewModelScope.launch {
            val r = runCatching {
                client.callTool("reality_check_goal", JSONObject().put("goal_metric", m.tool)
                    .put("current_value", Analysis.formatGoalValue(m, current).replace(" ", ""))
                    .put("target_value", Analysis.formatGoalValue(m, target).replace(" ", "")).put("timeframe_weeks", weeks))
            }.getOrNull()
            // Die Einordnung rechnet die App selbst; ohne Antwort fehlen nur die Belege aus den Daten.
            _goalCheck.value = Load.Ok(Analysis.goalCheck(m, current, target, weeks, r))
        }
    }
    fun resetGoalCheck() { _goalCheck.value = Load.Idle }

    // ---------- Offizielle Rennergebnisse ----------

    val resultsName = MutableStateFlow(prefs.getString("results_name", null) ?: prefs.getString("first_name", null).orEmpty())
    private val _raceResult = MutableStateFlow<Load<List<Analysis.RaceResult>>>(Load.Idle)
    val raceResult: StateFlow<Load<List<Analysis.RaceResult>>> = _raceResult

    fun lookupRaceResult(name: String, event: String, year: Int) {
        prefs.edit().putString("results_name", name.trim()).apply(); resultsName.value = name.trim()
        _raceResult.value = Load.Loading
        viewModelScope.launch {
            _raceResult.value = runCatching {
                client.callToolText("race_results_lookup", JSONObject().put("athlete_name", name.trim()).put("event", event.trim()).put("year", year))
            }.fold({ Load.Ok(Analysis.results(it)) }, { Load.Error(errMsg(it)) })
        }
    }
    fun resetRaceResult() { _raceResult.value = Load.Idle }

    fun loadProgress(force: Boolean = false) {
        when (progressSection.value) {
            0 -> { loadTraining(force = force); loadSeason(); loadAnalysis(force = force) }
            1 -> { loadSwimBests(force); loadPerf() }
        }
        when (progressSection.value) {
            1 -> loadCachedOnce(_curves, "curves", force) {
                val o = JSONObject()
                runCatching { o.put("power90", client.callTool("get_power_curve", JSONObject().put("window_days", 90))) }
                runCatching { o.put("power365", client.callTool("get_power_curve", JSONObject().put("window_days", 365))) }
                runCatching { o.put("pace90", client.callTool("get_pace_curve", JSONObject().put("window_days", 90))) }
                runCatching { o.put("pace365", client.callTool("get_pace_curve", JSONObject().put("window_days", 365))) }
                if (o.length() == 0) throw McpException(t("Keine Bestwerte verfügbar", "No bests available"))
                withContext(Dispatchers.IO) { cache.put("curves", o.toString()) }
                o
            }
            2 -> loadCachedOnce(_strength, "hevy", force) {
                // Hevy liefert max. 10 Workouts pro Seite – 3 Seiten ≈ die letzten 30 Krafteinheiten
                val all = JSONArray()
                for (page in 1..3) {
                    suspend fun ask(p: Int, n: Int) = runCatching { client.callTool("hevy_get_workouts", JSONObject().put("page", p).put("pageSize", n)) }.getOrNull()
                    val r = ask(page, 10) ?: break
                    // Umfangreiche Einheiten kürzt der Server: dieselben zehn dann in zwei Hälften holen
                    val parts = if (r.optString("result_truncated").isBlank()) listOf(r) else listOf(ask(page * 2 - 1, 5), ask(page * 2, 5)).let { h -> if (h.all { it != null }) h.filterNotNull() else listOf(r) }
                    parts.forEach { p -> p.optJSONArray("workouts").objects().forEach { all.put(it) } }
                    if (page >= r.optInt("page_count", 1)) break
                }
                JSONObject().put("workouts", all).also { withContext(Dispatchers.IO) { cache.put("hevy", it.toString()) } }
            }
            5 -> { loadTrends(force); loadSeason(force); loadPerf() }
            6 -> { loadTrends(force); loadPatterns(force) }
            4 -> loadCachedOnce(_routes, "routes", force) {
                // Zwölf Monate in Stücken: Eine Antwort enthält höchstens 500 Einheiten
                val today = java.time.LocalDate.now(); val all = JSONArray()
                val parts = coroutineScope { RouteBook.chunks(today.minusYears(1).plusDays(1), today).map { (a, b) -> async { a to runCatching {
                    client.callTool("garmin_get_activities", JSONObject().put("start_date", a.toString()).put("end_date", b.toString()).put("limit", 500)) } } }.awaitAll() }
                // Ohne die letzten Monate lohnt es nicht; ältere Lücken fallen nur im Verlauf auf
                parts.first().second.getOrThrow()
                parts.forEach { (_, r) -> r.getOrNull()?.optJSONArray("activities").objects().forEach { all.put(it) } }
                JSONObject().put("activities", all).also { if (!demo.value) withContext(Dispatchers.IO) { cache.put("routes", it.toString()) } }
            }
            7 -> loadGear(force)
        }
    }

    // ---------- Material ----------

    data class GearState(val trips: List<Gear.Trip> = emptyList(), val loading: Boolean = false, val error: String? = null, /** Ab hier sind die Fahrten geladen. */ val from: java.time.LocalDate? = null, val at: Long = 0)
    private val _gear = MutableStateFlow(GearState())
    val gear: StateFlow<GearState> = _gear

    /** Fahrten und Läufe seit dem ältesten Teil im Einsatz; ohne Material wird nichts geladen. */
    fun loadGear(force: Boolean = false) {
        val from = Gear.items.value.minOfOrNull { it.from }?.let { maxOf(it, java.time.LocalDate.now().minusYears(3)) } ?: return
        val cur = _gear.value; if (cur.loading || !force && cur.error == null && cur.from != null && cur.from <= from && System.currentTimeMillis() - cur.at < 30 * 60_000) return
        _gear.value = cur.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                if (cur.from == null) cached("gear_sessions")?.first?.let { c -> _gear.update { it.copy(trips = Gear.trips(Progress.sessions(c))) } }
                val all = JSONArray()
                for ((a, b) in RouteBook.chunks(from, java.time.LocalDate.now())) client.callTool("analyze_pattern", JSONObject().put("view", "sessions").put("start", a.toString()).put("end", b.toString()))
                    .optJSONArray("sessions").objects().forEach { all.put(it) }
                val o = JSONObject().put("sessions", all); if (!demo.value) withContext(Dispatchers.IO) { cache.put("gear_sessions", o.toString()) }
                _gear.value = GearState(Gear.trips(Progress.sessions(o)), from = from, at = System.currentTimeMillis())
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { _gear.update { it.copy(loading = false, error = errMsg(e)) } }
        }
    }

    // ---------- Schwimm-Bestzeiten ----------

    private val _swimBests = MutableStateFlow<SwimBests.Summary?>(null)
    /** Bestzeiten aus den Bahnen der Schwimmeinheiten der letzten 12 Monate (null = noch nichts geladen). */
    val swimBests: StateFlow<SwimBests.Summary?> = _swimBests
    private var swimJob: kotlinx.coroutines.Job? = null

    fun loadSwimBests(force: Boolean = false) {
        if (swimJob?.isActive == true || (!force && _swimBests.value?.let { it.loaded >= it.total } == true)) return
        swimJob = viewModelScope.launch {
            val today = java.time.LocalDate.now()
            cached("swim_summary")?.first?.optJSONArray("swims")?.let { a ->
                val list = a.objects().map { SwimBests.Swim.fromJson(it) }
                if (_swimBests.value == null) _swimBests.value = SwimBests.summary(list, today, 0, 1)
            }
            runCatching {
                val sessions = fetch("swim_sessions_365", "analyze_pattern", JSONObject().put("view", "sessions")
                    .put("group", JSONObject().put("sport", "swim"))
                    .put("start", today.minusDays(364).toString()).put("end", today.toString()))
                val dates = sessions.optJSONArray("sessions")?.let { a -> a.objects().map { it.optString("date") } }
                    .orEmpty().filter { it.isNotBlank() }.distinct()
                val got = java.util.concurrent.ConcurrentHashMap<String, List<SwimBests.Swim>>()
                val done = java.util.concurrent.atomic.AtomicInteger()
                fun publish() { _swimBests.value = SwimBests.summary(got.values.flatten(), today, done.get(), dates.size) }
                val gate = kotlinx.coroutines.sync.Semaphore(4)
                kotlinx.coroutines.coroutineScope {
                    dates.forEach { date ->
                        launch {
                            gate.acquire()
                            try {
                                val key = "swimlen_$date"
                                // Vergangene Einheiten ändern sich nicht mehr: dauerhaft aus dem Cache
                                val hit = cached(key)?.takeIf { date < today.minusDays(1).toString() }?.first
                                val swims = hit?.optJSONArray("swims")?.let { a -> a.objects().map { SwimBests.Swim.fromJson(it) } } ?: run {
                                    val d = client.callTool("get_activity_detail", JSONObject().put("date", date))
                                    val list = mutableListOf<SwimBests.Swim>()
                                    SwimBests.parse(d)?.let { list += it }
                                    d.optJSONArray("other_activities_on_date")?.let { o ->
                                        o.objects().filter { it.optString("sport_type").equals("Swim", true) }.forEach { x ->
                                            runCatching {
                                                SwimBests.parse(client.callTool("get_activity_detail", JSONObject()
                                                    .put("source", x.optString("source")).put("source_activity_id", x.optString("source_activity_id"))))
                                            }.getOrNull()?.let { list += it }
                                        }
                                    }
                                    withContext(Dispatchers.IO) { cache.put(key, JSONObject().put("swims", JSONArray(list.map { it.toJson() })).toString()) }
                                    list
                                }
                                got[date] = swims
                            } catch (_: Exception) {
                            } finally { done.incrementAndGet(); gate.release(); publish() }
                        }
                    }
                }
                publish()
                withContext(Dispatchers.IO) { cache.put("swim_summary", JSONObject().put("swims", JSONArray(got.values.flatten().map { it.toJson() })).toString()) }
            }
            if (_swimBests.value == null) _swimBests.value = SwimBests.summary(emptyList(), today, 0, 0)
        }
    }

    private fun loadCachedOnce(flow: MutableStateFlow<Load<JSONObject>>, key: String, force: Boolean, call: suspend () -> JSONObject) {
        if (!force && flow.value !is Load.Idle && flow.value !is Load.Error) return
        loadCached(flow, key, force, call)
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
        val name = o.name.ifBlank { g.name ?: t("Zielrennen", "Goal race") }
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
        return Season(name, g.type, date, target, start, startCtl, points, Season.plannedWeekly(plan),
            g.others.filter { it.date.isBefore(date) && !it.date.isBefore(today) }, g.goalHours,
            (g.others + Race(name, date, "A", g.type, target)).filter { it.date.isBefore(today) && !it.date.isBefore(today.minusDays(30)) },
            (g.others + Race(name, date, "A", g.type, target)).filter { !it.date.isBefore(today) }.distinctBy { it.name to it.date }.sortedBy { it.date }, Season.plannedDaily(plan))
    }

    /** Alle bekannten Rennen mit Namen, auch vergangene: aus den Zielen bei athletedata und der eigenen Eingabe. */
    private fun racesOf(goals: JSONObject?): List<Race> {
        val g = Season.parseGoal(goals); val o = seasonOverrides()
        val main = (o.date.takeIf { it.isNotBlank() }?.let { parseUserDate(it) } ?: g.date)?.let { d -> o.name.ifBlank { g.name.orEmpty() }.takeIf { it.isNotBlank() }?.let { Race(it, d, "A", null) } }
        return g.others + listOfNotNull(g.name?.let { n -> g.date?.let { Race(n, it, "A", null) } }, main)
    }

    private fun parseUserDate(s: String): java.time.LocalDate? = runCatching {
        if (s.contains('.')) {
            val (d, m, y) = s.split('.').map { it.trim().toInt() }
            java.time.LocalDate.of(if (y < 100) 2000 + y else y, m, d)
        } else java.time.LocalDate.parse(s)
    }.getOrNull()

    private fun rowsOf(o: JSONObject?): List<JSONObject> {
        val arr = o?.optJSONArray("rows") ?: return emptyList()
        return arr.objects()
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
                        .put("weight", r.opt("weight")).put("weightSource", r.opt("weightSource"))
                        .put("restingHr", r.opt("restingHr")).put("hrv", r.opt("hrv")).put("sleepDurationMin", r.opt("sleepDurationMin"))
                }))
                withContext(Dispatchers.IO) { cache.put("history", histJson.toString()) }
                buildSeason(goals, rowsOf(histJson), plan)
                    ?: throw McpException(t("Kein Zielrennen gefunden. Du kannst es in den Einstellungen eintragen.", "No goal race found. You can enter one in the settings."))
            }.onSuccess {
                _season.value = Load.Ok(it)
                SeasonHistory.saveMainRace(prefs, it)
                health.athletedata.app.widget.TodayWidget.refresh(getApplication())
            }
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
        viewModelScope.launch { _night.value = runCatching { nightRecord(date) }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) }) }
    }

    private suspend fun nightRecord(date: String): JSONObject {
        val res = client.callTool("garmin_get_sleep", JSONObject().put("start_date", date).put("end_date", date).put("include_stage_timeline", true))
        val rec = res.optJSONArray("records").objects().firstOrNull { it.optString("calendarDate") == date }
            ?: throw McpException(t("Kein Garmin-Schlafverlauf für diese Nacht", "No Garmin sleep timeline for this night"))
        return rec.also { nightCache[date] = it }
    }

    private val _lastNights = MutableStateFlow<Map<String, Load<JSONObject>>>(emptyMap())
    /** Verlauf der letzten Nacht je Datum, für das Nachtbild und den Tagesring. */
    val lastNights: StateFlow<Map<String, Load<JSONObject>>> = _lastNights

    /** Holt den Verlauf einer Nacht einmal; [final] = Nacht ist fertig übertragen und darf gespeichert werden. */
    fun loadLastNight(date: String, final: Boolean) {
        val key = if (final) date else "$date*"
        if (!nightKeys.add(key)) return
        viewModelScope.launch {
            val saved = cached("last_night")?.first?.takeIf { it.optString("calendarDate") == date }
            val r: Load<JSONObject> = if (saved != null) Load.Ok(saved) else runCatching {
                nightRecord(date).also { if (final && !demo.value) withContext(Dispatchers.IO) { cache.put("last_night", it.toString()) } }
            }.fold({ Load.Ok(it) }, { nightKeys.remove(key); Load.Error(errMsg(it)) })
            _lastNights.value = _lastNights.value + (date to r)
        }
    }
    private val nightKeys = mutableSetOf<String>()

    // ---------- Einheit bewerten ----------

    private val _feedback = MutableStateFlow<Load<String>>(Load.Idle)
    /** Ergebnis des letzten Speicherns einer Bewertung. */
    val feedback: StateFlow<Load<String>> = _feedback

    fun saveFeedback(activityId: String, sourceActivityId: String?, rpe: Int?, feel: Int?) {
        _feedback.value = Load.Loading
        viewModelScope.launch {
            _feedback.value = runCatching {
                val args = JSONObject().put("activity_id", activityId)
                rpe?.let { args.put("rpe", it) }
                feel?.let { args.put("feel", it) }
                client.callToolText("set_activity_feedback", args)
                // Zwischengespeicherte Einheit aktualisieren, damit die Bewertung sofort sichtbar bleibt
                sourceActivityId?.let { id ->
                    activityCache[id]?.optJSONObject("activity")?.apply {
                        rpe?.let { put("rpe", it) }; feel?.let { put("feel", it) }
                    }
                }
                t("Gespeichert", "Saved")
            }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    fun resetFeedback() { _feedback.value = Load.Idle }

    // „Wie war's?“ auf Heute: ein eigener Zustand, damit die Seite der Einheit nichts davon mitbekommt
    private val _rate = MutableStateFlow<Load<String>>(Load.Idle)
    val rate: StateFlow<Load<String>> = _rate
    val rated: StateFlow<Set<String>> = Rated.ids

    fun rateToday(id: String, source: String?, rpe: Int, feel: Int?) {
        _rate.value = Load.Loading
        viewModelScope.launch {
            _rate.value = runCatching {
                val args = JSONObject().put("source_activity_id", id).put("rpe", rpe)
                source?.takeIf { it.isNotBlank() }?.let { args.put("source", it) }; feel?.let { args.put("feel", it) }
                client.callToolText("set_activity_feedback", args)
                activityCache[id]?.optJSONObject("activity")?.apply { put("rpe", rpe); feel?.let { put("feel", it) } }
                Rated.mark(prefs, id)
            }.fold({ Load.Idle }, { Load.Error(errMsg(it)) })
        }
    }
    fun rateLater(id: String) { _rate.value = Load.Idle; Rated.mark(prefs, id) }

    // ---------- Einheit im Detail ----------

    /** Öffnet eine Einheit über Datum und Namen (aus Listen ohne Aktivitäts-ID). */
    fun loadActivityByDate(date: String, name: String) = loadByDate(date, name, _activity)

    /** Die zweite Einheit im Vergleich – getrennt von [activity], damit die offene Einheit stehen bleibt. */
    private val _compare = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val compare: StateFlow<Load<JSONObject>> = _compare
    fun loadCompare(date: String, name: String) = loadByDate(date, name, _compare)

    private fun loadByDate(date: String, name: String, into: MutableStateFlow<Load<JSONObject>>) {
        activityCache["$date|$name"]?.let { into.value = Load.Ok(it); return }
        into.value = Load.Loading
        viewModelScope.launch { into.value = runCatching { detailByDate(date, name) }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) }) }
    }

    /** Einheit über Datum und Name; der Tag selbst wird nur einmal gefragt, auch wenn er mehrere Einheiten hat. */
    private suspend fun detailByDate(date: String, name: String): JSONObject {
        val cacheKey = "$date|$name"
        activityCache[cacheKey]?.let { return it }
        fun has(d: JSONObject) = d.optJSONObject("activity")?.optString("name") == name || d.optJSONArray("other_activities_on_date").objects().any { it.optString("name") == name }
        // Fehlt die Einheit im gemerkten Tag (heute kam noch eine dazu), den Tag neu holen
        val day = activityCache["day|$date"]?.takeIf(::has) ?: client.callTool("get_activity_detail", JSONObject().put("date", date)).also { activityCache["day|$date"] = it }
        val main = day.optJSONObject("activity")
        val result = if (main == null || main.optString("name") == name) day else {
            val o = day.optJSONArray("other_activities_on_date").objects().firstOrNull { it.optString("name") == name }
            if (o == null) day else client.callTool("get_activity_detail",
                JSONObject().put("source_activity_id", o.optString("source_activity_id")).put("source", o.optString("source")))
        }
        return result.also { activityCache[cacheKey] = it }
    }

    // ---------- Kleine Bilder in „Alle Einheiten“ ----------

    private val _minis = MutableStateFlow<Map<String, MiniArt>>(emptyMap())
    val minis: StateFlow<Map<String, MiniArt>> = _minis
    /** Höchstens zwei Einheiten gleichzeitig laden, damit die Liste flüssig bleibt und der Server nicht überrannt wird. */
    private val miniGate = kotlinx.coroutines.sync.Semaphore(2)

    /**
     * Bild einer Einheit: aus dem Speicher, sonst einmal berechnen und behalten. Läuft in der Zeile selbst – wird sie
     * weggescrollt, bricht das Laden ab. Bei einem Fehler wird nichts gespeichert, die Zeile zeigt dann ihr Symbol.
     */
    suspend fun mini(s: Progress.Session) {
        val key = MiniArt.key(s)
        if (_minis.value.containsKey(key)) return
        fun show(m: MiniArt) { _minis.value = _minis.value + (key to m) }
        MiniArt.parse(cached(key)?.first)?.let { show(it); return }
        kotlinx.coroutines.delay(200)
        try {
            miniGate.acquire()
            try {
                val detail = detailByDate(s.date.take(10), s.name)
                val a = detail.optJSONObject("activity") ?: return
                // Nicht gefunden (Ersatz ist die Haupteinheit des Tages): lieber kein Bild als ein falsches
                if (a.optString("name") != s.name && (detail.optJSONArray("other_activities_on_date")?.length() ?: 0) > 0) return
                val sport = WeekShareBuilder.sportKey(a.optString("sportType"))
                val id = a.optString("sourceActivityId")
                val done = MiniArt.of(detail, null).takeIf { sport == "strength" || sport == "swim" && it.kind == MiniArt.Kind.DIAL }
                val stream = if (done != null || id.isBlank()) null else {
                    val sec = Units.seconds(a)
                    stream(JSONObject().put("source_activity_id", id).put("channels", "lat,lng,watts,hr,velocity,distance")
                        .put("sample_seconds", ((sec ?: 3600.0) / 260).toInt().coerceIn(4, 90)).apply { a.optString("source").takeIf { it.isNotBlank() }?.let { put("source", it) } })
                }
                // Ein Lesefehler auf dem Server ist vorübergehend: nicht als „kein Bild“ merken
                if (stream?.optString("status") == "stream_unavailable") return
                val m = done ?: withContext(Dispatchers.Default) { MiniArt.of(detail, stream) }
                if (!demo.value) withContext(Dispatchers.IO) { cache.put(key, m.toJson().toString()) }
                show(m)
            } finally { miniGate.release() }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
    }

    // ---------- Tagesring: vergangene Tage ----------

    private val _ringItems = MutableStateFlow<Map<java.time.LocalDate, List<RingDays.Item>>>(emptyMap())
    /** Einheiten mit Startzeit je vergangenem Tag; ein fehlender Tag ist noch nicht geladen. */
    val ringItems: StateFlow<Map<java.time.LocalDate, List<RingDays.Item>>> = _ringItems
    private val ringGate = kotlinx.coroutines.sync.Semaphore(2)
    private val ringBusy = mutableSetOf<java.time.LocalDate>()

    /** Lädt die Tage [dates] für den Ring, jeden nur einmal; spätere Aufrufe holen höchstens nach, was noch frisch ist. */
    fun loadRingDays(dates: List<java.time.LocalDate>) = dates.filter { ringBusy.add(it) }.forEach { d ->
        viewModelScope.launch { try { ringItems(d) } finally { ringBusy -= d } }
    }

    /** Einheiten eines vergangenen Tages: aus dem Speicher, sonst vom Server. null = gerade nicht zu bekommen. */
    private suspend fun ringItems(d: java.time.LocalDate): List<RingDays.Item>? {
        fun show(l: List<RingDays.Item>) = l.also { _ringItems.update { m -> m + (d to l) } }
        if (demo.value) _ringItems.value[d]?.let { return it }
        val kept = cached(RingDays.key(d))?.let { (o, at) -> RingDays.parse(o)?.let { it to at } }
        kept?.let { (l, at) -> show(l); if (RingDays.fresh(d, at, System.currentTimeMillis())) return l }
        return ringGate.withPermit {
            try {
                val day = dayDetail(d.toString(), again = kept != null)
                // Unklare Antwort (z. B. Störung) nicht als Ruhetag zeigen
                if (day.optJSONObject("activity") == null && !day.optString("status").startsWith("no")) return@withPermit kept?.first
                val details = day.optJSONArray("other_activities_on_date").objects().mapNotNull { o ->
                    val id = o.optString("source_activity_id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    id to detailById(id, o.optString("source"))
                }.toMap()
                val list = withContext(Dispatchers.Default) { RingDays.items(day, details, d) }
                if (!demo.value) withContext(Dispatchers.IO) { cache.put(RingDays.key(d), RingDays.toJson(list).toString()) }
                show(list)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { kept?.first }
        }
    }

    /** Alle Einheiten eines Tages; die längste steht vorn, die übrigen in „other_activities_on_date“. */
    private suspend fun dayDetail(date: String, again: Boolean = false): JSONObject =
        activityCache["day|$date"]?.takeIf { !again } ?: client.callTool("get_activity_detail", JSONObject().put("date", date)).also { activityCache["day|$date"] = it }

    private suspend fun detailById(id: String, source: String?): JSONObject = activityCache[id] ?: client.callTool("get_activity_detail",
        JSONObject().put("source_activity_id", id).apply { source?.takeIf { it.isNotBlank() }?.let { put("source", it) } }).also { activityCache[id] = it }

    /** Die sieben Tagesringe der Woche ab [monday] für die Teilen-Karte; null, wenn ein Tag fehlt. */
    suspend fun ringWeek(monday: java.time.LocalDate): List<DayRing.Day>? = coroutineScope {
        val today = java.time.LocalDate.now(); val dates = (0L..6L).map { monday.plusDays(it) }
        val nights = async {
            val key = "sleep_ring_$monday"; val kept = cached(key)
            (kept?.takeIf { RingDays.fresh(dates.last(), it.second, System.currentTimeMillis()) }?.first ?: runCatching {
                fetch(key, "get_sleep", JSONObject().put("days", (java.time.temporal.ChronoUnit.DAYS.between(monday, today) + 1).coerceIn(1, 90)))
            }.getOrNull() ?: kept?.first)?.optJSONArray("nights").objects()
        }
        val items = dates.map { d -> async { if (d > today) emptyList() else ringItems(d) } }.map { it.await() }
        val hidden = Hidden.entries.value
        if (items.any { it == null }) null else dates.mapIndexed { i, d ->
            RingDays.day(d, items[i].orEmpty(), nights.await().firstOrNull { it.optString("date").take(10) == d.toString() }) { Hidden.isHidden(it.id, d.toString(), it.name, hidden) } }
    }

    // ---------- Koppeltag ----------

    /** Einheiten, die direkt an [detail] anschließen (z. B. Rad und Lauf); leer = kein Koppeltag. */
    suspend fun brickChain(detail: JSONObject): List<Bricks.Part> {
        val me = Bricks.part(detail) ?: return emptyList(); val date = detail.optJSONObject("activity")?.optString("date")?.take(10).orEmpty()
        return try {
            val day = dayDetail(date); val hidden = Hidden.entries.value
            val rest = day.optJSONArray("other_activities_on_date").objects().filter { o -> WeekShareBuilder.sportKey(o.optString("sport_type")) in setOf("ride", "run", "swim") &&
                o.optString("source_activity_id").let { it.isNotBlank() && it != me.id && !Hidden.isHidden(it, date, o.optString("name"), hidden) } }
            Bricks.chain(listOf(me) + listOfNotNull(Bricks.part(day)) + rest.mapNotNull { Bricks.part(detailById(it.optString("source_activity_id"), it.optString("source"))) }, me.id)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
    }

    /** Verlauf einer Einheit, aus dem gemeinsamen Zwischenspeicher oder frisch geladen. */
    internal suspend fun course(id: String, source: String?, sec: Double?): RideStream.Data? {
        val res = _intervalStreams.value[id]?.takeIf { it.length() > 0 } ?: stream(JSONObject().put("source_activity_id", id).put("channels", "watts,hr,cadence,velocity,altitude,distance")
            .put("sample_seconds", ((sec ?: 3600.0) / 900).toInt().coerceIn(2, 10)).apply { source?.takeIf { it.isNotBlank() }?.let { put("source", it) } }).also { r -> _intervalStreams.update { it + (id to r) } }
        return withContext(Dispatchers.Default) { RideStream.parse(res) } }
    internal suspend fun detail(id: String) = detailById(id, null)

    /** Schon gefundene letzte Male, damit das Teilen beim zweiten Öffnen sofort fertig ist. */
    private val lastWays = java.util.concurrent.ConcurrentHashMap<String, Pair<JSONObject, RideStream.Data>>()

    /** Die letzte Einheit auf derselben Strecke wie [detail], mit Verlauf, für die Teilen-Karte „Vergleich“. null = keine gefunden. */
    suspend fun lastSameWay(detail: JSONObject, route: List<RouteShape.Point>): Pair<JSONObject, RideStream.Data>? {
        val a = detail.optJSONObject("activity") ?: return null; val now = SameRoute.current(a) ?: return null; val own = a.optString("sourceActivityId")
        lastWays[own]?.takeIf { own.isNotBlank() && !Hidden.isHidden(it.first.optJSONObject("activity")?.optString("sourceActivityId").orEmpty(), it.first.optJSONObject("activity")?.optString("date").orEmpty().take(10), "", Hidden.entries.value) }?.let { return it }
        return try {
            var checked = 0
            // Erst das letzte Vierteljahr, dann weiter zurück bis zu einem Jahr
            for (q in 0L..3L) {
                val end = now.date.minusDays(q * 91); val list = client.callTool("garmin_get_activities", JSONObject().put("start_date", end.minusDays(90).toString()).put("end_date", end.toString()).put("limit", 300))
                for (b in SameRoute.before(a, list, own)) {
                    if (Hidden.isHidden(b.id, b.date.toString(), "", Hidden.entries.value)) continue
                    if (checked++ >= 10) return null
                    val way = _routeShapes.value[b.id] ?: RouteShape.parse(stream(JSONObject().put("source_activity_id", b.id).put("source", "garmin").put("channels", "lat,lng").put("sample_seconds", RouteShape.sampleSeconds(b.seconds)))).also { w -> if (w.isNotEmpty()) _routeShapes.update { m -> m + (b.id to w) } }
                    if (!SameRoute.sameLap(route, way)) continue
                    val old = detailById(b.id, "garmin"); if (old.optJSONObject("activity") == null) continue
                    val res = _intervalStreams.value[b.id] ?: stream(JSONObject().put("source_activity_id", b.id).put("source", "garmin").put("channels", "watts,hr,cadence,velocity,altitude,distance")
                        .put("sample_seconds", (b.seconds / 900).toInt().coerceIn(2, 10))).also { r -> _intervalStreams.update { m -> m + (b.id to r) } }
                    RideStream.parse(res)?.let { d -> return (old to d).also { lastWays[own] = it } }
                }
            }
            null
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
    }

    // ---------- Galerie ----------

    private val _gallery = MutableStateFlow(Gallery.Sample())
    val gallery: StateFlow<Gallery.Sample> = _gallery
    private var galleryJob: Job? = null

    private suspend fun galleryPart(detail: JSONObject): Gallery.Part? {
        val a = detail.optJSONObject("activity") ?: return null; val id = a.optString("sourceActivityId").ifBlank { return null }
        val source = a.optString("source").ifBlank { null }; val sec = Units.seconds(a)
        // Dieselben Zwischenspeicher wie im Studio: Was hier geladen ist, steht dort sofort bereit
        if (!a.isNull("startLat") && a.has("startLat") || OwnRoute.of(id) != null) loadRoute(id, source, sec)
        else _routeShapes.update { if (id in it) it else it + (id to emptyList()) }
        loadIntervalStream(id, source, sec)
        withTimeoutOrNull(20_000) { combine(_routeShapes, _intervalStreams) { r, s -> id in r && id in s }.first { it } }
        return Gallery.Part(detail, id, _routeShapes.value[id], withContext(Dispatchers.Default) { RideStream.parse(_intervalStreams.value[id]) })
    }

    /** Sucht die jüngste Einheit mit Strecke und den jüngsten Koppeltag für die Bilder der Galerie; einmal je App-Start. */
    fun loadGallery() {
        if (galleryJob?.isActive == true || _gallery.value.done) return
        galleryJob = viewModelScope.launch {
            loadAllSessions()
            val hidden = Hidden.entries.value
            val list = withTimeoutOrNull(20_000) { _allSessions.first { !it.loading } }?.list.orEmpty().filterNot { Hidden.isHidden(null, it.date, it.name, hidden) }
            var main: Gallery.Part? = null
            for (s in Gallery.sessions(Gallery.Look.FLIGHT, list) { _minis.value[MiniArt.key(it)]?.let { m -> m.kind != MiniArt.Kind.ROUTE } == true }.take(6)) {
                val p = try { galleryPart(detailByDate(s.date.take(10), s.name)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null } ?: continue
                if (main == null) main = p
                if ((p.route?.size ?: 0) >= 8) { main = p; break }
            }
            _gallery.value = Gallery.Sample(main)
            val races = SeasonHistory.races(prefs)
            val day = Gallery.sessions(Gallery.Look.RACE, list).let { l -> l.firstOrNull { s -> races.keys.any { it.toString() == s.date.take(10) } } ?: l.firstOrNull() }
            val chain = if (day == null) emptyList() else try { brickChain(detailByDate(day.date.take(10), day.name)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
            val legs = chain.mapNotNull { c -> galleryPart(c.json)?.let { c to it } }.takeIf { it.size == chain.size }.orEmpty()
            val event = day?.let { d -> races.entries.firstOrNull { it.key.toString() == d.date.take(10) }?.value }
            _gallery.value = Gallery.Sample(main, null, legs, event)
            val last = main?.takeIf { !it.route.isNullOrEmpty() }?.let { lastSameWay(it.json, it.route!!) }
            _gallery.value = Gallery.Sample(main, last, legs, event, done = true)
        }
    }

    // ---------- Alle Strecken in einem Bild ----------

    private val _routeBook = MutableStateFlow(RouteBook.State())
    val routeBook: StateFlow<RouteBook.State> = _routeBook

    /**
     * Sammelt die Strecken eines Zeitraums. Läuft, solange die Seite offen ist; jede Strecke wird einmal geholt und ohne Anfang und
     * Ende gespeichert, damit es beim nächsten Mal schnell geht.
     */
    suspend fun collectRoutes(span: RouteBook.Span) {
        val (from, to) = RouteBook.range(span, java.time.LocalDate.now())
        _routeBook.update { RouteBook.State(span, ways = it.ways - it.none, listing = true, races = if (demo.value) it.races else SeasonHistory.races(prefs)) }
        // Rennnamen kommen nebenbei; ohne sie fehlt im Film nur die Beschriftung
        viewModelScope.launch {
            val goals = try { fetch("goals", "get_athlete_context", JSONObject().put("include_metrics", false).put("topics", JSONArray().put("goals"))) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { cached("goals")?.first } ?: return@launch
            val all = racesOf(goals); val names = if (demo.value) all.associate { it.date to it.name } else SeasonHistory.rememberRaces(prefs, all)
            _routeBook.update { it.copy(races = names) }
        }
        val items = try {
            routeItems(from, to)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            _routeBook.update { it.copy(listing = false, error = errMsg(e)) }; return
        }
        _routeBook.update { it.copy(items = items, listing = false) }
        val gate = kotlinx.coroutines.sync.Semaphore(3)
        coroutineScope {
            items.filter { it.id !in _routeBook.value.ways }.forEach { x -> launch { gate.withPermit { val way = routeWay(x)
                _routeBook.update { if (way == null) it.copy(failed = it.failed + 1) else it.with(x.id, way) } } } }
        }
    }

    /** Strecke einer Einheit ohne Anfang und Ende; null = gerade nicht zu bekommen. */
    internal suspend fun routeWay(x: RouteBook.Item): RouteBook.Way? {
                val key = RouteBook.key(x.id)
                val kept = RouteBook.parse(cached(key)?.first)
                // Eine zugeordnete GPX gilt vor allem anderen, wie auf der Seite der Einheit
                val file = OwnRoute.route(x.id)?.let { p -> withContext(Dispatchers.Default) { RouteBook.Way(RouteBook.cut(p, x.id)) } }
                // Aus dem eigenen Export: ist schon auf dem Handy und wird nicht noch einmal gespeichert
                val own = if (file != null || demo.value || kept?.recorded == true) null else withContext(Dispatchers.IO) { Tracks.answer(JSONObject().put("source_activity_id", x.id).put("channels", "lat,lng").put("sample_seconds", RouteBook.sampleSeconds(x.seconds)))?.let { RouteBook.way(it, x.id) } }
                return file ?: own ?: kept ?: try {
                    val o = client.callTool("get_activity_stream", JSONObject().put("source_activity_id", x.id).put("channels", "lat,lng").put("sample_seconds", RouteBook.sampleSeconds(x.seconds))
                        .apply { x.source?.takeIf { it != "garmin" }?.let { put("source", it) } }) // Garmin ohne Angabe: Der Server darf eine andere Kopie mit GPS nehmen
                    withContext(Dispatchers.Default) { RouteBook.way(o, x.id) }?.also { w -> if (!demo.value) withContext(Dispatchers.IO) { cache.put(key, RouteBook.toJson(w).toString()) } }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
    }

    /** Alle Fahrten und Läufe eines Zeitraums, drinnen wie draußen, jede einmal. */
    internal suspend fun routeItems(from: java.time.LocalDate, to: java.time.LocalDate): List<RouteBook.Item> {
        // Garmin liefert alles in wenigen Antworten; ohne Garmin kommen die Kennungen Tag für Tag
        val garmin = try { coroutineScope { RouteBook.chunks(from, to).map { (a, b) -> async { RouteBook.items(client.callTool("garmin_get_activities",
            JSONObject().put("start_date", a.toString()).put("end_date", b.toString()).put("limit", 500)), true) } }.map { it.await() }.flatten().distinctBy { it.id } }
        } catch (e: McpException) { emptyList() }
        val main = garmin.ifEmpty {
            val days = RouteBook.days(client.callTool("analyze_pattern", JSONObject().put("view", "sessions").put("start", from.toString()).put("end", to.toString())))
            val few = kotlinx.coroutines.sync.Semaphore(3)
            coroutineScope { days.map { d -> async { few.withPermit { try { RouteBook.ofDay(dayDetail(d.toString()), d, true) } catch (e: McpException) { emptyList() } } } }.map { it.await() } }.flatten().distinctBy { it.id }.sortedByDescending { it.date }
        }
        // Fahrten aus Rouvy und Zwift reicht Garmin nicht weiter. Ihre Strecke kann im eingelesenen Garmin-Export stecken; ohne Verbindung zur App bleibt die Liste leer
        val apps = if (demo.value) emptyList() else coroutineScope { RouteBook.APPS.map { p -> async {
            try { val o = client.callTool("terra_get_activities", JSONObject().put("provider", p).put("start_date", from.toString()).put("end_date", to.toString()).put("limit", 200)); Tracks.note(o); RouteBook.ofApp(o, p, main) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() } } }.map { it.await() } }.flatten()
        return (main + apps).distinctBy { it.id }.sortedByDescending { it.date }
    }

    // ---------- GPX-Dateien den Einheiten zuordnen ----------

    private val _gpxImport = MutableStateFlow<GpxMatch.Import?>(null)
    val gpxImport: StateFlow<GpxMatch.Import?> = _gpxImport

    /** Liest die Dateien und sucht zu jeder die Einheit: sichere Treffer werden gleich eingetragen, bei den übrigen wählt man selbst. */
    fun importGpx(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        // Aus einer anderen App kann schon die nächste Datei kommen, während die erste noch gesucht wird
        val before = gpxJob?.takeIf { it.isActive }; if (before == null) _gpxImport.value = GpxMatch.Import(true)
        gpxJob = viewModelScope.launch {
            before?.join(); val had = if (before == null) emptyList() else _gpxImport.value?.rows.orEmpty(); _gpxImport.value = GpxMatch.Import(true, had)
            val files = getApplication<Application>().contentResolver
            val read = withContext(Dispatchers.IO) { uris.map { u ->
                val name = runCatching { files.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull()?.substringBeforeLast('.')?.take(60)
                GpxMatch.File(name ?: t("Strecke", "Route"), runCatching { files.openInputStream(u)?.use(OwnRoute::read) }.getOrNull()) } }
            _gpxImport.value = try { GpxMatch.Import(false, had + matchGpx(read)) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { GpxMatch.Import(false, had, errMsg(e)) }
            // Dieselbe Strecke noch einmal gefahren? Dann gleich mit eintragen
            indoorKit.recognise(gpxItems)
        }
    }
    private var gpxJob: Job? = null
    /** Einheiten der letzten Zuordnung, für „Andere Einheit“. */ private var gpxItems: List<RouteBook.Item> = emptyList()
    internal suspend fun matchGpx(read: List<GpxMatch.File>): List<GpxMatch.Row> {
        if (read.all { it.route == null }) return read.map { GpxMatch.Row(it, GpxMatch.State.BAD) }
        val today = java.time.LocalDate.now(); val items = routeItems(today.minusYears(1).plusDays(1), today).toMutableList()
        // Ältere Aufzeichnungen: nur die Tage um den Beginn nachladen
        read.mapNotNull { it.day }.filter { it <= today.minusYears(1) && it > today.minusYears(12) }.distinct().forEach { d -> items += routeItems(d.minusDays(1), d.plusDays(1)) }
        gpxItems = items.distinctBy { it.id }
        return read.map { f -> val r = f.route ?: return@map GpxMatch.Row(f, GpxMatch.State.BAD)
            val hit = GpxMatch.find(f.title, r, gpxItems) { OwnRoute.of(it.id) != null }
            hit.sure?.let { GpxMatch.Row(f, assign(it, f), it) } ?: GpxMatch.Row(f, if (hit.maybe.isEmpty()) GpxMatch.State.NONE else GpxMatch.State.CHOOSE, options = hit.maybe) }
    }
    internal suspend fun assign(x: RouteBook.Item, f: GpxMatch.File): GpxMatch.State {
        val a = client.callTool("get_activity_detail", JSONObject().put("source_activity_id", x.id).apply { x.source?.let { put("source", it) } }).optJSONObject("activity")
        // Eine echte Aufzeichnung ist genauer als die Datei
        if (a != null && a.has("startLat") && !a.isNull("startLat")) return GpxMatch.State.HAS
        val r = f.route ?: return GpxMatch.State.BAD
        if (!OwnRoute.add(prefs, x.id, x.km, f.title, r.points, x.name)) return GpxMatch.State.FULL
        // Führt athletedata dieselbe Einheit unter einer anderen Kennung, gilt die Strecke auch dort
        a?.optString("sourceActivityId")?.takeIf { it.isNotBlank() && it != x.id }?.let { if (OwnRoute.add(prefs, it, x.km, f.title, r.points, x.name)) { twins[x.id] = it; ownRouteChanged(it) } }
        ownRouteChanged(x.id); return GpxMatch.State.ADDED
    }
    /** Einheiten, die athletedata zusätzlich unter einer anderen Kennung führt. */
    internal val twins = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** Nimmt eine zugeordnete Strecke wieder weg, auch unter der zweiten Kennung. */
    internal fun unassign(id: String, twin: String? = twins[id]) = listOfNotNull(id, twin).forEach { OwnRoute.remove(prefs, it); ownRouteChanged(it) }
    /** Doch eine andere Einheit: Strecke lösen und die übrigen zur Wahl stellen. */
    fun changeGpx(row: GpxMatch.Row) { val cur = _gpxImport.value?.takeIf { !it.running } ?: return; val x = row.item ?: return; val r = row.file.route ?: return
        val rest = GpxMatch.others(r, gpxItems, x.id); if (rest.isNotEmpty()) unassign(x.id)
        _gpxImport.value = if (rest.isEmpty()) cur.copy(error = t("Zu dieser Datei passt keine andere Einheit.", "No other session fits this file.")) else cur.copy(rows = cur.rows.map { if (it === row) it.copy(state = GpxMatch.State.CHOOSE, item = null, options = rest) else it }, error = null) }
    /** Auswahl bei einer Datei, zu der mehrere Einheiten passen. */
    fun chooseGpx(row: GpxMatch.Row, x: RouteBook.Item) { val cur = _gpxImport.value?.takeIf { !it.running } ?: return
        _gpxImport.value = cur.copy(running = true)
        viewModelScope.launch { var problem: String? = null
            val done = try { row.copy(state = assign(x, row.file), item = x, options = emptyList()) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { problem = errMsg(e); row }
            _gpxImport.value = cur.copy(running = false, rows = cur.rows.map { if (it === row) done else it }, error = problem) }
    }
    fun undoGpx(row: GpxMatch.Row) { val cur = _gpxImport.value?.takeIf { !it.running } ?: return; val x = row.item ?: return
        unassign(x.id); _gpxImport.value = cur.copy(rows = cur.rows.map { if (it === row) it.copy(state = GpxMatch.State.UNDONE) else it }) }
    fun seenGpx() { if (_gpxImport.value?.running == false) _gpxImport.value = null }

    // ---------- Strecken aus dem Garmin-Export ----------

    /** Stand des Einlesens; [share] null = Größe unbekannt. */
    data class TrackImport(val running: Boolean, val share: Float? = null, val found: Int = 0, val result: Tracks.Result? = null)
    private val _trackImport = MutableStateFlow<TrackImport?>(null)
    val trackImport: StateFlow<TrackImport?> = _trackImport
    private var trackJob: kotlinx.coroutines.Job? = null

    /** Läuft weiter, wenn man die Seite verlässt. Schon Gelesenes bleibt auch nach einem Abbruch. */
    fun importTracks(uris: List<android.net.Uri>) {
        if (_trackImport.value?.running == true || uris.isEmpty()) return
        _trackImport.value = TrackImport(true)
        trackJob = viewModelScope.launch {
            val done = withContext(Dispatchers.IO) {
                val job = coroutineContext[kotlinx.coroutines.Job]; val files = getApplication<Application>().contentResolver
                val sizes = uris.map { u -> runCatching { files.openAssetFileDescriptor(u, "r")?.use { it.length } }.getOrNull()?.takeIf { it > 0 } }; val all = if (sizes.any { it == null }) null else sizes.sumOf { it!! }
                var bytes = 0L; var shown = 0L; var sum = Tracks.Result(0, 0, 0)
                for (u in uris) {
                    val r = runCatching { files.openInputStream(u)?.use { s -> Tracks.import(s, read = { n -> bytes += n; if (bytes - shown > 1_000_000) { shown = bytes; _trackImport.update { it?.copy(share = all?.let { a -> (bytes.toFloat() / a).coerceIn(0f, 1f) }) } } },
                        found = { n -> _trackImport.update { it?.copy(found = sum.found + n) } }, active = { job?.isActive != false },
                        whole = { runCatching { files.openFileDescriptor(u, "r")?.let(Tracks::zip) }.getOrNull() }) } }.getOrNull() ?: Tracks.Result(0, 0, 0, true)
                    sum = Tracks.Result(sum.found + r.found, sum.added + r.added, sum.files + r.files, sum.broken || r.broken)
                }
                refreshTracks(); sum
            }
            _trackImport.value = TrackImport(false, result = done)
        }
    }
    fun cancelTracks() { trackJob?.cancel(); _trackImport.value = null; viewModelScope.launch(Dispatchers.IO) { refreshTracks() } }
    fun seenTracks() { if (_trackImport.value?.running == false) _trackImport.value = null }
    fun clearTracks() { viewModelScope.launch(Dispatchers.IO) { Tracks.clear(); cache.drop("mini1_") { true }; _minis.value = emptyMap(); _routeShapes.value = emptyMap(); _intervalStreams.value = emptyMap(); _routeBook.value = RouteBook.State(); lastWays.clear() } }

    /** Einheiten, die bisher als „ohne Strecke“ galten, noch einmal ansehen. */
    private fun refreshTracks() {
        cache.drop("mini1_") { "\"ROUTE\"" !in it }; _minis.update { m -> m.filterValues { it.kind == MiniArt.Kind.ROUTE } }
        _routeShapes.update { m -> m.filterValues { it.isNotEmpty() } }; _intervalStreams.update { m -> m.filterValues { it.optJSONObject("stream") != null } }
    }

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

    private val _oneLines = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Ein Satz je Einheit (Kennung der Quelle). */
    val oneLines: StateFlow<Map<String, String>> = _oneLines
    private val lineAsked = mutableSetOf<String>()
    private var lineList: Pair<String, JSONObject>? = null
    private val lineLock = kotlinx.coroutines.sync.Mutex()

    /** Vergleicht die Einheit mit den acht Wochen davor; einmal je Einheit. */
    fun loadOneLine(json: JSONObject) {
        val a = json.optJSONObject("activity") ?: return; val id = a.optString("sourceActivityId").ifBlank { return }
        val day = runCatching { java.time.LocalDate.parse(a.optString("date").take(10)) }.getOrNull() ?: return
        if (WeekShareBuilder.sportKey(a.optString("sportType")) !in setOf("ride", "run") || !lineAsked.add(id)) return
        viewModelScope.launch {
            try {
                // Zwei Einheiten desselben Tages teilen sich die Liste
                val list = lineLock.withLock { lineList?.takeIf { it.first == day.toString() }?.second ?: client.callTool("garmin_get_activities", JSONObject().put("start_date", day.minusWeeks(OneLine.WEEKS).toString())
                    .put("end_date", day.minusDays(1).toString()).put("limit", 500)).also { lineList = day.toString() to it } }
                val line = withContext(Dispatchers.Default) { OneLine.of(json, OneLine.past(list)) }
                if (line != null) _oneLines.update { it + (id to line) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { lineAsked.remove(id) }
        }
    }

    /** GPS-Spuren je Einheit (leer = keine GPS-Daten). */
    private val _routeShapes = MutableStateFlow<Map<String, List<RouteShape.Point>>>(emptyMap())
    val routeShapes: StateFlow<Map<String, List<RouteShape.Point>>> = _routeShapes

    private val _sameRoute = MutableStateFlow<Map<String, SameRoute.Compare?>>(emptyMap())
    val sameRoute: StateFlow<Map<String, SameRoute.Compare?>> = _sameRoute

    /** Sucht die gleiche Runde vor einem Jahr (nur Rad und Laufen). Einmal pro Einheit. */
    fun loadSameRoute(id: String, activity: JSONObject?) {
        if (_sameRoute.value.containsKey(id)) return
        val now = SameRoute.current(activity) ?: return
        viewModelScope.launch {
            val (from, to) = SameRoute.searchWindow(now.date)
            val r = runCatching {
                SameRoute.find(activity, client.callTool("garmin_get_activities", JSONObject()
                    .put("start_date", from.toString()).put("end_date", to.toString()).put("limit", 300)))
            }.getOrNull()
            _sameRoute.value = _sameRoute.value + (id to r)
        }
    }

    /** Strecke aus einer Datei zugeordnet oder entfernt. */
    fun ownRouteChanged(id: String) {
        // Die Sammlung für „Alle Strecken“ und den Jahresrückblick beim nächsten Öffnen neu zusammenstellen
        _routeBook.value = RouteBook.State(); indoorKit.changed()
        val own = OwnRoute.route(id); _routeShapes.update { if (own != null) it + (id to own) else it - id } }

    /** GPS-Spur einer Einheit, für den Kopf der Detailseite und zum Teilen. */
    fun loadRoute(id: String, source: String?, durationSec: Double?) {
        if (_routeShapes.value.containsKey(id)) return
        OwnRoute.route(id)?.let { own -> _routeShapes.update { it + (id to own) }; return }
        viewModelScope.launch {
            val pts = runCatching {
                val args = JSONObject().put("source_activity_id", id).put("channels", "lat,lng")
                    .put("sample_seconds", RouteShape.sampleSeconds(durationSec))
                if (source != null) args.put("source", source)
                RouteShape.parse(stream(args))
            }.getOrDefault(emptyList())
            _routeShapes.value = _routeShapes.value + (id to pts)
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

    // ---------- Automatisch aktualisieren ----------

    private val lastShown = mutableMapOf<String, Long>()

    /** true, wenn [key] noch nie oder vor mehr als [maxAgeMin] Minuten geladen wurde (und merkt sich jetzt). */
    private fun stale(key: String, maxAgeMin: Int): Boolean {
        val now = System.currentTimeMillis()
        val last = lastShown[key]
        if (last != null && now - last < maxAgeMin * 60_000L) return false
        lastShown[key] = now
        return last != null
    }

    /**
     * Wird aufgerufen, wenn ein Tab sichtbar wird oder die App wieder in den Vordergrund kommt.
     * Beim ersten Mal wird normal geladen (Cache zuerst, dann frisch); danach wird neu geladen,
     * sobald die Daten älter als ein paar Minuten sind – ohne dass man nach unten ziehen muss.
     */
    companion object {
        /** Reihenfolge der Tabs unten – an einer Stelle, damit Screens nicht mit festen Zahlen arbeiten. */
        const val TAB_TODAY = 0; const val TAB_PLAN = 1; const val TAB_NUTRITION = 2; const val TAB_SLEEP = 3; const val TAB_PROGRESS = 4
        /** Version der Tour; steigt, wenn neue Seiten dazukommen. */
        const val TOUR_VERSION = 2
    }

    fun onShow(tab: Int) {
        // Über das App-Icon eingetragene Gläser stehen nur in den Einstellungen
        drinks.value = Hydration.loadEntries(prefs)
        when (tab) {
            TAB_TODAY -> {
                loadToday(force = stale("today", 5))
                if (stale("season", 60)) loadSeason(force = true)
                loadDataCheck()
            }
            TAB_PLAN -> loadPlan(force = stale("plan", 10))
            TAB_NUTRITION -> { if (_today.value is Load.Idle) loadToday() else loadNutrition() }
            TAB_SLEEP -> loadSleep(force = stale("sleep", 10))
            TAB_PROGRESS -> loadProgress(force = stale("progress_${progressSection.value}", 15))
        }
    }

    // ---------- Begrüßung, Meilensteine, Wochenrückblick ----------

    private val _name = MutableStateFlow(prefs.getString("first_name", null))
    /** Vorname aus dem Coach-Gedächtnis. */
    val name: StateFlow<String?> = _name
    private val _now = MutableStateFlow<Greeting.Now?>(null)
    /** Aktuelles Wetter am Wohnort. */
    val weatherNow: StateFlow<Greeting.Now?> = _now

    private val _fuel = MutableStateFlow(Fueling.load(prefs))
    /** Eigene Verpflegung (Einstellungen). */
    val fuel: StateFlow<Fueling.Settings> = _fuel
    fun saveFuel(f: Fueling.Settings) { Fueling.save(prefs, f); _fuel.value = f; _products.value = f.products }

    private val _products = MutableStateFlow(Fueling.load(prefs).products)
    /** Verpflegungs-Produkte aus dem Profil (für Verpflegungstipps). */
    val products: StateFlow<List<Fueling.Product>> = _products

    private val _pool = MutableStateFlow(Pool.load(prefs))
    /** Schwimmzeiten im Bad (Einstellungen). */
    val pool: StateFlow<Map<Int, Pool.Day>> = _pool

    fun savePool(days: Map<Int, Pool.Day>) {
        Pool.save(prefs, days); _pool.value = days
    }

    /** Übernimmt die Schwimmzeiten aus dem athletedata-Profil (überschreibt die eigenen). */
    fun importPool(onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ctx = runCatching { fetch("profile_mem", "get_athlete_context", profileArgs()) }.getOrNull() ?: cached("profile_mem")?.first
            val days = Pool.fromMemory(ctx)
            if (days.isNotEmpty()) savePool((1..7).associateWith { days[it] ?: Pool.Day(false, "") })
            onDone(days.isNotEmpty())
        }
    }

    private fun profileArgs() = JSONObject().put("include_metrics", false)
        .put("topics", JSONArray().put("personal").put("swim-pool-schedule"))

    /** Name, Verpflegung und (beim ersten Mal) Schwimmzeiten aus dem Profil – höchstens einmal am Tag frisch. */
    private fun loadName() {
        viewModelScope.launch {
            fun apply(ctx: JSONObject) {
                Greeting.name(ctx)?.let { _name.value = it; prefs.edit().putString("first_name", it).apply() }
                if (!prefs.getBoolean("pool_imported", false)) {
                    val days = Pool.fromMemory(ctx)
                    if (days.isNotEmpty() && _pool.value.values.none { it.on }) savePool((1..7).associateWith { days[it] ?: Pool.Day(false, "") })
                    prefs.edit().putBoolean("pool_imported", true).apply()
                }
            }
            val c = cached("profile_mem")
            c?.first?.let(::apply)
            if (c != null && c.second > System.currentTimeMillis() - 86_400_000L) return@launch
            runCatching { apply(fetch("profile_mem", "get_athlete_context", profileArgs())) }
        }
    }

    private val _calendar = MutableStateFlow<JSONObject?>(null)
    /** Kalender-Termine von heute und morgen (alle Kalender). */
    val calendar: StateFlow<JSONObject?> = _calendar

    fun ensureCalendar() { if (_calendar.value == null) loadCalendar() }

    private val _wake = MutableStateFlow(Bedtime.loadWake(prefs))
    /** Normale Weckzeit für den Schlafenszeit-Tipp. */
    val wake: StateFlow<java.time.LocalTime> = _wake
    fun saveWake(t: java.time.LocalTime) { Bedtime.saveWake(prefs, t); _wake.value = t; health.athletedata.app.notify.Alarms.schedule(getApplication(), notifySettings.value.anyEnabled) }

    // ---------- Wochen-Check und Google Kalender ----------

    /** Termine der nächsten zwei Wochen; [json] null = kein Kalender verbunden oder nicht erreichbar. */
    class WeekCalendar(val json: JSONObject? = null, val loading: Boolean = false)
    private val _weekCalendar = MutableStateFlow(WeekCalendar())
    val weekCalendar: StateFlow<WeekCalendar> = _weekCalendar
    private suspend fun fetchWeekCalendar(): JSONObject { val day = java.time.LocalDate.now(); val z = java.time.ZoneId.systemDefault()
        return fetch("calendar_14", "google_calendar_get_events", JSONObject().put("time_min", day.atStartOfDay(z).toOffsetDateTime().toString()).put("time_max", day.plusDays(14).atStartOfDay(z).toOffsetDateTime().toString()).put("max_results", 250)) }
    fun loadWeekCalendar() {
        if (_weekCalendar.value.loading) return; _weekCalendar.update { WeekCalendar(it.json, true) }
        viewModelScope.launch {
            if (_weekCalendar.value.json == null) cached("calendar_14")?.first?.let { _weekCalendar.value = WeekCalendar(it, true) }
            _weekCalendar.value = WeekCalendar(runCatching { fetchWeekCalendar() }.getOrNull()?.takeIf { it.has("items") || it.has("events") || it.has("accounts") } ?: _weekCalendar.value.json)
        }
    }

    private val _calendarStatus = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Status je Einheit (Schlüssel CalendarPlan.key): "sending" oder eine Fehlermeldung. */
    val calendarStatus: StateFlow<Map<String, String>> = _calendarStatus
    private val calendarGate = kotlinx.coroutines.sync.Mutex()

    /** Trägt eine geplante Einheit ab Minute [start] in den Google Kalender ein. */
    fun addToCalendar(s: JSONObject, start: Int) {
        val key = CalendarPlan.key(s); if (_calendarStatus.value[key] == "sending" || CalendarPlan.of(s) != null) return
        _calendarStatus.update { it + (key to "sending") }
        viewModelScope.launch {
            // Nacheinander, damit Google mehrere neue Termine nicht als Ansturm ablehnt
            calendarGate.withLock {
                runCatching {
                    val at = java.time.LocalDate.parse(s.optString("date").take(10)).atTime(start / 60, start % 60); val title = s.optString("title")
                    val res = client.callTool("google_calendar_create_event", CalendarPlan.args(s, start, CalendarPlan.account(_weekCalendar.value.json)))
                    val id = CalendarPlan.id(res) ?: runCatching { CalendarPlan.find(fetchWeekCalendar(), title, at) }.getOrNull()
                    CalendarPlan.put(prefs, CalendarPlan.Entry(key, id.orEmpty(), title, at, CalendarPlan.minutes(s)))
                }.fold({ _calendarStatus.update { it - key } }, { e -> if (e is kotlinx.coroutines.CancellationException) throw e; _calendarStatus.update { it + (key to errMsg(e)) } })
            }
        }
    }

    /** Nimmt den von atmeo eingetragenen Termin wieder heraus. Andere Termine fasst die App nie an. */
    fun removeFromCalendar(s: JSONObject) { CalendarPlan.of(s)?.let(::removeFromCalendar) }
    fun removeFromCalendar(e: CalendarPlan.Entry) {
        val key = e.key; if (_calendarStatus.value[key] == "sending") return
        _calendarStatus.update { it + (key to "sending") }
        viewModelScope.launch { calendarGate.withLock {
            runCatching {
                val id = e.id.ifEmpty { CalendarPlan.find(fetchWeekCalendar(), e.title, e.start).orEmpty() }
                require(id.isNotEmpty()) { t("Der Termin ist nicht mehr zu finden. Lösch ihn bitte direkt im Kalender.", "The event can no longer be found. Please delete it in your calendar.") }
                client.callTool("google_calendar_delete_event", JSONObject().put("event_id", id).apply { CalendarPlan.account(_weekCalendar.value.json)?.let { put("account_email", it) } })
                CalendarPlan.remove(prefs, key)
            }.fold({ _calendarStatus.update { it - key } }, { x -> if (x is kotlinx.coroutines.CancellationException) throw x
                // Schon von Hand gelöscht: dann gibt es hier auch nichts mehr zu merken
                if (Regex("not found|404|410|gone|deleted", RegexOption.IGNORE_CASE).containsMatchIn(x.message.orEmpty())) { CalendarPlan.remove(prefs, key); _calendarStatus.update { it - key } }
                else _calendarStatus.update { it + (key to if (x is IllegalArgumentException) x.message.orEmpty() else errMsg(x)) } })
        } }
    }

    private val _coachAsked = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Dem Coach geschickte Vorschläge: "sending", "ok" oder eine Fehlermeldung. */
    val coachAsked: StateFlow<Map<String, String>> = _coachAsked
    fun askCoach(m: WeekCheck.Move) {
        val key = "${CalendarPlan.key(m.slot.session)}>${m.to}"; if (_coachAsked.value[key] in setOf("sending", "ok")) return; _coachAsked.update { it + (key to "sending") }
        viewModelScope.launch { runCatching { client.callTool("coaching_note_create", WeekCheck.coachArgs(m)) }.fold({ _coachAsked.update { it + (key to "ok") } }, { e -> if (e is kotlinx.coroutines.CancellationException) throw e; _coachAsked.update { it + (key to errMsg(e)) } }) }
    }

    /** Die ganze Aufzeichnung einer Einheit als GPX. In Abschnitten geholt, weil der Server lange Einheiten sonst grob abtastet. */
    suspend fun gpx(id: String, source: String?, a: JSONObject): String? {
        val sec = Units.seconds(a) ?: 3600.0; val step = (sec / 3600).toInt().coerceIn(1, 10); val lines = java.util.TreeMap<Int, String>(); val tRe = Regex("(?:^|\\s)t=(\\d+)"); var from = 0
        fun args() = JSONObject().put("source_activity_id", id).put("channels", "lat,lng,altitude,hr,cadence,watts").put("sample_seconds", step).apply { source?.let { put("source", it) } }
        while (from < sec + 60) {
            val whole = demo.value; val res = stream(args().apply { if (!whole) put("start_seconds", from).put("end_seconds", from + 900 * step - 1) }); val s = res.optJSONObject("stream"); val arr = s?.optJSONArray("samples") ?: if (from == 0) return null else break
            val got = (0 until arr.length()).mapNotNull { i -> arr.optString(i).let { l -> tRe.find(l)?.groupValues?.get(1)?.toIntOrNull()?.let { it to l } } }
            // Zählt ein Abschnitt seine Sekunden wieder ab null, kommt sein Anfang dazu
            val off = if (from > 0 && got.isNotEmpty() && got.first().first < from - step * 2 && s.optString("recorded_by") != "garmin_export") from else 0
            got.forEach { (sAt, l) -> lines[sAt + off] = if (off == 0) l else l.replaceFirst("t=$sAt", "t=${sAt + off}") }
            if (whole || s.optString("recorded_by") == "garmin_export") break; from += 900 * step
        }
        return withContext(Dispatchers.Default) { Export.gpx(a.optString("name"), a.optString("sportType"), a.optDouble("startTimeSec").takeIf { !it.isNaN() && it > 0 }?.toLong(), JSONObject().put("stream", JSONObject().put("samples", JSONArray(lines.values.toList())))) }
    }

    private fun loadCalendar() {
        viewModelScope.launch {
            cached("calendar")?.first?.let { _calendar.value = it }
            runCatching {
                val day = java.time.LocalDate.now()
                val z = java.time.ZoneId.systemDefault()
                _calendar.value = fetch("calendar", "google_calendar_get_events", JSONObject()
                    .put("time_min", day.atStartOfDay(z).toOffsetDateTime().toString())
                    .put("time_max", day.plusDays(2).atStartOfDay(z).toOffsetDateTime().toString())
                    .put("max_results", 50))
            }
        }
    }

    // ---------- Prognose ----------

    data class Prediction(val distance: String, val low: String, val high: String, val centre: String?, val note: String?,
                          val history: List<Pair<String, Double>>)

    private val _prediction = MutableStateFlow<Prediction?>(null)
    val prediction: StateFlow<Prediction?> = _prediction

    private fun hms(s: String?): Double? = s?.let { Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?").matchEntire(it) }?.let { m ->
        val (h, mi, se) = m.destructured; (h.toIntOrNull() ?: 0) * 3600.0 + (mi.toIntOrNull() ?: 0) * 60 + (se.toIntOrNull() ?: 0)
    }

    /** Lauf-Prognose für die Laufdistanz des Zielrennens; Verlauf wird lokal gemerkt (ein Wert pro Tag). */
    /** Selbst gewählte Renndistanzen (Schlüssel: RaceDistances.key), lokal gespeichert. */
    private val _raceDist = MutableStateFlow<Map<String, Distances>>(emptyMap())
    val raceDist: StateFlow<Map<String, Distances>> = _raceDist

    fun distancesFor(r: Race): Distances? =
        _raceDist.value[RaceDistances.key(r)] ?: RaceDistances.load(prefs, r)?.also { _raceDist.value = _raceDist.value + (RaceDistances.key(r) to it) }
            ?: RaceDistances.detect(r.name, r.notes)

    fun setDistances(r: Race, d: Distances?) {
        RaceDistances.save(prefs, r, d)
        _raceDist.value = if (d == null) _raceDist.value - RaceDistances.key(r) else _raceDist.value + (RaceDistances.key(r) to d)
    }

    // ---------- Verpflegung im Rennen ----------

    /** Erwartete Temperatur am Renntag: selbst gewählt oder aus der Vorhersage (ab 16 Tagen vorher). */
    data class RaceWeather(val tempC: Double, val forecast: Boolean, val place: String?)
    private val _raceWeather = MutableStateFlow<Map<String, RaceWeather>>(emptyMap())
    val raceWeather: StateFlow<Map<String, RaceWeather>> = _raceWeather
    private fun tempKey(r: Race) = "race_temp_${r.name}_${r.date}"

    fun weatherFor(r: Race): RaceWeather = _raceWeather.value[tempKey(r)] ?: RaceWeather(
        prefs.getFloat(tempKey(r), 20f).toDouble(), prefs.getBoolean(tempKey(r) + "_fc", false), prefs.getString(tempKey(r) + "_place", null),
    ).also { _raceWeather.value = _raceWeather.value + (tempKey(r) to it) }

    private fun putWeather(r: Race, w: RaceWeather) {
        prefs.edit().putFloat(tempKey(r), w.tempC.toFloat()).putBoolean(tempKey(r) + "_fc", w.forecast)
            .apply { if (w.place != null) putString(tempKey(r) + "_place", w.place) }.apply()
        _raceWeather.value = _raceWeather.value + (tempKey(r) to w)
    }

    fun setRaceTemp(r: Race, c: Double) = putWeather(r, weatherFor(r).copy(tempC = c, forecast = false))

    /** Vorhersage für den Renntag am Ort [place]; Fehler bleiben still (Temperatur bleibt wie sie war). */
    fun loadRaceForecast(r: Race, place: String) {
        viewModelScope.launch {
            runCatching {
                val f = fetch("race_fc_${r.name}", "get_weather_forecast", JSONObject().put("location", place)
                    .put("forecast_days", 16).put("include_hourly", false).put("units", "metric"))
                RaceFuel.dayTemp(f, r.date.toString())?.let { putWeather(r, RaceWeather(it, true, place)) }
            }
        }
    }

    private val _sweatTests = MutableStateFlow(RaceFuel.loadTests(prefs))
    val sweatTests: StateFlow<List<RaceFuel.SweatTest>> = _sweatTests
    fun addSweatTest(t: RaceFuel.SweatTest) { _sweatTests.value = (_sweatTests.value + t).sortedByDescending { it.date }; RaceFuel.saveTests(prefs, _sweatTests.value) }
    fun removeSweatTest(t: RaceFuel.SweatTest) { _sweatTests.value = _sweatTests.value - t; RaceFuel.saveTests(prefs, _sweatTests.value) }

    private val _sweatCandidates = MutableStateFlow<Load<List<RaceFuel.Candidate>>>(Load.Idle)
    /** Einheiten der letzten 30 Tage mit einer Wiegung direkt davor und danach (Withings). */
    val sweatCandidates: StateFlow<Load<List<RaceFuel.Candidate>>> = _sweatCandidates

    fun findSweatCandidates() {
        if (_sweatCandidates.value is Load.Loading) return
        _sweatCandidates.value = Load.Loading
        viewModelScope.launch {
            _sweatCandidates.value = runCatching {
                val zone = java.time.ZoneId.systemDefault()
                val w = fetch("sweat_weights", "withings_get_measurements", JSONObject()
                    .put("startdate", java.time.LocalDate.now().minusDays(30).toString()).put("meastypes", "1"))
                val weigh = RaceFuel.weighIns(w)
                // Tage mit mindestens zwei Wiegungen im Abstand von 30 min oder mehr
                val days = weigh.groupBy { java.time.Instant.ofEpochSecond(it.first).atZone(zone).toLocalDate() }
                    .filter { (_, l) -> l.maxOf { it.first } - l.minOf { it.first } >= 1800 }.keys.sortedDescending().take(6)
                val place = runCatching { Weather.place(cached("location")?.first) }.getOrNull()
                days.mapNotNull { day ->
                    runCatching {
                        val d = fetch("sweat_act_$day", "get_activity_detail", JSONObject().put("date", day.toString()))
                        val a = d.optJSONObject("activity") ?: return@runCatching null
                        val start = a.optLong("startTimeSec").takeIf { it > 0 } ?: return@runCatching null
                        val dur = Units.seconds(a)?.toLong()?.takeIf { it >= 1800 } ?: return@runCatching null
                        val (before, after) = RaceFuel.match(weigh, start, dur) ?: return@runCatching null
                        val h = dur / 3600.0
                        val kcal = d.optDouble("energy_kcal").takeIf { !it.isNaN() && it > 0 }?.div(h)
                        val temp = a.optDouble("tempC").takeIf { !it.isNaN() } ?: place?.let { pl ->
                            val args = JSONObject().put("start_date", day.toString()).put("end_date", day.toString()).put("units", "metric")
                            if (pl.lat != null && pl.lon != null) args.put("latitude", pl.lat).put("longitude", pl.lon) else args.put("location", pl.city)
                            runCatching { RaceFuel.dayTemp(fetch("hist_weather_$day", "get_historical_weather", args), day.toString()) }.getOrNull()
                        }
                        RaceFuel.Candidate(day.toString(), a.optString("name"), h, before, after, kcal, temp)
                    }.getOrNull()
                }
            }.fold({ Load.Ok(it) }, { Load.Ok(emptyList()) })
        }
    }

    private val _perf = MutableStateFlow<JSONObject?>(null)
    /** Leistungswerte (FTP, Schwimm-Schwelle) für die Zielzeit-Schätzung. */
    val perf: StateFlow<JSONObject?> = _perf

    fun loadPerf() {
        viewModelScope.launch {
            val c = cached("perf")
            c?.first?.let { _perf.value = it }
            if (c != null && c.second > System.currentTimeMillis() - 86_400_000L) return@launch
            runCatching { _perf.value = fetch("perf", "get_performance_estimates") }
        }
    }

    /** Merkt sich die Mitte der Zielzeit-Schätzung (eine pro Tag) für den Verlauf. */
    fun rememberEstimate(raceDate: String, sec: Double): List<Pair<String, Double>> {
        return SeasonHistory.rememberEstimate(prefs, raceDate, sec)
    }

    fun loadPrediction(distance: String, race: String?) {
        viewModelScope.launch {
            fun build(o: JSONObject): Prediction? {
                val band = o.optJSONObject("band") ?: return null
                val hist = runCatching { JSONObject(prefs.getString("pred_hist_$distance", "{}")!!) }.getOrDefault(JSONObject())
                val list = hist.keys().asSequence().map { it to hist.optDouble(it) }.sortedBy { it.first }.toList()
                val note = when {
                    o.optBoolean("durability_widened") -> t("Langsames Ende ist breit, weil dein längster Lauf in 90 Tagen (${o.optDouble("longest_run_km_90d").let { if (it.isNaN()) "?" else it.toString().replace('.', ',') }} km) noch kurz ist.", "The slow end is wide because your longest run in 90 days (${o.optDouble("longest_run_km_90d").let { if (it.isNaN()) "?" else it.toString() }} km) is still short.")
                    else -> null
                }
                return Prediction(distance, band.optString("low"), band.optString("high"), o.optString("centre").takeIf { it.isNotBlank() }, note, list)
            }
            cached("pred_$distance")?.first?.let { c -> build(c)?.let { _prediction.value = it } }
            runCatching {
                val args = JSONObject().put("distance", distance); race?.let { args.put("race", it) }
                val o = fetch("pred_$distance", "get_race_prediction", args)
                hms(o.optString("centre"))?.let { sec -> SeasonHistory.rememberPrediction(prefs, distance, sec) }
                build(o)?.let { _prediction.value = it }
            }
        }
    }

    // ---------- Langzeit-Trends ----------

    private val _trends = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val trends: StateFlow<Load<JSONObject>> = _trends

    private var trendsJob: Job? = null

    /** Tageswerte der letzten 12 Monate: in 16-Tage-Stücken parallel geladen, neueste zuerst; einmal am Tag frisch. */
    fun loadTrends(force: Boolean = false) {
        if (trendsJob?.isActive == true) return
        trendsJob = viewModelScope.launch {
            val c = cached("trends365")
            // Ohne Gewicht: noch vor 3.68.0 gespeichert
            val fresh = c != null && c.second > System.currentTimeMillis() - 86_400_000L && rowsOf(c.first).lastOrNull()?.has("weight") != false
            if (c != null) _trends.value = Load.Ok(c.first, refreshing = !fresh || force, savedAt = c.second)
            else if (_trends.value !is Load.Ok) _trends.value = Load.Loading
            if (fresh && !force) return@launch
            val today = java.time.LocalDate.now()
            val chunks = (0 until 23).map { i ->
                val end = today.minusDays(16L * i)
                end.minusDays(15) to end
            }
            val results = java.util.concurrent.ConcurrentHashMap<Int, List<JSONObject>>()
            fun slim(r: JSONObject) = JSONObject().put("date", r.optString("date")).put("ctl", r.opt("ctl")).put("hrv", r.opt("hrv"))
                .put("rdy", r.opt("readinessScoreV2")).put("load", r.opt("dailyLoad"))
                .put("restingHr", r.opt("restingHr")).put("sleepDurationMin", r.opt("sleepDurationMin"))
                .put("weight", r.opt("weight")?.takeIf { r.optString("weightSource") != "whoop_profile" } ?: JSONObject.NULL)
            fun merged() = JSONObject().put("rows", JSONArray(results.values.flatten().distinctBy { it.optString("date") }.sortedBy { it.optString("date") }))
            val gate = kotlinx.coroutines.sync.Semaphore(5)
            val failures = java.util.concurrent.atomic.AtomicInteger()
            kotlinx.coroutines.coroutineScope {
                chunks.forEachIndexed { i, (start, end) ->
                    launch {
                        gate.acquire()
                        try {
                            val rows = mutableListOf<JSONObject>()
                            var cursor: String? = null
                            var pages = 0
                            do {
                                val args = JSONObject().put("start", start.toString()).put("end", end.toString())
                                cursor?.let { args.put("cursor", it) }
                                val page = client.callTool("get_daily_metrics", args)
                                rows += rowsOf(page).map(::slim)
                                cursor = page.optString("next_cursor").takeIf { it.isNotBlank() && it != "null" }
                                pages++
                            } while (cursor != null && pages < 3)
                            results[i] = rows
                            // Ohne gespeicherte Daten sofort zeigen, was schon da ist (neueste Wochen zuerst)
                            if (c == null) _trends.value = Load.Ok(merged(), refreshing = true)
                        } catch (e: Exception) {
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            failures.incrementAndGet()
                        } finally {
                            gate.release()
                        }
                    }
                }
            }
            if (results.isEmpty()) {
                val cur = _trends.value
                _trends.value = if (cur is Load.Ok) cur.copy(refreshing = false) else Load.Error(t("Trends konnten nicht geladen werden.", "Trends could not be loaded."))
                return@launch
            }
            val all = merged()
            if (failures.get() == 0) withContext(Dispatchers.IO) { cache.put("trends365", all.toString()) }
            _trends.value = Load.Ok(all, savedAt = System.currentTimeMillis())
        }
    }

    private val _milestones = MutableStateFlow<List<Milestone>>(emptyList())
    val milestones: StateFlow<List<Milestone>> = _milestones

    fun loadMilestones() {
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            fun compute(summary: JSONObject?, curves: JSONObject?) {
                val cd = runCatching { health.athletedata.app.widget.CountdownDataSource.read(getApplication(), today) }.getOrNull()
                _milestones.value = Milestones.all(cd?.name, cd?.date, curves, summary, today)
            }
            compute(cached("training_28")?.first, cached("curves")?.first)
            val summary = runCatching { fetch("training_28", "get_analytics_summary", JSONObject().put("days", 28)) }.getOrNull()
            val curves = cached("curves")?.takeIf { it.second > System.currentTimeMillis() - 86_400_000L }?.first ?: runCatching {
                val o = JSONObject()
                o.put("power90", client.callTool("get_power_curve", JSONObject().put("window_days", 90)))
                o.put("power365", client.callTool("get_power_curve", JSONObject().put("window_days", 365)))
                withContext(Dispatchers.IO) { cache.put("curves", o.toString()) }
                o
            }.getOrNull()
            compute(summary ?: cached("training_28")?.first, curves)
        }
    }

    /** Wochenrückblick: Story-Seiten und die Daten für die Teilen-Karten. */
    data class Recap(val pages: List<RecapPage>, val week: WeekShare?, val start: java.time.LocalDate? = null)

    private val _recap = MutableStateFlow<Load<Recap>>(Load.Idle)
    val recap: StateFlow<Load<Recap>> = _recap

    /** PMC-Werte am Ende einer vergangenen Woche (aus der Wochen-Zusammenfassung). */
    private fun pmcOfWeek(summary: JSONObject?): JSONObject? {
        val w = summary?.optJSONObject("pmc")?.optJSONObject("window") ?: return null
        val end = w.optJSONObject("end") ?: return null
        return JSONObject().put("ctl", end.opt("ctl")).put("tsb", end.opt("tsb")).put("ramp_rate", w.opt("ctl_change"))
    }

    private fun recapOf(
        summary: JSONObject?, sessions: JSONObject?, sleep: JSONObject?, pmc: JSONObject?, start: java.time.LocalDate,
        ctx: JSONObject? = null, daily: JSONObject? = null, next: JSONObject? = null, old: JSONObject? = null,
    ): Recap {
        val cd = runCatching { health.athletedata.app.widget.CountdownDataSource.read(getApplication()) }.getOrNull()
        var pages = WeekRecap.pages(summary, sleep, pmc, start, ctx, sessions, daily, next, cd?.name, cd?.date)
        Compare.yearAgo(summary, old)?.let { y ->
            val i = pages.indexOfFirst { it.key == "outlook" }.takeIf { it >= 0 } ?: pages.size
            pages = pages.toMutableList().apply { add(i, Compare.page(y, start.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear()))) }
        }
        return Recap(pages, WeekShareBuilder.build(summary, sessions, sleep, pmc, start, cd?.name, cd?.date, ctx), start)
    }

    /** [start] = Montag einer früheren Woche (Archiv); null = die aktuelle Rückblick-Woche. */
    fun loadRecap(force: Boolean = false, start: java.time.LocalDate? = null) {
        val latest = WeekRecap.weekStart(java.time.LocalDate.now())
        val wk = start ?: latest
        val cur = (_recap.value as? Load.Ok)?.value
        if (!force && cur != null && (start == null || cur.start == wk)) return
        viewModelScope.launch {
            val end = wk.plusDays(6)
            val isLatest = wk == latest
            val key = if (isLatest) "recap_week" else "recap_week_$wk"
            if (_recap.value !is Load.Ok || (_recap.value as? Load.Ok)?.value?.start != wk) {
                val s = cached(key)?.first
                _recap.value = if (s != null && s.optString("period").startsWith(wk.toString()))
                    Load.Ok(recapOf(s, cached(if (isLatest) "recap_sessions" else "recap_sessions_$wk")?.first, if (isLatest) cached("sleep_8")?.first else null,
                        if (isLatest) cached("pmc")?.first else pmcOfWeek(s), wk, cached("recap_ctx_$wk")?.first, cached("recap_daily_$wk")?.first,
                        if (isLatest) cached("recap_next")?.first else null), refreshing = true)
                else Load.Loading
            }
            runCatching {
                coroutineScope {
                    val summary = async { fetch(key, "get_analytics_summary", JSONObject().put("start", wk.toString()).put("end", end.toString())) }
                    val sessions = async { runCatching { fetch(if (isLatest) "recap_sessions" else "recap_sessions_$wk", "analyze_pattern",
                        JSONObject().put("view", "sessions").put("start", wk.toString()).put("end", end.toString())) }.getOrNull() }
                    val ctx = async { runCatching { fetch("recap_ctx_$wk", "get_analytics_summary", JSONObject().put("start", wk.minusWeeks(11).toString())
                        .put("end", end.toString()).put("include", JSONArray().put("volume").put("zones"))) }.getOrNull() }
                    val daily = async { runCatching { fetch("recap_daily_$wk", "get_daily_metrics", JSONObject().put("start", wk.toString()).put("end", end.toString())) }.getOrNull() }
                    val sleep = async { if (isLatest) runCatching { fetch("sleep_8", "get_sleep", JSONObject().put("days", 8)) }.getOrNull() else null }
                    val pmc = async { if (isLatest) runCatching { fetch("pmc", "get_pmc_status") }.getOrNull() else null }
                    val next = async { if (isLatest) runCatching { fetch("recap_next", "get_planned_workouts", JSONObject().put("start_date", end.plusDays(1).toString())
                        .put("end_date", end.plusDays(7).toString())) }.getOrNull() else null }
                    val old = async { runCatching { fetch("recap_week_ago_$wk", "get_analytics_summary", JSONObject().put("start", wk.minusWeeks(52).toString())
                        .put("end", wk.minusWeeks(52).plusDays(6).toString())) }.getOrNull() }
                    val s = summary.await()
                    recapOf(s, sessions.await(), sleep.await(), if (isLatest) pmc.await() else pmcOfWeek(s), wk, ctx.await(), daily.await(), next.await(), old.await())
                }.also {
                    if (it.pages.isEmpty()) throw McpException(t("Für diese Woche gibt es noch keine Daten.", "There is no data for this week yet."))
                }
            }.onSuccess { _recap.value = Load.Ok(it) }
                .onFailure { e -> val c = _recap.value; _recap.value = if (c is Load.Ok && c.value.start == wk) c.copy(refreshing = false) else Load.Error(errMsg(e)) }
        }
    }

    private val _recapArchive = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    /** Die letzten 12 Wochen (weekly_volume) fürs Archiv. */
    val recapArchive: StateFlow<Load<JSONObject>> = _recapArchive

    fun loadRecapArchive(force: Boolean = false) {
        val wk = WeekRecap.weekStart(java.time.LocalDate.now())
        loadCached(_recapArchive, "recap_ctx_$wk", force) {
            fetch("recap_ctx_$wk", "get_analytics_summary", JSONObject().put("start", wk.minusWeeks(11).toString())
                .put("end", wk.plusDays(6).toString()).put("include", JSONArray().put("volume").put("zones")))
        }
    }

    private val _monthRecap = MutableStateFlow<Load<List<RecapPage>>>(Load.Idle)
    val monthRecap: StateFlow<Load<List<RecapPage>>> = _monthRecap
    private val _monthShown = MutableStateFlow<java.time.YearMonth?>(null)
    val monthShown: StateFlow<java.time.YearMonth?> = _monthShown

    fun loadMonthRecap(month: java.time.YearMonth, force: Boolean = false) {
        if (!force && _monthShown.value == month && _monthRecap.value is Load.Ok) return
        _monthShown.value = month
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val end = minOf(month.atEndOfMonth(), today)
            val prev = month.minusMonths(1)
            val c = cached("month_$month")?.first
            _monthRecap.value = if (c != null) Load.Ok(WeekStory.monthPages(c, cached("month_$prev")?.first, month), refreshing = true) else Load.Loading
            runCatching {
                coroutineScope {
                    val s = async { fetch("month_$month", "get_analytics_summary", JSONObject().put("start", month.atDay(1).toString()).put("end", end.toString())) }
                    val p = async { runCatching { fetch("month_$prev", "get_analytics_summary", JSONObject().put("start", prev.atDay(1).toString()).put("end", prev.atEndOfMonth().toString())) }.getOrNull() }
                    WeekStory.monthPages(s.await(), p.await(), month)
                }.also { if (it.isEmpty()) throw McpException(t("Für diesen Monat gibt es noch keine Daten.", "There is no data for this month yet.")) }
            }.onSuccess { if (_monthShown.value == month) _monthRecap.value = Load.Ok(it) }
                .onFailure { e -> if (_monthShown.value == month) { val cur = _monthRecap.value; _monthRecap.value = if (cur is Load.Ok) cur.copy(refreshing = false) else Load.Error(errMsg(e)) } }
        }
    }

    // ---------- Jahresrückblick ----------

    private val _yearRecap = MutableStateFlow<Load<List<RecapPage>>>(Load.Idle)
    val yearRecap: StateFlow<Load<List<RecapPage>>> = _yearRecap

    private val _yearShare = MutableStateFlow<YearShare?>(null)
    val yearShare: StateFlow<YearShare?> = _yearShare

    fun loadYearRecap(force: Boolean = false) {
        if (!force && _yearRecap.value is Load.Ok) return
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val year = YearRecap.year(today)
            val end = minOf(today, java.time.LocalDate.of(year, 12, 31))
            fun build(summary: JSONObject?): List<RecapPage> {
                val cd = runCatching { health.athletedata.app.widget.CountdownDataSource.read(getApplication()) }.getOrNull()
                val swim = _swimBests.value
                _yearShare.value = runCatching { YearRecap.share(summary, null, year, _curves.value.let { (it as? Load.Ok)?.value }) }.getOrNull()
                return YearRecap.pages(summary, null, year, _curves.value.let { (it as? Load.Ok)?.value }, swim, cd?.name, cd?.date, today)
            }
            if (_yearRecap.value !is Load.Ok) {
                val c = cached("year_$year")?.first
                _yearRecap.value = if (c != null) Load.Ok(build(c), refreshing = true) else Load.Loading
            }
            runCatching {
                val summary = fetch("year_$year", "get_analytics_summary", JSONObject().put("start", "$year-01-01").put("end", end.toString()))
                if (_curves.value !is Load.Ok) cached("curves")?.first?.let { _curves.value = Load.Ok(it) }
                if (_swimBests.value == null) cached("swim_summary")?.first?.optJSONArray("swims")?.let { a ->
                    _swimBests.value = SwimBests.summary(a.objects().map { SwimBests.Swim.fromJson(it) }, today, 1, 1)
                }
                build(summary).also { if (it.isEmpty()) throw McpException(t("Für dieses Jahr gibt es noch keine Daten.", "There is no data for this year yet.")) }
            }.onSuccess { _yearRecap.value = Load.Ok(it) }
                .onFailure { e -> val c = _yearRecap.value; _yearRecap.value = if (c is Load.Ok) c.copy(refreshing = false) else Load.Error(errMsg(e)) }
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
            (0 until arr.length()).mapNotNull { i ->
                val t = arr.optJSONObject(i) ?: return@mapNotNull null
                ToolInfo(t.optString("name").ifBlank { return@mapNotNull null }, t.optString("description"), t.optJSONObject("inputSchema"))
            },
            conn.strings().toSet(),
        )
    }.getOrNull()

    // ---------- Ernährung ----------

    private val _nutrition = MutableStateFlow<Nutrition.Day?>(null)
    val nutrition: StateFlow<Nutrition.Day?> = _nutrition
    private val _recentFood = MutableStateFlow<List<Pair<java.time.LocalDate, Nutrition.Favorite>>>(emptyList())
    val recentFood: StateFlow<List<Pair<java.time.LocalDate, Nutrition.Favorite>>> = _recentFood
    private val _frequentFood = MutableStateFlow<List<Frequent.Meal>>(emptyList())
    /** Oft gegessen, passend zur Uhrzeit. */
    val frequentFood: StateFlow<List<Frequent.Meal>> = _frequentFood
    val favorites = MutableStateFlow(Nutrition.loadFavorites(prefs))
    /** Wochen-Check im Plan öffnen (aus Suche oder Benachrichtigung). */
    val weekCheckOpen = MutableStateFlow(false)
    /** Briefing vorlesen, sobald „Heute“ da ist. */
    val listenNow = MutableStateFlow(false)
    val foodOpen = MutableStateFlow(false)
    /** Seite auf „Heute“, die eine Benachrichtigung öffnen soll (z. B. "id|quelle|" für eine Einheit, "plan:id"). */
    val todayNav = MutableStateFlow<String?>(null)
    /** Wunsch einer Seite, zu einem anderen Reiter zu wechseln. */
    val tabNav = MutableStateFlow<Int?>(null)
    /** Vom Teilen-Widget: Teilen-Dialog der geöffneten Einheit gleich mit dem Sticker öffnen. */
    /** Teilen-Dialog beim Öffnen der Einheit sofort zeigen, in diesem Stil (null = nicht). */
    val autoShare = MutableStateFlow<OverlayStyle?>(null)
    /** Karte, mit der das Studio dabei aufgeht (aus der Galerie); null = der Lieblingsstil. */
    val autoCard = MutableStateFlow<String?>(null)
    /** Seite in Fortschritt → Übersicht, die von außen geöffnet werden soll. */
    val trainingNav = MutableStateFlow<String?>(null)
    private var nutritionJob: Job? = null

    /** Läuft gerade ein Neuladen der Ernährung (für „Ziehen zum Aktualisieren“). */
    val nutritionRefreshing = MutableStateFlow(false)

    fun refreshNutrition() {
        nutritionRefreshing.value = true
        nutritionJob?.cancel()
        loadNutritionTrend(force = true)
        // Heute neu laden: liefert die Einheiten des Tages und startet danach die Ernährung neu
        loadToday(force = true)
        // Sicherheitsnetz: Kreisel nie länger als 20 s stehen lassen
        viewModelScope.launch { kotlinx.coroutines.delay(20_000); nutritionRefreshing.value = false }
    }

    fun loadNutrition() {
        if (nutritionJob?.isActive == true) return
        nutritionJob = viewModelScope.launch {
          try {
            val day = java.time.LocalDate.now()
            val zone = java.time.ZoneId.systemDefault()
            fun build(log: JSONObject?, targets: JSONObject?, daily: JSONObject?, kcal: Map<String, Double>) {
                val td = (_today.value as? Load.Ok)?.value
                val sessions = runCatching { Nutrition.sessions(td?.activities, day, kcal) }.getOrDefault(emptyList())
                _nutrition.value = runCatching {
                    Nutrition.build(log, targets, daily, sessions, td?.plan, day, weightKg = knownWeight(daily), zone = zone)
                }.getOrNull()
                updateHydrationGoal(daily, sessions, td?.plan, day)
                refreshNutritionWidget()
                _recentFood.value = Nutrition.recent(log, day)
                _frequentFood.value = runCatching { Frequent.of(log, day, java.time.LocalTime.now().hour, favorites.value, zone = zone) }.getOrDefault(emptyList())
            }
            if (weightHistory == null) weightHistory = cached("history")?.first
            // Zuerst den Zwischenspeicher zeigen
            build(cached("food")?.first, cached("food_targets")?.first, cached("daily30")?.first, emptyMap())
            val log = async { runCatching { fetch("food", "food_log_get", JSONObject().put("start_date", day.minusDays(28).toString())
                .put("end_date", day.toString()).put("timezone", zone.id).put("limit", 250)) }.getOrNull() }
            val targets = async { runCatching { fetch("food_targets", "nutrition_targets_get") }.getOrNull() }
            val daily = async { runCatching { fetch("daily30", "get_daily_metrics", JSONObject().put("days", 30)) }.getOrNull() }
            // kcal der weiteren Einheiten des Tages (die Haupteinheit liefert sie schon mit)
            val others = (_today.value as? Load.Ok)?.value?.activities?.optJSONArray("other_activities_on_date")
            val ids = (0 until (others?.length() ?: 0)).mapNotNull { others!!.optJSONObject(it)?.optString("source_activity_id")?.takeIf { s -> s.isNotBlank() } }.take(4)
            // Details der weiteren Einheiten: kcal für die Energiebilanz, Puls/Watt/Last für die Liste auf „Heute“
            val details = ids.map { id -> async { id to runCatching {
                cached("kcal_$id")?.first?.takeIf { it.optJSONObject("activity")?.has("avgHr") == true || it.has("energy_kcal") }
                    ?: fetch("kcal_$id", "get_activity_detail", JSONObject().put("source_activity_id", id))
            }.getOrNull() } }.awaitAll().mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
            _sessionDetails.value = details
            val kcal = details.mapNotNull { (k, v) -> v.optDouble("energy_kcal").takeIf { !it.isNaN() }?.let { k to it } }.toMap()
            daily30 = daily.await() ?: cached("daily30")?.first
            _infection.value = Infection.check(daily30)
            build(log.await() ?: cached("food")?.first, targets.await() ?: cached("food_targets")?.first, daily30, kcal)
            buildRaceWeek()
          } finally { nutritionRefreshing.value = false }
        }
    }

    // ---------- Trinken ----------

    val drinks = MutableStateFlow(Hydration.loadEntries(prefs))
    val drinkSizes = MutableStateFlow(Hydration.loadCustom(prefs))
    private val _hydrationGoal = MutableStateFlow<Hydration.Goal?>(null)
    val hydrationGoal: StateFlow<Hydration.Goal?> = _hydrationGoal
    private val _hydrationTip = MutableStateFlow<String?>(null)
    val hydrationTip: StateFlow<String?> = _hydrationTip

    private fun updateHydrationGoal(daily: JSONObject?, sessions: List<Nutrition.Session>, plan: JSONObject?, day: java.time.LocalDate) {
        val done = sessions.sumOf { it.minutes }
        val doneKeys = sessions.map { WeekShareBuilder.sportKey(it.sport) }.toSet()
        val arr = plan?.optJSONArray("sessions")
        val open = (0 until (arr?.length() ?: 0)).mapNotNull { arr!!.optJSONObject(it) }.filter {
            it.optString("date") == day.toString() && it.optString("status") == "planned" && it.optString("sport") != "Rest" &&
                WeekShareBuilder.sportKey(it.optString("sport")) !in doneKeys
        }.sumOf { it.optDouble("targetDurationMin").takeIf { v -> !v.isNaN() } ?: 0.0 }
        val temp = _weather.value?.windows?.maxOfOrNull { it.tempMax }
        val factor = RaceFuel.personalFactor(RaceFuel.loadTests(prefs))
        _hydrationGoal.value = Hydration.goal(knownWeight(daily), done + open, temp, factor)
        _hydrationTip.value = Hydration.sessionTip(open, temp, factor)
    }

    fun addDrink(size: Hydration.Size) {
        val e = Hydration.Entry(java.time.LocalDate.now().toString(), System.currentTimeMillis(), size.ml, size.name)
        drinks.value = drinks.value + e
        Hydration.saveEntries(prefs, drinks.value)
        refreshNutritionWidget()
    }

    private fun refreshNutritionWidget() {
        val d = _nutrition.value
        health.athletedata.app.widget.NutritionWidgetSource.save(getApplication(), d?.eatenKcal, d?.need, d?.eatenProtein, d?.protein?.grams, _hydrationGoal.value?.ml)
        viewModelScope.launch { health.athletedata.app.widget.NutritionWidget.refresh(getApplication()) }
    }

    /** Nimmt den letzten Eintrag von heute zurück. */
    fun undoDrink() {
        val today = java.time.LocalDate.now().toString()
        val last = drinks.value.lastOrNull { it.date == today } ?: return
        drinks.value = drinks.value - last
        Hydration.saveEntries(prefs, drinks.value)
        refreshNutritionWidget()
    }

    fun addDrinkSize(name: String, ml: Int) {
        if (name.isBlank() || ml !in 50..3000) return
        drinkSizes.value = drinkSizes.value.filterNot { it.de.equals(name.trim(), true) } + Hydration.Size("c_" + name.trim(), "⭐", name.trim(), name.trim(), ml)
        Hydration.saveCustom(prefs, drinkSizes.value)
    }

    fun removeDrinkSize(s: Hydration.Size) { drinkSizes.value = drinkSizes.value - s; Hydration.saveCustom(prefs, drinkSizes.value) }

    /** Trägt eine Mahlzeit in athletedata ein; optional als Favorit merken. */
    fun logFood(f: Nutrition.Favorite, mealType: String, favorite: Boolean, onDone: (Boolean) -> Unit = {}) {
        if (favorite && favorites.value.none { it.name.equals(f.name, true) }) {
            favorites.value = favorites.value + f; Nutrition.saveFavorites(prefs, favorites.value)
            Shortcuts.update(getApplication())
        }
        viewModelScope.launch {
            val ok = runCatching { client.callTool("food_log_entry", Nutrition.entryArgs(f, mealType)) }.isSuccess
            onDone(ok)
            if (ok) { nutritionJob?.cancel(); loadNutrition() }
        }
    }

    /** Ändert die Menge eines eigenen Eintrags in athletedata. */
    fun updateFood(id: String, f: Nutrition.Favorite, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = runCatching { client.callTool("food_log_update", Nutrition.updateArgs(id, f)) }.isSuccess
            onDone(ok)
            if (ok) { nutritionJob?.cancel(); loadNutrition() }
        }
    }

    /** Löscht einen eigenen Eintrag in athletedata. */
    fun deleteFood(id: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = runCatching { client.callTool("food_log_delete", JSONObject().put("id", id)) }.isSuccess
            onDone(ok)
            if (ok) { nutritionJob?.cancel(); loadNutrition() }
        }
    }

    /**
     * Letztes bekanntes Gewicht: aus den Tageswerten, sonst aus dem Saison-Verlauf (13 Wochen), sonst gemerkt.
     * Ohne Wiegen in den letzten Tagen fehlten sonst die Eiweiß-, KH- und Fett-Ziele.
     */
    private var weightHistory: JSONObject? = null
    private fun knownWeight(daily: JSONObject?): Double? {
        val w = Nutrition.weight(daily)
            ?: (_season.value as? Load.Ok)?.value?.history?.lastOrNull { it.weight != null }?.weight
            ?: rowsOf(weightHistory).sortedByDescending { it.optString("date") }
                .firstNotNullOfOrNull { r -> r.optDouble("weight").takeIf { !it.isNaN() && it > 0 && r.optString("weightSource") != "whoop_profile" } }
        if (w != null) { prefs.edit().putFloat("last_weight_kg", w.toFloat()).apply(); return w }
        return prefs.getFloat("last_weight_kg", 0f).takeIf { it > 0f }?.toDouble()
    }

    private var daily30: JSONObject? = null
    private val _infection = MutableStateFlow<Infection.Warning?>(null)
    /** Infekt-Frühwarnung für heute (null = alles normal). */
    val infection: StateFlow<Infection.Warning?> = _infection

    // ---------- Schlaf-Regelmäßigkeit (14 Nächte) ----------
    private val _sleepRegularity = MutableStateFlow<SleepRegularity.Result?>(null)
    val sleepRegularity: StateFlow<SleepRegularity.Result?> = _sleepRegularity
    fun loadSleepRegularity() {
        viewModelScope.launch {
            cached("sleep_14")?.first?.let { _sleepRegularity.value = SleepRegularity.analyze(it) }
            runCatching { fetch("sleep_14", "get_sleep", JSONObject().put("days", 14)) }.getOrNull()?.let { _sleepRegularity.value = SleepRegularity.analyze(it) }
        }
    }

    // ---------- Sichern und übertragen ----------
    fun exportBackup(): String = Backup.export(prefs).toString(2)
    /** Liest eine Sicherung ein; danach muss die App neu starten, damit alle Bereiche die Werte übernehmen. */
    fun restoreBackup(json: JSONObject): Int = Backup.restore(prefs, json).also { prefs.edit().putLong("backup_restored", System.currentTimeMillis()).apply() }
    fun lastBackup(): Long = prefs.getLong("backup_exported", 0L)
    fun markExported() { prefs.edit().putLong("backup_exported", System.currentTimeMillis()).apply() }
    private val _sessionDetails = MutableStateFlow<Map<String, JSONObject>>(emptyMap())
    /** get_activity_detail der weiteren Einheiten von heute (nach Quell-ID). */
    val sessionDetails: StateFlow<Map<String, JSONObject>> = _sessionDetails

    // ---------- Rennwoche ----------

    private val _raceWeek = MutableStateFlow<health.athletedata.app.ui.RaceWeekUi?>(null)
    val raceWeek: StateFlow<health.athletedata.app.ui.RaceWeekUi?> = _raceWeek

    fun buildRaceWeek() {
        val s = (_season.value as? Load.Ok)?.value
        val today = java.time.LocalDate.now()
        if (s == null || !RaceWeek.active(s.raceDate, today)) { _raceWeek.value = null; return }
        val race = Race(s.raceName, s.raceDate, "A", s.raceType)
        val td = (_today.value as? Load.Ok)?.value
        val kg = Nutrition.weight(daily30) ?: s.history.lastOrNull { it.weight != null }?.weight
        val start = RaceWeek.startTime(prefs, race)
        val w = weatherFor(race)
        _raceWeek.value = health.athletedata.app.ui.RaceWeekUi(
            race, RaceWeek.daysTo(race.date, today), RaceWeek.taper(daily30, td?.plan, race.date, today),
            RaceWeek.carbLoading(race.date, kg), _nutrition.value?.eatenCarbs,
            RaceWeek.defaultItems(race) + RaceWeek.custom(prefs), RaceWeek.checked(prefs, race),
            onToggle = { id -> val c = RaceWeek.checked(prefs, race); RaceWeek.setChecked(prefs, race, if (id in c) c - id else c + id); buildRaceWeek() },
            onAdd = { txt -> RaceWeek.addCustom(prefs, txt); buildRaceWeek() },
            start = start, onStart = { t -> RaceWeek.setStartTime(prefs, race, t); buildRaceWeek() },
            timeline = start?.let { RaceWeek.timeline(it, race, kg) }.orEmpty(),
            weather = t("${if (w.forecast) "Vorhersage" else "Erwartet"}: ${Math.round(w.tempC)} °C", "${if (w.forecast) "Forecast" else "Expected"}: ${Math.round(w.tempC)} °C") + (w.place?.let { " · $it" } ?: ""),
        )
    }

    // ---------- Einheit: Verpflegung und Intervalle ----------

    private val _sessionFood = MutableStateFlow<Map<String, JSONObject>>(emptyMap())
    val sessionFood: StateFlow<Map<String, JSONObject>> = _sessionFood
    fun loadSessionFood(date: String) {
        if (_sessionFood.value.containsKey(date)) return
        viewModelScope.launch {
            val r = runCatching { fetch("food_$date", "food_log_get", JSONObject().put("start_date", date).put("end_date", date)
                .put("timezone", java.time.ZoneId.systemDefault().id).put("detail", "full")) }.getOrNull() ?: cached("food_$date")?.first
            if (r != null) _sessionFood.value = _sessionFood.value + (date to r)
        }
    }

    private val _intervalStreams = MutableStateFlow<Map<String, JSONObject>>(emptyMap())
    val intervalStreams: StateFlow<Map<String, JSONObject>> = _intervalStreams
    fun loadIntervalStream(id: String, source: String?, durationSec: Double?) {
        if (_intervalStreams.value.containsKey(id)) return
        viewModelScope.launch {
            // Alle Kanäle für Intervall-Vergleich, Teilen-Graph und die Rad-Diagramme (Leistung, Puls, Trittfrequenz, Tempo, Höhe, Strecke)
            val args = JSONObject().put("source_activity_id", id).put("channels", "watts,hr,cadence,velocity,altitude,distance")
                .put("sample_seconds", ((durationSec ?: 3600.0) / 900).toInt().coerceIn(2, 10))
            if (source != null) args.put("source", source)
            // Auch ohne Ergebnis eintragen (leer), damit die Seite nicht ewig „lädt“
            val res = runCatching { stream(args) }.getOrNull() ?: JSONObject()
            _intervalStreams.value = _intervalStreams.value + (id to res)
        }
    }

    /** Geplante Einheit zur Aktivität: verknüpft oder gleicher Tag und Sport mit Intervallen. */
    fun planFor(activity: JSONObject?): JSONObject? {
        val a = activity ?: return null
        val sessions = listOfNotNull((_today.value as? Load.Ok)?.value?.plan, (_plan.value as? Load.Ok)?.value?.let { JSONObject().put("sessions", JSONArray(it.sessions)) })
            .flatMap { p -> p.optJSONArray("sessions")?.let { arr -> arr.objects() }.orEmpty() }
        val id = a.optString("sourceActivityId")
        return sessions.firstOrNull { it.optString("linkedActivityId") == id && id.isNotBlank() }
            ?: sessions.firstOrNull { it.optString("date") == a.optString("date") && it.optString("sport").equals(a.optString("sportType"), true) &&
                (it.optJSONObject("workoutBlocks")?.toString()?.contains("interval") == true) }
    }

    fun ftp(): Double? = TriEstimate.ftp(_perf.value)

    // ---------- Ernährungstrend ----------

    private val _nutritionTrend = MutableStateFlow<List<Nutrition.TrendWeek>>(emptyList())
    val nutritionTrend: StateFlow<List<Nutrition.TrendWeek>> = _nutritionTrend
    fun loadNutritionTrend(force: Boolean = false) {
        if (!force && _nutritionTrend.value.isNotEmpty()) return
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val from = today.minusWeeks(8).minusDays(today.dayOfWeek.value.toLong() - 1)
            fun publish(food: JSONObject?, rows: List<JSONObject>) { _nutritionTrend.value = Nutrition.trend(food, rows, 8, today) }
            val cf = cached("food_weeks")?.first; val cd = cached("daily_56")?.first
            if (cf != null) publish(cf, cd?.optJSONArray("rows")?.let { a -> a.objects() }.orEmpty())
            val food = runCatching { fetch("food_weeks", "food_log_get", JSONObject().put("start_date", from.toString()).put("end_date", today.toString())
                .put("aggregate", "weekly").put("timezone", java.time.ZoneId.systemDefault().id)) }.getOrNull() ?: cf
            // Tageswerte: mehrere Seiten (je ca. 3 Wochen)
            val rows = mutableListOf<JSONObject>()
            var cursor: String? = null
            for (i in 0 until 4) {
                val args = JSONObject().put("start", from.toString()).put("end", today.toString())
                cursor?.let { args.put("cursor", it) }
                val r = runCatching { client.callTool("get_daily_metrics", args) }.getOrNull() ?: break
                r.optJSONArray("rows")?.let { a -> rows += a.objects() }
                cursor = r.optString("next_cursor").takeIf { it.isNotBlank() && it != "null" } ?: break
            }
            if (rows.isNotEmpty()) withContext(Dispatchers.IO) { cache.put("daily_56", JSONObject().put("rows", JSONArray(rows)).toString()) }
            publish(food, rows.ifEmpty { cd?.optJSONArray("rows")?.let { a -> a.objects() }.orEmpty() })
        }
    }

    // ---------- Vorjahr ----------

    private val _yearAgo = MutableStateFlow<YearAgo?>(null)
    val yearAgo: StateFlow<YearAgo?> = _yearAgo
    /** Laufende Woche gegen dieselbe Kalenderwoche im Vorjahr. */
    fun loadYearAgo() {
        if (_yearAgo.value != null) return
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val start = Season.monday(today)
            val then = start.minusWeeks(52)
            // Gleich viele Tage vergleichen: Mo bis heute gegen Mo bis zum selben Wochentag im Vorjahr
            val days = java.time.temporal.ChronoUnit.DAYS.between(start, today)
            val now = runCatching { fetch("week_now", "get_analytics_summary", JSONObject().put("start", start.toString()).put("end", today.toString())) }.getOrNull()
            val old = runCatching { fetch("week_ago", "get_analytics_summary", JSONObject().put("start", then.toString()).put("end", then.plusDays(days).toString())) }.getOrNull()
            _yearAgo.value = Compare.yearAgo(now, old) ?: run {
                // Vorjahreswoche leer: Schnitt von 5 Wochen drumherum gegen die letzten 4 Wochen
                val from = then.minusWeeks(2); val to = then.plusWeeks(2).plusDays(6)
                val around = runCatching { fetch("weeks_ago_around", "get_analytics_summary", JSONObject().put("start", from.toString()).put("end", to.toString())) }.getOrNull()
                val recent = runCatching { fetch("weeks_recent4", "get_analytics_summary", JSONObject().put("start", today.minusDays(27).toString()).put("end", today.toString())) }.getOrNull()
                val wf = java.time.temporal.WeekFields.ISO
                Compare.yearAgoAround(recent, around, from.get(wf.weekOfWeekBasedYear()), to.get(wf.weekOfWeekBasedYear()), from.year)
            }
        }
    }

    // ---------- Monatsbericht ----------

    val monthBusy = MutableStateFlow(false)
    val monthError = MutableStateFlow<String?>(null)
    fun shareMonthReport(ctx: android.content.Context) {
        if (monthBusy.value) return
        monthBusy.value = true
        viewModelScope.launch {
            val m = MonthReport.defaultMonth(java.time.LocalDate.now())
            val end = minOf(m.atEndOfMonth(), java.time.LocalDate.now())
            runCatching {
                val summary = fetch("month_$m", "get_analytics_summary", JSONObject().put("start", m.atDay(1).toString()).put("end", end.toString()))
                val food = runCatching { fetch("food_month_$m", "food_log_get", JSONObject().put("start_date", m.atDay(1).toString()).put("end_date", end.toString())
                    .put("aggregate", "weekly").put("timezone", java.time.ZoneId.systemDefault().id)) }.getOrNull()
                val kg = Nutrition.weight(daily30) ?: (_season.value as? Load.Ok)?.value?.history?.lastOrNull { it.weight != null }?.weight
                val d = MonthReport.data(m, summary, food, kg) ?: throw McpException(t("Für diesen Monat gibt es noch keine Daten.", "No data for this month yet."))
                withContext(Dispatchers.IO) { MonthReport.pdf(ctx, d) }
            }.onSuccess { monthError.value = null; runCatching { MonthReport.share(ctx, it) } }
                .onFailure { monthError.value = (it as? McpException)?.message ?: t("Bericht konnte nicht erstellt werden. Bitte Verbindung prüfen.", "Could not create the report. Please check your connection.") }
            monthBusy.value = false
        }
    }

    fun removeFavorite(f: Nutrition.Favorite) { favorites.value = favorites.value - f; Nutrition.saveFavorites(prefs, favorites.value); Shortcuts.update(getApplication()) }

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
