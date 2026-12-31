package health.athletedata.app.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import health.athletedata.app.t
import health.athletedata.app.widget.*

/** Eine Funktion in der Suche. [page] führt direkt hin; mit [how] kommt erst eine kurze Erklärung. */
class Feature(val title: String, val words: String, val sub: String, val icon: ImageVector, val color: Color, val page: String? = null, val how: String? = null, /** Aufschrift des Knopfs zu [page]. */ val button: String? = null, /** Dieses Widget auf den Startbildschirm legen. */ val widget: Class<*>? = null)

internal fun features(): List<Feature> = buildList {
    add(Feature(t("GPX-Dateien hinzufügen", "Add GPX files"), "gpx tcx strecke route datei file rouvy zwift indoor import teilen", t("atmeo findet die passende Einheit", "atmeo finds the matching session"), Icons.Filled.Map, Teal, "x:$GPX"))
    add(Feature(t("Indoor-Strecken", "Indoor routes"), "gpx rouvy zwift rolle laufband ohne strecke fehlt kurs trainer treadmill missing course", t("Welche Einheiten noch eine Strecke brauchen", "Which sessions still need a route"), Icons.Filled.DirectionsBike, sport("ride").color, "x:$INDOOR"))
    add(Feature(t("Ältere Strecken aus Garmin", "Older routes from Garmin"), "gps zip export garmin strecken fehlen einlesen fit import routes", t("Mit dem Export deiner Garmin-Daten", "With your Garmin data export"), Icons.Filled.Map, RecGreen,
        how = t("Bei Garmin kannst du alle deine Daten als ZIP-Datei anfordern. atmeo liest daraus die Strecken, die athletedata fehlen. Schritt für Schritt steht das in den Einstellungen.", "Garmin lets you request all your data as a ZIP file. atmeo reads the routes athletedata is missing. The steps are in the settings."), page = "settings:tracks", button = t("Zu den Einstellungen", "Open settings")))
    add(Feature(t("Wecker stellen", "Set an alarm"), "wecker aufstehen morgen uhr alarm wake up tomorrow", t("Abends auf „Heute“", "In the evening on Today"), Icons.Filled.Alarm, RecYellow,
        how = t("Ab 18 Uhr steht auf „Heute“ die Karte „Morgen vorbereiten“. Bei einer Einheit am Morgen schlägt sie eine Weckzeit vor und stellt den Wecker in deiner Uhr-App.", "From 6 pm, Today shows the card “Prepare tomorrow”. For a morning session it suggests a wake-up time and sets the alarm in your clock app."), page = "tab:0", button = t("Zu „Heute“", "Go to Today")))
    add(Feature(t("Einheit teilen", "Share a session"), "teilen bild video überflug story instagram whatsapp karte share picture flyover", t("Als Bild, Video oder Überflug", "As a picture, video or flyover"), Icons.Filled.Share, SleepPurple,
        how = t("Öffne eine Einheit und tippe oben auf das Teilen-Symbol. Dort wählst du Stil, Werte und Hintergrund. Halte das Symbol gedrückt, dann geht es sofort in deinem Lieblingsstil. Beispiele zeigt die Galerie.", "Open a session and tap the share icon at the top. Pick a style, values and background there. Press and hold the icon to share right away in your favourite style. The gallery shows examples."), page = "gallery", button = t("Zur Galerie", "Open gallery")))
    add(Feature(t("Einheit ausblenden", "Hide a session"), "löschen verstecken entfernen doppelt falsch delete remove duplicate", t("Aus den Listen in atmeo nehmen", "Take it out of atmeo's lists"), Icons.Filled.VisibilityOff, TextSecondary,
        how = t("Öffne die Einheit und tippe oben auf das Auge. Sie verschwindet aus den Listen in atmeo, bei athletedata und auf deiner Uhr bleibt sie erhalten. Ausgeblendete Einheiten stehen in den Einstellungen.", "Open the session and tap the eye at the top. It disappears from atmeo's lists but stays at athletedata and on your watch. Hidden sessions are listed in the settings."), page = "settings:hidden", button = t("Ausgeblendete ansehen", "See hidden sessions")))
    add(Feature(t("Schnellzugriff am App-Symbol", "App icon shortcuts"), "kurzbefehle verknüpfung symbol icon lange drücken wasser shortcut long press", t("Wasser, Plan und mehr", "Water, plan and more"), Icons.Filled.TouchApp, LoadBlue,
        how = t("Halte das atmeo-Symbol auf dem Startbildschirm gedrückt. Dann kannst du zum Beispiel ein Glas Wasser eintragen, ohne die App zu öffnen.", "Press and hold the atmeo icon on your home screen. You can log a glass of water, for example, without opening the app.")))
    fun widget(name: String, words: String, sub: String, c: Class<*>, icon: ImageVector = Icons.Filled.Widgets) = add(Feature(t("Widget „$name“", "Widget “$name”"), "startbildschirm home screen homescreen $words", sub, icon, Teal, widget = c,
        how = t("$sub. Tippe auf „Hinzufügen“ oder halte eine freie Stelle auf dem Startbildschirm gedrückt und wähle dort atmeo unter „Widgets“.", "$sub. Tap “Add”, or press and hold an empty spot on your home screen and pick atmeo under “Widgets”.")))
    widget(t("Deine Woche", "Your week"), "woche week plan", t("Geschafft, geplant und ein Balken je Tag", "Done, planned and a bar per day"), WeekWidgetReceiver::class.java)
    widget(t("Heute", "Today"), "bereitschaft schlaf readiness sleep", t("Bereitschaft, Schlaf und nächste Einheit", "Readiness, sleep and next session"), TodayWidgetReceiver::class.java)
    widget(t("Tagesring", "Day ring"), "ring tag day", t("Schlaf, Training und Bereitschaft als Ring", "Sleep, training and readiness as a ring"), RingWidgetReceiver::class.java)
    widget(t("Nächste Einheit", "Next session"), "training uhrzeit bad next", t("Mit Uhrzeit und Bad-Fenster", "With the time and pool hours"), NextSessionWidgetReceiver::class.java)
    widget(t("Ernährung", "Nutrition"), "essen trinken wasser food drink water", t("Kalorien, Eiweiß und Trinken von heute", "Today's calories, protein and drinks"), NutritionWidgetReceiver::class.java)
    widget("Countdown", "rennen race tage days", t("Tage bis zum Zielrennen", "Days until your goal race"), CountdownWidgetReceiver::class.java)
    widget("Mini-Countdown", "rennen race klein small", t("Tage bis zum Rennen und Fitness, ganz klein", "Days to the race and fitness, tiny"), MiniCountdownWidgetReceiver::class.java)
    widget(t("Teilen", "Share"), "sticker letzte einheit last session", t("Letzte Einheit als Sticker teilen", "Share the last session as a sticker"), LastActivityWidgetReceiver::class.java)
}

/** false = Der Startbildschirm kann das nicht; dann bleibt der Weg von Hand. */
private fun pin(ctx: Context, c: Class<*>) = runCatching { AppWidgetManager.getInstance(ctx).let { it.isRequestPinAppWidgetSupported && it.requestPinAppWidget(ComponentName(ctx, c), null, null) } }.getOrDefault(false)

@Composable
internal fun FeatureDialog(f: Feature, onPage: (String) -> Unit, onDismiss: () -> Unit) { val ctx = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, containerColor = CardBg, title = { Text(f.title, color = TextPrimary) }, text = { Text(f.how.orEmpty(), color = TextSecondary, fontSize = TextSize.Body, lineHeight = 21.sp) },
        confirmButton = { if (f.widget != null) TextButton(onClick = { if (!pin(ctx, f.widget)) android.widget.Toast.makeText(ctx, t("Dein Startbildschirm kann das nicht von hier aus. Halte dort eine freie Stelle gedrückt.", "Your home screen doesn't support this from here. Press and hold an empty spot there."), android.widget.Toast.LENGTH_LONG).show(); onDismiss() }) { Text(t("Hinzufügen", "Add"), color = RecGreen, fontWeight = FontWeight.Bold) }
            else if (f.page != null) TextButton(onClick = { onDismiss(); onPage(f.page) }) { Text(f.button ?: t("Öffnen", "Open"), color = RecGreen, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Schließen", "Close"), color = TextSecondary) } })
}
