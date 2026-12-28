package health.athletedata.app

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** „Einfach“ blendet Fachwerte (NP, IF, CTL, TSB …) in der ganzen App aus, „Ausführlich“ zeigt alles. */
object Detail {
    private const val KEY = "simple"
    var simple by mutableStateOf(false)
        private set

    fun load(p: SharedPreferences) { simple = p.getBoolean(KEY, false) }
    fun save(p: SharedPreferences, on: Boolean) { simple = on; p.edit().putBoolean(KEY, on).apply() }

    /** Nur für Vorschauen und Tests. */
    internal fun preview(on: Boolean) { simple = on }

    /** Einheit der Fitness in den Rückblicken. */
    val fitnessUnit get() = if (simple) t("Punkte", "points") else "CTL"
    val fitnessTitle get() = if (simple) "Fitness" else "Fitness (CTL)"
}
