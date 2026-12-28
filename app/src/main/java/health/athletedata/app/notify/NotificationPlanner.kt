package health.athletedata.app.notify

import health.athletedata.app.objects
import health.athletedata.app.strings
import health.athletedata.app.range

import health.athletedata.app.t
import org.json.JSONObject
import java.util.Locale

/** Eine Benachrichtigung, unabhängig von Android – damit die Logik testbar bleibt. */
data class Message(
    val channel: String, val id: Int, val title: String, val text: String, val open: String? = null,
    /** Einheit, die direkt aus der Benachrichtigung bewertet werden kann: (Quelle, Quell-ID). */
    val rate: Pair<String?, String>? = null,
    /** Favorit, der direkt aus der Benachrichtigung eingetragen werden kann (Eiweiß-Erinnerung). */
    val food: health.athletedata.app.Nutrition.Favorite? = null,
    /** Großes Vorschaubild (z. B. die Wochenkarte). */
    val image: android.graphics.Bitmap? = null,
    /** Ziel der Aktion „Teilen“ (z. B. "recap_share"); null = keine. */
    val shareOpen: String? = null,
    /** Aktion „Anhören“ zeigen (Morgen-Briefing). */
    val listen: Boolean = false,
)

object Channels {
    const val MORNING = "morning"
    const val ACTIVITIES = "activities"
    const val REMINDERS = "reminders"
    const val HINTS = "hints"
    const val HIGHLIGHTS = "highlights"
}

/** Erzeugt die Texte der Benachrichtigungen aus den Antworten des athletedata-Servers. */
object NotificationPlanner {

    /** Eiweiß-Erinnerung; null, wenn heute nichts eingetragen ist oder weniger als 20 g fehlen. */
    /** Abend-Erinnerung an offene Befinden-Themen, die heute noch nicht aktualisiert wurden. */
    fun notes(open: List<health.athletedata.app.Notes.Issue>): Message? {
        if (open.isEmpty()) return null
        val list = open.joinToString(" · ") { "${it.latest.kind.emoji} ${it.latest.label}" }
        return Message(Channels.REMINDERS, 7310, t("Wie geht's dir heute?", "How are you feeling today?"),
            t("$list – kurz eintragen, dann passt die Empfehlung morgen.", "$list – a quick update keeps tomorrow's advice accurate."))
    }

    fun protein(day: health.athletedata.app.Nutrition.Day?, favorites: List<health.athletedata.app.Nutrition.Favorite>): Message? {
        val (title, text) = health.athletedata.app.Nutrition.proteinReminder(day, favorites) ?: return null
        return Message(Channels.REMINDERS, 7300, title, text, open = "food", food = favorites.firstOrNull { it.protein >= 10 })
    }

    private fun JSONObject?.num(k: String): Double? =
        this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }

    private fun JSONObject?.str(k: String): String? =
        this?.takeIf { it.has(k) && !it.isNull(k) }?.optString(k)?.takeIf { it.isNotBlank() }

    private fun r(d: Double) = Math.round(d).toString()
    private fun hm(min: Double): String { val m = Math.round(min).toInt(); return "${m / 60}:${"%02d".format(m % 60)}" }
    private fun dur(min: Double?) = when { min == null -> null; min < 60 -> "${Math.round(min)} min"; else -> hm(min) + " h" }

    private val verdicts get() = mapOf(
        "go_hard" to t("Bereit für hartes Training", "Ready for hard training"), "steady" to t("Normales Training", "Normal training"),
        "easy" to t("Heute eher locker", "Take it easy today"), "rest" to t("Erholung priorisieren", "Prioritise recovery"),
    )
    private val sports get() = mapOf(
        "ride" to t("Radfahren", "Cycling"), "run" to t("Laufen", "Running"), "swim" to t("Schwimmen", "Swimming"), "strength" to t("Kraft", "Strength"),
        "walk" to t("Gehen", "Walking"), "hike" to t("Wandern", "Hiking"), "row" to t("Rudern", "Rowing"),
    )
    private val sources = mapOf(
        "garmin" to "Garmin", "rouvy" to "Rouvy", "hevy" to "Hevy", "whoop" to "WHOOP", "withings" to "Withings",
        "google_health" to "Google Health", "apple_health" to "Apple Health", "oura" to "Oura", "wahoo" to "Wahoo",
        "intervals" to "Intervals.icu", "zwift" to "Zwift", "peloton" to "Peloton", "concept2" to "Concept2",
    )

    fun plannedToday(plan: JSONObject?, today: String): List<JSONObject> {
        val arr = plan?.optJSONArray("sessions") ?: return emptyList()
        return arr.objects().filter { it.str("date") == today }
    }

    /** Ergebnis der Morgen-Prüfung: [message] zeigen; [hint] = nur Hinweis, das echte Briefing kommt später. */
    data class Morning(val message: Message?, val hint: Boolean = false)

    /**
     * Wartet auf die Daten: fertig berechnet → Briefing; vorläufig → bis 60 min nach dem Wecken warten, dann mit „vorläufig“;
     * fehlt die Nacht 2 h nach dem Wecken noch → einmal ein kurzer Hinweis (gleiche ID, das Briefing ersetzt ihn später).
     */
    fun morningDecision(readiness: JSONObject?, plan: JSONObject?, today: String, extras: List<String>, minutesSinceWake: Long, hintSent: Boolean): Morning {
        val computed = readiness != null && readiness.str("as_of") == today && readiness.num("readiness_score") != null
        if (!computed) {
            val none = health.athletedata.app.MorningData.noNight(readiness)
            if ((minutesSinceWake < 120 && !none) || hintSent) return Morning(null)
            val lines = mutableListOf(
                if (none) t("Die Uhr hat Daten geschickt, aber keinen Schlaf – heute gibt es keine Bereitschaft. Training wie geplant.",
                    "Your watch sent data but no sleep – no readiness today. Train as planned.")
                else t("Öffne kurz die App deiner Uhr, damit sie synchronisiert.", "Briefly open your watch's app so it syncs."))
            val todays = plannedToday(plan, today).filter { it.str("sport") != "Rest" }
            if (todays.isNotEmpty()) lines += t("Geplant: ", "Planned: ") + todays.joinToString(", ") { it.str("title") ?: t("Einheit", "Session") }
            return Morning(Message(Channels.MORNING, 1000,
                if (none) t("Keine Schlafdaten von letzter Nacht", "No sleep data from last night") else t("Deine Nacht ist noch nicht da", "Last night isn't here yet"),
                lines.joinToString("\n")), hint = true)
        }
        val unscored = readiness!!.optJSONObject("adjusted_zones").str("signal_status") == "unscored"
        if (unscored && minutesSinceWake < 60) return Morning(null)
        val m = morning(readiness, plan, today, extras) ?: return Morning(null)
        return Morning(if (unscored) m.copy(title = m.title + t(" · vorläufig", " · provisional")) else m)
    }

    /** Morgen-Briefing, sobald die Bereitschaft für [today] berechnet ist – sonst null. */
    fun morning(readiness: JSONObject?, plan: JSONObject?, today: String, extras: List<String> = emptyList()): Message? {
        if (readiness == null || readiness.str("as_of") != today) return null
        val score = readiness.num("readiness_score") ?: return null
        val c = readiness.optJSONObject("context")
        val title = t("Bereitschaft ${r(score)} % · ${verdicts[readiness.str("verdict")] ?: "Heute"}", "Readiness ${r(score)} % · ${verdicts[readiness.str("verdict")] ?: "Today"}")
        val parts = mutableListOf<String>()
        c.num("hrv")?.let { hrv ->
            val base = c.num("hrv_baseline_60d")
            val d = base?.let { hrv - it }
            parts += "HRV ${r(hrv)} ms" + (d?.takeIf { Math.abs(it) >= 1 }?.let { if (it > 0) " (▲${r(it)})" else " (▼${r(-it)})" } ?: "")
        }
        c.num("resting_hr")?.let { parts += t("Ruhepuls ${r(it)}", "Resting HR ${r(it)}") }
        c.num("sleep_debt_min")?.takeIf { it >= 60 }?.let { parts += t("Schlafschuld ${hm(it)} h", "Sleep debt ${hm(it)} h") }
        val lines = mutableListOf(parts.joinToString(" · "))
        val todays = plannedToday(plan, today).filter { it.str("sport") != "Rest" }
        when {
            todays.isNotEmpty() -> lines += t("Geplant: ", "Planned: ") + todays.joinToString(", ") { it.str("title") ?: t("Einheit", "Session") }
            plannedToday(plan, today).any { it.str("sport") == "Rest" } -> lines += t("Heute ist Ruhetag.", "Today is a rest day.")
        }
        lines += extras
        return Message(Channels.MORNING, 1000, title, lines.filter { it.isNotBlank() }.joinToString("\n"), listen = true)
    }

    /** Sonntags: Was der neuen Woche im Weg steht. null = nichts geplant. */
    fun weekCheck(r: health.athletedata.app.WeekCheck.Result): Message? {
        if (r.slots.isEmpty()) return null
        val sum = t("${r.slots.size} Einheiten, ${hm(r.minutes.toDouble())} h", "${r.slots.size} sessions, ${hm(r.minutes.toDouble())} h")
        val lines = if (r.stuck.isEmpty()) listOf(sum + t(". Tippe für die Uhrzeiten.", ". Tap for the times."))
            else listOf(sum) + r.stuck.take(3).map { s -> "${health.athletedata.app.WeekCheck.day(s.date)}: ${s.title}. ${s.why}" } + r.moves.take(2).map { "→ " + health.athletedata.app.WeekCheck.line(it) }
        return Message(Channels.REMINDERS, 6100, t("Neue Woche: ", "New week: ") + health.athletedata.app.WeekCheck.headline(r).replaceFirstChar { it.lowercase() }, lines.joinToString("\n"), open = "weekcheck")
    }

    data class Activity(val id: String, val source: String?, val sport: String?, val name: String?, val duration: String?, val distance: String?, val load: Double?)

    /** Alle Einheiten aus get_activity_detail(date=…), nur wenn sie zum Tag [today] gehören. */
    fun activities(detail: JSONObject?, today: String): List<Activity> {
        val a = detail?.optJSONObject("activity") ?: return emptyList()
        if (a.str("date") != null && a.str("date") != today) return emptyList()
        val list = mutableListOf<Activity>()
        a.str("sourceActivityId")?.let {
            list += Activity(it, a.str("source"), a.str("sportType"), a.str("name"), a.str("durationDisplay"), a.str("distanceDisplay"), a.num("trainingLoad"))
        }
        val others = detail.optJSONArray("other_activities_on_date")
        for (i in 0 until (others?.length() ?: 0)) {
            val o = others!!.optJSONObject(i) ?: continue
            o.str("source_activity_id")?.let {
                list += Activity(it, o.str("source"), o.str("sport_type"), o.str("name"), o.str("duration_display"), o.str("distance_display"), null)
            }
        }
        return list
    }

    private fun prettyDuration(d: String?): String? {
        val m = d?.let { Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?").matchEntire(it) } ?: return null
        val (h, mi, se) = m.destructured
        val min = (h.toIntOrNull() ?: 0) * 60.0 + (mi.toIntOrNull() ?: 0) + (se.toIntOrNull() ?: 0) / 60.0
        return dur(min)
    }

    fun newActivity(a: Activity): Message {
        val sport = a.sport?.lowercase(Locale.ROOT)?.let { sports[it] }
        val text = listOfNotNull(
            sport,
            prettyDuration(a.duration),
            health.athletedata.app.Units.display(a.distance, a.sport),
            a.load?.let { t("Last ${r(it)}", "Load ${r(it)}") },
            a.source?.let { sources[it] ?: it.replaceFirstChar { c -> c.uppercase() } },
        ).joinToString(" · ")
        val min = a.duration?.let { health.athletedata.app.TriEstimate.parseHms(it) }?.div(60)
        val km = health.athletedata.app.Units.km(a.distance)
        val id = 2000 + (a.id.hashCode() and 0xFFFF)
        val name = a.name ?: sport ?: "Training"
        // Lange oder weite Einheit: Tippen öffnet direkt das Teilen
        if (health.athletedata.app.ShareStudio.worthSharing(a.sport, min, km, a.load))
            return Message(Channels.ACTIVITIES, id, t("Starke Einheit: $name 📸", "Great session: $name 📸"),
                text + t("\nTippen zum Teilen", "\nTap to share"), open = "share:${a.id}|${a.source.orEmpty()}", rate = a.source to a.id)
        return Message(Channels.ACTIVITIES, id, t("Neue Einheit: $name", "New session: $name"),
            text, open = "activity:${a.id}|${a.source.orEmpty()}", rate = a.source to a.id)
    }

    /** Erinnerung an offene, geplante Einheiten von heute – sonst null. */
    fun reminder(plan: JSONObject?, today: String): Message? {
        val open = plannedToday(plan, today).filter { it.str("status") == "planned" && it.str("sport") != "Rest" }
        if (open.isEmpty()) return null
        val text = open.joinToString("\n") { p ->
            (p.str("title") ?: t("Einheit", "Session")) + (dur(p.num("targetDurationMin"))?.let { t(" · Ziel $it", " · target $it") } ?: "")
        }
        // Eine offene Einheit: direkt deren Details; mehrere: der Plan
        val target = open.singleOrNull()?.str("session_id")?.let { "plansession:$it" } ?: "plan"
        return Message(Channels.REMINDERS, 3000, if (open.size == 1) t("Heute noch offen", "Still open today") else t("Heute noch ${open.size} Einheiten offen", "${open.size} sessions still open today"), text, open = target)
    }

    /** Frühwarnung als Benachrichtigung. */
    fun infection(w: health.athletedata.app.Infection.Warning): Message = Message(Channels.HINTS, 4100,
        t("🤒 Anzeichen für einen Infekt", "🤒 Signs of an infection"),
        (if (w.byAthletedata) t("athletedata meldet ein Krankheits-Signal. ", "athletedata reports an illness signal. ") else "") +
            w.signals.joinToString(" · ") { "${it.label} ${it.value}" } + t("\nHeute lieber locker oder Pause – viel trinken, früh ins Bett.", "\nBetter easy or rest today – drink plenty, go to bed early."))

    fun warning(w: health.athletedata.app.Weather.Warning): Message =
        Message(Channels.HINTS, 4000, "⚠️ " + w.title, w.text)

    /** Wetter für die Arbeitswege morgen. */
    fun weather(c: health.athletedata.app.Weather.Commute): Message {
        val lines = c.windows.map { w ->
            t("${w.label}: ${health.athletedata.app.Weather.temps(w.tempMin, w.tempMax)} (gefühlt ${r(w.feelsMin)}), Regen ${w.rainProb} %, Wind ${r(w.windMax)} km/h", "${w.label}: ${health.athletedata.app.Weather.temps(w.tempMin, w.tempMax)} (feels ${r(w.feelsMin)}), rain ${w.rainProb} %, wind ${r(w.windMax)} km/h")
        } + listOfNotNull(
            c.hints.takeIf { it.isNotEmpty() }?.joinToString(" · "),
            c.clothing.map { it.second }.distinct().let { cl ->
                "👕 " + if (cl.size == 1) cl[0] else c.clothing.joinToString(" | ") { "${it.first}: ${it.second}" }
            },
            c.lightHint,
        )
        val rainy = c.windows.any { it.rainProb >= 50 }
        val cold = c.windows.any { it.tempMin <= 1 }
        val title = t("Pendel-Wetter morgen: ", "Commute weather tomorrow: ") + when {
            rainy && cold -> t("nass und kalt", "wet and cold")
            rainy -> t("Regen wahrscheinlich", "rain likely")
            cold -> t("frostig", "frosty")
            c.windows.any { it.gustMax >= 40 } -> t("windig", "windy")
            else -> t("trocken", "dry")
        }
        return Message(Channels.HINTS, 5000, title, lines.joinToString("\n"))
    }

    /** Sonntagabend: Wochenrückblick mit den wichtigsten Zahlen. */
    /** Schlafenszeit-Tipp am Abend. */
    fun bedtime(tip: health.athletedata.app.Bedtime.Tip): Message =
        Message(Channels.REMINDERS, 6100, t("🌙 Schlafenszeit ${health.athletedata.app.Pool.fmt(tip.bed)}", "🌙 Bedtime ${health.athletedata.app.Pool.fmt(tip.bed)}"),
            listOfNotNull(tip.text, tip.debtNote).joinToString("\n"), open = "sleep")

    /** Jahresrückblick (einmal ab dem 28. Dezember). */
    fun yearRecap(pages: List<health.athletedata.app.RecapPage>, year: Int): Message? {
        val first = pages.firstOrNull() ?: return null
        val km = pages.firstOrNull { it.key == "km" }
        return Message(Channels.HIGHLIGHTS, 6001, t("🎆 Dein Jahr $year", "🎆 Your $year"),
            listOfNotNull(t("${first.big} h Training · ${first.text}", "${first.big} h of training · ${first.text}"), km?.let { "${it.big} km · ${it.text}" }).joinToString("\n"), open = "year")
    }

    fun recap(pages: List<health.athletedata.app.RecapPage>, image: android.graphics.Bitmap? = null): Message? {
        val first = pages.firstOrNull() ?: return null
        val more = listOfNotNull(
            first.delta,
            pages.firstOrNull { it.key == "highlight" }?.let { "${it.text.substringBefore(t(" am ", " on "))}: ${it.big} ${it.unit}" },
            pages.firstOrNull { it.key == "plan" }?.let { t("Plan zu ${it.big} % erfüllt", "Plan ${it.big} % completed") },
            pages.firstOrNull { it.key == "badges" }?.lines?.firstOrNull()?.let { "★ ${it.second}" },
        )
        return Message(Channels.HIGHLIGHTS, 6000, t("📊 Dein Wochenrückblick", "📊 Your weekly recap"),
            (listOf(t("${first.big} h Training · ${first.text}", "${first.big} h training · ${first.text}")) + more).joinToString("\n"), open = "recap",
            image = image, shareOpen = "recap_share")
    }

    fun milestone(m: health.athletedata.app.Milestone) =
        Message(Channels.HIGHLIGHTS, 7000 + (m.id.hashCode() and 0xFFF), "${m.emoji} ${m.title}", m.text, open = "progress")

    /** Zusatzzeilen fürs Morgen-Briefing: Termine/freie Zeit, Bad-Zeiten, Verpflegung bei langen Einheiten. */
    fun morningExtras(
        plan: JSONObject?, today: java.time.LocalDate, calendar: JSONObject?,
        pool: Map<Int, health.athletedata.app.Pool.Day>, products: List<health.athletedata.app.Fueling.Product>,
    ): List<String> {
        val open = plannedToday(plan, today.toString()).filter { it.str("status") == "planned" && it.str("sport") != "Rest" }
        if (open.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        val events = health.athletedata.app.DayCheck.events(calendar, today)
        if (events.any { !it.plan }) {
            val free = health.athletedata.app.DayCheck.free(events, 30)
            out += t("📅 ${events.count { !it.plan }} Termin(e) · frei: ", "📅 ${events.count { !it.plan }} appointment(s) · free: ") + (free.take(3).joinToString(", ") { it.text }.ifEmpty { t("kaum", "hardly any") })
        }
        open.filter { it.str("sport").equals("Swim", true) }.forEach { s ->
            health.athletedata.app.Pool.hint(pool, today, s.num("targetDurationMin"))?.let { out += "🏊 $it" }
        }
        open.forEach { s ->
            health.athletedata.app.Fueling.advice(s.str("sport"), s.str("title"), s.num("targetDurationMin"), products)
                ?.takeIf { (s.num("targetDurationMin") ?: 0.0) >= 90 && !s.str("sport").equals("Swim", true) }
                ?.let { out += t("🍌 ${s.str("title")?.substringBefore(" – ") ?: "Lange Einheit"}: ${it.headline}", "🍌 ${s.str("title")?.substringBefore(" – ") ?: "Long session"}: ${it.headline}") }
        }
        return out
    }
}
