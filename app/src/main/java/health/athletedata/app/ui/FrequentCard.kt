package health.athletedata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import health.athletedata.app.Frequent
import health.athletedata.app.I18n
import health.athletedata.app.Nutrition
import health.athletedata.app.t
import java.time.LocalTime
import kotlin.math.roundToInt

/** Oft gegessenes mit einem Tipp eintragen; der letzte Eintrag lässt sich gleich zurücknehmen. */
@Composable
fun FrequentCard(ui: NutritionUi, now: LocalTime = LocalTime.now()) {
    var done by remember { mutableStateOf<Nutrition.Favorite?>(null) }; var busy by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }
    val list = ui.frequent; if (list.isEmpty() && done == null) return
    fun kcal(v: Double) = "%,d".format(I18n.locale, v.roundToInt())
    DarkCard {
        Caps(t("Isst du oft", "You often eat"), area = Area.NUTRITION)
        Text(t("Ein Tipp trägt es als ${Nutrition.mealLabel(Nutrition.mealFor(now))} ein.", "One tap logs it as ${Nutrition.mealLabel(Nutrition.mealFor(now)).lowercase()}."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        list.forEachIndexed { i, m ->
            if (i > 0) Spacer(Modifier.fillMaxWidth().height(1.dp).background(Track))
            val label = t("${m.food.name} eintragen", "Log ${m.food.name}")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).clickable(enabled = !busy, role = Role.Button) {
                busy = true; failed = false; ui.onLog(m.food, Nutrition.mealFor(now), false) { ok -> busy = false; failed = !ok; done = if (ok) m.food else null }
            }.semantics { contentDescription = label }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.food.name, color = TextPrimary, fontSize = TextSize.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (m.times == 0) { Icon(Icons.Filled.Star, null, tint = RecYellow, modifier = Modifier.size(12.dp)); Spacer(Modifier.width(4.dp)) }
                        Text("${kcal(m.food.kcal)} kcal · ${m.food.protein.roundToInt()} g ${t("Eiweiß", "protein")} · " + if (m.times == 0) t("Favorit", "favourite") else t("${m.times} Mal", "${m.times} times"), color = TextSecondary, fontSize = TextSize.Caption)
                    }
                }
                Icon(Icons.Filled.Add, null, tint = if (busy) TextSecondary else RecGreen, modifier = Modifier.size(30.dp).clip(CircleShape).background((if (busy) TextSecondary else RecGreen).copy(alpha = 0.14f)).padding(6.dp))
            }
        }
        done?.let { d -> val id = Frequent.entry(ui.day, d.name)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(Corner.Tile)).background(RecGreen.copy(alpha = 0.12f)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("✓ Eingetragen: ${d.name}", "✓ Logged: ${d.name}"), color = RecGreen, fontSize = TextSize.Footnote, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                if (id != null) Text(t("Rückgängig", "Undo"), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(role = Role.Button) { ui.onDelete(id) { ok -> if (ok) done = null else failed = true } }.padding(12.dp))
            } }
        if (failed) Text(t("Nicht gespeichert. Bitte Verbindung prüfen.", "Not saved. Please check your connection."), color = RecYellow, fontSize = TextSize.Footnote, modifier = Modifier.padding(top = 8.dp))
    }
}
