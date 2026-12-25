package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Auswertungen für den Fortschritt-Tab. */
object Progress {

    private fun JSONObject?.d(k: String) =
        this?.takeIf { it.has(k) && !it.isNull(k) }?.optDouble(k)?.takeIf { !it.isNaN() }

    private fun km(display: String?): Double? =
        display?.let { Regex("([\\d.,]+)\\s*km").find(it)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() } ?: Units.km(display)

    // ---------- Disziplinen ----------

    /** Renndistanz und Richtwert für die längste Trainingseinheit davor. */
    data class RaceTarget(val raceKm: Double, val longestTargetKm: Double)

    /** Zieldistanzen je Sportart aus Name/Art des Zielrennens; leer, wenn unbekannt. */
    fun raceTargets(raceName: String?, raceType: String?): Map<String, RaceTarget> {
        val t = "${raceName.orEmpty()} ${raceType.orEmpty()}".lowercase()
        val triWords = listOf("tri", "ironman", "langdistanz", "mitteldistanz", "kurzdistanz", "olymp", "sprint", "70.3", "140.6", "schwimm", "swim")
        val runOnly = triWords.none { it in t } && listOf("radmarathon", "rad-marathon", "bike", "mtb", "cycl", "inline", "skate").none { it in t }
        return when {
            runOnly && listOf("halbmarathon", "half marathon", "halfmarathon").any { it in t } -> mapOf("run" to RaceTarget(21.1, 18.0))
            runOnly && "marathon" in t -> mapOf("run" to RaceTarget(42.2, 32.0))
            listOf("langdistanz", "ironman", "140.6", "challenge roth", "full distance").any { it in t } && !t.contains("70.3") ->
                mapOf("swim" to RaceTarget(3.8, 3.8), "ride" to RaceTarget(180.0, 180.0), "run" to RaceTarget(42.2, 30.0))
            listOf("mitteldistanz", "70.3", "half").any { it in t } ->
                mapOf("swim" to RaceTarget(1.9, 1.9), "ride" to RaceTarget(90.0, 90.0), "run" to RaceTarget(21.1, 18.0))
            listOf("olympisch", "olympic", "kurzdistanz").any { it in t } ->
                mapOf("swim" to RaceTarget(1.5, 1.5), "ride" to RaceTarget(40.0, 40.0), "run" to RaceTarget(10.0, 10.0))
            listOf("sprint").any { it in t } ->
                mapOf("swim" to RaceTarget(0.75, 0.75), "ride" to RaceTarget(20.0, 20.0), "run" to RaceTarget(5.0, 5.0))
            else -> emptyMap()
        }
    }

    data class Discipline(
        val key: String,
        /** Bezeichnung der Sportart wie im Server ("Ride", "Run" …). */
        val sport: String,
        val hours: Double,
        val totalKm: Double?,
        val longestKm: Double?,
        val longestDate: String?,
        val kmPerWeek: Double?,
        val hoursPerWeek: Double?,
        val share: Double,
    )

    /** Pro Sportart im Zeitraum einer Trainingsübersicht (get_analytics_summary). */
    fun disciplines(summary: JSONObject?): List<Discipline> {
        val totals = summary?.optJSONObject("range_totals") ?: return emptyList()
        val weeks = totals.optJSONObject("rate_span").d("weeks")?.coerceAtLeast(1.0) ?: 1.0
        val hours = totals.optJSONObject("by_sport") ?: return emptyList()
        val dist = totals.optJSONObject("by_sport_distance_display")
        val hpw = totals.optJSONObject("by_sport_hours_per_week")
        val records = summary.optJSONObject("daily_records")?.optJSONObject("by_sport")
        val all = hours.keys().asSequence().map { it to (hours.d(it) ?: 0.0) }.toList()
        val sum = all.sumOf { it.second }.coerceAtLeast(0.01)
        return all.sortedByDescending { it.second }.map { (sport, h) ->
            val key = sport.lowercase()
            val best = records?.optJSONObject(key)?.optJSONObject("best_day")
            val total = km(dist?.optString(sport))
            Discipline(key, sport, h, total, km(best?.optString("distance_display")), best?.optString("date"),
                total?.div(weeks), hpw.d(sport) ?: h / weeks, h / sum)
        }
    }

    /** Einheiten aus analyze_pattern(view = sessions). */
    data class Session(val date: String, val name: String, val km: Double?, val minutes: Double?,
        /** run, ride, swim, strength, walk … (fehlt bei gefilterten Abfragen nicht, aber bei alten Daten im Speicher). */
        val sport: String? = null,
        /** Teil eines Mehrkampfs, z. B. „Duathlon leg 1 of 2“. */
        val leg: String? = null)

    fun sessions(json: JSONObject?): List<Session> {
        val arr = json?.optJSONArray("sessions") ?: return emptyList()
        return arr.objects().map { o ->
            val dur = o.optString("duration").split(":").mapNotNull { it.toIntOrNull() }
            val min = when (dur.size) { 3 -> dur[0] * 60 + dur[1] + dur[2] / 60.0; 2 -> dur[0] + dur[1] / 60.0; else -> null }
            Session(o.optString("date"), o.optString("name"), km(o.optString("distance")), min,
                o.optString("sport").takeIf { it.isNotBlank() }, o.optString("multisport_leg").takeIf { it.isNotBlank() })
        }.sortedByDescending { it.date }
    }

    // ---------- Kraft (Hevy) ----------

    data class StrengthPoint(val date: LocalDate, val bestWeight: Double?, val bestReps: Int, val e1rm: Double?, val volume: Double,
        /** Arbeitssätze (Gewicht, Wiederholungen). */
        val sets: List<Pair<Double?, Int>> = emptyList())
    data class Exercise(val name: String, val points: List<StrengthPoint>) {
        val weighted get() = points.any { it.bestWeight != null && it.bestWeight > 0 }
        /** Kennzahl für den Verlauf: geschätztes 1RM, bei Übungen ohne Gewicht die meisten Wiederholungen. */
        fun metric(p: StrengthPoint) = if (weighted) p.e1rm else p.bestReps.toDouble()
    }

    /** Epley-Formel: geschätztes Maximalgewicht für eine Wiederholung. */
    fun e1rm(weight: Double, reps: Int) = if (reps <= 1) weight else weight * (1 + reps / 30.0)

    fun strength(workouts: JSONArray?): List<Exercise> {
        val by = mutableMapOf<String, MutableList<StrengthPoint>>()
        for (i in 0 until (workouts?.length() ?: 0)) {
            val w = workouts!!.optJSONObject(i) ?: continue
            val date = runCatching { LocalDate.parse(w.optString("start_time").take(10)) }.getOrNull() ?: continue
            val ex = w.optJSONArray("exercises") ?: continue
            for (j in 0 until ex.length()) {
                val e = ex.optJSONObject(j) ?: continue
                val sets = e.optJSONArray("sets") ?: continue
                val work = sets.objects().filter { it.optString("type") != "warmup" }
                if (work.isEmpty()) continue
                val weights = work.mapNotNull { it.d("weight_kg") }
                val best = work.maxByOrNull { s -> s.d("weight_kg")?.let { e1rm(it, s.optInt("reps")) } ?: s.optInt("reps").toDouble() }!!
                val bw = best.d("weight_kg")
                val point = StrengthPoint(
                    date, bw, best.optInt("reps"),
                    bw?.takeIf { it > 0 }?.let { e1rm(it, best.optInt("reps")) },
                    work.sumOf { (it.d("weight_kg") ?: 0.0) * it.optInt("reps") },
                    work.map { it.d("weight_kg") to it.optInt("reps") },
                )
                if (weights.isEmpty() && point.bestReps == 0) continue
                by.getOrPut(e.optString("title")) { mutableListOf() } += point
            }
        }
        return by.map { (n, p) -> Exercise(n, p.sortedBy { it.date }) }
            .sortedWith(compareByDescending<Exercise> { it.points.size }.thenBy { it.name })
    }

    /** Vorschlag fürs nächste Mal: mehr Gewicht, eine Wiederholung mehr oder halten. */
    data class Suggestion(val exercise: String, val badge: String, val detail: String, val up: Boolean)

    private fun kg(v: Double) = if (v % 1.0 == 0.0) "${v.toInt()}" else String.format(I18n.locale, "%.1f", v)

    fun suggest(e: Exercise): Suggestion? {
        val last = e.points.lastOrNull()?.takeIf { it.sets.isNotEmpty() } ?: return null
        val prev = e.points.dropLast(1).lastOrNull()
        val w = last.sets.mapNotNull { it.first }.maxOrNull()?.takeIf { it > 0 }
        if (w == null) {
            // Ohne Gewicht: Wiederholungen steigern, solange sie nicht einbrechen
            val best = last.sets.maxOf { it.second }
            return if (prev == null || best >= prev.bestReps) Suggestion(e.name, t("+1 Wdh.", "+1 rep"),
                t("${last.sets.size} Sätze, bis $best Wiederholungen", "${last.sets.size} sets, up to $best reps"), true)
            else Suggestion(e.name, t("halten", "hold"), t("zuletzt weniger Wiederholungen als davor", "fewer reps than last time"), false)
        }
        val top = last.sets.filter { it.first == w }.map { it.second }
        val target = top.first()
        val dropped = top.any { it < target - 2 }
        val prevSame = prev?.sets?.filter { it.first == w }?.map { it.second }
        val clean = !dropped && top.all { it >= target - 1 }
        val step = if (w >= 20) 2.5 else 1.0
        return when {
            dropped -> Suggestion(e.name, t("halten", "hold"), t("${top.size} × ${kg(w)} kg – in den letzten Sätzen nachgelassen", "${top.size} × ${kg(w)} kg – faded in the last sets"), false)
            clean && prevSame != null && prevSame.isNotEmpty() && prevSame.size >= top.size && prevSame.all { it >= target - 1 } ->
                Suggestion(e.name, t("+${kg(step)} kg", "+${kg(step)} kg"), t("${top.size} × $target mit ${kg(w)} kg – zweimal sauber geschafft", "${top.size} × $target at ${kg(w)} kg – done cleanly twice"), true)
            clean -> Suggestion(e.name, t("+1 Wdh.", "+1 rep"), t("${top.size} × $target mit ${kg(w)} kg", "${top.size} × $target at ${kg(w)} kg"), true)
            else -> null
        }
    }

    /** Vorschläge für Übungen der letzten [days] Tage, zuerst die mit Steigerung. */
    fun suggestions(list: List<Exercise>, today: LocalDate = LocalDate.now(), days: Long = 28): List<Suggestion> =
        list.filter { it.points.lastOrNull()?.date?.isAfter(today.minusDays(days)) == true }
            .mapNotNull { suggest(it) }.sortedByDescending { it.up }.take(6)

    // ---------- Strecken ----------

    data class Ride(
        val date: LocalDate, val name: String, val km: Double, val minutes: Double,
        val speedKmh: Double, val avgHr: Double?, val avgWatts: Double?, val np: Double?, val run: Boolean = false,
    ) {
        /** Effizienz: Watt pro Herzschlag – steigt, wenn du fitter wirst. */
        val wattsPerBeat get() = if (avgWatts != null && avgHr != null && avgHr > 0) avgWatts / avgHr else null
    }

    data class Route(val name: String, val km: Double, val rides: List<Ride>, val run: Boolean = false)

    private val routeTypes = setOf("CYCLING", "ROAD_BIKING", "GRAVEL_CYCLING", "MOUNTAIN_BIKING", "RUNNING", "TRAIL_RUNNING", "RIDE", "RUN")

    /** Gruppiert Fahrten/Läufe gleichen Namens und ähnlicher Länge (±10 %) zu Strecken; nur Strecken mit ≥ 3 Einheiten. */
    fun routes(activities: JSONObject?): List<Route> {
        val arr = activities?.optJSONArray("activities") ?: JSONArray()
        val rides = arr.objects()
            .filter { GarminRow.type(it) in routeTypes }
            .mapNotNull { a ->
                val d = runCatching { LocalDate.parse(a.optString("local_date")) }.getOrNull() ?: return@mapNotNull null
                val km = (a.d("distanceInMeters") ?: return@mapNotNull null) / 1000
                val min = (a.d("durationInSeconds") ?: return@mapNotNull null) / 60
                if (km < 3 || min < 5) return@mapNotNull null
                val p = a.optJSONObject("power")
                Ride(d, GarminRow.name(a), km, min, km / (min / 60), a.d("averageHeartRateInBeatsPerMinute"),
                    p.d("avg_watts"), p.d("normalized_watts"), "RUN" in GarminRow.type(a))
            }
        val groups = mutableListOf<MutableList<Ride>>()
        rides.sortedBy { it.date }.forEach { r ->
            val g = groups.firstOrNull { g -> g[0].name == r.name && Math.abs(g[0].km - r.km) / g[0].km <= 0.10 }
            if (g != null) g += r else groups += mutableListOf(r)
        }
        return groups.filter { it.size >= 3 }
            .map { g -> Route(g[0].name, g.map { it.km }.sorted()[g.size / 2], g.sortedBy { it.date }, g[0].run) }
            .sortedByDescending { it.rides.size }
    }
}
