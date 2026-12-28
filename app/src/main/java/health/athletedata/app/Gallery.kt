package health.athletedata.app

import org.json.JSONObject

/** Alles, was sich teilen oder abspielen lässt, an einem Ort. */
object Gallery {
    enum class Group { FILMS, CARDS, LOOKBACK;
        val title get() = when (this) { FILMS -> t("Filme", "Films"); CARDS -> t("Karten für eine Einheit", "Cards for a session"); LOOKBACK -> t("Rückblicke", "Looking back") }
    }

    /** [card] ist die Karte im Teilen-Studio; ohne sie führt das Bild auf eine eigene Seite. */
    enum class Look(val group: Group, val card: String?, val film: Boolean) {
        FLIGHT(Group.FILMS, "flight", true), YEARFILM(Group.FILMS, null, true), RACE(Group.FILMS, "brick", true), DUEL(Group.FILMS, "duel", true),
        FULL(Group.CARDS, "full", true), POSTER(Group.CARDS, "poster", true), RELIEF(Group.CARDS, "relief", true), LAP(Group.CARDS, "lap", false), SERIES(Group.CARDS, "series", false), PHOTO(Group.CARDS, "photo", true),
        WEEK(Group.LOOKBACK, null, false), MONTH(Group.LOOKBACK, null, false), YEAR(Group.LOOKBACK, null, false), ROUTES(Group.LOOKBACK, null, true);

        val title get() = when (this) {
            FLIGHT -> t("Überflug", "Flyover"); YEARFILM -> t("Jahresfilm", "Year film"); RACE -> t("Rennfilm", "Race film"); DUEL -> t("Duell", "Duel")
            FULL -> t("Komplett", "Complete"); POSTER -> "Poster"; RELIEF -> "3D"; LAP -> t("Vergleich", "Comparison"); SERIES -> t("Bilderreihe", "Image series"); PHOTO -> t("Dein Foto oder Video", "Your photo or video")
            WEEK -> t("Woche", "Week"); MONTH -> t("Monat", "Month"); YEAR -> t("Jahr", "Year"); ROUTES -> t("Alle Strecken", "All routes")
        }
        val sub get() = when (this) {
            FLIGHT -> t("Kamera folgt deiner Strecke", "The camera follows your route"); YEARFILM -> t("Flug durch dein ganzes Jahr", "A flight through your whole year")
            RACE -> t("Mehrere Sportarten am Stück", "Several sports back to back"); DUEL -> t("Heute gegen das letzte Mal", "Today against last time")
            FULL -> t("Strecke, Verlauf und Zonen", "Route, effort and zones"); POSTER -> t("Deine Daten als Bild", "Your data as artwork"); RELIEF -> t("Strecke im Raum", "Your route in space")
            LAP -> t("Gleiche Strecke, zwei Tage", "Same route, two days"); SERIES -> t("Mehrere Bilder zum Wischen", "Several images to swipe"); PHOTO -> t("Werte auf deiner Aufnahme", "Your numbers on your own shot")
            WEEK -> t("Als Story", "As a story"); MONTH -> t("Mit Vergleich zum Vormonat", "Compared with last month"); YEAR -> t("Jahresrückblick", "Your year in review"); ROUTES -> t("Übereinander gezeichnet", "Drawn on top of each other")
        }
        /** Was die Einheit mitbringen muss. */
        val needs get() = when (this) {
            FLIGHT -> t("Einheiten mit GPS in Deutschland. Indoor-Fahrten gehen, wenn du eine Strecke hinzugefügt hast.", "Sessions with GPS in Germany. Indoor rides work once you've added a route.")
            RELIEF -> t("Einheiten mit GPS und Höhenunterschied.", "Sessions with GPS and some climbing.")
            RACE -> t("Tage, an denen du Sportarten direkt hintereinander gemacht hast.", "Days on which you did sports back to back.")
            DUEL, LAP -> t("Einheiten, zu denen es eine ältere mit ähnlicher Länge gibt. Ob es wirklich dieselbe Strecke war, prüft das Studio.", "Sessions with an older one of similar length. The studio checks whether it really was the same route.")
            PHOTO -> t("Jede Einheit. Foto oder Video wählst du im nächsten Schritt.", "Any session. You pick the photo or video in the next step.")
            else -> t("Jede Einheit, die neueste steht oben.", "Any session, the newest on top.")
        }
    }

    private val ENDURANCE = setOf("ride", "run", "swim")

    /** Einheiten, die zu [look] passen, neueste zuerst; beim Rennfilm eine je Tag. [flat] = sicher ohne Strecke. */
    fun sessions(look: Look, all: List<Progress.Session>, flat: (Progress.Session) -> Boolean = { false }): List<Progress.Session> {
        fun outside(s: Progress.Session) = AllSessions.group(s).let { it == "ride" || it == "run" } && (s.km ?: 0.0) >= 1
        return when (look) {
            Look.FLIGHT, Look.RELIEF -> all.filter { outside(it) && !flat(it) }
            Look.RACE -> all.filter { AllSessions.group(it) in ENDURANCE }.groupBy { it.date.take(10) }.values.filter { d -> d.map { AllSessions.group(it) }.distinct().size >= 2 }.map { d -> d.maxBy { it.minutes ?: 0.0 } }
            Look.DUEL, Look.LAP -> all.filterIndexed { i, s -> outside(s) && !flat(s) && all.drop(i + 1).any { o -> AllSessions.group(o) == AllSessions.group(s) && o.km != null && kotlin.math.abs(o.km - s.km!!) / s.km <= 0.03 } }
            Look.SERIES -> all.filter { AllSessions.group(it) in ENDURANCE }
            else -> all.filter { AllSessions.group(it) != "other" }
        }
    }

    /** Eine Einheit mit Strecke und Verlauf, aus der die kleinen Bilder entstehen. */
    class Part(val json: JSONObject, val id: String, val route: List<RouteShape.Point>?, val trace: RideStream.Data?)
    /** [race] = die Kette eines Koppeltags oder Rennens; [done] = es kommt nichts mehr nach. */
    class Sample(val main: Part? = null, val last: Pair<JSONObject, RideStream.Data>? = null, val race: List<Pair<Bricks.Part, Part>> = emptyList(), val event: String? = null, val done: Boolean = false)
}
