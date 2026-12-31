package health.athletedata.app.ui

import health.athletedata.app.objects
import health.athletedata.app.strings
import health.athletedata.app.range

import health.athletedata.app.TodayLayout
import health.athletedata.app.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import org.json.JSONObject

internal fun verdictLabel(v: String?) = when (v) {
    "go_hard" -> t("Bereit für hartes Training", "Ready for hard training")
    "steady" -> t("Normales Training", "Normal training")
    "easy" -> t("Heute eher locker", "Take it easy today")
    "rest" -> t("Erholung priorisieren", "Prioritise recovery")
    else -> "–"
}

internal fun verdictColor(v: String?) = when (v) {
    "go_hard", "steady" -> RecGreen
    "easy" -> RecYellow
    "rest" -> RecRed
    else -> TextSecondary
}

private fun formLabel(s: String?): String {
    val k = s?.lowercase()?.replace(' ', '_')?.replace('-', '_') ?: return "–"
    return when (k) {
        "very_fresh" -> t("Sehr frisch", "Very fresh")
        "fresh" -> t("Frisch", "Fresh")
        "slightly_fresh" -> t("Leicht frisch", "Slightly fresh")
        t("neutral", "neutral") -> "Neutral"
        "optimal", "productive", "optimal_training" -> "Optimal"
        "slightly_tired", "slightly_fatigued" -> t("Leicht müde", "Slightly tired")
        "tired", "fatigued" -> t("Müde", "Tired")
        "very_tired", "very_fatigued" -> t("Sehr müde", "Very tired")
        "overreaching", "high_risk" -> t("Überlastet", "Overreached")
        "transition", "detraining" -> t("Formverlust", "Losing fitness")
        else -> k.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

private fun trendLabel(s: String?) = when (s) {
    "rising", "increasing" -> t("steigend", "rising")
    "falling", "decreasing", "declining" -> t("fallend", "falling")
    "stable" -> t("stabil", "stable")
    else -> s ?: "–"
}

@Composable
fun TodayScreen(vm: AppViewModel, modifier: Modifier, onNutrition: () -> Unit = {}) {
    val state by vm.today.collectAsState()
    // Zurück in die App (oder auf „Heute“): veraltete Daten still neu laden
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_START) vm.refreshTodayIfStale() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // Geöffnete Einheit: "id|quelle|plantitel"
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Aus einer Benachrichtigung: direkt die passende Seite öffnen
    val navRequest by vm.todayNav.collectAsState()
    androidx.compose.runtime.LaunchedEffect(navRequest) { navRequest?.let { open = it; vm.todayNav.value = null } }
    val season by vm.season.collectAsState()
    val warning by vm.warning.collectAsState()
    val name by vm.name.collectAsState()
    val now by vm.weatherNow.collectAsState()
    val milestones by vm.milestones.collectAsState()
    val calendar by vm.calendar.collectAsState()
    val pool by vm.pool.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadSeason() }
    LoadContent(state, modifier, onRetry = { vm.loadToday(force = true) }) { data -> SlideNav(open) { nav ->
        val sel = nav?.split("|")
        val metric = nav?.removePrefix("metric:")?.takeIf { nav.startsWith("metric:") }
        val planId = nav?.removePrefix("plan:")?.takeIf { nav.startsWith("plan:") }
        val planSession = planId?.let { id ->
            data.plan?.optJSONArray("sessions")?.let { a -> a.objects() }
                ?.firstOrNull { it.optString("session_id") == id }
        }
        if (planSession != null) {
            // Ob die Einheit auf der Uhr liegt, kommt aus dem Plan-Tab (wird dafür geladen)
            androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadPlan() }
            val plan by vm.plan.collectAsState()
            val swaps by vm.swapStatus.collectAsState()
            PlanSessionScreen(planSession, (plan as? health.athletedata.app.Load.Ok)?.value?.onWatch.orEmpty(),
                swap = SwapUi(swaps[health.athletedata.app.WatchPush.key(planSession)], onSwap = vm::swapSession),
                onActivity = { id, share ->
                    if (share) vm.autoShare.value = health.athletedata.app.OverlayStyle.CARD
                    open = "$id||${planSession.optString("title")}"
                }, calendar = calendarUi(vm, planSession)) { open = null }
        } else if (planId != null) {
            // Geplante Einheit (z. B. aus der Erinnerung) heute nicht mehr im Plan: zurück auf „Heute“
            androidx.compose.runtime.LaunchedEffect(planId) { open = null }
        } else if (nav == "recap") {
            RecapScreen(vm) { open = null }
        } else if (nav == "layout") {
            val ctxL = androidx.compose.ui.platform.LocalContext.current
            val items by TodayLayout.items.collectAsState()
            TodayLayoutScreen(items, { TodayLayout.save(health.athletedata.app.appPrefs(ctxL), it) }, TodayLayout.ring.collectAsState().value, { TodayLayout.setRing(health.athletedata.app.appPrefs(ctxL), it) },
                TodayLayout.auto.collectAsState().value, { TodayLayout.setAuto(health.athletedata.app.appPrefs(ctxL), it) },
                TodayLayout.brief.collectAsState().value, { TodayLayout.setBrief(health.athletedata.app.appPrefs(ctxL), it) }, TodayLayout.top.collectAsState().value, { c, on -> TodayLayout.setTop(health.athletedata.app.appPrefs(ctxL), c, on) }) { open = null }
        } else if (nav == "body") {
            BodyScreen(vm) { open = null }
        } else if (nav == "season") {
            SeasonScreen(vm) { open = null }
        } else if (metric != null) {
            MetricScreen(vm, KeyMetric.valueOf(metric)) { open = null }
        } else if (sel != null) {
            ActivityScreen(vm, sel[0], sel.getOrNull(1)?.ifEmpty { null }, sel.getOrNull(2)?.ifEmpty { null }) { open = null }
        } else {
            val refreshing = (state as? health.athletedata.app.Load.Ok)?.refreshing == true
            val todaySwaps by vm.swapStatus.collectAsState()
            val ctxW = androidx.compose.ui.platform.LocalContext.current
            var whatsNew by androidx.compose.runtime.remember { mutableStateOf(health.athletedata.app.WhatsNew.pending(ctxW)) }
            val dc by vm.dataCheck.collectAsState(); val dcHidden by vm.dataCheckHidden.collectAsState()
            var showSources by rememberSaveable { mutableStateOf(false) }
            if (showSources) DataSourcesDialog(dc) { showSources = false }
            // Tagesring: den Verlauf der Nacht (nur Garmin) einmal am Tag dazuholen
            val ring by TodayLayout.ring.collectAsState()
            val lastNights by vm.lastNights.collectAsState()
            val nightDate = data.sleep.str("date")?.takeIf { ring && data.sleep.str("source") == "garmin" }
            androidx.compose.runtime.LaunchedEffect(nightDate) { nightDate?.let { vm.loadLastNight(it, final = data.sleep?.optBoolean("still_syncing") != true) } }
            // Zurückblättern: Nächte aus dem Schlaf-Tab, Einheiten je Tag einmal geladen und behalten
            val day0 = java.time.LocalDate.now()
            androidx.compose.runtime.LaunchedEffect(ring, day0, refreshing) { if (ring && !refreshing) vm.loadRingDays((1L..6L).map { day0.minusDays(it) }) }
            val ringItems by vm.ringItems.collectAsState(); val nightsState by vm.sleep.collectAsState(); val hiddenNow by health.athletedata.app.Hidden.entries.collectAsState()
            val nightList = (nightsState as? health.athletedata.app.Load.Ok)?.value
            val ringDays = androidx.compose.runtime.remember(ring, day0, ringItems, nightList, hiddenNow) { if (!ring) emptyList() else pastDays(day0, ringItems, nightList, hiddenNow) }
            TodayContent(
                data, refreshing, commute = vm.weather.collectAsState().value, ringDays = ringDays,
                ring = ring, onRing = { TodayLayout.setRing(health.athletedata.app.appPrefs(ctxW), it) },
                night = (nightDate?.let { lastNights[it] } as? health.athletedata.app.Load.Ok)?.value,
                layout = TodayLayout.items.collectAsState().value, auto = TodayLayout.auto.collectAsState().value,
                // Die Tour zeigt auf Karten, die sonst eingeklappt wären
                brief = TodayLayout.brief.collectAsState().value && !vm.tourPending.collectAsState().value, top = TodayLayout.top.collectAsState().value,
                bedtime = if (java.time.LocalTime.now().hour >= 18) bedtimeTip(vm) else null,
                week = (vm.plan.collectAsState().value as? health.athletedata.app.Load.Ok)?.value?.sessions, onWeek = { vm.tabNav.value = AppViewModel.TAB_PLAN },
                lines = oneLines(vm, data.activities),
                rate = RateUi(vm.rated.collectAsState().value, vm.rate.collectAsState().value, vm::rateToday, vm::rateLater),
                gear = gearDue(vm), onGear = { vm.progressSection.value = 7; vm.tabNav.value = AppViewModel.TAB_PROGRESS },
                onCustomize = { open = "layout" },
                greeting = false, listen = listenUi(vm, data, name, calendar, pool),
                dataCheck = dc?.takeIf { vm.dataCheckKey(it) != dcHidden },
                onDataCheck = { showSources = true },
                onDismissDataCheck = { dc?.let(vm::dismissDataCheck) },
                whatsNew = whatsNew,
                demo = vm.demo.collectAsState().value,
                onEndDemo = { vm.endDemo(); (ctxW as? androidx.activity.ComponentActivity)?.let { health.athletedata.app.restartFresh(it) } },
                onDismissWhatsNew = { whatsNew?.let { health.athletedata.app.WhatsNew.markSeen(health.athletedata.app.appPrefs(ctxW), it.version) }; whatsNew = null },
                savedAt = (state as? health.athletedata.app.Load.Ok)?.savedAt,
                wet = vm.forecast.collectAsState().value.let { f -> androidx.compose.runtime.remember(f) { health.athletedata.app.Weather.wet(f, java.time.LocalDate.now()) } },
                season = (season as? health.athletedata.app.Load.Ok)?.value,
                warning = warning,
                onDismissWarning = vm::dismissWarning,
                onReload = { vm.loadToday(force = true) },
                swap = { key: String, reason: String -> SwapUi(todaySwaps[key], reason, vm::swapSession) },
                name = name, now = now, milestones = milestones, calendar = calendar, pool = pool,
                onSeason = { open = "season" },
                onOpen = { s, planTitle -> open = "${s.id}|${s.source ?: ""}|${planTitle ?: ""}" },
                onMetric = { open = "metric:${it.name}" },
                onPlan = { open = "plan:${it.optString("session_id")}" },
                nutrition = NutritionUi(vm.nutrition.collectAsState().value, vm.recentFood.collectAsState().value, vm.favorites.collectAsState().value,
                    onLog = { f, m, fav, cb -> vm.logFood(f, m, fav, cb) }, onRemoveFavorite = vm::removeFavorite,
        onUpdate = { id, f, cb -> vm.updateFood(id, f, cb) }, onDelete = { id, cb -> vm.deleteFood(id, cb) },
                    openSheet = vm.foodOpen.collectAsState().value, onSheetOpened = { vm.foodOpen.value = false }),
                onNutrition = onNutrition,
                infection = vm.infection.collectAsState().value,
                sessionDetails = vm.sessionDetails.collectAsState().value,
                raceWeek = vm.raceWeek.collectAsState().value.also { androidx.compose.runtime.LaunchedEffect(season) { vm.buildRaceWeek() } },
                notes = NotesUi(vm.notes.collectAsState().value, vm::addNote, vm::removeNote) { open = "body" },
                vacationUntil = vm.notifySettings.collectAsState().value.vacationEnd(),
                raceReport = (season as? health.athletedata.app.Load.Ok)?.value?.let { se ->
                    val fresh = se.recentRaces.filter { health.athletedata.app.RaceReport.showOnToday(it, java.time.LocalDate.now()) }
                    if (fresh.isEmpty()) return@let null
                    androidx.compose.runtime.LaunchedEffect(fresh) { vm.loadRaceSessions(fresh) }
                    val rs by vm.raceSessions.collectAsState()
                    fresh.sortedByDescending { it.date }.firstNotNullOfOrNull { r ->
                        health.athletedata.app.RaceReport.build(r, rs[r.date.toString()], null, if (r.date == se.raceDate) se.goalHours else null)
                    }
                },
                recovery = (season as? health.athletedata.app.Load.Ok)?.value?.recentRaces?.takeIf { it.isNotEmpty() }?.let { races ->
                    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadDaily() }
                    val daily by vm.daily.collectAsState()
                    health.athletedata.app.RaceReport.recovery(races, (daily as? health.athletedata.app.Load.Ok)?.value)
                },
            )
        }
    } }
}

@Composable
fun TodayContent(
    data: health.athletedata.app.TodayData,
    refreshing: Boolean = false,
    season: health.athletedata.app.Season? = null,
    warning: health.athletedata.app.Weather.Warning? = null,
    onDismissWarning: () -> Unit = {},
    name: String? = null,
    now: health.athletedata.app.Greeting.Now? = null,
    milestones: List<health.athletedata.app.Milestone> = emptyList(),
    calendar: JSONObject? = null,
    pool: Map<Int, health.athletedata.app.Pool.Day> = emptyMap(),
    today: java.time.LocalDate = java.time.LocalDate.now(),
    hour: Int = java.time.LocalTime.now().hour,
    onSeason: () -> Unit = {},
    /** Nasse und stürmische Stunden von heute, für die Vorschläge draußen. */ wet: health.athletedata.app.Weather.Wet? = null,
    onOpen: (Session, String?) -> Unit = { _, _ -> },
    onPlan: (JSONObject) -> Unit = {},
    onMetric: (KeyMetric) -> Unit = {},
    notes: NotesUi? = null,
    nutrition: NutritionUi? = null,
    raceWeek: RaceWeekUi? = null,
    infection: health.athletedata.app.Infection.Warning? = null,
    onNutrition: () -> Unit = {},
    sessionDetails: Map<String, JSONObject> = emptyMap(),
    vacationUntil: java.time.LocalDate? = null,
    recovery: health.athletedata.app.RaceReport.Recovery? = null,
    onReload: () -> Unit = {},
    swap: ((String, String) -> SwapUi)? = null,
    raceReport: health.athletedata.app.RaceReport.Report? = null,
    savedAt: Long? = null,
    whatsNew: health.athletedata.app.WhatsNew.Entry? = null,
    demo: Boolean = false,
    onEndDemo: () -> Unit = {},
    onDismissWhatsNew: () -> Unit = {},
    dataCheck: health.athletedata.app.DataCheck.Result? = null,
    onDataCheck: () -> Unit = {},
    onDismissDataCheck: () -> Unit = {},
    /** false: Die Begrüßung steht schon im großen Titel der Kopfleiste. */
    greeting: Boolean = true,
    layout: List<TodayLayout.Item> = TodayLayout.DEFAULT,
    /** Nach Tageszeit sortieren; [bedtime] = Schlafenszeit für heute Abend, [lines] = ein Satz je Einheit. */
    auto: Boolean = false,
    /** Kurzes „Heute“: Nur die Karten aus [top] stehen sofort da, der Rest klappt auf. */
    brief: Boolean = false, top: Set<TodayLayout.Card> = TodayLayout.topDefault(ring = false), startOpen: Boolean = false,
    bedtime: health.athletedata.app.Bedtime.Tip? = null,
    /** Alle Einheiten dieser und der nächsten Woche für „Deine Woche“ und „Morgen vorbereiten“. */ week: List<JSONObject>? = null, onWeek: () -> Unit = {},
    lines: Map<String, String> = emptyMap(),
    /** „Wie war's?“ nach dem Training; null = fragt nicht. */ rate: RateUi? = null,
    /** Schuhe, Kette oder Rad, die bald fällig sind. */
    gear: List<health.athletedata.app.Gear.Use> = emptyList(), onGear: (() -> Unit)? = null,
    onCustomize: (() -> Unit)? = null,
    /** Tagesring statt Kugeln; [onRing] zeigt den Umschalter in der Ecke, [night] ist Garmins Verlauf der letzten Nacht. */
    ring: Boolean = false,
    onRing: ((Boolean) -> Unit)? = null,
    night: JSONObject? = null,
    /** Vergangene Tage zum Zurückblättern im Ring, gestern zuerst. */
    ringDays: List<PastDay> = emptyList(),
    minute: Int = java.time.LocalTime.now().minute,
    commute: health.athletedata.app.Weather.Commute? = null,
    /** Briefing zum Anhören; null = kein Knopf. */
    listen: ListenUi? = null,
) {
        val morning = health.athletedata.app.MorningData.state(data.readiness, data.sleep, today.toString(), hour)
        val noNight = morning == health.athletedata.app.MorningData.State.NO_NIGHT
        val missing = morning == health.athletedata.app.MorningData.State.MISSING || noNight
        CardScroll(spacing = 14.dp) {
            // Oben, über beide Spalten: Hinweise und was heute zählt. Sie erscheinen nur bei Bedarf und lassen sich nicht verschieben.
            CardColumn(Modifier.fullSpan(), spacing = 14.dp, columns = 1) {
                if (greeting) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { Box(Modifier.weight(1f)) { GreetingHeader(name, now, data.plan, today, hour) }; LocalVm.current?.let { EverydayTodaySlot(it) } }
                LocalVm.current?.let { TrainingTodaySlot(it); IndoorTodaySlot(it) }
                whatsNew?.let { WhatsNewCard(it, onDismissWhatsNew) }
                if (demo) DemoHintCard(onEndDemo)
                vacationUntil?.let { VacationBanner(it) }
                if (savedAt != null && !refreshing) StaleBanner(savedAt, today, onReload)
                dataCheck?.let { DataCheckBanner(it, onDataCheck, onDismissDataCheck) }
                // Die erste „Karte bei Bedarf“ markiert die Tour (Seite „Karten nur bei Bedarf“)
                warning?.let { Box(Modifier.tourTarget("extra")) { WarningBanner(it, onDismissWarning) } }
                infection?.let { w -> Box(if (warning == null) Modifier.tourTarget("extra") else Modifier) { InfectionWithNote(w, notes, today) } }
            }
            val answer = if (missing) null else health.athletedata.app.Greeting.answer(data.readiness, data.plan, today)
            answer?.let { Box(Modifier.fullSpan()) { DayAnswerCard(it, listen) } }
            rate?.let { r ->
                val hidden by health.athletedata.app.Hidden.entries.collectAsState()
                androidx.compose.runtime.remember(data.activities, sessionDetails, today, r.done, hidden) { toRate(data.activities, sessionDetails, today.toString(), r.done, hidden) }?.let { RateCard(it, r) }
            }
            raceWeek?.let { RaceWeekCards(it, today) }
            raceReport?.let { RaceReportCard(it, health.athletedata.app.RaceReport.advice(it),
                t("Rennen ${if (it.race.date == today.minusDays(1)) "gestern" else "vorgestern"}", "Race ${if (it.race.date == today.minusDays(1)) "yesterday" else "two days ago"}")) }
            recovery?.let { RecoveryCard(it) }

            gear.forEach { GearHint(it, onGear) }
            val trainedToday = sessionsOf(data.activities, today = today.toString()).isNotEmpty()
            val shown = (if (auto) TodayLayout.arrange(layout, hour, trainedToday) else layout).filter { it.visible }.map { it.card }
            val glance = androidx.compose.runtime.remember(week, today) { week?.let { health.athletedata.app.PlanGlance.week(it, today) }?.takeIf { !it.isEmpty } }
            // Abends der Blick auf morgen; die Schlafenszeit steht dann dort
            val next = androidx.compose.runtime.remember(week, data.plan, today, hour) { if (hour < 18) null else (week ?: data.plan?.optJSONArray("sessions")?.objects())?.let { health.athletedata.app.PlanGlance.next(it, today.plusDays(1)) } }
            if (auto && (next == null || TodayLayout.Card.TOMORROW !in shown)) bedtime?.let { BedtimeCard(it, inList = true) }
            // Fehlt die Nacht, erklärt das eine eigene Karte – auch wenn nur die Kugeln ausgeblendet sind
            val missingAt = if (missing) shown.firstOrNull { it == TodayLayout.Card.ORBS } ?: shown.firstOrNull { it == TodayLayout.Card.RECOVERY } else null
            @Composable fun show(card: TodayLayout.Card) = androidx.compose.runtime.key(card) {
                if (card == missingAt) Box(Modifier.tourTarget("orbs")) {
                    // auch beim Neuladen die Karte zeigen – sonst blitzen kurz alte Werte (die vorletzte Nacht) auf
                    MissingNightCard(health.athletedata.app.MorningData.previous(data.readiness), onReload, noNight, data.pmc.num("tsb"))
                }
                when (card) {
                    TodayLayout.Card.WEEK -> glance?.let { WeekCard(it, today, onWeek) }
                    TodayLayout.Card.TOMORROW -> next?.let { TomorrowCard(it, commute?.takeIf { vacationUntil == null }, pool, bedtime, onOpen = onPlan) }
                    TodayLayout.Card.RACE -> season?.let { Box(Modifier.tourTarget("race")) { SeasonCard(it, onSeason) } }
                    TodayLayout.Card.ORBS -> if (!missing) Box(Modifier.tourTarget("orbs")) {
                        val sleep = health.athletedata.app.MorningData.sleepOfToday(data.sleep, today.toString())
                        val provisional = morning == health.athletedata.app.MorningData.State.PROVISIONAL
                        val trained = sessionsOf(data.activities, today = today.toString()).isNotEmpty()
                        if (ring) {
                            val hidden by health.athletedata.app.Hidden.entries.collectAsState(); val now = hour * 60 + minute
                            val curve = androidx.compose.runtime.remember(night) { health.athletedata.app.NightCurve.parse(night, 160) }
                            val d = androidx.compose.runtime.remember(sleep, data.activities, sessionDetails, data.plan, calendar, pool, today, now, hidden, curve, wet) {
                                DayRingData(health.athletedata.app.DayRing.sleep(sleep),
                                    health.athletedata.app.DayRing.done(data.activities, sessionDetails, today, { id, n -> health.athletedata.app.Hidden.isHidden(id, today.toString(), n, hidden) }),
                                    health.athletedata.app.DayRing.open(data.plan, calendar, pool, today, now, wet), now, curve, today)
                            }
                            DayRingCard(data.readiness, data.pmc, sleep, d, trained, provisional, onRing, onMetric, ringDays)
                        } else Dials(data.readiness, data.pmc, sleep, trained, provisional, onRing)
                    }
                    TodayLayout.Card.RECOVERY -> if (!missing && (data.readiness != null || data.sleep != null)) Box(Modifier.tourTarget("info")) {
                        RecoveryDetailCard(data.readiness, data.sleep, notes?.let { n -> health.athletedata.app.Notes.advice(n.notes, today) }, brief = answer != null, onMetric = onMetric)
                    }
                    TodayLayout.Card.SESSIONS -> {
                        if (!missing && swap != null) health.athletedata.app.SessionSwap.suggest(data.readiness, data.plan, today.toString())?.let { s ->
                            var hidden by rememberSaveable { mutableStateOf(false) }
                            val ctx = data.readiness?.optJSONObject("context")
                            val reason = listOfNotNull(data.readiness.num("readiness_score")?.let { t("Bereitschaft ${it.fmt()}", "Readiness ${it.fmt()}") },
                                ctx.num("hrv_z")?.takeIf { it <= -1 }?.let { t("HRV deutlich unter normal", "HRV clearly below normal") },
                                ctx.num("rhr_z")?.takeIf { it >= 1 }?.let { t("Ruhepuls erhöht", "resting HR raised") }).joinToString(" · ")
                            if (!hidden) SwapCard(s, swap(health.athletedata.app.WatchPush.key(s), reason)) { hidden = true }
                        }
                        // Der blasse Bogen im Tagesring ist ein Vorschlag; die Uhrzeit dazu steht hier bei der Einheit
                        // Ohne Ring nur dann, wenn das Wetter etwas dazu sagt
                        val suggest = androidx.compose.runtime.remember(data.plan, calendar, pool, today, hour, minute, wet, ring) {
                            health.athletedata.app.DayRing.open(data.plan, calendar, pool, today, hour * 60 + minute, wet).filter { ring || it.note != null }.mapNotNull { o -> o.start?.let { s -> o.id to (s to o.note) } }.toMap()
                        }
                        SessionsCard(data.activities, data.plan, refreshing, onOpen, onPlan, sessionDetails, today, suggest, lines, tomorrowShown = next != null && TodayLayout.Card.TOMORROW in shown && (!brief || TodayLayout.Card.TOMORROW in top))
                    }
                    TodayLayout.Card.DAY -> DayPlanCard(calendar, data.plan, pool, today)
                    TodayLayout.Card.WEATHER -> commute?.takeIf { vacationUntil == null }?.let { CommuteCard(it, today) }
                    TodayLayout.Card.NUTRITION -> NutritionSummaryRow(nutrition?.day, onNutrition)
                    TodayLayout.Card.NOTES -> {
                        notes?.let { n -> health.athletedata.app.Notes.comeback(n.notes, today)?.let { ComebackCard(it) } }
                        NotesCard(notes, today)
                    }
                    TodayLayout.Card.MILESTONES -> MilestonesCard(milestones)
                    TodayLayout.Card.STATUS -> data.pmc?.let { PmcCard(it) }
                    TodayLayout.Card.ZONES -> if (!missing && !health.athletedata.app.Detail.simple) data.readiness?.optJSONObject("adjusted_zones")?.let { ZonesCard(it) }
                }
            }
            // Was gerade nichts zu zeigen hat, zählt nicht als eingeklappt
            val filled = shown.filter { card -> when (card) {
                TodayLayout.Card.WEEK -> glance != null
                TodayLayout.Card.TOMORROW -> next != null
                TodayLayout.Card.RACE -> season != null
                TodayLayout.Card.ORBS -> true
                TodayLayout.Card.RECOVERY -> !missing && (data.readiness != null || data.sleep != null)
                TodayLayout.Card.WEATHER -> commute != null && vacationUntil == null
                TodayLayout.Card.MILESTONES -> milestones.isNotEmpty()
                TodayLayout.Card.STATUS -> data.pmc != null
                TodayLayout.Card.ZONES -> !missing && !health.athletedata.app.Detail.simple && data.readiness?.optJSONObject("adjusted_zones") != null
                else -> true
            } }
            // Offenes Befinden und eine fehlende Nacht verschwinden nie hinter „Mehr anzeigen“
            val must = setOfNotNull(TodayLayout.Card.NOTES.takeIf { notes != null && (health.athletedata.app.Notes.advice(notes.notes, today) != null || health.athletedata.app.Notes.comeback(notes.notes, today) != null) }, missingAt)
            val (first, later) = if (brief) TodayLayout.split(filled, top + must) else filled to emptyList()
            first.forEach { show(it) }
            if (later.isNotEmpty()) {
                var open by rememberSaveable { mutableStateOf(startOpen) }
                if (open) later.forEach { show(it) }
                MoreCards(later, open, Modifier.fullSpan()) { open = !open }
            }
            data.errors.forEach { Text(it, color = RecRed, fontSize = TextSize.Caption, modifier = Modifier.fullSpan()) }
            onCustomize?.let { CustomizeRow(Modifier.fullSpan(), it) }
            Spacer(Modifier.fullSpan().height(16.dp))
        }
}

@Composable
private fun Dials(r: JSONObject?, p: JSONObject?, sleep: JSONObject?, trainedToday: Boolean = false, provisional: Boolean = false, onRing: ((Boolean) -> Unit)? = null) {
    val readiness = r.num("readiness_score")
    val sleepScore = sleep.num("score")
    val tsb = p.num("tsb")
    var why by androidx.compose.runtime.remember { mutableStateOf(false) }
    Box {
    DarkCard(padding = 16.dp) {
        if (provisional) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp, end = if (onRing != null) 26.dp else 0.dp), horizontalArrangement = Arrangement.End) {
                Pill(t("VORLÄUFIG", "PROVISIONAL"), RecYellow, Modifier.clickable { why = !why })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            DialStat(
                t("Schlaf", "Sleep"), sleepScore.fmt(), "%", ((sleepScore ?: 0.0) / 100).toFloat(), SleepPurple, 94.dp, Modifier.weight(1f), orb = true,
                info = Info.SLEEP_SCORE,
                infoExtra = sleepScore?.let { t("Letzte Nacht: ${it.fmt()} – ", "Last night: ${it.fmt()} – ") + when { it >= 80 -> t("gut erholsam", "restful"); it >= 60 -> "okay"; else -> t("eher schlecht", "rather poor") } },
            )
            DialStat(
                t("Bereitschaft", "Readiness"), readiness.fmt(), "%", ((readiness ?: 0.0) / 100).toFloat(), verdictColor(r.str("verdict")), 106.dp, Modifier.weight(1.15f), orb = true,
                info = Info.READINESS,
                infoExtra = readiness?.let { t("Heute: ${it.fmt()} – ${verdictLabel(r.str("verdict"))}", "Today: ${it.fmt()} – ${verdictLabel(r.str("verdict"))}") },
            )
            DialStat(
                "Form", (if ((tsb ?: 0.0) > 0) "+" else "") + tsb.fmt(), null,
                (((tsb ?: 0.0) + 30) / 60).toFloat(), LoadBlue, 94.dp, Modifier.weight(1f), orb = true,
                info = Info.FORM,
                infoExtra = formExtra(tsb, r?.optJSONObject("context"), trainedToday),
            )
        }
        if (provisional && why) {
            Spacer(Modifier.height(10.dp))
            Text(t("Die Nacht ist noch nicht komplett übertragen. Die Werte können sich in der nächsten Stunde noch ändern.",
                "Last night hasn't fully synced yet. The values may still change within the next hour."),
                color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
        }
    }
    onRing?.let { RingSwitch(false, Modifier.align(Alignment.TopEnd), it) }
    }
}

/**
 * Eine Karte für alles rund um die Erholung: je Wert der Messwert, der Vergleich mit dem Schnitt,
 * der Einfluss auf die Erholung in Punkten – und ein Tipp öffnet den Verlauf.
 */
@Composable
private fun RecoveryDetailCard(r: JSONObject?, sleep: JSONObject?, noteAdvice: String?, brief: Boolean, onMetric: (KeyMetric) -> Unit) {
    val ctx = r?.optJSONObject("context")
    if (r == null && sleep == null) return
    val verdict = r.str("verdict")
    DarkCard {
        // Mit Tagesantwort oben steht hier nur noch das Warum
        if (r != null && !brief) {
            Caps(t("Empfehlung", "Recommendation"), color = verdictColor(verdict), info = Info.RECOMMENDATION)
            Spacer(Modifier.height(6.dp))
            Text(verdictLabel(verdict), color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val callText = when (r.optJSONObject("readiness_call").str("call")) {
                "train" -> t("Dein Training kann wie geplant stattfinden.", "Your training can go ahead as planned.")
                "reduce" -> t("Reduziere heute Umfang oder Intensität.", "Reduce volume or intensity today.")
                "rest" -> t("Heute lieber pausieren.", "Better rest today.")
                else -> null
            }
            callText?.let { Text(it, color = TextSecondary, fontSize = TextSize.Body) }
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Caps(t("Deine Erholung", "Your recovery"), info = Info.RECOVERY, area = Area.RECOVERY)
                Spacer(Modifier.height(2.dp))
                Text(t("Antippen für den Verlauf", "Tap for the history"), color = TextSecondary, fontSize = TextSize.Caption)
            }
            r.num("recovery_score")?.let {
                Text("${it.fmt()} %", color = recoveryColor(it), fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            }
        }
        noteAdvice?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = RecYellow, fontSize = TextSize.Body, lineHeight = 19.sp)
        }
        Spacer(Modifier.height(6.dp))
        val simple = health.athletedata.app.Detail.simple
        val comp = r?.optJSONObject("recovery_components").takeUnless { simple }
        val (hrvCmp, hrvCol) = compareText(ctx.num("hrv"), ctx.num("hrv_baseline_60d"), higherIsBetter = true)
        val (rhrCmp, rhrCol) = compareText(ctx.num("resting_hr"), ctx.num("rhr_baseline_60d"), higherIsBetter = false)
        var first = true
        @Composable fun line(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, value: String, sub: String?, subColor: Color, tint: Color, points: Double?, m: KeyMetric) {
            if (!first) Divider()
            first = false
            RecoveryLine(icon, name, value, sub, subColor, tint, points) { onMetric(m) }
        }
        ctx.num("hrv")?.let { line(Icons.Filled.MonitorHeart, "HRV", "${it.fmt()} ms", hrvCmp, hrvCol, RecGreen, comp.num("hrv"), KeyMetric.HRV) }
        ctx.num("resting_hr")?.let { line(Icons.Filled.Favorite, t("Ruhepuls", "Resting HR"), "${it.fmt()} bpm", rhrCmp, rhrCol, RecRed, comp.num("rhr"), KeyMetric.RHR) }
        sleep.num("asleep_min")?.let {
            line(Icons.Filled.Bedtime, t("Schlafdauer", "Sleep duration"), minutesToHm(it) + " h",
                "${sleep.str("bedtime") ?: "?"} – ${sleep.str("wake_time") ?: "?"}", TextSecondary, SleepPurple, comp.num("sleepContribution"), KeyMetric.SLEEP)
        }
        ctx.num("sleep_debt_min")?.let {
            line(Icons.Filled.HourglassBottom, t("Schlafschuld", "Sleep debt"), minutesToHm(it) + " h", t("Nachholbedarf", "to catch up"), TextSecondary, RecYellow, comp.num("sleepDebt"), KeyMetric.DEBT)
        }
        ctx.num("respiratory_rate")?.let { line(Icons.Filled.Air, t("Atemfrequenz", "Breathing rate"), "${it.fmt(1)} /min", null, TextSecondary, Teal, null, KeyMetric.RESP) }
        if (comp != null && comp.length() > 0 && !simple) {
            Spacer(Modifier.height(4.dp))
            Caps(t("P. = Einfluss auf deine Erholung", "pts = effect on your recovery"), info = Info.INFLUENCES)
        }
    }
}

/** Zeile der Erholungskarte: links Name und Vergleich, rechts Messwert und Punkte. */
@Composable
private fun RecoveryLine(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, value: String, sub: String?, subColor: Color, tint: Color, points: Double?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = TextPrimary, fontSize = TextSize.Body)
            // Mit Punkten zeigen nur die Punkte gut/schlecht – sonst stünde Rot neben Grün
            sub?.let { Text(it, color = if (points != null) TextSecondary else subColor, fontSize = TextSize.Caption) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(value, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
            points?.let {
                Text((if (it > 0) "+" else if (it < 0) "−" else "") + Math.abs(it).fmt(1) + t(" P.", " pts"),
                    color = if (it >= 0) RecGreen else RecRed, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = Track, thickness = 0.5.dp)

@Composable
internal fun DayAnswerPreview(a: health.athletedata.app.Greeting.Answer, listen: ListenUi? = null) = DayAnswerCard(a, listen)

/** Das Briefing zum Anhören. */
class ListenUi(val lines: List<String>, val state: health.athletedata.app.Speaker.State, val onStart: () -> Unit, val onStop: () -> Unit)

@Composable
private fun listenUi(vm: AppViewModel, data: health.athletedata.app.TodayData, name: String?, calendar: JSONObject?, pool: Map<Int, health.athletedata.app.Pool.Day>): ListenUi {
    val ctx = androidx.compose.ui.platform.LocalContext.current; val speaker = androidx.compose.runtime.remember { health.athletedata.app.Speaker(ctx) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { speaker.close() } }
    val state by speaker.state.collectAsState(); val forecast by vm.forecast.collectAsState(); val want by vm.listenNow.collectAsState()
    var said by androidx.compose.runtime.remember { mutableStateOf(emptyList<String>()) }
    fun start() { said = health.athletedata.app.Briefing.lines(name, data.readiness, data.plan, calendar, forecast, pool, java.time.LocalDate.now(), java.time.LocalTime.now()); speaker.say(said) }
    androidx.compose.runtime.LaunchedEffect(want) { if (want) { vm.listenNow.value = false; start() } }
    return ListenUi(said, state, ::start, speaker::stop)
}

/** Ganz oben: ein Satz, was heute dran ist – Erholung und Plan zusammen. */
@Composable
private fun DayAnswerCard(a: health.athletedata.app.Greeting.Answer, listen: ListenUi? = null) {
    val c = when (a.tone) { 0 -> RecGreen; 1 -> RecYellow; else -> RecRed }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card))
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c.copy(alpha = 0.22f), CardBg)))
        .padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(c))
            Spacer(Modifier.width(8.dp))
            Caps(t("Kurz gesagt", "In short"), Modifier.weight(1f), color = c)
            listen?.let { l -> val on = l.state is health.athletedata.app.Speaker.State.Speaking || l.state is health.athletedata.app.Speaker.State.Starting
                Row(Modifier.clip(RoundedCornerShape(50)).background(TextPrimary.copy(alpha = 0.10f)).clickable(role = androidx.compose.ui.semantics.Role.Button) { if (on) l.onStop() else l.onStart() }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (on) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp, null, tint = TextPrimary, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (on) t("Stopp", "Stop") else t("Anhören", "Listen"), color = TextPrimary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold) } }
        }
        Spacer(Modifier.height(8.dp))
        Text(a.title, color = TextPrimary, fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(a.text, color = TextPrimary.copy(alpha = 0.85f), fontSize = TextSize.Body, lineHeight = 21.sp)
        // Der gerade gesprochene Satz zum Mitlesen
        when (val s = listen?.state) { is health.athletedata.app.Speaker.State.Speaking -> listen.lines.getOrNull(s.line)?.let { Text(it, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp, modifier = Modifier.padding(top = 12.dp)) }
            is health.athletedata.app.Speaker.State.Failed -> Text(s.text, color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 10.dp)); else -> {} }
    }
}

/** Form-Bereiche (TSB) für die Skala: Grenze nach oben, Name, Satz, Farbe. */
private data class FormZone(val upTo: Double, val short: String, val title: String, val text: String, val color: Color)

private val formZones: List<FormZone> get() = listOf(
    FormZone(-30.0, t("Zu viel", "Too much"), t("Überlastet", "Overreached"), t("Sehr viel Belastung in kurzer Zeit – plane bald Erholung ein.", "A lot of load in a short time – plan some recovery soon."), RecRed),
    FormZone(-10.0, t("Aufbau", "Building"), t("Im Aufbau", "Building"), t("Du trainierst produktiv. Müde Beine gehören gerade dazu.", "You're training productively. Tired legs are part of it right now."), RecGreen),
    FormZone(5.0, "Neutral", t("Ausgeglichen", "Balanced"), t("Belastung und Erholung halten sich die Waage.", "Load and recovery are in balance."), Color(0xFF8B929C)),
    FormZone(25.0, t("Frisch", "Fresh"), t("Frisch", "Fresh"), t("Gut erholt – ideal für harte Einheiten oder ein Rennen.", "Well rested – ideal for hard sessions or a race."), LoadBlue),
    FormZone(Double.MAX_VALUE, t("Pause", "Break"), t("Lange Pause", "Long break"), t("Sehr ausgeruht – ohne Training sinkt die Fitness langsam.", "Very rested – without training, fitness slowly drops."), RecYellow),
)

private const val FORM_MIN = -40.0
private const val FORM_MAX = 35.0

@Composable
private fun PmcCard(p: JSONObject) {
    val tsb = p.num("tsb")
    DarkCard {
        Caps(t("Trainingszustand", "Training status"), info = Info.PMC, area = Area.TRAINING)
        if (tsb != null) {
            val zone = formZones.first { tsb < it.upTo }
            Spacer(Modifier.height(8.dp))
            Text(zone.title, color = zone.color, fontSize = TextSize.Title1, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
            Text(zone.text, color = TextSecondary, fontSize = TextSize.Body, lineHeight = 19.sp)
            Spacer(Modifier.height(16.dp))
            FormScale(tsb)
        }
        // „Einfach“: Skala und Satz sagen alles, die drei Zahlen dahinter braucht es nicht
        if (health.athletedata.app.Detail.simple) return@DarkCard
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            @Composable fun small(label: String, value: String, sub: String, m: Modifier) = Column(m) {
                Text(label, color = TextSecondary, fontSize = TextSize.Caption)
                Text(value, color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                if (sub.isNotEmpty()) Text(sub, color = TextSecondary, fontSize = TextSize.Label, lineHeight = 14.sp)
            }
            small("Fitness", p.num("ctl").fmt(1), trendLabel(p.str("fitness_trend")), Modifier.weight(1f))
            small(t("Ermüdung", "Fatigue"), p.num("atl").fmt(1), "", Modifier.weight(1f))
            small("Form", (if ((tsb ?: 0.0) > 0) "+" else "") + tsb.fmt(1), "", Modifier.weight(1f))
        }
        Text(t("Fitness = Training der letzten 6 Wochen · Ermüdung = letzte 7 Tage · Form = Fitness − Ermüdung",
            "Fitness = last 6 weeks of training · Fatigue = last 7 days · Form = fitness − fatigue"),
            color = TextSecondary, fontSize = TextSize.Label, lineHeight = 15.sp, modifier = Modifier.padding(top = 8.dp))
        p.optJSONObject("ctl_frame")?.let { f ->
            val lo = f.optJSONObject("low").num("ctl")
            val hi = f.optJSONObject("high").num("ctl")
            val cur = p.num("ctl")
            if (lo != null && hi != null && cur != null && hi > lo) {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text(t("Fitness im Jahresvergleich", "Fitness vs. the past year"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
                    Text("${lo.fmt()} – ${hi.fmt()}", color = TextSecondary, fontSize = TextSize.Caption)
                }
                ProgressBar(((cur - lo) / (hi - lo)).toFloat(), LoadBlue, Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Skala von „zu viel“ bis „Pause“ mit Zeiger auf der heutigen Form. */
@Composable
private fun FormScale(tsb: Double) {
    val zones = formZones
    val bounds = listOf(FORM_MIN) + zones.dropLast(1).map { it.upTo } + listOf(FORM_MAX)
    val pos = ((tsb.coerceIn(FORM_MIN, FORM_MAX) - FORM_MIN) / (FORM_MAX - FORM_MIN)).toFloat()
    val ring = CardBg
    Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val h = 8.dp.toPx(); val y = (size.height - h) / 2; val gap = 3.dp.toPx()
            zones.forEachIndexed { i, z ->
                val x0 = ((bounds[i] - FORM_MIN) / (FORM_MAX - FORM_MIN)).toFloat() * size.width
                val x1 = ((bounds[i + 1] - FORM_MIN) / (FORM_MAX - FORM_MIN)).toFloat() * size.width
                drawRoundRect(z.color.copy(alpha = if (tsb < z.upTo && (i == 0 || tsb >= zones[i - 1].upTo)) 1f else 0.35f),
                    androidx.compose.ui.geometry.Offset(x0 + if (i > 0) gap / 2 else 0f, y),
                    androidx.compose.ui.geometry.Size(x1 - x0 - (if (i > 0) gap / 2 else 0f) - (if (i < zones.lastIndex) gap / 2 else 0f), h),
                    androidx.compose.ui.geometry.CornerRadius(h / 2))
            }
            val cx = pos * size.width
            drawCircle(ring, 10.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, size.height / 2))
            drawCircle(Color.White, 7.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, size.height / 2))
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            zones.forEachIndexed { i, z ->
                val w = ((bounds[i + 1] - bounds[i]) / (FORM_MAX - FORM_MIN)).toFloat()
                val on = tsb < z.upTo && (i == 0 || tsb >= zones[i - 1].upTo)
                Text(z.short, Modifier.weight(w), color = if (on) z.color else TextSecondary, fontSize = TextSize.Label,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ZonesCard(z: JSONObject) {
    DarkCard {
        Caps(t("Deine Zonen heute", "Your zones today"), info = Info.ZONES, area = Area.TRAINING)
        Spacer(Modifier.height(4.dp))
        Text("FTP ${z.num("ftp").fmt()} W · " + t("Schwelle Rad", "Threshold bike") + " ${z.num("lthr").fmt()} · " + t("Lauf", "Run") + " ${z.num("lthr_run").fmt()} bpm", color = TextSecondary, fontSize = TextSize.Caption)
        val zoneColors = listOf(Color(0xFF8B929C), LoadBlue, RecGreen, RecYellow, Color(0xFFFF8A3D), RecRed, Color(0xFFB04DFF))
        listOf("hr" to t("Puls Rad", "HR cycling"), "hr_run" to t("Puls Laufen", "HR running"), "power" to t("Leistung (Watt)", "Power (watts)")).forEach { (key, label) ->
            val adj = z.optJSONObject(key)?.optJSONObject("adjusted") ?: return@forEach
            Spacer(Modifier.height(14.dp))
            Text(label, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            val bounds = (1..6).mapNotNull { i -> adj.num("z${i}Max") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                var prev = 0.0
                (bounds + listOf<Double?>(null)).forEachIndexed { i, max ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        ProgressBar(1f, zoneColors[i % zoneColors.size], height = 5.dp)
                        Spacer(Modifier.height(4.dp))
                        Text("Z${i + 1}", color = TextSecondary, fontSize = TextSize.Label)
                        Text(if (max != null) max.fmt() else ">${prev.fmt()}", color = TextPrimary, fontSize = TextSize.Caption, fontWeight = FontWeight.SemiBold)
                    }
                    if (max != null) prev = max
                }
            }
        }
    }
}


// ---------- Einheiten heute ----------

data class Session(
    val id: String?,
    val source: String?,
    val sport: String,
    val name: String,
    val minutes: Double?,
    val distance: String?,
    val extra: String?,
)


/** Puls und Leistung; wo beides fehlt (Kraft), die Belastung. */
private fun extraOf(a: JSONObject?) = listOfNotNull(a?.num("avgHr")?.let { "${it.fmt()} bpm" }, a?.num("avgPower")?.let { "${it.fmt()} W" })
    .ifEmpty { listOfNotNull(a?.num("trainingLoad")?.let { t("Last ${it.fmt()}", "Load ${it.fmt()}") }) }.joinToString(" · ").ifEmpty { null }

/** Die jüngste Einheit von heute ohne Bewertung; [done] wurde schon gefragt. Kurzes unter zehn Minuten zählt nicht. */
private fun toRate(json: JSONObject?, details: Map<String, JSONObject>, today: String, done: Set<String>, hidden: List<health.athletedata.app.Hidden.Entry>): Session? {
    val list = sessionsOf(json, details, today)
    fun raw(id: String) = json?.optJSONObject("activity")?.takeIf { it.str("sourceActivityId") == id } ?: details[id]?.optJSONObject("activity")
    return list.filter { s -> s.id != null && !health.athletedata.app.Hidden.isHidden(s.id, today, s.name, hidden) && (s.minutes ?: 0.0) >= 10 }
        .mapNotNull { s -> raw(s.id!!)?.let { s to it } }.maxByOrNull { it.second.num("startTimeSec") ?: 0.0 }
        ?.takeIf { (s, a) -> s.id !in done && a.num("rpe") == null && a.num("feel") == null }?.first
}

private fun sessionsOf(json: JSONObject?, details: Map<String, JSONObject> = emptyMap(), today: String = java.time.LocalDate.now().toString()): List<Session> {
    val a = json?.optJSONObject("activity") ?: return emptyList()
    if (a.str("date") != null && a.str("date") != today) return emptyList()
    val main = Session(
        id = a.str("sourceActivityId"), source = a.str("source"), sport = a.str("sportType") ?: "",
        name = a.str("name") ?: "", minutes = durationToMin(a.str("durationDisplay")) ?: a.num("elapsedSec")?.div(60),
        distance = health.athletedata.app.Units.display(a.str("distanceDisplay"), a.str("sportType")),
        extra = extraOf(a),
    )
    val others = json.optJSONArray("other_activities_on_date")
    val rest = (0 until (others?.length() ?: 0)).mapNotNull { i ->
        val o = others!!.optJSONObject(i) ?: return@mapNotNull null
        Session(
            id = o.str("source_activity_id"), source = o.str("source"), sport = o.str("sport_type") ?: "",
            name = o.str("name") ?: "", minutes = durationToMin(o.str("duration_display")),
            distance = health.athletedata.app.Units.display(o.str("distance_display"), o.str("sport_type")),
            extra = extraOf(o.str("source_activity_id")?.let { details[it]?.optJSONObject("activity") }),
        )
    }
    return listOf(main) + rest
}

private fun planStatus(p: JSONObject): Pair<String, Color> = when (p.str("status")) {
    "completed" -> (if (p.str("sport") == "Rest") t("Ruhetag ✓", "Rest day ✓") else t("Erledigt", "Done")) to RecGreen
    "skipped" -> t("Ausgelassen", "Skipped") to RecRed
    "moved" -> t("Verschoben", "Moved") to RecYellow
    else -> t("Offen", "Open") to TextSecondary
}

@Composable
private fun PlanRow(p: JSONObject, dateLabel: String? = null, suggest: Pair<Int, String?>? = null, onClick: (() -> Unit)? = null) {
    val st = sport(p.str("sport") ?: "")
    val (label, color) = planStatus(p)
    val clickable = onClick != null && p.str("sport") != "Rest"
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(Corner.Tile))
        .then(if (clickable) Modifier.clickable { onClick!!() } else Modifier).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(st.color.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(p.str("title") ?: st.name, color = TextPrimary, fontSize = TextSize.Body)
            val sub = listOfNotNull(dateLabel, p.num("targetDurationMin")?.let { t("Ziel ${prettyDuration(it)}", "Target ${prettyDuration(it)}") },
                suggest?.let { (at, _) -> t("Vorschlag ${health.athletedata.app.DayRing.clock(at)} Uhr", "suggested ${health.athletedata.app.DayRing.clock(at)}") }).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = TextSecondary, fontSize = TextSize.Caption)
            suggest?.second?.let { Text(it.replaceFirstChar { c -> c.uppercase() }, color = LoadBlue, fontSize = TextSize.Caption) }
            if (dateLabel != null) SwimHint(p, java.time.LocalDate.now())
        }
        if (dateLabel == null) { Spacer(Modifier.width(8.dp)); Pill(label, color) }
        if (clickable) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SessionsCard(
    activities: JSONObject?, plan: JSONObject?, refreshing: Boolean,
    onOpen: (Session, String?) -> Unit, onPlan: (JSONObject) -> Unit = {}, details: Map<String, JSONObject> = emptyMap(),
    day: java.time.LocalDate = java.time.LocalDate.now(), suggest: Map<String, Pair<Int, String?>> = emptyMap(), lines: Map<String, String> = emptyMap(),
    /** Die Einheiten von morgen stehen schon in einer eigenen Karte. */ tomorrowShown: Boolean = false,
) {
    val today = day.toString()
    val hidden by health.athletedata.app.Hidden.entries.collectAsState()
    val sessions = sessionsOf(activities, details, today).filterNot { health.athletedata.app.Hidden.isHidden(it.id, today, it.name, hidden) }
    val planned = plan?.optJSONArray("sessions")?.let { arr -> arr.objects() }.orEmpty()
    // Eine erledigte Einheit aus dem Plan steht nur einmal da: oben, mit „Plan erfüllt“
    val match = androidx.compose.runtime.remember(plan, sessions, day) { health.athletedata.app.PlanGlance.match(planned, day, sessions.mapNotNull { s -> s.id?.let { it to s.sport } }) }
    val todayPlan = match.open
    val next = planned.firstOrNull { (it.str("date") ?: "") > today && it.str("status") == "planned" && it.str("sport") != "Rest" }?.takeUnless { tomorrowShown && it.str("date") == day.plusDays(1).toString() }

    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Einheiten heute", "Sessions today"), Modifier.weight(1f), info = Info.SESSIONS, area = Area.TRAINING)
            if (sessions.size > 1) {
                // Gesamt-Distanz ohne Schwimmen (Meter und Kilometer zusammenzählen wäre irreführend); nur Schwimmen → in Metern
                val swimOnly = sessions.all { health.athletedata.app.Units.isSwim(it.sport) }
                val totalKm = sessions.filter { swimOnly || !health.athletedata.app.Units.isSwim(it.sport) }.mapNotNull { s -> s.distance?.let { d -> health.athletedata.app.Units.km(d.replace(".", "").replace(",", ".")) } }.sum()
                Text(listOfNotNull(prettyDuration(sessions.mapNotNull { it.minutes }.sum()), if (totalKm <= 0) null else if (swimOnly) health.athletedata.app.Units.meters(totalKm) else "${totalKm.fmt(1)} km").joinToString(" · "),
                    color = TextSecondary, fontSize = TextSize.Footnote)
            }
        }
        if (sessions.isEmpty() && activities == null && refreshing) {
            Spacer(Modifier.height(4.dp))
            SkeletonRow()
        } else if (sessions.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(t("Heute noch keine Einheit aufgezeichnet.", "No session recorded yet today."), color = TextSecondary, fontSize = TextSize.Body)
        } else {
            Spacer(Modifier.height(4.dp))
            sessions.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(color = Track, thickness = 0.5.dp)
                val planTitle = s.id?.let { match.titles[it] }
                SessionRow(s, inPlan = planTitle != null, line = lines[s.id]) { if (s.id != null) onOpen(s, planTitle) }
            }
        }
        if (todayPlan.isNotEmpty() || next != null) {
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = Track, thickness = 0.5.dp)
            Spacer(Modifier.height(14.dp))
            if (todayPlan.isNotEmpty()) {
                Caps(t("Plan für heute", "Today's plan"), area = Area.TRAINING)
                todayPlan.forEach { p -> PlanRow(p, suggest = suggest[p.str("session_id")]) { onPlan(p) } }
            }
            if (next != null) {
                if (todayPlan.isNotEmpty()) Spacer(Modifier.height(14.dp))
                Caps(t("Als Nächstes", "Up next"), area = Area.TRAINING)
                PlanRow(next, dateLabel = prettyDate(next.str("date"))) { onPlan(next) }
            }
        } else if (plan == null && refreshing) {
            Spacer(Modifier.height(14.dp))
            SkeletonLines(2)
        }
    }
}

/** „28,41 km“ → „28,4 km“; Meter und ganze Zahlen bleiben. */
private fun shortDistance(d: String): String = Regex("^(\\d+)[.,](\\d+) km$").matchEntire(d)?.let { "${it.groupValues[1]}.${it.groupValues[2]}".toDoubleOrNull() }?.let { "${it.fmt(1)} km" } ?: d

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SessionRow(s: Session, inPlan: Boolean, line: String? = null, onClick: () -> Unit) {
    val st = sport(s.sport)
    Row(Modifier.fillMaxWidth().clickable(enabled = s.id != null, onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        // Das Symbol gleitet beim Öffnen in den Kopf der Detailseite
        Box(Modifier.shared(s.id?.let { "act-$it" }).size(38.dp).clip(CircleShape).background(st.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(st.icon, st.name, tint = st.color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // Passt „Plan erfüllt“ nicht mehr daneben, rutscht es darunter, statt den Namen zu zerteilen
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.name.ifEmpty { st.name }, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (inPlan) Text(t("Plan erfüllt", "Plan done"), color = RecGreen, fontSize = TextSize.Label, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    modifier = Modifier.align(Alignment.CenterVertically).clip(CircleShape).background(RecGreen.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp))
            }
            listOfNotNull(s.distance?.let(::shortDistance), s.extra).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Text(it, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            line?.let { Text(it, color = TextPrimary, fontSize = TextSize.Caption, lineHeight = 17.sp) }
        }
        Spacer(Modifier.width(12.dp))
        Text(prettyDuration(s.minutes), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
        if (s.id != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

/** Zusatz für das Form-Fenster: Form heute früh und wo du morgen früh voraussichtlich startest. */
internal fun formExtra(startOfDay: Double?, ctx: JSONObject?, trainedToday: Boolean = false): String? {
    if (startOfDay == null) return null
    fun sign(v: Double) = (if (v > 0) "+" else "") + v.fmt()
    fun band(v: Double) = when {
        v > 25 -> t("sehr frisch", "very fresh"); v >= 5 -> t("frisch", "fresh"); v >= -10 -> t("neutral", "neutral"); v >= -30 -> t("produktiver Trainingsbereich", "productive training zone"); else -> t("hohe Belastung", "high load")
    }
    val end = ctx.num("tsb")
    val sb = StringBuilder(t("Heute früh: ${sign(startOfDay)} – ${band(startOfDay)}", "This morning: ${sign(startOfDay)} – ${band(startOfDay)}"))
    if (end != null && Math.abs(end - startOfDay) >= 1) {
        if (trainedToday) sb.append(t("\nMit dem Training von heute startest du morgen früh bei ${sign(end)} – ${band(end)}.", "\nWith today's training you'll start tomorrow morning at ${sign(end)} – ${band(end)}."))
        else sb.append(t("\nOhne Training heute startest du morgen früh bei ${sign(end)} – ${band(end)}. Jede Einheit heute senkt den Wert.", "\nWithout training today you'll start tomorrow morning at ${sign(end)} – ${band(end)}. Every session today lowers it."))
    }
    return sb.toString()
}

@Composable
private fun WarningBanner(w: health.athletedata.app.Weather.Warning, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(Corner.Card))
            .background(RecYellow.copy(alpha = 0.14f)).padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        IconBadge(Sym.Warning, RecYellow)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(w.title, color = RecYellow, fontSize = TextSize.Body, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(w.text, color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
        }
        InfoIcon(Info.WARNING)
        androidx.compose.material3.IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Close, t("Ausblenden", "Dismiss"),
                tint = TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * Statt Strichen: Die letzte Nacht ist noch nicht bei athletedata angekommen ([noNight] = false, sie kommt wohl noch)
 * oder sie kommt nicht mehr, weil die Uhr nachts nicht getragen wurde ([noNight] = true).
 */
@Composable
private fun MissingNightCard(prev: health.athletedata.app.MorningData.Previous?, onReload: () -> Unit, noNight: Boolean = false, tsb: Double? = null) {
    DarkCard(padding = 16.dp) {
        Caps(t("Erholung", "Recovery"))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            IconBadge(if (noNight) Sym.Night else Sym.Watch, SleepPurple, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (noNight) {
                    Text(t("Keine Schlafdaten von letzter Nacht", "No sleep data from last night"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(t("Die Uhr hat heute Daten geschickt, aber keinen Schlaf – vermutlich lag sie nachts nicht am Handgelenk. Ohne Nacht gibt es heute keine Bereitschaft; Fitness, Form und dein Training sind davon nicht betroffen.",
                        "Your watch sent data today, but no sleep – it probably wasn't on your wrist overnight. Without a night there's no readiness today; fitness, form and your training aren't affected."),
                        color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
                } else {
                    Text(t("Deine Nacht ist noch nicht da", "Last night isn't here yet"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(t("Öffne die App deiner Uhr kurz, damit sie synchronisiert. atmeo lädt danach von selbst nach.",
                        "Briefly open your watch's app so it syncs. atmeo reloads by itself afterwards."),
                        color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
                }
            }
        }
        prev?.let { pv ->
            val parts = listOfNotNull(
                pv.readiness?.let { t("Bereitschaft ${it.fmt()}", "Readiness ${it.fmt()}") },
                pv.hrv?.let { "HRV ${it.fmt()}" },
                pv.restingHr?.let { t("Ruhepuls ${it.fmt()}", "Resting HR ${it.fmt()}") },
            )
            if (parts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text(if (pv.date == java.time.LocalDate.now().minusDays(1).toString()) t("Gestern", "Yesterday") else pv.date?.let { shortWeekday(it) } ?: t("Zuletzt", "Last"), color = TextSecondary, fontSize = TextSize.Caption)
                    Spacer(Modifier.width(12.dp))
                    Text(parts.joinToString(" · "), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (noNight) androidx.compose.material3.TextButton(onClick = onReload) { Text(t("Doch synchronisiert? Neu laden", "Synced after all? Reload")) }
        else AppOutlinedButton(onClick = onReload) { Text(t("Neu laden", "Reload")) }
    }
}

/** Hinweis, solange der Urlaubsmodus läuft. */
@Composable
fun VacationBanner(until: java.time.LocalDate) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(LoadBlue.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Sym.Holiday, LoadBlue, 32.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(t("Urlaubsmodus bis ${prettyDate(until.toString())}", "Holiday mode until ${prettyDate(until.toString())}"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(t("Erinnerungen und Warnungen pausieren.", "Reminders and warnings are paused."), color = TextSecondary, fontSize = TextSize.Caption)
        }
    }
}

/** Infekt-Karte: „Notiz anlegen“ öffnet das Notiz-Fenster mit Vorschlag; ist heute schon eine Krank-Notiz da, zeigt der Knopf das an. */
@Composable
fun InfectionWithNote(
    w: health.athletedata.app.Infection.Warning, notes: NotesUi?, today: java.time.LocalDate,
    /** Notiz-Fenster (für Tests austauschbar): Vorschlag, Speichern, Schließen. */
    dialog: @Composable (health.athletedata.app.Notes.Note, (health.athletedata.app.Notes.Note, Boolean) -> Unit, () -> Unit) -> Unit =
        { d, save, close ->
            // Gibt es schon ein offenes „Krank“-Thema, wird es fortgeschrieben statt neu angelegt.
            val ill = notes?.notes.orEmpty().filter { it.topic == health.athletedata.app.Notes.Kind.ILL.name }
            val open = health.athletedata.app.Notes.issues(ill, today).firstOrNull()?.latest
            NoteDialog(open, if (open != null) ill else emptyList(), save, close, draft = d, today = today)
        },
) {
    var noteOpen by remember { mutableStateOf(false) }
    val done = notes?.notes?.any { it.kind == health.athletedata.app.Notes.Kind.ILL && it.date == today.toString() } == true
    InfectionCard(w, notes?.let { { noteOpen = true } }, noted = done)
    if (noteOpen && notes != null) dialog(
        health.athletedata.app.Notes.Note("", today.toString(), health.athletedata.app.Notes.Kind.ILL, null, 2,
            t("Infekt-Anzeichen: Ruhepuls/HRV auffällig", "Signs of infection: resting HR/HRV unusual")),
        { n, send -> notes.onAdd(n, send); noteOpen = false }, { noteOpen = false })
}

@Composable
internal fun ComebackCard(c: health.athletedata.app.Notes.Comeback) {
    DarkCard {
        Caps(t("Wiedereinstieg nach Krankheit", "Returning after illness"), color = RecGreen)
        Spacer(Modifier.height(6.dp))
        Text(t("Tag ${c.day} von ${c.of}", "Day ${c.day} of ${c.of}"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(c.of) { i ->
                androidx.compose.foundation.layout.Box(Modifier.weight(1f).height(6.dp)
                    .background(if (i < c.day) RecGreen else TextSecondary.copy(alpha = 0.25f), androidx.compose.foundation.shape.RoundedCornerShape(Corner.Bar)))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(health.athletedata.app.Notes.comebackText(c), color = TextSecondary, fontSize = TextSize.Body, lineHeight = 19.sp)
        Spacer(Modifier.height(4.dp))
        Text(t("Faustregel: so viele lockere Tage wie Krankheitstage (${c.sickDays}).", "Rule of thumb: as many easy days as sick days (${c.sickDays})."),
            color = TextSecondary, fontSize = TextSize.Caption)
    }
}

/** „Stand: heute 07:12“ – wenn nichts Frisches geladen werden konnte und gespeicherte Daten zu sehen sind. */
internal fun staleLabel(savedAt: Long, today: java.time.LocalDate, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
    val at = java.time.Instant.ofEpochMilli(savedAt).atZone(zone)
    val time = "%02d:%02d".format(at.hour, at.minute)
    val day = when (at.toLocalDate()) {
        today -> t("heute", "today")
        today.minusDays(1) -> t("gestern", "yesterday")
        else -> "%02d.%02d.".format(at.dayOfMonth, at.monthValue)
    }
    return t("Stand: $day $time", "As of $day $time")
}

@Composable
private fun StaleBanner(savedAt: Long, today: java.time.LocalDate, onReload: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(RecYellow.copy(alpha = 0.12f), androidx.compose.foundation.shape.RoundedCornerShape(Corner.Tile))
        .clickable(onClick = onReload).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(staleLabel(savedAt, today), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(t("Keine Verbindung zu athletedata – gespeicherte Werte", "No connection to athletedata – showing saved values"), color = TextSecondary, fontSize = TextSize.Caption)
        }
        Text(t("Neu laden", "Reload"), color = RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
    }
}

/** Einmal nach einem Update: was ist neu in dieser Version. */
@Composable
internal fun WhatsNewCard(e: health.athletedata.app.WhatsNew.Entry, onDismiss: () -> Unit) {
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(t("Neu in Version ${e.version}", "New in version ${e.version}"), Modifier.weight(1f), color = RecGreen)
            Text("✕", color = TextSecondary, fontSize = TextSize.Headline, modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape)
                .clickable(onClickLabel = t("Schließen", "Close")) { onDismiss() }.padding(6.dp))
        }
        if (e.title.isNotBlank()) Text(e.title, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(6.dp))
        e.changes.forEach { c ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("•", color = RecGreen, fontSize = TextSize.Body, modifier = Modifier.width(16.dp))
                Text(c, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text(t("Verstanden", "Got it"), color = RecGreen, fontWeight = FontWeight.Bold)
        }
    }
}

/** Im Demo-Modus: so kommen die eigenen Daten in die App. Ausblendbar bis zum nächsten Start. */
@Composable
internal fun DemoHintCard(onEndDemo: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (hidden) return
    DarkCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(t("So bekommst du deine echten Daten", "How to get your real data"), Modifier.weight(1f), color = RecYellow)
            Text("✕", color = TextSecondary, fontSize = TextSize.Headline, modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape)
                .clickable(onClickLabel = t("Ausblenden", "Hide")) { hidden = true }.padding(6.dp))
        }
        Spacer(Modifier.height(6.dp))
        listOf(
            t("Kostenloses Konto bei athletedata.health anlegen", "Create a free account at athletedata.health"),
            t("Dort Uhr und Apps verbinden (z. B. Garmin, WHOOP, Oura, Strava)", "Connect your watch and apps there (e.g. Garmin, WHOOP, Oura, Strava)"),
            t("API-Key erstellen und in atmeo eintragen – fertig", "Create an API key and enter it in atmeo – done"),
        ).forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                Text("${i + 1}", color = OnText, fontSize = TextSize.Label, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(top = 1.dp).width(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(RecYellow))
                Spacer(Modifier.width(10.dp))
                Text(s, color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppOutlinedButton(onClick = {
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.athletedata.health"))) }
            }, modifier = Modifier.weight(1f), shape = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Tile)) {
                Text("athletedata.health", color = TextPrimary, fontSize = TextSize.Footnote, maxLines = 1)
            }
            AppButton(onClick = onEndDemo, modifier = Modifier.weight(1f), shape = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Tile),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = androidx.compose.ui.graphics.Color(0xFF06140C))) {
                Text(t("Key eintragen", "Enter key"), fontWeight = FontWeight.Bold, fontSize = TextSize.Footnote, maxLines = 1)
            }
        }
    }
}
