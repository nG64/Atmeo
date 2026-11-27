package health.athletedata.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import health.athletedata.app.Load
import org.json.JSONObject

val Teal = Color(0xFF14B8A6)
val GoodGreen = Color(0xFF22C55E)
val WarnAmber = Color(0xFFF59E0B)
val BadRed = Color(0xFFEF4444)
val CalmBlue = Color(0xFF3B82F6)

@Composable
fun AthleteTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Teal, secondary = CalmBlue, background = Color(0xFF101418), surface = Color(0xFF101418))
    } else {
        lightColorScheme(primary = Color(0xFF0F766E), secondary = CalmBlue)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun SectionCard(title: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, color: Color? = null) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = color ?: MaterialTheme.colorScheme.onSurface,
        )
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MetricRow(vararg items: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { it(Modifier.weight(1f)) }
    }
}

/** Horizontaler Balken aus mehreren gewichteten Segmenten. */
@Composable
fun StackedBar(segments: List<Pair<Float, Color>>, modifier: Modifier = Modifier) {
    val total = segments.sumOf { it.first.toDouble() }.toFloat()
    Row(modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.outlineVariant)) {
        if (total > 0f) segments.filter { it.first > 0f }.forEach { (w, c) ->
            Box(Modifier.weight(w / total).fillMaxSize().background(c))
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val f = fraction.coerceIn(0f, 1f)
    Row(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.outlineVariant)) {
        if (f > 0f) Box(Modifier.weight(f).fillMaxSize().background(color))
        if (f < 1f) Spacer(Modifier.weight(1f - f))
    }
}

@Composable
fun <T> LoadContent(state: Load<T>, modifier: Modifier = Modifier, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when (state) {
        Load.Idle -> Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Bitte zuerst den API-Key in den Einstellungen (Zahnrad) eintragen.")
        }
        Load.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is Load.Error -> Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Fehler", style = MaterialTheme.typography.titleMedium, color = BadRed)
                Spacer(Modifier.height(8.dp))
                Text(state.message.take(600))
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry) { Text("Erneut versuchen") }
            }
        }
        is Load.Ok -> content(state.value)
    }
}

@Composable
fun SettingsDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf(current) }
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("athletedata verbinden") },
        text = {
            Column {
                Text("Trage deinen MCP-API-Key ein (beginnt mit sk_soma_). Du findest ihn im athletedata-Dashboard unter MCP.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("API-Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.athletedata.health/dashboard/mcp")))
                }) { Text("Key im Dashboard öffnen") }
            }
        },
        confirmButton = { Button(onClick = { onSave(key) }, enabled = key.isNotBlank()) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// ---------- JSON-Helfer ----------

fun JSONObject?.num(key: String): Double? =
    this?.takeIf { it.has(key) && !it.isNull(key) }?.optDouble(key)?.takeIf { !it.isNaN() }

fun JSONObject?.str(key: String): String? =
    this?.takeIf { it.has(key) && !it.isNull(key) }?.optString(key)?.takeIf { it.isNotBlank() }

fun Double?.fmt(decimals: Int = 0): String = when {
    this == null -> "–"
    decimals == 0 -> Math.round(this).toString()
    else -> String.format(java.util.Locale.GERMANY, "%.${decimals}f", this)
}

fun minutesToHm(min: Double?): String {
    if (min == null) return "–"
    val m = Math.round(min).toInt()
    return "${m / 60}h ${"%02d".format(m % 60)}m"
}
