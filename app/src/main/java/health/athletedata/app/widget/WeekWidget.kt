package health.athletedata.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import health.athletedata.app.DiskCache
import health.athletedata.app.I18n
import health.athletedata.app.MainActivity
import health.athletedata.app.PlanGlance
import health.athletedata.app.Ramps
import health.athletedata.app.appPrefs
import health.athletedata.app.objects
import health.athletedata.app.t
import health.athletedata.app.ui.minutesToHm
import org.json.JSONObject
import java.time.LocalDate

object WeekWidgetSource {
    /** null = Der Plan wurde noch nie geladen oder reicht nicht bis in diese Woche. */
    fun read(context: Context, today: LocalDate = LocalDate.now()): PlanGlance.Week? = runCatching {
        val s = DiskCache(context).get("plan_weeks")?.first ?: return null
        PlanGlance.week(JSONObject(s).optJSONArray("sessions").objects(), today).takeIf { !it.isEmpty }
    }.getOrNull()

    /** Sieben Balken mit Wochentagen: gefüllt = erledigt, blass = geplant, grau = ausgelassen. */
    fun bars(w: PlanGlance.Week, today: LocalDate, width: Int = 840, height: Int = 230): Bitmap {
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun minutes(l: List<JSONObject>) = l.sumOf { PlanGlance.minutes(it) ?: 0.0 }
        val max = w.days.maxOf { minutes(it.second) }.coerceAtLeast(1.0); val slot = width / 7f; val bar = slot * 0.52f; val base = height - 52f
        w.days.forEachIndexed { i, (d, list) ->
            val x = slot * i + slot / 2; val sum = minutes(list)
            if (list.isEmpty()) { p.color = 0xFF3A404A.toInt(); c.drawCircle(x, base - 8f, 6f, p) }
            else {
                val full = (base * (sum / max)).toFloat().coerceAtLeast(26f); var y = base
                c.save(); c.clipPath(Path().apply { addRoundRect(RectF(x - bar / 2, base - full, x + bar / 2, base), 14f, 14f, Path.Direction.CW) })
                list.sortedBy { if (it.optString("status") == "completed") 0 else 1 }.forEach { s ->
                    val h = (full * (if (sum > 0) (PlanGlance.minutes(s) ?: 0.0) / sum else 1.0 / list.size)).toFloat()
                    val col = Ramps.base(s.optString("sport").lowercase(), false) ?: 0xFF8B929C.toInt()
                    p.color = when (s.optString("status")) { "completed" -> col; "skipped" -> 0xFF3A404A.toInt(); else -> (col and 0xFFFFFF) or (0x66 shl 24) }
                    c.drawRect(x - bar / 2, y - h + 3f, x + bar / 2, y, p); y -= h
                }
                c.restore()
            }
            p.color = if (d == today) 0xFFFFFFFF.toInt() else 0xFF8B929C.toInt(); p.textSize = 32f; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = d == today
            c.drawText(health.athletedata.app.ui.shortWeekday("$d"), x, height - 8f, p)
        }
        return b
    }
}

/** „Deine Woche“ auf dem Startbildschirm: geschafft, geplant und ein Balken je Tag; ein Tipp öffnet den Plan. */
class WeekWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        I18n.load(appPrefs(context)); val today = LocalDate.now()
        val w = WeekWidgetSource.read(context, today); val bars = w?.let { WeekWidgetSource.bars(it, today) }
        provideContent { WeekContent(w, bars) }
    }
}

private val white = Color(0xFFFFFFFF); private val grey = Color(0xFF8B929C)

@Composable
internal fun WeekContent(w: PlanGlance.Week?, bars: Bitmap?) {
    val plan = actionStartActivity<MainActivity>(actionParametersOf(ActionParameters.Key<String>(MainActivity.EXTRA_OPEN) to "plan"))
    Column(GlanceModifier.fillMaxSize().background(Color(0xFF121418)).cornerRadius(20.dp).padding(horizontal = 14.dp, vertical = 12.dp).clickable(plan)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(t("DEINE WOCHE", "YOUR WEEK"), style = TextStyle(color = ColorProvider(grey), fontSize = 10.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.defaultWeight())
            w?.let { Text(when (it.left) { 0 -> t("nichts mehr offen", "nothing left"); 1 -> t("noch 1 Einheit", "1 session left"); else -> t("noch ${it.left} Einheiten", "${it.left} sessions left") }, style = TextStyle(color = ColorProvider(grey), fontSize = 11.sp)) }
        }
        if (w == null || bars == null) { Spacer(GlanceModifier.height(6.dp)); Text(t("Öffne in der App einmal den Plan, dann erscheint hier deine Woche.", "Open the plan in the app once and your week shows up here."), style = TextStyle(color = ColorProvider(grey), fontSize = 12.sp)); return@Column }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(minutesToHm(w.done), style = TextStyle(color = ColorProvider(white), fontSize = 24.sp, fontWeight = FontWeight.Bold))
            Text(t(" von ${minutesToHm(w.planned)} h", " of ${minutesToHm(w.planned)} h"), style = TextStyle(color = ColorProvider(grey), fontSize = 12.sp), modifier = GlanceModifier.padding(bottom = 3.dp))
        }
        Spacer(GlanceModifier.height(4.dp))
        Image(ImageProvider(bars), t("Training je Wochentag", "Training per weekday"), GlanceModifier.fillMaxWidth().defaultWeight(), ContentScale.Fit)
    }
}

class WeekWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekWidget()
}

suspend fun refreshWeekWidget(context: Context) { runCatching { WeekWidget().updateAll(context) } }
