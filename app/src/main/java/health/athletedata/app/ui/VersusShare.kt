package health.athletedata.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import health.athletedata.app.AppViewModel
import health.athletedata.app.PosterCards
import health.athletedata.app.RouteShape
import health.athletedata.app.Units
import health.athletedata.app.Versus
import health.athletedata.app.WeekShareBuilder
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private fun JSONObject.day(): LocalDate? = optJSONObject("activity")?.str("date")?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Teilen-Knopf im Vergleich: „Früher und heute“ für zwei Rad- oder Laufeinheiten mit Verlauf. */
@Composable
internal fun VersusShare(vm: AppViewModel, base: JSONObject, id: String?, source: String?, other: JSONObject) {
    val kind = WeekShareBuilder.sportKey(base.optJSONObject("activity")?.str("sportType"))
    if (kind != "ride" && kind != "run" || WeekShareBuilder.sportKey(other.optJSONObject("activity")?.str("sportType")) != kind) return
    val oid = other.optJSONObject("activity")?.str("sourceActivityId")
    val a = rememberStreamUi(vm, base, id, source).stream; val b = rememberStreamUi(vm, other, oid, null).stream
    if (a == null || b == null) return
    var open by remember(oid) { mutableStateOf(false) }
    IconButton(onClick = { open = true }) { Icon(Icons.Filled.Share, t("Vergleich teilen", "Share comparison"), tint = TextPrimary) }
    if (!open) return
    // Die Strecke gehört zur neueren Einheit; sie wird erst zum Teilen geladen
    val swap = (base.day() ?: LocalDate.MAX) < (other.day() ?: LocalDate.MIN); val now = if (swap) other else base; val nowId = if (swap) oid else id
    val act = now.optJSONObject("activity"); val gps = nowId != null && act?.num("startLat") != null
    if (gps) androidx.compose.runtime.LaunchedEffect(nowId) { vm.loadRoute(nowId!!, act?.str("source"), Units.seconds(act)) }
    val route = if (gps) vm.routeShapes.collectAsState().value[nowId] else emptyList()
    var show by rememberSaveable { mutableStateOf(true) }; var trimM by rememberSaveable { mutableIntStateOf(500) }
    val content = remember(now, a, b, route, show, trimM) { versusShareContent(if (swap) base else other, if (swap) a else b, now, if (swap) b else a, route, show, trimM) }
    ShareStudioDialog(content, extraKey = listOf(show, trimM, route?.size), onDismiss = { open = false }) {
        RouteOptions(route, show, trimM, map = false, mapFailed = false, onShow = { show = it }, onTrim = { trimM = it }, onMap = null)
    }
}

private fun versusOf(old: JSONObject, oldTrace: health.athletedata.app.RideStream.Data, now: JSONObject, y: health.athletedata.app.ActivityShare, lap: Boolean): Versus {
    val d0 = old.day() ?: LocalDate.now(); val d1 = now.day() ?: d0; val (then, today) = Versus.labels(d0, d1)
    fun min(o: JSONObject, d: health.athletedata.app.RideStream.Data?) = (Units.seconds(o.optJSONObject("activity")) ?: d?.duration?.toDouble() ?: 0.0) / 60
    return Versus(sharedActivity(old, null, false, 0, oldTrace), y, min(old, oldTrace), min(now, y.trace), Versus.apart(ChronoUnit.DAYS.between(d0, d1)), then, today, lap)
}

/** „Vergleich“ im Studio einer Einheit: gegen das letzte Mal auf derselben Strecke. */
internal fun lapCards(last: Pair<JSONObject, health.athletedata.app.RideStream.Data>?, now: JSONObject, share: (ShareSel) -> health.athletedata.app.ActivityShare): List<StudioCard> {
    if (last == null) return emptyList(); val name = t("Vergleich", "Comparison")
    return listOf(false, true).map { paper -> StudioCard(if (paper) t("$name hell", "$name light") else name, t("Gegen das letzte Mal auf derselben Strecke", "Against the last time on the same route"), if (paper) "lap_light" else "lap", map = false) { c, sel, f ->
        PosterCards.versus(c, versusOf(last.first, last.second, now, share(sel), true), paper, f.h) } }
}

/** „Duell“: beide Einheiten starten zugleich auf derselben Strecke; als Video läuft der Abstand live mit. */
internal fun duelCards(last: Pair<JSONObject, health.athletedata.app.RideStream.Data>?, now: JSONObject, share: (ShareSel) -> health.athletedata.app.ActivityShare): List<StudioCard> {
    if (last == null) return emptyList(); val name = t("Duell", "Duel")
    // Nur ein ehrliches Duell: Bei einer deutlich längeren oder kürzeren Runde sagt der Unterschied in der Gesamtzeit nichts
    val new = share(ShareSel(null, emptyList(), emptyList())).trace?.let { health.athletedata.app.SessionCompare.totalKm(it) } ?: return emptyList(); val old = health.athletedata.app.SessionCompare.totalKm(last.second)
    if (new <= 0 || Math.abs(old - new) / new > 0.03) return emptyList()
    fun set(sel: ShareSel) = versusOf(last.first, last.second, now, share(sel), true)
    if (health.athletedata.app.DuelCard.duel(set(ShareSel(null, emptyList(), emptyList()))) == null) return emptyList()
    return listOf(false, true).map { paper -> StudioCard(if (paper) t("$name hell", "$name light") else name, t("Zwei Punkte auf derselben Strecke, der Abstand läuft als Video live mit", "Two dots on the same route, the gap runs live as a video"), if (paper) "duel_light" else "duel", map = false, group = StudioGroup.ROUTE,
        film = { c, sel, f -> checkNotNull(health.athletedata.app.DuelCard.film(c, set(sel), paper, f.h)) }) { c, sel, f -> health.athletedata.app.DuelCard.card(c, set(sel), paper, f.h) } }
}

fun versusShareContent(old: JSONObject, oldTrace: health.athletedata.app.RideStream.Data, now: JSONObject, nowTrace: health.athletedata.app.RideStream.Data,
    route: List<RouteShape.Point>?, show: Boolean = true, trimM: Int = 500): ShareContent {
    val then = Versus.labels(old.day() ?: LocalDate.now(), now.day() ?: old.day() ?: LocalDate.now()).first; val today = Versus.labels(old.day() ?: LocalDate.now(), now.day() ?: old.day() ?: LocalDate.now()).second
    val y = sharedActivity(now, route, show, trimM, nowTrace)
    fun set(title: String?) = versusOf(old, oldTrace, now, y.copy(title = title ?: y.title), false)
    val head = set(null).headline()
    return ShareContent(key = "versus", dialogTitle = t("Vergleich teilen", "Share comparison"), title = y.title, stats = emptyList(),
        cards = posterCards { c, sel, paper, h -> PosterCards.versus(c, set(sel.title), paper, h) }, overlay = null,
        caption = { sel -> "${head.value} ${head.unit} ${head.text}\n" + listOfNotNull(sel.title, "$then → $today").joinToString(" · ") + "\n\n" + t("#Fortschritt #Ausdauersport", "#Progress #Endurance") })
}
