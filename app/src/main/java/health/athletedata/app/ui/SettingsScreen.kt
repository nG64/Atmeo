package health.athletedata.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import health.athletedata.app.readNBytesCompat
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import health.athletedata.app.t
import androidx.compose.foundation.layout.Box
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.launch
import health.athletedata.app.notify.NotifySettings

/** Einstellungen: API-Key und Benachrichtigungen. */
@Composable
fun SettingsDialog(
    current: String,
    notify: NotifySettings,
    onDismiss: () -> Unit,
    onSave: (String, NotifySettings) -> Unit,
    onTest: () -> Unit,
    season: health.athletedata.app.AppViewModel.SeasonOverrides = health.athletedata.app.AppViewModel.SeasonOverrides("", "", ""),
    onSaveSeason: (health.athletedata.app.AppViewModel.SeasonOverrides) -> Unit = {},
    pool: Map<Int, health.athletedata.app.Pool.Day> = emptyMap(),
    onSavePool: (Map<Int, health.athletedata.app.Pool.Day>) -> Unit = {},
    onImportPool: (() -> Unit)? = null,
    fuel: health.athletedata.app.Fueling.Settings = health.athletedata.app.Fueling.Settings(),
    onSaveFuel: (health.athletedata.app.Fueling.Settings) -> Unit = {},
    wake: java.time.LocalTime = java.time.LocalTime.of(6, 30),
    onWake: (java.time.LocalTime) -> Unit = {},
    lockAvailable: Boolean = false,
    lock: Boolean = false,
    onLock: (Boolean) -> Unit = {},
    onTools: (() -> Unit)? = null,
    backup: BackupUi? = null,
    demo: Boolean = false,
    onEndDemo: () -> Unit = {},
    dataCheck: health.athletedata.app.DataCheck.Result? = null,
    onCheckData: (() -> Unit)? = null,
    onToday: (() -> Unit)? = null,
    /** Direkt eine Unterseite öffnen (aus der Suche). */
    start: String? = null,
    /** Jede Änderung an den Mitteilungen, sofort. */ onNotify: (NotifySettings) -> Unit = {},
    /** Für den Garmin-Export; null = Zeile fehlt (Vorschau). */ vmTracks: health.athletedata.app.AppViewModel? = null,
) {
    // Vollbild-Ansicht im App-Fenster statt Dialog: nur dort kommen die Abstände zu Status- und Navigationsleiste
    // (Gesten oder Tasten) und zur Tastatur zuverlässig an. Zurück-Geste schließt wie bisher.
    androidx.activity.compose.BackHandler { onDismiss() }
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxSize().background(Bg)
            // Berührungen nicht an die App dahinter durchreichen: ein Zeiger-Empfänger genügt dafür.
            // Nicht verbrauchen – sonst bricht das Scrollen der Liste ab, bis man neu ansetzt.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .systemBarsPadding().imePadding(),
    ) {
        SettingsContent(current, notify, onDismiss, onSave, onTest, season, onSaveSeason, pool, onSavePool, onImportPool, fuel, onSaveFuel, wake, onWake, lockAvailable, lock, onLock, onTools, backup, demo, onEndDemo, dataCheck, onCheckData, onToday = onToday, start = start, vmTracks = vmTracks, onNotify = onNotify)
    }
}

@Composable
fun SettingsContent(
    current: String,
    notify: NotifySettings,
    onDismiss: () -> Unit,
    onSave: (String, NotifySettings) -> Unit,
    onTest: () -> Unit,
    season: health.athletedata.app.AppViewModel.SeasonOverrides = health.athletedata.app.AppViewModel.SeasonOverrides("", "", ""),
    onSaveSeason: (health.athletedata.app.AppViewModel.SeasonOverrides) -> Unit = {},
    pool: Map<Int, health.athletedata.app.Pool.Day> = emptyMap(),
    onSavePool: (Map<Int, health.athletedata.app.Pool.Day>) -> Unit = {},
    onImportPool: (() -> Unit)? = null,
    fuel: health.athletedata.app.Fueling.Settings = health.athletedata.app.Fueling.Settings(),
    onSaveFuel: (health.athletedata.app.Fueling.Settings) -> Unit = {},
    wake: java.time.LocalTime = java.time.LocalTime.of(6, 30),
    onWake: (java.time.LocalTime) -> Unit = {},
    lockAvailable: Boolean = false,
    lock: Boolean = false,
    onLock: (Boolean) -> Unit = {},
    onTools: (() -> Unit)? = null,
    backup: BackupUi? = null,
    demo: Boolean = false,
    onEndDemo: () -> Unit = {},
    dataCheck: health.athletedata.app.DataCheck.Result? = null,
    onCheckData: (() -> Unit)? = null,
    onToday: (() -> Unit)? = null,
    /** Direkt eine Unterseite öffnen (aus der Suche). */
    start: String? = null,
    /** Jede Änderung an den Mitteilungen, sofort. */ onNotify: (NotifySettings) -> Unit = {},
    /** Für den Garmin-Export; null = Zeile fehlt (Vorschau). */ vmTracks: health.athletedata.app.AppViewModel? = null,
) {
    var so by remember { mutableStateOf(season) }
    var fu by remember { mutableStateOf(fuel) }
    var wk by remember { mutableStateOf(wake) }
    // Neu setzen, wenn die Zeiten aus dem Profil übernommen wurden
    var poolDays by remember(pool) { mutableStateOf((1..7).associateWith { pool[it] ?: health.athletedata.app.Pool.Day(false, "") }) }
    var key by remember { mutableStateOf(current) }
    var ns by remember { mutableStateOf(notify) }
    var lk by remember { mutableStateOf(lock) }
    val ctx = LocalContext.current
    // Kein „Speichern“: Schalter gelten sofort, Textfelder beim Verlassen der Seite oder der App
    var savedNs by remember { mutableStateOf(notify) }; var savedSo by remember { mutableStateOf(season) }; var savedFu by remember { mutableStateOf(fuel) }
    var savedPool by remember(pool) { mutableStateOf(poolDays) }
    val sendNotify by androidx.compose.runtime.rememberUpdatedState(onNotify); val sendSeason by androidx.compose.runtime.rememberUpdatedState(onSaveSeason)
    val sendPool by androidx.compose.runtime.rememberUpdatedState(onSavePool); val sendFuel by androidx.compose.runtime.rememberUpdatedState(onSaveFuel)
    androidx.compose.runtime.LaunchedEffect(ns) { if (ns != savedNs) { savedNs = ns; sendNotify(ns) } }
    fun commit() {
        if (so != savedSo) { savedSo = so; sendSeason(so) }
        if (poolDays != savedPool) { savedPool = poolDays; sendPool(poolDays) }
        if (fu != savedFu) { savedFu = fu; sendFuel(fu) }
    }
    // Unterseite der Einstellungen (null = Übersicht); Zurück führt zur Übersicht
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(start) }
    androidx.activity.compose.BackHandler(enabled = page != null) { if (start != null) onDismiss() else page = null }
    androidx.compose.runtime.DisposableEffect(page) { onDispose { commit() } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { commit() }
    // Unterseiten beginnen oben, die Übersicht bleibt, wo sie war
    val overview = rememberScrollState(); val scroll = if (page == null) overview else androidx.compose.runtime.key(page) { rememberScrollState() }
    run {
        Column(Modifier.fillMaxSize().background(Bg)) {
            run {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).readable().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (page != null) IconButton(onClick = { if (start != null) onDismiss() else page = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back"), tint = TextPrimary) }
                        Text(if (page == null) t("Einstellungen", "Settings") else pageTitle(page),
                            color = TextPrimary, fontSize = if (page == null) TextSize.Display else TextSize.Title, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                        if (current.isNotBlank() || demo) IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextSecondary) }
                    }

                    // Übersicht: Zeilen mit Symbol und aktuellem Wert, ein Tipp öffnet die Unterseite
                    @Composable fun SettingsOverview() {
                        if (demo) DarkCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t("Demo-Modus aktiv", "Demo mode active"), color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
                                    Text(t("Beispieldaten von Alex. Nichts wird gesendet.", "Sample data from Alex. Nothing is sent."), color = TextSecondary, fontSize = TextSize.Caption)
                                }
                                AppOutlinedButton(onClick = onEndDemo, shape = RoundedCornerShape(Corner.Tile)) {
                                    Text(t("Demo beenden", "Exit demo"), color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = TextSize.Footnote)
                                }
                            }
                        }
                        val onCount = ns.onCount
                        SettingsGroup(t("Allgemein", "General")) {
                            SettingsRow(Sym.Language, t("Sprache", "Language"), if (health.athletedata.app.I18n.lang == "en") "English" else "Deutsch") { page = "lang" }
                            SettingsRow(Sym.Palette, t("Design", "Design"), when (ThemeState.mode) { "light" -> t("Hell", "Light"); "dark" -> t("Dunkel", "Dark"); else -> t("Automatisch", "Automatic") } +
                                (if (ThemeState.dynamic) " · Material You" else "")) { page = "design" }
                            SettingsRow(Sym.Simple, t("Anzeige", "Display"), if (health.athletedata.app.Detail.simple) t("Einfach", "Simple") else t("Ausführlich", "Detailed")) { page = "detail" }
                            onToday?.let { SettingsRow(Sym.Tune, t("Heute anpassen", "Customise Today"), health.athletedata.app.TodayLayout.items.collectAsState().value.count { c -> !c.visible }.let { n ->
                                if (n > 0) t("$n ausgeblendet", "$n hidden") else null }, onClick = it) }
                            SettingsRow(Sym.Bell, t("Benachrichtigungen", "Notifications"),
                                ns.vacationEnd()?.let { t("Urlaub bis ${prettyDate(it.toString())}", "Holiday until ${prettyDate(it.toString())}") } ?: t("$onCount an", "$onCount on")) { page = "notify" }
                            if (lockAvailable) SettingsRow(Sym.Lock, t("App-Sperre", "App lock"), if (lk) t("An", "On") else t("Aus", "Off")) { page = "privacy" }
                        }
                        SettingsGroup(t("Daten", "Data")) {
                            SettingsRow(Sym.Key, t("athletedata verbinden", "Connect athletedata"),
                                if (demo) "Demo" else if (key.isBlank()) t("Nicht verbunden", "Not connected") else t("Verbunden", "Connected"),
                                valueColor = if (!demo && key.isBlank()) RecYellow else TextSecondary) { page = "connect" }
                            if (onCheckData != null && current.isNotBlank() || demo) SettingsRow(Sym.Sources, t("Datenquellen", "Data sources"), null) { page = "sources" }
                            if (backup != null) SettingsRow(Sym.Backup, t("Sichern & übertragen", "Back up & transfer"), null) { page = "backup" }
                            if (vmTracks != null && !demo) SettingsRow(androidx.compose.material.icons.Icons.Filled.Map, t("Garmin-Export", "Garmin export"), health.athletedata.app.Tracks.entries.collectAsState().value.size.takeIf { it > 0 }?.let { if (it == 1) t("1 Strecke", "1 route") else t("$it Strecken", "$it routes") }) { page = "tracks" }
                            SettingsRow(Sym.Hidden, t("Ausgeblendete Einheiten", "Hidden sessions"), null) { page = "hidden" }
                        }
                        SettingsGroup(t("Training", "Training")) {
                            SettingsRow(Sym.Goal, t("Saisonziel", "Season goal"), so.name.ifBlank { t("aus dem Profil", "from profile") }) { page = "season" }
                            val poolOn = poolDays.values.count { it.on }
                            SettingsRow(Sym.Pool, t("Schwimmbad-Zeiten", "Pool times"), if (poolOn == 0) t("Aus", "Off") else t("$poolOn Tage", "$poolOn days")) { page = "pool" }
                            SettingsRow(Sym.Fuel, t("Meine Verpflegung", "My fueling"), fu.carbName.ifBlank { t("Optional", "Optional") }) { page = "fuel" }
                        }
                        SettingsGroup(t("Mehr", "More")) {
                            SettingsRow(Sym.Widget, t("Countdown-Widget", "Countdown widget"), null) { page = "widget" }
                            onTools?.let { SettingsRow(Sym.Tools, t("Alle Server-Funktionen", "All server functions"), null, onClick = it) }
                            SettingsRow(Sym.Feedback, t("Feedback", "Feedback"), null) { page = "feedback" }
                            if (health.athletedata.app.Flavor.GITHUB && health.athletedata.app.AppInfo.SUPPORT_URL.isNotBlank())
                                SettingsRow(Sym.Coffee, t("Entwickler unterstützen", "Support the developer"), null) { page = "support" }
                            SettingsRow(Sym.Info, t("Über die App", "About the app"), null) { page = "about" }
                        }
                    }
                    when (page) {
                        null -> SettingsOverview()
                        "lang" -> {
                            DarkCard {
                                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("de" to "Deutsch", "en" to "English").forEach { (code, label) ->
                                        val sel = health.athletedata.app.I18n.lang == code
                                        androidx.compose.material3.FilterChip(
                                            selected = sel,
                                            onClick = {
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                health.athletedata.app.I18n.save(health.athletedata.app.appPrefs(ctx), code)
                                                health.athletedata.app.notify.Notifier.createChannels(ctx)
                                            },
                                            label = { Text(label) },
                                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                                containerColor = CardBg2, labelColor = TextSecondary,
                                                selectedContainerColor = TextPrimary, selectedLabelColor = OnText,
                                            ),
                                            border = null,
                                        )
                                    }
                                }
                            }
                        }
                        "design" -> {
                            DarkCard {
                                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                                DesignTiles(ThemeState.mode) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); ThemeState.save(health.athletedata.app.appPrefs(ctx), it) }
                                Spacer(Modifier.height(10.dp))
                                Text(t("„Automatisch“ folgt dem Handy – tagsüber hell, abends dunkel.", "“Automatic” follows your phone – light by day, dark in the evening."),
                                    color = TextSecondary, fontSize = TextSize.Caption)
                                if (ThemeState.dynamicAvailable) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(t("Farben vom Hintergrundbild", "Colours from your wallpaper"), color = TextPrimary, fontSize = TextSize.Body)
                                            Text(t("Material You: Flächen und Akzente passen sich deinem Hintergrund an. Ampelfarben bleiben.",
                                                "Material You: surfaces and accents follow your wallpaper. Traffic-light colours stay."), color = TextSecondary, fontSize = TextSize.Caption)
                                        }
                                        androidx.compose.material3.Switch(checked = ThemeState.dynamic, onCheckedChange = {
                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                            ThemeState.saveDynamic(health.athletedata.app.appPrefs(ctx), it, ctx)
                                        })
                                    }
                                }
                            }
                        }
                        "detail" -> DetailCard()
                        "sources" -> {
                            DarkCard {
                                androidx.compose.runtime.LaunchedEffect(Unit) { onCheckData?.invoke() }
                                DataSourcesList(dataCheck, loading = true)
                            }
                        }
                        "connect" -> {
                            DarkCard {
                                Text(t("Dein MCP-API-Key (beginnt mit sk_soma_). Du findest ihn im athletedata-Dashboard unter MCP.", "Your MCP API key (starts with sk_soma_). You'll find it in the athletedata dashboard under MCP."), color = TextSecondary, fontSize = TextSize.Footnote)
                                if (demo) Text(t("Eintragen und verbinden beendet die Demo.", "Entering it and connecting ends the demo."), color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp))
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = key, onValueChange = { key = it }, label = { Text("API-Key") }, singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    shape = RoundedCornerShape(Corner.Tile),
                                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                TextButton(onClick = {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.athletedata.health/dashboard/mcp")))
                                }) { Text(t("Key im Dashboard öffnen", "Open key in dashboard")) }
                            }
                        }
                        "notify" -> {
                            DarkCard {
                                Text(t("Die App schaut etwa alle 30 Minuten nach neuen Daten (nachts nicht).", "The app checks for new data about every 30 minutes (not at night)."), color = TextSecondary, fontSize = TextSize.Caption)
                                Spacer(Modifier.height(6.dp))
                                ToggleRow(t("Morgen-Briefing", "Morning briefing"), t("Bereitschaft, HRV und Plan, sobald deine Daten für heute da sind", "Readiness, HRV and plan as soon as today's data is in"), ns.morning) { ns = ns.copy(morning = it) }
                                if (ns.morning) HourChips(t("Frühestens ab", "Not before"), listOf(5, 6, 7, 8, 9), ns.morningHour) { ns = ns.copy(morningHour = it) }
                                HorizontalDivider(color = Track, thickness = 0.5.dp)
                                ToggleRow(t("Neue Einheiten", "New sessions"), t("Wenn eine Einheit synchronisiert wurde", "When a session has synced"), ns.activities) { ns = ns.copy(activities = it) }
                                HorizontalDivider(color = Track, thickness = 0.5.dp)
                                ToggleRow(t("Erinnerung", "Reminder"), t("Wenn eine geplante Einheit noch offen ist", "When a planned session is still open"), ns.reminder) { ns = ns.copy(reminder = it) }
                                if (ns.reminder) HourChips(t("Um", "At"), listOf(16, 17, 18, 19, 20), ns.reminderHour) { ns = ns.copy(reminderHour = it) }
                                HorizontalDivider(color = Track, thickness = 0.5.dp)
                                ToggleRow(t("Frühwarnung", "Early warning"), t("Wenn HRV, Ruhepuls oder Schlaf deutlich auffällig sind", "When HRV, resting HR or sleep are clearly unusual"), ns.warning) { ns = ns.copy(warning = it) }
                                HorizontalDivider(color = Track, thickness = 0.5.dp)
                                ToggleRow(t("Pendel-Wetter", "Commute weather"), t("Abends das Wetter für deine Arbeitswege morgen", "In the evening: weather for tomorrow's commute"), ns.weather) { ns = ns.copy(weather = it) }
                                if (ns.weather) HourChips(t("Um", "At"), listOf(18, 19, 20, 21), ns.weatherHour) { ns = ns.copy(weatherHour = it) }
                                HorizontalDivider(color = Track, thickness = 0.5.dp)
                                ToggleRow(t("Schlafenszeit", "Bedtime"), t("Abends: wann ins Bett, damit es vor der ersten Einheit morgen reicht", "Evenings: when to go to bed so you sleep enough before tomorrow's first session"), ns.bedtime) { ns = ns.copy(bedtime = it) }
                                if (ns.bedtime) WakeChips(wk) { wk = it; onWake(it) }
                                HorizontalDivider(color = Track, thickness = 0.5.dp)
                                ToggleRow(t("Eiweiß-Erinnerung", "Protein reminder"), t("Abends, wenn noch mindestens 20 g fehlen – nur an Tagen mit Einträgen", "In the evening when at least 20 g are still missing – only on days with entries"), ns.protein) { ns = ns.copy(protein = it) }
                                if (ns.protein) HourChips(t("Um", "At"), listOf(18, 19, 20, 21), ns.proteinHour) { ns = ns.copy(proteinHour = it) }
                                ToggleRow(t("Befinden-Erinnerung", "How-you-feel reminder"), t("Um 20 Uhr, solange „Krank“, Schmerz oder „Müde“ offen ist und heute noch nicht eingetragen wurde", "At 8 pm while “Ill”, pain or “Tired” is open and not yet updated today"), ns.notes) { ns = ns.copy(notes = it) }
                                ToggleRow(t("Wochenrückblick", "Weekly recap"), t("Sonntagabend deine Woche als Story", "Sunday evening: your week as a story"), ns.recap) { ns = ns.copy(recap = it) }
                                ToggleRow(t("Wochen-Check", "Week check"), t("Sonntags ab 17 Uhr: Passt das Training der neuen Woche zu deinen Terminen?", "Sundays from 5 pm: does next week's training fit your appointments?"), ns.weekCheck) { ns = ns.copy(weekCheck = it) }
                                HorizontalDivider(color = Track, thickness = 0.5.dp)
                                ToggleRow(t("Meilensteine", "Milestones"), t("Neue Bestwerte, Countdown-Marken, längste Einheiten", "New bests, countdown marks, longest sessions"), ns.milestones) { ns = ns.copy(milestones = it) }
                                ToggleRow(t("Ruhezeit", "Quiet hours"), t("Keine Nachrichten in dieser Zeit – sie kommen danach", "No messages during this time – they arrive afterwards"), ns.quiet) { ns = ns.copy(quiet = it) }
                                if (ns.quiet) {
                                    HourChips(t("Von", "From"), listOf(19, 20, 21, 22), ns.quietFrom) { ns = ns.copy(quietFrom = it) }
                                    HourChips(t("Bis", "Until"), listOf(5, 6, 7, 8, 9), ns.quietTo) { ns = ns.copy(quietTo = it) }
                                }
                                val vacEnd = ns.vacationEnd()
                                ToggleRow(t("Urlaubsmodus", "Holiday mode"), t("Pausiert Erinnerungen, Warnungen, Pendel-Wetter, Schlafenszeit, Eiweiß- und Befinden-Erinnerung", "Pauses reminders, warnings, commute weather, bedtime, protein and how-you-feel reminders"), vacEnd != null) {
                                    ns = ns.copy(vacationUntil = if (it) java.time.LocalDate.now().plusDays(7).toString() else "")
                                }
                                if (vacEnd != null) Column(Modifier.padding(bottom = 10.dp)) {
                                    Text(t("Bis einschließlich ${prettyDate(vacEnd.toString())}", "Until ${prettyDate(vacEnd.toString())} inclusive"), color = TextSecondary, fontSize = TextSize.Caption)
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(7L to t("1 Woche", "1 week"), 14L to t("2 Wochen", "2 weeks"), 21L to t("3 Wochen", "3 weeks")).forEach { (d, l) ->
                                            val day = java.time.LocalDate.now().plusDays(d).toString()
                                            FilterChip(selected = ns.vacationUntil == day, onClick = { ns = ns.copy(vacationUntil = day) }, label = { Text(l) },
                                                colors = FilterChipDefaults.filterChipColors(containerColor = CardBg2, labelColor = TextSecondary, selectedContainerColor = TextPrimary, selectedLabelColor = OnText),
                                                border = null)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                NotifyStatus()
                                AppOutlinedButton(onClick = onTest, enabled = key.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                    Text(t("Test-Benachrichtigung senden", "Send test notification"), color = TextPrimary)
                                }
                            }
                        }
                        "season" -> {
                            DarkCard {
                                Text(t("Leer lassen, um die Angaben aus deinem athletedata-Profil zu übernehmen.", "Leave empty to use the details from your athletedata profile."), color = TextSecondary, fontSize = TextSize.Caption)
                                Spacer(Modifier.height(10.dp))
                                SeasonField(t("Zielrennen", "Goal race"), so.name, t("Name deines Hauptrennens", "Name of your main race")) { so = so.copy(name = it) }
                                SeasonField(t("Datum", "Date"), so.date, t("TT.MM.JJJJ", "DD.MM.YYYY"), KeyboardType.Number) { so = so.copy(date = it) }
                                SeasonField(t("Ziel-Fitness (CTL)", "Target fitness (CTL)"), so.targetCtl, t("z. B. 110", "e.g. 110"), KeyboardType.Number) { so = so.copy(targetCtl = it) }
                            }
                        }
                        "pool" -> {
                            PoolSettingsCard(poolDays, { poolDays = it }, onImportPool)
                        }
                        "fuel" -> {
                            DarkCard {
                                Caps(t("Meine Verpflegung", "My fueling"), info = Info.FUELING)
                                Spacer(Modifier.height(4.dp))
                                Text(t("Optional: Damit rechnet die App bei langen Einheiten aus, wie viele Portionen du brauchst.", "Optional: the app uses this to work out how many servings you need on long sessions."), color = TextSecondary, fontSize = TextSize.Caption)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.weight(2f)) { SeasonField(t("Kohlenhydrat-Produkt", "Carb product"), fu.carbName, t("z. B. Maltodextrin", "e.g. maltodextrin")) { fu = fu.copy(carbName = it) } }
                                    Box(Modifier.weight(1f)) { SeasonField(t("g pro Portion", "g per serving"), fu.carbG, t("z. B. 60", "e.g. 60"), KeyboardType.Number) { fu = fu.copy(carbG = it) } }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.weight(2f)) { SeasonField(t("Elektrolyt-Produkt", "Electrolyte product"), fu.saltName, t("z. B. Salztablette", "e.g. salt tablet")) { fu = fu.copy(saltName = it) } }
                                    Box(Modifier.weight(1f)) { SeasonField(t("mg Natrium", "mg sodium"), fu.saltMg, t("z. B. 300", "e.g. 300"), KeyboardType.Number) { fu = fu.copy(saltMg = it) } }
                                }
                                SeasonField(t("Natrium im Schweiß (mg/l)", "Sodium in sweat (mg/l)"), fu.sweatNa, t("nur mit Schweißtest-Labor, sonst leer", "only from a sweat lab test, else empty"), KeyboardType.Number) { fu = fu.copy(sweatNa = it) }
                            }
                        }
                        "privacy" -> {
                            run {
                                DarkCard {
                                    ToggleRow(t("App-Sperre", "App lock"), t("Beim Öffnen mit Fingerabdruck, Gesicht oder Geräte-PIN entsperren. Inhalte erscheinen dann auch nicht in der App-Übersicht.",
                                        "Unlock with fingerprint, face or device PIN when opening. Content is then also hidden in the recent-apps view."), lk) { lk = it; onLock(it) }
                                }
                            }
                        }
                        "backup" -> {
                            backup?.let { b -> BackupCard(b.export, b.restore, b.last, b.onExported); b.table() }
                        }
                        "widget" -> CountdownWidgetCard()
                        "support" -> SupportCard(health.athletedata.app.AppInfo.SUPPORT_URL)
                        "tracks" -> vmTracks?.let { TracksCard(it) }
                        "hidden" -> HiddenCard()
                        "feedback" -> FeedbackCard()
                        "about" -> AboutCard()
                    }

                    // Nur der Schlüssel braucht einen Knopf: Er soll erst gelten, wenn er vollständig ist
                    if (page == "connect") AppButton(
                        onClick = { onSave(key, ns) }, enabled = key.isNotBlank() && key.trim() != current,
                        shape = RoundedCornerShape(Corner.Card),
                        colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text(t("Verbinden", "Connect"), fontWeight = FontWeight.Bold, fontSize = TextSize.Headline) }
                    if (page in setOf("notify", "season", "pool", "fuel")) Text(t("Änderungen werden von selbst gespeichert.", "Changes are saved automatically."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(horizontal = 4.dp))
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** Hell, Dunkel und Automatisch als kleine Vorschau; die Farben stehen fest, damit alle drei immer echt aussehen. */
@Composable
private fun DesignTiles(mode: String, onPick: (String) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    listOf("auto" to t("Automatisch", "Automatic"), "light" to t("Hell", "Light"), "dark" to t("Dunkel", "Dark")).forEach { (code, label) ->
        val on = mode == code
        Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(code) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(Corner.Tile)).border(if (on) 2.dp else 1.dp, if (on) RecGreen else Track, RoundedCornerShape(Corner.Tile))) {
                val w = size.width; val h = size.height; val r = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                fun look(dark: Boolean) {
                    drawRect(Color(if (dark) 0xFF0E1014 else 0xFFF2F3F5)); val x = w * 0.13f
                    fun bar(y: Float, len: Float, tall: Float, c: Color) = drawRoundRect(c, androidx.compose.ui.geometry.Offset(x, h * y), androidx.compose.ui.geometry.Size(w * len, h * tall), r)
                    bar(0.14f, 0.42f, 0.09f, Color(if (dark) 0xFFF2F4F7 else 0xFF15181D)); bar(0.33f, 0.74f, 0.26f, Color(if (dark) 0xFF1C2027 else 0xFFFFFFFF)); bar(0.68f, 0.56f, 0.09f, Color(0xFF1FA866))
                }
                look(code == "dark")
                // Automatisch: schräg geteilt, eine Hälfte hell, eine dunkel
                if (code == "auto") drawContext.canvas.let { c -> c.save(); c.clipPath(androidx.compose.ui.graphics.Path().apply { moveTo(w * 0.62f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * 0.38f, h); close() }); look(true); c.restore() }
            }
            Text(label, color = if (on) TextPrimary else TextSecondary, fontSize = TextSize.Footnote, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
        }
    }
}

private fun pageTitle(page: String?): String = when (page) {
    "lang" -> t("Sprache", "Language"); "detail" -> t("Anzeige", "Display"); "design" -> t("Design", "Design"); "sources" -> t("Datenquellen", "Data sources")
    "connect" -> t("athletedata verbinden", "Connect athletedata"); "notify" -> t("Benachrichtigungen", "Notifications")
    "season" -> t("Saisonziel", "Season goal"); "pool" -> t("Schwimmbad-Zeiten", "Pool times"); "fuel" -> t("Meine Verpflegung", "My fueling")
    "privacy" -> t("App-Sperre", "App lock"); "backup" -> t("Sichern & übertragen", "Back up & transfer"); "widget" -> t("Countdown-Widget", "Countdown widget")
    "support" -> t("Entwickler unterstützen", "Support the developer"); "hidden" -> t("Ausgeblendete Einheiten", "Hidden sessions"); "tracks" -> t("Garmin-Export", "Garmin export")
    "feedback" -> t("Feedback", "Feedback"); "about" -> t("Über die App", "About the app"); else -> t("Einstellungen", "Settings")
}

/** Unterseiten für die Suche: Seite, Titel, Stichworte. Nur, was es in dieser Fassung gibt. */
internal fun settingsPages(): List<Triple<String, String, String>> = listOf(
    "lang" to "deutsch englisch english german sprache language", "design" to "hell dunkel dunkelmodus dark light mode farben material you theme aussehen",
    "detail" to "einfach ausführlich fachwerte abkürzungen np if ctl tsb simple detailed expert",
    "connect" to "key schlüssel api anmelden login konto account", "sources" to "garmin whoop withings strava quellen sources verbunden",
    "notify" to "nachrichten erinnerung briefing morgen urlaub push reminder holiday", "season" to "rennen ziel zielzeit race goal", "pool" to "schwimmen bad öffnungszeiten swim",
    "fuel" to "gel riegel kohlenhydrate getränk carbs drink", "privacy" to "fingerabdruck sperre datenschutz fingerprint lock privacy", "backup" to "sichern export wiederherstellen neues handy restore new phone",
    "widget" to "startbildschirm home screen", "tracks" to "garmin export strecken gps fit zip import alte routes", "hidden" to "ausblenden löschen einheit hide delete", "feedback" to "fehler melden idee bug report", "about" to "version update lizenz datenschutz changelog neu license privacy",
).map { (k, w) -> Triple(k, pageTitle(k), w) }

/** Gruppe in der Einstellungs-Übersicht: kleine Überschrift, darunter Zeilen in einer Karte. */
@Composable
private fun SettingsGroup(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column {
        Caps(title, Modifier.padding(start = 6.dp, bottom = 6.dp))
        Column(Modifier.fillMaxWidth().card(), content = content)
    }
}

/** Zeile der Übersicht: Symbol, Titel, aktueller Wert rechts, Pfeil. */
@Composable
private fun SettingsRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String?,
                        valueColor: androidx.compose.ui.graphics.Color = TextSecondary, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, TextSecondary, 32.dp)
        Spacer(Modifier.width(12.dp))
        Text(title, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f), maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (value != null) Text(value, color = valueColor, fontSize = TextSize.Footnote, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp).widthIn(max = 160.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary, modifier = Modifier.padding(start = 4.dp).size(20.dp))
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextSecondary, fontSize = TextSize.Caption)
        }
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        Switch(
            checked = checked, onCheckedChange = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onChange(it) },
            colors = SwitchDefaults.colors(checkedTrackColor = RecGreen, checkedThumbColor = Color.Black),
        )
    }
}

@Composable
private fun HourChips(label: String, hours: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(bottom = 10.dp)) {
        Text(label, color = TextSecondary, fontSize = TextSize.Caption)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            hours.forEach { h ->
                FilterChip(
                    selected = h == selected, onClick = { onSelect(h) }, label = { Text("$h:00") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CardBg2, labelColor = TextSecondary,
                        selectedContainerColor = TextPrimary, selectedLabelColor = OnText,
                    ),
                    border = null,
                )
            }
        }
    }
}

@Composable
private fun WakeChips(wake: java.time.LocalTime, onWake: (java.time.LocalTime) -> Unit) {
    Column(Modifier.padding(start = 4.dp, bottom = 6.dp)) {
        TimeChoice(t("Normale Weckzeit", "Usual wake-up time"), wake, onPick = onWake)
    }
}

@Composable
private fun SeasonField(label: String, value: String, hint: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, placeholder = { Text(hint, color = TextSecondary) },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = type),
        shape = RoundedCornerShape(Corner.Tile),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    )
}

@Composable
private fun AboutCard() {
    val ctx = LocalContext.current
    val version = remember {
        runCatching {
            val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "${p.versionName} (${if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()})"
        }.getOrDefault("–")
    }
    var showLicenses by remember { mutableStateOf(false) }
    DarkCard {
        Text("atmeo", color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold, fontFamily = NumberFont)
        Text("ATHLETE METRICS", color = TextSecondary, fontSize = TextSize.Label, letterSpacing = 2.sp)
        Text("Version $version", color = TextSecondary, fontSize = TextSize.Caption)
        // Nach Updates suchen (GitHub)
        val updates = remember { health.athletedata.app.AppUpdates.get(ctx) }
        val us by updates.state.collectAsState()
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { updates.clearResult() } }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when (val s = us) {
                health.athletedata.app.UpdateState.Checking -> t("Suche nach Updates …", "Checking for updates …")
                health.athletedata.app.UpdateState.UpToDate -> t("✓ Aktuell", "✓ Up to date")
                health.athletedata.app.UpdateState.Unavailable -> t("Keine Verbindung zu GitHub – später nochmal versuchen", "Can't reach GitHub – try again later")
                health.athletedata.app.UpdateState.NoRelease -> t("Keine Version auf GitHub gefunden", "No version found on GitHub")
                is health.athletedata.app.UpdateState.Available -> s.versionName?.let { t("Version $it verfügbar", "Version $it available") } ?: t("Update verfügbar", "Update available")
                is health.athletedata.app.UpdateState.Downloading -> t("Wird geladen … ${s.percent} %", "Downloading … ${s.percent} %")
                health.athletedata.app.UpdateState.Ready -> t("Update geladen", "Update downloaded")
                is health.athletedata.app.UpdateState.Install -> t("Version ${s.versionName} geladen", "Version ${s.versionName} downloaded")
                health.athletedata.app.UpdateState.Failed -> t("Laden fehlgeschlagen", "Download failed")
                is health.athletedata.app.UpdateState.Rejected -> if (s.notNewer) t("Datei auf GitHub ist nicht neuer – nicht installiert", "File on GitHub is not newer – not installed")
                    else t("Datei auf GitHub ist falsch signiert – nicht installiert", "File on GitHub is wrongly signed – not installed")
                else -> ""
            }, color = when (us) {
                health.athletedata.app.UpdateState.UpToDate -> RecGreen
                health.athletedata.app.UpdateState.Failed, is health.athletedata.app.UpdateState.Rejected -> RecRed
                is health.athletedata.app.UpdateState.Available, health.athletedata.app.UpdateState.Ready, is health.athletedata.app.UpdateState.Install -> TextPrimary
                else -> TextSecondary
            }, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
            // Direkt die passende Aktion statt eines Verweises auf den Hinweis unten
            val (label, action) = when (us) {
                is health.athletedata.app.UpdateState.Available -> t("Jetzt aktualisieren", "Update now") to { updates.start() }
                health.athletedata.app.UpdateState.Ready -> t("Neu starten", "Restart") to { updates.restart() }
                is health.athletedata.app.UpdateState.Install -> t("Installieren", "Install") to { updates.restart() }
                health.athletedata.app.UpdateState.Failed -> t("Nochmal", "Retry") to { updates.retry() }
                else -> t("Nach Updates suchen", "Check for updates") to { updates.check(manual = true) }
            }
            if (us !is health.athletedata.app.UpdateState.Downloading) {
                if (us is health.athletedata.app.UpdateState.Available || us == health.athletedata.app.UpdateState.Ready || us is health.athletedata.app.UpdateState.Install) {
                    AppButton(onClick = action, shape = RoundedCornerShape(Corner.Tile),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = androidx.compose.ui.graphics.Color(0xFF06140C))) {
                        Text(label, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold)
                    }
                } else androidx.compose.material3.TextButton(onClick = action, enabled = us != health.athletedata.app.UpdateState.Checking) {
                    Text(label, color = RecGreen, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        (us as? health.athletedata.app.UpdateState.Downloading)?.let { d ->
            androidx.compose.material3.LinearProgressIndicator(progress = { d.percent / 100f }, Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp),
                color = RecGreen, trackColor = Track, strokeCap = androidx.compose.ui.graphics.StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
        }
        Spacer(Modifier.height(10.dp))
        Text(health.athletedata.app.AppInfo.copyright, color = TextPrimary, fontSize = TextSize.Footnote)
        Spacer(Modifier.height(10.dp))
        Text(health.athletedata.app.AppInfo.DATA_NOTICE, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp)
        Spacer(Modifier.height(6.dp))
        Text(health.athletedata.app.AppInfo.DISCLAIMER, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp)
        var showPrivacy by remember { mutableStateOf(false) }
        TextButton(onClick = { showPrivacy = !showPrivacy }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(if (showPrivacy) t("Datenschutzerklärung ausblenden", "Hide privacy policy") else t("Datenschutzerklärung", "Privacy policy"), color = TextPrimary, fontSize = TextSize.Footnote)
        }
        if (showPrivacy) Text(health.athletedata.app.AppInfo.PRIVACY, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 17.sp)
        var crash by remember { mutableStateOf(health.athletedata.app.CrashLog.enabled(ctx)) }
        var last by remember { mutableStateOf(health.athletedata.app.CrashLog.last(ctx)) }
        ToggleRow(t("Absturzberichte", "Crash reports"), t("Bei einem Absturz den Fehler auf dem Handy speichern. Verschickt wird nichts automatisch – du entscheidest, ob du ihn teilst.",
            "Save the error on your phone if the app crashes. Nothing is sent automatically – you decide whether to share it."), crash) {
            crash = it; health.athletedata.app.CrashLog.setEnabled(ctx, it); if (!it) last = null
        }
        last?.let { report ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Ein Absturzbericht liegt vor.", "A crash report is available."), color = RecYellow, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
                TextButton(onClick = { health.athletedata.app.CrashLog.share(ctx, report) }) { Text(t("Teilen", "Share"), color = TextPrimary, fontSize = TextSize.Footnote) }
                TextButton(onClick = { health.athletedata.app.CrashLog.clear(ctx); last = null }) { Text(t("Löschen", "Delete"), color = TextSecondary, fontSize = TextSize.Footnote) }
            }
        }
        TextButton(onClick = { showLicenses = !showLicenses }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(if (showLicenses) t("Open-Source-Lizenzen ausblenden", "Hide open-source licences") else t("Open-Source-Lizenzen", "Open-source licences"), color = TextPrimary, fontSize = TextSize.Footnote)
        }
        if (showLicenses) {
            health.athletedata.app.AppInfo.licenses.forEach { (lib, lic) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(lib, color = TextPrimary, fontSize = TextSize.Caption, modifier = Modifier.weight(1f))
                    Text(lic, color = TextSecondary, fontSize = TextSize.Caption)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(t("Lizenztext: apache.org/licenses/LICENSE-2.0", "Licence text: apache.org/licenses/LICENSE-2.0"), color = TextSecondary, fontSize = TextSize.Label)
        }
    }
}

/** Hintergrundbild für das Countdown-Widget wählen oder entfernen. */
@Composable
private fun CountdownWidgetCard() {
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val file = remember { health.athletedata.app.widget.CountdownWidget.backgroundFile(ctx) }
    var version by remember { mutableStateOf(0) }
    val preview = remember(version) {
        runCatching { if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null }.getOrNull()
    }
    var status by remember { mutableStateOf<String?>(null) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                health.athletedata.app.widget.CountdownWidget.saveBackground(ctx, uri)
            }
            status = if (ok) t("Hintergrund gespeichert ✓", "Background saved ✓") else t("Bild konnte nicht geladen werden", "Image could not be loaded")
            version++
            health.athletedata.app.widget.CountdownWidget.refresh(ctx)
        }
    }
    DarkCard {
        Text(t("Eigenes Foto als Hintergrund, z. B. von deinem Zielrennen. Es wird leicht abgedunkelt, damit die Schrift lesbar bleibt.", "Your own photo as background, e.g. from your goal race. It is dimmed slightly so the text stays readable."),
            color = TextSecondary, fontSize = TextSize.Caption)
        if (preview != null) {
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.Image(
                preview, contentDescription = t("Widget-Hintergrund", "Widget background"),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(Corner.Card)),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppOutlinedButton(onClick = {
                picker.launch(androidx.activity.result.PickVisualMediaRequest(
                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text(if (preview != null) t("Anderes Bild", "Different image") else t("Bild wählen", "Choose image"), color = TextPrimary) }
            if (preview != null) TextButton(onClick = {
                health.athletedata.app.widget.CountdownWidget.removeBackground(ctx)
                version++; status = t("Standard-Hintergrund", "Default background")
                scope.launch { health.athletedata.app.widget.CountdownWidget.refresh(ctx) }
            }) { Text(t("Entfernen", "Remove"), color = RecRed) }
        }
        status?.let { Text(it, color = RecGreen, fontSize = TextSize.Caption) }
    }
}

/** Zeigt, ob Benachrichtigungen zuverlässig ankommen können, mit Knöpfen zu den passenden Android-Einstellungen. */
@Composable
fun NotifyStatus() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tick by remember { mutableStateOf(0) }
    // Nach der Rückkehr aus den Android-Einstellungen neu lesen
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val allowed = remember(tick) { health.athletedata.app.notify.Notifier.canPost(ctx) }
    val pm = ctx.getSystemService(android.os.PowerManager::class.java)
    val battery = remember(tick) { pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true }
    val exact = remember(tick) { health.athletedata.app.notify.Alarms.exactAllowed(ctx) }
    val last = remember(tick) { health.athletedata.app.appPrefs(ctx).getLong("n_last_run", 0L) }
    fun open(i: android.content.Intent) { runCatching { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caps(t("Status", "Status"))
        @Composable fun row(label: String, value: String, ok: Boolean) = Row(Modifier.fillMaxWidth()) {
            Text(label, color = TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            Text(value, color = if (ok) RecGreen else RecYellow, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
        }
        row(t("Berechtigung", "Permission"), if (allowed) t("✓ erlaubt", "✓ allowed") else t("nicht erlaubt", "not allowed"), allowed)
        val lastText = if (last == 0L) t("noch nie", "never") else {
            val dt = java.time.Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault())
            val day = when (dt.toLocalDate()) { java.time.LocalDate.now() -> t("heute", "today"); java.time.LocalDate.now().minusDays(1) -> t("gestern", "yesterday"); else -> "${dt.dayOfMonth}.${dt.monthValue}." }
            "$day ${dt.hour}:${"%02d".format(dt.minute)}"
        }
        row(t("Letzter Hintergrund-Check", "Last background check"), lastText, last > System.currentTimeMillis() - 3 * 3600_000)
        row(t("Akku-Optimierung", "Battery optimisation"), if (battery) t("✓ aus", "✓ off") else t("aktiv", "on"), battery)
        row(t("Pünktliche Wecker", "Exact alarms"), if (exact) t("✓ erlaubt", "✓ allowed") else t("nicht erlaubt", "not allowed"), exact)
        if (!allowed && android.os.Build.VERSION.SDK_INT >= 26) StatusButton(t("Benachrichtigungen erlauben", "Allow notifications")) {
            open(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
        if (!battery) {
            Text(t("Android hält atmeo im Ruhezustand zurück, deshalb kommen Nachrichten manchmal erst beim Öffnen der App. Nimm atmeo von der Akku-Optimierung aus („Nicht optimieren“ bzw. „Nicht eingeschränkt“).",
                "Android holds atmeo back while the phone is idle, so messages sometimes only arrive when you open the app. Exclude atmeo from battery optimisation (“Don't optimise” or “Unrestricted”)."),
                color = TextSecondary, fontSize = TextSize.Caption)
            StatusButton(t("Akku-Einstellung öffnen", "Open battery setting")) { open(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        if (!exact && android.os.Build.VERSION.SDK_INT >= 31) {
            Text(t("Mit pünktlichen Weckern kommen Briefing und Erinnerungen auf die Minute.", "With exact alarms, briefing and reminders arrive on the minute."), color = TextSecondary, fontSize = TextSize.Caption)
            StatusButton(t("Pünktliche Wecker erlauben", "Allow exact alarms")) {
                open(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${ctx.packageName}")))
            }
        }
    }
}

@Composable
private fun StatusButton(label: String, onClick: () -> Unit) {
    Text(label, color = OnText, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(TextPrimary).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp))
}

/** Sichern & übertragen: eigene Eingaben als Datei exportieren und auf einem neuen Handy importieren (ohne API-Key). */
@Composable
fun BackupCard(onExport: () -> String, onRestore: (org.json.JSONObject) -> Int, lastExport: Long, onExported: () -> Unit) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Pair<org.json.JSONObject, List<String>>?>(null) }
    val save = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        msg = runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(onExport().toByteArray()) }
            onExported(); t("✓ Gesichert", "✓ Saved")
        }.getOrElse { t("Sichern fehlgeschlagen", "Saving failed") }
    }
    val open = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { s ->
                val bytes = s.readNBytesCompat(health.athletedata.app.Backup.MAX_BYTES + 1)
                require(bytes.size <= health.athletedata.app.Backup.MAX_BYTES) { "zu groß" }
                String(bytes)
            }
            val json = org.json.JSONObject(text)
            val sum = health.athletedata.app.Backup.summary(json)
            if (sum == null) msg = t("Das ist keine atmeo-Sicherung.", "This is not an atmeo backup.") else pending = json to sum
        }.onFailure { msg = t("Datei konnte nicht gelesen werden.", "Could not read the file.") }
    }
    DarkCard {
        Text(t("Deine eigenen Eingaben als Datei – für ein neues Handy oder als Sicherung. Der API-Key ist aus Sicherheitsgründen nicht enthalten.",
            "Your own entries as a file – for a new phone or as a backup. The API key is not included for security."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Exportieren", "Export"), color = OnText, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(TextPrimary).clickable { save.launch("atmeo-sicherung-${java.time.LocalDate.now()}.json") }.padding(horizontal = 14.dp, vertical = 8.dp))
            Text(t("Importieren", "Import"), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).clickable { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
        Text(msg ?: (if (lastExport > 0) t("Zuletzt gesichert: ", "Last backup: ") + java.time.Instant.ofEpochMilli(lastExport).atZone(java.time.ZoneId.systemDefault()).toLocalDate().let { "${it.dayOfMonth}.${it.monthValue}.${it.year}" }
            else t("Noch nie gesichert", "Never backed up")), color = if (msg?.startsWith("✓") == true) RecGreen else TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 8.dp))
    }
    pending?.let { (json, sum) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(t("Sicherung importieren?", "Import backup?")) },
            text = { Text(t("Enthält: ", "Contains: ") + sum.joinToString(", ") + t(".\n\nGleiche Einstellungen auf diesem Handy werden ersetzt. Danach startet atmeo neu.", ".\n\nMatching settings on this phone are replaced. atmeo restarts afterwards.")) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = {
                onRestore(json); pending = null
                // Neu starten, damit alle Bereiche die übernommenen Werte lesen
                ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let { i ->
                    ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    Runtime.getRuntime().exit(0)
                }
            }) { Text(t("Importieren", "Import"), color = RecGreen) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pending = null }) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) } },
            containerColor = CardBg, titleContentColor = TextPrimary, textContentColor = TextSecondary,
        )
    }
}

/** Aktionen der Sicherungs-Karte. */
class BackupUi(val export: () -> String, val restore: (org.json.JSONObject) -> Int, val last: Long, val onExported: () -> Unit, /** Einheiten als Tabelle. */ val table: @Composable () -> Unit = {})

/** Problem melden oder Idee schicken – per Mail mit Version und Gerät. */
@Composable
internal fun HiddenCard() {
    val ctx = LocalContext.current
    val hidden by health.athletedata.app.Hidden.entries.collectAsState()
    if (hidden.isEmpty()) return
    DarkCard {
        Text(t("Nur in atmeo ausgeblendet. Bei athletedata zählen sie weiter.", "Only hidden in atmeo. They still count at athletedata."),
            color = TextSecondary, fontSize = TextSize.Caption)
        hidden.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.name.ifBlank { t("Einheit", "Session") }, color = TextPrimary, fontSize = TextSize.Body)
                    e.date?.let { Text(prettyDate(it), color = TextSecondary, fontSize = TextSize.Caption) }
                }
                androidx.compose.material3.TextButton(onClick = { health.athletedata.app.Hidden.show(health.athletedata.app.appPrefs(ctx), e) }) {
                    Text(t("Wieder zeigen", "Show again"), color = RecGreen, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun FeedbackCard() {
    val ctx = LocalContext.current
    DarkCard {
        Text(t("Etwas klappt nicht oder du hast eine Idee? Schreib mir – App-Version und Gerät sind schon eingetragen, Gesundheitsdaten nicht.",
            "Something not working or got an idea? Write to me – app version and device are filled in, no health data."),
            color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(health.athletedata.app.Feedback.Kind.BUG, t("Problem melden", "Report a problem"), Sym.Bug),
                Triple(health.athletedata.app.Feedback.Kind.IDEA, t("Idee senden", "Send an idea"), Sym.Idea)).forEach { (k, label, icon) ->
                AppOutlinedButton(
                    onClick = {
                        if (!health.athletedata.app.Feedback.send(ctx, k)) android.widget.Toast.makeText(ctx,
                            t("Keine Mail-App gefunden – schreib an ${health.athletedata.app.Feedback.EMAIL}", "No mail app found – write to ${health.athletedata.app.Feedback.EMAIL}"),
                            android.widget.Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(Corner.Tile),
                ) { Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(label, color = TextPrimary, fontSize = TextSize.Body, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Freiwillige Unterstützung (nur GitHub-Version): öffnet die Unterstützer-Seite im Browser. */
@Composable
internal fun SupportCard(url: String) {
    val ctx = LocalContext.current
    DarkCard {
        IconLine(Sym.Coffee, t("Gefällt dir atmeo?", "Enjoying atmeo?"), TextPrimary, fontSize = TextSize.Headline, iconColor = RecGreen, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(t("atmeo ist kostenlos – ohne Werbung, ohne Tracking, ohne Abo. Wenn dir die App hilft, kannst du die Weiterentwicklung mit einem Kaffee unterstützen. Freiwillig, einmalig, ohne Gegenleistung.",
            "atmeo is free – no ads, no tracking, no subscription. If the app helps you, you can support its development with a coffee. Voluntary, one-off, nothing in return."),
            color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
        Spacer(Modifier.height(12.dp))
        AppButton(
            onClick = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(Corner.Tile),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RecGreen, contentColor = androidx.compose.ui.graphics.Color(0xFF06140C)),
        ) { Text(t("Einen Kaffee spendieren", "Buy me a coffee"), fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(6.dp))
        Text(t("Öffnet ${android.net.Uri.parse(url).host ?: url} im Browser · PayPal oder Karte", "Opens ${android.net.Uri.parse(url).host ?: url} in your browser · PayPal or card"),
            color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}
