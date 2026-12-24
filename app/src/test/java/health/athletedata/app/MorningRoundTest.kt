package health.athletedata.app

import health.athletedata.app.notify.NotificationPlanner
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Morgen-Daten, Briefing, geplantes Training, Trinken, Einheit tauschen und Rennen-Rückblick (Beispielwerte). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MorningRoundTest {
    @Before fun de() { I18n.lang = "de" }

    private val today = "2026-06-10"
    private fun readiness(asOf: String, signal: String = "current", call: String = "train") = JSONObject("""
        {"as_of":"$asOf","readiness_score":71,"verdict":"steady","readiness_call":{"call":"$call"},
         "context":{"hrv":55,"hrv_baseline_60d":58,"resting_hr":48,"rhr_baseline_60d":47,"hrv_z":-1.2},
         "adjusted_zones":{"signal_status":"$signal"}}""")

    // ---------- Morgen-Daten ----------

    @Test fun missingWhenOnlyYesterday() {
        val r = readiness("2026-06-09")
        assertEquals(MorningData.State.MISSING, MorningData.state(r, null, today, hour = 8))
        val p = MorningData.previous(r)!!
        assertEquals("2026-06-09", p.date); assertEquals(71.0, p.readiness!!, 0.1); assertEquals(55.0, p.hrv!!, 0.1)
        assertEquals(15L, MorningData.retryMinutes(MorningData.State.MISSING))
    }

    @Test fun noNightWhenWatchWasOff() {
        // athletedata: Uhr hat heute Daten geschickt (Ruhepuls zurückgehalten), aber keinen Schlaf – kommt nicht mehr
        val r = JSONObject("""{"status":"not_computed","message":"Recovery score has not been computed yet, and it will NOT compute from waiting - see withheld_resting_hr.",
            "date":"$today","withheld_resting_hr":"Garmin DID report a resting HR of 48 bpm","context":{"hrv":null}}""")
        assertTrue(MorningData.noNight(r))
        assertEquals(MorningData.State.NO_NIGHT, MorningData.state(r, null, today, hour = 7))
        assertNull(MorningData.retryMinutes(MorningData.State.NO_NIGHT))
        // ohne Hinweis von athletedata: morgens warten, ab 14 Uhr aufgeben
        val old = readiness("2026-06-09")
        assertFalse(MorningData.noNight(old))
        assertEquals(MorningData.State.MISSING, MorningData.state(old, null, today, hour = 13))
        assertEquals(MorningData.State.NO_NIGHT, MorningData.state(old, null, today, hour = 19))
        // Benachrichtigung sofort mit passendem Text statt „Öffne die App deiner Uhr“
        val m = NotificationPlanner.morningDecision(r, null, today, emptyList(), 20, false)
        assertTrue(m.hint); assertEquals("Keine Schlafdaten von letzter Nacht", m.message!!.title)
        // Alte Nacht zählt nicht als heutiger Schlaf
        assertNull(MorningData.sleepOfToday(JSONObject("""{"date":"2026-06-09","score":92}"""), today))
        assertNotNull(MorningData.sleepOfToday(JSONObject("""{"date":"$today","score":80}"""), today))
    }

    @Test fun provisionalWhileSyncingOrUnscored() {
        assertEquals(MorningData.State.PROVISIONAL, MorningData.state(readiness(today), JSONObject("""{"date":"$today","still_syncing":true}"""), today))
        assertEquals(MorningData.State.PROVISIONAL, MorningData.state(readiness(today, "unscored"), JSONObject("""{"date":"$today"}"""), today))
        assertEquals(MorningData.State.READY, MorningData.state(readiness(today), JSONObject("""{"date":"$today"}"""), today))
        assertNull(MorningData.retryMinutes(MorningData.State.READY))
    }

    @Test fun briefingWaitsThenHints() {
        // Daten fehlen: erst warten, nach 2 h ein Hinweis, danach nicht noch einmal
        assertNull(NotificationPlanner.morningDecision(readiness("2026-06-09"), null, today, emptyList(), 30, false).message)
        val hint = NotificationPlanner.morningDecision(readiness("2026-06-09"), null, today, emptyList(), 125, false)
        assertTrue(hint.hint); assertEquals("Deine Nacht ist noch nicht da", hint.message!!.title)
        assertNull(NotificationPlanner.morningDecision(readiness("2026-06-09"), null, today, emptyList(), 180, true).message)
        // Vorläufig: bis 60 min warten, dann mit Vermerk
        assertNull(NotificationPlanner.morningDecision(readiness(today, "unscored"), null, today, emptyList(), 20, false).message)
        assertTrue(NotificationPlanner.morningDecision(readiness(today, "unscored"), null, today, emptyList(), 70, false).message!!.title.endsWith("vorläufig"))
        // Fertig: sofort, ohne Vermerk
        val ok = NotificationPlanner.morningDecision(readiness(today), null, today, emptyList(), 5, false)
        assertFalse(ok.hint); assertFalse(ok.message!!.title.contains("vorläufig"))
    }

    // ---------- Geplantes Training ----------

    @Test fun plannedTrainingCountsUntilDone() {
        val plan = JSONObject("""{"sessions":[{"date":"2026-06-10","sport":"Ride","title":"Grundlage","targetDurationMin":75,"status":"planned"}]}""")
        val day = LocalDate.parse(today)
        val open = Nutrition.build(NutritionTest.log(), NutritionTest.noTargets, NutritionTest.daily(), emptyList(), plan, day, zone = NutritionTest.zone)!!
        assertEquals(680.0, open.planned!!, 10.0)          // 75 min × 9 kcal
        assertTrue(open.plannedLabel!!.contains("75 min"))
        val withoutPlan = Nutrition.build(NutritionTest.log(), NutritionTest.noTargets, NutritionTest.daily(), emptyList(), null, day, zone = NutritionTest.zone)!!
        assertEquals(open.planned!!, open.burn!! - withoutPlan.burn!!, 1.0)
        // Erledigt (gleiche Sportart heute aufgezeichnet): keine Schätzung mehr
        val done = Nutrition.build(NutritionTest.log(), NutritionTest.noTargets, NutritionTest.daily(), listOf(Nutrition.Session("Ride", 80.0, 900.0)), plan, day, zone = NutritionTest.zone)!!
        assertNull(done.planned)
    }

    // ---------- Trinken ----------

    @Test fun hydrationGoal() {
        val rest = Hydration.goal(70.0, 0.0, null)
        assertEquals(2450, rest.ml); assertEquals(0, rest.trainingMl)
        val hot = Hydration.goal(70.0, 75.0, 24.0)
        assertTrue(hot.trainingMl in 800..1000)
        assertTrue(Hydration.goal(70.0, 75.0, 24.0, personalFactor = 1.3).ml > hot.ml)
        assertEquals(2500, Hydration.goal(null, 0.0, null).ml)
        assertNull(Hydration.sessionTip(30.0, 20.0))
        assertNotNull(Hydration.sessionTip(75.0, 24.0))
        assertEquals(listOf(150, 200, 300, 500, 750, 1000), Hydration.sizes.map { it.ml })
    }

    // ---------- Einheit tauschen ----------

    private val hardRun = JSONObject("""{"date":"2026-06-10","sport":"Run","title":"Schwelle 5×4 min","targetDurationMin":60,"status":"planned",
        "workoutBlocks":{"blocks":[{"kind":"warmup","durationSec":900},{"kind":"interval","repeats":5,"work":{"kind":"steady","durationSec":240,"targetRpe":[7,8]},"rest":{"kind":"rest","durationSec":120}}]}}""")

    @Test fun swapAlternatives() {
        val alts = SessionSwap.alternatives(hardRun)
        assertEquals(2, alts.size)
        assertEquals("Locker laufen 35 min", alts[0].title)
        assertEquals("Ride", alts[1].session.optString("sport"))
        // Alternativen lassen sich wie Plan-Einheiten auf die Uhr schicken
        alts.forEach { assertNotNull(WatchPush.args(it.session, LocalDate.parse(today))) }
    }

    @Test fun swapSuggestedOnlyWhenNeeded() {
        val plan = JSONObject().put("sessions", org.json.JSONArray().put(hardRun))
        assertNotNull(SessionSwap.suggest(readiness(today, call = "reduce"), plan, today))
        assertNull(SessionSwap.suggest(readiness(today, call = "train"), plan, today))
        val easy = JSONObject("""{"sessions":[{"date":"2026-06-10","sport":"Run","title":"Locker","targetDurationMin":40,"status":"planned","workoutBlocks":{"blocks":[{"kind":"steady","targetHrZone":2,"durationSec":2400}]}}]}""")
        assertNull(SessionSwap.suggest(readiness(today, call = "reduce"), easy, today))
        val list = JSONObject("""{"workouts":[{"date":"2026-06-10","title":"Schwelle 5×4 min","workout_id":"w1"}]}""")
        assertEquals("w1", SessionSwap.watchId(list, hardRun))
    }

    // ---------- Rennen-Rückblick ----------

    @Test fun singleRunRaceReport() {
        val race = Race("Stadtlauf Halbmarathon", LocalDate.parse("2026-06-07"), "B", null)
        val sessions = JSONObject("""{"sessions":[{"date":"2026-06-07","sport":"Run","duration":"1:38:12","distance":"21.1 km"},
            {"date":"2026-06-07","sport":"Run","duration":"0:12:00","distance":"2.0 km"}]}""")
        val r = RaceReport.build(race, sessions)!!
        assertEquals(1, r.legs.size); assertEquals(5892.0, r.totalSec, 0.1)
        assertEquals(3, RaceReport.easyDays(r))
        assertTrue(RaceReport.advice(r).startsWith("Erholung: 3 Tage nur locker"))
        assertTrue(RaceReport.showOnToday(race, LocalDate.parse("2026-06-08")))
        assertFalse(RaceReport.showOnToday(race, LocalDate.parse("2026-06-10")))
        assertNotNull(RaceReport.build(Race("City Half Marathon", LocalDate.parse("2026-06-07"), "A", null), sessions))
        // Triathlon mit nur einer Disziplin: kein Bericht
        val tri = Race("Triathlon Mitteldistanz", LocalDate.parse("2026-06-07"), "A", "1,9 km Schwimmen, 90 km Rad, 21,1 km Laufen")
        assertNull(RaceReport.build(tri, sessions))
    }
}
