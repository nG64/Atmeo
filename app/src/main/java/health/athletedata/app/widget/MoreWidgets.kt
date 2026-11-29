package health.athletedata.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import health.athletedata.app.DayCheck
import health.athletedata.app.DiskCache
import health.athletedata.app.MainActivity
import health.athletedata.app.Pool
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate

private val bg = Color(0xFF121418)
private val white = Color(0xFFFFFFFF)
private val grey = Color(0xFF8B929C)
private val swim = Color(0xFF3FC1E8)
private val blue = Color(0xFF3D8BFF)

/** Öffnet die App an einer bestimmten Stelle (z. B. "plan", "season"). */
private fun open(where: String) = actionStartActivity<MainActivity>(actionParametersOf(androidx.glance.action.ActionParameters.Key<String>(MainActivity.EXTRA_OPEN) to where))

// ---------- Nächste Einheit ----------

data class NextSession(val title: String, val whenText: String, val time: String?, val duration: String?, val poolHint: String?)

object NextSessionSource {
    fun read(context: Context, today: LocalDate = LocalDate.now()): NextSession? {
        val d = WidgetDataSource.read(context, today)
        val title = d.nextTitle ?: return null
        val cache = DiskCache(context)
        fun j(k: String) = cache.get(k)?.first?.let { runCatching { JSONObject(it) }.getOrNull() }
        val plan = j("plan_weeks") ?: j("plan")
        val arr = plan?.optJSONArray("sessions")
        val s = (0 until (arr?.length() ?: 0)).map { arr!!.getJSONObject(it) }
            .filter { it.optString("sport") != "Rest" && it.optString("status") == "planned" && it.optString("date") >= today.toString() }
            .minByOrNull { it.optString("date") }
        val date = s?.optString("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // Uhrzeit aus dem Kalender (Plan-Spiegelung), sonst keine
        val time = date?.let { dd -> DayCheck.events(j("calendar"), dd).firstOrNull { it.plan }?.start?.let { Pool.fmt(it) } }
        val min = s?.optDouble("targetDurationMin")?.takeIf { !it.isNaN() }?.toInt()
        val dur = min?.let { if (it >= 60) "${it / 60}:${"%02d".format(it % 60)} h" else "$it min" }
        val pool = if (s?.optString("sport").equals("Swim", true) && date != null)
            Pool.slotsOn(Pool.load(appPrefs(context)), date).firstOrNull()?.let { t("Bad offen ${it.text}", "Pool open ${it.text}") } else null
        return NextSession(title.substringBefore(" – "), d.nextWhen ?: "", time, dur, pool)
    }
}

class NextSessionWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        health.athletedata.app.I18n.load(appPrefs(context))
        val n = NextSessionSource.read(context)
        provideContent { NextContent(n) }
    }
}

@Composable
private fun NextContent(n: NextSession?) {
    Column(GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(12.dp).clickable(open("plan"))) {
        Text(t("NÄCHSTE EINHEIT", "NEXT SESSION"), style = TextStyle(color = ColorProvider(grey), fontSize = 10.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.height(4.dp))
        if (n == null) {
            Text(t("Keine offene Einheit geplant", "No open session planned"), style = TextStyle(color = ColorProvider(grey), fontSize = 12.sp))
            return@Column
        }
        Text(n.title, maxLines = 2, style = TextStyle(color = ColorProvider(white), fontSize = 15.sp, fontWeight = FontWeight.Bold))
        Text(listOfNotNull(n.whenText.replaceFirstChar { it.uppercase() }, n.time, n.duration).joinToString(" · "),
            style = TextStyle(color = ColorProvider(Color(0xFFC9CED6)), fontSize = 11.sp))
        n.poolHint?.let { Text("🏊 $it", style = TextStyle(color = ColorProvider(swim), fontSize = 11.sp)) }
    }
}

class NextSessionWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextSessionWidget()
}

// ---------- Mini-Countdown ----------

class MiniCountdownWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        health.athletedata.app.I18n.load(appPrefs(context))
        val c = CountdownDataSource.read(context)
        provideContent { MiniContent(c) }
    }
}

@Composable
private fun MiniContent(c: CountdownData?) {
    Column(GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(12.dp).clickable(open("season"))) {
        Text(t("COUNTDOWN", "COUNTDOWN"), style = TextStyle(color = ColorProvider(grey), fontSize = 10.sp, fontWeight = FontWeight.Bold))
        if (c == null) {
            Text(t("Öffne die App einmal, damit dein Zielrennen geladen wird.", "Open the app once so your goal race is loaded."), style = TextStyle(color = ColorProvider(grey), fontSize = 11.sp))
            return@Column
        }
        Text("${c.days.coerceAtLeast(0)}", style = TextStyle(color = ColorProvider(white), fontSize = 32.sp, fontWeight = FontWeight.Bold))
        Text(listOfNotNull(t("Tage", "days"), c.ctl?.let { ctl -> c.target?.let { tg -> t("Fitness ${ctl.toInt()}/${tg.toInt()}", "Fitness ${ctl.toInt()}/${tg.toInt()}") } }).joinToString(" · "),
            style = TextStyle(color = ColorProvider(Color(0xFFC9CED6)), fontSize = 11.sp))
        val p = if (c.ctl != null && c.target != null && c.target > 0) (c.ctl / c.target).toFloat().coerceIn(0f, 1f) else 0f
        Spacer(GlanceModifier.height(6.dp))
        LinearProgressIndicator(p, GlanceModifier.fillMaxWidth().height(6.dp), color = ColorProvider(blue), backgroundColor = ColorProvider(Color(0xFF262A31)))
    }
}

class MiniCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MiniCountdownWidget()
}

/** Aktualisiert die beiden zusätzlichen Widgets. */
suspend fun refreshMoreWidgets(context: Context) {
    runCatching { NextSessionWidget().updateAll(context) }
    runCatching { MiniCountdownWidget().updateAll(context) }
}
