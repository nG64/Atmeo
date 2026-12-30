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
        WEEK("week"), RACE("race"), ORBS("orbs"), RECOVERY("recovery"), SESSIONS("sessions"), TOMORROW("tomorrow"), DAY("day"), WEATHER("weather"),
        NUTRITION("nutrition"), NOTES("notes"), MILESTONES("milestones"), STATUS("status"), ZONES("zones");

        val title get() = when (this) {
            WEEK -> t("Deine Woche", "Your week")
            TOMORROW -> t("Morgen vorbereiten", "Prepare tomorrow")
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

    private const val AUTO_KEY = "today_auto"
    private val autoState = MutableStateFlow(true)
    /** true: Was gerade zählt, rückt nach oben (morgens Erholung, nach dem Training die Einheit, abends Essen und Schlaf). */
    val auto: StateFlow<Boolean> = autoState
    fun setAuto(p: SharedPreferences, on: Boolean) { autoState.value = on; p.edit().putBoolean(AUTO_KEY, on).apply() }

    /** Was um diese Zeit oben steht; [trained] = heute ist schon eine Einheit aufgezeichnet. */
    internal fun first(hour: Int, trained: Boolean): List<Card> = listOf(Card.WEEK) + when {
        hour >= 18 || hour < 3 -> if (trained) listOf(Card.TOMORROW, Card.NUTRITION, Card.SESSIONS, Card.NOTES) else listOf(Card.SESSIONS, Card.TOMORROW, Card.NUTRITION, Card.NOTES)
        trained -> listOf(Card.SESSIONS, Card.NUTRITION, Card.ORBS)
        hour < 11 -> listOf(Card.ORBS, Card.RECOVERY, Card.SESSIONS, Card.WEATHER)
        else -> listOf(Card.SESSIONS, Card.DAY, Card.ORBS)
    }
    /** Reihenfolge für jetzt: Ausgeblendetes bleibt weg, der Rest behält seine Reihenfolge. */
    fun arrange(list: List<Item>, hour: Int, trained: Boolean): List<Item> { val f = first(hour, trained); return list.sortedBy { i -> f.indexOf(i.card).let { if (it < 0) f.size else it } } }

    private const val BRIEF_KEY = "today_brief"
    private val briefState = MutableStateFlow(true)
    /** true: Zuerst steht nur das Wichtigste da, der Rest klappt unter „Mehr anzeigen“ auf. */
    val brief: StateFlow<Boolean> = briefState
    fun setBrief(p: SharedPreferences, on: Boolean) { briefState.value = on; p.edit().putBoolean(BRIEF_KEY, on).apply() }

    private const val TOP_KEY = "today_top"
    private val topState = MutableStateFlow(topDefault(false))
    /** Karten, die auch dann sofort zu sehen sind. */
    val top: StateFlow<Set<Card>> = topState
    /** Woche, Training, der nächste Tag und Essen; wer sich den Tagesring eingeschaltet hat, will ihn auch sehen. */
    fun topDefault(ring: Boolean): Set<Card> = setOfNotNull(Card.WEEK, Card.SESSIONS, Card.TOMORROW, Card.NUTRITION, Card.ORBS.takeIf { ring })
    fun setTop(p: SharedPreferences, card: Card, on: Boolean) {
        topState.value = if (on) topState.value + card else topState.value - card
        p.edit().putString(TOP_KEY, topState.value.joinToString(",") { it.key }).putBoolean(TOP_NEW, true).apply()
    }
    /** Seit 3.68.0 gibt es „Deine Woche“ und „Morgen vorbereiten“: Wer vorher gewählt hat, bekommt sie einmal dazu. */
    private const val TOP_NEW = "today_top_v2"
    /** Ohne eigene Wahl (null) gilt der Standard; eine leere Wahl bleibt leer. */
    internal fun parseTop(s: String?, ring: Boolean): Set<Card> =
        if (s == null) topDefault(ring) else s.split(",").mapNotNull { k -> Card.entries.firstOrNull { it.key == k } }.toSet()

    /** Teilt in „sofort zu sehen“ und „unter Mehr anzeigen“; eine einzelne Karte zu verstecken lohnt nicht. */
    fun <T> split(cards: List<T>, top: Set<T>): Pair<List<T>, List<T>> = cards.partition { it in top }.let { (a, b) -> if (b.size < 2) cards to emptyList() else a to b }

    fun setRing(p: SharedPreferences, on: Boolean) { ringState.value = on; p.edit().putBoolean(RING_KEY, on).apply(); topState.value = parseTop(p.getString(TOP_KEY, null), on) }

    fun load(p: SharedPreferences) { state.value = parse(p.getString(KEY, null)); ringState.value = p.getBoolean(RING_KEY, false)
        briefState.value = p.getBoolean(BRIEF_KEY, true); topState.value = parseTop(p.getString(TOP_KEY, null), ringState.value)
        if (p.contains(TOP_KEY) && !p.getBoolean(TOP_NEW, false)) { setTop(p, Card.WEEK, true); setTop(p, Card.TOMORROW, true) }
        // Wer seine Karten selbst sortiert hat, behält die eigene Reihenfolge
        autoState.value = p.getBoolean(AUTO_KEY, state.value.map { it.card } == Card.entries.toList()) }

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
