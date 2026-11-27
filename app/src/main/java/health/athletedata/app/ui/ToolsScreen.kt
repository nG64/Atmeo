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
import androidx.compose.foundation.lazy.items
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
import org.json.JSONObject

/** Explorer für alle MCP-Tools des Servers: auswählen, Argumente als JSON eingeben, ausführen. */
@Composable
fun ToolsScreen(vm: AppViewModel, modifier: Modifier) {
    val state by vm.tools.collectAsState()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    LoadContent(state, modifier, onRetry = { vm.loadTools(force = true) }) { tools ->
        val tool = tools.firstOrNull { it.name == selected }
        if (tool != null) {
            ToolDetail(vm, tool) { selected = null; vm.clearToolResult() }
        } else {
            Column(Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Suchen (${tools.size} Tools)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
                val filtered = tools.filter {
                    query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true)
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.name }) { t ->
                        Column(Modifier.fillMaxWidth().clickable { selected = t.name }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(t.name, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                            Text(t.description, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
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
private fun ToolDetail(vm: AppViewModel, tool: ToolInfo, onBack: () -> Unit) {
    val result by vm.toolResult.collectAsState()
    var args by remember(tool.name) { mutableStateOf(exampleArgs(tool.inputSchema)) }
    var showDesc by remember { mutableStateOf(false) }
    val writing = Regex("^(.*_)?(create|delete|update|upsert|push|book|cancel|log|set|move|remove|save|add)(_.*)?$").containsMatchIn(tool.name)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text(tool.name, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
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
