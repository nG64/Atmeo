package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Gear
import health.athletedata.app.ShareReport
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import java.time.LocalDate

private fun icon(k: Gear.Kind) = when (k) { Gear.Kind.SHOE -> Sym.Run; Gear.Kind.CHAIN -> Icons.Filled.Link; Gear.Kind.BIKE -> Sym.Ride }
private fun tint(u: Gear.Use) = if (u.item.until != null) TextSecondary else if (u.over) RecRed else if (u.due) RecYellow else RecGreen

@Composable
fun GearScreen(vm: AppViewModel) {
    val items by Gear.items.collectAsState(); val st by vm.gear.collectAsState(); val ctx = LocalContext.current
    LaunchedEffect(items) { vm.loadGear() }
    val use = remember(items, st.trips) { Gear.use(items, st.trips, LocalDate.now()) }
    GearContent(use, st.from == null && st.trips.isEmpty() && st.error == null && items.isNotEmpty(), st.error, onSave = { Gear.save(appPrefs(ctx), it) }, onRemove = { Gear.remove(appPrefs(ctx), it) })
}

/** Teile, die bald fällig sind, für „Heute“. Ohne Material wird nichts geladen. */
@Composable
internal fun gearDue(vm: AppViewModel): List<Gear.Use> {
    val items by Gear.items.collectAsState(); val st by vm.gear.collectAsState()
    LaunchedEffect(items) { if (items.isNotEmpty()) vm.loadGear() }
    return remember(items, st.trips) { if (st.trips.isEmpty()) emptyList() else Gear.use(items, st.trips, LocalDate.now()).filter { it.due } }
}

@Composable
internal fun GearHint(u: Gear.Use, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(CardBg).let { m -> onClick?.let { m.clickable(onClick = it) } ?: m }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon(u.item.kind), null, tint = tint(u), modifier = Modifier.size(20.dp))
        Text(Gear.hint(u), color = TextPrimary, fontSize = TextSize.Body, lineHeight = 19.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
    }
}

@Composable
fun GearContent(use: List<Gear.Use>, loading: Boolean = false, error: String? = null, editing: Boolean = false, onSave: (Gear.Item) -> Unit = {}, onRemove: (String) -> Unit = {}) {
    var adding by remember { mutableStateOf(editing) }; var edit by remember { mutableStateOf<Gear.Use?>(null) }
    if (adding) GearDialog(null, onDismiss = { adding = false }, onSave = onSave, onRemove = {})
    edit?.let { GearDialog(it, onDismiss = { edit = null }, onSave = onSave, onRemove = onRemove) }
    Scroll {
        DarkCard {
            Caps(t("Material", "Gear"), info = Info.GEAR); Spacer(Modifier.height(6.dp))
            Text(t("atmeo zählt mit und erinnert dich auf „Heute“, bevor Schuhe, Kette oder Wartung fällig sind.", "atmeo keeps count and reminds you on Today before shoes, chain or service are due."), color = TextSecondary, fontSize = TextSize.Footnote, lineHeight = 18.sp)
            Spacer(Modifier.height(12.dp))
            AppOutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Add, null, tint = TextPrimary, modifier = Modifier.size(18.dp)); Text(t("Schuhe, Kette oder Rad hinzufügen", "Add shoes, chain or bike"), color = TextPrimary, modifier = Modifier.padding(start = 8.dp)) }
        }
        LocalVm.current?.let { RideGearSlot(it) }
        if (loading) LoadingBar(Modifier.fillMaxWidth())
        error?.let { Text(it, color = RecYellow, fontSize = TextSize.Footnote, modifier = Modifier.padding(horizontal = 4.dp)) }
        use.filter { it.item.until == null }.sortedByDescending { it.part }.forEach { GearCard(it, loading) { edit = it } }
        val old = use.filter { it.item.until != null }
        if (old.isNotEmpty()) DarkCard(padding = 6.dp) {
            Caps(t("Nicht mehr im Einsatz", "Retired"), Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp))
            old.forEach { u -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable { edit = u }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(u.item.name, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f)); Text("${ShareReport.int(u.km)} km", color = TextSecondary, fontSize = TextSize.Body) } }
        }
    }
}

@Composable
private fun GearCard(u: Gear.Use, loading: Boolean, onClick: () -> Unit) {
    val c = tint(u)
    DarkCard(Modifier.clip(RoundedCornerShape(Corner.Card)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(icon(u.item.kind), null, tint = c, modifier = Modifier.size(21.dp)) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(u.item.name, color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
                Text(t("${u.item.kind.title} · seit ${monthYear(u.item.from)}", "${u.item.kind.title} · since ${monthYear(u.item.from)}"), color = TextSecondary, fontSize = TextSize.Caption)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (loading) "… km" else "${ShareReport.int(u.km)} km", color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.Bold)
                Text(t("von ${ShareReport.int(u.item.limit.toDouble())}", "of ${ShareReport.int(u.item.limit.toDouble())}"), color = TextSecondary, fontSize = TextSize.Caption)
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Track)) { Box(Modifier.fillMaxWidth(u.part.toFloat().coerceIn(0.01f, 1f)).height(8.dp).clip(CircleShape).background(c)) }
        Text(when {
            loading -> t("Kilometer werden gezählt", "Counting kilometres")
            u.over -> Gear.hint(u).substringAfter("km, ").replaceFirstChar { it.uppercase() }
            u.weeks == null -> t("Noch ${ShareReport.int(u.left)} km", "${ShareReport.int(u.left)} km left")
            u.weeks!! < 1 -> t("Noch ${ShareReport.int(u.left)} km, weniger als eine Woche", "${ShareReport.int(u.left)} km left, less than a week")
            else -> t("Noch ${ShareReport.int(u.left)} km, etwa ${if (u.weeks == 1) "eine Woche" else "${u.weeks} Wochen"} bei deinem Training", "${ShareReport.int(u.left)} km left, about ${if (u.weeks == 1) "one week" else "${u.weeks} weeks"} at your current training")
        }, color = if (u.due) c else TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Die Felder des Dialogs. */
@Composable
internal fun GearForm(u: Gear.Use?, kind: Gear.Kind, name: String, km: String, limit: String, onKind: (Gear.Kind) -> Unit, onName: (String) -> Unit, onKm: (String) -> Unit, onLimit: (String) -> Unit) = Column {
    @Composable fun field(v: String, label: String, number: Boolean = true, set: (String) -> Unit) = OutlinedTextField(v, set, Modifier.fillMaxWidth().padding(top = 10.dp), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(Corner.Tile),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
    if (u == null) SegmentedTabs(listOf(t("Schuhe", "Shoes"), t("Kette", "Chain"), t("Rad", "Bike")), kind.ordinal, { onKind(Gear.Kind.entries[it]) })
    field(name, t("Name", "Name"), number = false) { onName(it.take(40)) }
    field(km, if (u == null) t("Kilometer bisher", "Kilometres so far") else t("Kilometerstand", "Current kilometres")) { onKm(it.take(7)) }
    field(limit, if (kind == Gear.Kind.BIKE) t("Wartung nach (km)", "Service after (km)") else t("Ersetzen nach (km)", "Replace after (km)")) { onLimit(it.take(7)) }
}

@Composable
private fun GearDialog(u: Gear.Use?, onDismiss: () -> Unit, onSave: (Gear.Item) -> Unit, onRemove: (String) -> Unit) {
    var kind by remember { mutableStateOf(u?.item?.kind ?: Gear.Kind.SHOE) }; var name by remember { mutableStateOf(u?.item?.name.orEmpty()) }
    var km by remember { mutableStateOf(u?.let { Math.round(it.km).toString() } ?: "") }; var limit by remember { mutableStateOf((u?.item?.limit ?: kind.limit).toString()) }
    fun num(s: String) = s.replace(',', '.').trim().toDoubleOrNull()
    val kmV = if (km.isBlank()) 0.0 else num(km)?.takeIf { it in 0.0..200_000.0 }; val limV = num(limit)?.takeIf { it in 1.0..200_000.0 }
    AlertDialog(onDismissRequest = onDismiss, containerColor = CardBg,
        title = { Text(if (u == null) t("Neues Material", "New gear") else u.item.name, color = TextPrimary) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            GearForm(u, kind, name, km, limit, { k -> if (limit == kind.limit.toString()) limit = k.limit.toString(); kind = k }, { name = it }, { km = it }, { limit = it })
            if (u == null) Text(t("Ab heute zählen neue Einheiten automatisch dazu.", "New sessions count automatically from today."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 8.dp))
            else Column(Modifier.padding(top = 6.dp)) {
                if (u.item.until == null) {
                    TextButton(onClick = { if (u.item.kind == Gear.Kind.BIKE) onSave(Gear.corrected(u, 0.0)) else { onSave(u.item.copy(until = LocalDate.now())); onSave(fresh(u.item.kind, u.item.name, 0.0, u.item.limit)) }; onDismiss() }) {
                        Text(when (u.item.kind) { Gear.Kind.SHOE -> t("Durch neue Schuhe ersetzt", "Replaced with new shoes"); Gear.Kind.CHAIN -> t("Neue Kette montiert", "New chain fitted"); Gear.Kind.BIKE -> t("Wartung gemacht", "Service done") }, color = RecGreen) }
                    if (u.item.kind != Gear.Kind.BIKE) TextButton(onClick = { onSave(u.item.copy(until = LocalDate.now())); onDismiss() }) { Text(t("Nicht mehr benutzen", "Retire"), color = TextPrimary) }
                }
                TextButton(onClick = { onRemove(u.item.id); onDismiss() }) { Text(t("Löschen", "Delete"), color = RecRed) }
            }
        } },
        confirmButton = { TextButton(enabled = kmV != null && limV != null, onClick = {
            val n = name.trim().ifBlank { kind.title }
            onSave(if (u == null) fresh(kind, n, kmV!!, limV!!.toInt()) else (if (Math.round(u.km).toDouble() == kmV) u.item else Gear.corrected(u, kmV!!)).copy(name = n, limit = limV!!.toInt())); onDismiss() }) { Text(t("Speichern", "Save"), color = RecGreen) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Abbrechen", "Cancel"), color = TextSecondary) } })
}
private fun fresh(kind: Gear.Kind, name: String, km: Double, limit: Int) = Gear.Item(java.util.UUID.randomUUID().toString(), kind, name, km, limit, LocalDate.now())
