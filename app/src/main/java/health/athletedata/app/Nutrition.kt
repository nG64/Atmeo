package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Ernährung des Tages: Verbrauch (Grundumsatz + Training + Alltag), Bedarf an Eiweiß, Kohlenhydraten und Fett,
 * Mahlzeiten aus dem Ernährungsprotokoll (food_log_get) und ein Hinweis vor langen Einheiten.
 * Eigene Ziele aus nutrition_targets_get haben Vorrang; sonst Richtwerte aus Gewicht und Training.
 */
object Nutrition {
    data class Meal(val time: LocalTime?, val mealType: String, val description: String,
                    val kcal: Double?, val protein: Double?, val carbs: Double?, val fat: Double?,
                    /** Nur bei eigenen Einträgen gesetzt – die lassen sich ändern und löschen (synchronisierte nicht). */
                    val id: String? = null)

    data class Favorite(val name: String, val kcal: Double, val protein: Double, val carbs: Double, val fat: Double) {
        fun json(): JSONObject = JSONObject().put("n", name).put("k", kcal).put("p", protein).put("c", carbs).put("f", fat)
        companion object {
            fun from(o: JSONObject) = Favorite(o.optString("n"), o.optDouble("k", 0.0), o.optDouble("p", 0.0), o.optDouble("c", 0.0), o.optDouble("f", 0.0))
        }
    }

    /** [min] = Untergrenze, unter der es wirklich „zu wenig“ ist (bei Fett 1 g/kg); sonst gilt [grams]. */
    data class Target(val grams: Double, val reason: String, val min: Double? = null)

    data class Day(
        val bmr: Double?,
        /** Aktive kcal der Einheiten (ohne den Grundumsatz während der Einheit). */
        val training: Double?,
        val everyday: Double?,
        val trainingLabel: String?,
        val partial: Boolean,
        val eatenKcal: Double, val eatenProtein: Double, val eatenCarbs: Double, val eatenFat: Double,
        val protein: Target?, val carbs: Target?, val fat: Target?,
        /** Eigenes kcal-Ziel aus athletedata, sonst null (dann gilt der Verbrauch). */
        val kcalGoal: Double?,
        val meals: List<Meal>,
        val tip: String?,
        val ownTargets: Boolean,
        /** Erwarteter Verbrauch der heute noch geplanten Einheiten (Schätzung, fällt weg sobald erledigt). */
        val planned: Double? = null,
        val plannedLabel: String? = null,
    ) {
        val burn: Double? get() = bmr?.let { it + (training ?: 0.0) + (everyday ?: 0.0) + (planned ?: 0.0) }
        val need: Double? get() = kcalGoal ?: burn
        val open: Double? get() = need?.let { it - eatenKcal }
        val hasMeals get() = meals.isNotEmpty()
        /** Fehlendes Eiweiß in g (null ohne Ziel). */
        val proteinOpen: Double? get() = protein?.let { max(0.0, it.grams - eatenProtein) }
    }

    private fun JSONObject?.d(k: String) = this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }
    private fun rows(o: JSONObject?, k: String): List<JSONObject> = o?.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

    /** Mahlzeiten eines Tages, nach Uhrzeit sortiert. */
    fun meals(log: JSONObject?, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Meal> =
        rows(log, "entries").filter { it.optString("date") == date.toString() && !it.optBoolean("whole_day_total") }.map { e ->
            val time = runCatching { Instant.parse(e.optString("loggedAt")).atZone(zone).toLocalTime() }.getOrNull()
            Meal(time, e.optString("mealType"), e.optString("description").ifBlank { t("Mahlzeit", "Meal") },
                e.d("calories"), e.d("proteinGrams"), e.d("carbsGrams"), e.d("fatGrams"),
                e.optString("id").takeIf { it.isNotBlank() && it != "null" })
        }.sortedBy { it.time ?: LocalTime.MIDNIGHT }

    /** Zuletzt gegessene Mahlzeiten (ohne heute), je Beschreibung einmal, neueste zuerst. */
    fun recent(log: JSONObject?, today: LocalDate, max: Int = 5): List<Pair<LocalDate, Favorite>> =
        rows(log, "entries").mapNotNull { e ->
            val d = runCatching { LocalDate.parse(e.optString("date")) }.getOrNull() ?: return@mapNotNull null
            if (!d.isBefore(today) || e.optBoolean("whole_day_total")) return@mapNotNull null
            val k = e.d("calories") ?: return@mapNotNull null
            d to Favorite(e.optString("description").ifBlank { return@mapNotNull null }, k, e.d("proteinGrams") ?: 0.0, e.d("carbsGrams") ?: 0.0, e.d("fatGrams") ?: 0.0)
        }.sortedByDescending { it.first }.distinctBy { it.second.name.lowercase() }.take(max)

    /** Tagessummen aus daily_totals (falls vorhanden), sonst aus den Einträgen. */
    private fun totals(log: JSONObject?, date: LocalDate, meals: List<Meal>): DoubleArray {
        rows(log, "daily_totals").firstOrNull { it.optString("date") == date.toString() }?.let {
            return doubleArrayOf(it.d("calories") ?: 0.0, it.d("protein") ?: 0.0, it.d("carbs") ?: 0.0, it.d("fat") ?: 0.0)
        }
        return doubleArrayOf(meals.sumOf { it.kcal ?: 0.0 }, meals.sumOf { it.protein ?: 0.0 }, meals.sumOf { it.carbs ?: 0.0 }, meals.sumOf { it.fat ?: 0.0 })
    }

    /** Einheit für die Energie: Minuten, Sportart und kcal der Einheit (inkl. Grundumsatz während der Einheit, wie die Uhr sie meldet). */
    data class Session(val sport: String, val minutes: Double, val kcal: Double?)

    /** Einheiten des Tages aus get_activity_detail(date); kcal der Haupteinheit steht in energy_kcal, für die anderen in [kcalById]. */
    fun sessions(detail: JSONObject?, today: LocalDate, kcalById: Map<String, Double> = emptyMap()): List<Session> {
        val a = detail?.optJSONObject("activity") ?: return emptyList()
        if (a.optString("date").let { it.isNotBlank() && it != today.toString() }) return emptyList()
        fun min(d: String?) = health.athletedata.app.ui.durationToMin(d)
        val main = Session(a.optString("sportType"), min(a.optString("durationDisplay")) ?: (a.d("elapsedSec")?.div(60) ?: 0.0), detail.d("energy_kcal"))
        return listOf(main) + rows(detail, "other_activities_on_date").map { o ->
            Session(o.optString("sport_type"), min(o.optString("duration_display")) ?: 0.0, kcalById[o.optString("source_activity_id")])
        }
    }

    /** Letztes Gewicht und Grundumsatz eines vollständigen Tages aus get_daily_metrics. */
    fun weight(daily: JSONObject?) = rows(daily, "rows").sortedByDescending { it.optString("date") }.firstNotNullOfOrNull { it.d("weight") }

    fun build(
        log: JSONObject?, targets: JSONObject?, daily: JSONObject?, sessions: List<Session>, plan: JSONObject?,
        today: LocalDate = LocalDate.now(), weightKg: Double? = weight(daily), zone: ZoneId = ZoneId.systemDefault(),
    ): Day? {
        val meals = meals(log, today, zone)
        val (kcal, p, c, f) = totals(log, today, meals).toList()
        val dRows = rows(daily, "rows").sortedByDescending { it.optString("date") }
        val todayRow = dRows.firstOrNull { it.optString("date") == today.toString() }
        // Grundumsatz: der letzte vollständige Tag (heute läuft er noch hoch)
        val bmr = dRows.firstOrNull { it.optString("date") != today.toString() && !it.optBoolean("burnPartial") && it.d("bmrKcal") != null }?.d("bmrKcal")
            ?: todayRow?.d("bmrKcal")
        val active = todayRow?.d("activeKcal")
        // Training: kcal der Einheiten minus Grundumsatz in der Zeit; fehlt der Wert, grob über die Dauer
        val perMin = (bmr ?: 1800.0) / 1440
        val trainingKcal = sessions.takeIf { it.isNotEmpty() }?.sumOf { s ->
            s.kcal?.let { max(0.0, it - perMin * s.minutes) } ?: (s.minutes * perMinute(s.sport))
        }
        val everyday = active?.let { max(0.0, it - (trainingKcal ?: 0.0)) }
        val trainedMin = sessions.sumOf { it.minutes }
        val label = sessions.takeIf { it.isNotEmpty() }?.let {
            val names = it.groupBy { s -> WeekShareBuilder.sportKey(s.sport) }.map { (k, l) -> (Share.sportNames[k] ?: k) + " " + Share.hm(l.sumOf { s -> s.minutes }) + " h" }
            names.joinToString(" · ")
        }

        // Plan: noch offene Einheiten heute und morgen
        val planRows = rows(plan, "sessions")
        val openToday = planRows.filter { it.optString("date") == today.toString() && it.optString("status") == "planned" && it.optString("sport") != "Rest" }
            .sumOf { it.d("targetDurationMin") ?: 0.0 }
        val tomorrow = planRows.filter { it.optString("date") == today.plusDays(1).toString() && it.optString("sport") != "Rest" }
        val tomorrowMin = tomorrow.sumOf { it.d("targetDurationMin") ?: 0.0 }
        val hours = (trainedMin + openToday) / 60
        // Noch offene Einheiten heute: erwarteter Verbrauch (ohne die, deren Sportart heute schon erledigt ist)
        val doneKeys = sessions.map { WeekShareBuilder.sportKey(it.sport) }.toSet()
        val stillOpen = planRows.filter { it.optString("date") == today.toString() && it.optString("status") == "planned" && it.optString("sport") != "Rest" &&
            (it.d("targetDurationMin") ?: 0.0) > 0 && WeekShareBuilder.sportKey(it.optString("sport")) !in doneKeys }
        val plannedKcal = stillOpen.takeIf { it.isNotEmpty() }?.sumOf { (it.d("targetDurationMin") ?: 0.0) * perMinute(it.optString("sport")) }?.let { (it / 10).roundToInt() * 10.0 }
        val plannedLabel = stillOpen.takeIf { it.isNotEmpty() }?.joinToString(" · ") {
            (Share.sportNames[WeekShareBuilder.sportKey(it.optString("sport"))] ?: it.optString("sport")) + " " + (it.d("targetDurationMin") ?: 0.0).roundToInt() + " min"
        }
        val strength = sessions.any { WeekShareBuilder.sportKey(it.sport) == "strength" } ||
            planRows.any { it.optString("date") == today.toString() && it.optString("sport").equals("Strength", true) }

        val own = targets?.optJSONObject("today")?.optJSONObject("targets")
        fun ownG(k: String) = own?.d("${k}_g") ?: own?.d(k)
        val ownTargets = listOf("protein", "carbs", "fat", "kcal", "calories").any { ownG(it) != null }
        val protein = ownG("protein")?.let { Target(it, t("Dein Ziel", "Your target")) } ?: weightKg?.let { w ->
            val gkg = if (strength || hours >= 2) 1.8 else 1.6
            Target((w * gkg).roundToInt().toDouble(), t("${fmt(gkg)} g pro kg × ${fmt(w)} kg" + if (strength) " · Krafttag" else "", "${fmt(gkg)} g per kg × ${fmt(w)} kg" + if (strength) " · strength day" else ""))
        }
        val carbs = ownG("carbs")?.let { Target(it, t("Dein Ziel", "Your target")) } ?: weightKg?.let { w ->
            val (gkg, de, en) = when {
                hours < 0.5 -> Triple(3.0, "Ruhetag", "rest day")
                hours < 1.0 -> Triple(4.0, "leichter Trainingstag", "light training day")
                hours < 2.0 -> Triple(5.0, "mittlerer Trainingstag", "moderate training day")
                hours < 3.0 -> Triple(6.0, "langer Trainingstag", "long training day")
                else -> Triple(7.0, "sehr langer Trainingstag", "very long training day")
            }
            val h = String.format(I18n.locale, "%.1f", hours)
            Target((w * gkg / 5).roundToInt() * 5.0, t("${fmt(gkg)} g pro kg · $de ($h h)", "${fmt(gkg)} g per kg · $en ($h h)"))
        }
        val need = targets?.optJSONObject("today")?.optJSONObject("targets")?.let { it.d("kcal") ?: it.d("calories") }
            ?: bmr?.let { it + (trainingKcal ?: 0.0) + (everyday ?: 0.0) + (plannedKcal ?: 0.0) }
        val fat = ownG("fat")?.let { Target(it, t("Dein Ziel", "Your target")) } ?: weightKg?.let { w ->
            val rest = need?.let { (it - (protein?.grams ?: 0.0) * 4 - (carbs?.grams ?: 0.0) * 4) / 9 }
            Target(max(w, rest ?: w).roundToInt().toDouble(), t("Rest der Kalorien, mindestens 1 g pro kg", "Remaining calories, at least 1 g per kg"), min = w)
        }

        if (meals.isEmpty() && bmr == null && active == null) return null

        // Hinweis: morgen lang → heute Kohlenhydrate auffüllen
        val tip = if (tomorrowMin >= 150 && carbs != null) {
            val missing = ((carbs.grams - c) / 10).roundToInt() * 10
            val sport = tomorrow.maxByOrNull { it.d("targetDurationMin") ?: 0.0 }?.optString("sport")?.let { Share.sportNames[WeekShareBuilder.sportKey(it)] } ?: t("Training", "training")
            val h = Share.hm(tomorrowMin)
            if (missing >= 30) t("Morgen $h h $sport: Iss heute noch etwa $missing g Kohlenhydrate, zum Beispiel Reis, Nudeln oder Kartoffeln. Dann startest du mit vollen Speichern.",
                "Tomorrow $h h $sport: eat about $missing g more carbs today, e.g. rice, pasta or potatoes, so you start with full stores.")
            else t("Morgen $h h $sport: Deine Kohlenhydrate für heute passen.", "Tomorrow $h h $sport: your carbs for today are on track.")
        } else null

        return Day(bmr, trainingKcal, everyday, label, todayRow?.optBoolean("burnPartial") ?: true,
            kcal, p, c, f, protein, carbs, fat,
            targets?.optJSONObject("today")?.optJSONObject("targets")?.let { it.d("kcal") ?: it.d("calories") },
            meals, tip, ownTargets, plannedKcal, plannedLabel)
    }

    /** Grobe aktive kcal pro Minute je Sportart, wenn die Uhr nichts meldet oder die Einheit erst geplant ist. */
    fun perMinute(sport: String): Double = when (sport.lowercase()) {
        "ride", "cycling", "virtualride", "bike" -> 9.0; "run", "running", "trailrun" -> 11.0; "swim", "swimming" -> 9.0
        "strength", "weighttraining" -> 5.0; else -> 6.0
    }

    private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else String.format(I18n.locale, "%.1f", d)

    /** Eiweiß-Erinnerung am Abend: nur mit Einträgen heute und mindestens 20 g offen. */
    fun proteinReminder(d: Day?, favorites: List<Favorite>): Pair<String, String>? {
        if (d == null || !d.hasMeals) return null
        val target = d.protein ?: return null
        val open = d.proteinOpen ?: return null
        if (open < 20) return null
        val ideas = favorites.filter { it.protein >= 10 }.sortedByDescending { it.protein }.take(2)
            .joinToString(t(" oder ", " or ")) { "${it.name} (${it.protein.roundToInt()} g)" }
        val title = t("Noch ${open.roundToInt()} g Eiweiß offen", "${open.roundToInt()} g protein still to go")
        val text = t("${d.eatenProtein.roundToInt()} von ${target.grams.roundToInt()} g geschafft.", "${d.eatenProtein.roundToInt()} of ${target.grams.roundToInt()} g done.") +
            if (ideas.isNotEmpty()) t(" Zum Beispiel: $ideas.", " For example: $ideas.") else t(" Zum Beispiel Quark, Joghurt oder ein Shake.", " For example quark, yoghurt or a shake.")
        return title to text
    }

    /** Wochen-Schnitt aus food_log_get(aggregate=weekly), pro Tag mit Einträgen. */
    data class FoodWeek(val start: LocalDate, val days: Int, val kcal: Double?, val protein: Double?, val carbs: Double?, val fat: Double?)

    fun weeks(food: JSONObject?): List<FoodWeek> = rows(food, "weekly_summaries").mapNotNull { o ->
        val d = runCatching { LocalDate.parse(o.optString("week_start")) }.getOrNull() ?: return@mapNotNull null
        FoodWeek(d, o.optInt("days_logged"), o.d("avg_kcal_per_logged_day"), o.d("avg_protein_g"), o.d("avg_carbs_g"), o.d("avg_fat_g"))
    }.sortedBy { it.start }

    /** Eine Woche im Ernährungstrend: gegessen (Schnitt pro Tag mit Einträgen), Verbrauch (Schnitt vollständiger Tage), Gewicht. */
    data class TrendWeek(val start: LocalDate, val days: Int, val eaten: Double?, val burn: Double?, val protein: Double?, val carbs: Double?, val weight: Double?) {
        val balance get() = if (eaten != null && burn != null) eaten - burn else null
        /** Weniger als 3 Tage mit Einträgen: blass zeigen. */
        val thin get() = days < 3
    }

    fun trend(food: JSONObject?, dailyRows: List<JSONObject>, weeks: Int = 8, today: LocalDate = LocalDate.now()): List<TrendWeek> {
        val fw = weeks(food).associateBy { it.start }
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        return (weeks - 1 downTo 0).map { i ->
            val start = monday.minusWeeks(i.toLong())
            val inWeek = dailyRows.filter { val d = it.optString("date"); d >= start.toString() && d < start.plusDays(7).toString() }
            val burn = inWeek.filter { !it.optBoolean("burnPartial") }.mapNotNull { it.d("burnKcal") }.takeIf { it.isNotEmpty() }?.average()
            val weight = inWeek.mapNotNull { it.d("weight") }.takeIf { it.isNotEmpty() }?.average()
            val f = fw[start]
            TrendWeek(start, f?.days ?: 0, f?.kcal, burn, f?.protein, f?.carbs, weight)
        }
    }

    // ---------- Zu wenig / zu viel ----------

    enum class Status { OPEN, LOW, OK, HIGH }

    /** Bewertung erst ab 18 Uhr als „zu wenig“, vorher nur „noch offen“. */
    fun status(eaten: Double, target: Double, hour: Int, highFactor: Double = 1.3): Status = when {
        target <= 0 -> Status.OK
        eaten > target * highFactor -> Status.HIGH
        eaten >= target * 0.85 -> Status.OK
        hour >= 18 -> Status.LOW
        else -> Status.OPEN
    }

    /** Folgen von zu wenig und zu viel, auf Ausdauersport bezogen. */
    fun effects(kind: String): Pair<String, String> = when (kind) {
        "protein" -> t("Muskeln reparieren sich nach harten Einheiten langsamer, Muskelkater hält länger an. Über Wochen baust du Muskulatur ab, das Immunsystem wird schwächer und du hast öfter Hunger.",
            "Muscles repair more slowly after hard sessions and soreness lasts longer. Over weeks you lose muscle, your immune system weakens and you feel hungry more often.") to
            t("Für Gesunde meist unproblematisch, aber es verdrängt Kohlenhydrate, die dir dann im Training fehlen. Mehr als etwa 2,5 g pro kg bringen keinen Vorteil. Trink dann genug, bei Nierenerkrankungen ärztlich abklären.",
                "Usually harmless for healthy people, but it crowds out carbs you then miss in training. More than about 2.5 g per kg brings no benefit. Drink enough; with kidney disease check with a doctor.")
        "carbs" -> t("Die Glykogenspeicher bleiben halb leer. Harte Intervalle und lange Einheiten fallen schwer, im Extremfall kommt der „Hungerast“. Stresshormone steigen, die Erholung und oft auch der Schlaf werden schlechter.",
            "Glycogen stores stay half empty. Hard intervals and long sessions get tough, at worst you “bonk”. Stress hormones rise, recovery and often sleep get worse.") to
            t("Über dem Bedarf wird es als Fett gespeichert. Große Mengen kurz vor oder während der Einheit können den Magen belasten. Ballaststoffreiches direkt vor dem Rennen eher meiden.",
                "Above your needs it is stored as fat. Large amounts right before or during a session can upset the stomach. Avoid high-fibre food right before a race.")
        "fat" -> t("Dauerhaft unter etwa 1 g pro kg: Die Vitamine A, D, E und K werden schlechter aufgenommen und Hormone können aus dem Takt geraten. An großen Trainingstagen erreichst du deinen Energiebedarf kaum.",
            "Long-term below about 1 g per kg: vitamins A, D, E and K are absorbed poorly and hormones can get out of balance. On big training days you can hardly reach your energy needs.") to
            t("Fett macht lange satt und verdrängt Kohlenhydrate. Kurz vor dem Training liegt es schwer im Magen und verdaut sich langsam.",
                "Fat keeps you full for long and crowds out carbs. Right before training it sits heavy and digests slowly.")
        else -> t("Über Tage hinweg sinkt die Leistung, die Erholung dauert länger, du wirst öfter krank und verletzt (z. B. Stressfrakturen), schläfst schlechter und die HRV fällt. Auf Dauer heißt das RED-S: Hormone und Knochen leiden.",
            "Over days performance drops, recovery takes longer, illness and injuries (e.g. stress fractures) get more likely, sleep worsens and HRV falls. Long-term this is RED-S: hormones and bones suffer.") to
            t("Über Tage hinweg nimmst du zu, was an Bergen und beim Laufen Watt pro kg kostet. Einzelne Tage mit Überschuss sind normal, etwa nach langen Einheiten.",
                "Over days you gain weight, which costs watts per kg on climbs and when running. Single days with a surplus are normal, e.g. after long sessions.")
    }

    /** Hinweis zu deinem Tag, wenn ein Wert deutlich daneben liegt. */
    fun dayHint(kind: String, d: Day, hour: Int, favorites: List<Favorite> = emptyList()): String? = when (kind) {
        "protein" -> d.protein?.let { tg ->
            val open = tg.grams - d.eatenProtein
            when {
                status(d.eatenProtein, tg.grams, hour) in setOf(Status.LOW, Status.OPEN) && open >= 20 -> {
                    val ideas = favorites.filter { it.protein >= 10 }.sortedByDescending { it.protein }.take(2).joinToString(t(" und ", " and ")) { "${it.name} (${it.protein.roundToInt()} g)" }
                    t("Noch ${open.roundToInt()} g Eiweiß offen.", "${open.roundToInt()} g of protein still to go.") + if (ideas.isNotEmpty()) t(" Zum Beispiel $ideas.", " For example $ideas.") else t(" Zum Beispiel Quark, Joghurt, Eier oder ein Shake.", " For example quark, yoghurt, eggs or a shake.")
                }
                status(d.eatenProtein, tg.grams, hour) == Status.HIGH -> t("Heute schon reichlich Eiweiß – beim Abendessen lieber Kohlenhydrate und Gemüse.", "Plenty of protein today already – go for carbs and vegetables at dinner.")
                else -> null
            }
        }
        "carbs" -> d.carbs?.let { tg ->
            val open = tg.grams - d.eatenCarbs
            if (status(d.eatenCarbs, tg.grams, hour) == Status.LOW && open >= 50)
                (d.tip?.takeIf { it.contains(t("Morgen", "Tomorrow")) } ?: t("Heute fehlen noch etwa ${((open / 10).roundToInt() * 10)} g Kohlenhydrate. Leere Speicher machen die nächste Einheit schwer – Reis, Nudeln, Brot oder Obst helfen.",
                    "About ${((open / 10).roundToInt() * 10)} g of carbs still missing today. Empty stores make the next session hard – rice, pasta, bread or fruit help."))
            else null
        }
        "fat" -> d.fat?.let { tg -> if (status(d.eatenFat, tg.grams, hour, 1.4) == Status.HIGH) t("Viel Fett heute – das macht satt und lässt weniger Platz für Kohlenhydrate.", "Lots of fat today – it fills you up and leaves less room for carbs.") else null }
        else -> d.need?.let { n -> if (hour >= 20 && n - d.eatenKcal > 800) t("Noch ${String.format(I18n.locale, "%,d", (n - d.eatenKcal).roundToInt())} kcal offen. Ein Tag ist kein Problem, über mehrere Tage leidet die Erholung.",
            "${String.format(I18n.locale, "%,d", (n - d.eatenKcal).roundToInt())} kcal still open. One day is fine, over several days recovery suffers.") else null }
    }

    enum class CarbLevel { LOW, MID, HIGH }

    /**
     * Kohlenhydrate nach Plan: Bedarf aus der Trainingszeit des Tages, aber am Vortag langer oder harter Einheiten mehr.
     * Liefert Stufe, g/kg und ob der nächste Tag der Grund ist.
     */
    fun carbLevel(dayMin: Double, nextDayMin: Double, nextDayHard: Boolean = false): Triple<CarbLevel, Int, Boolean> {
        val base = when { dayMin < 30 -> 3; dayMin < 75 -> 4; dayMin < 120 -> 5; dayMin < 180 -> 6; else -> 7 }
        val forNext = when { nextDayMin >= 240 -> 8; nextDayMin >= 150 -> 7; nextDayHard -> 6; else -> 0 }
        val g = max(base, if (forNext > 0) forNext else 0).toDouble().toInt()
        val level = when { g <= 4 -> CarbLevel.LOW; g <= 5 -> CarbLevel.MID; else -> CarbLevel.HIGH }
        return Triple(level, g, forNext > base)
    }

    fun mealLabel(type: String) = when (type) {
        "breakfast" -> t("Frühstück", "Breakfast"); "lunch" -> t("Mittag", "Lunch"); "dinner" -> t("Abend", "Dinner"); else -> t("Snack", "Snack")
    }

    /** Mahlzeit nach Uhrzeit vorschlagen. */
    fun mealFor(time: LocalTime) = when (time.hour) { in 4..9 -> "breakfast"; in 11..14 -> "lunch"; in 17..21 -> "dinner"; else -> "snack" }

    /** Argumente für food_log_entry. */
    fun entryArgs(f: Favorite, mealType: String, at: java.time.ZonedDateTime? = null): JSONObject = JSONObject()
        .put("meal_type", mealType).put("description", f.name)
        .put("calories", f.kcal).put("protein_grams", f.protein).put("carbs_grams", f.carbs).put("fat_grams", f.fat)
        .apply { at?.let { put("logged_at", it.toOffsetDateTime().toString()) } }

    /** Argumente für food_log_update: neue Menge eines eigenen Eintrags. */
    fun updateArgs(id: String, f: Favorite): JSONObject = JSONObject()
        .put("id", id).put("description", f.name)
        .put("calories", f.kcal).put("protein_grams", f.protein).put("carbs_grams", f.carbs).put("fat_grams", f.fat)

    // ---------- Portionen ----------
    private val portionPrefix = Regex("""^(\d+(?:[.,]\d+)?|\d*[¼½¾])×\s*""")
    private val fractions = mapOf('¼' to 0.25, '½' to 0.5, '¾' to 0.75)

    /** „1½× Apfelkuchen“ → (1.5, „Apfelkuchen“); ohne Präfix (1.0, Beschreibung). */
    fun portionOf(desc: String): Pair<Double, String> {
        val m = portionPrefix.find(desc) ?: return 1.0 to desc
        val raw = m.groupValues[1]
        val f = raw.lastOrNull()?.let { fractions[it] }?.let { (raw.dropLast(1).toIntOrNull() ?: 0) + it }
            ?: raw.replace(',', '.').toDoubleOrNull() ?: return 1.0 to desc
        return f to desc.substring(m.range.last + 1)
    }

    /** 1.5 → „1½“, 0.25 → „¼“, 2.0 → „2“, sonst mit Komma. */
    fun factorLabel(f: Double): String {
        val whole = f.toInt()
        val rest = f - whole
        val frac = fractions.entries.firstOrNull { kotlin.math.abs(rest - it.value) < 0.01 }?.key?.toString()
            ?: if (rest < 0.01) "" else null
        return if (frac == null) String.format(I18n.locale, "%.2f", f).trimEnd('0').trimEnd(',', '.')
        else (if (whole == 0 && frac.isNotEmpty()) "" else whole.toString()) + frac
    }

    /** Mahlzeit mal [factor]: Werte hochgerechnet, Name „1½× …“ (ein vorhandenes Präfix wird verrechnet). */
    fun portion(m: Meal, factor: Double): Favorite {
        val (old, base) = portionOf(m.description)
        val total = old * factor
        val name = if (kotlin.math.abs(total - 1) < 0.01) base else "${factorLabel(total)}× $base"
        fun r1(v: Double?) = Math.round((v ?: 0.0) * factor * 10) / 10.0
        return Favorite(name, Math.round((m.kcal ?: 0.0) * factor).toDouble(), r1(m.protein), r1(m.carbs), r1(m.fat))
    }

    // ---------- Favoriten ----------
    fun loadFavorites(p: SharedPreferences): List<Favorite> = runCatching {
        val a = JSONArray(p.getString("food_favorites", "[]")); (0 until a.length()).map { Favorite.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun saveFavorites(p: SharedPreferences, list: List<Favorite>) {
        p.edit().putString("food_favorites", JSONArray(list.map { it.json() }).toString()).apply()
    }
}
