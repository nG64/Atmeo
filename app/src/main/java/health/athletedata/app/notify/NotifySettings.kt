package health.athletedata.app.notify

import android.content.SharedPreferences

/** Einstellungen für Benachrichtigungen (in den App-Prefs gespeichert). */
data class NotifySettings(
    val morning: Boolean = true,
    val morningHour: Int = 7,
    val activities: Boolean = true,
    val reminder: Boolean = true,
    val reminderHour: Int = 18,
) {
    val anyEnabled get() = morning || activities || reminder

    fun save(p: SharedPreferences) = p.edit()
        .putBoolean("n_morning", morning).putInt("n_morning_hour", morningHour)
        .putBoolean("n_activities", activities)
        .putBoolean("n_reminder", reminder).putInt("n_reminder_hour", reminderHour)
        .apply()

    companion object {
        fun load(p: SharedPreferences) = NotifySettings(
            morning = p.getBoolean("n_morning", true),
            morningHour = p.getInt("n_morning_hour", 7),
            activities = p.getBoolean("n_activities", true),
            reminder = p.getBoolean("n_reminder", true),
            reminderHour = p.getInt("n_reminder_hour", 18),
        )
    }
}
