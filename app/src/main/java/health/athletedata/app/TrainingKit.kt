package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope

/** Zustand und Abläufe zu: Trainings-Begleiter, Einheit nachtragen, Monatsplan, Soll und Ist, Planänderungen. */
class TrainingKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
}
