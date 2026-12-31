package health.athletedata.app

import android.provider.AlarmClock
import androidx.core.content.pm.ShortcutManagerCompat
import health.athletedata.app.ui.BestPoint
import health.athletedata.app.ui.TrendsUi
import health.athletedata.app.ui.Trend
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

/** Werte je Woche, Plan-Abgleich, Tasche, Wecker, Suche und Kurzbefehle. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EverydayDetailTest {
    private val ctx get() = RuntimeEnvironment.getApplication(); private val p get() = appPrefs(ctx)
    private val today = LocalDate.parse("2026-12-23")
    @Before fun clean() { p.edit().clear().putString("lang", "de").commit(); I18n.load(p); Bag.load(p); Rated.load(p) }

    /** Beide Stellen müssen an jedem Wochentag dieselbe Zahl zeigen. */
    @Test fun gleicheZahlInDeineWerteUndTrends() {
        for (back in 0L..6L) {
            val now = today.minusDays(back); val rows = JSONArray()
            (0L..60L).forEach { i -> rows.put(JSONObject().put("date", "${now.minusDays(i)}").put("ctl", 60 - i * 0.37).put("hrv", 60 + i % 5).put("restingHr", 50 + i % 7).put("sleepDurationMin", 400 + (i * 37) % 90).put("weight", 70 + (i % 9) * 0.1)) }
            val days = Season.dayPoints(rows.objects()); val ui = TrendsUi(JSONObject().put("rows", rows), 3, today = now)
            mapOf(Pins.Key.FITNESS to Trend.FITNESS, Pins.Key.HRV to Trend.HRV, Pins.Key.RHR to Trend.RHR, Pins.Key.SLEEP to Trend.SLEEP, Pins.Key.WEIGHT to Trend.WEIGHT).forEach { (k, tr) ->
                val s = ui.series.first { it.kind == tr }; assertEquals("$tr am $now", s.format(s.points.last().second), Pins.of(k, days, emptyList(), null, now)!!.text)
            }
        }
    }

    private fun plan(sport: String, status: String, title: String, link: String? = null, date: LocalDate = today) = JSONObject().put("date", "$date").put("sport", sport).put("status", status).put("title", title).put("linkedActivityId", link ?: JSONObject.NULL)

    @Test fun erledigtesAusDemPlanStehtNurEinmalDa() {
        val runs = listOf("a" to "CYCLING", "b" to "RUNNING")
        val linked = PlanGlance.match(listOf(plan("Ride", "completed", "Grundlage", "a"), plan("Run", "planned", "Lauf")), today, runs)
        assertEquals(mapOf("a" to "Grundlage"), linked.titles); assertEquals(listOf("Lauf"), linked.open.map { it.getString("title") })
        // Ohne Verknüpfung zählt dieselbe Sportart, aber jede Einheit nur einmal
        val loose = PlanGlance.match(listOf(plan("Ride", "completed", "Eins"), plan("Ride", "completed", "Zwei")), today, runs)
        assertEquals(mapOf("a" to "Eins"), loose.titles); assertEquals(listOf("Zwei"), loose.open.map { it.getString("title") })
        // Ausgelassenes, Ruhetage und andere Tage
        val rest = PlanGlance.match(listOf(plan("Run", "skipped", "Weg"), plan("Rest", "completed", "Ruhe"), plan("Ride", "completed", "Gestern", date = today.minusDays(1))), today, runs)
        assertTrue(rest.titles.isEmpty()); assertEquals(listOf("Weg", "Ruhe"), rest.open.map { it.getString("title") })
    }

    @Test fun tascheNachSportUndWetter() {
        fun s(sport: String, title: String = "") = JSONObject().put("sport", sport).put("title", title)
        fun texts(l: List<JSONObject>, w: Weather.Commute? = null, own: List<String> = emptyList()) = Bag.items(l, w, own).map { it.text }
        assertTrue(texts(emptyList(), own = listOf("Schloss")).isEmpty())
        val both = texts(listOf(s("Strength"), s("Swim"))); assertEquals(both.size, both.distinct().size); assertTrue("Schwimmbrille" in both && "Hallenschuhe" in both && both.count { it == "Handtuch" } == 1)
        assertTrue("Helm" in texts(listOf(s("Ride", "Grundlage")))); assertFalse("Helm" in texts(listOf(s("Ride", "Grundlage auf der Rolle"))))
        assertEquals("Schloss", texts(listOf(s("Run")), own = listOf("Schloss")).last())
    }

    @Test fun tascheMerktEigenesUndIstMorgenLeer() {
        Bag.addOwn(p, " Schloss "); Bag.addOwn(p, "schloss"); Bag.addOwn(p, "  "); assertEquals(listOf("Schloss"), Bag.entries.value.own)
        Bag.toggle(p, today, "towel"); Bag.load(p); assertEquals(setOf("towel"), Bag.checked(Bag.entries.value, today))
        assertTrue(Bag.checked(Bag.entries.value, today.plusDays(1)).isEmpty()); Bag.toggle(p, today, "towel"); assertTrue(Bag.checked(Bag.entries.value, today).isEmpty())
        Bag.removeOwn(p, "own:schloss"); Bag.load(p); assertTrue(Bag.entries.value.own.isEmpty())
    }

    @Test fun weckerGehtAnDieUhrApp() {
        val at = LocalTime.of(5, 40); assertFalse(WakeAlarm.isSet(ctx, today, at)); assertTrue(WakeAlarm.set(ctx, today, at))
        val i = Shadows.shadowOf(ctx).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, i.action); assertEquals(5, i.getIntExtra(AlarmClock.EXTRA_HOUR, -1)); assertEquals(40, i.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertTrue(WakeAlarm.isSet(ctx, today, at)); assertFalse(WakeAlarm.isSet(ctx, today, LocalTime.of(6, 0))); assertFalse(WakeAlarm.isSet(ctx, today.plusDays(1), at))
    }

    private fun ses(d: Int, name: String, km: Double?, min: Double) = Progress.Session("2026-11-%02d".format(d), name, km, min, "ride")
    @Test fun sucheFasstGleicheZusammen() {
        val same = listOf(ses(20, "Runde", 90.0, 200.0), ses(12, "Runde", 80.0, 150.0), ses(5, "Runde", 110.0, 260.0), ses(1, "Runde", 85.0, 190.0))
        val d = SearchDigest.of(same + ses(3, "Runde kurz", 20.0, 50.0))!!
        assertEquals(listOf("Zuletzt" to "2026-11-20", "Schnellste" to "2026-11-12", "Weiteste" to "2026-11-05"), d.picks.map { it.first to it.second.date }); assertEquals(1, d.others.size)
        // Dieselbe Einheit nur einmal, ohne Kilometer zählt die Zeit
        assertEquals(listOf("Zuletzt und längste"), SearchDigest.of((1..4).map { ses(it, "Kraft", null, 30.0 + it) })!!.picks.map { it.first })
        assertNull(SearchDigest.of(same.take(3))); assertNull(SearchDigest.of(same + (6..10).map { ses(it, "Anders $it", 10.0, 30.0) })); assertNull(SearchDigest.of(emptyList()))
    }

    @Test fun bewertetesWirdNichtNochmalGefragt() {
        (1..40).forEach { Rated.mark(p, "id$it") }; Rated.mark(p, "id40"); Rated.load(p)
        assertEquals(30, Rated.ids.value.size); assertTrue("id40" in Rated.ids.value); assertFalse("id1" in Rated.ids.value)
    }

    @Test fun kurzbefehleUndGlasWasser() {
        Shortcuts.update(ctx); val list = ShortcutManagerCompat.getDynamicShortcuts(ctx).sortedBy { it.rank }
        assertEquals(listOf("water", "speak", "plan"), list.map { it.id }.take(3)); assertFalse("ohne letzte Einheit nichts zu teilen", list.any { it.id == "share" })
        val i = list.first { it.id == "water" }.intent
        Robolectric.buildActivity(ShortcutActivity::class.java, i).create(); assertEquals(listOf(200), Hydration.loadEntries(p).map { it.ml })
        // Fremde Apps kennen den Schlüssel nicht
        Robolectric.buildActivity(ShortcutActivity::class.java, android.content.Intent(i).putExtra("token", "falsch")).create(); Robolectric.buildActivity(ShortcutActivity::class.java, android.content.Intent().putExtra("what", "water")).create()
        assertEquals(1, Hydration.loadEntries(p).size)
    }

    @Test fun bestwertGegenZwoelfMonate() {
        assertEquals(0.95, health.athletedata.app.ui.ratio(BestPoint(60, 285.0, 300.0), false)!!, 1e-9); assertEquals(0.9, health.athletedata.app.ui.ratio(BestPoint(60, 300.0, 270.0), true)!!, 1e-9)
        assertNull(health.athletedata.app.ui.ratio(BestPoint(60, null, 300.0), false))
    }
}
