package health.athletedata.app.widget

import health.athletedata.app.t
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import health.athletedata.app.DiskCache
import health.athletedata.app.MainActivity
import org.json.JSONObject
import java.time.LocalDate

/** Was das Widget zeigt – aus dem App-Cache gelesen, ohne eigene Server-Abfrage. */
data class WidgetData(
    val readiness: Int?, val verdict: String?, val sleepScore: Int?, val hrv: Int?,
    val nextTitle: String?, val nextWhen: String?, val asOf: String?,
)

object WidgetDataSource {
    private val verdicts get() = mapOf("go_hard" to t("Hart trainieren", "Train hard"), "steady" to t("Normales Training", "Normal training"), "easy" to t("Eher locker", "Take it easy"), "rest" to t("Erholung", "Recovery"))
    private val weekdays get() = if (health.athletedata.app.I18n.en) listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") else listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    fun read(context: Context, today: LocalDate = LocalDate.now()): WidgetData {
        val cache = DiskCache(context)
        fun j(k: String) = cache.get(k)?.first?.let { runCatching { JSONObject(it) }.getOrNull() }
        val r = j("readiness")
        val sleep = j("sleep1")?.optJSONArray("nights")?.optJSONObject(0)
        // nächste offene Einheit (heute oder später)
        val plan = j("plan_weeks") ?: j("plan")
        val sessions = plan?.optJSONArray("sessions")
        val next = (0 until (sessions?.length() ?: 0)).map { sessions!!.getJSONObject(it) }
            .filter { it.optString("sport") != "Rest" && it.optString("status") == "planned" && it.optString("date") >= today.toString() }
            .minByOrNull { it.optString("date") }
        val nextWhen = next?.optString("date")?.let { d ->
            val ld = runCatching { LocalDate.parse(d) }.getOrNull()
            when (ld) { null -> d; today -> t("heute", "today"); today.plusDays(1) -> t("morgen", "tomorrow"); else -> weekdays[ld.dayOfWeek.value - 1] + ", ${ld.dayOfMonth}.${ld.monthValue}." }
        }
        return WidgetData(
            r?.optDouble("readiness_score")?.takeIf { !it.isNaN() }?.toInt(),
            r?.optString("verdict")?.let { verdicts[it] },
            sleep?.optDouble("score")?.takeIf { !it.isNaN() }?.toInt(),
            r?.optJSONObject("context")?.optDouble("hrv")?.takeIf { !it.isNaN() }?.toInt(),
            next?.optString("title"), nextWhen, r?.optString("as_of"),
        )
    }
}

class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        health.athletedata.app.I18n.load(health.athletedata.app.appPrefs(context))
        val data = WidgetDataSource.read(context)
        val px = (context.resources.displayMetrics.density * 64).toInt()
        val orbR = OrbBitmap.render(context, (data.readiness ?: 0) / 100f, readinessColor(data.readiness).toArgbInt(), px, data.readiness?.toString() ?: "–", "%")
        val orbS = OrbBitmap.render(context, (data.sleepScore ?: 0) / 100f, 0xFF8E7DFF.toInt(), px, data.sleepScore?.toString() ?: "–", "%")
        provideContent { WidgetContent(data, orbR, orbS) }
    }

    companion object {
        /** Nach neuen Daten aufrufen (App-Start, Hintergrund-Check). */
        /** Aktualisiert beide Widgets (Heute und Countdown). */
        suspend fun refresh(context: Context) {
            runCatching { TodayWidget().updateAll(context) }
            CountdownWidget.refresh(context)
            refreshMoreWidgets(context)
        }
    }
}

private val bg = Color(0xFF121418)
private val white = Color(0xFFFFFFFF)
private val grey = Color(0xFF8B929C)
private val green = Color(0xFF1ED67A)
private val yellow = Color(0xFFFFC53D)
private val red = Color(0xFFFF4D57)
private val purple = Color(0xFF8E7DFF)

private fun readinessColor(v: Int?) = when { v == null -> grey; v >= 57 -> green; v >= 50 -> yellow; else -> red }
private fun Color.toArgbInt() = (0xFF shl 24) or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

@Composable
private fun WidgetContent(d: WidgetData, orbReadiness: android.graphics.Bitmap? = null, orbSleep: android.graphics.Bitmap? = null) {
    Column(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
            if (orbReadiness != null) {
                androidx.glance.Image(androidx.glance.ImageProvider(orbReadiness), t("Bereitschaft", "Readiness"), GlanceModifier.width(58.dp).height(58.dp))
                Spacer(GlanceModifier.width(6.dp))
            }
            if (orbSleep != null) {
                androidx.glance.Image(androidx.glance.ImageProvider(orbSleep), t("Schlaf", "Sleep"), GlanceModifier.width(44.dp).height(44.dp))
                Spacer(GlanceModifier.width(10.dp))
            }
            Column {
                Text(d.verdict ?: t("Noch keine Daten", "No data yet"), style = TextStyle(color = ColorProvider(white), fontSize = 13.sp, fontWeight = FontWeight.Medium))
                Text(listOfNotNull(t("Bereitschaft · Schlaf", "Readiness · sleep"), d.hrv?.let { "HRV $it ms" }).joinToString(" · "),
                    style = TextStyle(color = ColorProvider(grey), fontSize = 10.sp))
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        if (d.nextTitle != null) {
            Text(t("ALS NÄCHSTES · ${d.nextWhen?.uppercase() ?: ""}", "UP NEXT · ${d.nextWhen?.uppercase() ?: ""}"), style = TextStyle(color = ColorProvider(grey), fontSize = 10.sp, fontWeight = FontWeight.Bold))
            Text(d.nextTitle, maxLines = 2, style = TextStyle(color = ColorProvider(white), fontSize = 13.sp))
        } else {
            Text(t("Keine offene Einheit geplant", "No open session planned"), style = TextStyle(color = ColorProvider(grey), fontSize = 12.sp))
        }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
