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
    /** Datenschutzerklärung – in der App angezeigt, gleicher Text wie PRIVACY.md im Repository. */
    val PRIVACY get() = t(
        "Datenschutzerklärung für atmeo (Android-App)\n\nStand: November 2026\n\n1. Verantwortlich\nStefan Kalnik (Entwickler der App). Kontakt: [E-Mail-Adresse ergänzen]\n\n2. Grundsatz\natmeo hat keinen eigenen Server. Die App zeigt Daten an, die du bei athletedata.health gespeichert und dort mit anderen Apps verbunden hast. Es gibt keine Werbung, kein Tracking, keine Analyse-Dienste und keine Weitergabe an den Entwickler.\n\n3. Welche Daten die App verarbeitet\n• Dein API-Key für athletedata – nur auf deinem Handy, im privaten App-Speicher, ohne Backup.\n• Trainings-, Gesundheits-, Schlaf-, Ernährungs- und Kalenderdaten, die die App über die verschlüsselte Schnittstelle (HTTPS, MCP) von athletedata.health abruft. Zwischenspeicher liegen nur auf dem Handy.\n• Deine Eingaben in der App (z. B. Schwimmzeiten, Verpflegung, Renndistanzen, Schweißtests, Notizen, Hitze-Einheiten, Weckzeit) – nur auf dem Handy.\n• Wetter: Die App fragt das Wetter für deinen bei athletedata hinterlegten Ort oder einen von dir eingegebenen Rennort über athletedata ab.\n\n4. Was die App an athletedata sendet\nNur, wenn du es auslöst: Bewertungen von Einheiten (Gefühl, Anstrengung), Notizen mit aktivierter Option „An den athletedata-Coach senden“, Mahlzeiten, die du einträgst, und Workouts, die du auf deine Uhr schickst. Für die Verarbeitung bei athletedata gilt deren Datenschutzerklärung (athletedata.health).\n\n5. Absturzberichte\nNur wenn du sie in den Einstellungen einschaltest: Bei einem Absturz speichert die App Fehlertext, App-Version, Android-Version und Gerätemodell auf dem Handy. Verschickt wird nichts automatisch – du entscheidest, ob und mit wem du den Bericht teilst.\n\n6. Berechtigungen\nInternet (Daten abrufen), Benachrichtigungen (Hinweise, wenn du sie einschaltest), Wecker und Start nach dem Neustart (damit Benachrichtigungen pünktlich kommen), Biometrie (nur für die optionale App-Sperre; Fingerabdruck- oder Gesichtsdaten erhält die App nie), Bildauswahl (optional, eigenes Foto für das Countdown-Widget, bleibt auf dem Handy).\n\n7. Löschen\nAlle Daten der App löschst du, indem du die App deinstallierst oder in den Android-Einstellungen ihre Daten löschst. Daten bei athletedata verwaltest du dort.\n\n8. Deine Rechte\nDu hast nach DSGVO das Recht auf Auskunft, Berichtigung, Löschung, Einschränkung, Datenübertragbarkeit und Widerspruch sowie auf Beschwerde bei einer Datenschutz-Aufsichtsbehörde. Da der Entwickler keine Daten von dir erhält, betreffen diese Rechte in der Praxis vor allem athletedata.\n\n9. Keine medizinische Beratung\nAlle Werte und Empfehlungen dienen nur der Orientierung.",
        "Privacy policy for atmeo (Android app)\n\nLast updated: November 2026\n\n1. Controller\nStefan Kalnik (developer of the app). Contact: [add e-mail address]\n\n2. Principle\natmeo has no server of its own. The app shows data you stored at athletedata.health and connected there with other apps. There are no ads, no tracking, no analytics services and nothing is passed on to the developer.\n\n3. Data the app processes\n• Your athletedata API key – only on your phone, in private app storage, without backup.\n• Training, health, sleep, nutrition and calendar data the app fetches over the encrypted interface (HTTPS, MCP) from athletedata.health. Caches stay on the phone only.\n• What you enter in the app (e.g. swim times, fueling, race distances, sweat tests, notes, heat sessions, wake-up time) – only on the phone.\n• Weather: the app asks athletedata for the weather at the place stored in athletedata or a race location you enter.\n\n4. What the app sends to athletedata\nOnly when you trigger it: session ratings (feel, effort), notes with “Send to the athletedata coach” switched on, meals you log, and workouts you send to your watch. Processing at athletedata is covered by their privacy policy (athletedata.health).\n\n5. Crash reports\nOnly if you switch them on in Settings: after a crash the app stores the error text, app version, Android version and device model on the phone. Nothing is sent automatically – you decide whether and with whom to share it.\n\n6. Permissions\nInternet (fetch data), notifications (if you switch them on), alarms and start after reboot (so notifications arrive on time), biometrics (only for the optional app lock; the app never receives fingerprint or face data), image picker (optional, your own photo for the countdown widget, stays on the phone).\n\n7. Deletion\nYou delete all app data by uninstalling the app or clearing its data in Android settings. You manage data at athletedata there.\n\n8. Your rights\nUnder the GDPR you have the right of access, rectification, erasure, restriction, data portability and objection, and to lodge a complaint with a supervisory authority. As the developer receives no data from you, in practice these rights mainly concern athletedata.\n\n9. No medical advice\nAll values and recommendations are for guidance only.")

    val licenses get() = listOf(
        "Jetpack Compose, Material 3 & Material Icons" to "Apache License 2.0",
        "AndroidX (Activity, Lifecycle, Core, SplashScreen, WorkManager, Glance, Biometric, Fragment)" to "Apache License 2.0",
        "Kotlin & Kotlin Coroutines" to "Apache License 2.0",
        "OkHttp" to "Apache License 2.0",
        t("Barlow Condensed (Schrift, Jeremy Tribby)", "Barlow Condensed (font, Jeremy Tribby)") to "SIL Open Font License 1.1",
    )
}
