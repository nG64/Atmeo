package health.athletedata.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.DayRing
import health.athletedata.app.I18n
import health.athletedata.app.RingArt
import health.athletedata.app.NightCurve
import health.athletedata.app.objects
import health.athletedata.app.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Alles für den Tagesring auf „Heute“. */
class DayRingData(val sleep: DayRing.Arc?, val done: List<DayRing.Arc>, val open: List<DayRing.Open>, val now: Int, night: NightCurve.Night? = null, val date: LocalDate = LocalDate.now(), private val zone: ZoneId = ZoneId.systemDefault(),
    /** Der Tag ist vorbei: kein Zeiger, keine Vorschläge. */ val past: Boolean = false) {
    /** Offene Einheiten mit vorgeschlagener Zeit. */
    val plans = open.mapNotNull { o -> o.start?.let { DayRing.Arc(it, o.minutes, DayRing.Kind.PLANNED, o.sport, o.title) } }
    val arcs = listOfNotNull(sleep) + done + plans
    private fun NightCurve.Night.at(m: Int): Float? { val s = sleep ?: return null
        val day = if (m >= s.from && s.from > s.to) date.minusDays(1) else date
        return depthAt(day.atStartOfDay(zone).toEpochSecond() + m * 60L)
    }
    /** Garmins Verlauf – aber nur, wenn er zu dieser Nacht gehört. Sonst wären alle Striche gleich kurz statt gleich lang. */
    private val curve = night?.takeIf { n -> sleep != null && (0 until sleep.minutes step 10).any { n.at((sleep.from + it) % DayRing.DAY) != null } }
    val hasDepth get() = curve != null
    /** Schlaftiefe 0..1 zur Minute [m] des Tages; null = dazu ist nichts aufgezeichnet. */
    fun depth(m: Int): Float? = curve?.at(m)
}

/** Ein vergangener Tag zum Zurückblättern; [night] = Nacht mit HRV und Ruhepuls. */
class PastDay(val day: DayRing.Day, val night: JSONObject?, /** false: Die Einheiten des Tages sind noch nicht geladen. */ val known: Boolean = true) {
    internal val data = DayRingData(day.sleep, day.done, emptyList(), DayRing.DAY, date = day.date, past = true)
}

/** Die sechs Tage vor [today], gestern zuerst; [nights] = Antwort von get_sleep. */
internal fun pastDays(today: java.time.LocalDate, items: Map<java.time.LocalDate, List<health.athletedata.app.RingDays.Item>>, nights: JSONObject?, hidden: List<health.athletedata.app.Hidden.Entry>): List<PastDay> =
    (1L..6L).map { n ->
        val d = today.minusDays(n); val night = nights?.optJSONArray("nights").objects().firstOrNull { it.optString("date").take(10) == d.toString() }
        PastDay(health.athletedata.app.RingDays.day(d, items[d].orEmpty(), night) { health.athletedata.app.Hidden.isHidden(it.id, d.toString(), it.name, hidden) }, night, items.containsKey(d))
    }

/** Kleiner Knopf in der Ecke: wechselt zwischen Kugeln und Tagesring. */
@Composable
internal fun RingSwitch(ring: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Box(modifier.offset(x = if (ring) 10.dp else 0.dp).size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (ring) t("Kugeln zeigen", "Show orbs") else t("Tagesring zeigen", "Show day ring")) { onChange(!ring) }, contentAlignment = Alignment.Center) {
        Icon(if (ring) Icons.Filled.BubbleChart else Icons.Filled.DataUsage, if (ring) t("Zu den Kugeln wechseln", "Switch to orbs") else t("Zum Tagesring wechseln", "Switch to day ring"), tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

/** Farbe eines Bogens – dieselbe im Ring, am Schild und in der Mitte. */
@Composable
private fun arcColor(a: DayRing.Arc) = if (a.kind == DayRing.Kind.SLEEP) StageLight else sport(a.sport.orEmpty()).color

/**
 * Der Tag als Ring: ein Strich je zehn Minuten. Außen steht, was war und was noch kommt – mit Zeichen und Uhrzeit direkt am Bogen.
 * Innen steht nur die Uhr. Die Mitte zeigt die Bereitschaft und nach einem Tipp auf einen Bogen, was dahinter steckt.
 */
@Composable
fun DayRingCard(r: JSONObject?, p: JSONObject?, sleep: JSONObject?, d: DayRingData, trainedToday: Boolean, provisional: Boolean, onSwitch: ((Boolean) -> Unit)?, onMetric: (KeyMetric) -> Unit, past: List<PastDay> = emptyList()) {
    val ctx = r?.optJSONObject("context"); val score = r.num("readiness_score"); val verdict = r.str("verdict"); val tsb = p.num("tsb")
    var info by remember { mutableStateOf<Info?>(null) }
    val asleep = sleep.num("asleep_min")
    // Der Ring baut sich einmal auf: vom Einschlafen im Uhrzeigersinn durch den Tag
    val build = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(Unit) { if (Motion.enabled) build.animateTo(1f, tween(1900, delayMillis = 120, easing = FastOutSlowInEasing)) else build.snapTo(1f) }
    val grow = remember { derivedStateOf { build.value } }; val full = remember { mutableFloatStateOf(1f) }
    // Seite 0 ist heute, nach rechts gewischt kommt gestern
    val pager = rememberPagerState { past.size + 1 }; val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        // Im Ring ist der Platz fest: Sehr große Schrift würde die Schilder ineinanderschieben. Alles steht auch in den Karten darunter
        val dens = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(dens.density, dens.fontScale.coerceAtMost(1.1f))) { Box(Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val side = minOf(maxWidth, 392.dp); val r1 = side / 2 - 43.dp
                // Nur so hoch wie nötig: Steht mittags nichts am Ring, bleibt unten kein Loch. Oben bleibt der Platz beim Blättern gleich, damit der Ring nicht hüpft
                val days = remember(d, past) { listOf(d) + past.map { it.data } }
                val spots = remember(days, r1) { days.map { x -> places(x, r1.value) } }
                val top = remember(spots) { days.indices.maxOf { reach(days[it], spots[it], r1.value, -1) }.dp }; val under = remember(spots) { days.indices.map { reach(days[it], spots[it], r1.value, 1).dp } }
                @Composable fun today() = RingBody(d, asleep, side, r1, top to under[0], grow) { inner -> Readiness(score, verdict, inner, grow) { info = Info.READINESS } }
                if (past.isEmpty()) today()
                else {
                    val below by animateDpAsState(under[pager.targetPage.coerceIn(under.indices)], if (Motion.enabled) tween(260) else snap(), label = "unten")
                    // Bis an den Bildschirmrand, sonst schneidet das Blättern die Schilder neben dem Ring ab
                    HorizontalPager(pager, Modifier.requiredWidth(maxWidth + 40.dp).height(top + below), reverseLayout = true, verticalAlignment = Alignment.Top) { i ->
                    if (i == 0) today() else past[i - 1].let { x -> RingBody(x.data, x.day.asleep, side, r1, top to under[i], full) { inner -> PastCenter(x.day, x.known, inner) } }
                } }
            }
            val shown = past.getOrNull(pager.currentPage - 1)
            if (shown != null) Column(Modifier.align(Alignment.TopStart)) {
                Text(if (pager.currentPage == 1) t("Gestern", "Yesterday") else shown.day.date.format(DateTimeFormatter.ofPattern("EEEE", I18n.locale)), color = TextPrimary, fontSize = 19.sp, lineHeight = 21.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
                Text(shown.day.date.format(DateTimeFormatter.ofPattern(if (I18n.en) "d MMM" else "d. MMM", I18n.locale)), color = TextSecondary, fontSize = TextSize.Caption, fontWeight = FontWeight.Medium)
            } else if (provisional) Pill(t("VORLÄUFIG", "PROVISIONAL"), RecYellow, Modifier.align(Alignment.TopStart))
            onSwitch?.let { RingSwitch(true, Modifier.align(Alignment.TopEnd), it) }
        } }
        Spacer(Modifier.height(10.dp))
        val shown = past.getOrNull(pager.currentPage - 1)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable fun value(label: String, v: String, unit: String?, dot: Color?, weight: Float, go: (() -> Unit)?) =
                Column(Modifier.weight(weight).clip(RoundedCornerShape(Corner.Bar)).then(if (go == null) Modifier else Modifier.clickable(onClick = go)).padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        dot?.let { Box(Modifier.size(7.dp).clip(CircleShape).background(it)); Spacer(Modifier.width(6.dp)) }
                        Text(label, color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(v, color = TextPrimary, fontSize = 25.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        if (unit != null && v != "–") Text(" $unit", color = TextSecondary, fontSize = 14.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            if (shown == null) {
                value(t("Schlaf", "Sleep"), asleep?.let { minutesToHm(it) } ?: "–", "h", StageLight, 1.15f) { onMetric(KeyMetric.SLEEP) }
                value("Form", tsb?.let { (if (it > 0) "+" else "") + it.fmt() } ?: "–", null, null, 0.9f) { info = Info.FORM }
                value("HRV", ctx.num("hrv")?.fmt() ?: "–", "ms", null, 1f) { onMetric(KeyMetric.HRV) }
                value(t("Ruhepuls", "Resting HR"), ctx.num("resting_hr")?.fmt() ?: "–", null, null, 1f) { onMetric(KeyMetric.RHR) }
            } else {
                value(t("Schlaf", "Sleep"), shown.day.asleep?.let { minutesToHm(it) } ?: "–", "h", StageLight, 1.15f, null)
                value(t("Training", "Training"), if (shown.day.trained > 0) minutesToHm(shown.day.trained.toDouble()) else "–", "h", null, 1.1f, null)
                value("HRV", shown.night.num("hrv_ms")?.fmt() ?: "–", "ms", null, 0.9f, null)
                value(t("Ruhepuls", "Resting HR"), shown.night.num("resting_hr")?.fmt() ?: "–", null, null, 1f, null)
            }
        }
        if (past.isNotEmpty()) {
            val now = remember(d, asleep) { DayRing.Day(d.date, d.sleep, d.done, d.plans, d.now, asleep) }
            WeekStrip(listOf(now) + past.map { it.day }, pager.currentPage) { i -> scope.launch { if (Motion.enabled) pager.animateScrollToPage(i) else pager.scrollToPage(i) } }
        }
        if (provisional && shown == null) Text(t("Die Nacht ist noch nicht komplett übertragen. Die Werte können sich in der nächsten Stunde noch ändern.",
            "Last night hasn't fully synced yet. The values may still change within the next hour."), color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
    }
    when (info) {
        Info.READINESS -> InfoDialog(Info.READINESS, score?.let { t("Heute: ${it.fmt()} – ${verdictLabel(verdict)}", "Today: ${it.fmt()} – ${verdictLabel(verdict)}") }) { info = null }
        Info.FORM -> InfoDialog(Info.FORM, formExtra(tsb, ctx, trainedToday)) { info = null }
        else -> {}
    }
}

/** Ein Ring mit seinen Schildern; [center] steht in der Mitte, bis ein Bogen angetippt wird. [room] = Platz nach oben und unten. */
@Composable
private fun RingBody(d: DayRingData, asleep: Double?, side: Dp, r1: Dp, room: Pair<Dp, Dp>, grow: State<Float>, center: @Composable (Dp) -> Unit) {
    val arcs = d.arcs; val inner = r1 * 1.18f; val first = d.sleep?.from ?: 0
    var picked by remember(arcs) { mutableStateOf<DayRing.Arc?>(null) }
    // Nach einer Weile steht wieder die Bereitschaft in der Mitte
    LaunchedEffect(picked) { if (picked != null) { delay(9000); picked = null } }
    val haptic = LocalHapticFeedback.current
    val pick: (DayRing.Arc?) -> Unit = { a -> if (a != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); picked = if (a == picked) null else a }
    val places = remember(d, r1) { places(d, r1.value) }
    Box(Modifier.fillMaxWidth().height(room.first + room.second)) {
        Box(Modifier.align(Alignment.TopCenter).wrapContentHeight(Alignment.Top, unbounded = true).offset(y = room.first - side / 2).size(side), contentAlignment = Alignment.Center) {
            Ring(d, d.plans, r1, first, grow, picked, places.last(), Modifier.size(side), pick, onEmpty = { picked = null })
            Labels(arcs, places, asleep, side, first, grow, picked, pick)
            // Erst ausblenden, dann einblenden – sonst stehen kurz zwei Zahlen übereinander
            AnimatedContent(picked, Modifier.width(inner), label = "mitte", transitionSpec = {
                if (Motion.enabled) fadeIn(tween(200, delayMillis = 110)) togetherWith fadeOut(tween(110)) else EnterTransition.None togetherWith ExitTransition.None
            }) { a ->
                Box(Modifier.width(inner).height(inner), contentAlignment = Alignment.Center) { if (a == null) center(inner) else ArcCenter(a, asleep, d.hasDepth, inner) { picked = null } }
            }
        }
    }
}

/** Mitte eines vergangenen Tages: wie viel trainiert wurde. */
@Composable
private fun PastCenter(d: DayRing.Day, known: Boolean, room: Dp) {
    Column(Modifier.semantics(mergeDescendants = true) {}.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!known) Text("…", color = TextSecondary, fontSize = (room.value * 0.30f).sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
        else if (d.done.isEmpty()) {
            Text(t("Ruhetag", "Rest day"), color = TextPrimary, fontSize = (room.value * 0.21f).sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        } else {
            Text(t("Training", "Training"), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false)
            val big = (room.value * 0.40f).sp
            Text(if (d.trained > 0) minutesToHm(d.trained.toDouble()) else "–", color = TextPrimary, fontSize = big, lineHeight = big, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(if (d.done.size == 1) d.done[0].title.ifBlank { sport(d.done[0].sport.orEmpty()).name } else t("${d.done.size} Einheiten", "${d.done.size} sessions"), color = TextSecondary, fontSize = 16.sp, lineHeight = 18.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Die Woche aus Ringen: sieben kleine Tage, rechts heute; ein Tipp blättert den großen Ring dorthin. */
@Composable
private fun WeekStrip(days: List<DayRing.Day>, selected: Int, onPick: (Int) -> Unit) {
    val dim = if (ThemeState.light) Color(0xFFA9AFBC) else Color(0xFF565C69)
    val colors = RingArt.Colors(lerp(Track, dim, 0.4f).toArgb(), dim.toArgb(), TextPrimary.toArgb(), TextSecondary.toArgb(), StageLight.toArgb(), ThemeState.light)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        days.indices.reversed().forEach { i ->
            val d = days[i]; val on = i == selected; val name = if (i == 0) t("Heute", "Today") else d.date.format(DateTimeFormatter.ofPattern("EE", I18n.locale)).trimEnd('.')
            val say = listOfNotNull(if (i == 0) t("Heute", "Today") else d.date.format(DateTimeFormatter.ofPattern(if (I18n.en) "EEEE d MMMM" else "EEEE, d. MMMM", I18n.locale)),
                if (d.trained > 0) t("${minutesToHm(d.trained.toDouble())} h Training", "${minutesToHm(d.trained.toDouble())} h training") else t("kein Training", "no training"),
                d.asleep?.let { t("${minutesToHm(it)} h Schlaf", "${minutesToHm(it)} h sleep") }).joinToString(", ")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(if (on) Track.copy(alpha = 0.75f) else Color.Transparent).clickable(role = Role.Tab) { onPick(i) }
                .clearAndSetSemantics { contentDescription = say; role = Role.Tab; this.selected = on; onClick { onPick(i); true } }.padding(top = 7.dp, bottom = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(41.dp)) { RingArt.draw(drawContext.canvas.nativeCanvas, center.x, center.y, size.minDimension / 2, d, colors, n = 48, inner = 0.60f, hand = false, bold = 0.74f) }
                Text(name, color = if (on) TextPrimary else TextSecondary, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Mitte im Normalfall: die Bereitschaft; die Zahl zählt mit dem Aufbau des Rings hoch. */
@Composable
private fun Readiness(score: Double?, verdict: String?, room: Dp, grow: State<Float>, onClick: () -> Unit) {
    val big = (room.value * 0.50f).sp
    Column(Modifier.clip(RoundedCornerShape(Corner.Card)).clickable(onClickLabel = t("Erklärung", "Explanation"), onClick = onClick).semantics(mergeDescendants = true) {}.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(t("Bereitschaft", "Readiness"), color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1, softWrap = false)
        val shown by remember(score) { derivedStateOf { score?.let { (it * (grow.value / 0.85f).coerceIn(0f, 1f)).roundToInt() } } }
        Text(shown?.toString() ?: "–", color = TextPrimary, fontSize = big, lineHeight = big, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        val word = when (verdict) { "go_hard" -> t("Bestens erholt", "Fully recovered"); "steady" -> t("Gut erholt", "Well recovered"); "easy" -> t("Eher locker", "Take it easy"); "rest" -> t("Erholung zuerst", "Recovery first"); else -> null }
        word?.let { Text(it, color = verdictColor(verdict), fontSize = 18.sp, lineHeight = 20.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2,
            modifier = Modifier.graphicsLayer { alpha = ((grow.value - 0.7f) / 0.3f).coerceIn(0f, 1f) }) }
    }
}

/** Mitte nach einem Tipp: was der Bogen bedeutet. */
@Composable
private fun ArcCenter(a: DayRing.Arc, asleep: Double?, depth: Boolean, room: Dp, onClose: () -> Unit) {
    val c = arcColor(a); val span = "${DayRing.clock(a.from)} – ${DayRing.clock(a.to)}"
    val top: String; val big: String; val line: String; val extra: String?
    when (a.kind) {
        DayRing.Kind.SLEEP -> { top = t("Schlaf", "Sleep"); big = minutesToHm(asleep ?: a.minutes.toDouble()) + " h"; line = span
            extra = if (depth) t("Lange Striche: tiefer Schlaf", "Long strokes: deep sleep") else null }
        DayRing.Kind.DONE -> { top = t("Erledigt", "Done"); big = if (a.minutes < 2) DayRing.clock(a.from) else prettyDuration(a.minutes.toDouble()); line = if (a.minutes < 2) "" else span
            extra = a.title.ifBlank { sport(a.sport.orEmpty()).name } }
        DayRing.Kind.PLANNED -> { top = t("Vorschlag", "Suggested"); big = DayRing.clock(a.from); line = prettyDuration(a.minutes.toDouble())
            extra = a.title.ifBlank { sport(a.sport.orEmpty()).name } }
    }
    Column(Modifier.clip(RoundedCornerShape(Corner.Card)).clickable(onClickLabel = t("Zurück zur Bereitschaft", "Back to readiness"), onClick = onClose).semantics(mergeDescendants = true) {}.padding(horizontal = 6.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(top, color = c, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        Text(big, color = TextPrimary, fontSize = (room.value * 0.25f).sp, lineHeight = (room.value * 0.28f).sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        if (line.isNotEmpty()) Text(line, color = TextPrimary, fontSize = 16.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        extra?.let { Text(it, color = TextSecondary, fontSize = TextSize.Caption, lineHeight = 15.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
    }
}

private fun dir(min: Float) = (min / DayRing.DAY * 2 * PI - PI / 2).let { Offset(cos(it).toFloat(), sin(it).toFloat()) }

private const val LABEL_W = 23f
private const val LABEL_H = 31f

/** Wo die Schilder stehen (in dp ab der Mitte): eines je Bogen, zuletzt „jetzt“. Zu nahe Schilder rücken auseinander, alle berühren den Ring nicht. */
private fun places(d: DayRingData, r1: Float): List<Offset> {
    val arcs = d.arcs
    val gap = (62f / (2 * PI.toFloat() * (r1 + 34f)) * DayRing.DAY).roundToInt()
    return DayRing.spread(arcs.map { it.from + it.minutes / 2 } + (if (d.past) emptyList() else listOf(d.now)), gap).mapIndexed { i, m ->
        val u = dir(m.toFloat()); val text = i == arcs.size
        u * (r1 + 9f + (if (text) 13f else LABEL_W) * kotlin.math.abs(u.x) + (if (text) 8f else LABEL_H) * kotlin.math.abs(u.y))
    }.ifEmpty { listOf(Offset.Zero) }
}

/** Wie weit der Ring mit allem, was daran steht, nach oben ([way] = -1) oder unten (+1) reicht, in dp. */
private fun reach(d: DayRingData, places: List<Offset>, r1: Float, way: Int): Float { val arcs = d.arcs; return     maxOf(r1 * 0.86f, places.mapIndexed { i, o -> o.y * way + if (i == arcs.size) 9f else LABEL_H }.max(),
        arcs.maxOfOrNull { a -> (a.from..a.from + a.minutes step 10).maxOf { dir(it.toFloat()).y * way * (r1 + 7f) } } ?: 0f) }

/** Die Schilder außen am Ring: Zeichen, Name und Uhrzeit. Gefüllt = war schon, gestrichelt = Vorschlag. */
@Composable
private fun Labels(arcs: List<DayRing.Arc>, places: List<Offset>, asleep: Double?, side: Dp, first: Int, grow: State<Float>, picked: DayRing.Arc?, onPick: (DayRing.Arc) -> Unit) {
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        arcs.forEachIndexed { i, a ->
            val c = arcColor(a); val planned = a.kind == DayRing.Kind.PLANNED; val on = picked == a
            val time = if (a.kind == DayRing.Kind.SLEEP) minutesToHm(asleep ?: a.minutes.toDouble()) + " h" else DayRing.clock(a.from)
            val name = if (a.kind == DayRing.Kind.SLEEP) t("Schlaf", "Sleep") else a.title.ifBlank { sport(a.sport.orEmpty()).name }
            val say = when (a.kind) {
                DayRing.Kind.SLEEP -> t("$name ${DayRing.clock(a.from)} bis ${DayRing.clock(a.to)}, $time", "$name ${DayRing.clock(a.from)} to ${DayRing.clock(a.to)}, $time")
                DayRing.Kind.DONE -> t("Erledigt $time: $name", "Done $time: $name"); DayRing.Kind.PLANNED -> t("Vorschlag $time: $name", "Suggested $time: $name")
            }
            val word = when (a.kind) { DayRing.Kind.SLEEP -> t("Schlaf", "Sleep"); DayRing.Kind.DONE -> sport(a.sport.orEmpty()).name; DayRing.Kind.PLANNED -> t("Vorschlag", "Suggested") }
            val icon = if (a.kind == DayRing.Kind.SLEEP) Icons.Filled.Bedtime else sport(a.sport.orEmpty()).icon
            val fade by animateFloatAsState(if (picked == null || on) 1f else 0.35f, if (Motion.enabled) tween(220) else snap(), label = "blass")
            Column(Modifier.offset(places[i].x.dp, places[i].y.dp).size(58.dp, 64.dp).graphicsLayer {
                // Das Schild springt auf, sobald der Aufbau seinen Bogen erreicht hat
                val g = DayRing.grown(grow.value, a.from + a.minutes / 2, first, 0.12f); val pop = 1f + 0.18f * sin(g * PI.toFloat())
                alpha = g * fade; scaleX = (0.5f + 0.5f * g) * pop; scaleY = scaleX
            }.clip(RoundedCornerShape(Corner.Tile)).clickable(role = Role.Button) { onPick(a) }.clearAndSetSemantics {
                contentDescription = say; role = Role.Button; selected = on; onClick(t("In der Mitte zeigen", "Show in the centre")) { onPick(a); true }
            }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(26.dp).drawBehind {
                    if (planned) drawCircle(c, size.minDimension / 2 - 0.8.dp.toPx(), style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.4.dp.toPx(), 2.6.dp.toPx()))))
                    else drawCircle(c)
                }, contentAlignment = Alignment.Center) { Icon(icon, null, tint = if (planned) c else if (ThemeState.light) Color.White else Color(0xFF0B0D10), modifier = Modifier.size(16.dp)) }
                Text(word, color = TextSecondary, fontSize = 12.sp, lineHeight = 15.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                Text(time, color = TextPrimary, fontSize = 14.sp, lineHeight = 15.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun Ring(d: DayRingData, open: List<DayRing.Arc>, outer: Dp, first: Int, grow: State<Float>, picked: DayRing.Arc?, nowAt: Offset, modifier: Modifier, onPick: (DayRing.Arc) -> Unit, onEmpty: () -> Unit) {
    val measurer = rememberTextMeasurer()
    val hour = TextStyle(color = TextSecondary, fontSize = 14.sp, fontFamily = NumberFont, fontWeight = FontWeight.SemiBold)
    val nowStyle = TextStyle(color = TextPrimary, fontSize = 14.sp, fontFamily = NumberFont, fontWeight = FontWeight.Bold)
    val quiet = Track; val past = if (ThemeState.light) Color(0xFFA9AFBC) else Color(0xFF565C69); val ink = TextPrimary
    val night = StageLight; val deep = StageDeep
    val arcs = d.arcs
    val colors = (d.done + open).associateWith { sport(it.sport.orEmpty()).color }
    val pulse: State<Float> = if (Motion.enabled) rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "puls") else remember { mutableFloatStateOf(0f) }
    val focus by animateFloatAsState(if (picked == null) 0f else 1f, if (Motion.enabled) tween(220) else snap(), label = "fokus")
    var last by remember { mutableStateOf(picked) }; if (picked != null) last = picked
    val day = d.date.format(DateTimeFormatter.ofPattern(if (I18n.en) "EEEE d MMMM" else "EEEE, d. MMMM", I18n.locale))
    val cd = if (d.past) t("$day als Ring.", "$day as a ring.") else t("Dein Tag als Ring, jetzt ist es ${DayRing.clock(d.now)}.", "Your day as a ring, it is now ${DayRing.clock(d.now)}.")
    Canvas(modifier.semantics { contentDescription = cd }.pointerInput(arcs) {
        detectTapGestures { p ->
            val v = p - Offset(size.width / 2f, size.height / 2f); val dist = hypot(v.x, v.y); val r1 = outer.toPx()
            val m = ((atan2(v.y, v.x) + PI / 2) / (2 * PI) * DayRing.DAY).roundToInt()
            val hit = if (dist > r1 * 0.70f && dist < r1 + 20.dp.toPx()) DayRing.at(Math.floorMod(m, DayRing.DAY), arcs) else null
            if (hit != null) onPick(hit) else onEmpty()
        }
    }) {
        val r1 = outer.toPx(); val r0 = r1 * 0.785f; val room = r1 - r0; val n = 144; val w = (2 * PI * r0 / n * 0.52).toFloat(); val b = grow.value
        drawCircle(quiet, r0 - 7.dp.toPx(), center, style = Stroke(1.dp.toPx()))
        for (i in 0 until n) {
            val m = i * 10 + 5; val u = dir(m.toFloat())
            val done = d.done.firstOrNull { it.covers(m) || it.minutes < 10 && m / 10 == it.from / 10 }; val plan = open.firstOrNull { it.covers(m) }; val asleep = d.sleep?.covers(m) == true
            var c = if (m <= d.now) past else quiet; var len = if (m <= d.now) 0.24f else 0.17f; var arc: DayRing.Arc? = null
            when {
                done != null -> { c = colors[done] ?: c; len = 1f; arc = done }
                plan != null -> {
                    // Der Vorschlag atmet leise: eine Welle läuft durch seine Striche
                    val wave = if (Motion.enabled) 0.5f + 0.5f * sin((pulse.value - (m - plan.from) / 240f) * 2 * PI.toFloat()) else 0.35f
                    c = (colors[plan] ?: c).copy(alpha = 0.40f + 0.22f * wave); len = 0.92f; arc = plan
                }
                asleep -> {
                    // Mit Garmins Verlauf zeigt die Länge die Schlaftiefe, sonst sind alle Striche gleich lang
                    val s = d.sleep!!; val z = d.depth(m)
                    len = if (!d.hasDepth) 0.74f else 0.30f + 0.70f * (z ?: 0.17f); c = lerp(night, deep, (((z ?: 0f) - 0.72f) / 0.28f).coerceIn(0f, 1f) * 0.55f); arc = s
                }
            }
            val g = DayRing.grown(b, m, first)
            // Farbige Striche federn beim Wachsen etwas über, ein angetippter Bogen steht vor den anderen
            if (arc != null) len *= 1f + 0.22f * sin(g * PI.toFloat())
            if (focus > 0f) { if (arc != null && arc == last) len *= 1f + 0.10f * focus else c = c.copy(alpha = c.alpha * (1f - 0.65f * focus)) }
            if (g > 0f) drawLine(c.copy(alpha = c.alpha * (g * 1.6f).coerceAtMost(1f)), center + u * r0, center + u * (r0 + room * len * g), w, StrokeCap.Round)
        }
        // Klammer außen: Diese Striche gehören zusammen und zum Schild darüber
        arcs.forEach { a ->
            val g = DayRing.grown(b, a.from + a.minutes / 2, first, 0.12f); val from = a.from / 10 * 10; val len = maxOf(10, (a.from + a.minutes + 9) / 10 * 10 - from)
            val c = (if (a.kind == DayRing.Kind.SLEEP) night else colors[a] ?: night).let { it.copy(alpha = g * (if (a.kind == DayRing.Kind.PLANNED) 0.6f else 0.9f) * if (a == last) 1f else 1f - 0.65f * focus) }
            val rr = r1 + 4.5.dp.toPx(); val mid = from + len / 2f
            drawArc(c, (mid - len / 2f * g) / DayRing.DAY * 360f - 90f, len * g / DayRing.DAY * 360f, false, center - Offset(rr, rr), androidx.compose.ui.geometry.Size(rr * 2, rr * 2), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
        }
        // Innen steht nur die Uhr
        listOf(0, 6, 12, 18).forEach { h ->
            val l = measurer.measure("$h", hour); drawText(l, topLeft = center + dir(h * 60f) * (r0 - 20.dp.toPx()) - Offset(l.size.width / 2f, l.size.height / 2f))
        }
        if (d.past) return@Canvas
        // Der Zeiger läuft beim Aufbau mit und bleibt bei „jetzt“ stehen
        val way = Math.floorMod(d.now - first, DayRing.DAY); val u = dir(first + minOf(way.toFloat(), b * 1.16f * DayRing.DAY)); val dot = center + u * (r0 - 7.dp.toPx())
        drawLine(ink, dot, center + u * (r1 + 4.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
        if (Motion.enabled && b >= 1f) drawCircle(ink.copy(alpha = 0.34f * (1f - pulse.value)), (4f + 9f * pulse.value).dp.toPx(), dot)
        drawCircle(ink, 4.dp.toPx(), dot)
        val seen = ((b * 1.16f - way / DayRing.DAY.toFloat()) / 0.08f).coerceIn(0f, 1f)
        if (seen > 0f) { val l = measurer.measure(t("jetzt", "now"), nowStyle)
            drawText(l, alpha = seen, topLeft = center + Offset(nowAt.x.dp.toPx(), nowAt.y.dp.toPx()) - Offset(l.size.width / 2f, l.size.height / 2f)) }
    }
}
