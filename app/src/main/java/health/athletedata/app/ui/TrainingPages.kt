package health.athletedata.app.ui

import androidx.compose.runtime.Composable
import health.athletedata.app.AppViewModel
import org.json.JSONObject

/** Trainings-Begleiter, Einheit nachtragen, Monatsplan, Soll und Ist, Planänderungen. */
internal val trainingPages: Map<String, ExtraPage> = mapOf()
internal fun trainingHits(): List<ExtraHit> = listOf()

// ---------- Einbauplätze ----------
/** Unter dem Wochenblatt im Plan. */
@Composable internal fun TrainingPlanSlot(vm: AppViewModel) {}
/** In einer geplanten Einheit [s]. */
@Composable internal fun TrainingSessionSlot(vm: AppViewModel, s: JSONObject) {}
/** Oben auf „Heute“, nur bei Bedarf. */
@Composable internal fun TrainingTodaySlot(vm: AppViewModel) {}
/** In einer erledigten Einheit; [json] = Antwort von get_activity_detail, [plan] = passende geplante Einheit. */
@Composable internal fun TrainingActivitySlot(vm: AppViewModel, json: JSONObject, plan: JSONObject?) {}
/** Über der Liste „Alle Einheiten“. */
@Composable internal fun TrainingListSlot(vm: AppViewModel) {}
