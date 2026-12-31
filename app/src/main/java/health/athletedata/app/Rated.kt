package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Einheiten, nach denen „Wie war's?“ nicht mehr fragt: bewertet (auch über die Mitteilung) oder auf später verschoben. */
object Rated {
    private const val KEY = "rated_ids"; private const val MAX = 30
    private val state = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = state
    private fun read(p: SharedPreferences) = p.getString(KEY, null).orEmpty().split("\n").filter { it.isNotBlank() }
    fun load(p: SharedPreferences) { state.value = read(p).toSet() }
    fun mark(p: SharedPreferences, id: String) { val l = (read(p) - id + id).takeLast(MAX); p.edit().putString(KEY, l.joinToString("\n")).apply(); state.value = l.toSet() }
}
