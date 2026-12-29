package health.athletedata.app.ui

import android.content.Intent
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.Shopping
import health.athletedata.app.t
import java.time.LocalDate

@Composable
fun ShoppingScreen(vm: AppViewModel, onBack: () -> Unit) {
    val kit = vm.everydayKit; val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.loadPlan(); vm.loadNutrition(); kit.refreshShopping() }
    val plan by vm.plan.collectAsState(); val products by vm.products.collectAsState(); val often by vm.frequentFood.collectAsState()
    val done by kit.done.collectAsState(); val own by kit.own.collectAsState(); val today = LocalDate.now()
    val sessions = (plan as? Load.Ok)?.value?.sessions
    val list = remember(sessions, products, often, own, today) { Shopping.build(sessions.orEmpty(), today, products, often.map { it.food.name }, own) }
    ExtraFrame(t("Einkaufsliste", "Shopping list"), onBack) {
        ShoppingContent(list, done,
            planNote = when {
                sessions != null -> null
                plan is Load.Error -> t("Der Plan ließ sich nicht laden. Deine eigenen Einträge bleiben nutzbar.", "Couldn't load your plan. Your own items still work.")
                else -> t("Lade deinen Plan …", "Loading your plan …")
            },
            onToggle = kit::toggle, onAdd = kit::addOwn, onRemove = kit::removeOwn,
            onShare = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Shopping.text(list, done))
                runCatching { ctx.startActivity(Intent.createChooser(send, t("Liste teilen", "Share list"))) }
            })
    }
}

@Composable
fun ShoppingContent(list: Shopping.List7, done: Set<String>, planNote: String? = null, onToggle: (String) -> Unit = {}, onAdd: (String) -> Unit = {}, onRemove: (String) -> Unit = {}, onShare: () -> Unit = {}) {
    var text by rememberSaveable { mutableStateOf("") }
    DarkCard {
        Text(t("Für die nächsten 7 Tage", "For the next 7 days"), color = TextPrimary, fontSize = TextSize.Headline)
        Spacer(Modifier.height(4.dp))
        val n = list.sessions.size
        EvText(planNote ?: when (n) {
            0 -> t("Keine lange Einheit geplant (ab 90 Minuten, Läufe ab 75).", "No long session planned (90 minutes or more, runs from 75).")
            1 -> t("Berechnet aus 1 langen Einheit.", "Based on 1 long session.")
            else -> t("Berechnet aus $n langen Einheiten.", "Based on $n long sessions.")
        })
    }
    if (list.fuel.isNotEmpty()) DarkCard {
        Caps(t("Fürs Training", "For training")); Spacer(Modifier.height(4.dp))
        list.fuel.forEach { Tick(it, it.id in done, onToggle, onRemove) }
    }
    DarkCard {
        Caps(t("Für die Küche", "For the kitchen")); Spacer(Modifier.height(4.dp))
        list.kitchen.forEach { Tick(it, it.id in done, onToggle, onRemove) }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            EvField(text, { text = it.take(40) }, t("Eigener Eintrag", "Own item"), Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            AppOutlinedButton(onClick = { onAdd(text); text = "" }, enabled = text.isNotBlank()) { Text(t("Dazu", "Add")) }
        }
    }
    if (list.items.isNotEmpty()) DarkCard {
        val open = list.items.count { it.id !in done }
        MetricRow({ m -> Metric(t("Kohlenhydrate unterwegs", "Carbs on the go"), "${list.carbs} g", m) },
            { m -> Metric(t("Offen", "Open"), t("$open von ${list.items.size}", "$open of ${list.items.size}"), m) })
        Spacer(Modifier.height(12.dp))
        AppButton(onClick = onShare, modifier = Modifier.fillMaxWidth(), enabled = open > 0) { Text(t("Liste teilen", "Share list")) }
    }
}

@Composable
private fun Tick(item: Shopping.Item, on: Boolean, onToggle: (String) -> Unit, onRemove: (String) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox) { onToggle(item.id) }.alpha(if (on) 0.6f else 1f).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (on) Icon(Icons.Filled.CheckCircle, null, tint = Accent, modifier = Modifier.size(22.dp))
            else Box(Modifier.padding(2.dp).size(18.dp).border(1.5.dp, TextSecondary, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, color = TextPrimary, fontSize = TextSize.Body)
                if (item.note.isNotBlank()) Text(item.note, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp)
            }
            if (item.amount.isNotBlank()) Text(item.amount, color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont, modifier = Modifier.padding(start = 10.dp))
        }
        if (item.own) EvIcon(Icons.Filled.Close, t("${item.title} löschen", "Delete ${item.title}"), TextSecondary) { onRemove(item.title) }
    }
