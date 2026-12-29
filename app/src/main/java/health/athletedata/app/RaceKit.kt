package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope

/** Zustand und Abläufe zu: Spickzettel, Fan-Karte, Vorbereitung im Vergleich, Jahreskurve, Trainingszeiten. */
class RaceKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
}
