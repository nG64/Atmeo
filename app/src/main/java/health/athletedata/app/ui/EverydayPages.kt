package health.athletedata.app.ui

import androidx.compose.runtime.Composable
import health.athletedata.app.AppViewModel
import org.json.JSONObject

/** Muskelkarte, Einkaufsliste, Einsprechen, gemerkte Einheiten, Mitteilungen. */
internal val everydayPages: Map<String, ExtraPage> = mapOf()
internal fun everydayHits(): List<ExtraHit> = listOf()

// ---------- Einbauplätze ----------
/** Oben auf „Heute“, neben der Begrüßung. */
@Composable internal fun EverydayTodaySlot(vm: AppViewModel) {}
/** Auf „Ernährung → Heute“, ganz oben. */
@Composable internal fun EverydayFoodSlot(vm: AppViewModel) {}
/** Auf „Ernährung → Woche“, ganz oben. */
@Composable internal fun EverydayFoodWeekSlot(vm: AppViewModel) {}
/** In einer erledigten Einheit, direkt unter dem Kopf; [json] = Antwort von get_activity_detail. */
@Composable internal fun EverydayActivitySlot(vm: AppViewModel, json: JSONObject) {}
/** Oben auf „Fortschritt → Kraft“. */
@Composable internal fun EverydayStrengthSlot(vm: AppViewModel) {}
/** Über der Liste „Alle Einheiten“. */
@Composable internal fun EverydayListSlot(vm: AppViewModel) {}
