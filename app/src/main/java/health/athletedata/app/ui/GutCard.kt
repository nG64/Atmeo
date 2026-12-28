package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.Gut
import health.athletedata.app.t
import java.time.LocalDate

/** Magen-Frage zu einer langen Einheit; [suggested] = Menge aus dem Ernährungsprotokoll. */
class GutUi(val id: String, val date: LocalDate, val sport: String, val minutes: Int, val entry: Gut.Entry?, val suggested: Int?, val summary: Gut.Summary?, val onSave: (Gut.Entry) -> Unit, val onRemove: () -> Unit)

private fun feelColor(f: Gut.Feel) = when (f) { Gut.Feel.GOOD -> RecGreen; Gut.Feel.QUEASY -> RecYellow; Gut.Feel.BAD -> RecRed }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GutCard(u: GutUi) = DarkCard {
    val e = u.entry
    @Composable fun chip(label: String, on: Boolean, color: Color, modifier: Modifier = Modifier, go: () -> Unit) =
        Text(label, color = if (on) OnText else TextPrimary, fontSize = TextSize.Footnote, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center,
            modifier = modifier.clip(RoundedCornerShape(Corner.Tile)).background(if (on) color else CardBg2).clickable(role = Role.Button, onClick = go).semantics { selected = on }.padding(horizontal = 12.dp, vertical = 10.dp))
    Caps(t("Dein Magen", "Your stomach"))
    Text(t("Wie ging es ihm unterwegs?", "How was it on the way?"), color = TextPrimary, fontSize = TextSize.Headline, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Gut.Feel.entries.forEach { f -> chip(f.title, e?.feel == f, feelColor(f), Modifier.weight(1f)) { u.onSave(e?.copy(feel = f) ?: Gut.Entry(u.id, u.date, u.sport, u.minutes, u.suggested, emptySet(), f)) } }
    }
    if (e == null) { Text(t("Aus deinen Antworten lernt der Rennplan, wie viel du verträgst.", "Your answers teach the race plan how much you tolerate."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 10.dp)); return@DarkCard }
    Text(t("Was hattest du dabei?", "What did you have?"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Gut.Food.entries.forEach { f -> chip(f.title, f in e.foods, TextPrimary) { u.onSave(e.copy(foods = if (f in e.foods) e.foods - f else e.foods + f)) } }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t("Kohlenhydrate pro Stunde", "Carbs per hour"), color = TextPrimary, fontSize = TextSize.Body)
            Text(if (e.rate == null) t("Ein Gel hat etwa 25 g", "One gel has about 25 g") else if (e.rate == u.suggested) t("aus deinem Protokoll", "from your log") else t("von dir angegeben", "entered by you"), color = TextSecondary, fontSize = TextSize.Caption)
        }
        @Composable fun step(icon: ImageVector, label: String, by: Int) { val next = ((e.rate ?: 40) + if (e.rate == null) 0 else by).coerceIn(0, 150)
            Icon(icon, label, tint = TextPrimary, modifier = Modifier.clip(CircleShape).background(CardBg2).clickable(role = Role.Button) { u.onSave(e.copy(rate = next)) }.padding(11.dp).size(18.dp)) }
        step(Icons.Filled.Remove, t("5 g weniger", "5 g less"), -5)
        Text(e.rate?.let { "$it g" } ?: "–", color = TextPrimary, fontSize = TextSize.Headline, fontFamily = NumberFont, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 6.dp).size(width = 58.dp, height = 28.dp))
        step(Icons.Filled.Add, t("5 g mehr", "5 g more"), 5)
    }
    u.summary?.takeIf { it.count >= 2 }?.let { s -> Text(summaryLine(s), color = TextPrimary, fontSize = TextSize.Footnote, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(12.dp)) }
    Text(t("Antwort löschen", "Delete answer"), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 6.dp).clickable(role = Role.Button, onClick = u.onRemove).padding(vertical = 8.dp))
}

/** Bisherige Erfahrung in einem Satz. */
internal fun summaryLine(s: Gut.Summary): String {
    val on = if (s.sport == "run") t("beim Laufen", "when running") else t("auf dem Rad", "on the bike")
    val head = when { s.good != null && s.bad != null -> t("Gut verträgst du $on bis ${s.good} g pro Stunde, ab ${s.bad} g wurde es schwierig.", "You tolerate up to ${s.good} g per hour well $on, from ${s.bad} g it got difficult.")
        s.good != null -> t("Gut verträgst du $on bis ${s.good} g pro Stunde.", "You tolerate up to ${s.good} g per hour well $on.")
        s.bad != null -> t("Ab ${s.bad} g pro Stunde wurde es $on schwierig.", "From ${s.bad} g per hour it got difficult $on.")
        else -> t("${s.count} Antworten bisher. Mit einer Menge dazu wird daraus deine Grenze.", "${s.count} answers so far. Add an amount to find your limit.") }
    return head + (s.trust.takeIf { it.isNotEmpty() }?.let { f -> t(" Immer gut: ", " Always fine: ") + f.joinToString(", ") { it.title } + "." } ?: "") + (s.avoid.takeIf { it.isNotEmpty() }?.let { f -> t(" Machte Ärger: ", " Caused trouble: ") + f.joinToString(", ") { it.title } + "." } ?: "")
}
