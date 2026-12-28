package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Notizen und Wehwehchen: lokal gespeichert (für den Verlauf) und auf Wunsch als Coaching-Notiz bei athletedata,
 * damit der Coach-Plan sie berücksichtigen kann.
 */
object Notes {
    enum class Kind(val emoji: String, val de: String, val en: String) {
        PAIN("🩹", "Schmerz", "Pain"), ILL("🤒", "Krank", "Ill"), TIRED("🥱", "Müde / schlapp", "Tired / flat"), OTHER("📝", "Notiz", "Note");
        val title get() = if (I18n.en) en else de
    }

    /** Körperstellen (deutsch gespeichert, damit der Verlauf beim Sprachwechsel zusammenbleibt). */
    val areas = listOf("Achillessehne" to "Achilles", "Wade" to "Calf", "Knie" to "Knee", "Schienbein" to "Shin", "Fuß" to "Foot",
        "Hüfte" to "Hip", "Oberschenkel" to "Thigh", "Rücken" to "Back", "Nacken" to "Neck", "Schulter" to "Shoulder", "Sonstiges" to "Other")
    fun areaName(a: String) = if (I18n.en) areas.firstOrNull { it.first == a }?.second ?: a else a
    private fun low(a: String) = areaName(a).let { if (it == "Achilles") it else it.lowercase() }
    /** Gibt es die Stelle links und rechts? */
    fun paired(a: String?) = a != null && a != "Rücken" && a != "Nacken" && a != "Sonstiges"
    /** Stelle mit Seite: „Wade links“ bzw. „Left calf“; [side] = L, R oder leer. */
    fun areaName(a: String, side: String) = when (side) { "L" -> t("${areaName(a)} links", "Left ${low(a)}"); "R" -> t("${areaName(a)} rechts", "Right ${low(a)}"); else -> areaName(a) }

    /** [severity] 0 = wieder gut … 5 = stark; [side] = L, R oder leer (beide bzw. nicht angegeben). */
    data class Note(val id: String, val date: String, val kind: Kind, val area: String?, val severity: Int, val text: String, val synced: Boolean = false, val side: String = "") {
        fun toJson(): JSONObject = JSONObject().put("id", id).put("date", date).put("kind", kind.name).put("area", area ?: JSONObject.NULL)
            .put("sev", severity).put("text", text).put("synced", synced).apply { if (side.isNotEmpty()) put("side", side) }

        /** Thema für den Verlauf: Schmerz je Körperstelle und Seite, sonst die Art. */
        val topic get() = if (kind == Kind.PAIN && area != null) "PAIN:$area" + (if (side.isEmpty()) "" else ":$side") else kind.name
        val label get() = if (kind == Kind.PAIN && area != null) areaName(area, side) else kind.title

        companion object {
            fun fromJson(o: JSONObject) = Note(o.optString("id"), o.optString("date"), runCatching { Kind.valueOf(o.optString("kind")) }.getOrDefault(Kind.OTHER),
                o.optString("area").takeIf { o.has("area") && !o.isNull("area") && it.isNotBlank() }, o.optInt("sev"), o.optString("text"), o.optBoolean("synced"), o.optString("side").takeIf { it == "L" || it == "R" }.orEmpty())
        }
    }

    fun load(p: android.content.SharedPreferences): List<Note> = dedupe(runCatching {
        JSONArray(p.getString("notes", "[]")).let { a -> (0 until a.length()).map { Note.fromJson(a.getJSONObject(it)) } }
    }.getOrDefault(emptyList()))

    private val newest = compareBy<Note>({ it.date }, { it.id.length }, { it.id })

    /** Ein Eintrag pro Thema und Tag (der zuletzt gespeicherte bleibt), neueste zuerst. */
    fun dedupe(notes: List<Note>): List<Note> =
        notes.groupBy { it.topic to it.date }.values.map { v -> v.maxWith(newest) }.sortedWith(newest.reversed())

    /** Fügt [n] ein und ersetzt einen Eintrag desselben Themas vom selben Tag. Gibt die neue Liste und den ersetzten Eintrag zurück. */
    fun upsert(notes: List<Note>, n: Note): Pair<List<Note>, Note?> {
        val old = notes.filter { it.topic == n.topic && it.date == n.date }.maxWithOrNull(newest)
        return dedupe(notes.filterNot { it.topic == n.topic && it.date == n.date } + n) to old
    }

    /** Muss der Coach davon erfahren? Nur wenn sich Stärke oder Text gegenüber dem heutigen Eintrag geändert haben. */
    fun changed(old: Note?, n: Note) = old == null || old.severity != n.severity || old.text.trim() != n.text.trim()

    /** Letzter Eintrag des Themas von einem früheren Tag (für „vorher …“ in der Coaching-Notiz). */
    fun previous(notes: List<Note>, n: Note): Note? = notes.filter { it.topic == n.topic && it.date < n.date }.maxWithOrNull(newest)

    /** Stärke als Wort: 1–2 leicht, 3 mittel, 4–5 stark. */
    fun sevWord(s: Int) = when { s <= 0 -> t("wieder gut", "fine again"); s <= 2 -> t("leicht", "mild"); s == 3 -> t("mittel", "moderate"); else -> t("stark", "severe") }

    fun save(p: android.content.SharedPreferences, notes: List<Note>) =
        p.edit().putString("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } }.toString()).apply()

    /** Ein Thema mit seinem Verlauf (neueste Notiz zuerst). */
    data class Issue(val topic: String, val notes: List<Note>) {
        val latest get() = notes.first()
        /** Beginn der laufenden Phase: alles seit dem letzten „wieder gut“. */
        val since get() = if (latest.kind == Kind.OTHER) notes.last().date else notes.drop(1).takeWhile { it.severity > 0 }.lastOrNull()?.date ?: latest.date
        /** −1 besser, 0 gleich, +1 schlechter (gegenüber der vorigen Notiz). */
        val trend get() = notes.getOrNull(1)?.let { prev -> Integer.signum(latest.severity - prev.severity) } ?: 0
        val resolved get() = latest.severity == 0
        /** Anzahl Tage von der ersten bis zur letzten Notiz (beide mitgezählt). */
        val days get() = runCatching { java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(since), LocalDate.parse(latest.date)).toInt() + 1 }.getOrDefault(1)
        /** Die letzten [n] Tage des Themas, älteste zuerst (ein Eintrag pro Tag). */
        fun recent(n: Int = 7) = notes.distinctBy { it.date }.take(n).reversed()
    }

    /** Offene Themen: letzte Notiz der letzten [days] Tage und noch nicht „wieder gut“ (oder erst heute gut geworden). */
    fun issues(notes: List<Note>, today: LocalDate, days: Long = 21): List<Issue> =
        dedupe(notes).groupBy { it.topic }.map { (k, v) -> Issue(k, v) }
            .filter { i -> i.latest.date >= today.minusDays(days).toString() && (!i.resolved || i.latest.date == today.toString()) }
            .filter { it.latest.kind != Kind.OTHER || it.latest.date >= today.minusDays(3).toString() }
            .sortedByDescending { it.latest.date }

    /** Hinweis für die Tagesempfehlung, wenn ein offenes Thema (krank, Schmerz, müde) eingetragen ist – sonst null. */
    fun advice(notes: List<Note>, today: LocalDate): String? {
        val open = issues(notes, today, 7).filter { !it.resolved && it.latest.kind != Kind.OTHER }
        val i = open.sortedWith(compareBy<Issue>({ if (it.latest.kind == Kind.ILL) 0 else 1 }, { -it.latest.severity })).firstOrNull() ?: return null
        val n = i.latest
        val head = t("${n.kind.emoji} Du hast „${n.label}“ eingetragen (${n.severity} · ${sevWord(n.severity)})",
            "${n.kind.emoji} You logged “${n.label}” (${n.severity} · ${sevWord(n.severity)})")
        val tip = when (n.kind) {
            Kind.ILL -> if (n.severity >= 3) t("heute kein Training – erst gesund werden.", "no training today – get well first.")
                else t("heute höchstens locker und nur ohne Fieber oder Symptome unterhalb des Halses.", "easy at most today, and only without fever or symptoms below the neck.")
            Kind.PAIN -> if (n.severity >= 3) t("belaste die Stelle heute nicht – lieber eine andere Sportart oder Pause.", "don't load it today – pick another sport or rest.")
                else t("locker ist okay, solange der Schmerz dabei nicht zunimmt.", "easy is fine as long as the pain doesn't increase.")
            else -> if (n.severity >= 4) t("heute Pause oder nur sehr locker.", "rest today or keep it very easy.")
                else t("nimm Intensität raus, wenn es sich schwer anfühlt.", "drop the intensity if it feels hard.")
        }
        return "$head – $tip"
    }

    /** Wiedereinstieg nach „wieder gut“ bei Krankheit. */
    data class Comeback(val day: Int, val of: Int, val sickDays: Int, val phase: Int)

    /** Läuft gerade ein Wiedereinstieg? Dauer: Krankheitstage + 2, mindestens 3, höchstens 7 Tage. */
    fun comeback(notes: List<Note>, today: LocalDate): Comeback? {
        val ill = dedupe(notes).filter { it.kind == Kind.ILL }.sortedWith(newest.reversed())
        val well = ill.firstOrNull()?.takeIf { it.severity == 0 } ?: return null
        val sick = ill.drop(1).takeWhile { it.severity > 0 }
        if (sick.isEmpty()) return null
        val wellDate = runCatching { LocalDate.parse(well.date) }.getOrNull() ?: return null
        val first = runCatching { LocalDate.parse(sick.last().date) }.getOrNull() ?: return null
        val sickDays = java.time.temporal.ChronoUnit.DAYS.between(first, wellDate).toInt().coerceAtLeast(1)
        val of = (sickDays + 2).coerceIn(3, 7)
        val day = java.time.temporal.ChronoUnit.DAYS.between(wellDate, today).toInt() + 1
        if (day < 1 || day > of) return null
        val phase = when { day * 3 <= of -> 1; day * 3 <= of * 2 -> 2; else -> 3 }
        return Comeback(day, of, sickDays, phase)
    }

    fun comebackText(c: Comeback): String = when (c.phase) {
        1 -> t("Nur locker (Zone 1–2), höchstens 30–45 Minuten. Fühlt es sich schwer an: abbrechen.", "Easy only (zone 1–2), 30–45 minutes at most. If it feels hard: stop.")
        2 -> t("Umfang langsam steigern, noch keine Intervalle.", "Build volume gradually, no intervals yet.")
        else -> t("Normale Einheiten sind okay. Intensität erst, wenn sich Ruhepuls und HRV normal anfühlen.", "Normal sessions are fine. Add intensity only once resting HR and HRV look normal.")
    }

    /** Themen, die heute noch nicht aktualisiert wurden – für die Abend-Erinnerung. */
    fun reminder(notes: List<Note>, today: LocalDate): List<Issue> =
        issues(notes, today, 7).filter { !it.resolved && it.latest.kind != Kind.OTHER && it.latest.date != today.toString() }

    /** Text für coaching_note_create – sachlich, mit Datum, Stärke und Verlauf. */
    fun coachingArgs(n: Note, previous: Note?): JSONObject {
        val what = when (n.kind) {
            Kind.PAIN -> "Beschwerden ${n.area ?: ""}".trim() + when (n.side) { "L" -> " links"; "R" -> " rechts"; else -> "" }
            Kind.ILL -> "Krank"
            Kind.TIRED -> "Müde / schlapp"
            Kind.OTHER -> "Notiz"
        }
        val sev = if (n.kind == Kind.OTHER) "" else if (n.severity == 0) " – wieder gut" else " – Stärke ${n.severity}/5"
        val trend = previous?.let { p -> " (vorher ${p.severity}/5 am ${p.date})" } ?: ""
        val content = "Athlet meldet in der App atmeo am ${n.date}: $what$sev$trend." + (n.text.takeIf { it.isNotBlank() }?.let { " Eigene Worte: „$it“" } ?: "")
        return JSONObject().put("category", if (n.kind == Kind.OTHER) "trend_insight" else "concern").put("content", content)
            .put("evidence_type", "athlete_report").put("evidence_reference", n.text.ifBlank { "$what$sev" }.take(2000)).put("data_range", n.date)
    }
}
