package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Welche Muskelgruppen das Krafttraining getroffen hat: Arbeitssätze je Gruppe, Nebenmuskeln zählen halb. */
object Muscles {
    enum class Group(val de: String, val en: String) {
        LEGS("Beine", "Legs"), GLUTES("Gesäß und Hüfte", "Glutes and hips"), BACK("Rücken", "Back"), CHEST("Brust", "Chest"),
        SHOULDERS("Schultern", "Shoulders"), ARMS("Arme", "Arms"), CORE("Rumpf", "Core"), CALVES("Waden", "Calves");
        val title get() = t(de, en)
    }

    data class Target(val main: Set<Group>, val side: Set<Group> = emptySet())
    private class Rule(val words: Regex, val target: Target)
    private fun rule(words: String, main: List<Group>, side: List<Group> = emptyList()) = Rule(Regex(words), Target(main.toSet(), side.toSet()))

    // Reihenfolge zählt: das Speziellere steht vor dem Allgemeinen („Beinheben“ vor „Bein…“, „Wadenheben“ vor „…heben“)
    private val rules: List<Rule> = listOf(
            rule("wade|calf|calves", listOf(Group.CALVES)),
            rule("beinheben|leg raise|knee raise|knieheben|crunch|plank|unterarmstütz|russian twist|sit[ -]?up|ab wheel|ab roller|dead ?bug|pallof|hollow|mountain climber|bauch|woodchop|superman(?!.*back)", listOf(Group.CORE)),
            rule("rumänisch|romanian|\\brdl\\b|stiff[ -]leg|good ?morning", listOf(Group.GLUTES, Group.LEGS), listOf(Group.BACK)),
            rule("kreuzheben|deadlift", listOf(Group.BACK, Group.GLUTES), listOf(Group.LEGS, Group.CORE)),
            rule("hip thrust|glute|beckenheben|hüftheben|abdukt|abduct|adduk|adduct|kettlebell swing|clamshell", listOf(Group.GLUTES), listOf(Group.LEGS)),
            rule("beinpresse|leg press|beinbeuger|leg curl|beinstreck|leg extension", listOf(Group.LEGS), listOf(Group.GLUTES)),
            rule("kniebeuge|squat|ausfallschritt|lunge|step[ -]?up|split", listOf(Group.LEGS), listOf(Group.GLUTES, Group.CORE)),
            rule("trizeps|triceps|bizeps|bicep|french press|skull|pushdown|hammer ?curl|curl", listOf(Group.ARMS)),
            rule("reverse (fly|butterfly|flye)|face ?pull|aufrechtes rudern|upright row", listOf(Group.SHOULDERS), listOf(Group.BACK)),
            rule("shrug", listOf(Group.BACK), listOf(Group.SHOULDERS)),
            rule("bankdrücken|bench press|liegestütz|push[ -]?up|brustpresse|chest press|fliegende|chest fly|butterfly|pec deck|\\bdips?\\b", listOf(Group.CHEST), listOf(Group.ARMS, Group.SHOULDERS)),
            rule("schulterdrücken|shoulder press|overhead press|military|arnold|seitheben|lateral raise|frontheben|front raise", listOf(Group.SHOULDERS), listOf(Group.ARMS)),
            rule("rudern|\\brows?\\b|klimmzug|klimmzüge|pull[ -]?ups?|chin[ -]?ups?|latzug|pulldown|pullover|hyperextension|rückenstreck|back extension", listOf(Group.BACK), listOf(Group.ARMS)),
    )

    /** Muskelgruppen aus dem Übungsnamen; null = unbekannt. */
    fun of(name: String): Target? = name.lowercase().let { n -> rules.firstOrNull { it.words.containsMatchIn(n) }?.target }

    private fun hevy(m: String): Group? = when (m.lowercase()) {
        "abdominals" -> Group.CORE
        "shoulders" -> Group.SHOULDERS
        "biceps", "triceps", "forearms" -> Group.ARMS
        "quadriceps", "hamstrings" -> Group.LEGS
        "calves" -> Group.CALVES
        "glutes", "abductors", "adductors" -> Group.GLUTES
        "lats", "upper_back", "lower_back", "traps" -> Group.BACK
        "chest" -> Group.CHEST
        else -> null
    }

    /** Eine Übung aus einem Workout: liefert Hevy eine Muskelgruppe mit, gilt die, sonst der Name. */
    fun of(exercise: JSONObject): Target? {
        val main = hevy(exercise.optString("primary_muscle_group").ifBlank { exercise.optString("muscle_group") })
            ?: return of(exercise.optString("title"))
        val more = exercise.optJSONArray("secondary_muscle_groups")
        val side = (0 until (more?.length() ?: 0)).mapNotNull { hevy(more!!.optString(it)) }.toSet() - main
        return Target(setOf(main), side)
    }

    private class Done(val date: LocalDate, val name: String, val sets: Int, val target: Target?)

    private fun read(workouts: JSONArray?, today: LocalDate): List<Done> = workouts.objects().flatMap { w ->
        val date = runCatching { LocalDate.parse(w.optString("start_time").take(10)) }.getOrNull()?.takeIf { it <= today } ?: return@flatMap emptyList()
        w.optJSONArray("exercises").objects().mapNotNull { e ->
            val sets = e.optJSONArray("sets").objects().count { it.optString("type") != "warmup" }
            if (sets == 0) null else Done(date, e.optString("title"), sets, of(e))
        }
    }

    data class Map(
        val days: Int, val sets: kotlin.collections.Map<Group, Double>, val unknown: List<String>,
        /** Gruppe, die am längsten fehlt (mindestens 10 Tage) und die Tage seitdem. */
        val missing: Pair<Group, Int>?,
        /** Tage seit dem letzten Krafttraining; null = gar keines geladen. */
        val sinceLast: Int?,
    ) {
        val max get() = sets.values.maxOrNull() ?: 0.0
    }

    fun map(workouts: JSONArray?, today: LocalDate, days: Int): Map {
        val all = read(workouts, today)
        val window = all.filter { it.date > today.minusDays(days.toLong()) }
        val sets = Group.entries.associateWith { g ->
            window.sumOf { d -> d.target?.let { if (g in it.main) d.sets.toDouble() else if (g in it.side) d.sets / 2.0 else 0.0 } ?: 0.0 }
        }.filterValues { it > 0 }
        // Nur Gruppen, die schon einmal vorkamen – alles andere kann die App nicht wissen
        val missing = Group.entries.mapNotNull { g ->
            all.filter { d -> d.target?.let { g in it.main || g in it.side } == true }.maxOfOrNull { it.date }?.let { g to ChronoUnit.DAYS.between(it, today).toInt() }
        }.filter { it.second >= 10 }.maxByOrNull { it.second }
        return Map(days, sets, window.filter { it.target == null }.map { it.name }.distinct(), missing,
            all.maxOfOrNull { it.date }?.let { ChronoUnit.DAYS.between(it, today).toInt() })
    }

    /** 7,5 → „7,5“, 8,0 → „8“. */
    fun count(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(I18n.locale, "%.1f", v)
}
