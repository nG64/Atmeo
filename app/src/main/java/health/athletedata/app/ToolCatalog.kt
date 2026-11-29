package health.athletedata.app

/** Ordnet die MCP-Tools des athletedata-Servers in verständliche Kategorien ein. */
object ToolCatalog {

    data class Provider(val id: String, val nameDe: String, val nameEn: String = nameDe) {
        val name: String get() = if (I18n.en) nameEn else nameDe
    }

    /** App-spezifische Tools (Präfix → Anzeigename). Längere Präfixe zuerst prüfen. */
    val providers = listOf(
        Provider("garmin", "Garmin"),
        Provider("whoop", "WHOOP"),
        Provider("withings", "Withings"),
        Provider("hevy", "Hevy"),
        Provider("google_health", "Google Health (Fitbit/Pixel)", "Google Health (Fitbit/Pixel)"),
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
        Provider("terra", "Weitere Apps (Terra, z. B. Rouvy)", "More apps (Terra, e.g. Rouvy)"),
        Provider("google_calendar", "Google Kalender", "Google Calendar"),
        Provider("google_sheets", "Google Sheets"),
        Provider("apple_calendar", "Apple Kalender", "Apple Calendar"),
        Provider("outlook_calendar", "Outlook Kalender", "Outlook Calendar"),
        Provider("classpass", "ClassPass"),
        Provider("urban_sports_club", "Urban Sports Club"),
    ).sortedByDescending { it.id.length }

    enum class Category(val titleDe: String, val emoji: String, val titleEn: String) {
        TODAY("Heute & Erholung", "❤️", "Today & recovery"),
        SLEEP("Schlaf", "🌙", "Sleep"),
        FITNESS("Fitness & Leistung", "📈", "Fitness & performance"),
        TRAINING("Training & Aktivitäten", "🚴", "Training & activities"),
        ANALYSIS("Analysen & Ziele", "🔍", "Analysis & goals"),
        WATCH("Workouts auf Uhr & Trainer", "⌚", "Workouts on watch & trainer"),
        NUTRITION("Ernährung & Körper", "🥗", "Nutrition & body"),
        CALENDAR("Kalender & Dokumente", "📅", "Calendar & documents"),
        CLASSES("Kurse buchen", "🏋️", "Book classes"),
        RACES("Wettkämpfe", "🏁", "Races"),
        WEATHER("Wetter & Orte", "🌦️", "Weather & places"),
        SETTINGS("Coaching & Einstellungen", "⚙️", "Coaching & settings"),
        DEVICE_DATA("Rohdaten einzelner Apps", "📱", "Raw data per app"),
        OTHER("Sonstiges", "🧩", "Other"),;
        val title: String get() = if (I18n.en) titleEn else titleDe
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
            n in setOf("get_readiness_today", "get_daily_metrics", "get_anomalies", "get_blood_pressure", "get_glucose", "get_health_log") -> Category.TODAY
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

    /** Deutscher Titel des Tools. */
    fun title(name: String): String = ToolTexts.of(name, providerOf(name)?.id).title

    /** Deutsche Kurzbeschreibung (leer, wenn keine Übersetzung vorliegt). */
    fun description(name: String, server: String = ""): String =
        if (I18n.en) server.split(Regex("(?<=[.!?])\\s")).firstOrNull()?.trim().orEmpty()
        else ToolTexts.of(name, providerOf(name)?.id).desc

    /** Kurzer App-Name, z. B. "Garmin". */
    fun appName(name: String): String? = providerOf(name)?.name?.substringBefore(" (")

    /** Parst die verbundenen Apps aus der Antwort von athletedata_subscription_status. */
    fun parseConnected(statusText: String): Set<String> {
        val m = Regex("Apps connected to this athletedata account right now:\\s*([^.\\n]+)", RegexOption.IGNORE_CASE)
            .find(statusText) ?: return emptySet()
        return m.groupValues[1].split(',').map { it.trim().lowercase().replace('-', '_').replace(' ', '_') }
            .filter { it.isNotEmpty() }.toSet()
    }
}
