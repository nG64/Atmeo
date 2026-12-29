package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.Muscles
import health.athletedata.app.Muscles.Group
import health.athletedata.app.t
import org.json.JSONArray
import java.time.LocalDate

@Composable
fun MusclesScreen(vm: AppViewModel, onBack: () -> Unit) {
    val kit = vm.everydayKit
    LaunchedEffect(Unit) { kit.loadWorkouts() }
    val state by kit.workouts.collectAsState()
    ExtraFrame(t("Muskelkarte", "Muscle map"), onBack) {
        when (val s = state) {
            is Load.Ok -> MusclesContent(s.value, LocalDate.now())
            is Load.Error -> DarkCard {
                EvText(s.message); Spacer(Modifier.height(10.dp))
                AppOutlinedButton(onClick = { kit.loadWorkouts(true) }) { Text(t("Nochmal versuchen", "Try again")) }
            }
            else -> DarkCard { EvText(t("Lade deine Krafteinheiten …", "Loading your strength sessions …")) }
        }
    }
}

@Composable
fun MusclesContent(workouts: JSONArray, today: LocalDate) {
    var range by rememberSaveable { mutableIntStateOf(0) }
    val days = if (range == 0) 7 else 28
    val map = remember(workouts, today, days) { Muscles.map(workouts, today, days) }
    val color = sport("strength").color
    if (map.sinceLast == null) {
        DarkCard { EvText(t("Noch keine Krafteinheiten gefunden. Sobald du in Hevy trainierst, siehst du hier deine Muskelgruppen.", "No strength sessions found yet. Once you train in Hevy, your muscle groups show up here.")) }
        return
    }
    DarkCard {
        SegmentedTabs(listOf(t("7 Tage", "7 days"), t("28 Tage", "28 days")), range, { range = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        val level = Group.entries.associateWith { g -> map.sets[g]?.let { (it / map.max).toFloat() } ?: 0f }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            MuscleFigure(false, level, Modifier.width(128.dp)); Spacer(Modifier.width(24.dp)); MuscleFigure(true, level, Modifier.width(128.dp))
        }
        Spacer(Modifier.height(8.dp))
        EvText(t("Je kräftiger die Fläche, desto mehr Sätze.", "The stronger the colour, the more sets."))
    }
    DarkCard {
        Caps(t("Sätze in $days Tagen", "Sets in $days days"))
        Spacer(Modifier.height(6.dp))
        if (map.sets.isEmpty()) EvText(t("In diesem Zeitraum kein zugeordneter Satz.", "No matched sets in this period."))
        map.sets.entries.sortedByDescending { it.value }.forEach { (g, v) ->
            Column(Modifier.padding(vertical = 7.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(g.title, color = TextPrimary, fontSize = TextSize.Body, modifier = Modifier.weight(1f))
                    Text(Muscles.count(v), color = TextPrimary, fontSize = TextSize.Body, fontFamily = NumberFont)
                }
                ProgressBar((v / map.max).toFloat(), color, Modifier.fillMaxWidth())
            }
        }
        val since = map.sinceLast
        val hint = when {
            since >= 10 -> t("Dein letztes Krafttraining war vor $since Tagen.", "Your last strength session was $since days ago.")
            map.missing != null -> map.missing.let { (g, d) -> t("${g.title}: seit $d Tagen nicht trainiert.", "${g.title}: not trained for $d days.") }
            else -> null
        }
        if (hint != null) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Tile)).background(CardBg2).padding(12.dp)) { IconLine(Sym.Idea, hint, TextPrimary, iconColor = Accent, lineHeight = 19.sp) }
        }
        Spacer(Modifier.height(10.dp))
        EvText(t("Gezählt ohne Aufwärmsätze, Nebenmuskeln halb.", "Warm-up sets not counted, secondary muscles count half."))
        if (map.unknown.isNotEmpty()) { Spacer(Modifier.height(6.dp)); EvText(t("Nicht zugeordnet: ", "Not matched: ") + map.unknown.joinToString(", ")) }
    }
}

/** Eine weiche Fläche: Mitte und Halbachsen als Anteil der Figur, [turn] in Grad; [pair] = gespiegelt. */
private class Patch(val group: Group, val back: Boolean, val x: Float, val y: Float, val rx: Float, val ry: Float, val turn: Float = 0f, val pair: Boolean = true)

private val patches = listOf(
    Patch(Group.SHOULDERS, false, 0.195f, 0.215f, 0.066f, 0.034f, -20f),
    Patch(Group.CHEST, false, 0.084f, 0.232f, 0.08f, 0.033f),
    Patch(Group.ARMS, false, 0.247f, 0.30f, 0.042f, 0.056f, -14f),
    Patch(Group.ARMS, false, 0.313f, 0.43f, 0.036f, 0.06f, -18f),
    Patch(Group.CORE, false, 0f, 0.355f, 0.092f, 0.076f, pair = false),
    Patch(Group.GLUTES, false, 0.125f, 0.49f, 0.055f, 0.033f, -20f),
    Patch(Group.LEGS, false, 0.108f, 0.62f, 0.068f, 0.092f, 4f),
    Patch(Group.CALVES, false, 0.095f, 0.81f, 0.038f, 0.05f),
    Patch(Group.SHOULDERS, true, 0.195f, 0.215f, 0.066f, 0.034f, -20f),
    Patch(Group.BACK, true, 0.082f, 0.258f, 0.085f, 0.058f, 25f),
    Patch(Group.BACK, true, 0f, 0.385f, 0.092f, 0.048f, pair = false),
    Patch(Group.ARMS, true, 0.247f, 0.30f, 0.042f, 0.056f, -14f),
    Patch(Group.ARMS, true, 0.313f, 0.43f, 0.036f, 0.06f, -18f),
    Patch(Group.GLUTES, true, 0.09f, 0.49f, 0.088f, 0.042f),
    Patch(Group.LEGS, true, 0.106f, 0.625f, 0.064f, 0.086f, 4f),
    Patch(Group.CALVES, true, 0.1f, 0.80f, 0.048f, 0.062f),
)

@Composable
private fun MuscleFigure(back: Boolean, level: Map<Group, Float>, modifier: Modifier) {
    val body = CardBg2; val edge = TextSecondary; val color = sport("strength").color
    val seen = patches.filter { it.back == back && (level[it.group] ?: 0f) > 0f }.map { it.group.title }.distinct()
    val label = (if (back) t("Körper von hinten", "Body from behind") else t("Körper von vorn", "Body from the front")) +
        if (seen.isEmpty()) "" else ": " + seen.joinToString(", ")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(0.44f).semantics { contentDescription = label }) {
            val p = figure(size); val line = 1.2.dp.toPx(); val head = Size(size.width * 0.21f, size.height * 0.132f - size.height * 0.008f); val at = Offset((size.width - head.width) / 2, 0f)
            drawPath(p, body); drawOval(body, at, head)
            clipPath(p) {
                patches.filter { it.back == back }.forEach { m ->
                    val v = level[m.group] ?: 0f
                    (if (m.pair) listOf(-1f, 1f) else listOf(0f)).forEach { side ->
                        val c = Offset((0.5f + side * m.x) * size.width, m.y * size.height)
                        val r = Size(m.rx * size.width * 2, m.ry * size.height * 2); val from = Offset(c.x - r.width / 2, c.y - r.height / 2)
                        rotate(m.turn * side, c) {
                            if (v > 0f) drawOval(color, from, r, alpha = 0.25f + 0.7f * v)
                            else drawOval(edge, from, r, alpha = 0.14f)
                        }
                    }
                }
            }
            drawPath(p, edge, alpha = 0.45f, style = Stroke(line)); drawOval(edge, at, head, alpha = 0.45f, style = Stroke(line))
        }
        Text(if (back) t("hinten", "back") else t("vorn", "front"), color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
    }
}
