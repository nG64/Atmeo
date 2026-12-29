package health.athletedata.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import health.athletedata.app.*
import java.time.LocalDate

/** Spickzettel, Fan-Karte, Vorbereitung im Vergleich, Jahreskurve, Trainingszeiten. */
internal val racePages: Map<String, ExtraPage> = mapOf(
    "cheatsheet" to { vm, arg, back -> ExtraFrame(t("Spickzettel", "Cheat sheet"), back) { CheatSheetScreen(vm, arg) } },
    "fans" to { vm, arg, back -> ExtraFrame(t("Für deine Fans", "For your fans"), back) { FanScreen(vm, arg) } },
    "prepcompare" to { vm, _, back -> ExtraFrame(t("Vorbereitung im Vergleich", "Preparation compared"), back) { PrepScreen(vm) } },
    "yearcurve" to { vm, _, back -> ExtraFrame(t("Dein Jahr als Kurve", "Your year as a curve"), back) { YearCurveScreen(vm) } },
    "whentrain" to { vm, _, back -> ExtraFrame(t("Wann du trainierst", "When you train"), back) { WhenTrainScreen(vm) } },
)
internal fun raceHits(): List<ExtraHit> = listOf(
    ExtraHit(t("Dein Jahr als Kurve", "Your year as a curve"), "jahr kurve kilometer stunden vorjahr vergleich hochrechnung year curve", Sym.Chart, LoadBlue, "yearcurve"),
    ExtraHit(t("Wann du trainierst", "When you train"), "uhrzeit wochentag tageszeit zeiten gewohnheit when time of day", Icons.Filled.Schedule, SleepPurple, "whentrain"),
)

// ---------- Einbauplätze ----------
/** Nächstes Rennen ab heute, für das Distanzen bekannt sind. */
private fun nextRace(vm: AppViewModel, s: Season, today: LocalDate): Race? =
    (s.upcomingRaces + Race(s.raceName, s.raceDate, "A", s.raceType)).filter { it.date >= today }.sortedBy { it.date }.firstOrNull { vm.distancesFor(it) != null }

/** In der Saison, nach der Rennverpflegung. */
@Composable internal fun RaceSeasonSlot(vm: AppViewModel) {
    val state by vm.season.collectAsState()
    val s = (state as? Load.Ok)?.value ?: return
    val dists by vm.raceDist.collectAsState()
    val today = LocalDate.now()
    val race = remember(s, dists, today) { nextRace(vm, s, today) }
    if (race != null) {
        val d = vm.distancesFor(race)
        if (d != null && (d.bikeKm > 0 || d.runKm > 0)) EntryRow(Sym.Finish, Accent, t("Spickzettel", "Cheat sheet"), t("Tempo und Essen zum Aufkleben: ${race.name}", "Pacing and food to stick on: ${race.name}")) { vm.openExtra("cheatsheet:${race.date}") }
        EntryRow(Icons.Filled.Favorite, RecRed, t("Für deine Fans", "For your fans"), t("Wann sie dich wo sehen können", "When and where they can see you")) { vm.openExtra("fans:${race.date}") }
    }
    if (s.raceDate > today) EntryRow(Icons.Filled.DateRange, LoadBlue, t("Vorbereitung im Vergleich", "Preparation compared"), t("Heute gegen dein früheres Rennen", "Today against an earlier race")) { vm.openExtra("prepcompare") }
}

/** Auf „Fortschritt → Übersicht“, unter „Alle Einheiten / Tagebuch / Galerie“. */
@Composable internal fun RaceProgressSlot(vm: AppViewModel) {
    EntryRow(Sym.Chart, LoadBlue, t("Dein Jahr als Kurve", "Your year as a curve"), t("Dieses Jahr gegen die beiden davor", "This year against the two before")) { vm.openExtra("yearcurve") }
    EntryRow(Icons.Filled.Schedule, SleepPurple, t("Wann du trainierst", "When you train"), t("Wochentage und Uhrzeiten", "Weekdays and times")) { vm.openExtra("whentrain") }
}

// ---------- Seiten ----------
private class RaceData(val race: Race, val distances: Distances?, val estimate: TriEstimate.Result?)

/** Rennen am [date] mit derselben Zeit-Schätzung wie in der Saison. */
@Composable private fun withRace(vm: AppViewModel, date: String, content: @Composable (RaceData) -> Unit) {
    LaunchedEffect(Unit) { vm.loadSeason(); vm.loadPerf() }
    val state by vm.season.collectAsState()
    val perf by vm.perf.collectAsState()
    val pred by vm.prediction.collectAsState()
    val dists by vm.raceDist.collectAsState()
    Loading(state, { vm.loadSeason(force = true) }) { s ->
        val main = Race(s.raceName, s.raceDate, "A", s.raceType)
        val race = (listOf(main) + s.upcomingRaces + s.otherRaces).firstOrNull { it.date.toString() == date }
        if (race == null) DarkCard { RaceNote(t("Dieses Rennen steht nicht mehr in deinen Zielen.", "This race is no longer in your goals.")) }
        else {
            val dist = if (race.date == s.raceDate) SeasonHistory.predictionDistance(race.name, s.raceType) else null
            LaunchedEffect(dist) { dist?.let { vm.loadPrediction(it, race.name) } }
            val data = remember(race, perf, pred, dists, s) {
                val d = vm.distancesFor(race); val p = pred?.takeIf { dist != null && it.distance == dist }
                RaceData(race, d, SeasonHistory.estimate(race, d, perf, s.history.lastOrNull { it.weight != null }?.weight, p?.low, p?.high, p?.distance))
            }
            content(data)
        }
    }
}

@Composable private fun <T> Loading(state: Load<T>, onRetry: () -> Unit, content: @Composable (T) -> Unit) = when (state) {
    is Load.Ok -> content(state.value)
    is Load.Error -> DarkCard { RaceNote(state.message); AppOutlinedButton(onRetry) { Text(t("Nochmal versuchen", "Try again")) } }
    else -> DarkCard { RaceNote(t("Wird geladen …", "Loading …")) }
}

@Composable private fun CheatSheetScreen(vm: AppViewModel, date: String) = withRace(vm, date) { r ->
    val courses by Course.entries.collectAsState()
    val fuel by vm.fuel.collectAsState()
    val e = r.estimate
    val tests by vm.sweatTests.collectAsState()
    val slips = remember(r, courses, fuel, tests) {
        if (e == null) null to null else {
            val guts = listOf("ride", "run").mapNotNull { sp -> Gut.summary(Gut.entries.value, sp)?.let { sp to it } }.toMap()
            val plan = RaceFuel.plan(e, vm.weatherFor(r.race).tempC, tests, fuel.products, fuel.sweatSodium, guts)
            fun carbs(leg: String) = plan?.phases?.firstOrNull { it.key == leg }?.carbsPerH ?: 0
            val food = fuel.products.firstOrNull { it.carbsG != null }?.let { CheatSheet.Food(it.name, it.carbsG!!) }
            fun parts(p: CoursePlan.Plan?) = p?.parts.orEmpty().map { CheatSheet.Part(it.from, it.to, it.watts, it.pace, it.sec) }
            val watts = e.bikeWatts?.let { (it.low + it.high) / 2 }
            val ride = e.leg("ride")?.let { leg ->
                val course = courses[Course.key(r.race, "ride")]?.let { tr -> if (watts != null && e.ftp != null) CoursePlan.ride(tr, e.bikeKm, watts, e.ftp!!, (e.weightKg ?: 75.0) + 10, carbs("ride")) else null }
                CheatSheet.slip("ride", r.race.name, e.bikeKm, leg.time.mid, watts?.let { Math.round(it / 5).toInt() * 5 }, null, carbs("ride"), food, parts(course), course?.laps ?: 1)
            }
            val run = e.leg("run")?.let { leg ->
                val pace = leg.time.mid / e.runKm
                val course = courses[Course.key(r.race, "run")]?.let { CoursePlan.run(it, e.runKm, pace) }
                CheatSheet.slip("run", r.race.name, e.runKm, leg.time.mid, null, pace, carbs("run"), food, parts(course), course?.laps ?: 1)
            }
            ride to run
        }
    }
    CheatSheetContent(slips.first, slips.second)
}

@Composable private fun FanScreen(vm: AppViewModel, date: String) = withRace(vm, date) { r ->
    val courses by Course.entries.collectAsState()
    val name by vm.name.collectAsState()
    val kit = vm.raceKit
    var start by remember(r.race) { mutableStateOf(kit.startTime(r.race)) }
    var setup by remember(r.race) { mutableStateOf(kit.fanSetup(r.race.date)) }
    val points = remember(r, courses) {
        val e = r.estimate ?: return@remember emptyList<FanCard.Point>()
        val laps = courses[Course.key(r.race, "ride")]?.let { Course.laps(it, e.bikeKm) } ?: 1
        FanCard.points(e.legs.map { it.key to it.time.mid }, e.bikeKm, e.runKm, laps)
    }
    FanContent(r.race.name, r.race.date, start, points, setup, name?.substringBefore(" "),
        onStart = { start = it; kit.setStartTime(r.race, it) }, onSetup = { setup = it; kit.saveFanSetup(r.race.date, it) })
}

@Composable private fun PrepScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadSeason() }
    val state by vm.season.collectAsState()
    Loading(state, { vm.loadSeason(force = true) }) { s ->
        val kit = vm.raceKit
        val chosen by kit.past.collectAsState()
        val today = LocalDate.now()
        val past = chosen ?: remember(s) { PrepCompare.suggest(s.raceName, s.otherRaces + s.recentRaces, today) }
        if (s.raceDate <= today) DarkCard { RaceNote(t("Für den Vergleich braucht es ein kommendes Rennen.", "The comparison needs an upcoming race.")) }
        else if (past == null) {
            DarkCard { RaceNote(t("Wähle das Datum eines früheren Rennens. Dann siehst du, wo du damals mit gleichem Abstand standest.", "Pick the date of an earlier race to see where you stood at the same distance from it.")) }
            PrepPastPicker(null, t("Datum wählen", "Choose date"), kit::choosePast)
        } else {
            LaunchedEffect(s.raceDate, past) { kit.loadPrep(s.raceDate, past) }
            val prep by kit.prep.collectAsState()
            Loading(prep, { kit.loadPrep(s.raceDate, past) }) { p ->
                if (p.past == past) PrepContent(p.goal, p.past, p.today, p.now.days, p.now.sessions, p.then.days, p.then.sessions)
                else DarkCard { RaceNote(t("Wird geladen …", "Loading …")) }
            }
            PrepPastPicker(past, t("Anderes Rennen wählen", "Choose another race"), kit::choosePast)
        }
    }
}

@Composable private fun YearCurveScreen(vm: AppViewModel) {
    val state by vm.allSessions.collectAsState()
    val goals by OwnGoals.entries.collectAsState()
    val hidden by Hidden.entries.collectAsState()
    val today = LocalDate.now()
    // Rückwärts nachladen, nur bis zum 1. Januar des vorletzten Jahres
    LaunchedEffect(Unit) { vm.loadAllSessions() }
    LaunchedEffect(state.oldest, state.loading, state.error) {
        val oldest = state.oldest
        if (!state.loading && state.error == null && !state.done && oldest != null && oldest > YearCurve.from(today)) vm.loadAllSessions(more = true)
    }
    val list = remember(state.list, hidden) { state.list.filterNot { Hidden.isHidden(null, it.date, it.name, hidden) } }
    YearCurveContent(list, today, state.oldest, state.done, state.loading, state.error, goals) { vm.loadAllSessions(more = state.oldest != null) }
}

@Composable private fun WhenTrainScreen(vm: AppViewModel) {
    val state by vm.raceKit.times.collectAsState()
    LaunchedEffect(Unit) { vm.raceKit.loadTimes() }
    Loading(state, { vm.raceKit.loadTimes() }) { WhenTrainContent(it) }
}
