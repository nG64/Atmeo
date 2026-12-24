package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject

/** Übersetzt strukturierte Einheiten (workoutBlocks) in Grafik-Abschnitte und lesbare Schritte. */
object Workout {

    /** Ein Abschnitt der Intervall-Grafik: Dauer (geschätzt) und Intensität 0 (Pause) … 5 (maximal). */
    data class Segment(val seconds: Double, val intensity: Int)

    /** Eine Zeile der Schrittliste. [indent] = innerhalb einer Wiederholung. */
    data class Step(val text: String, val intensity: Int, val indent: Boolean = false)

    data class Exercise(val name: String, val sets: String, val warmup: Boolean)

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONObject.band(k: String): Pair<Double, Double>? {
        val a = optJSONArray(k)
        a.range()?.let { return it }
        return d(k)?.let { it to it }
    }

    /** Intensität eines Schritts aus seinem Ziel. */
    fun intensity(b: JSONObject): Int {
        val kind = b.optString("kind")
        if (kind == "rest") return 0
        b.d("targetHrZone")?.let { return it.toInt().coerceIn(1, 5) }
        b.band("targetRpe")?.let { (lo, hi) ->
            val r = (lo + hi) / 2
            return when { r <= 3 -> 1; r <= 4.5 -> 2; r <= 6 -> 3; r <= 7.5 -> 4; else -> 5 }
        }
        b.band("targetFtpPct")?.let { (lo, hi) ->
            val p = (lo + hi) / 2
            return when { p < 56 -> 1; p < 76 -> 2; p < 91 -> 3; p < 106 -> 4; else -> 5 }
        }
        b.band("targetHrPctMax")?.let { (lo, hi) ->
            val p = (lo + hi) / 2
            return when { p < 68 -> 1; p < 78 -> 2; p < 85 -> 3; p < 92 -> 4; else -> 5 }
        }
        return when (kind) { "warmup", "cooldown" -> 1; else -> 2 }
    }

    /** Dauer eines Schritts in Sekunden; Distanzen werden je nach Sportart geschätzt. */
    fun seconds(b: JSONObject, sport: String): Double {
        b.d("durationSec")?.let { return it }
        val m = b.d("distanceMeters") ?: return 60.0
        return when (sport.lowercase()) {
            "swim" -> m / 100 * 120       // ~2:00 / 100 m
            "run" -> m / 1000 * 360       // ~6:00 / km
            else -> m / 1000 * 120        // ~30 km/h
        }
    }

    private fun blocks(session: JSONObject): List<JSONObject> {
        val arr = session.optJSONObject("workoutBlocks")?.optJSONArray("blocks") ?: JSONArray()
        return arr.objects()
    }

    fun isStrength(session: JSONObject) = blocks(session).any { it.optString("kind") == "strength" }

    fun segments(session: JSONObject): List<Segment> {
        val sport = session.optString("sport")
        val out = mutableListOf<Segment>()
        blocks(session).forEach { b ->
            when (b.optString("kind")) {
                "strength" -> {}
                "interval" -> {
                    val work = b.optJSONObject("work") ?: JSONObject()
                    val rest = b.optJSONObject("rest")
                    repeat(b.optInt("repeats", 1).coerceIn(0, 200)) {
                        out += Segment(seconds(work, sport), intensity(work))
                        if (rest != null) out += Segment(seconds(rest, sport), intensity(rest))
                    }
                }
                else -> out += Segment(seconds(b, sport), intensity(b))
            }
        }
        return out
    }

    private fun dur(sec: Double): String {
        val s = Math.round(sec).toInt()
        return when {
            s % 60 != 0 && s < 600 -> if (s < 60) "$s s" else "${s / 60}:${"%02d".format(s % 60)} min"
            s >= 3600 && s % 3600 == 0 -> "${s / 3600} h"
            s >= 3600 -> "${s / 3600}:${"%02d".format(s % 3600 / 60)} h"
            else -> "${s / 60} min"
        }
    }

    private fun extent(b: JSONObject): String? =
        b.d("distanceMeters")?.let { m -> if (m >= 1000) "${I18n.decimal((m / 1000).toString().removeSuffix(".0"))} km" else "${m.toInt()} m" }
            ?: b.d("durationSec")?.let { dur(it) }

    private fun pace(sec: Double) = "${sec.toInt() / 60}:${"%02d".format(sec.toInt() % 60)}"

    private fun target(b: JSONObject, sport: String = ""): String? {
        b.d("targetHrZone")?.let { return t("Pulszone ${it.toInt()}", "HR zone ${it.toInt()}") }
        b.band("targetRpe")?.let { (lo, hi) -> return if (lo == hi) "RPE ${lo.toInt()}" else "RPE ${lo.toInt()}–${hi.toInt()}" }
        b.band("targetFtpPct")?.let { (lo, hi) -> return "${lo.toInt()}–${hi.toInt()} % FTP" }
        b.band("targetPowerWatts")?.let { (lo, hi) -> return "${lo.toInt()}–${hi.toInt()} W" }
        b.band("targetPaceSecPerKm")?.let { (lo, hi) ->
            return if (sport.equals("swim", true)) "${pace(lo / 10)}–${pace(hi / 10)} /100 m" else "${pace(lo)}–${pace(hi)} /km"
        }
        b.band("targetHrBpm")?.let { (lo, hi) -> return "${lo.toInt()}–${hi.toInt()} bpm" }
        if (b.optBoolean("freeEffort")) return t("frei", "free")
        return null
    }

    private val kindDe get() = mapOf("warmup" to t("Einwärmen", "Warm-up"), "cooldown" to t("Ausklang", "Cool-down"), "steady" to t("Gleichmäßig", "Steady"), "rest" to t("Pause", "Rest"), "ramp" to t("Steigerung", "Build"))
    private val strokeDe get() = mapOf("freestyle" to t("Kraul", "Freestyle"), "backstroke" to t("Rücken", "Backstroke"), "breaststroke" to t("Brust", "Breaststroke"), "butterfly" to t("Delfin", "Butterfly"), "drill" to t("Technik", "Drill"), "mixed" to t("gemischt", "mixed"), "im" to t("Lagen", "IM"))

    /** Trittfrequenz (Rad, rpm) bzw. Schrittfrequenz (Laufen, spm). */
    private fun cadence(b: JSONObject, sport: String): String? {
        val (lo, hi) = b.band("targetCadence") ?: return null
        val unit = if (sport.equals("run", true)) "spm" else "rpm"
        return if (lo == hi) "${lo.toInt()} $unit" else "${lo.toInt()}–${hi.toInt()} $unit"
    }

    private fun stepText(b: JSONObject, sport: String = ""): String {
        val label = b.optString("label").takeIf { it.isNotBlank() }
        val stroke = b.optString("swimStroke").takeIf { it.isNotBlank() }?.let { strokeDe[it] ?: it }
        val name = label ?: stroke ?: kindDe[b.optString("kind")] ?: b.optString("kind")
        // Technik-Übung mit eigenem Namen: „Technik“ davor, damit klar ist, dass es kein normales Kraul ist
        val shown = if (label != null && b.optString("swimStroke") == "drill") "${t("Technik", "Drill")}: $label" else name
        return listOfNotNull(extent(b), shown, target(b, sport), cadence(b, sport)).joinToString(" · ")
    }

    fun steps(session: JSONObject): List<Step> {
        val sport = session.optString("sport")
        val out = mutableListOf<Step>()
        blocks(session).forEach { b ->
            when (b.optString("kind")) {
                "strength" -> {}
                "interval" -> {
                    val label = b.optString("label").takeIf { it.isNotBlank() }
                    out += Step(t("${b.optInt("repeats", 1)}× wiederholen", "Repeat ${b.optInt("repeats", 1)}×") + (label?.let { " – $it" } ?: ""), -1)
                    b.optJSONObject("work")?.let { out += Step(stepText(it, sport), intensity(it), indent = true) }
                    b.optJSONObject("rest")?.let { out += Step(stepText(it, sport), 0, indent = true) }
                }
                else -> out += Step(stepText(b, sport), intensity(b))
            }
        }
        return out
    }

    /** Kraftübungen zusammengefasst (gleiche Übung hintereinander = eine Zeile). */
    fun exercises(session: JSONObject): List<Exercise> {
        val out = mutableListOf<Pair<String, MutableList<String>>>()
        val warm = mutableSetOf<String>()
        blocks(session).filter { it.optString("kind") == "strength" }.forEach { b ->
            val name = b.optString("exerciseName").ifBlank { b.optString("exerciseCategory") }
            val sets = b.optInt("sets", 1)
            // Wiederholungsbereich („8–12“) statt nur der Untergrenze, wenn der Plan einen vorgibt
            val what = b.optJSONArray("repRange").range()?.takeIf { it.first != it.second }?.let { "${it.first.toInt()}–${it.second.toInt()}" }
                ?: b.d("reps")?.let { "${it.toInt()}" } ?: b.d("durationSec")?.let { dur(it) } ?: "max"
            val w = b.d("weightKg")?.let { " × ${I18n.decimal(it.toString().removeSuffix(".0"))} kg" } ?: ""
            val txt = (if (sets > 1) "$sets×" else "") + what + w
            if (out.lastOrNull()?.first == name) out.last().second += txt else out += name to mutableListOf(txt)
            if (b.optBoolean("isWarmup")) warm += name
        }
        return out.map { (n, s) -> Exercise(n, s.joinToString(", "), n in warm) }
    }

    /** Geplante Sätze je Kraftübung, für das kleine Bild der Einheit. */
    fun setCounts(session: JSONObject): List<Int> {
        val out = mutableListOf<Pair<String, Int>>()
        blocks(session).filter { it.optString("kind") == "strength" }.forEach { b ->
            val name = b.optString("exerciseName").ifBlank { b.optString("exerciseCategory") }; val n = b.optInt("sets", 1).coerceIn(1, 12)
            if (out.lastOrNull()?.first == name) out[out.lastIndex] = name to out.last().second + n else out += name to n
        }
        return out.map { it.second }
    }

    /** Eine gemachte Kraftübung neben dem Plan: [plan] z. B. „3×8–12 × 10 kg“, Sätze geplant/gemacht. */
    data class StrengthRow(val plan: String?, val plannedSets: Int?, val doneSets: Int)
    data class StrengthCompare(val rows: List<StrengthRow>, val plannedSets: Int, val doneSets: Int)

    /**
     * Kraft: gemachte Übungen ([done] = strengthExercises) gegen den Plan. Gepaart wird nach Name, sonst nach
     * Reihenfolge, wenn beide gleich viele Übungen haben (Hevy übersetzt Namen, z. B. „Rumänisches Kreuzheben“).
     */
    fun strengthCompare(plan: JSONObject?, done: JSONArray?): StrengthCompare? {
        val p = plan ?: return null
        val ex = done.objects()
        if (ex.isEmpty()) return null
        // Plan: gleiche Übung hintereinander zusammenfassen, Aufwärmen nicht mitzählen
        val planned = mutableListOf<Triple<String, Int, MutableList<String>>>()
        blocks(p).filter { it.optString("kind") == "strength" && !it.optBoolean("isWarmup") }.forEach { b ->
            val name = b.optString("exerciseName").ifBlank { b.optString("exerciseCategory") }
            val sets = b.optInt("sets", 1)
            val what = b.optJSONArray("repRange").range()?.takeIf { it.first != it.second }?.let { "${it.first.toInt()}–${it.second.toInt()}" }
                ?: b.d("reps")?.let { "${it.toInt()}" } ?: b.d("durationSec")?.let { dur(it) } ?: "max"
            val w = b.d("weightKg")?.let { " × ${I18n.decimal(it.toString().removeSuffix(".0"))} kg" } ?: ""
            val txt = "$sets×$what$w"
            val last = planned.lastOrNull()
            if (last?.first == name) { planned[planned.lastIndex] = Triple(name, last.second + sets, last.third.apply { add(txt) }) }
            else planned += Triple(name, sets, mutableListOf(txt))
        }
        if (planned.isEmpty()) return null
        fun key(n: String) = n.lowercase().filter { it.isLetterOrDigit() }
        val byOrder = planned.size == ex.size
        val rows = ex.mapIndexed { i, e ->
            val doneSets = e.optInt("workingSets", e.optJSONArray("sets").objects().count { it.optString("type") != "warmup" })
            val match = planned.firstOrNull { key(it.first) == key(e.optString("name")) } ?: planned.getOrNull(i)?.takeIf { byOrder }
            StrengthRow(match?.third?.joinToString(", "), match?.second, doneSets)
        }
        return StrengthCompare(rows, planned.sumOf { it.second }, rows.sumOf { it.doneSets })
    }
}
