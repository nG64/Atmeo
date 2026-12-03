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
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import health.athletedata.app.Hydration
import health.athletedata.app.MainActivity
import health.athletedata.app.appPrefs
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToInt

private val bg = Color(0xFF121418)
private val white = Color(0xFFFFFFFF)
private val grey = Color(0xFF8B929C)
private val cyan = Color(0xFF38C6E0)

private fun open(where: String) = actionStartActivity<MainActivity>(actionParametersOf(androidx.glance.action.ActionParameters.Key<String>(MainActivity.EXTRA_OPEN) to where))

/** Was das Ernährungs-Widget zeigt; die App legt die Zahlen beim Laden der Ernährung ab. */
data class NutritionWidgetData(val kcal: Double?, val need: Double?, val protein: Double?, val proteinTarget: Double?, val drankMl: Int, val drinkGoalMl: Int?)

object NutritionWidgetSource {
    private const val KEY = "nutri_widget"

    fun save(context: Context, kcal: Double?, need: Double?, protein: Double?, proteinTarget: Double?, drinkGoalMl: Int?, today: LocalDate = LocalDate.now()) {
        val o = JSONObject().put("d", today.toString())
        kcal?.let { o.put("k", it) }; need?.let { o.put("n", it) }; protein?.let { o.put("p", it) }; proteinTarget?.let { o.put("pt", it) }; drinkGoalMl?.let { o.put("w", it) }
        appPrefs(context).edit().putString(KEY, o.toString()).apply()
    }

    fun read(context: Context, today: LocalDate = LocalDate.now()): NutritionWidgetData {
        val p = appPrefs(context)
        val o = runCatching { JSONObject(p.getString(KEY, "{}")!!) }.getOrNull()?.takeIf { it.optString("d") == today.toString() }
        fun d(k: String) = o?.takeIf { it.has(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
        val drank = Hydration.today(Hydration.loadEntries(p), today).sumOf { it.ml }
        // Ohne heutige Daten: gegessen 0, Bedarf und Trinkziel vom letzten Mal sind noch die beste Schätzung
        val last = runCatching { JSONObject(p.getString(KEY, "{}")!!) }.getOrNull()
        fun l(k: String) = last?.takeIf { it.has(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
        return NutritionWidgetData(d("k") ?: 0.0.takeIf { last != null }, d("n") ?: l("n"), d("p") ?: 0.0.takeIf { last != null }, d("pt") ?: l("pt"), drank, (d("w") ?: l("w"))?.toInt())
    }

    private fun Double.k() = String.format(health.athletedata.app.I18n.locale, "%,d", roundToInt())
    fun kcalLine(d: NutritionWidgetData) = d.kcal?.let { k -> k.k() + (d.need?.let { " / " + it.k() } ?: "") }
    fun proteinLine(d: NutritionWidgetData) = d.protein?.let { p -> "${p.roundToInt()}" + (d.proteinTarget?.let { " / ${it.roundToInt()} g" } ?: " g") }
    fun drinkLine(d: NutritionWidgetData) = Hydration.litres(d.drankMl) + (d.drinkGoalMl?.let { " / " + Hydration.litres(it) } ?: "") + " l"
}

class NutritionWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        health.athletedata.app.I18n.load(appPrefs(context))
        val d = NutritionWidgetSource.read(context)
        provideContent { NutritionContent(d) }
    }

    companion object {
        suspend fun refresh(context: Context) = runCatching { NutritionWidget().updateAll(context) }
    }
}

@Composable
private fun NutritionContent(d: NutritionWidgetData) {
    Row(GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight().clickable(open("nutrition"))) {
            Text(t("ERNÄHRUNG", "NUTRITION"), style = TextStyle(color = ColorProvider(grey), fontSize = 10.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(4.dp))
            @Composable fun line(label: String, v: String?, c: Color = white) = Row(GlanceModifier.fillMaxWidth()) {
                Text(label, style = TextStyle(color = ColorProvider(Color(0xFFC9CED6)), fontSize = 12.sp), modifier = GlanceModifier.defaultWeight())
                Text(v ?: "–", style = TextStyle(color = ColorProvider(c), fontSize = 13.sp, fontWeight = FontWeight.Bold))
            }
            line(t("Kalorien", "Calories"), NutritionWidgetSource.kcalLine(d))
            line(t("Eiweiß", "Protein"), NutritionWidgetSource.proteinLine(d))
            line(t("Trinken", "Drinks"), NutritionWidgetSource.drinkLine(d), cyan)
        }
        Spacer(GlanceModifier.width(10.dp))
        Box(GlanceModifier.size(44.dp).background(white).cornerRadius(14.dp).clickable(open("food")), contentAlignment = Alignment.Center) {
            Text("+", style = TextStyle(color = ColorProvider(bg), fontSize = 24.sp, fontWeight = FontWeight.Bold))
        }
    }
}

class NutritionWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NutritionWidget()
}
