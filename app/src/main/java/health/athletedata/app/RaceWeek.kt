package health.athletedata.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** Rennwoche: die letzten 7 Tage vor dem Zielrennen – Tapering, Carb-Loading, Packliste und Ablauf am Renntag. */
object RaceWeek {
    fun daysTo(race: LocalDate, today: LocalDate) = ChronoUnit.DAYS.between(today, race)
    fun active(race: LocalDate, today: LocalDate) = daysTo(race, today) in 0..7

    data class Taper(
        /** Belastung der letzten 7 Tage gegenüber dem Wochenschnitt der 3 Wochen davor (negativ = weniger). */
        val loadChangePct: Double?,
        /** Geschätzte Form (TSB) am Renntag, mit den geplanten Einheiten bis dahin. */
        val tsbRaceDay: Double?,
    ) {
        val loadOk get() = loadChangePct?.let { it <= -20 }
        val formOk get() = tsbRaceDay?.let { it >= 5 }
    }

    private fun JSONObject.d(k: String) = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun rows(o: JSONObject?) = o?.optJSONArray("rows")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()

    fun taper(daily: JSONObject?, plan: JSONObject?, race: LocalDate, today: LocalDate): Taper {
        val r = rows(daily)
        fun load(from: LocalDate, to: LocalDate) = r.filter { val d = it.optString("date"); d >= from.toString() && d <= to.toString() }
            .sumOf { it.d("dailyLoad") ?: 0.0 }
        val last7 = load(today.minusDays(7), today.minusDays(1))
        val before = load(today.minusDays(28), today.minusDays(8)) / 3
        val change = if (before > 0) (last7 / before - 1) * 100 else null
        // Form am Renntag: CTL/ATL mit der geplanten Belastung fortschreiben (1 min ≈ 0,8 Lastpunkte)
        val last = r.filter { it.d("ctl") != null && it.d("atl") != null }.maxByOrNull { it.optString("date") }
        val tsb = last?.let { row ->
            var ctl = row.d("ctl")!!; var atl = row.d("atl")!!
            val planned = plan?.optJSONArray("sessions")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()
            var d = LocalDate.parse(row.optString("date")).plusDays(1)
            while (d.isBefore(race)) {
                val l = planned.filter { it.optString("date") == d.toString() && it.optString("status") != "skipped" }
                    .sumOf { it.d("targetLoad") ?: ((it.d("targetDurationMin") ?: 0.0) * 0.8) }
                ctl += (l - ctl) / 42; atl += (l - atl) / 7; d = d.plusDays(1)
            }
            ctl - atl
        }
        return Taper(change, tsb)
    }

    /** Carb-Loading: 10 g pro kg an den zwei Tagen vor dem Rennen. */
    fun carbLoading(race: LocalDate, weightKg: Double?): List<Pair<LocalDate, Int>> {
        val w = weightKg ?: return emptyList()
        val g = ((w * 10) / 10).roundToInt() * 10
        return listOf(race.minusDays(2) to g, race.minusDays(1) to g)
    }

    data class Item(val id: String, val group: String, val text: String)

    enum class Kind { TRI, RUN, BIKE }

    /** Art des Rennens aus Name und Notiz; im Zweifel Triathlon. */
    fun kind(r: Race): Kind {
        val txt = "${r.name} ${r.notes.orEmpty()}".lowercase()
        when (RaceDistances.detect(r.name, r.notes)?.sport) {
            "run" -> return Kind.RUN
            "ride" -> return Kind.BIKE
            "tri" -> return Kind.TRI
        }
        if (listOf("tri", "ironman", "distanz", "70.3").any { it in txt }) return Kind.TRI
        if (listOf("marathon", "lauf", "run", "10k", "10 km", "5k", "trail").any { it in txt }) return Kind.RUN
        if (listOf("rad", "bike", "fondo", "rtf", "zeitfahren", "cycl").any { it in txt }) return Kind.BIKE
        return Kind.TRI
    }

    /** Packliste je nach Rennen: Triathlon mit allen drei Disziplinen, sonst nur die passende. */
    fun defaultItems(r: Race): List<Item> {
        val tri = kind(r) == Kind.TRI
        val runOnly = kind(r) == Kind.RUN
        val list = mutableListOf(
            Item("bib", "🏷️", t("Startnummer, Startnummernband, Ausweis", "Race number, number belt, ID")),
            Item("watch", "⌚", t("Uhr und Pulsgurt geladen", "Watch and HR strap charged")),
            Item("fuel", "🍌", t("Gels, Riegel und Salztabletten nach Verpflegungsplan", "Gels, bars and salt tabs per fueling plan")),
            Item("breakfast", "🥣", t("Frühstück für den Renntag", "Race-day breakfast")),
        )
        if (tri) list += listOf(
            Item("wetsuit", "🏊", t("Neoprenanzug, Brille (2×), Badekappe", "Wetsuit, goggles (2×), swim cap")),
            Item("bike", "🚴", t("Rad gecheckt, Helm, Radschuhe", "Bike checked, helmet, bike shoes")),
            Item("bottles", "🚴", t("Flaschen gefüllt, Pumpe, Ersatzschlauch", "Bottles filled, pump, spare tube")),
            Item("tri", "🏃", t("Laufschuhe mit Schnellschnürsenkeln, Kappe", "Run shoes with elastic laces, cap")),
            Item("bags", "🎒", t("Wechselbeutel beschriftet", "Transition bags labelled")),
        ) else if (runOnly) list += listOf(
            Item("shoes", "🏃", t("Laufschuhe und Socken", "Run shoes and socks")),
            Item("cap", "🧢", t("Kappe oder Sonnenbrille", "Cap or sunglasses")),
        ) else list += listOf(
            Item("bike", "🚴", t("Rad gecheckt, Helm, Radschuhe", "Bike checked, helmet, bike shoes")),
            Item("bottles", "🚴", t("Flaschen gefüllt, Pumpe, Ersatzschlauch", "Bottles filled, pump, spare tube")),
        )
        list += listOf(
            Item("sun", "🧴", t("Sonnencreme, Vaseline", "Sunscreen, petroleum jelly")),
            Item("after", "👕", t("Wechselkleidung für danach", "Change of clothes for afterwards")),
        )
        return list
    }

    private fun key(r: Race) = "pack_${r.date}"

    fun checked(p: SharedPreferences, r: Race): Set<String> = p.getStringSet(key(r), emptySet()).orEmpty()
    fun setChecked(p: SharedPreferences, r: Race, ids: Set<String>) { p.edit().putStringSet(key(r), ids).apply() }

    fun custom(p: SharedPreferences): List<Item> = runCatching {
        val a = JSONArray(p.getString("pack_custom", "[]")); (0 until a.length()).map { Item("c_" + a.getString(it).hashCode(), "✏️", a.getString(it)) }
    }.getOrDefault(emptyList())
    fun addCustom(p: SharedPreferences, text: String) {
        val a = runCatching { JSONArray(p.getString("pack_custom", "[]")) }.getOrDefault(JSONArray()).put(text)
        p.edit().putString("pack_custom", a.toString()).apply()
    }

    fun startTime(p: SharedPreferences, r: Race): LocalTime? = p.getString("race_start_${r.date}", null)?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    fun setStartTime(p: SharedPreferences, r: Race, t: LocalTime) { p.edit().putString("race_start_${r.date}", "%02d:%02d".format(t.hour, t.minute)).apply() }

    /** Ablauf am Renntag rückwärts vom Start; [breakfastCarbs] = 2 g/kg, wenn das Gewicht bekannt ist. */
    fun timeline(start: LocalTime, r: Race, weightKg: Double?): List<Pair<LocalTime, String>> {
        val tri = kind(r) == Kind.TRI
        val carbs = weightKg?.let { ((it * 2) / 10).roundToInt() * 10 }
        return listOfNotNull(
            start.minusMinutes(195) to t("Aufstehen", "Get up"),
            start.minusMinutes(180) to (t("Frühstück", "Breakfast") + (carbs?.let { t(" · etwa $it g Kohlenhydrate", " · about $it g carbs") } ?: "")),
            if (tri) start.minusMinutes(90) to t("Wechselzone einrichten", "Set up transition") else start.minusMinutes(60) to t("Ankommen, Startbeutel abgeben", "Arrive, drop bag"),
            start.minusMinutes(30) to (if (tri) t("Neo an, Einschwimmen", "Wetsuit on, swim warm-up") else t("Einlaufen", "Warm-up jog")),
            start.minusMinutes(10) to t("Letztes Gel und ein paar Schlucke", "Last gel and a few sips"),
            start to t("Start", "Start"),
        )
    }
}
