package health.athletedata.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.ChatMessage
import health.athletedata.app.CoachState
import health.athletedata.app.ToolCatalog

private val suggestions = listOf(
    "Soll ich heute hart trainieren?",
    "Wie war meine Trainingswoche?",
    "Bin ich auf Kurs für mein Zielrennen?",
    "Wie kann ich meinen Schlaf verbessern?",
    "Was sollte ich diese Woche beachten?",
)

@Composable
fun CoachScreen(vm: AppViewModel, modifier: Modifier) {
    val key by vm.claudeKey.collectAsState()
    val state by vm.coachState.collectAsState()
    Box(modifier.fillMaxSize()) {
        if (key.isBlank()) ClaudeKeySetup { vm.saveClaudeKey(it) }
        else CoachChat(state, onAsk = vm::askCoach, onReset = vm::resetCoach)
    }
}

@Composable
private fun ClaudeKeySetup(onSave: (String) -> Unit) {
    var key by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DarkCard {
            CoachAvatar(56)
            Spacer(Modifier.height(12.dp))
            Text("Dein persönlicher Coach", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Der Coach ist eine KI (Claude von Anthropic), die direkt in deine athletedata-Daten schaut und dir " +
                    "Fragen zu Training, Erholung, Schlaf und deinem Zielrennen beantwortet.\n\n" +
                    "Dafür brauchst du einen eigenen Claude-API-Key aus der Anthropic-Konsole. Die Nutzung wird dort nach " +
                    "Verbrauch abgerechnet. Der Coach kann nur lesen – er ändert nichts an deinem Plan oder deinen Daten.",
                color = TextSecondary, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = key, onValueChange = { key = it }, label = { Text("Claude-API-Key (sk-ant-…)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2),
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/settings/keys")))
            }) { Text("Key in der Anthropic-Konsole erstellen") }
            Button(
                onClick = { onSave(key) }, enabled = key.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Coach starten", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun CoachAvatar(size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(RecGreen.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.SportsScore, null, tint = RecGreen, modifier = Modifier.size((size / 2).dp))
    }
}

@Composable
fun CoachChat(state: CoachState, onAsk: (String) -> Unit, onReset: () -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val lastLen = state.messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(state.messages.size, lastLen, state.currentTool) {
        if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.size)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                if (state.messages.isEmpty()) Welcome(onAsk)
                else MemoryHeader(state, onReset)
            }
            itemsIndexed(state.messages) { i, m ->
                val isLast = i == state.messages.lastIndex
                if (m.note) NoteLine(m.text)
                else if (m.fromUser) UserBubble(m.text)
                else CoachBubble(m, working = isLast && state.busy, currentTool = if (isLast) state.currentTool else null)
            }
            state.error?.let { e -> item { Text(e, color = RecRed, fontSize = 13.sp) } }
        }
        Row(
            Modifier.fillMaxWidth().background(Bg).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                placeholder = { Text("Frag deinen Coach …", color = TextSecondary) },
                shape = RoundedCornerShape(24.dp), maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = {
                    if (!state.busy && input.isNotBlank()) { onAsk(input); input = "" }
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = CardBg, focusedContainerColor = CardBg,
                    unfocusedBorderColor = Color.Transparent, focusedBorderColor = Track,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            val canSend = !state.busy && input.isNotBlank()
            IconButton(
                onClick = { onAsk(input); input = "" }, enabled = canSend,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(if (canSend) RecGreen else CardBg2),
            ) { Icon(Icons.AutoMirrored.Filled.Send, "Senden", tint = if (canSend) Color.Black else TextSecondary) }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Welcome(onAsk: (String) -> Unit) {
    Column {
        DarkCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoachAvatar(44)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Hi, ich bin dein Coach", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Ich kenne deine Daten und dein Ziel.", color = TextSecondary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Frag mich alles rund um Training, Erholung, Schlaf oder dein Zielrennen – ich schaue für die Antwort " +
                    "direkt in deine aktuellen Werte.",
                color = TextSecondary, fontSize = 14.sp, lineHeight = 20.sp,
            )
        }
        Spacer(Modifier.height(14.dp))
        Caps("Vorschläge", Modifier.padding(start = 4.dp))
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestions.forEach { s ->
                Text(
                    s, color = TextPrimary, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(CardBg).clickable { onAsk(s) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(
            text, color = Color.Black, fontSize = 15.sp, lineHeight = 21.sp,
            modifier = Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                .background(TextPrimary).padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun CoachBubble(m: ChatMessage, working: Boolean, currentTool: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        CoachAvatar(30)
        Spacer(Modifier.width(8.dp))
        Column(
            Modifier.widthIn(max = 320.dp)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(CardBg).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (m.text.isNotEmpty()) Markdown(m.text)
            if (working) {
                if (m.text.isNotEmpty()) Spacer(Modifier.height(8.dp))
                Thinking(currentTool?.let { "Schaut in: " + ToolCatalog.title(it) } ?: if (m.text.isEmpty()) "Denkt nach" else null)
            }
            if (!working && m.tools.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Daten: " + m.tools.distinct().joinToString(" · ") { ToolCatalog.title(it) },
                    color = TextSecondary, fontSize = 11.sp, lineHeight = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun Thinking(label: String?) {
    val t = rememberInfiniteTransition(label = "dots")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            Box(Modifier.padding(end = 4.dp).size(6.dp).clip(CircleShape).background(RecGreen).alpha(if (i == 1) 1.3f - a else a))
        }
        if (label != null) {
            Spacer(Modifier.width(6.dp))
            Text("$label …", color = TextSecondary, fontSize = 13.sp)
        }
    }
}

/** Sehr einfaches Markdown: Überschriften, Aufzählungen, **fett**, _kursiv_. */
@Composable
fun Markdown(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        text.trim().lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("#") -> Text(
                    inline(line.trimStart('#', ' ')), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
                Regex("^\\s*([-*•]|\\d+\\.)\\s+").containsMatchIn(line) -> {
                    val m = Regex("^(\\s*)([-*•]|\\d+\\.)\\s+").find(line)!!
                    val bullet = if (m.groupValues[2].first().isDigit()) m.groupValues[2] else "•"
                    Row(Modifier.padding(start = (m.groupValues[1].length * 6).dp)) {
                        Text(bullet, color = RecGreen, fontSize = 15.sp, modifier = Modifier.width(18.dp))
                        Text(inline(line.substring(m.range.last + 1)), color = TextPrimary, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
                else -> Text(inline(line), color = TextPrimary, fontSize = 15.sp, lineHeight = 21.sp)
            }
        }
    }
}

private fun inline(s: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val re = Regex("\\*\\*(.+?)\\*\\*|(?<![\\w])_(.+?)_(?![\\w])")
    re.findAll(s).forEach { m ->
        append(s.substring(i, m.range.first))
        if (m.groupValues[1].isNotEmpty()) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
        else withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = TextSecondary)) { append(m.groupValues[2]) }
        i = m.range.last + 1
    }
    append(s.substring(i))
}

@Composable
private fun MemoryHeader(state: CoachState, onReset: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Psychology, null, tint = RecGreen, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text("Gedächtnis aktiv", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            state.since?.let {
                val d = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                Text("Gespräch seit ${prettyDate(d.toString())} ${d.year}", color = TextSecondary, fontSize = 11.sp)
            }
        }
        TextButton(onClick = { confirm = true }, enabled = !state.busy) {
            Icon(Icons.Filled.Refresh, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Neues Gespräch", color = TextSecondary, fontSize = 13.sp)
        }
    }
    if (confirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = CardBg2,
            title = { Text("Neues Gespräch beginnen?", color = TextPrimary) },
            text = {
                Text(
                    "Der Coach vergisst dann alles, was ihr bisher besprochen habt. Deine Trainingsdaten bleiben natürlich erhalten.",
                    color = TextSecondary,
                )
            },
            confirmButton = { TextButton(onClick = { confirm = false; onReset() }) { Text("Neu beginnen", color = RecRed) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Abbrechen", color = TextPrimary) } },
        )
    }
}

@Composable
private fun NoteLine(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Track))
        Text(text, color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp).widthIn(max = 260.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.weight(1f).height(1.dp).background(Track))
    }
}
