package health.athletedata.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Eigene Reihenfolge der Karten auf „Heute“ und welche ausgeblendet sind.
 * Warnungen, „Kurz gesagt“ und die Rennwoche gehören nicht dazu – sie stehen immer oben.
 */
object TodayLayout {
    /** Verschiebbare Karten in der Standard-Reihenfolge; [key] steht in den Einstellungen und darf sich nicht ändern. */
    enum class Card(val key: String) {
        RACE("race"), ORBS("orbs"), RECOVERY("recovery"), SESSIONS("sessions"), DAY("day"), WEATHER("weather"),
        NUTRITION("nutrition"), NOTES("notes"), MILESTONES("milestones"), STATUS("status"), ZONES("zones");

        val title get() = when (this) {
            RACE -> t("Zielrennen", "Goal race")
            ORBS -> t("Schlaf, Bereitschaft, Form", "Sleep, readiness, form")
            RECOVERY -> t("Deine Erholung", "Your recovery")
            SESSIONS -> t("Einheiten heute", "Sessions today")
            DAY -> t("Dein Tag", "Your day")
            WEATHER -> t("Pendel-Wetter", "Commute weather")
            NUTRITION -> t("Ernährung", "Nutrition")
            NOTES -> t("Befinden", "How you feel")
            MILESTONES -> t("Meilensteine", "Milestones")
            STATUS -> t("Trainingszustand", "Training status")
            ZONES -> t("Deine Zonen heute", "Your zones today")
        }
    }

    data class Item(val card: Card, val visible: Boolean = true)

    private const val KEY = "today_layout"
    val DEFAULT = Card.entries.map { Item(it) }

    private val state = MutableStateFlow(DEFAULT)
    val items: StateFlow<List<Item>> = state

    private const val RING_KEY = "today_ring"
    private val ringState = MutableStateFlow(false)
    /** true: oben auf „Heute“ steht der Tagesring statt der drei Kugeln. */
    val ring: StateFlow<Boolean> = ringState

    fun setRing(p: SharedPreferences, on: Boolean) { ringState.value = on; p.edit().putBoolean(RING_KEY, on).apply() }

    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)); ringState.value = p.getBoolean(RING_KEY, false) }

    fun save(p: SharedPreferences, list: List<Item>) {
        state.value = list
        if (list == DEFAULT) p.edit().remove(KEY).apply() else p.edit().putString(KEY, format(list)).apply()
    }

    /** "race,-orbs,recovery": ein Minus blendet aus. */
    internal fun format(list: List<Item>) = list.joinToString(",") { (if (it.visible) "" else "-") + it.card.key }

    /** Unbekanntes fällt weg; Karten, die es beim Speichern noch nicht gab, kommen hinter ihren Vorgänger der Standard-Reihenfolge. */
    internal fun parse(s: String?): List<Item> {
        val out = s.orEmpty().split(",").mapNotNull { tok ->
            Card.entries.firstOrNull { it.key == tok.removePrefix("-") }?.let { Item(it, !tok.startsWith("-")) }
        }.distinctBy { it.card }.toMutableList()
        Card.entries.forEachIndexed { i, c ->
            if (out.any { it.card == c }) return@forEachIndexed
            val prev = Card.entries.getOrNull(i - 1)
            out.add(if (prev == null) 0 else out.indexOfFirst { it.card == prev } + 1, Item(c))
        }
        return out
    }

    fun move(list: List<Item>, from: Int, to: Int): List<Item> =
        if (from !in list.indices || to !in list.indices || from == to) list else list.toMutableList().apply { add(to, removeAt(from)) }

    fun toggle(list: List<Item>, card: Card): List<Item> = list.map { if (it.card == card) it.copy(visible = !it.visible) else it }
}
