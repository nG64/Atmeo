package health.athletedata.app

/** Fasst viele gleichnamige Treffer der Suche zusammen: die letzte, die schnellste und die weiteste Einheit. */
class SearchDigest(val name: String, val all: List<Progress.Session>, val picks: List<Pair<String, Progress.Session>>, /** Treffer mit anderem Namen. */ val others: List<Progress.Session>) {
    companion object {
        private const val MIN = 4

        /** null = Es gibt nicht genug gleichnamige Treffer, die Liste bleibt, wie sie ist. */
        fun of(hits: List<Progress.Session>): SearchDigest? {
            val (name, all) = hits.groupBy { it.name }.maxByOrNull { it.value.size }?.toPair() ?: return null
            if (name.isBlank() || all.size < MIN || all.size * 5 < hits.size * 3) return null
            val sorted = all.sortedByDescending { it.date }
            fun speed(s: Progress.Session) = s.km?.takeIf { it > 0 }?.let { k -> s.minutes?.takeIf { it > 0 }?.let { k / it } }
            val roles = listOfNotNull(
                t("Zuletzt", "Last") to sorted.first(),
                sorted.filter { speed(it) != null }.takeIf { it.size > 1 }?.maxBy { speed(it)!! }?.let { t("Schnellste", "Fastest") to it },
                sorted.filter { (it.km ?: 0.0) > 0 }.takeIf { it.size > 1 }?.maxBy { it.km!! }?.let { t("Weiteste", "Farthest") to it }
                    ?: sorted.filter { (it.minutes ?: 0.0) > 0 }.takeIf { it.size > 1 }?.maxBy { it.minutes!! }?.let { t("Längste", "Longest") to it })
            // Dieselbe Einheit nur einmal: „Zuletzt und weiteste“
            val picks = roles.groupBy { it.second }.map { (s, l) -> l.map { it.first }.let { w -> if (w.size == 1) w[0] else w.dropLast(1).joinToString(", ") + t(" und ", " and ") + w.last().lowercase() } to s }
            return SearchDigest(name, sorted, picks, hits.filter { it.name != name })
        }
        /** Die passende Runde aus dem Streckenbuch; gibt es mehrere Längen, die häufigste. */
        fun route(name: String, routes: List<Progress.Route>) = routes.filter { it.name == name }.maxByOrNull { it.rides.size }
    }
}
