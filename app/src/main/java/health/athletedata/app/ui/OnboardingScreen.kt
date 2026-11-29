package health.athletedata.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.I18n
import health.athletedata.app.Load
import health.athletedata.app.Onboarding
import health.athletedata.app.appPrefs
import health.athletedata.app.t

/** Einrichtung beim ersten Start: Sprache, API-Key, Apps, Zielrennen, Benachrichtigungen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    vm: AppViewModel,
    /** Nur für Vorschau-Bilder: Schritt, Key, verbundene Apps und Zielrennen vorgeben. */
    previewStep: Int = 0, previewKey: String = "", previewApps: List<String>? = null, previewSeason: Load<health.athletedata.app.Season>? = null,
    onDone: (wantsNotifications: Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    var step by rememberSaveable { mutableStateOf(previewStep) }
    var key by rememberSaveable { mutableStateOf(previewKey) }
    var checking by rememberSaveable { mutableStateOf(false) }
    var apps by rememberSaveable { mutableStateOf(previewApps) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val steps = 5
    @Composable fun chip(label: String, sel: Boolean, onClick: () -> Unit) =
        Text(label, color = if (sel) Color.Black else TextPrimary, fontSize = 15.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) TextPrimary else CardBg2).clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp))
    @Composable fun title(s: String) = Text(s, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Black, lineHeight = 32.sp)
    @Composable fun body(s: String) = Text(s, color = TextSecondary, fontSize = 15.sp, lineHeight = 21.sp)
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(steps) { i -> Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i <= step) RecGreen else Track)) }
        }
        Spacer(Modifier.height(24.dp))
        AnimatedContent(step, Modifier.weight(1f), label = "step") { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (s) {
                    0 -> {
                        Text("atmeo", color = TextPrimary, fontSize = 54.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                        title(t("Willkommen 👋", "Welcome 👋"))
                        body(t("atmeo zeigt dir Training, Erholung, Schlaf und deinen Weg zum Zielrennen – aus allen Apps, die du bei athletedata verbunden hast.",
                            "atmeo shows your training, recovery, sleep and your path to your goal race – from every app you connected in athletedata."))
                        Text(t("Sprache", "Language"), color = TextSecondary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            chip("Deutsch", !I18n.en) { I18n.save(appPrefs(ctx), "de") }
                            chip("English", I18n.en) { I18n.save(appPrefs(ctx), "en") }
                        }
                    }
                    1 -> {
                        title(t("Mit athletedata verbinden", "Connect to athletedata"))
                        body(t("Die Daten kommen von athletedata.health. Dort bekommst du einen persönlichen MCP-API-Key (beginnt mit sk_soma_). Er bleibt nur auf diesem Handy.",
                            "The data comes from athletedata.health. There you get a personal MCP API key (starts with sk_soma_). It stays on this phone only."))
                        TextButton(onClick = { open("https://www.athletedata.health/dashboard/mcp") }) { Text(t("Key im Dashboard holen ↗", "Get your key in the dashboard ↗"), color = LoadBlue) }
                        OutlinedTextField(key, { key = it.trim(); apps = null; error = null }, label = { Text("API-Key") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardBg2, focusedContainerColor = CardBg2))
                        when {
                            checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = TextSecondary, strokeWidth = 2.dp); Spacer(Modifier.width(10.dp))
                                body(t("Verbindung wird geprüft …", "Checking connection …"))
                            }
                            apps != null -> Text(t("✓ Verbunden", "✓ Connected"), color = RecGreen, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            error != null -> Text(error!!, color = RecRed, fontSize = 13.sp)
                        }
                    }
                    2 -> {
                        title(t("Deine Apps", "Your apps"))
                        val list = apps.orEmpty()
                        body(if (list.isEmpty()) t("Bei athletedata ist noch keine App verbunden. Verbinde dort deine Uhr und weitere Apps – atmeo zeigt dann alles automatisch.",
                            "No app is connected in athletedata yet. Connect your watch and other apps there – atmeo then shows everything automatically.")
                            else t("Diese Apps sind bei athletedata verbunden – ihre Daten erscheinen in atmeo:", "These apps are connected in athletedata – their data shows up in atmeo:"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            list.forEach { a -> Text("✓ ${Onboarding.appName(a)}", color = TextPrimary, fontSize = 14.sp,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(RecGreen.copy(alpha = 0.16f)).padding(horizontal = 12.dp, vertical = 8.dp)) }
                        }
                        Onboarding.tips(list).forEach { Text("💡 $it", color = TextSecondary, fontSize = 13.sp) }
                        TextButton(onClick = { open("https://www.athletedata.health/dashboard") }) { Text(t("Apps bei athletedata verbinden ↗", "Connect apps in athletedata ↗"), color = LoadBlue) }
                    }
                    3 -> {
                        title(t("Dein Zielrennen", "Your goal race"))
                        LaunchedEffect(Unit) { if (previewSeason == null) vm.loadSeason() }
                        val season by vm.season.collectAsState()
                        when (val st = previewSeason ?: season) {
                            is Load.Ok -> {
                                body(t("Gefunden in deinen Zielen bei athletedata:", "Found in your goals in athletedata:"))
                                DarkCard {
                                    Text(st.value.raceName, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    Text("${prettyDate(st.value.raceDate.toString())} ${st.value.raceDate.year}", color = TextSecondary, fontSize = 13.sp)
                                }
                                body(t("Daraus baut atmeo Saison, Trainingsbogen, Zielzeit-Schätzung und Verpflegungsplan.", "From this atmeo builds your season, training arc, finish-time estimate and fueling plan."))
                            }
                            is Load.Loading, Load.Idle -> body(t("Suche in deinen Zielen …", "Looking at your goals …"))
                            else -> body(t("Kein Zielrennen gefunden. Trag es bei athletedata als Ziel ein – oder später in den Einstellungen unter „Saison“.",
                                "No goal race found. Add it as a goal in athletedata – or later in Settings under “Season”."))
                        }
                        var imported by rememberSaveable { mutableStateOf<Boolean?>(null) }
                        Spacer(Modifier.height(4.dp))
                        body(t("Schwimmst du im Bad? Hast du deine Bahnzeiten bei athletedata hinterlegt, kann atmeo sie übernehmen.",
                            "Do you swim in a pool? If your lane times are stored in athletedata, atmeo can use them."))
                        TextButton(onClick = { vm.importPool { imported = it } }) {
                            Text(when (imported) { true -> t("✓ Schwimmzeiten übernommen", "✓ Swim times imported"); false -> t("Keine Schwimmzeiten gefunden – später in den Einstellungen", "No swim times found – later in Settings"); null -> t("Schwimmzeiten übernehmen", "Import swim times") },
                                color = if (imported == true) RecGreen else LoadBlue)
                        }
                    }
                    else -> {
                        title(t("Benachrichtigungen", "Notifications"))
                        body(t("Was soll atmeo dir schicken? Alles lässt sich später in den Einstellungen ändern.", "What should atmeo send you? You can change everything later in Settings."))
                        val ns by vm.notifySettings.collectAsState()
                        @Composable fun row(label: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Switch(on, set, colors = SwitchDefaults.colors(checkedTrackColor = RecGreen))
                        }
                        row(t("Morgen-Briefing", "Morning briefing"), ns.morning) { vm.notifySettings.value = ns.copy(morning = it) }
                        row(t("Neue Einheiten bewerten", "Rate new sessions"), ns.activities) { vm.notifySettings.value = ns.copy(activities = it) }
                        row(t("Erinnerung an offene Einheiten", "Reminder for open sessions"), ns.reminder) { vm.notifySettings.value = ns.copy(reminder = it) }
                        row(t("Schlafenszeit", "Bedtime"), ns.bedtime) { vm.notifySettings.value = ns.copy(bedtime = it) }
                        row(t("Wochen- und Jahresrückblick", "Weekly and yearly recap"), ns.recap) { vm.notifySettings.value = ns.copy(recap = it) }
                        row(t("Pendel-Wetter und Frühwarnung", "Commute weather and early warning"), ns.weather && ns.warning) { vm.notifySettings.value = ns.copy(weather = it, warning = it) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) TextButton(onClick = { step-- }) { Text(t("Zurück", "Back"), color = TextSecondary) }
            Spacer(Modifier.weight(1f))
            val canNext = step != 1 || apps != null || (key.startsWith("sk_") && !checking)
            Button(
                onClick = {
                    when (step) {
                        1 -> if (apps != null) step++ else {
                            checking = true; error = null
                            vm.checkKey(key) { r ->
                                checking = false
                                r.onSuccess { apps = it; vm.saveSettings(key, vm.notifySettings.value); step++ }
                                    .onFailure { error = t("Das hat nicht geklappt: ", "That didn't work: ") + it.message }
                            }
                        }
                        steps - 1 -> {
                            val ns = vm.notifySettings.value
                            vm.saveSettings(key.ifBlank { vm.apiKey.value }, ns)
                            vm.finishOnboarding()
                            onDone(ns.anyEnabled)
                        }
                        else -> step++
                    }
                },
                enabled = canNext && !checking, shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = Color.Black),
            ) {
                Text(when (step) { 1 -> if (apps != null) t("Weiter", "Next") else t("Verbinden", "Connect"); steps - 1 -> t("Los geht's", "Let's go"); else -> t("Weiter", "Next") },
                    fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }
        }
    }
}

/** Sperrbildschirm der App-Sperre. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Bg).padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🔒", fontSize = 48.sp)
        Spacer(Modifier.height(16.dp))
        Text("atmeo", color = TextPrimary, fontSize = 40.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        Text(t("Gesperrt", "Locked"), color = TextSecondary, fontSize = 15.sp)
        Spacer(Modifier.height(28.dp))
        Button(onClick = onUnlock, shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = Color.Black)) {
            Text(t("Entsperren", "Unlock"), fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
    }
}
