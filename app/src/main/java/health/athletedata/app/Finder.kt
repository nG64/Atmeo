package health.athletedata.app

import java.text.Normalizer

/** Suche über alles: Treffer am Anfang eines Titels zuerst, dann im Titel, in Stichworten und zuletzt im Text. */
object Finder {
    /** [group] ordnet die Treffer, [words] sind unsichtbare Stichworte, [body] ein längerer Text. */
    class Entry<T>(val group: Int, val title: String, val words: String = "", val body: String = "", val value: T)

    /** Klein, ohne Akzente und mit ß = ss, damit „ubersicht“ auch „Übersicht“ findet. */
    fun plain(s: String): String = Normalizer.normalize(s.lowercase().replace("ß", "ss"), Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    /** 0 = kein Treffer; jedes Wort der Suche muss irgendwo vorkommen. */
    internal fun score(q: List<String>, e: Entry<*>): Int {
        val title = plain(e.title); val words = plain(e.words); val body = plain(e.body); var sum = 0
        for (w in q) sum += when {
            title.startsWith(w) -> 100
            title.split(' ', '-', '(', '&').any { it.startsWith(w) } -> 80
            w in title -> 50
            words.split(' ').any { it.startsWith(w) } -> 40
            w.length >= 4 && w in body -> 10
            else -> return 0
        }
        return sum / q.size
    }

    fun <T> find(query: String, all: List<Entry<T>>, perGroup: Int = 6): List<Entry<T>> {
        val q = plain(query).split(' ').filter { it.isNotBlank() }; if (q.isEmpty()) return emptyList()
        return all.mapNotNull { e -> score(q, e).takeIf { it > 0 }?.let { e to it } }.groupBy { it.first.group }.toSortedMap()
            .flatMap { (_, l) -> l.sortedByDescending { it.second }.take(perGroup).map { it.first } }
    }
}
