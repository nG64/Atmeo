package health.athletedata.app

import health.athletedata.app.ui.tourTarget
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.automirrored.filled.ArrowBack

import androidx.compose.foundation.layout.fillMaxSize
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import health.athletedata.app.ui.AthleteTheme
import health.athletedata.app.ui.Bg
import health.athletedata.app.ui.CardBg
import health.athletedata.app.ui.CardBg2
import health.athletedata.app.ui.TextPrimary
import health.athletedata.app.ui.TextSecondary
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.ui.SettingsDialog
import health.athletedata.app.ui.SleepScreen
import health.athletedata.app.ui.TodayScreen
import health.athletedata.app.ui.ToolsScreen
import health.athletedata.app.ui.PlanScreen
import health.athletedata.app.ui.ProgressScreen
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ShowChart
import health.athletedata.app.ui.TrainingScreen

class MainActivity : androidx.fragment.app.FragmentActivity() {
    companion object { const val EXTRA_OPEN = "open" }

    /** Was eine Benachrichtigung öffnen soll (z. B. "recap"). */
    private val openRequest = mutableStateOf<String?>(null)

    /** GPX-Dateien aus einer anderen App. */
    private val shared = mutableStateOf<List<android.net.Uri>>(emptyList())

    /** App-Sperre: gesperrt beim Start und nach einer Minute im Hintergrund. */
    private val locked = mutableStateOf(false)
    private var stoppedAt = 0L

    private fun applySecureFlag() {
        if (AppLock.enabled(this)) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun unlock() { if (locked.value) AppLock.prompt(this) { locked.value = false } }

    override fun onStart() {
        super.onStart()
        applySecureFlag()
        if (AppLock.enabled(this) && (stoppedAt == 0L || System.currentTimeMillis() - stoppedAt > AppLock.TIMEOUT_MS)) {
            locked.value = true
        }
        if (locked.value) window.decorView.post { unlock() }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) stoppedAt = System.currentTimeMillis()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openRequest.value = intent.getStringExtra(EXTRA_OPEN); GpxShareActivity.passed(intent, packageName).let { if (it.isNotEmpty()) shared.value += it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        androidx.core.splashscreen.SplashScreen.Companion.run { installSplashScreen() }
        super.onCreate(savedInstanceState)
        I18n.load(appPrefs(this))
        Hidden.load(appPrefs(this))
        TodayLayout.load(appPrefs(this)); Detail.load(appPrefs(this)); Pins.load(appPrefs(this)); Bag.load(appPrefs(this)); Rated.load(appPrefs(this))
        Gear.load(appPrefs(this)); RouteLog.load(appPrefs(this))
        MyLook.load(appPrefs(this)); OwnRoute.load(appPrefs(this)); Course.load(appPrefs(this)); OwnGoals.load(appPrefs(this)); Gut.load(appPrefs(this)); CalendarPlan.load(appPrefs(this)); if (Tracks.entries.value.isEmpty()) Tracks.load(applicationContext)
        health.athletedata.app.ui.ThemeState.load(appPrefs(this), this)
        health.athletedata.app.ui.ThemeState.systemDark =
            (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        if (savedInstanceState == null) { openRequest.value = intent?.getStringExtra(EXTRA_OPEN); shared.value = GpxShareActivity.passed(intent, packageName) }
        enableEdgeToEdge()
        // Aufräumen, Kanäle, Verknüpfungen und Wecker brauchen den ersten Frame nicht: im Hintergrund erledigen,
        // damit „Heute“ schneller erscheint.
        val app = applicationContext
        Thread({
            runCatching {
                // Reste des entfernten KI-Coaches vom Gerät löschen (Claude-Key und gespeicherter Chat).
                appPrefs(app).edit().remove("claude_key").apply()
                java.io.File(app.filesDir, "coach_chat.json").delete()
                health.athletedata.app.notify.Notifier.createChannels(app)
                Shortcuts.update(app)
                health.athletedata.app.notify.Notifier.schedule(app, health.athletedata.app.notify.NotifySettings.load(appPrefs(app)))
            }
        }, "atmeo-start").apply { priority = Thread.MIN_PRIORITY }.start()
        setContent {
            AthleteTheme {
                if (locked.value) health.athletedata.app.ui.LockScreen { unlock() }
                else App(openRequest = openRequest.value, onOpened = { openRequest.value = null }, shared = shared.value, onShared = { shared.value = emptyList() }, onLockChanged = { applySecureFlag() })
            }
        }
    }
}

private data class Tab(val de: String, val icon: ImageVector, val en: String = de) {
    val title: String get() = t(de, en)
}

private val tabs = listOf(
    Tab("Heute", Icons.Filled.FavoriteBorder, "Today"),
    Tab("Plan", Icons.Filled.CalendarMonth),
    Tab("Ernährung", Icons.Filled.Restaurant, "Nutrition"),
    Tab("Schlaf", Icons.Filled.Bedtime, "Sleep"),
    Tab("Fortschritt", Icons.Filled.ShowChart, "Progress"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppViewModel = viewModel(), openRequest: String? = null, onOpened: () -> Unit = {}, shared: List<android.net.Uri> = emptyList(), onShared: () -> Unit = {}, onLockChanged: () -> Unit = {}) =
    androidx.compose.runtime.CompositionLocalProvider(health.athletedata.app.ui.LocalVm provides vm) {
        AppBody(vm, openRequest, onOpened, onLockChanged)
        // „x:seite“ aus einer Benachrichtigung öffnet eine zusätzliche Seite; jeder andere Sprung schließt sie
        LaunchedEffect(openRequest) { if (openRequest != null) { vm.closeExtras(); if (openRequest.startsWith("x:")) { vm.openExtra(openRequest.removePrefix("x:")); onOpened() } } }
        if (shared.isNotEmpty()) { val ctx = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(shared) { onShared(); vm.closeExtras()
                if (vm.demo.value || vm.apiKey.value.isBlank() || !vm.onboarded.value) android.widget.Toast.makeText(ctx, t("Verbinde atmeo zuerst mit deinem athletedata-Konto.", "Connect atmeo to your athletedata account first."), android.widget.Toast.LENGTH_LONG).show()
                else { vm.importGpx(shared); vm.openExtra("gpx") } } }
        health.athletedata.app.ui.ExtraHost(vm)
    }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AppBody(vm: AppViewModel, openRequest: String?, onOpened: () -> Unit, onLockChanged: () -> Unit) {
    val onboarded by vm.onboarded.collectAsState()
    health.athletedata.app.ui.CrashPrompt()
    if (!onboarded) {
        val ctx0 = androidx.compose.ui.platform.LocalContext.current
        val perm = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
        ) { }
        val act0 = ctx0 as? androidx.activity.ComponentActivity
        health.athletedata.app.ui.OnboardingScreen(vm, onDemo = { vm.startDemo(); act0?.let { restartFresh(it) } }) { wants ->
            if (wants && android.os.Build.VERSION.SDK_INT >= 33 && !health.athletedata.app.notify.Notifier.canPost(ctx0))
                perm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            vm.loadToday(force = true)
        }
        return
    }
    val apiKey by vm.apiKey.collectAsState()
    val demo by vm.demo.collectAsState()
    // Demo-Modus zählt wie ein Key: Daten laden, Einstellungen nicht erzwingen
    val ready = apiKey.isNotBlank() || demo
    val act = androidx.compose.ui.platform.LocalContext.current as? androidx.activity.ComponentActivity
    fun endDemo() { vm.endDemo(); act?.let { restartFresh(it) } }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var showSettings by rememberSaveable { mutableStateOf(!ready) }
    val poolDays by vm.pool.collectAsState()
    val products by vm.products.collectAsState()
    var showRecap by rememberSaveable { mutableStateOf(false) }
    var recapShare by rememberSaveable { mutableStateOf(false) }
    var showYear by rememberSaveable { mutableStateOf(false) }
    var showTools by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val wantTab by vm.tabNav.collectAsState()
    LaunchedEffect(wantTab) { wantTab?.let { tab = it; vm.tabNav.value = null } }
    // Unterseite der Einstellungen, die aus der Suche geöffnet wurde
    var settingsPage by rememberSaveable { mutableStateOf<String?>(null) }
    var showFilm by androidx.compose.runtime.remember { mutableStateOf(false) }
    if (showFilm) health.athletedata.app.ui.FilmDone { showFilm = false }
    val shareCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(openRequest) {
        if (openRequest == "recap") { showRecap = true; recapShare = false; tab = 0; onOpened() }
        if (openRequest == "recap_share") { showRecap = true; recapShare = true; tab = 0; onOpened() }
        if (openRequest == "film") { showFilm = true; onOpened() }
        if (openRequest == "year") { showYear = true; tab = 0; onOpened() }
        if (openRequest == "sleep") { tab = 3; onOpened() }
        if (openRequest == "plan") { tab = 1; onOpened() }
        if (openRequest == "weekcheck") { tab = 1; vm.weekCheckOpen.value = true; onOpened() }
        if (openRequest == "listen") { tab = 0; vm.listenNow.value = true; onOpened() }
        if (openRequest == "season") { tab = 0; onOpened() }
        if (openRequest == "food") { tab = 2; vm.foodOpen.value = true; onOpened() }
        if (openRequest == "nutrition") { tab = 2; onOpened() }
        // Neue Einheit → Details der Einheit; offene geplante Einheit → deren Details
        if (openRequest?.startsWith("share:") == true) { tab = 0; vm.autoShare.value = health.athletedata.app.ShareStudio.lastStyle(health.athletedata.app.appPrefs(shareCtx)) ?: OverlayStyle.STICKER; vm.todayNav.value = openRequest.removePrefix("share:") + "|"; onOpened() }
        if (openRequest?.startsWith("activity:") == true) { tab = 0; vm.todayNav.value = openRequest.removePrefix("activity:") + "|"; onOpened() }
        if (openRequest?.startsWith("plansession:") == true) { tab = 0; vm.todayNav.value = "plan:" + openRequest.removePrefix("plansession:"); onOpened() }
        if (openRequest == "progress") { tab = 4; onOpened() }
    }

    // Großer Titel: klappt beim Scrollen in die Leiste, auf Detailseiten und Rückblicken gibt es nur die kleine Leiste
    val detailOpen = androidx.compose.runtime.remember { mutableStateOf(false) }
    val showLarge = !detailOpen.value && !showRecap && !showYear && !showTools
    val showLargeNow = androidx.compose.runtime.rememberUpdatedState(showLarge)
    val canCollapse = androidx.compose.runtime.remember { { showLargeNow.value } }
    val header = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(canScroll = canCollapse)
    // Neue Seite oder zurück zur Liste: Titel wieder groß
    LaunchedEffect(tab, showLarge) { if (showLarge) header.state.heightOffset = 0f }
    val todayLoad by vm.today.collectAsState()
    val greetName by vm.name.collectAsState()
    val greetNow by vm.weatherNow.collectAsState()

    androidx.compose.runtime.CompositionLocalProvider(
        health.athletedata.app.ui.LocalPool provides poolDays,
        health.athletedata.app.ui.LocalProducts provides products,
        health.athletedata.app.ui.LocalDetailOpen provides detailOpen,
        health.athletedata.app.ui.LocalHeaderScroll provides header.nestedScrollConnection,
    ) {
    // Tablet und Querformat: Navigation links statt unten, damit in der Höhe mehr Platz bleibt
    val rail = health.athletedata.app.ui.railNavigation()
    fun selectTab(i: Int) {
        if (tab != i) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        tab = i
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
    Row(Modifier.fillMaxSize()) {
    if (rail) NavigationRail(containerColor = CardBg) {
        // Im Querformat kleiner Handys reicht die Höhe nicht für alle fünf – dann scrollt die Leiste
        androidx.compose.foundation.layout.Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 4.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            tabs.forEachIndexed { i, t ->
                NavigationRailItem(
                    modifier = if (i == 2) Modifier.tourTarget("nutrition") else Modifier,
                    selected = tab == i, onClick = { selectTab(i) },
                    icon = { Icon(t.icon, t.title) },
                    label = { TabLabel(t.title) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = health.athletedata.app.ui.ThemeState.dyn?.onSecondaryContainer ?: TextPrimary, selectedTextColor = TextPrimary,
                        unselectedIconColor = TextSecondary, unselectedTextColor = TextSecondary,
                        indicatorColor = health.athletedata.app.ui.ThemeState.dyn?.secondaryContainer ?: CardBg2,
                    ),
                )
            }
        }
    }
    Scaffold(
        modifier = Modifier.weight(1f).then(if (rail) Modifier.consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Start)) else Modifier)
            .nestedScroll(header.nestedScrollConnection),
        containerColor = Bg,
        topBar = {
            androidx.compose.foundation.layout.Column {
            if (demo) health.athletedata.app.ui.DemoBar(onEnd = ::endDemo)
            health.athletedata.app.ui.LargeTitleBar(
                title = tabs[tab].title,
                behavior = header,
                showLarge = showLarge,
                windowInsets = if (demo) androidx.compose.foundation.layout.WindowInsets(0) else TopAppBarDefaults.windowInsets,
                actions = {
                    if (ready) IconButton(onClick = { showSearch = true }) { Icon(Icons.Filled.Search, t("Suchen", "Search")) }
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Settings, t("Einstellungen", "Settings")) }
                },
                large = if (tab == 0) {
                    { health.athletedata.app.ui.GreetingHeader(greetName, greetNow, (todayLoad as? health.athletedata.app.Load.Ok)?.value?.plan) }
                } else {
                    { Text(tabs[tab].title, color = TextPrimary, fontSize = health.athletedata.app.ui.TextSize.Display, fontWeight = FontWeight.Black) }
                },
            )
            }
        },
        bottomBar = {
            if (!rail) NavigationBar(containerColor = CardBg, tonalElevation = 0.dp) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        // Die Tour zeigt auf den Ernährungs-Tab
                        modifier = if (i == 2) Modifier.tourTarget("nutrition") else Modifier,
                        selected = tab == i, onClick = { selectTab(i) },
                        icon = { Icon(t.icon, t.title) },
                        label = { TabLabel(t.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = health.athletedata.app.ui.ThemeState.dyn?.onSecondaryContainer ?: TextPrimary, selectedTextColor = TextPrimary,
                            unselectedIconColor = TextSecondary, unselectedTextColor = TextSecondary,
                            indicatorColor = health.athletedata.app.ui.ThemeState.dyn?.secondaryContainer ?: CardBg2,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        val mod = Modifier.padding(padding)
        if (ready) {
            // Beim Tab-Wechsel und jedes Mal, wenn die App wieder geöffnet wird, veraltete Daten neu laden.
            androidx.lifecycle.compose.LifecycleResumeEffect(tab, apiKey, demo) {
                vm.onShow(tab)
                onPauseOrDispose { }
            }
        }
        // Rückblicke ersetzen den Tab-Inhalt (vorher lag der Wochenrückblick über „Heute“)
        if (showRecap) androidx.compose.foundation.layout.Box(mod.fillMaxSize().then(Modifier.background(Bg))) { health.athletedata.app.ui.RecapScreen(vm, shareNow = recapShare) { showRecap = false; recapShare = false } }
        else if (showYear) androidx.compose.foundation.layout.Box(mod.fillMaxSize().then(Modifier.background(Bg))) { health.athletedata.app.ui.YearRecapScreen(vm) { showYear = false } }
        else androidx.compose.animation.Crossfade(tab, label = "tab") { t -> when (t) {
            0 -> TodayScreen(vm, mod) { tab = 2 }
            1 -> PlanScreen(vm, mod)
            2 -> health.athletedata.app.ui.NutritionScreen(vm, mod)
            3 -> SleepScreen(vm, mod)
            4 -> ProgressScreen(vm, mod)
        } }
        // Update-Hinweis (neue Version auf GitHub), unten über der Navigationsleiste
        if (!showRecap && !showYear && !showTools) {
            val updCtx = androidx.compose.ui.platform.LocalContext.current
            val updates = androidx.compose.runtime.remember { health.athletedata.app.AppUpdates.get(updCtx) }
            val updateState by updates.state.collectAsState()
            LaunchedEffect(Unit) { updates.check() }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                // Neue Version: Fenster mit Changelog; Fortschritt und „Neu starten“/„Installieren“ danach unten als Hinweis
                (updateState as? health.athletedata.app.UpdateState.Available)?.let { a ->
                    health.athletedata.app.ui.UpdateDialog(a, onUpdate = { updates.start() }, onLater = { updates.later() })
                }
                health.athletedata.app.ui.UpdateBanner(updateState.takeUnless { it is health.athletedata.app.UpdateState.Available } ?: health.athletedata.app.UpdateState.None, onUpdate = { updates.start() }, onLater = { updates.later() }, onRestart = { updates.restart() }, onRetry = { updates.retry() })
            }
        }
        // Tools als Untermenü der Einstellungen
        if (showTools) androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().then(androidx.compose.ui.Modifier.background(Bg)).padding(padding)) {
            androidx.activity.compose.BackHandler { showTools = false }
            androidx.compose.foundation.layout.Column {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    IconButton(onClick = { showTools = false }) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
                    Text(t("Alle Server-Funktionen", "All server functions"), color = TextPrimary, fontSize = health.athletedata.app.ui.TextSize.Headline, fontWeight = FontWeight.Bold)
                }
                LaunchedEffect(Unit) { vm.loadTools() }
                ToolsScreen(vm, Modifier)
            }
        }
    }
    }
    // Kurze Tour auf „Heute“ direkt nach der Einrichtung
    val tour by vm.tourPending.collectAsState()
    val tourNew by vm.tourOnlyNew.collectAsState()
    if (tour && tab == 0 && !showRecap && !showYear && !showSettings) health.athletedata.app.ui.TourOverlay(onlyNew = tourNew) { vm.finishTour() }
    }

    }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    fun askPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !health.athletedata.app.notify.Notifier.canPost(ctx)) {
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    if (showSearch) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Bg)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }.windowInsetsPadding(WindowInsets.systemBars)) {
        health.athletedata.app.ui.SearchScreen(vm, onClose = { showSearch = false }, onSettings = { settingsPage = it; showSettings = true }) { key ->
            showSearch = false; showTools = false; showRecap = key == "recap"; recapShare = false; showYear = key == "year"
            when (key.substringBefore(":")) {
                "tab" -> tab = key.substringAfter(":").toInt()
                "progress" -> { vm.progressSection.value = key.substringAfter(":").toInt(); tab = 4 }
                "gallery" -> { vm.progressSection.value = 0; vm.trainingNav.value = "gallery"; tab = 4 }
                "weekcheck" -> { tab = 1; vm.weekCheckOpen.value = true }
                "export" -> { settingsPage = "backup"; showSettings = true }
                "today" -> { tab = 0; vm.todayNav.value = key.substringAfter(":") }
                "x" -> vm.openExtra(key.substringAfter(":"))
                else -> tab = 0
            }
        }
    }
    if (showSettings) {
        val ns by vm.notifySettings.collectAsState()
        val pool by vm.pool.collectAsState()
        val fuel by vm.fuel.collectAsState()
        SettingsDialog(
            onTools = { showSettings = false; showTools = true },
            onToday = if (ready) ({ showSettings = false; showTools = false; showRecap = false; showYear = false; tab = 0; vm.todayNav.value = "layout" }) else null,
            backup = health.athletedata.app.ui.BackupUi(vm::exportBackup, vm::restoreBackup, vm.lastBackup(), vm::markExported) { health.athletedata.app.ui.ExportCard(vm) },
            current = apiKey,
            notify = ns,
            start = settingsPage,
            onDismiss = { if (ready) { showSettings = false; settingsPage = null } },
            demo = demo,
            onEndDemo = { showSettings = false; endDemo() },
            onSave = { k, n ->
                val leaveDemo = demo && k.isNotBlank()
                vm.saveSettings(k, n)
                if (leaveDemo) act?.let { restartFresh(it) }
                showSettings = false
            },
            // Gilt sofort; nach der Erlaubnis fragt Android nur, wenn etwas neu eingeschaltet wurde
            onNotify = { n -> val more = n.onCount > ns.onCount; vm.saveSettings(apiKey, n); if (more) askPermissionIfNeeded() },
            onTest = { askPermissionIfNeeded(); vm.sendTestNotification() },
            season = vm.seasonOverrides(),
            onSaveSeason = { vm.saveSeasonOverrides(it) },
            pool = pool,
            onSavePool = { vm.savePool(it) },
            onImportPool = { vm.importPool() },
            fuel = fuel,
            onSaveFuel = { vm.saveFuel(it) },
            wake = vm.wake.collectAsState().value,
            onWake = { vm.saveWake(it) },
            lockAvailable = AppLock.available(ctx),
            lock = AppLock.enabled(ctx),
            onLock = { AppLock.set(ctx, it); onLockChanged() },
            dataCheck = vm.dataCheck.collectAsState().value,
            onCheckData = { vm.loadDataCheck(force = true) },
            vmTracks = vm,
        )
    }
}

@Composable
private fun TabLabel(title: String) = health.athletedata.app.ui.FitText(title, androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
    androidx.compose.material3.LocalContentColor.current)

/** Baut die App mit frischem ViewModel neu auf (Demo starten oder beenden). */
fun restartFresh(activity: androidx.activity.ComponentActivity) {
    activity.viewModelStore.clear()
    activity.recreate()
}
