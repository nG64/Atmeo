package health.athletedata.app

/** Rechtliche Angaben an einer zentralen Stelle. */
object AppInfo {
    const val COPYRIGHT_HOLDER = "Stefan Kalnik"
    const val COPYRIGHT_YEAR = "2026"
    val copyright get() = "© $COPYRIGHT_YEAR $COPYRIGHT_HOLDER. " + t("Alle Rechte vorbehalten.", "All rights reserved.")

    val DATA_NOTICE get() = t(
        "Die Trainings- und Gesundheitsdaten stammen von athletedata.health und deinen dort verbundenen Apps. " +
            "Diese App ist kein offizielles Produkt von athletedata.",
        "Training and health data come from athletedata.health and the apps you connected there. " +
            "This app is not an official athletedata product.")

    val DISCLAIMER get() = t(
        "Alle Werte und Empfehlungen dienen nur der Orientierung und ersetzen keine medizinische Beratung. " +
            "Bei Beschwerden wende dich an eine Ärztin oder einen Arzt.",
        "All values and recommendations are for guidance only and do not replace medical advice. " +
            "If you have symptoms, please see a doctor.")

    /** Verwendete Open-Source-Bibliotheken und ihre Lizenzen. */
    val licenses get() = listOf(
        "Jetpack Compose, Material 3 & Material Icons" to "Apache License 2.0",
        "AndroidX (Activity, Lifecycle, Core, SplashScreen, WorkManager, Glance)" to "Apache License 2.0",
        "Kotlin & Kotlin Coroutines" to "Apache License 2.0",
        "OkHttp" to "Apache License 2.0",
        t("Barlow Condensed (Schrift, Jeremy Tribby)", "Barlow Condensed (font, Jeremy Tribby)") to "SIL Open Font License 1.1",
    )
}
