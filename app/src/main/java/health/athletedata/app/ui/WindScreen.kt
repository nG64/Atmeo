package health.athletedata.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import health.athletedata.app.*
import org.json.JSONObject
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Eine Runde zur Auswahl. [points] null = wird geladen, leer = ohne GPS. */
internal class WindRoute(val key: String, val name: String, val km: Double, val run: Boolean, val points: List<RouteShape.Point>?, val watts: Double? = null)

@Composable
internal fun WindScreen(vm: AppViewModel, arg: String, onBack: () -> Unit) {
    val forecast by vm.forecast.collectAsState(); val shapes by vm.routeShapes.collectAsState(); val perf by vm.perf.collectAsState(); val season by vm.season.collectAsState()
    val favorites by RouteLog.favorites.collectAsState()
    var list by remember { mutableStateOf<List<Pair<Progress.Route, RouteBook.Item?>>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(arg) }
    LaunchedEffect(Unit) {
        vm.loadWeather(); vm.loadPerf(); vm.loadSeason()
        runCatching {
            val o = vm.rideKit.activities(); val items = RouteBook.items(o)
            list = Progress.routes(o).map { r -> r to r.rides.reversed().firstNotNullOfOrNull { x -> items.firstOrNull { it.date == x.date && it.name == r.name } } }.filter { it.second != null }
        }.onFailure { failed = true; list = emptyList() }
    }
    val routes = remember(list, favorites) {
        val l = list.orEmpty(); RouteLog.sort(l.map { it.first }, favorites).take(6).mapNotNull { r -> l.firstOrNull { it.first == r } }
    }
    fun key(r: Progress.Route) = "${r.name}|${r.km.roundToInt()}"
    val sel = routes.firstOrNull { key(it.first) == selected } ?: routes.firstOrNull()
    LaunchedEffect(sel?.second?.id) { sel?.second?.let { vm.loadRoute(it.id, it.source, it.seconds) } }
    val ftp = TriEstimate.ftp(perf)
    val weight = remember(season) { vm.rideKit.weight() }
    val bike by vm.rideKit.tyres.collectAsState()
    WindContent(
        routes.map { (r, x) -> WindRoute(key(r), r.name, r.km, r.run, shapes[x!!.id], if (r.run) null else r.rides.mapNotNull { it.avgWatts }.takeLast(5).takeIf { it.isNotEmpty() }?.average() ?: ftp?.times(0.7)) },
        sel?.let { key(it.first) }.orEmpty(), { selected = it }, vm.rideKit.withWind(forecast), (bike.riderKg ?: weight)?.plus(bike.bikeKg), LocalDateTime.now(),
        if (failed) t("Deine Runden konnten nicht geladen werden.", "Your routes couldn't be loaded.") else if (list == null) t("Runden werden geladen …", "Loading routes …") else null, onBack)
}

@Composable
internal fun WindContent(routes: List<WindRoute>, selected: String, onSelect: (String) -> Unit, forecast: JSONObject?, massKg: Double?, now: LocalDateTime, note: String?, onBack: () -> Unit) =
    ExtraFrame(t("Wind auf deiner Runde", "Wind on your loop"), onBack) {
        val wind = remember(forecast) { WindLoop.current(forecast) }
        val calm = remember(forecast, now) { WindLoop.calmest(forecast, now) }
        val r = routes.firstOrNull { it.key == selected }
        if (routes.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            routes.forEach { x -> RideChip("${x.name} · ${x.km.fmt()} km", x.key == selected) { onSelect(x.key) } }
        }
        val pts = r?.points
        if (r == null) DarkCard { RideText(note ?: t("Noch keine wiederkehrende Runde gefunden. Ab drei Einheiten auf derselben Strecke erscheint sie hier.", "No recurring loop yet. It appears after three sessions on the same route.")) }
        else if (pts == null) DarkCard { RideText(t("Strecke wird geladen …", "Loading route …")) }
        else if (pts.size < 2) DarkCard { RideText(t("Zu dieser Runde ist keine GPS-Strecke zu bekommen.", "There is no GPS route for this loop.")) }
        if (wind == null) DarkCard { RideText(t("Gerade gibt es keine Windrichtung. Deshalb keine Empfehlung.", "No wind direction available right now, so no recommendation.")) }

        if (r != null && pts != null && pts.size > 1 && wind != null) {
            val closed = remember(pts) { WindLoop.closed(pts) }
            val windy = wind.kmh >= WindLoop.CALM
            val dir = remember(pts, wind) { if (closed && windy) WindLoop.better(pts, wind.from) else 0 }
            val left = remember(pts) { WindLoop.leftward(pts) }
            fun name(forward: Boolean) = when (left?.let { it == forward }) { true -> t("Links herum", "Anticlockwise"); false -> t("Rechts herum", "Clockwise"); null -> if (forward) t("Wie gewohnt", "As usual") else t("Andersherum", "Reversed") }
            val way = if (dir < 0) remember(pts) { pts.reversed() } else pts
            DarkCard {
                WindMap(way, wind.from)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(t("Gegenwind", "Headwind") to RecRed, t("Rückenwind", "Tailwind") to RecGreen, t("Seite", "Side") to TextSecondary, "Start" to TextPrimary).forEach { (n, c) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(6.dp))
                            Text(n, color = TextSecondary, fontSize = TextSize.Caption)
                        }
                    }
                }
            }
            DarkCard {
                RideTitle(when {
                    !windy -> t("Heute egal", "Doesn't matter today")
                    !closed -> t("Hin- und Rückweg", "Out and back")
                    dir == 0 -> t("Die Richtung ist fast egal", "Direction hardly matters")
                    else -> t("Fahr ${name(dir > 0).lowercase()}", "Go ${name(dir > 0).lowercase()}")
                })
                Spacer(Modifier.height(6.dp))
                fun pct(v: Double) = "${(v * 100).roundToInt()} %"
                RideText(when {
                    !windy -> t("Der Wind ist schwach. Nimm die Richtung, die dir lieber ist.", "The wind is light. Pick whichever direction you like.")
                    !closed -> t("Hinweg: ${pct(WindLoop.share(pts, wind.from, WindLoop.Kind.HEAD))} Gegenwind, ${pct(WindLoop.share(pts, wind.from, WindLoop.Kind.TAIL))} Rückenwind. Rückweg: umgekehrt.",
                        "Out: ${pct(WindLoop.share(pts, wind.from, WindLoop.Kind.HEAD))} headwind, ${pct(WindLoop.share(pts, wind.from, WindLoop.Kind.TAIL))} tailwind. Back: the other way round.")
                    dir == 0 -> t("Beide Richtungen haben auf dem Heimweg ähnlich viel Wind von vorn und hinten.", "Both directions get a similar mix on the way home.")
                    else -> t("So hast du auf dem letzten Drittel mehr Rückenwind.", "That gives you more tailwind on the last third.")
                })
                if (closed && windy) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(true, false).forEach { fw ->
                            val p = if (fw) pts else pts.asReversed()
                            val on = dir != 0 && fw == (dir > 0)
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(Corner.Tile)).background(CardBg2)
                                .border(1.5.dp, if (on) Accent else Color.Transparent, RoundedCornerShape(Corner.Tile)).padding(12.dp)) {
                                Text(name(fw), color = TextPrimary, fontSize = TextSize.Footnote)
                                RideNumber(pct(WindLoop.share(p, wind.from, WindLoop.Kind.TAIL, 2.0 / 3)), size = androidx.compose.ui.unit.TextUnit(26f, androidx.compose.ui.unit.TextUnitType.Sp), color = if (on) TextPrimary else TextSecondary)
                                Text(t("Rückenwind am Ende", "tailwind at the end"), color = TextSecondary, fontSize = TextSize.Caption)
                            }
                        }
                    }
                }
                if (!r.run && r.watts != null && massKg != null) {
                    val both = remember(way, r.watts, massKg, wind) { WindLoop.seconds(way, r.watts, massKg, wind.kmh, wind.from) to WindLoop.seconds(way, r.watts, massKg, 0.0, wind.from) }
                    val extra = ((both.first - both.second) / 60).roundToInt()
                    val time = minutesToHm(both.first / 60).let { if (':' in it) "$it h" else it }
                    if (closed) RideText(t("Geschätzt $time bei ${r.watts.fmt()} W, ${if (extra >= 0) "+$extra" else "$extra"} min gegenüber Windstille (ohne Höhenmeter).",
                        "About $time at ${r.watts.fmt()} W, ${if (extra >= 0) "+$extra" else "$extra"} min compared with still air (ignoring climbs)."), Modifier.padding(top = 10.dp))
                }
            }
        }
        if (wind != null) DarkCard {
            Caps(t("Für die nächsten Stunden", "Next few hours"))
            Spacer(Modifier.height(6.dp))
            IconLine(Sym.Wind, t("Gerade aus ${WindLoop.compass(wind.from)}, ${wind.kmh.fmt()} km/h", "Right now from the ${WindLoop.compass(wind.from)}, ${wind.kmh.fmt()} km/h") + (wind.gust?.let { t(", Böen ${it.fmt()} km/h", ", gusts ${it.fmt()} km/h") } ?: ""), TextPrimary)
            calm?.let { (at, v) ->
                Spacer(Modifier.height(8.dp))
                IconLine(Sym.Watch, t("Am ruhigsten: ${if (at.toLocalDate() != now.toLocalDate()) "morgen " else ""}${at.hour}–${at.hour + 2} Uhr, etwa ${v.fmt()} km/h",
                    "Calmest: ${if (at.toLocalDate() != now.toLocalDate()) "tomorrow " else ""}${at.hour}:00–${at.hour + 2}:00, about ${v.fmt()} km/h"), TextPrimary)
            }
        }
    }

@Composable
private fun WindMap(points: List<RouteShape.Point>, from: Double) {
    val kinds = remember(points, from) { WindLoop.kinds(points, from) }
    val head = RecRed; val tail = RecGreen; val side = TextSecondary; val faint = TextSecondary.copy(alpha = 0.22f); val start = TextPrimary; val hole = CardBg
    val label = t("Deine Runde, eingefärbt nach Gegen-, Rücken- und Seitenwind", "Your loop, coloured by head, tail and side wind")
    Canvas(Modifier.fillMaxWidth().height(220.dp).semantics { contentDescription = label }) {
        // Windpfeile zeigen, wohin er weht
        val a = (from + 180) * PI / 180
        val dir = Offset(sin(a).toFloat(), -cos(a).toFloat()); val across = Offset(-dir.y, dir.x)
        for (row in 0..3) for (col in 0..4) {
            val s = Offset(size.width * (0.04f + col * 0.22f + if (row % 2 == 1) 0.08f else 0f), size.height * (0.1f + row * 0.26f))
            val e = s + dir * 22.dp.toPx()
            drawLine(faint, s, e, 1.dp.toPx(), StrokeCap.Round)
            drawLine(faint, e, e - dir * 7.dp.toPx() + across * 4.dp.toPx(), 1.dp.toPx(), StrokeCap.Round)
            drawLine(faint, e, e - dir * 7.dp.toPx() - across * 4.dp.toPx(), 1.dp.toPx(), StrokeCap.Round)
        }
        val xy = RouteShape.project(points, size.width, size.height, 10.dp.toPx()).map { Offset(it.first, it.second) }
        for (i in 1 until xy.size) drawLine(when (kinds[i - 1]) { WindLoop.Kind.HEAD -> head; WindLoop.Kind.TAIL -> tail; else -> side }, xy[i - 1], xy[i], 4.5.dp.toPx(), StrokeCap.Round)
        drawCircle(start, 8.dp.toPx(), xy.first()); drawCircle(hole, 4.dp.toPx(), xy.first())
    }
}
