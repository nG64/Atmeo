package health.athletedata.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.ToolInfo
import health.athletedata.app.ToolCatalog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import org.json.JSONObject

private data class ToolGroup(
    val key: String,
    val title: String,
    val emoji: String,
    val tools: List<ToolInfo>,
    val connected: Boolean? = null,
    val showApp: Boolean = false,
)

private fun groupByFunction(tools: List<ToolInfo>): List<ToolGroup> =
    tools.groupBy { ToolCatalog.category(it.name) }.toSortedMap(compareBy { it.ordinal })
        .map { (c, list) ->
            // Übergreifende athletedata-Tools zuerst, danach die einzelnen Apps.
            ToolGroup("f_" + c.name, c.title, c.emoji, list.sortedWith(compareBy({ ToolCatalog.providerOf(it.name) != null }, { ToolCatalog.titleWithApp(it.name) })), showApp = true)
        }

private fun groupByApp(tools: List<ToolInfo>, connected: Set<String>): List<ToolGroup> {
    val byProvider = tools.groupBy { ToolCatalog.providerOf(it.name) }
    val general = byProvider[null].orEmpty()
    val apps = byProvider.filterKeys { it != null }.map { (p, list) ->
        ToolGroup("a_" + p!!.id, p.name, "📱", list.sortedBy { ToolCatalog.title(it.name) }, connected = p.id in connected)
    }.sortedWith(compareBy<ToolGroup>({ it.connected != true }, { it.title }))
    return listOfNotNull(
        general.takeIf { it.isNotEmpty() }?.let { ToolGroup("a_general", "athletedata (alle Apps zusammen)", "⭐", it.sortedBy { t -> ToolCatalog.title(t.name) }) }
    ) + apps
}

/** Explorer für alle MCP-Tools des Servers, gruppiert nach Funktion oder App. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.tools.collectAsState()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var byApp by rememberSaveable { mutableStateOf(false) }
    var readOnly by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(listOf<String>()) }

    LoadContent(state, modifier, onRetry = { vm.loadTools(force = true) }) { data ->
        val tool = data.tools.firstOrNull { it.name == selected }
        if (tool != null) {
            ToolDetail(vm, tool, data.connected) { selected = null; vm.clearToolResult() }
            return@LoadContent
        }
        val filtered = data.tools.filter { t ->
            (!readOnly || !ToolCatalog.isWrite(t.name)) &&
                (query.isBlank() || t.name.contains(query, true) || ToolCatalog.titleWithApp(t.name).contains(query, true) ||
                    t.description.contains(query, true))
        }
        val groups = if (byApp) groupByApp(filtered, data.connected) else groupByFunction(filtered)
        val searching = query.isNotBlank()

        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Tools durchsuchen …") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Leeren") } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    SegmentedButton(selected = !byApp, onClick = { byApp = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Funktionen") }
                    SegmentedButton(selected = byApp, onClick = { byApp = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Apps") }
                }
                FilterChip(selected = readOnly, onClick = { readOnly = !readOnly }, label = { Text("Nur lesen") })
            }
            Text(
                "${filtered.size} von ${data.tools.size} Tools" + if (data.connected.isNotEmpty()) " · ${data.connected.size} Apps verbunden" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                var shownUnconnectedHeader = false
                groups.forEach { g ->
                    if (byApp && g.connected == false && !shownUnconnectedHeader) {
                        shownUnconnectedHeader = true
                        item(key = "hdr_unconnected") {
                            Text(
                                "Nicht verbunden – liefern erst Daten, wenn die App im athletedata-Konto verbunden ist",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
                            )
                        }
                    }
                    val open = searching || g.key in expanded
                    item(key = g.key) {
                        GroupCard(g, open, onToggle = {
                            expanded = if (g.key in expanded) expanded - g.key else expanded + g.key
                        }, onSelect = { selected = it })
                    }
                }
                if (groups.isEmpty()) item { Text("Keine Tools gefunden.", Modifier.padding(16.dp)) }
            }
        }
    }
}

@Composable
private fun GroupCard(g: ToolGroup, open: Boolean, onToggle: () -> Unit, onSelect: (String) -> Unit) {
    val dim = g.connected == false
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (dim) 0.3f else 0.6f)
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(g.emoji, fontSize = 20.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, fontWeight = FontWeight.SemiBold, color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                if (g.connected == true) Text("● verbunden", style = MaterialTheme.typography.labelSmall, color = GoodGreen)
            }
            Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) { Text("${g.tools.size}") }
            Spacer(Modifier.width(6.dp))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
        }
        AnimatedVisibility(open) {
            Column {
                g.tools.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ToolRow(t, g.showApp) { onSelect(t.name) }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ToolRow(t: ToolInfo, showApp: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (showApp) ToolCatalog.titleWithApp(t.name) else ToolCatalog.title(t.name), fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
                if (ToolCatalog.isWrite(t.name)) {
                    Spacer(Modifier.width(6.dp))
                    WriteBadge()
                }
            }
            Text(t.name, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(t.description, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WriteBadge() {
    Text(
        "ändert Daten",
        style = MaterialTheme.typography.labelSmall,
        color = Color.Black,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(WarnAmber).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

private fun exampleArgs(schema: JSONObject?): String {
    val props = schema?.optJSONObject("properties") ?: return "{}"
    val required = schema.optJSONArray("required")
    val req = (0 until (required?.length() ?: 0)).map { required!!.getString(it) }.toSet()
    val o = JSONObject()
    req.forEach { k ->
        val p = props.optJSONObject(k)
        o.put(k, when (p?.optString("type")) { "number", "integer" -> 0; "boolean" -> false; "array" -> org.json.JSONArray(); "object" -> JSONObject(); else -> "" })
    }
    return if (o.length() == 0) "{}" else o.toString(2)
}

@Composable
private fun ToolDetail(vm: AppViewModel, tool: ToolInfo, connected: Set<String>, onBack: () -> Unit) {
    val result by vm.toolResult.collectAsState()
    var args by remember(tool.name) { mutableStateOf(exampleArgs(tool.inputSchema)) }
    var showDesc by remember { mutableStateOf(false) }
    val writing = ToolCatalog.isWrite(tool.name)
    val provider = ToolCatalog.providerOf(tool.name)
    val category = ToolCatalog.category(tool.name)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Column {
                Text(ToolCatalog.title(tool.name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(tool.name, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${category.emoji} ${category.title}", style = MaterialTheme.typography.labelMedium)
            if (provider != null) {
                Text(
                    " · ${provider.name}" + if (provider.id in connected) " ● verbunden" else if (connected.isNotEmpty()) " (nicht verbunden)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (provider.id in connected) GoodGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (writing) { Spacer(Modifier.width(8.dp)); WriteBadge() }
        }
        Text(
            tool.description,
            maxLines = if (showDesc) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.clickable { showDesc = !showDesc },
        )
        tool.inputSchema?.optJSONObject("properties")?.takeIf { it.length() > 0 }?.let { props ->
            Text("Parameter", style = MaterialTheme.typography.labelLarge)
            props.keys().forEach { k ->
                val p = props.optJSONObject(k)
                Text("• $k (${p?.optString("type")}): ${p?.optString("description")?.take(140)}", style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(
            value = args, onValueChange = { args = it }, label = { Text("Argumente (JSON)") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
        )
        if (writing) Text("Achtung: Dieses Tool kann Daten ändern oder Aktionen auslösen.", color = WarnAmber, style = MaterialTheme.typography.bodySmall)
        Button(onClick = { vm.runTool(tool.name, args) }, enabled = result !is Load.Loading) { Text("Ausführen") }
        Spacer(Modifier.height(4.dp))
        when (val r = result) {
            Load.Loading -> CircularProgressIndicator()
            is Load.Error -> Text(r.message, color = BadRed)
            is Load.Ok -> SectionCard("Ergebnis") {
                SelectionContainer {
                    Text(
                        r.value,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
            }
            Load.Idle -> {}
        }
    }
}
