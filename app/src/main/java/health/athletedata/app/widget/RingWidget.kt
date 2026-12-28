package health.athletedata.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import health.athletedata.app.DayRing
import health.athletedata.app.DiskCache
import health.athletedata.app.Hidden
import health.athletedata.app.MainActivity
import health.athletedata.app.MorningData
import health.athletedata.app.Pool
import health.athletedata.app.RingArt
import health.athletedata.app.Share
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Der heutige Tag aus dem App-Cache, ohne eigene Server-Abfrage. */
object RingWidgetSource {
    class Data(val day: DayRing.Day, val score: Int?)

    fun read(context: Context, today: LocalDate = LocalDate.now(), now: LocalTime = LocalTime.now()): Data {
        val cache = DiskCache(context)
        fun j(k: String) = cache.get(k)?.first?.let { runCatching { JSONObject(it) }.getOrNull() }
        val sleep = MorningData.sleepOfToday(j("sleep1")?.optJSONArray("nights")?.optJSONObject(0), today.toString())
        val hidden = Hidden.entries.value; val min = now.hour * 60 + now.minute; val act = j("activities")
        val ids = act?.optJSONArray("other_activities_on_date").let { a -> (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it)?.optString("source_activity_id")?.takeIf { s -> s.isNotBlank() } } }
        val details = ids.mapNotNull { id -> j("kcal_$id")?.let { id to it } }.toMap()
        val done = DayRing.done(act, details, today, { id, n -> Hidden.isHidden(id, today.toString(), n, hidden) })
        val open = DayRing.open(j("plan"), j("calendar"), Pool.load(appPrefs(context)), today, min, health.athletedata.app.Weather.wet(j("weather"), today)).mapNotNull { o -> o.start?.let { DayRing.Arc(it, o.minutes, DayRing.Kind.PLANNED, o.sport, o.title) } }
        // Die Bereitschaft von gestern gehört nicht in den Ring von heute
        val r = j("readiness")?.takeIf { x -> x.optString("as_of").let { it.isBlank() || it.take(10) == today.toString() } }
        return Data(DayRing.Day(today, DayRing.sleep(sleep), done, open, min, sleep?.optDouble("asleep_min")?.takeIf { !it.isNaN() }), r?.optDouble("readiness_score")?.takeIf { !it.isNaN() }?.toInt())
    }
}

/** Tagesring für den Startbildschirm: klein nur der Ring, breit mit den Zeiten daneben. */
class RingWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        health.athletedata.app.I18n.load(appPrefs(context))
        val d = RingWidgetSource.read(context)
        val px = (context.resources.displayMetrics.density * 150).toInt().coerceIn(200, 620)
        val ring = RingArt.widget(context, d.day, d.score, px)
        provideContent { RingContent(d, ring) }
    }
    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(230.dp, 110.dp)
    }
}

class RingWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = RingWidget() }

private val bg = Color(0xFF121418)
private val white = Color(0xFFFFFFFF)
private val grey = Color(0xFF8B929C)

@Composable
internal fun RingContent(d: RingWidgetSource.Data, ring: android.graphics.Bitmap) {
    val wide = LocalSize.current.width >= RingWidget.WIDE.width; val day = d.day
    val say = listOfNotNull(t("Dein Tag als Ring", "Your day as a ring"), d.score?.let { t("Bereitschaft $it", "Readiness $it") }).joinToString(", ")
    Box(GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(if (wide) 10.dp else 6.dp).clickable(actionStartActivity<MainActivity>()), contentAlignment = Alignment.Center) {
        if (!wide) Image(ImageProvider(ring), say, GlanceModifier.fillMaxSize())
        else Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Image(ImageProvider(ring), say, GlanceModifier.size(124.dp))
            Spacer(GlanceModifier.width(14.dp))
            Column(GlanceModifier.defaultWeight()) {
                val rows = buildList {
                    day.sleep?.let { add(Triple(it, t("Schlaf", "Sleep"), Share.hm(day.asleep ?: it.minutes.toDouble()) + " h")) }
                    day.done.forEach { add(Triple(it, name(it), if (it.minutes >= 2) DayRing.clock(it.from) + " · " + Share.hm(it.minutes.toDouble()) + " h" else DayRing.clock(it.from))) }
                    day.open.forEach { add(Triple(it, name(it), t("um ${DayRing.clock(it.from)}", "at ${DayRing.clock(it.from)}"))) }
                }.take(3)
                if (rows.isEmpty()) Text(t("Noch keine Daten für heute", "No data for today yet"), style = TextStyle(color = ColorProvider(grey), fontSize = 13.sp))
                rows.forEachIndexed { i, (a, name, value) ->
                    if (i > 0) Spacer(GlanceModifier.height(7.dp))
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        val c = Color(RingArt.dark.arc(a)); val planned = a.kind == DayRing.Kind.PLANNED
                        Box(GlanceModifier.width(4.dp).height(30.dp).cornerRadius(2.dp).background(if (planned) c.copy(alpha = 0.45f) else c)) {}
                        Spacer(GlanceModifier.width(9.dp))
                        Column {
                            Text(name, maxLines = 1, style = TextStyle(color = ColorProvider(grey), fontSize = 11.sp, fontWeight = FontWeight.Medium))
                            Text(value, maxLines = 1, style = TextStyle(color = ColorProvider(white), fontSize = 14.sp, fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}

/** „Rad“, „Laufen“ …; Vorschläge heißen so, damit sie nicht wie Termine wirken. */
private fun name(a: DayRing.Arc): String = (Share.sportNames[health.athletedata.app.WeekShareBuilder.sportKey(a.sport)] ?: a.title).let { if (a.kind == DayRing.Kind.PLANNED) t("$it, Vorschlag", "$it, suggested") else it }
