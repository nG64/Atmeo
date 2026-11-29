package health.athletedata.app

/** Hilfen für den Einrichtungs-Assistenten. */
object Onboarding {
    /** Verbundene Apps aus dem Text von athletedata_subscription_status. */
    fun connectedApps(status: String): List<String> =
        Regex("Apps connected to this athletedata account right now:\\s*([^.\\n]+)").find(status)?.groupValues?.get(1)
            ?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() && !it.equals("none", true) }.orEmpty()

    fun active(status: String) = Regex("plan is (ACTIVE|TRIALING|TRIAL)", RegexOption.IGNORE_CASE).containsMatchIn(status)

    private val names = mapOf("garmin" to "Garmin", "whoop" to "WHOOP", "withings" to "Withings", "hevy" to "Hevy", "google_health" to "Google Health",
        "google-calendar" to t("Google Kalender", "Google Calendar"), "google_calendar" to t("Google Kalender", "Google Calendar"), "oura" to "Oura",
        "strava" to "Strava", "rouvy" to "Rouvy", "wahoo" to "Wahoo", "intervals" to "Intervals.icu", "apple_health" to "Apple Health",
        "coros" to "COROS", "suunto" to "Suunto", "polar" to "Polar", "zwift" to "Zwift", "trainingpeaks" to "TrainingPeaks")

    fun appName(id: String) = names[id.lowercase()] ?: id.replace('_', ' ').replace('-', ' ').replaceFirstChar { it.uppercase() }

    /** Was die App mit den verbundenen Diensten kann – fehlt etwas Wichtiges, ein Tipp. */
    fun tips(apps: List<String>): List<String> {
        val a = apps.map { it.lowercase() }
        val watch = listOf("garmin", "coros", "suunto", "polar", "apple_health", "wahoo")
        return listOfNotNull(
            if (a.none { it in watch }) t("Verbinde eine Uhr (z. B. Garmin), damit Einheiten, Puls und Schlaf ankommen.", "Connect a watch (e.g. Garmin) so sessions, heart rate and sleep come in.") else null,
            if (a.none { it.contains("calendar") }) t("Mit einem Kalender plant die App Schwimmzeiten und Schlafenszeit um deine Termine.", "With a calendar the app plans swim times and bedtime around your appointments.") else null,
            if (a.none { it in listOf("withings", "renpho", "xiaomi") }) t("Eine smarte Waage macht den Schweißtest automatisch.", "A smart scale makes the sweat test automatic.") else null,
        )
    }
}
