package health.athletedata.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** Muster vom Server, Daten-Check und Fehlertexte. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class PolishTest {
    @Before fun de() { I18n.lang = "de" }

    companion object {
        // Antworten im Format der echten Tools (Werte neutral)
        const val LATE = """{"status":"ok","view":"compare","in_group":{"n":56,"mean":45.39},"others":{"n":301,"mean":46.43},"diff":-1.04,"diff_pct_of_others":-2.24,"enough":true,"cutoff":{"median":"22:17","threshold":"23:17","nights":357}}"""
        const val LONG = """{"status":"ok","view":"compare","in_group":{"n":44,"mean":43.18},"others":{"n":313,"mean":46.7},"diff":-3.52,"diff_pct_of_others":-7.54,"enough":true}"""
        const val HARD = """{"status":"ok","stimulus_type":"high_intensity_session","response_metric":"hrv","bins":{"low":{"n":19,"dose_range":[77.07,98.71],"median_delta":-3},"med":{"n":19,"dose_range":[98.71,145.39],"median_delta":-5.5},"high":{"n":19,"dose_range":[145.39,493.27],"median_delta":-6.5}}}"""
        const val STRENGTH_THIN = """{"status":"ok","bins":{"low":{"n":3,"dose_range":[27,46],"median_delta":-4},"med":{"n":5,"dose_range":[46,50],"median_delta":-1},"high":{"n":0,"dose_range":[50,50],"median_delta":null}}}"""
        const val WEEKDAY_NOISE = """{"status":"ok","view":"weekday","by_weekday":[{"label":"Mon","n":25,"value":7.22},{"label":"Tue","n":25,"value":6.94},{"label":"Wed","n":26,"value":7.31},{"label":"Thu","n":26,"value":7.16},{"label":"Fri","n":26,"value":7.38},{"label":"Sat","n":26,"value":7.92},{"label":"Sun","n":23,"value":6.68}],"lowest":{"day":"Sun","mean":6.68,"others_mean":7.32,"stands_apart":false},"highest":{"day":"Sat","mean":7.92,"others_mean":7.12,"stands_apart":false},"no_day_apart":"every bar is within 0.7 SDs"}"""
        const val SCATTER = """{"status":"ok","view":"scatter","n":357,"r":0.16,"slope_y_per_x":1.22,"enough":true}"""

        fun all() = JSONObject().put("late", JSONObject(LATE)).put("long", JSONObject(LONG)).put("hard", JSONObject(HARD))
            .put("strength", JSONObject(STRENGTH_THIN)).put("weekday", JSONObject(WEEKDAY_NOISE)).put("scatter", JSONObject(SCATTER))

        const val STATUS = """{"connections":[
            {"provider":"garmin","label":"Garmin","state":"live","last_arrival_at":"2026-12-14T04:49:58.998Z","newest_record_date":"2026-12-14","stores_records":true},
            {"provider":"google-calendar","label":"Google Calendar","state":"live","newest_record_date":null,"stores_records":false},
            {"provider":"google_health","label":"Google Health","state":"live","newest_record_date":"2026-12-09","stores_records":true},
            {"provider":"hevy","label":"Hevy","state":"live","newest_record_date":"2026-12-13","stores_records":true},
            {"provider":"rouvy","label":"Rouvy","state":"live","newest_record_date":"2026-12-12","stores_records":true},
            {"provider":"whoop","label":"WHOOP","state":"live","since":"2026-11-24","last_arrival_at":null,"newest_record_date":null,"stores_records":true},
            {"provider":"withings","label":"Withings","state":"live","newest_record_date":"2026-12-08","stores_records":true}]}"""
        const val COVERAGE = """{"period":{"start":"2026-11-17","end":"2026-12-14","days":28},"metrics":{
            "activities":{"days_present":14,"sources":{"garmin":7,"hevy":4,"rouvy":9},"absent_ranges":[{"start":"2026-12-14","end":"2026-12-14","days":1}]},
            "sleep":{"days_present":28,"sources":{"garmin":28},"absent_ranges":[]},
            "hrv":{"days_present":28,"sources":{"garmin":28},"absent_ranges":[]},
            "weight":{"days_present":7,"sources":{"withings":5,"whoop_profile":1,"google_health":1},"absent_ranges":[]}},
            "no_activity_ranges":[{"start":"2026-12-04","end":"2026-12-08","days":5,"coverage":"observed"}]}"""
        val TODAY: LocalDate = LocalDate.parse("2026-12-14")
    }

    @Test fun patternsFromLiveShapes() {
        val r = Patterns.parse(all())
        assertEquals(listOf("late", "long"), r.compares.map { it.key })
        assertEquals(Patterns.Strength.NONE, r.compares[0].strength)
        assertTrue(r.compares[0].sentence, r.compares[0].sentence.contains("kaum"))
        assertEquals(Patterns.Strength.SLIGHT, r.compares[1].strength)
        // Harte Einheiten: je härter, desto tiefer
        val hard = r.doses.single()
        assertEquals("hard", hard.key)
        assertTrue(hard.sentence, hard.sentence.startsWith("Je härter"))
        // Kraft mit n 3/5/0 ist zu dünn
        assertEquals(listOf("Krafttraining"), r.thin)
        // Wochentag: kein Tag fällt heraus → keiner wird genannt
        assertNull(r.weekday!!.lowest); assertNull(r.weekday!!.highest)
        assertTrue(r.weekday!!.sentence.startsWith("Kein Wochentag"))
        assertEquals("So", r.weekday!!.days.last().label)
        assertEquals(Patterns.Strength.SLIGHT, r.slope!!.strength)
        assertTrue(r.slope!!.sentence, r.slope!!.sentence.contains("1,2 ms höher"))
    }

    @Test fun patternsToleratesMissingAndErrors() {
        assertTrue(Patterns.parse(null).isEmpty)
        assertTrue(Patterns.parse(JSONObject()).isEmpty)
        val r = Patterns.parse(JSONObject().put("hard", JSONObject("""{"status":"insufficient_data","reason":"x"}""")).put("late", JSONObject("{}")))
        assertTrue(r.isEmpty)
        assertEquals(listOf("Harte Einheiten"), r.thin)
    }

    @Test fun weekdayNamedOnlyWhenApart() {
        val j = JSONObject(WEEKDAY_NOISE); j.remove("no_day_apart"); j.getJSONObject("lowest").put("stands_apart", true)
        val w = Patterns.parse(JSONObject().put("weekday", j)).weekday!!
        assertEquals("So", w.lowest)
        assertTrue(w.sentence, w.sentence.startsWith("Sonntags schläfst du am kürzesten"))
    }

    @Test fun doseMixedPicksBestAndWorst() {
        val j = JSONObject("""{"status":"ok","bins":{"low":{"n":9,"dose_range":[20,38],"median_delta":-4},"med":{"n":9,"dose_range":[38,55],"median_delta":1.5},"high":{"n":8,"dose_range":[55,90],"median_delta":-2.5}}}""")
        val d = Patterns.parse(JSONObject().put("strength", j)).doses.single()
        assertTrue(d.sentence, d.sentence.contains("nach mittleren Krafteinheiten (+1,5 ms)") && d.sentence.contains("nach leichteren (−4 ms)"))
    }

    @Test fun dataCheckLiveIsQuiet() {
        val r = DataCheck.check(JSONObject(STATUS), JSONObject(COVERAGE), TODAY)
        assertTrue(r.alerts.toString(), r.alerts.isEmpty())
        // Waage 6 Tage still bei 5 Messungen im Monat: normal
        assertEquals(DataCheck.Level.OK, r.sources.first { it.id == "withings" }.level)
        assertEquals(DataCheck.Level.INFO, r.sources.first { it.id == "whoop" }.level)
        assertEquals("noch keine Daten", r.sources.first { it.id == "whoop" }.status)
        assertEquals("verbunden", r.sources.first { it.id == "google-calendar" }.status)
        assertEquals("letzte Daten gestern", r.sources.first { it.id == "hevy" }.status)
        assertEquals("WHOOP", r.sources.first().label) // INFO vor OK
    }

    @Test fun dataCheckWarnsWhenDailySourceStops() {
        val st = JSONObject(STATUS)
        st.getJSONArray("connections").getJSONObject(0).put("newest_record_date", "2026-12-09")
        val cov = JSONObject(COVERAGE)
        cov.getJSONObject("metrics").getJSONObject("sleep").put("absent_ranges", org.json.JSONArray().put(JSONObject().put("start", "2026-12-10").put("end", "2026-12-14").put("days", 5)))
        val r = DataCheck.check(st, cov, TODAY)
        assertEquals(2, r.alerts.size)
        assertTrue(r.alerts[0].text, r.alerts.any { it.text.startsWith("Garmin hat seit 5 Tagen nichts geliefert") })
        assertTrue(r.alerts.any { it.text.startsWith("Seit 5 Tagen keine Schlaf-Daten") })
        assertEquals(DataCheck.Level.WARN, r.sources.first().level)
    }

    @Test fun dataCheckAuthAndDarkDays() {
        val st = JSONObject(STATUS)
        st.getJSONArray("connections").getJSONObject(3).put("state", "auth_rejected")
        val cov = JSONObject(COVERAGE)
        cov.getJSONArray("no_activity_ranges").getJSONObject(0).put("coverage", "dark")
        val r = DataCheck.check(st, cov, TODAY)
        assertEquals(DataCheck.Level.BAD, r.alerts.first().level)
        assertTrue(r.alerts.first().text.startsWith("Hevy: Anmeldung abgelaufen"))
        assertTrue(r.issues.any { it.level == DataCheck.Level.INFO && it.text.contains("zählen nicht als Ruhetage") })
        assertNotNull(DataCheck.check(null, null, TODAY))
        assertTrue(DataCheck.check(JSONObject("{}"), JSONObject("{}"), TODAY).sources.isEmpty())
    }

    @Test fun problemKinds() {
        assertEquals(health.athletedata.app.ui.Problem.Kind.OFFLINE, health.athletedata.app.ui.Problem.kind("java.net.UnknownHostException: Unable to resolve host"))
        assertEquals(health.athletedata.app.ui.Problem.Kind.OFFLINE, health.athletedata.app.ui.Problem.kind("SocketTimeoutException: timeout"))
        assertEquals(health.athletedata.app.ui.Problem.Kind.AUTH, health.athletedata.app.ui.Problem.kind("HTTP 401 Unauthorized"))
        assertEquals(health.athletedata.app.ui.Problem.Kind.SERVER, health.athletedata.app.ui.Problem.kind("HTTP 503 Service Unavailable"))
        assertEquals(health.athletedata.app.ui.Problem.Kind.OTHER, health.athletedata.app.ui.Problem.kind("Unerwartete Antwort"))
    }
}
