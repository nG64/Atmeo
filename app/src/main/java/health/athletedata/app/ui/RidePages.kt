package health.athletedata.app.ui

import androidx.compose.runtime.Composable
import health.athletedata.app.AppViewModel
import org.json.JSONObject

/** Anstiege, eigene Abschnitte, Reifendruck, Wind auf der Runde, Testtag. */
internal val ridePages: Map<String, ExtraPage> = mapOf()
internal fun rideHits(): List<ExtraHit> = listOf()

// ---------- Einbauplätze ----------
/** In einer erledigten Einheit; [json] = Antwort von get_activity_detail. */
@Composable internal fun RideActivitySlot(vm: AppViewModel, json: JSONObject) {}
/** In einer geplanten Einheit [s]. */
@Composable internal fun RideSessionSlot(vm: AppViewModel, s: JSONObject) {}
/** Oben auf „Fortschritt → Material“. */
@Composable internal fun RideGearSlot(vm: AppViewModel) {}
/** Oben auf „Fortschritt → Strecken“. */
@Composable internal fun RideRoutesSlot(vm: AppViewModel) {}
/** Oben auf „Fortschritt → Bestwerte“. */
@Composable internal fun RideBestsSlot(vm: AppViewModel) {}
