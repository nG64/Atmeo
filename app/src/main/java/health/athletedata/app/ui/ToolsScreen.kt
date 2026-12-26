package health.athletedata.app.ui

import health.athletedata.app.strings

import health.athletedata.app.t
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.ToolCatalog
import health.athletedata.app.ToolCatalog.Category
import health.athletedata.app.ToolInfo
import org.json.JSONObject

private data class Look(val icon: ImageVector, val color: Color)

private fun look(c: Category): Look = when (c) {
    Category.TODAY -> Look(Icons.Filled.Favorite, RecGreen)
    Category.SLEEP -> Look(Icons.Filled.Bedtime, SleepPurple)
    Category.FITNESS -> Look(Icons.Filled.TrendingUp, LoadBlue)
    Category.TRAINING -> Look(Icons.Filled.DirectionsBike, Teal)
    Category.ANALYSIS -> Look(Icons.Filled.Insights, Color(0xFF5CC8FF))
    Category.WATCH -> Look(Icons.Filled.Watch, Color(0xFFFF8A3D))
    Category.NUTRITION -> Look(Icons.Filled.Restaurant, Color(0xFF9BD34C))
    Category.CALENDAR -> Look(Icons.Filled.CalendarMonth, Color(0xFFFF5CA8))
    Category.CLASSES -> Look(Icons.Filled.FitnessCenter, Color(0xFFB07CFF))
    Category.RACES -> Look(Icons.Filled.EmojiEvents, RecYellow)
    Category.WEATHER -> Look(Icons.Filled.WbSunny, Color(0xFFFFD166))
    Category.SETTINGS -> Look(Icons.Filled.Settings, TextSecondary)
    Category.DEVICE_DATA -> Look(Icons.Filled.PhoneAndroid, TextSecondary)
    Category.OTHER -> Look(Icons.Filled.Apps, TextSecondary)
}

private data class ToolGroup(
    val key: String,
    val title: String,
    val look: Look,
    val tools: List<ToolInfo>,
    val connected: Boolean? = null,
    val showApp: Boolean = false,
)

private fun groupByFunction(tools: List<ToolInfo>, connected: Set<String>): List<ToolGroup> =
    tools.groupBy { ToolCatalog.category(it.name) }.toSortedMap(compareBy { it.ordinal })
        .map { (c, list) ->
            // Übergreifende athletedata-Tools zuerst, danach die einzelnen Apps.
            ToolGroup(
                "f_" + c.name, c.title, look(c),
                list.sortedWith(compareBy(
                    { ToolCatalog.providerOf(it.name) != null },
                    { ToolCatalog.providerOf(it.name)?.id?.let { id -> id !in connected } ?: false },
                    { ToolCatalog.appName(it.name) ?: "" }, { ToolCatalog.title(it.name) },
                )),
                showApp = true,
            )
        }

private fun groupByApp(tools: List<ToolInfo>, connected: Set<String>): List<ToolGroup> {
    val byProvider = tools.groupBy { ToolCatalog.providerOf(it.name) }
    val general = byProvider[null].orEmpty()
    val apps = byProvider.filterKeys { it != null }.map { (p, list) ->
        val isConn = p!!.id in connected
        ToolGroup("a_" + p.id, p.name, Look(Icons.Filled.PhoneAndroid, if (isConn) RecGreen else TextSecondary),
            list.sortedBy { ToolCatalog.title(it.name) }, connected = isConn)
    }.sortedWith(compareBy<ToolGroup>({ it.connected != true }, { it.title }))
    return listOfNotNull(
        general.takeIf { it.isNotEmpty() }?.let {
            ToolGroup("a_general", t("Alle Apps kombiniert", "All apps combined"), Look(Icons.Filled.Star, RecYellow), it.sortedBy { t -> ToolCatalog.title(t.name) })
        }
    ) + apps
}

/** Alle Funktionen des athletedata-Servers, gruppiert nach Thema oder App. */
@Composable
fun ToolsScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.tools.collectAsState()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()

    LoadContent(state, modifier, onRetry = { vm.loadTools(force = true) }) { data ->
        val tool = data.tools.firstOrNull { it.name == selected }
        if (tool != null) {
            ToolDetail(vm, tool, data.connected) { selected = null; vm.clearToolResult() }
        } else {
            pages.SaveableStateProvider("list") { ToolsList(data, onSelect = { selected = it }) }
        }
    }
}

@Composable
fun ToolsList(data: health.athletedata.app.ToolsData, onSelect: (String) -> Unit, initiallyExpanded: List<String> = emptyList()) {
    var query by rememberSaveable { mutableStateOf("") }
    var byApp by rememberSaveable { mutableStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    run {
        val filtered = data.tools.filter { t ->
            query.isBlank() || ToolCatalog.title(t.name).contains(query, true) ||
                ToolCatalog.description(t.name, t.description).contains(query, true) ||
                (ToolCatalog.appName(t.name)?.contains(query, true) ?: false)
        }
        val groups = if (byApp == 1) groupByApp(filtered, data.connected) else groupByFunction(filtered, data.connected)
        val searching = query.isNotBlank()

        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text(t("Suchen, z. B. Schlaf oder Garmin", "Search, e.g. sleep or Garmin"), color = TextSecondary) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = TextSecondary) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, t("Leeren", "Clear")) } },
                singleLine = true,
                shape = RoundedCornerShape(Corner.Card),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = CardBg, focusedContainerColor = CardBg,
                    unfocusedBorderColor = Color.Transparent, focusedBorderColor = Track,
                ),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp),
            )
            ChipRow(listOf(0 to t("Nach Thema", "By topic"), 1 to t("Nach App", "By app")), byApp, { byApp = it })
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                var shownUnconnectedHeader = false
                groups.forEach { g ->
                    if (byApp == 1 && g.connected == false && !shownUnconnectedHeader) {
                        shownUnconnectedHeader = true
                        item(key = "hdr_unconnected") { Caps(t("Nicht verbunden", "Not connected"), Modifier.padding(start = 4.dp, top = 14.dp)) }
                    }
                    val open = searching || g.key in expanded
                    item(key = g.key) {
                        GroupCard(g, open, data.connected, onToggle = {
                            expanded = if (g.key in expanded) expanded - g.key else expanded + g.key
                        }, onSelect = onSelect)
                    }
                }
                if (groups.isEmpty()) item { Text(t("Nichts gefunden.", "Nothing found."), color = TextSecondary, modifier = Modifier.padding(16.dp)) }
            }
        }
    }
}

@Composable
private fun IconBubble(look: Look, size: Int = 38) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(look.color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
        Icon(look.icon, null, tint = look.color, modifier = Modifier.size((size / 2).dp))
    }
}

@Composable
private fun GroupCard(g: ToolGroup, open: Boolean, connected: Set<String>, onToggle: () -> Unit, onSelect: (String) -> Unit) {
    val dim = g.connected == false
    Column(Modifier.fillMaxWidth().card()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBubble(g.look)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, color = if (dim) TextSecondary else TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold)
                Text(
                    if (g.connected == true) t("Verbunden · ${g.tools.size} Funktionen", "Connected · ${g.tools.size} functions") else t("${g.tools.size} Funktionen", "${g.tools.size} functions"),
                    color = if (g.connected == true) RecGreen else TextSecondary, fontSize = TextSize.Caption,
                )
            }
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = TextSecondary)
        }
        AnimatedVisibility(open) {
            Column {
                g.tools.forEach { t ->
                    HorizontalDivider(color = Track, thickness = 0.5.dp, modifier = Modifier.padding(start = 68.dp))
                    ToolRow(t, g.showApp, dimmed = g.showApp && ToolCatalog.providerOf(t.name)?.id?.let { it !in connected } == true) { onSelect(t.name) }
                }
            }
        }
    }
}

@Composable
private fun ToolRow(t: ToolInfo, showApp: Boolean, dimmed: Boolean = false, onClick: () -> Unit) {
    val desc = ToolCatalog.description(t.name, t.description)
    val app = if (showApp) ToolCatalog.appName(t.name) else null
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 68.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ToolCatalog.title(t.name), color = if (dimmed) TextSecondary else TextPrimary, fontSize = TextSize.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (ToolCatalog.isWrite(t.name)) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Edit, t("ändert Daten", "changes data"), tint = RecYellow, modifier = Modifier.size(14.dp))
                }
            }
            if (desc.isNotEmpty()) Text(desc, color = TextSecondary, fontSize = TextSize.Footnote, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (app != null) {
            Spacer(Modifier.width(8.dp))
            Text(app, color = if (dimmed) TextSecondary.copy(alpha = 0.6f) else TextPrimary, fontSize = TextSize.Label, modifier = Modifier.clip(RoundedCornerShape(50)).background(CardBg2).padding(horizontal = 8.dp, vertical = 3.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Track)
    }
}

private fun exampleArgs(schema: JSONObject?): String {
    val props = schema?.optJSONObject("properties") ?: return ""
    val required = schema.optJSONArray("required")
    val req = required.strings().toSet()
    val o = JSONObject()
    req.forEach { k ->
        val p = props.optJSONObject(k)
        o.put(k, when (p?.optString("type")) { "number", "integer" -> 0; "boolean" -> false; "array" -> org.json.JSONArray(); "object" -> JSONObject(); else -> "" })
    }
    return if (o.length() == 0) "" else o.toString(2)
}

@Composable
private fun ToolDetail(vm: AppViewModel, tool: ToolInfo, connected: Set<String>, onBack: () -> Unit) {
    val result by vm.toolResult.collectAsState()
    var args by remember(tool.name) { mutableStateOf(exampleArgs(tool.inputSchema)) }
    var showInfo by remember { mutableStateOf(false) }
    val writing = ToolCatalog.isWrite(tool.name)
    val provider = ToolCatalog.providerOf(tool.name)
    val category = ToolCatalog.category(tool.name)
    val props = tool.inputSchema?.optJSONObject("properties")
    val hasParams = (props?.length() ?: 0) > 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readable().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Zurück", "Back")) }
            Caps(category.title)
        }
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(look(category), 46)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(ToolCatalog.title(tool.name), color = TextPrimary, fontSize = TextSize.Title, fontWeight = FontWeight.Bold)
                    if (provider != null) {
                        val conn = provider.id in connected
                        Text(
                            provider.name + if (conn) t(" · verbunden", " · connected") else if (connected.isNotEmpty()) t(" · nicht verbunden", " · not connected") else "",
                            color = if (conn) RecGreen else TextSecondary, fontSize = TextSize.Footnote,
                        )
                    }
                }
            }
            ToolCatalog.description(tool.name, tool.description).takeIf { it.isNotEmpty() }?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = TextPrimary, fontSize = TextSize.Body)
            }
            if (writing) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Edit, null, tint = RecYellow, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Ändert Daten oder löst eine Aktion aus", "Changes data or triggers an action"), color = RecYellow, fontSize = TextSize.Footnote)
                }
            }
        }

        if (hasParams) {
            DarkCard {
                Caps(t("Eingaben (optional)", "Inputs (optional)"))
                Spacer(Modifier.height(4.dp))
                Text(t("Leer lassen für Standardwerte. Beispiel: {\"days\": 14}", "Leave empty for defaults. Example: {\"days\": 14}"), color = TextSecondary, fontSize = TextSize.Caption)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = args, onValueChange = { args = it },
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = TextSize.Footnote, color = TextPrimary),
                    shape = RoundedCornerShape(Corner.Tile),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2, unfocusedBorderColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
                )
            }
        }

        AppButton(
            onClick = { vm.runTool(tool.name, args) },
            enabled = result !is Load.Loading,
            shape = RoundedCornerShape(Corner.Card),
            colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = OnText),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(if (writing) t("Ausführen", "Run") else t("Abrufen", "Fetch"), fontWeight = FontWeight.Bold, fontSize = TextSize.Headline) }

        when (val r = result) {
            Load.Loading -> LoadingBar(Modifier.padding(vertical = 12.dp))
            is Load.Error -> DarkCard { Caps(t("Fehler", "Error"), color = RecRed); Spacer(Modifier.height(6.dp)); Text(r.message, color = TextPrimary, fontSize = TextSize.Footnote) }
            is Load.Ok -> DarkCard {
                Caps(t("Ergebnis", "Result"))
                Spacer(Modifier.height(8.dp))
                SelectionContainer {
                    Text(
                        r.value, color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = TextSize.Label,
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
            }
            Load.Idle -> {}
        }

        // Technische Infos nur auf Wunsch
        Row(Modifier.fillMaxWidth().clickable { showInfo = !showInfo }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Technische Details", "Technical details"), color = TextSecondary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
            Icon(if (showInfo) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = TextSecondary)
        }
        AnimatedVisibility(showInfo) {
            DarkCard {
                Caps("Name")
                Text(tool.name, color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = TextSize.Caption)
                if (hasParams) {
                    Spacer(Modifier.height(10.dp))
                    Caps(t("Parameter", "Parameters"))
                    props!!.keys().forEach { k ->
                        Text("$k (${props.optJSONObject(k)?.optString("type")})", color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = TextSize.Caption)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Caps(t("Beschreibung vom Server (Englisch)", "Description from the server (English)"))
                Text(tool.description, color = TextSecondary, fontSize = TextSize.Caption)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
