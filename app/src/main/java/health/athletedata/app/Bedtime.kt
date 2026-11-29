package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/**
 * Schlafenszeit-Tipp: Wann ins Bett, damit du vor der ersten Einheit (oder dem ersten Termin) morgen genug schläfst.
 * Schlafbedarf und Schlafschuld kommen aus get_daily_metrics, Uhrzeiten aus dem Kalender oder den Schwimmzeiten.
 */
object Bedtime {
    data class Tip(
        val bed: LocalTime, val wake: LocalTime, val sleepMin: Int,
        /** Was morgen früh ansteht (Titel), null = normale Weckzeit. */
        val first: String?, val firstAt: LocalTime?,
        val extraMin: Int,
    ) {
        val text: String get() = (first?.let { f ->
            t("Morgen ${firstAt?.let { Pool.fmt(it) + " " } ?: ""}$f", "Tomorrow ${firstAt?.let { Pool.fmt(it) + " " } ?: ""}$f")
        } ?: t("Weckzeit ${Pool.fmt(wake)}", "Wake-up ${Pool.fmt(wake)}")) +
            t(" – für ${hm(sleepMin)} h Schlaf bis ${Pool.fmt(bed)} ins Bett.", " – for ${hm(sleepMin)} h of sleep, be in bed by ${Pool.fmt(bed)}.")

        val debtNote: String? get() = if (extraMin >= 10) t("Inklusive $extraMin min extra gegen deine Schlafschuld.", "Includes $extraMin min extra for your sleep debt.") else null
    }

    private fun hm(min: Int) = "${min / 60}:${"%02d".format(min % 60)}"

    fun loadWake(p: android.content.SharedPreferences): LocalTime =
        runCatching { LocalTime.parse(p.getString("wake_time", "06:30")) }.getOrDefault(LocalTime.of(6, 30))

    fun saveWake(p: android.content.SharedPreferences, t: LocalTime) = p.edit().putString("wake_time", "%02d:%02d".format(t.hour, t.minute)).apply()

    /** Schlafbedarf und -schuld (min) aus der neuesten Zeile von get_daily_metrics. */
    fun needAndDebt(daily: JSONObject?): Pair<Double?, Double?> {
        val rows = daily?.optJSONArray("rows") ?: return null to null
        val list = (0 until rows.length()).map { rows.getJSONObject(it) }.sortedByDescending { it.optString("date") }
        fun JSONObject.n(k: String) = optDouble(k).takeIf { has(k) && !isNull(k) && !it.isNaN() }
        return list.firstNotNullOfOrNull { it.n("sleepNeedMin") } to list.firstNotNullOfOrNull { it.n("sleepDebtMin") }
    }

    /**
     * [plan]: get_planned_workouts, [calendar]: Termine (heute + morgen), [pool]: Schwimmzeiten.
     * Vor einer Einheit oder einem Termin plant der Tipp 60 min zum Aufstehen, Essen und Hinkommen ein.
     */
    fun tip(
        tomorrow: LocalDate, plan: JSONObject?, calendar: JSONObject?, pool: Map<Int, Pool.Day>,
        needMin: Double?, debtMin: Double?, defaultWake: LocalTime = LocalTime.of(6, 30),
    ): Tip {
        val sessions = plan?.optJSONArray("sessions")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
            .filter { it.optString("date") == tomorrow.toString() && !it.optString("sport").equals("Rest", true) && it.optString("status") != "completed" }
        val events = DayCheck.events(calendar, tomorrow)
        // Früheste Uhrzeit: Termin/gespiegelte Einheit aus dem Kalender oder – bei Schwimmen – das erste Bad-Fenster vor 9 Uhr
        val candidates = mutableListOf<Pair<String, LocalTime>>()
        events.firstOrNull()?.let { candidates += it.title to it.start }
        sessions.firstOrNull { it.optString("sport").equals("Swim", true) }?.let { s ->
            Pool.slotsOn(pool, tomorrow).firstOrNull()?.takeIf { it.from.isBefore(LocalTime.of(9, 0)) }?.let {
                candidates += s.optString("title").substringBefore(" – ").ifBlank { t("Schwimmen", "Swim") } to it.from
            }
        }
        val first = candidates.minByOrNull { it.second }?.takeIf { it.second.minusMinutes(60).isBefore(defaultWake) }
        val wake = first?.second?.minusMinutes(60) ?: defaultWake
        val need = (needMin ?: 480.0).coerceIn(360.0, 600.0)
        // Ein Viertel der Schuld zusätzlich, höchstens 45 min – nachholen geht nur in Etappen
        val extra = ((debtMin ?: 0.0) * 0.25).coerceIn(0.0, 45.0)
        val sleep = Math.round((need + extra) / 5).toInt() * 5
        val bed = wake.minusMinutes(sleep.toLong() + 15)    // 15 min zum Einschlafen
        return Tip(bed, wake, sleep, first?.first, first?.second, Math.round(extra).toInt())
    }
}
