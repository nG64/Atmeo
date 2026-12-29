package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope

/** Zustand und Abläufe zu: Anstiege, eigene Abschnitte, Reifendruck, Wind auf der Runde, Testtag. */
class RideKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
}
