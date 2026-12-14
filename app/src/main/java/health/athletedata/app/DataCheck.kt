package health.athletedata.app

import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/**
 * Daten-Check: Liefern alle verbundenen Quellen noch? Aus get_connection_status und get_data_coverage (28 Tage).
 * Warnt nur, wenn eine Quelle deutlich länger schweigt als sonst – eine Waage, die man einmal pro Woche nutzt, ist nach 6 Tagen nicht „weg“.
 */
object DataCheck {
    enum class Level { OK, INFO, WARN, BAD }

    data class Source(val id: String, val label: String, val level: Level, val status: String, val detail: String?)
    data class Issue(val level: Level, val text: String)
    data class Result(val sources: List<Source>, val issues: List<Issue>) {
        /** Für die Karte auf „Heute“: nur echte Probleme. */
        val alerts get() = issues.filter { it.level >= Level.WARN }
        val worst get() = (issues.map { it.level } + sources.map { it.level }).maxOrNull() ?: Level.OK
    }

    private const val WINDOW = 28

    private fun date(s: String?) = s?.takeIf { it.isNotBlank() && it != "null" }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    fun ago(days: Long) = when (days) {
        0L -> t("heute", "today")
        1L -> t("gestern", "yesterday")
        else -> t("vor $days Tagen", "$days days ago")
    }

    private fun short(d: LocalDate) = d.format(DateTimeFormatter.ofPattern(t("d.M.", "MMM d"), I18n.locale))

    /** Wie viele Tage im Fenster jede Quelle Daten geliefert hat (über alle Messwerte, höchster Wert). */
    private fun deliveries(coverage: JSONObject?): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        val m = coverage?.optJSONObject("metrics") ?: return out
        for (k in m.keys()) {
            val src = m.optJSONObject(k)?.optJSONObject("sources") ?: continue
            for (p in src.keys()) {
                val id = p.substringBefore('_').lowercase().let { if (p.startsWith("google_health")) "google_health" else it }
                out[id] = maxOf(out[id] ?: 0, src.optInt(p))
            }
        }
        return out
    }

    fun check(status: JSONObject?, coverage: JSONObject?, today: LocalDate): Result {
        val sources = mutableListOf<Source>()
        val issues = mutableListOf<Issue>()
        val seen = deliveries(coverage)
        status?.optJSONArray("connections").objects().forEach { c ->
            val id = c.optString("provider")
            val label = c.optString("label").ifBlank { id }
            val state = c.optString("state")
            when (state) {
                "removed", "not_linked", "records_only", "" -> return@forEach
                "auth_rejected" -> {
                    sources += Source(id, label, Level.BAD, t("Anmeldung abgelaufen", "Sign-in expired"), t("Bei athletedata neu verbinden", "Reconnect in athletedata"))
                    issues += Issue(Level.BAD, t("$label: Anmeldung abgelaufen – bei athletedata neu verbinden, sonst kommen keine Daten mehr.",
                        "$label: sign-in expired – reconnect in athletedata, otherwise no new data arrives."))
                    return@forEach
                }
            }
            if (!c.optBoolean("stores_records", true)) {
                sources += Source(id, label, Level.OK, t("verbunden", "connected"), t("wird bei Bedarf gelesen", "read when needed"))
                return@forEach
            }
            val newest = date(c.optString("newest_record_date")) ?: date(c.optString("last_arrival_at"))
            if (newest == null) {
                sources += Source(id, label, Level.INFO, t("noch keine Daten", "no data yet"),
                    date(c.optString("since"))?.let { t("verbunden seit ${short(it)}", "connected since ${short(it)}") })
                return@forEach
            }
            val days = ChronoUnit.DAYS.between(newest, today).coerceAtLeast(0)
            val n = seen[id.lowercase()] ?: seen[id.substringBefore('-').lowercase()] ?: 0
            // Erwarteter Abstand aus den letzten 28 Tagen; selten genutzte Quellen (Waage) dürfen länger schweigen.
            val limit = if (n == 0) 30.0 else maxOf(3.0, ceil(3.0 * WINDOW / n))
            val level = when {
                days > limit && n >= 7 -> Level.WARN
                days > limit -> Level.INFO
                else -> Level.OK
            }
            val what = t("letzte Daten ${ago(days)}", "last data ${ago(days)}")
            sources += Source(id, label, level, what, null)
            if (level == Level.WARN) issues += Issue(Level.WARN, t("$label hat seit $days Tagen nichts geliefert – sonst kommt fast täglich etwas. Synchronisiert die App noch?",
                "$label hasn't delivered anything for $days days – usually it does almost daily. Is the app still syncing?"))
        }

        // Fehlende Nächte bzw. HRV bis heute (die letzte Nacht kann morgens noch fehlen → ab 2 Tagen)
        val metrics = coverage?.optJSONObject("metrics")
        val end = date(coverage?.optJSONObject("period")?.optString("end")) ?: today
        listOf("sleep" to t("Schlaf", "sleep"), "hrv" to "HRV").forEach { (k, name) ->
            val m = metrics?.optJSONObject(k) ?: return@forEach
            if (m.optInt("days_present") == 0) return@forEach
            val open = m.optJSONArray("absent_ranges").objects().lastOrNull { date(it.optString("end")) == end }
            val len = open?.optInt("days") ?: 0
            if (len >= 2) issues += Issue(Level.WARN, t("Seit $len Tagen keine $name-Daten – Uhr nachts getragen und synchronisiert?",
                "No $name data for $len days – did you wear the watch at night and sync it?"))
        }
        // Tage, an denen die Uhr gar nichts geliefert hat: zählen nicht als Ruhe
        coverage?.optJSONArray("no_activity_ranges").objects().filter { it.optString("coverage") == "dark" }.forEach { r ->
            val a = date(r.optString("start")); val b = date(r.optString("end"))
            if (a != null && b != null) issues += Issue(Level.INFO, t("${short(a)}–${short(b)}: Die Uhr hat nichts geliefert – diese Tage zählen nicht als Ruhetage.",
                "${short(a)}–${short(b)}: the watch delivered nothing – these days don't count as rest days."))
        }
        sources.sortWith(compareByDescending<Source> { it.level }.thenBy { it.label.lowercase() })
        return Result(sources, issues.sortedByDescending { it.level })
    }
}
