package health.athletedata.app.ui

import androidx.compose.material.icons.filled.Restaurant
import health.athletedata.app.objects

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import health.athletedata.app.AppViewModel
import health.athletedata.app.Load
import health.athletedata.app.Nutrition
import health.athletedata.app.t
import org.json.JSONObject
import java.time.LocalDate

/** Eigener Tab „Ernährung“: Heute, Woche (Kohlenhydrat-Plan) und Trend. */
@Composable
fun NutritionScreen(vm: AppViewModel, modifier: Modifier) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val today by vm.today.collectAsState()
    val ui = NutritionUi(vm.nutrition.collectAsState().value, vm.recentFood.collectAsState().value, vm.favorites.collectAsState().value,
        onLog = { f, m, fav, cb -> vm.logFood(f, m, fav, cb) }, onRemoveFavorite = vm::removeFavorite,
        onUpdate = { id, f, cb -> vm.updateFood(id, f, cb) }, onDelete = { id, cb -> vm.deleteFood(id, cb) },
        frequent = vm.frequentFood.collectAsState().value, openSheet = vm.foodOpen.collectAsState().value, onSheetOpened = { vm.foodOpen.value = false })
    val raceWeek by vm.raceWeek.collectAsState()
    val trend by vm.nutritionTrend.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadNutritionTrend() }
    // Die Ränder der App (Titel- und Navigationsleiste) gelten auch hier
    androidx.compose.foundation.layout.Box(modifier.fillMaxSize()) {
        PullRefresh(vm.nutritionRefreshing.collectAsState().value, { vm.refreshNutrition() }) {
            val drinks by vm.drinks.collectAsState()
            val hydration = HydrationUi(vm.hydrationGoal.collectAsState().value, health.athletedata.app.Hydration.today(drinks),
                vm.drinkSizes.collectAsState().value, vm.hydrationTip.collectAsState().value,
                vm::addDrink, vm::undoDrink, vm::addDrinkSize, vm::removeDrinkSize)
            NutritionContent(section, { section = it }, ui, (today as? Load.Ok)?.value?.plan, raceWeek, trend, hydration = hydration)
        }
    }
}

@Composable
fun NutritionContent(
    section: Int, onSection: (Int) -> Unit, ui: NutritionUi, plan: JSONObject?,
    raceWeek: RaceWeekUi? = null, trend: List<Nutrition.TrendWeek> = emptyList(),
    today: LocalDate = LocalDate.now(), hour: Int = java.time.LocalTime.now().hour, openExplain: String? = null,
    hydration: HydrationUi? = null,
) {
    Column(Modifier.fillMaxSize()) {
        SegmentedTabs(listOf(t("Heute", "Today"), t("Woche", "Week"), "Trend"), section, onSection, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp))
        CardScroll {
            when (section) {
                0 -> {
                    LocalVm.current?.let { EverydayFoodSlot(it) }
                    raceWeek?.takeIf { it.carbLoad.isNotEmpty() }?.let { rw -> CarbLoadCard(rw, today) }
                    NutritionToday(ui, today, hour, openExplain)
                    hydration?.let { HydrationCard(it) }
                    // Trend auch hier unten, damit er nicht hinter dem Knopf „Trend“ versteckt ist
                    if (trend.any { it.eaten != null }) NutritionTrendCard(trend, null)
                }
                1 -> { LocalVm.current?.let { EverydayFoodWeekSlot(it) }; WeekCarbs(plan, today) }
                else -> {
                    if (trend.none { it.eaten != null }) EmptyCard(androidx.compose.material.icons.Icons.Filled.Restaurant, t("Noch keine Wochen mit Einträgen", "No weeks with entries yet"),
                        t("Sobald du Mahlzeiten einträgst, siehst du hier Bilanz, Gewicht, Eiweiß und Kohlenhydrate über 8 Wochen.",
                            "Once you log meals you'll see balance, weight, protein and carbs over 8 weeks here."))
                    else {
                        NutritionTrendCard(trend, null)
                        if (trend.count { it.eaten != null } < 3) Text(t("Wenige Wochen mit Einträgen – der Trend wird mit der Zeit aussagekräftiger.",
                            "Only a few weeks with entries – the trend becomes more meaningful over time."), color = TextSecondary, fontSize = TextSize.Caption, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CarbLoadCard(rw: RaceWeekUi, today: LocalDate) {
    DarkCard {
        Caps(t("Carb-Loading · ${rw.race.name}", "Carb loading · ${rw.race.name}"))
        Spacer(Modifier.height(6.dp))
        rw.carbLoad.forEach { (d, g) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, health.athletedata.app.I18n.locale) + " · 10 g/kg",
                    color = if (d == today) RecGreen else TextPrimary, fontSize = TextSize.Footnote, modifier = Modifier.weight(1f))
                Text("$g g", color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Kohlenhydrat-Plan der nächsten 7 Tage aus dem Trainingsplan. */
@Composable
fun WeekCarbs(plan: JSONObject?, today: LocalDate) {
    val arr = plan?.optJSONArray("sessions")
    val sessions = arr.objects()
    fun day(d: LocalDate) = sessions.filter { it.optString("date") == d.toString() && it.optString("sport") != "Rest" }
    fun mins(d: LocalDate) = day(d).sumOf { it.optDouble("targetDurationMin").takeIf { v -> !v.isNaN() } ?: 0.0 }
    DarkCard {
        Caps(t("Kohlenhydrate · nächste 7 Tage", "Carbs · next 7 days"))
        Spacer(Modifier.height(6.dp))
        (0..6).map { today.plusDays(it.toLong()) }.forEach { d ->
            val hard = day(d.plusDays(1)).any { s -> health.athletedata.app.Workout.segments(s).filter { it.intensity >= 4 }.sumOf { it.seconds } >= 600 }
            val (lv, g, why) = Nutrition.carbLevel(mins(d), mins(d.plusDays(1)), hard)
            val what = day(d).joinToString(" + ") { it.optString("title").substringBefore(" – ").take(28) }.ifBlank { t("Ruhetag", "Rest day") }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text((if (d == today) t("Heute", "Today") else d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, health.athletedata.app.I18n.locale)) +
                        " · " + Workout2.duration(mins(d)), color = TextPrimary, fontSize = TextSize.Footnote, fontWeight = FontWeight.SemiBold)
                    Text(what + if (why) t(" · morgen viel", " · big day tomorrow") else "", color = TextSecondary, fontSize = TextSize.Caption, maxLines = 1)
                }
                CarbPill(lv, g, why)
            }
        }
        Text(t("Am Vortag langer oder harter Einheiten mehr, an Ruhetagen weniger. Die Verpflegung während langer Einheiten siehst du bei der jeweiligen Einheit.",
            "More on the day before long or hard sessions, less on rest days. Fueling during long sessions is shown with each session."),
            color = TextSecondary, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
    }
}

private object Workout2 {
    fun duration(min: Double) = if (min <= 0) "–" else if (min < 60) "${min.toInt()} min" else "${(min / 60).toInt()}:${"%02d".format((min % 60).toInt())} h"
}
