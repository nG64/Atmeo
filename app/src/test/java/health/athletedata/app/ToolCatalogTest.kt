package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCatalogTest {
    private val names = """
analyze_dose_response analyze_pattern apple_calendar_get_events apple_health_get_body_composition apple_health_get_hrv
apple_health_get_workouts athlete_preference_update athletedata_subscription_status body_measurement_log body_measurement_remove
bodyspec_get_result class_bookings classpass_book_class classpass_find_classes coaching_note_create coaching_note_get
concept2_get_results delete_workout_from_watch eight_sleep_get_sleep find_classes food_log_delete food_log_entry food_log_get
food_log_update garmin_get_activities garmin_get_hrv garmin_refetch_day geocode_location get_activity_detail get_activity_stream
get_analytics_summary get_anomalies get_athlete_context get_blood_pressure get_connection_status get_daily_metrics
get_data_coverage get_dedupe_clusters get_efficiency_trend get_glucose get_historical_weather get_intensity_distribution
get_load_balance get_load_flag get_pace_curve get_performance_estimates get_planned_workouts get_pmc_status get_power_curve
get_race_prediction get_readiness_today get_sleep get_sleep_trend get_training_trends get_weather_forecast
google_calendar_create_event google_health_get_sleep google_sheets_read hevy_create_routine hevy_get_workouts
intervals_upsert_workout list_athlete_files list_workouts_on_watch mywhoosh_push_workout nutrition_targets_get
nutrition_targets_set oura_get_daily_sleep outlook_calendar_get_events peloton_get_workouts push_workout_to_watch
race_get race_results_lookup race_search read_athlete_file reality_check_goal renpho_get_body_composition
set_activity_feedback set_ftp set_thresholds set_units terra_get_activities trainingpeaks_save_note update_workout_on_watch
urban_sports_club_book_class wahoo_get_workouts whoop_get_recovery withings_get_measurements xiaomi_get_sleep
""".trim().split(Regex("\\s+"))

    @Test fun noToolIsUncategorised() {
        val other = names.filter { ToolCatalog.category(it) == ToolCatalog.Category.OTHER }
        names.forEach { println("${ToolCatalog.category(it).title.padEnd(28)} ${if (ToolCatalog.isWrite(it)) "W" else " "} ${ToolCatalog.title(it).padEnd(32)} $it") }
        assertEquals(emptyList<String>(), other)
    }

    @Test fun writeDetection() {
        listOf("food_log_entry", "body_measurement_log", "push_workout_to_watch", "hevy_create_routine", "set_ftp", "garmin_refetch_day")
            .forEach { assertTrue(it, ToolCatalog.isWrite(it)) }
        listOf("food_log_get", "list_workouts_on_watch", "get_sleep", "class_bookings", "athletedata_subscription_status", "coaching_note_get")
            .forEach { assertFalse(it, ToolCatalog.isWrite(it)) }
    }

    @Test fun connectedParsing() {
        val s = "Apps connected to this athletedata account right now: garmin, google-calendar, google_health, hevy, rouvy. That was read live"
        assertEquals(setOf("garmin", "google_calendar", "google_health", "hevy", "rouvy"), ToolCatalog.parseConnected(s))
    }
}

class GermanTextsTest {
    @Test fun everyKnownToolHasGermanText() {
        val names = javaClass.classLoader!!.getResource("tools.txt")!!.readText().trim().split(Regex("\\s+"))
        val missing = names.filter { it !in ToolTexts.de }
        assertEquals(emptyList<String>(), missing)
        val uncategorised = names.filter { ToolCatalog.category(it) == ToolCatalog.Category.OTHER }
        assertEquals(emptyList<String>(), uncategorised)
    }
}
