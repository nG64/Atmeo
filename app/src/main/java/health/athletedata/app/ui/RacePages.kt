package health.athletedata.app.ui

import androidx.compose.runtime.Composable
import health.athletedata.app.AppViewModel
import org.json.JSONObject

/** Spickzettel, Fan-Karte, Vorbereitung im Vergleich, Jahreskurve, Trainingszeiten. */
internal val racePages: Map<String, ExtraPage> = mapOf()
internal fun raceHits(): List<ExtraHit> = listOf()

// ---------- Einbauplätze ----------
/** In der Saison, nach der Rennverpflegung. */
@Composable internal fun RaceSeasonSlot(vm: AppViewModel) {}
/** Auf „Fortschritt → Übersicht“, unter „Alle Einheiten / Tagebuch / Galerie“. */
@Composable internal fun RaceProgressSlot(vm: AppViewModel) {}
