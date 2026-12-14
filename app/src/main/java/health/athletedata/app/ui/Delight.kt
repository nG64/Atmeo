package health.athletedata.app.ui

import androidx.compose.foundation.verticalScroll
import health.athletedata.app.t
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Greeting
import health.athletedata.app.Load
import health.athletedata.app.Milestone
import health.athletedata.app.RecapPage
import health.athletedata.app.Share
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

private val weekdays get() = if (health.athletedata.app.I18n.en) listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    else listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
private val months get() = if (health.athletedata.app.I18n.en) listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    else listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")

/** „Guten Morgen, Alex“ + Datum + ein Satz zum Tag. */
@Composable
fun GreetingHeader(
    name: String?, now: Greeting.Now?, plan: JSONObject?,
    today: LocalDate = LocalDate.now(), hour: Int = LocalTime.now().hour,
) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp)) {
        Text(
            (if (health.athletedata.app.I18n.en) "${weekdays[today.dayOfWeek.value - 1]}, ${today.dayOfMonth} ${months[today.monthValue - 1]}"
            else "${weekdays[today.dayOfWeek.value - 1]}, ${today.dayOfMonth}. ${months[today.monthValue - 1]}").uppercase(),
            color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp,
        )
        Text(
            Greeting.salutation(hour) + (name?.let { ", $it" } ?: ""),
            color = TextPrimary, fontSize = 30.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold,
        )
        Text(Greeting.sentence(plan, today, now, hour), color = TextSecondary, fontSize = 14.sp)
    }
}

/** Kleine Erfolge: neue Bestwerte, Countdown-Marken, längste Einheiten, Plan-Treue. */
@Composable
fun MilestonesCard(list: List<Milestone>) {
    if (list.isEmpty()) return
    DarkCard(padding = 14.dp) {
        Caps(t("Meilensteine", "Milestones"), info = Info.MILESTONES)
        list.take(3).forEach { m ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(CardBg2), contentAlignment = Alignment.Center) {
                    Text(m.emoji, fontSize = 20.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(m.text, color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

/** Hinweis auf den Wochenrückblick (Sonntag ab 17 Uhr und Montag). */
@Composable
fun RecapTeaser(
    title: String = t("Dein Wochenrückblick ist da", "Your weekly recap is here"),
    sub: String = t("Wischen, staunen, teilen", "Swipe, enjoy, share"),
    onOpen: () -> Unit,
    emoji: String = "📊",
) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(if (ThemeState.light) listOf(Color(0xFFD5F2E3), Color(0xFFDCE7F6)) else listOf(Color(0xFF0F5132), Color(0xFF16324F))))
            .clickable(onClick = onOpen).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = TextPrimary.copy(alpha = 0.7f), fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextPrimary)
        }
    }
}

fun recapVisible(now: java.time.LocalDateTime = java.time.LocalDateTime.now()) =
    (now.dayOfWeek == java.time.DayOfWeek.SUNDAY && now.hour >= 17) || now.dayOfWeek == java.time.DayOfWeek.MONDAY

/** Wochenrückblick als wischbare Story. */
@Composable
fun RecapScreen(vm: AppViewModel, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { vm.loadRecap() }
    val state by vm.recap.collectAsState()
    Column(Modifier.fillMaxSize()) {
        LoadContent(state, Modifier.weight(1f), onRetry = { vm.loadRecap(force = true) }) { r ->
            RecapStory(r.pages, onClose, week = r.week)
        }
        if (state !is Load.Ok) {
            Row(Modifier.padding(8.dp)) { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) } }
        }
    }
}

/** Jahresrückblick als Story; teilen als einzelne Karte oder als Jahreskarte in drei Stilen. */
@Composable
fun YearRecapScreen(vm: AppViewModel, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { vm.loadYearRecap() }
    val state by vm.yearRecap.collectAsState()
    Column(Modifier.fillMaxSize()) {
        LoadContent(state, Modifier.weight(1f), onRetry = { vm.loadYearRecap(force = true) }) { pages ->
            RecapStory(pages, onClose, title = t("Jahresrückblick ${health.athletedata.app.YearRecap.year(java.time.LocalDate.now())}", "Year in review ${health.athletedata.app.YearRecap.year(java.time.LocalDate.now())}"),
                year = vm.yearShare.collectAsState().value)
        }
        if (state !is Load.Ok) {
            Row(Modifier.padding(8.dp)) { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) } }
        }
    }
}

@Composable
fun RecapStory(pages: List<RecapPage>, onClose: () -> Unit = {}, startPage: Int = 0, week: health.athletedata.app.WeekShare? = null, title: String = t("Wochenrückblick", "Weekly recap"),
               year: health.athletedata.app.YearShare? = null) {
    var choose by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val pager = rememberPagerState(startPage) { pages.size }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val ctx = LocalContext.current
    LaunchedEffect(pager.currentPage) { if (pager.currentPage > 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Fortschritts-Striche wie bei Stories
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            pages.indices.forEach { i ->
                val f by animateFloatAsState(if (i <= pager.currentPage) 1f else 0f, tween(if (Motion.enabled) 300 else 0), label = "bar")
                Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Track)) {
                    Box(Modifier.fillMaxWidth(f).height(3.dp).background(TextPrimary))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(title, Modifier.weight(1f))
            IconButton(onClick = { choose = true }) { Icon(Icons.Filled.Share, t("Teilen", "Share"), tint = TextPrimary) }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Schließen", "Close"), tint = TextPrimary) }
        }
        if (choose) ShareChooser(pages[pager.currentPage], week, year) { choose = false }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
            RecapPageView(pages[i], Modifier.clickable {
                scope.launch { if (i < pages.size - 1) pager.animateScrollToPage(i + 1) else onClose() }
            })
        }
        Text(
            if (pager.currentPage < pages.size - 1) t("Tippen oder wischen für mehr", "Tap or swipe for more") else t("Tippen zum Schließen", "Tap to close"),
            color = TextSecondary, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun RecapPageView(p: RecapPage, modifier: Modifier = Modifier) {
    val accent = Color(p.color)
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), CardBg, CardBg)))
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(p.kicker.uppercase(), color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedNumber(p.big, TextPrimary, 110.sp)
            Spacer(Modifier.width(10.dp))
            Text(p.unit, color = accent, fontSize = 30.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 20.dp))
        }
        Text(p.text, color = TextPrimary, fontSize = 18.sp)
        if (p.lines.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            p.lines.forEach { (l, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(l, color = TextSecondary, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(v, color = TextPrimary, fontSize = 18.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Auswahl beim Teilen: die gerade sichtbare Karte oder die ganze Woche in einem von drei Stilen – mit Vorschau. */
@Composable
fun ShareChooser(page: RecapPage, week: health.athletedata.app.WeekShare?, year: health.athletedata.app.YearShare? = null, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    data class Option(val title: String, val sub: String, val transparent: Boolean = false, val style: health.athletedata.app.OverlayStyle? = null, val render: (android.content.Context) -> android.graphics.Bitmap)
    val options = buildList {
        add(Option(t("Diese Karte", "This card"), page.kicker) { Share.page(it, page, week) })
        if (week != null) health.athletedata.app.WeekStyle.entries.forEach { st ->
            add(Option(t("Woche · ${st.title}", "Week · ${st.title}"), when (st) {
                health.athletedata.app.WeekStyle.DASHBOARD -> t("Tage, Sportarten, Plan", "Days, sports, plan")
                health.athletedata.app.WeekStyle.POSTER -> t("Groß und plakativ", "Big and bold")
                health.athletedata.app.WeekStyle.COMPACT -> t("Sechs Kennzahlen", "Six key figures")
            }) { Share.week(it, week, st) })
        }
        if (week != null) listOf(health.athletedata.app.OverlayStyle.STACK, health.athletedata.app.OverlayStyle.STICKER).forEach { st ->
            add(Option(t("Woche · ${st.title}", "Week · ${st.title}"), t("Mit Foto oder durchsichtig", "With a photo or transparent"), transparent = true, style = st) {
                Share.overlay(it, health.athletedata.app.OverlayData.of(week), st)
            })
        }
        if (year != null) health.athletedata.app.WeekStyle.entries.forEach { st ->
            add(Option(t("Jahr · ${st.title}", "Year · ${st.title}"), when (st) {
                health.athletedata.app.WeekStyle.DASHBOARD -> t("Monate, Sportarten, Highlights", "Months, sports, highlights")
                health.athletedata.app.WeekStyle.POSTER -> t("Groß und plakativ", "Big and bold")
                health.athletedata.app.WeekStyle.COMPACT -> t("Sechs Kennzahlen", "Six key figures")
            }) { Share.year(it, year, st) })
        }
    }
    var chosen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Option?>(null) }
    if (chosen != null && week != null) {
        ShareStudioDialog(androidx.compose.runtime.remember(week) { weekShareContent(week) }, chosen!!.style, onDismiss = { chosen = null; onDismiss() })
        return
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(CardBg).padding(18.dp)
            .then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))) {
            Text(t("Was möchtest du teilen?", "What would you like to share?"), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            options.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { o ->
                        val preview = androidx.compose.runtime.remember(o.title) { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
                        androidx.compose.runtime.LaunchedEffect(o.title) {
                            val img = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                runCatching {
                                    val full = o.render(ctx)
                                    android.graphics.Bitmap.createScaledBitmap(full, 270, full.height * 270 / full.width, true).also { full.recycle() }.let {
                                        it.asImageBitmap()
                                    }
                                }.getOrNull()
                            }
                            preview.value = img
                        }
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (o.transparent) chosen = o
                                else { runCatching { Share.share(ctx, o.render(ctx)) }; onDismiss() }
                            }.padding(4.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(14.dp)).background(CardBg2)
                                .then(if (o.transparent) Modifier.checker() else Modifier), contentAlignment = Alignment.Center) {
                                preview.value?.let { androidx.compose.foundation.Image(it, o.title, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
                                    ?: LoadingBar(Modifier.fillMaxWidth(0.4f))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(o.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(o.sub, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
            }
            androidx.compose.material3.TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) }
        }
    }
}

/** Inhalt des Teilen-Studios für eine Woche. */
fun weekShareContent(w: health.athletedata.app.WeekShare): ShareContent {
    val base = health.athletedata.app.OverlayData.of(w)
    val stats = buildList {
        add(t("Einheiten", "Sessions") to w.sessions.toString())
        if (w.highlightLabel != null && w.highlightKm != null)
            add(w.highlightLabel to (if (w.highlightSport == "swim") health.athletedata.app.Units.meters(w.highlightKm) else "${w.highlightKm.fmt(1).removeSuffix(",0").removeSuffix(".0")} km"))
        w.planPct?.let { add(t("Plan erfüllt", "Plan done") to "$it %") }
        w.sports.take(4).forEach { (k, h) -> add((Share.sportNames[k] ?: k) to Share.hm(h * 60) + " h") }
        w.ctl?.let { add(t("Fitness", "Fitness") to it.fmt()) }
    }.distinctBy { it.first }
    return ShareContent(
        key = "week", dialogTitle = t("Woche teilen", "Share week"), title = null, stats = stats, cardStats = 3,
        card = { c, _ -> Share.week(c, w, health.athletedata.app.WeekStyle.DASHBOARD) },
        overlay = { sel -> base.copy(stats = sel.stats) },
        caption = { health.athletedata.app.ShareStudio.captionWeek(w) },
    )
}

