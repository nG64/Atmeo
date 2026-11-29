package health.athletedata.app

/** Deutsche Titel und Kurzbeschreibungen für die Tools des athletedata-Servers. */
object ToolTexts {
    data class Text(val title: String, val desc: String)

    private fun t(title: String, desc: String) = Text(title, desc)

    val de: Map<String, Text> = mapOf(
        // --- Übergreifend: Heute & Erholung ---
        "get_readiness_today" to t("Bereitschaft heute", "Wie hart du heute trainieren kannst – aus HRV, Ruhepuls, Schlaf und Belastung."),
        "get_daily_metrics" to t("Tageswerte", "HRV, Ruhepuls, Schlaf, Schritte und Gewicht Tag für Tag aus allen Geräten."),
        "get_anomalies" to t("Auffälligkeiten", "Ungewöhnliche Ausreißer bei HRV, Ruhepuls oder Schlaf."),
        "get_blood_pressure" to t("Blutdruck", "Deine Blutdruckmessungen im Verlauf."),
        "get_glucose" to t("Blutzucker", "Glukosewerte vom Sensor im Verlauf."),
        "get_health_log" to t("Gesundheitstagebuch", "Krankheit, Verletzungen und Symptome, die du festgehalten hast."),
        "get_athlete_context" to t("Mein Profil & Gedächtnis", "Gespeicherte Vorlieben, Baselines und Coaching-Entscheidungen."),
        // --- Schlaf ---
        "get_sleep" to t("Schlaf pro Nacht", "Jede Nacht mit Dauer, Phasen, Score, HRV und SpO₂."),
        "get_sleep_trend" to t("Schlaf-Trend", "Durchschnitte über Wochen und Monate."),
        // --- Fitness & Leistung ---
        "get_pmc_status" to t("Fitness, Ermüdung & Form", "CTL, ATL und TSB – dein aktueller Trainingszustand."),
        "get_power_curve" to t("Leistungskurve", "Deine besten Wattwerte über alle Dauern."),
        "get_pace_curve" to t("Pace-Kurve", "Deine schnellsten Zeiten über alle Distanzen."),
        "get_performance_estimates" to t("Leistungsschätzung", "Geschätzte FTP, Schwellen und VO₂max."),
        "get_race_prediction" to t("Wettkampfprognose", "Voraussichtliche Zielzeiten für Rennen."),
        "get_efficiency_trend" to t("Effizienz-Trend", "Leistung bzw. Pace pro Herzschlag im Verlauf."),
        "get_intensity_distribution" to t("Intensitätsverteilung", "Wie viel Zeit du locker, mittel und hart trainierst."),
        "get_load_balance" to t("Belastungsbalance", "Verhältnis von kurzfristiger zu langfristiger Belastung."),
        "get_load_flag" to t("Belastungswarnung", "Prüft, ob deine Belastung gerade zu schnell steigt."),
        // --- Training & Aktivitäten ---
        "get_analytics_summary" to t("Trainingsübersicht", "Umfang, Belastung, Pulszonen und Wellness in einem Blick."),
        "get_training_trends" to t("Trainingstrends", "Wochenumfang im Vergleich zur Vorwoche."),
        "get_activity_detail" to t("Aktivität im Detail", "Alle Werte einer einzelnen Einheit."),
        "get_activity_stream" to t("Aktivitäts-Verlauf", "Puls, Leistung und Pace Sekunde für Sekunde."),
        "get_planned_workouts" to t("Trainingsplan", "Deine geplanten Einheiten vom athletedata-Coach."),
        "set_activity_feedback" to t("Einheit bewerten", "Gefühl und Anstrengung (RPE) zu einer Einheit speichern."),
        "get_dedupe_clusters" to t("Doppelte Einheiten", "Welche Aufzeichnungen als dieselbe Einheit zusammengefasst wurden."),
        "get_data_coverage" to t("Datenabdeckung", "Für welche Tage welche Daten vorliegen."),
        // --- Analysen ---
        "analyze_pattern" to t("Muster finden", "Zusammenhänge erkennen, z. B. HRV nach spätem Schlafengehen."),
        "analyze_dose_response" to t("Wirkung von Training", "Wie sich Belastung auf Erholung und Leistung auswirkt."),
        "reality_check_goal" to t("Ziel-Check", "Ist dein Ziel mit deinem Trainingsstand realistisch?"),
        // --- Uhr & Workouts ---
        "push_workout_to_watch" to t("Workout auf die Uhr senden", "Strukturierte Einheit an Garmin, COROS & Co. übertragen."),
        "update_workout_on_watch" to t("Workout auf der Uhr ändern", "Eine bereits gesendete Einheit anpassen."),
        "delete_workout_from_watch" to t("Workout von der Uhr löschen", "Eine gesendete Einheit entfernen."),
        "list_workouts_on_watch" to t("Workouts auf der Uhr", "Welche Einheiten aktuell auf der Uhr liegen."),
        "mywhoosh_push_workout" to t("Workout an MyWhoosh senden", "Einheit für den Smart-Trainer übertragen."),
        // --- Ernährung & Körper ---
        "food_log_entry" to t("Essen eintragen", "Mahlzeit oder Lebensmittel ins Ernährungstagebuch."),
        "food_log_get" to t("Ernährungstagebuch", "Was du gegessen hast, mit Kalorien und Makros."),
        "food_log_update" to t("Eintrag ändern", "Einen Ernährungseintrag korrigieren."),
        "food_log_delete" to t("Eintrag löschen", "Einen Ernährungseintrag entfernen."),
        "nutrition_targets_get" to t("Ernährungsziele", "Deine Ziele für Kalorien und Makros."),
        "nutrition_targets_set" to t("Ernährungsziele festlegen", "Kalorien- und Makroziele speichern."),
        "body_measurement_log" to t("Körpermaß eintragen", "Gewicht, Körperfett oder Umfang speichern."),
        "body_measurement_remove" to t("Körpermaß löschen", "Eine Messung entfernen."),
        // --- Coaching & Einstellungen ---
        "coaching_note_create" to t("Coaching-Notiz anlegen", "Entscheidung oder Ergebnis festhalten."),
        "coaching_note_get" to t("Coaching-Notizen", "Deine gespeicherten Notizen lesen."),
        "coaching_note_delete" to t("Coaching-Notiz löschen", "Eine Notiz entfernen."),
        "athlete_preference_update" to t("Vorliebe speichern", "Z. B. Trainingstage oder Lieblingssport merken."),
        "set_ftp" to t("FTP festlegen", "Deine funktionelle Schwellenleistung speichern."),
        "set_thresholds" to t("Schwellen festlegen", "Laktatschwelle, Pace und Pulszonen speichern."),
        "set_units" to t("Einheiten festlegen", "Metrisch oder imperial."),
        "athletedata_subscription_status" to t("Abo & Verbindungen", "Dein Abo-Status und welche Apps verbunden sind."),
        "get_connection_status" to t("Verbindungsstatus", "Wann jede App zuletzt synchronisiert hat."),
        "list_athlete_files" to t("Meine Dateien", "Hochgeladene Dateien wie Laborwerte oder Pläne."),
        "read_athlete_file" to t("Datei lesen", "Inhalt einer hochgeladenen Datei anzeigen."),
        // --- Wetter & Orte ---
        "get_weather_forecast" to t("Wettervorhersage", "Wetter für dein nächstes Training."),
        "get_historical_weather" to t("Wetter-Rückblick", "Wie das Wetter bei einer früheren Einheit war."),
        "geocode_location" to t("Ort suchen", "Koordinaten zu einem Ortsnamen finden."),
        // --- Wettkämpfe ---
        "race_search" to t("Wettkämpfe suchen", "Rennen nach Ort, Datum oder Sportart finden."),
        "race_get" to t("Wettkampf-Details", "Infos zu einem bestimmten Rennen."),
        "race_results_lookup" to t("Ergebnisse suchen", "Deine Platzierungen und Zeiten finden."),
        // --- Kurse ---
        "find_classes" to t("Kurse finden", "Fitnesskurse in deiner Nähe suchen."),
        "class_bookings" to t("Meine Buchungen", "Deine gebuchten Kurse."),
        "classpass_find_classes" to t("Kurse finden", "Kurse bei ClassPass suchen."),
        "classpass_list_classes" to t("Kursliste", "Kurse eines Studios anzeigen."),
        "classpass_get_booking_options" to t("Buchungsoptionen", "Preise und Optionen für einen Kurs."),
        "classpass_book_class" to t("Kurs buchen", "Einen Kurs verbindlich buchen."),
        "classpass_get_cancellation_options" to t("Stornooptionen", "Was eine Stornierung kostet."),
        "classpass_cancel_booking" to t("Buchung stornieren", "Einen gebuchten Kurs absagen."),
        "classpass_get_credits" to t("Credits", "Deine verfügbaren ClassPass-Credits."),
        "classpass_get_history" to t("Verlauf", "Deine bisherigen Kurse."),
        "classpass_get_upcoming" to t("Anstehende Kurse", "Deine nächsten Buchungen."),
        "urban_sports_club_list_classes" to t("Kursliste", "Kurse bei Urban Sports Club."),
        "urban_sports_club_get_class" to t("Kurs-Details", "Infos zu einem Kurs."),
        "urban_sports_club_book_class" to t("Kurs buchen", "Einen Kurs verbindlich buchen."),
        "urban_sports_club_cancel_booking" to t("Buchung stornieren", "Einen gebuchten Kurs absagen."),
        "urban_sports_club_get_history" to t("Verlauf", "Deine bisherigen Kurse."),
        // --- Kalender & Dokumente ---
        "google_calendar_get_calendars" to t("Kalender", "Deine Google-Kalender."),
        "google_calendar_get_events" to t("Termine", "Termine im Zeitraum."),
        "google_calendar_get_event" to t("Termin-Details", "Einen einzelnen Termin anzeigen."),
        "google_calendar_create_event" to t("Termin anlegen", "Neuen Termin, z. B. für ein Training, eintragen."),
        "google_calendar_update_event" to t("Termin ändern", "Einen Termin bearbeiten."),
        "google_calendar_delete_event" to t("Termin löschen", "Einen Termin entfernen."),
        "google_calendar_delete_events" to t("Termine löschen", "Mehrere Termine auf einmal entfernen."),
        "apple_calendar_get_events" to t("Termine", "Termine aus dem Apple-Kalender."),
        "outlook_calendar_get_events" to t("Termine", "Termine aus dem Outlook-Kalender."),
        "google_sheets_list_spreadsheets" to t("Tabellen", "Deine Google-Tabellen."),
        "google_sheets_get_spreadsheet" to t("Tabellen-Info", "Blätter und Aufbau einer Tabelle."),
        "google_sheets_read" to t("Tabelle lesen", "Einen Bereich einer Tabelle lesen."),
        "google_sheets_read_multiple" to t("Mehrere Bereiche lesen", "Mehrere Bereiche auf einmal lesen."),
        // --- Garmin ---
        "garmin_get_activities" to t("Aktivitäten", "Deine Einheiten von Garmin."),
        "garmin_get_activity" to t("Aktivität", "Eine einzelne Garmin-Einheit."),
        "garmin_get_activity_details" to t("Aktivität im Detail", "Runden und Messwerte einer Einheit."),
        "garmin_get_activity_file" to t("Aktivitätsdatei", "Die FIT-Datei einer Einheit."),
        "garmin_list_activity_files" to t("Aktivitätsdateien", "Verfügbare FIT-Dateien."),
        "garmin_get_body_composition" to t("Körperzusammensetzung", "Gewicht und Körperfett von Garmin."),
        "garmin_get_daily_summaries" to t("Tageszusammenfassung", "Schritte, Kalorien, Stress und Body Battery."),
        "garmin_get_health_snapshot" to t("Health Snapshot", "Deine Kurzmessungen von der Uhr."),
        "garmin_get_heart_rate" to t("Herzfrequenz", "Puls über den Tag."),
        "garmin_get_hrv" to t("HRV", "Herzfrequenzvariabilität in der Nacht."),
        "garmin_get_move_iq" to t("Move IQ", "Automatisch erkannte Bewegungen."),
        "garmin_get_pulse_ox" to t("Sauerstoffsättigung", "SpO₂-Messungen."),
        "garmin_get_respiration" to t("Atmung", "Atemfrequenz über Tag und Nacht."),
        "garmin_get_skin_temps" to t("Hauttemperatur", "Abweichung der Hauttemperatur in der Nacht."),
        "garmin_get_sleep" to t("Schlaf", "Schlafdaten von Garmin."),
        "garmin_get_stress" to t("Stress", "Stresslevel über den Tag."),
        "garmin_get_user_metrics" to t("Leistungswerte", "VO₂max und Fitnessalter von Garmin."),
        "garmin_refetch_day" to t("Tag neu laden", "Einen Tag erneut von Garmin abrufen."),
        // --- WHOOP ---
        "whoop_get_recovery" to t("Recovery", "WHOOP-Erholung mit HRV und Ruhepuls."),
        "whoop_get_sleep" to t("Schlaf", "Schlafdaten von WHOOP."),
        "whoop_get_cycles" to t("Tageszyklen", "Strain und Kalorien pro Tag."),
        "whoop_get_workouts" to t("Workouts", "Deine Einheiten bei WHOOP."),
        "whoop_get_body_measurement" to t("Körpermaße", "Größe, Gewicht und Maximalpuls."),
        // --- Withings ---
        "withings_get_measurements" to t("Messungen", "Gewicht, Körperfett und Blutdruck."),
        "withings_get_activity" to t("Aktivität", "Schritte und Kalorien pro Tag."),
        "withings_get_intraday_activity" to t("Aktivität im Tagesverlauf", "Bewegung Minute für Minute."),
        "withings_get_sleep_summary" to t("Schlaf", "Schlafzusammenfassung pro Nacht."),
        "withings_get_sleep_raw" to t("Schlaf-Rohdaten", "Detaillierte Schlafmesswerte."),
        "withings_get_heart_list" to t("EKG-Aufzeichnungen", "Deine EKG-Messungen."),
        "withings_get_workouts" to t("Workouts", "Einheiten von Withings."),
        "withings_get_devices" to t("Geräte", "Deine Withings-Geräte."),
        // --- Hevy ---
        "hevy_get_workouts" to t("Workouts", "Deine Krafteinheiten."),
        "hevy_get_workout" to t("Workout", "Eine einzelne Krafteinheit mit Sätzen."),
        "hevy_get_workout_count" to t("Anzahl Workouts", "Wie viele Einheiten du gemacht hast."),
        "hevy_get_workout_events" to t("Änderungen", "Neue oder geänderte Workouts."),
        "hevy_create_workout" to t("Workout eintragen", "Eine Krafteinheit speichern."),
        "hevy_update_workout" to t("Workout ändern", "Eine Krafteinheit bearbeiten."),
        "hevy_get_routines" to t("Routinen", "Deine Trainingsvorlagen."),
        "hevy_get_routine" to t("Routine", "Eine einzelne Vorlage."),
        "hevy_create_routine" to t("Routine erstellen", "Neue Trainingsvorlage anlegen."),
        "hevy_update_routine" to t("Routine ändern", "Eine Vorlage bearbeiten."),
        "hevy_get_routine_folders" to t("Ordner", "Deine Routine-Ordner."),
        "hevy_get_routine_folder" to t("Ordner-Details", "Ein einzelner Ordner."),
        "hevy_create_routine_folder" to t("Ordner erstellen", "Neuen Routine-Ordner anlegen."),
        "hevy_get_exercise_templates" to t("Übungen", "Alle verfügbaren Übungen."),
        "hevy_get_exercise_template" to t("Übung", "Eine einzelne Übung."),
        "hevy_create_exercise_template" to t("Übung erstellen", "Eigene Übung anlegen."),
        "hevy_get_exercise_progress" to t("Übungsfortschritt", "Gewichte und Wiederholungen im Verlauf."),
        "hevy_get_body_measurements" to t("Körpermaße", "Deine Messungen in Hevy."),
        // --- Google Health ---
        "google_health_get_sleep" to t("Schlaf", "Schlafdaten von Fitbit/Pixel."),
        "google_health_get_exercises" to t("Workouts", "Einheiten von Fitbit/Pixel."),
        "google_health_get_vitals" to t("Vitalwerte", "Puls, HRV und SpO₂."),
        "google_health_get_body" to t("Körperdaten", "Gewicht und Körperfett."),
        // --- Oura ---
        "oura_get_daily_readiness" to t("Readiness", "Oura-Bereitschaft pro Tag."),
        "oura_get_daily_sleep" to t("Schlaf-Score", "Oura-Schlafscore pro Nacht."),
        "oura_get_sleep_periods" to t("Schlafphasen", "Detaillierte Schlafperioden."),
        "oura_get_sleep_time" to t("Schlafenszeit", "Empfohlene Zubettgehzeit."),
        "oura_get_daily_activity" to t("Aktivität", "Schritte und Kalorien pro Tag."),
        "oura_get_daily_stress" to t("Stress", "Stress und Erholung am Tag."),
        "oura_get_daily_resilience" to t("Resilienz", "Deine Belastbarkeit."),
        "oura_get_daily_spo2" to t("Sauerstoffsättigung", "SpO₂ in der Nacht."),
        "oura_get_heart_rate" to t("Herzfrequenz", "Puls über den Tag."),
        "oura_get_cardiovascular_age" to t("Gefäßalter", "Dein kardiovaskuläres Alter."),
        "oura_get_vo2_max" to t("VO₂max", "Geschätzte maximale Sauerstoffaufnahme."),
        "oura_get_workouts" to t("Workouts", "Einheiten von Oura."),
        "oura_get_sessions" to t("Sessions", "Meditation und Atemübungen."),
        "oura_get_enhanced_tags" to t("Tags", "Deine Markierungen in Oura."),
        "oura_get_rest_mode_periods" to t("Ruhemodus", "Zeiten im Ruhemodus."),
        "oura_get_personal_info" to t("Profil", "Deine Oura-Profildaten."),
        "oura_get_ring_configuration" to t("Ring", "Infos zu deinem Ring."),
        // --- Apple Health ---
        "apple_health_get_workouts" to t("Workouts", "Einheiten aus Apple Health."),
        "apple_health_get_sleep" to t("Schlaf", "Schlaf aus Apple Health."),
        "apple_health_get_hrv" to t("HRV", "Herzfrequenzvariabilität."),
        "apple_health_get_resting_hr" to t("Ruhepuls", "Ruhepuls pro Tag."),
        "apple_health_get_vitals" to t("Vitalwerte", "Atmung, SpO₂ und mehr."),
        "apple_health_get_vo2max" to t("VO₂max", "Cardio-Fitness."),
        "apple_health_get_body_composition" to t("Körperzusammensetzung", "Gewicht und Körperfett."),
        "apple_health_get_run_stream" to t("Laufdaten", "Detaillierte Laufwerte."),
        // --- Intervals.icu ---
        "intervals_get_activities" to t("Aktivitäten", "Einheiten bei Intervals.icu."),
        "intervals_get_activity" to t("Aktivität", "Eine einzelne Einheit."),
        "intervals_get_interval_breakdown" to t("Intervalle", "Auswertung der Intervalle einer Einheit."),
        "intervals_get_power_curve" to t("Leistungskurve", "Beste Wattwerte."),
        "intervals_get_wellness" to t("Wellness", "Tageswerte bei Intervals.icu."),
        "intervals_get_events" to t("Kalender", "Geplante Einheiten und Termine."),
        "intervals_upsert_workout" to t("Workout speichern", "Einheit in den Kalender eintragen."),
        "intervals_move_workout" to t("Workout verschieben", "Einheit auf einen anderen Tag legen."),
        "intervals_delete_workout" to t("Workout löschen", "Einheit aus dem Kalender entfernen."),
        "intervals_get_athlete" to t("Profil", "Dein Intervals.icu-Profil."),
        "intervals_get_sport_settings" to t("Sport-Einstellungen", "Zonen und Schwellen pro Sportart."),
        "intervals_get_routes" to t("Strecken", "Deine gespeicherten Strecken."),
        "intervals_get_route" to t("Strecke", "Eine einzelne Strecke."),
        // --- TrainingPeaks ---
        "trainingpeaks_get_workouts" to t("Workouts", "Einheiten bei TrainingPeaks."),
        "trainingpeaks_create_workout" to t("Workout erstellen", "Neue Einheit planen."),
        "trainingpeaks_edit_workout" to t("Workout ändern", "Eine Einheit bearbeiten."),
        "trainingpeaks_move_workout" to t("Workout verschieben", "Auf einen anderen Tag legen."),
        "trainingpeaks_delete_workout" to t("Workout löschen", "Eine Einheit entfernen."),
        "trainingpeaks_add_workout_comment" to t("Kommentar hinzufügen", "Notiz zu einer Einheit."),
        "trainingpeaks_get_calendar_items" to t("Kalender", "Einträge im Kalender."),
        "trainingpeaks_delete_calendar_item" to t("Kalendereintrag löschen", "Einen Eintrag entfernen."),
        "trainingpeaks_save_event" to t("Wettkampf speichern", "Rennen in den Kalender eintragen."),
        "trainingpeaks_save_note" to t("Notiz speichern", "Notiz in den Kalender eintragen."),
        "trainingpeaks_set_availability" to t("Verfügbarkeit", "Wann du trainieren kannst."),
        "trainingpeaks_get_profile" to t("Profil", "Dein TrainingPeaks-Profil."),
        // --- Wahoo ---
        "wahoo_get_workouts" to t("Workouts", "Einheiten von Wahoo."),
        "wahoo_get_workout" to t("Workout", "Eine einzelne Einheit."),
        "wahoo_get_workout_summary" to t("Zusammenfassung", "Kennzahlen einer Einheit."),
        "wahoo_get_power_zones" to t("Leistungszonen", "Deine Wattzonen bei Wahoo."),
        // --- Weitere Apps ---
        "concept2_get_results" to t("Ergebnisse", "Deine Ruder-Einheiten."),
        "concept2_get_result" to t("Ergebnis", "Eine einzelne Einheit."),
        "concept2_get_strokes" to t("Schlagdaten", "Jeder Ruderschlag im Detail."),
        "peloton_get_workouts" to t("Workouts", "Einheiten von Peloton."),
        "peloton_get_workout" to t("Workout", "Eine einzelne Einheit."),
        "eight_sleep_get_sleep" to t("Schlaf", "Schlafdaten von Eight Sleep."),
        "renpho_get_body_composition" to t("Körperzusammensetzung", "Waagen-Messungen."),
        "xiaomi_get_body_composition" to t("Körperzusammensetzung", "Waagen-Messungen."),
        "xiaomi_get_daily_summary" to t("Tageszusammenfassung", "Schritte und Kalorien."),
        "xiaomi_get_sleep" to t("Schlaf", "Schlafdaten."),
        "xiaomi_get_workouts" to t("Workouts", "Deine Einheiten."),
        "bodyspec_list_results" to t("DEXA-Scans", "Deine Körperscans."),
        "bodyspec_get_result" to t("DEXA-Scan", "Ergebnis eines Scans."),
        "terra_get_activities" to t("Aktivitäten", "Einheiten aus weiteren Apps wie Rouvy."),
        "terra_get_recent_data" to t("Neueste Daten", "Zuletzt empfangene Daten."),
        "terra_get_interval_breakdown" to t("Intervalle", "Auswertung der Intervalle."),
    )

    private val nouns = mapOf(
        "sleep" to "Schlaf", "workouts" to "Workouts", "workout" to "Workout", "activities" to "Aktivitäten",
        "activity" to "Aktivität", "hrv" to "HRV", "heart" to "Herz", "rate" to "Frequenz", "body" to "Körper",
        "composition" to "Zusammensetzung", "recovery" to "Erholung", "daily" to "Täglich", "summary" to "Übersicht",
        "events" to "Termine", "event" to "Termin", "results" to "Ergebnisse", "result" to "Ergebnis", "stress" to "Stress",
        "vitals" to "Vitalwerte", "profile" to "Profil", "routine" to "Routine", "routines" to "Routinen", "note" to "Notiz",
    )
    private val verbs = mapOf(
        "create" to "erstellen", "delete" to "löschen", "update" to "ändern", "upsert" to "speichern", "push" to "senden",
        "book" to "buchen", "cancel" to "stornieren", "move" to "verschieben", "remove" to "entfernen", "save" to "speichern",
        "set" to "festlegen", "edit" to "ändern", "add" to "hinzufügen",
    )

    /** Text für ein Tool – bekannte Tools übersetzt, neue Tools mit automatisch gebautem deutschen Titel. */
    fun of(name: String, providerId: String?): Text {
        if (!I18n.en) de[name]?.let { return it }
        val rest = if (providerId != null) name.removePrefix(providerId + "_") else name
        val tokens = rest.split('_').filter { it !in setOf("get", "list") }
        if (I18n.en) {
            val en = tokens.joinToString(" ").replace("hrv", "HRV").replace("vo2", "VO2").replace("ftp", "FTP")
            return Text(en.replaceFirstChar { it.uppercase() }, "")
        }
        val verb = tokens.firstOrNull { it in verbs }?.let { verbs[it] }
        val words = tokens.filter { it !in verbs }.map { nouns[it] ?: it }
        val base = words.joinToString(" ").replaceFirstChar { it.uppercase() }
        return Text(if (verb != null) "$base $verb" else base, "")
    }
}
