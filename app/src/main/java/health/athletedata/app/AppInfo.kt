package health.athletedata.app

/** Rechtliche Angaben an einer zentralen Stelle. */
object AppInfo {
    const val COPYRIGHT_HOLDER = "Stefan Kalnik"
    const val COPYRIGHT_YEAR = "2026"
    val copyright get() = "© $COPYRIGHT_YEAR $COPYRIGHT_HOLDER. Alle Rechte vorbehalten."

    const val DATA_NOTICE =
        "Die Trainings- und Gesundheitsdaten stammen von athletedata.health und deinen dort verbundenen Apps. " +
            "Diese App ist kein offizielles Produkt von athletedata."

    const val DISCLAIMER =
        "Alle Werte und Empfehlungen dienen nur der Orientierung und ersetzen keine medizinische Beratung. " +
            "Bei Beschwerden wende dich an eine Ärztin oder einen Arzt."

    /** Verwendete Open-Source-Bibliotheken und ihre Lizenzen. */
    val licenses = listOf(
        "Jetpack Compose, Material 3 & Material Icons" to "Apache License 2.0",
        "AndroidX (Activity, Lifecycle, Core, SplashScreen, WorkManager, Glance)" to "Apache License 2.0",
        "Kotlin & Kotlin Coroutines" to "Apache License 2.0",
        "OkHttp" to "Apache License 2.0",
        "Barlow Condensed (Schrift, Jeremy Tribby)" to "SIL Open Font License 1.1",
    )
}
