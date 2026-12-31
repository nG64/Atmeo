package health.athletedata.app.notify

import android.content.SharedPreferences

/** Einstellungen für Benachrichtigungen (in den App-Prefs gespeichert). */
data class NotifySettings(
    val morning: Boolean = true,
    val morningHour: Int = 7,
    val activities: Boolean = true,
    val reminder: Boolean = true,
    val reminderHour: Int = 18,
    val warning: Boolean = true,
    val weather: Boolean = true,
    val weatherHour: Int = 20,
    val recap: Boolean = true,
    /** Sonntags: passt die neue Woche zu den Terminen? */
    val weekCheck: Boolean = true,
    val milestones: Boolean = true,
    val bedtime: Boolean = true,
    /** Eiweiß-Erinnerung am Abend. */
    val protein: Boolean = true,
    val proteinHour: Int = 19,
    /** Abend-Erinnerung, das Befinden zu aktualisieren, solange ein Thema offen ist. */
    val notes: Boolean = true,
    /** Ruhezeit: keine Nachrichten von [quietFrom] bis [quietTo] Uhr. */
    val quiet: Boolean = false,
    val quietFrom: Int = 21,
    val quietTo: Int = 6,
    /** Urlaubsmodus bis einschließlich dieses Datums (ISO), leer = aus. */
    val vacationUntil: String = "",
) {
    /** Liegt [hour] in der Ruhezeit (auch über Mitternacht)? */
    fun inQuiet(hour: Int) = quiet && if (quietFrom <= quietTo) hour in quietFrom until quietTo else hour >= quietFrom || hour < quietTo

    /** Ende des Urlaubs, falls er heute noch läuft. */
    fun vacationEnd(today: java.time.LocalDate = java.time.LocalDate.now()): java.time.LocalDate? =
        runCatching { java.time.LocalDate.parse(vacationUntil) }.getOrNull()?.takeIf { !it.isBefore(today) }

    val onCount get() = listOf(morning, activities, reminder, warning, weather, bedtime, protein, notes, recap, weekCheck, milestones).count { it }
    val anyEnabled get() = onCount > 0

    fun save(p: SharedPreferences) = p.edit()
        .putBoolean("n_morning", morning).putInt("n_morning_hour", morningHour)
        .putBoolean("n_activities", activities)
        .putBoolean("n_reminder", reminder).putInt("n_reminder_hour", reminderHour)
        .putBoolean("n_warning", warning).putBoolean("n_weather", weather).putInt("n_weather_hour", weatherHour)
        .putBoolean("n_recap", recap).putBoolean("n_week_check", weekCheck).putBoolean("n_milestones", milestones).putBoolean("n_bedtime", bedtime)
        .putBoolean("n_protein", protein).putInt("n_protein_hour", proteinHour).putBoolean("n_notes", notes)
        .putBoolean("n_quiet", quiet).putInt("n_quiet_from", quietFrom).putInt("n_quiet_to", quietTo).putString("n_vacation", vacationUntil)
        .apply()

    companion object {
        fun load(p: SharedPreferences) = NotifySettings(
            morning = p.getBoolean("n_morning", true),
            morningHour = p.getInt("n_morning_hour", 7),
            activities = p.getBoolean("n_activities", true),
            reminder = p.getBoolean("n_reminder", true),
            reminderHour = p.getInt("n_reminder_hour", 18),
            warning = p.getBoolean("n_warning", true),
            weather = p.getBoolean("n_weather", true),
            weatherHour = p.getInt("n_weather_hour", 20),
            recap = p.getBoolean("n_recap", true),
            weekCheck = p.getBoolean("n_week_check", true),
            milestones = p.getBoolean("n_milestones", true),
            bedtime = p.getBoolean("n_bedtime", true),
            protein = p.getBoolean("n_protein", true),
            proteinHour = p.getInt("n_protein_hour", 19),
            notes = p.getBoolean("n_notes", true),
            quiet = p.getBoolean("n_quiet", false),
            quietFrom = p.getInt("n_quiet_from", 21),
            quietTo = p.getInt("n_quiet_to", 6),
            vacationUntil = p.getString("n_vacation", "").orEmpty(),
        )
    }
}
