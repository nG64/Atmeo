package health.athletedata.app

/** Ordnet die MCP-Tools des athletedata-Servers in verständliche Kategorien ein. */
object ToolCatalog {

    data class Provider(val id: String, val name: String)

    /** App-spezifische Tools (Präfix → Anzeigename). Längere Präfixe zuerst prüfen. */
    val providers = listOf(
        Provider("garmin", "Garmin"),
        Provider("whoop", "WHOOP"),
        Provider("withings", "Withings"),
        Provider("hevy", "Hevy"),
        Provider("google_health", "Google Health (Fitbit/Pixel)"),
        Provider("oura", "Oura"),
        Provider("apple_health", "Apple Health"),
        Provider("intervals", "Intervals.icu"),
        Provider("trainingpeaks", "TrainingPeaks"),
        Provider("wahoo", "Wahoo"),
        Provider("concept2", "Concept2"),
        Provider("peloton", "Peloton"),
        Provider("eight_sleep", "Eight Sleep"),
        Provider("renpho", "Renpho"),
        Provider("xiaomi", "Xiaomi / Zepp"),
        Provider("bodyspec", "BodySpec"),
        Provider("mywhoosh", "MyWhoosh"),
        Provider("terra", "Weitere Apps (Terra, z. B. Rouvy)"),
        Provider("google_calendar", "Google Kalender"),
        Provider("google_sheets", "Google Sheets"),
        Provider("apple_calendar", "Apple Kalender"),
        Provider("outlook_calendar", "Outlook Kalender"),
        Provider("classpass", "ClassPass"),
        Provider("urban_sports_club", "Urban Sports Club"),
    ).sortedByDescending { it.id.length }

    enum class Category(val title: String, val emoji: String) {
        TODAY("Heute & Erholung", "❤️"),
        SLEEP("Schlaf", "🌙"),
        FITNESS("Fitness & Leistung", "📈"),
        TRAINING("Training & Aktivitäten", "🚴"),
        ANALYSIS("Analysen & Ziele", "🔍"),
        WATCH("Workouts auf Uhr & Trainer", "⌚"),
        NUTRITION("Ernährung & Körper", "🥗"),
        CALENDAR("Kalender & Dokumente", "📅"),
        CLASSES("Kurse buchen", "🏋️"),
        RACES("Wettkämpfe", "🏁"),
        WEATHER("Wetter & Orte", "🌦️"),
        SETTINGS("Coaching & Einstellungen", "⚙️"),
        DEVICE_DATA("Rohdaten einzelner Apps", "📱"),
        OTHER("Sonstiges", "🧩"),
    }

    fun providerOf(name: String): Provider? =
        providers.firstOrNull { name == it.id || name.startsWith(it.id + "_") }

    fun category(name: String): Category {
        val p = providerOf(name)?.id
        when (p) {
            "google_calendar", "google_sheets", "apple_calendar", "outlook_calendar" -> return Category.CALENDAR
            "classpass", "urban_sports_club" -> return Category.CLASSES
            "mywhoosh" -> return Category.WATCH
        }
        if (p != null) {
            val r = name.removePrefix(p + "_")
            return when {
                r.contains("sleep") || r.contains("rest_mode") -> Category.SLEEP
                r.contains("recovery") || r.contains("readiness") || r.contains("hrv") || r.contains("heart") ||
                    r.contains("resting_hr") || r.contains("vitals") || r.contains("stress") || r.contains("spo2") ||
                    r.contains("pulse_ox") || r.contains("respiration") || r.contains("skin_temp") || r.contains("resilience") ||
                    r.contains("cardiovascular") || r.contains("health_snapshot") || r.contains("cycles") ||
                    r.contains("daily") || r.contains("wellness") -> Category.TODAY
                r.contains("body") || r.contains("measurement") || r.contains("result") && p == "bodyspec" -> Category.NUTRITION
                r.contains("vo2") || r.contains("power") || r.contains("metrics") -> Category.FITNESS
                r.contains("workout") || r.contains("activit") || r.contains("routine") || r.contains("exercise") ||
                    r.contains("stroke") || r.contains("result") || r.contains("interval") || r.contains("route") ||
                    r.contains("session") || r.contains("calendar") || r.contains("event") || r.contains("note") ||
                    r.contains("move_iq") || r.contains("tag") || r.contains("athlete") || r.contains("sport_settings") ||
                    r.contains("recent_data") || r.contains("refetch") -> Category.TRAINING
                else -> Category.DEVICE_DATA
            }
        }
        val n = name
        return when {
            n.contains("on_watch") || n.contains("watch") -> Category.WATCH
            n.contains("sleep") -> Category.SLEEP
            n in setOf("get_readiness_today", "get_daily_metrics", "get_anomalies", "get_blood_pressure", "get_glucose") -> Category.TODAY
            n in setOf("get_pmc_status", "get_power_curve", "get_pace_curve", "get_performance_estimates", "get_race_prediction",
                "get_efficiency_trend", "get_intensity_distribution", "get_load_balance", "get_load_flag") -> Category.FITNESS
            n.startsWith("analyze_") || n == "reality_check_goal" -> Category.ANALYSIS
            n.startsWith("food_") || n.startsWith("nutrition_") || n.startsWith("body_measurement") -> Category.NUTRITION
            n.startsWith("race_") -> Category.RACES
            n.contains("weather") || n.contains("geocode") -> Category.WEATHER
            n.contains("class") -> Category.CLASSES
            n.startsWith("coaching_") || n.startsWith("athlete_") || n.startsWith("set_ftp") || n.startsWith("set_thresholds") ||
                n.startsWith("set_units") || n.contains("subscription") || n.contains("connection_status") ||
                n.contains("athlete_file") || n == "get_athlete_context" -> Category.SETTINGS
            n.contains("activity") || n.contains("training") || n.contains("analytics") || n.contains("planned") ||
                n.contains("dedupe") || n.contains("coverage") -> Category.TRAINING
            else -> Category.OTHER
        }
    }

    private val readVerbs = setOf("get", "list", "find", "read", "lookup", "search", "analyze", "check", "status", "bookings")
    private val writeVerbs = setOf("create", "delete", "update", "upsert", "push", "book", "cancel", "log", "set", "move",
        "remove", "save", "add", "entry", "refetch")

    /** true, wenn das Tool vermutlich Daten ändert oder eine Aktion auslöst. */
    fun isWrite(name: String): Boolean {
        val tokens = name.split('_').toSet()
        return tokens.none { it in readVerbs } && tokens.any { it in writeVerbs }
    }

    private val verbDe = mapOf(
        "get" to "", "list" to "Liste:", "find" to "Suchen:", "read" to "Lesen:", "create" to "Erstellen:",
        "delete" to "Löschen:", "update" to "Ändern:", "upsert" to "Speichern:", "push" to "Senden:", "book" to "Buchen:",
        "cancel" to "Stornieren:", "move" to "Verschieben:", "remove" to "Entfernen:", "save" to "Speichern:",
        "set" to "Festlegen:", "analyze" to "Analyse:", "refetch" to "Neu laden:", "lookup" to "Nachschlagen:", "search" to "Suchen:",
    )

    /** Lesbarer Titel, z. B. "garmin_get_heart_rate" → "Heart rate", "hevy_create_routine" → "Erstellen: Routine". */
    fun title(name: String): String {
        val p = providerOf(name)
        var rest = if (p != null && name.length > p.id.length) name.removePrefix(p.id + "_") else name
        val parts = rest.split('_').toMutableList()
        var prefix = ""
        if (parts.size > 1 && parts[0] in verbDe) {
            prefix = verbDe.getValue(parts.removeAt(0))
        } else if (parts.size > 1 && parts.last() in verbDe) {
            prefix = verbDe.getValue(parts.removeAt(parts.size - 1))
        }
        rest = parts.joinToString(" ").replace("hrv", "HRV").replace("pmc", "PMC").replace("vo2max", "VO₂max")
            .replace("spo2", "SpO₂").replace("ftp", "FTP")
        rest = rest.replaceFirstChar { it.uppercase() }
        return if (prefix.isEmpty()) rest else "$prefix $rest"
    }

    /** Titel mit App-Namen davor, für die Funktionsansicht. */
    fun titleWithApp(name: String): String {
        val p = providerOf(name) ?: return title(name)
        return p.name.substringBefore(" (") + " · " + title(name)
    }

    /** Parst die verbundenen Apps aus der Antwort von athletedata_subscription_status. */
    fun parseConnected(statusText: String): Set<String> {
        val m = Regex("Apps connected to this athletedata account right now:\\s*([^.\\n]+)", RegexOption.IGNORE_CASE)
            .find(statusText) ?: return emptySet()
        return m.groupValues[1].split(',').map { it.trim().lowercase().replace('-', '_').replace(' ', '_') }
            .filter { it.isNotEmpty() }.toSet()
    }
}
