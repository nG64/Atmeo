package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope

/** Zustand und Abläufe zu: Muskelkarte, Einkaufsliste, Einsprechen, gemerkte Einheiten, Mitteilungen. */
class EverydayKit(private val vm: AppViewModel, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
}
