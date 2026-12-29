package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Zustand und Abläufe zu: Spickzettel, Fan-Karte, Vorbereitung im Vergleich, Jahreskurve, Trainingszeiten. */
class RaceKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    // ---------- Fan-Karte ----------
    fun startTime(r: Race): LocalTime? = RaceWeek.startTime(prefs, r)
    fun setStartTime(r: Race, t: LocalTime) = RaceWeek.setStartTime(prefs, r, t)
    fun fanSetup(date: LocalDate) = FanCard.Setup.parse(prefs.getString("race_fans_$date", null))
    fun saveFanSetup(date: LocalDate, s: FanCard.Setup) { prefs.edit().putString("race_fans_$date", s.format()).apply() }

    // ---------- Vorbereitung im Vergleich ----------
    class Span(val days: List<DayPoint>, val sessions: List<Progress.Session>)
    class Prep(val goal: LocalDate, val past: LocalDate, val today: LocalDate, val now: Span, val then: Span)

    private val _past = MutableStateFlow(prefs.getString("prep_past", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() })
    /** Selbst gewähltes früheres Rennen; null = Vorschlag. */
    val past: StateFlow<LocalDate?> = _past
    fun choosePast(d: LocalDate) { prefs.edit().putString("prep_past", d.toString()).apply(); _past.value = d }

    private val _prep = MutableStateFlow<Load<Prep>>(Load.Idle)
    val prep: StateFlow<Load<Prep>> = _prep
    private var prepJob: Job? = null

    fun loadPrep(goal: LocalDate, past: LocalDate, today: LocalDate = LocalDate.now()) {
        val cur = (_prep.value as? Load.Ok)?.value
        if (cur != null && cur.goal == goal && cur.past == past && cur.today == today) return
        prepJob?.cancel()
        _prep.value = Load.Loading
        prepJob = scope.launch {
            _prep.value = runCatching {
                val at = PrepCompare.same(today, goal, past)
                // Beide Male 40 Wochen vor dem Rennen, dazu die 6 Wochen vor dem Vergleichstag
                fun begin(race: LocalDate, day: LocalDate) = minOf(race.minusWeeks(PrepCompare.WEEKS.toLong()), day.minusDays(42))
                suspend fun span(from: LocalDate, to: LocalDate, age: Long) = Span(days(from, to, age), sessions(from, to, age))
                Prep(goal, past, today, span(begin(goal, today), today, 6 * 3600_000L), span(begin(past, at), past, 30 * 86_400_000L))
            }.fold({ Load.Ok(it) }, { if (it is kotlinx.coroutines.CancellationException) throw it; Load.Error(it.message ?: t("Laden hat nicht geklappt", "Loading failed")) })
        }
    }

    private suspend fun days(from: LocalDate, to: LocalDate, age: Long): List<DayPoint> {
        val rows = mutableListOf<JSONObject>(); var cursor: String? = null; var page = 0
        do {
            val args = JSONObject().put("start", from.toString()).put("end", to.toString())
            cursor?.let { args.put("cursor", it) }
            val res = vm.ask("prep_days_${from}_${to}_$page", "get_daily_metrics", args, age)
            rows += res.optJSONArray("rows").objects()
            cursor = res.optString("next_cursor").takeIf { it.isNotBlank() && it != "null" }
            page++
        } while (cursor != null && page < 24)
        return Season.dayPoints(rows)
    }

    private suspend fun sessions(from: LocalDate, to: LocalDate, age: Long): List<Progress.Session> {
        val out = mutableListOf<Progress.Session>(); var end = to
        while (!end.isBefore(from)) {
            val (a, b) = AllSessions.chunk(end); val start = maxOf(a, from)
            out += Progress.sessions(vm.ask("prep_sessions_${start}_$b", "analyze_pattern",
                JSONObject().put("view", "sessions").put("start", start.toString()).put("end", b.toString()), age))
            end = start.minusDays(1)
        }
        return out.filterNot { Hidden.isHidden(null, it.date, it.name, Hidden.entries.value) }
    }

    // ---------- Wann du trainierst ----------
    private val _times = MutableStateFlow<Load<WhenTrain.Data>>(Load.Idle)
    val times: StateFlow<Load<WhenTrain.Data>> = _times

    fun reset() { prepJob?.cancel(); _prep.value = Load.Idle; _times.value = Load.Idle }

    fun loadTimes(today: LocalDate = LocalDate.now()) {
        if (_times.value is Load.Loading) return
        if (_times.value !is Load.Ok) _times.value = Load.Loading
        scope.launch {
            _times.value = runCatching {
                val answers = RouteBook.chunks(today.minusYears(1).plusDays(1), today).mapIndexed { i, (a, b) ->
                    vm.ask("when_$i", "garmin_get_activities", JSONObject().put("start_date", a.toString()).put("end_date", b.toString()).put("limit", 500), 24 * 3600_000L)
                }
                WhenTrain.read(answers, ZoneId.systemDefault())
            }.fold({ Load.Ok(it) }, { if (it is kotlinx.coroutines.CancellationException) throw it; Load.Error(it.message ?: t("Laden hat nicht geklappt", "Loading failed")) })
        }
    }
}
