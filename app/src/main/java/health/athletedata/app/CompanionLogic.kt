package health.athletedata.app

import org.json.JSONObject

/** Trainings-Begleiter: Schritte einer Einheit und Zeitrechnung. Die Zeit wird immer aus Startzeit und Pausen berechnet. */
object CompanionLogic {
    data class Step(val name: String, val seconds: Int, val zone: Int, val target: String, val sub: String)

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONObject.band(k: String) = optJSONArray(k).range() ?: d(k)?.let { it to it }

    /** Leistungszonen nach Coggan in % der Schwellenleistung. */
    private val ZONE_PCT = listOf(40 to 55, 56 to 75, 76 to 90, 91 to 105, 106 to 120)
    fun zoneName(z: Int) = when (z) {
        1 -> t("Sehr locker", "Very easy"); 2 -> t("Grundlage", "Endurance"); 3 -> t("Zügig", "Tempo")
        4 -> t("Schwelle", "Threshold"); 5 -> t("Sehr hart", "Very hard"); else -> t("Locker", "Easy")
    }

    private fun range(lo: Double, hi: Double, unit: String) = if (Math.round(lo) == Math.round(hi)) "${Math.round(lo)} $unit" else "${Math.round(lo)}–${Math.round(hi)} $unit"

    /** Zone 0 = keine belegte Zone. Watt-Ziele werden über die FTP eingeordnet, Pace-Ziele gar nicht. */
    fun zone(b: JSONObject, ftp: Double?): Int {
        if (b.optString("kind") == "rest") return 0
        if (listOf("targetHrZone", "targetRpe", "targetFtpPct", "targetHrPctMax").any { b.has(it) && !b.isNull(it) }) return Workout.intensity(b)
        val (a, c) = b.band("targetPowerWatts") ?: return 0
        val pct = (a + c) / 2 / (ftp?.takeIf { it > 0 } ?: return 0) * 100
        return when { pct < 56 -> 1; pct < 76 -> 2; pct < 91 -> 3; pct < 106 -> 4; else -> 5 }
    }

    /** Ziel eines Schritts: groß angezeigter Text und Zusatz darunter. */
    fun target(b: JSONObject, sport: String, ftp: Double?): Pair<String, String> {
        val zone = zone(b, ftp)
        val cad = b.band("targetCadence")?.let { (a, c) -> (if (sport.equals("run", true)) t("Schrittfrequenz ", "Cadence ") else t("Trittfrequenz ", "Cadence ")) + if (a == c) "${a.toInt()}" else "${a.toInt()}–${c.toInt()}" }
        val zoneText = if (zone > 0) "Zone $zone" else null
        fun out(main: String, extra: String? = zoneText) = main to listOfNotNull(extra, cad).joinToString(" · ")
        val ride = sport.equals("ride", true)
        b.band("targetPowerWatts")?.let { (a, c) -> return out(range(a, c, "W")) }
        b.band("targetFtpPct")?.let { (a, c) -> return if (ftp != null) out(range(a * ftp / 100, c * ftp / 100, "W")) else out(range(a, c, "% FTP")) }
        b.band("targetPaceSecPerKm")?.let { (a, c) ->
            val swim = sport.equals("swim", true); val f = if (swim) 10.0 else 1.0
            return out("${Intervals.pace(a / f)}–${Intervals.pace(c / f)}" + if (swim) " /100 m" else " /km")
        }
        b.band("targetHrBpm")?.let { (a, c) -> return out(range(a, c, "bpm")) }
        if (ride && ftp != null && zone in 1..5) ZONE_PCT[zone - 1].let { (a, c) -> return out(range(a * ftp / 100, c * ftp / 100, "W")) }
        b.d("targetHrZone")?.let { return out(t("Pulszone ${it.toInt()}", "HR zone ${it.toInt()}"), null) }
        b.band("targetRpe")?.let { (a, c) -> return out(if (a == c) "RPE ${a.toInt()}" else "RPE ${a.toInt()}–${c.toInt()}", zoneName(zone)) }
        return out(if (b.optString("kind") in setOf("warmup", "cooldown", "rest")) t("Locker", "Easy") else t("Nach Gefühl", "By feel"))
    }

    fun steps(session: JSONObject?, ftp: Double?): List<Step> {
        if (session == null || Workout.isStrength(session) || session.optString("sport").equals("strength", true)) return emptyList()
        val sport = session.optString("sport")
        val out = mutableListOf<Step>()
        fun add(b: JSONObject, fallback: String) {
            val sec = Math.round(Workout.seconds(b, sport)).toInt(); if (sec <= 0) return
            val name = b.optString("label").takeIf { it.isNotBlank() }
            val (main, sub) = target(b, sport, ftp)
            val dist = b.d("distanceMeters")?.let { "${it.toInt()} m" }
            out += Step(if (name != null && fallback.contains(" ")) "$name · $fallback" else name ?: fallback, sec, zone(b, ftp).takeIf { it > 0 } ?: if (b.optString("kind") == "rest" || b.optString("kind") in setOf("warmup", "cooldown")) 1 else 2, main, listOfNotNull(dist, sub.ifBlank { null }).joinToString(" · "))
        }
        session.optJSONObject("workoutBlocks")?.optJSONArray("blocks").objects().forEach { b ->
            when (b.optString("kind")) {
                "strength" -> {}
                "interval" -> {
                    val n = b.optInt("repeats", 1).coerceIn(0, 100)
                    for (i in 1..n) {
                        b.optJSONObject("work")?.let { add(it, t("Intervall $i von $n", "Interval $i of $n")) }
                        b.optJSONObject("rest")?.let { add(it, t("Locker", "Easy")) }
                    }
                }
                "warmup" -> add(b, t("Einwärmen", "Warm-up"))
                "cooldown" -> add(b, t("Ausklang", "Cool-down"))
                "rest" -> add(b, t("Pause", "Rest"))
                else -> add(b, t("Gleichmäßig", "Steady"))
            }
        }
        return out
    }

    /** Eingang nur für offene Einheiten ab heute mit mindestens zwei Schritten. */
    fun offers(session: JSONObject, today: String) = session.optString("date").take(10) >= today &&
        session.optString("status") !in setOf("completed", "skipped", "moved") && steps(session, null).size >= 2

    /** [startMs] null = noch nicht gestartet; [pausedMs] = seit wann angehalten; [shiftMs] aus Pausen und Sprüngen. */
    data class Clock(val startMs: Long? = null, val pausedMs: Long? = null, val shiftMs: Long = 0) {
        val started get() = startMs != null
        val running get() = startMs != null && pausedMs == null
        fun elapsed(now: Long, total: Int): Long = if (startMs == null) shiftMs.coerceIn(0, total * 1000L) else ((pausedMs ?: now) - startMs + shiftMs).coerceIn(0, total * 1000L)
        fun start(now: Long) = if (started) resume(now) else Clock(now, null, shiftMs)
        fun pause(now: Long) = if (running) copy(pausedMs = now) else this
        fun resume(now: Long) = if (pausedMs != null) copy(pausedMs = null, shiftMs = shiftMs - (now - pausedMs)) else this
        fun seek(toMs: Long, now: Long) = if (startMs == null) copy(shiftMs = toMs) else copy(shiftMs = toMs - ((pausedMs ?: now) - startMs))
    }

    /** [index] = aktueller Schritt, [left] = Sekunden bis zu seinem Ende, [fraction] = erledigter Anteil. */
    data class Position(val index: Int, val left: Int, val fraction: Float, val done: Boolean)

    fun total(steps: List<Step>) = steps.sumOf { it.seconds }
    fun startOf(steps: List<Step>, i: Int) = steps.take(i).sumOf { it.seconds } * 1000L

    fun position(steps: List<Step>, elapsedMs: Long): Position {
        if (steps.isEmpty()) return Position(0, 0, 0f, true)
        var from = 0L
        steps.forEachIndexed { i, s ->
            val to = from + s.seconds * 1000L
            if (elapsedMs < to) return Position(i, ((to - elapsedMs + 999) / 1000).toInt(), ((elapsedMs - from).toFloat() / (to - from)).coerceIn(0f, 1f), false)
            from = to
        }
        return Position(steps.lastIndex, 0, 1f, true)
    }

    /** Ziel beim Springen: vorwärts an den nächsten Anfang, rückwärts erst an den eigenen, in den ersten 3 s an den vorigen. */
    fun jump(steps: List<Step>, elapsedMs: Long, forward: Boolean): Long {
        val p = position(steps, elapsedMs)
        if (forward) return startOf(steps, p.index + 1)
        if (p.done) return startOf(steps, steps.lastIndex.coerceAtLeast(0))
        val own = startOf(steps, p.index)
        return if (elapsedMs - own > 3000 || p.index == 0) own else startOf(steps, p.index - 1)
    }

    fun clock(sec: Int) = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)
    fun announce(s: Step) = "${s.name}. ${s.target.replace("–", t(" bis ", " to ")).replace(" W", t(" Watt", " watts"))}."
}
