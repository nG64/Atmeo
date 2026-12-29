package health.athletedata.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Inbox
import health.athletedata.app.MainActivity
import health.athletedata.app.t
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Glocke mit Punkt, wenn etwas Ungelesenes da ist. */
@Composable
fun InboxBell(unread: Int, onClick: () -> Unit) {
    val label = if (unread == 0) t("Mitteilungen", "Notifications") else t("Mitteilungen, $unread neu", "Notifications, $unread new")
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick).clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { onClick(); true } },
        contentAlignment = Alignment.Center) {
        Icon(Sym.Bell, null, tint = TextPrimary, modifier = Modifier.size(24.dp))
        if (unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 11.dp, end = 11.dp).size(9.dp).clip(CircleShape).background(Accent))
    }
}

/** Führt dorthin, wohin auch die Benachrichtigung führt. */
private fun openTarget(vm: AppViewModel, ctx: Context, open: String) {
    fun go(tab: Int, also: () -> Unit = {}) { vm.closeExtras(); vm.tabNav.value = tab; also() }
    when {
        open.startsWith("x:") -> { vm.closeExtras(); vm.openExtra(open.removePrefix("x:")) }
        open == "sleep" -> go(3)
        open == "plan" -> go(1)
        open == "weekcheck" -> go(1) { vm.weekCheckOpen.value = true }
        open == "listen" -> go(0) { vm.listenNow.value = true }
        open == "season" -> go(0)
        open == "food" -> go(2) { vm.foodOpen.value = true }
        open == "nutrition" -> go(2)
        open == "progress" -> go(4)
        open.startsWith("activity:") -> go(0) { vm.todayNav.value = open.removePrefix("activity:") + "|" }
        open.startsWith("plansession:") -> go(0) { vm.todayNav.value = "plan:" + open.removePrefix("plansession:") }
        // Rückblick, Film, Teilen: wie beim Tippen auf die Benachrichtigung selbst
        else -> {
            vm.closeExtras()
            runCatching { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN, open)) }
        }
    }
}

@Composable
fun InboxScreen(vm: AppViewModel, onBack: () -> Unit) {
    val kit = vm.everydayKit; val ctx = LocalContext.current
    val list by kit.inbox.collectAsState()
    DisposableEffect(Unit) { onDispose { kit.markRead() } }
    ExtraFrame(t("Mitteilungen", "Notifications"), onBack) {
        InboxContent(list, LocalDate.now(), onOpen = { openTarget(vm, ctx, it) }, onClear = kit::clearInbox)
    }
}

@Composable
fun InboxContent(list: List<Inbox.Entry>, today: LocalDate, onOpen: (String) -> Unit = {}, onClear: () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var ask by rememberSaveable { mutableStateOf(false) }
    SegmentedTabs(listOf(t("Alle", "All"), "Training", t("Körper", "Body")), tab, { tab = it }, Modifier.fillMaxWidth())
    val shown = list.filter { tab == 0 || it.body == (tab == 2) }
    if (shown.isEmpty()) DarkCard { EvText(t("Noch keine Mitteilungen. Hier sammelt sich, was die App dir geschickt hat.", "No notifications yet. What the app sends you is collected here.")) }
    val names = listOf(t("Heute", "Today"), t("Gestern", "Yesterday"), t("Diese Woche", "This week"), t("Älter", "Older"))
    shown.groupBy { Inbox.group(it.at, today) }.toSortedMap().forEach { (g, entries) ->
        Caps(names[g])
        DarkCard(padding = 14.dp) { entries.forEach { e -> Message(e, g, onOpen) } }
    }
    if (list.isNotEmpty()) {
        AppOutlinedButton(onClick = { ask = true }, modifier = Modifier.fillMaxWidth()) { Text(t("Alle löschen", "Delete all")) }
        EvText(t("Was du hier siehst, stellst du unter Einstellungen → Benachrichtigungen ein.", "Choose what shows up here under Settings → Notifications."))
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = CardBg,
        title = { Text(t("Alle Mitteilungen löschen?", "Delete all notifications?"), color = TextPrimary) },
        text = { EvText(t("Die Liste auf diesem Handy wird geleert.", "The list on this phone will be cleared.")) },
        confirmButton = { TextButton(onClick = { onClear(); ask = false }) { Text(t("Löschen", "Delete"), color = RecRed) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) } })
}

@Composable
private fun Message(e: Inbox.Entry, group: Int, onOpen: (String) -> Unit) {
    val (icon, color) = when {
        e.open == "sleep" || e.channel == "morning" -> Icons.Filled.Bedtime to SleepPurple
        e.open == "food" || e.open == "nutrition" -> Icons.Filled.Restaurant to Area.NUTRITION.color
        e.channel == "highlights" -> Icons.Filled.EmojiEvents to RecGreen
        e.channel == "activities" -> Icons.Filled.DirectionsRun to LoadBlue
        e.channel == "reminders" -> Icons.Filled.CalendarToday to LoadBlue
        else -> Icons.Filled.Info to TextSecondary
    }
    val at = Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault())
    val time = if (group <= 1) "%02d:%02d".format(at.hour, at.minute) else if (group == 2) shortWeekday(at.toLocalDate().toString()) else dayMonth(at.toLocalDate().toString())
    val open = e.open
    Row(Modifier.fillMaxWidth().then(if (open != null) Modifier.clickable(role = Role.Button) { onOpen(open) } else Modifier).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, color); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, color = TextPrimary, fontSize = TextSize.Body, lineHeight = 19.sp)
            Text(e.text, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
            Text(time, color = TextSecondary, fontSize = TextSize.Caption)
            Spacer(Modifier.height(6.dp))
            val new = t("neu", "new")
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (e.read) androidx.compose.ui.graphics.Color.Transparent else Accent)
                .then(if (e.read) Modifier else Modifier.clearAndSetSemantics { contentDescription = new }))
        }
    }
}
