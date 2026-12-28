package health.athletedata.app

import org.json.JSONArray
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
import java.time.ZoneOffset

/** Oft gegessen, Magen, Körperkarte: Rechnungen mit erfundenen Daten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BodyIdeaTest {
    private val prefs get() = appPrefs(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>())
    @Before fun de() { I18n.lang = "de"; prefs.edit().clear().commit(); Gut.load(prefs) }
    private val day = LocalDate.parse("2026-12-20")

    // ---------- Oft gegessen ----------
    companion object {
        fun meal(d: String, h: Int, name: String, kcal: Int, id: String = "$d$h$name") = JSONObject().put("id", id).put("date", d).put("loggedAt", "%sT%02d:10:00Z".format(d, h)).put("description", name).put("calories", kcal).put("proteinGrams", 20).put("carbsGrams", 60).put("fatGrams", 8)
        fun log(vararg m: JSONObject) = JSONObject().put("entries", JSONArray(m.toList()))
        val food get() = log(meal("2026-12-10", 6, "Haferflocken mit Joghurt", 520), meal("2026-12-14", 7, "Haferflocken, mit Joghurt", 540), meal("2026-12-17", 7, "haferflocken mit joghurt", 560),
            meal("2026-12-11", 18, "Nudeln mit Tomatensoße", 780), meal("2026-12-15", 19, "Nudeln mit Tomatensoße", 760), meal("2026-12-12", 7, "Müsliriegel", 190), meal("2026-12-12", 9, "Müsliriegel", 190), meal("2026-12-01", 12, "Pizza", 900))
    }
    private fun of(l: JSONObject, hour: Int, fav: List<Nutrition.Favorite> = emptyList()) = Frequent.of(l, day, hour, fav, zone = ZoneOffset.UTC)
    @Test fun oftGegessenesPasstZurUhrzeit() {
        val morning = of(food, 7); assertEquals("Haferflocken mit joghurt", morning[0].food.name); assertEquals(3, morning[0].times); assertEquals("neueste Menge", 560.0, morning[0].food.kcal, 0.0)
        assertEquals("Nudeln mit Tomatensoße", of(food, 19)[0].food.name); assertEquals("einmal oder zweimal am selben Tag zählt nicht", 2, morning.size)
    }
    @Test fun heuteGegessenesFehltUndFavoritenFuellenAuf() {
        val f = food.apply { getJSONArray("entries").put(meal("2026-12-20", 7, "Haferflocken mit Joghurt", 520)) }; val l = of(f, 7, listOf(Nutrition.Favorite("Proteinshake", 180.0, 30.0, 6.0, 2.0), Nutrition.Favorite("Nudeln mit Tomatensoße", 780.0, 20.0, 60.0, 8.0)))
        assertEquals(listOf("Nudeln mit Tomatensoße", "Proteinshake"), l.map { it.food.name }); assertEquals(0, l[1].times); assertTrue(of(JSONObject(), 7).isEmpty()); assertTrue(Frequent.of(null, day, 7).isEmpty())
    }

    // ---------- Magen ----------
    private fun e(d: String, rate: Int?, feel: Gut.Feel, vararg f: Gut.Food, sport: String = "ride") = Gut.Entry("$d|x", LocalDate.parse(d), sport, 150, rate, f.toSet(), feel)
    @Test fun grenzeAusDenAntworten() {
        val l = listOf(e("2026-12-01", 50, Gut.Feel.GOOD, Gut.Food.GEL, Gut.Food.DRINK), e("2026-12-06", 60, Gut.Feel.GOOD, Gut.Food.DRINK), e("2026-12-13", 80, Gut.Feel.QUEASY, Gut.Food.GEL, Gut.Food.BAR), e("2026-12-19", 40, Gut.Feel.BAD, Gut.Food.BAR), e("2026-12-18", 40, Gut.Feel.GOOD, sport = "run"))
        val s = Gut.summary(l, "ride")!!; assertEquals(60, s.good); assertEquals("40 g ging schon gut, zählt nicht als Grenze", 80, s.bad); assertEquals(60, s.limit); assertEquals(listOf(Gut.Food.BAR), s.avoid); assertEquals(listOf(Gut.Food.DRINK), s.trust)
        assertNull(Gut.summary(l, "run")!!.limit); assertNull(Gut.summary(emptyList(), "ride")); assertEquals(50, Gut.summary(listOf(e("2026-12-01", 60, Gut.Feel.BAD)), "ride")!!.limit)
        assertTrue(Gut.advice(s, 60).startsWith("60 g pro Stunde hast du im Training schon gut vertragen.")); assertTrue(Gut.advice(s, 70).startsWith("Gut ging bisher bis 60 g")); assertTrue(Gut.advice(s, 90).startsWith("Ab 80 g")); assertTrue(Gut.advice(s, 60).endsWith("Machte Ärger: Riegel."))
    }
    @Test fun rennplanBleibtUnterDerGrenze() {
        val est = TriEstimate.estimate(TriEstimate.Inputs(98.0, 248.0, 76.0, 11885.0, 13960.0, 3.8, 180.0, 42.2, 1200.0))!!; fun rate(p: RaceFuel.Plan?, k: String) = p!!.phases.first { it.key == k }.carbsPerH
        val free = RaceFuel.plan(est, 20.0); val s = Gut.summary(listOf(e("2026-12-01", 60, Gut.Feel.GOOD), e("2026-12-06", 75, Gut.Feel.BAD)), "ride")!!; val own = RaceFuel.plan(est, 20.0, gut = mapOf("ride" to s))
        assertTrue(rate(free, "ride") > 60); assertEquals(60, rate(own, "ride")); assertEquals(rate(free, "run"), rate(own, "run")); assertTrue(own!!.phases.first { it.key == "ride" }.lines.any { "schon gut vertragen" in it }); assertTrue(own.carbsG < free!!.carbsG)
    }
    @Test fun antwortenBleibenErhalten() {
        Gut.put(prefs, e("2026-12-01", null, Gut.Feel.QUEASY, Gut.Food.COLA)); Gut.put(prefs, e("2026-12-01", 45, Gut.Feel.GOOD, Gut.Food.COLA)); Gut.put(prefs, e("2026-12-05", null, Gut.Feel.BAD)); Gut.load(prefs)
        assertEquals(2, Gut.entries.value.size); assertEquals(45, Gut.entries.value[1].rate); assertNull(Gut.entries.value[0].rate); assertTrue(Backup.summary(Backup.export(prefs))!!.contains("Was dein Magen verträgt"))
        Gut.remove(prefs, "2026-12-01|x"); assertEquals(1, Gut.entries.value.size); assertTrue(Gut.parse("quatsch").isEmpty() && Gut.parse("[{\"id\":\"a\"}]").isEmpty())
        assertTrue(Gut.asks("ride", 95.0)); assertFalse(Gut.asks("ride", 60.0)); assertTrue(Gut.asks("run", 80.0)); assertFalse(Gut.asks("swim", 200.0))
    }

    // ---------- Körperkarte ----------
    private fun pain(d: String, area: String, sev: Int, side: String = "") = Notes.Note(d + area + side, d, Notes.Kind.PAIN, area, sev, "", side = side)
    @Test fun jedeStelleLaesstSichAntippen() {
        BodyMap.spots.forEach { s -> assertEquals("${s.area} ${s.x}", s.area, BodyMap.hit(s.x, s.y, s.back, 0.44f)?.area) }; assertNull(BodyMap.hit(0.02f, 0.02f, false, 0.44f)); assertNull(BodyMap.hit(0.98f, 0.8f, true, 0.44f))
        val known = Notes.areas.map { it.first }.toSet(); assertTrue(BodyMap.spots.all { it.area in known }); assertEquals(known - "Sonstiges", BodyMap.spots.map { it.area }.toSet())
    }
    @Test fun beschwerdenWerdenZuPhasen() {
        val l = listOf(pain("2026-10-01", "Wade", 2), pain("2026-10-03", "Wade", 3), pain("2026-10-05", "Wade", 0), pain("2026-12-10", "Wade", 2), pain("2026-12-12", "Wade", 1), pain("2026-11-02", "Knie", 4), pain("2026-11-30", "Knie", 2), pain("2024-01-01", "Fuß", 5)); val a = BodyMap.areas(l, day)
        assertEquals(listOf("Wade", "Knie"), a.map { it.area }); assertEquals(2, a[0].episodes.size); assertEquals(4, a[0].days); assertEquals(3, a[0].worst); assertTrue(a[0].open); assertEquals(LocalDate.parse("2026-10-01"), a[0].episodes[0].from); assertEquals("vier Wochen Abstand sind zwei Phasen", 2, a[1].episodes.size)
        assertTrue(BodyMap.areas(listOf(pain("2026-12-01", "Knie", 0)), day).isEmpty())
    }
    @Test fun linksUndRechtsBleibenGetrennt() {
        assertEquals("von vorn ist rechts links im Bild", "R", BodyMap.hit(0.41f, 0.71f, false, 0.44f)!!.side); assertEquals("L", BodyMap.hit(0.42f, 0.79f, true, 0.44f)!!.side); assertEquals("", BodyMap.hit(0.5f, 0.27f, true, 0.44f)!!.side)
        val l = listOf(pain("2026-12-10", "Knie", 3, "L"), pain("2026-12-10", "Knie", 2, "R"), pain("2026-12-14", "Knie", 0, "R")); assertEquals("am selben Tag überschreibt rechts nicht links", 3, Notes.dedupe(l).size)
        val a = BodyMap.areas(l, day)[0]; assertEquals(setOf("L", "R"), a.sides); assertEquals("Knie", a.label); assertEquals("ein Tag, zwei Seiten", 1, a.days); assertTrue("links ist noch offen", a.open); assertEquals("Knie links", BodyMap.areas(l.take(1), day)[0].label)
        val one = BodyMap.areas(l.take(1), day)[0]; assertEquals(listOf("L"), BodyMap.spots.filter { one.on(it) }.map { it.side }); assertEquals("ohne Seite leuchten beide", 2, BodyMap.spots.count { BodyMap.areas(listOf(pain("2026-12-10", "Knie", 3)), day)[0].on(it) })
        assertEquals(l[0], Notes.Note.fromJson(l[0].toJson())); assertEquals("alte Einträge ohne Seite", "", Notes.Note.fromJson(JSONObject("{\"id\":\"1\",\"date\":\"2026-12-01\",\"kind\":\"PAIN\",\"area\":\"Knie\",\"sev\":2}")).side)
        assertTrue(Notes.coachingArgs(l[0], null).getString("content").contains("Beschwerden Knie links – Stärke 3/5")); I18n.lang = "en"; assertEquals("Left knee", l[0].label); assertEquals("Right Achilles", Notes.areaName("Achillessehne", "R"))
    }
    @Test fun seitZaehltAbDemLetztenWiederGut() {
        val i = Notes.issues(listOf(pain("2026-08-01", "Wade", 3), pain("2026-08-05", "Wade", 0), pain("2026-12-15", "Wade", 3), pain("2026-12-17", "Wade", 2)), day)[0]; assertEquals("2026-12-15", i.since); assertEquals(3, i.days)
        val done = Notes.issues(listOf(pain("2026-12-15", "Wade", 3), pain("2026-12-20", "Wade", 0)), day)[0]; assertEquals("2026-12-15", done.since); assertEquals(6, done.days)
    }
    private fun run(d: LocalDate, km: Double) = Progress.Session(d.toString(), "Lauf", km, km * 6, "run")
    @Test fun mehrLaufkilometerVorDerWade() {
        val at = LocalDate.parse("2026-12-10"); val a = BodyMap.areas(listOf(pain("2026-12-10", "Wade", 2)), day)[0]; val calm = (7L..34L step 3).map { run(at.minusDays(it), 5.0) }; val spike = calm + listOf(0L, 2L, 4L, 6L).map { run(at.minusDays(it), 8.0) }
        val c = BodyMap.clue(a, spike, at.minusDays(200))!!; assertEquals("run", c.sport); assertTrue("${c.jump}", c.jump in 120..200); assertEquals("In der Woche davor waren es ${c.jump} % mehr Laufkilometer als sonst.", BodyMap.line(c))
        assertNull("gleich viel wie sonst", BodyMap.clue(a, calm + run(at, 12.0), at.minusDays(200))); assertNull("zu wenig Vergangenheit geladen", BodyMap.clue(a, spike, at.minusDays(10))); assertNull(BodyMap.clue(a, emptyList(), at.minusDays(200)))
    }
    @Test fun alteSchuheFallenAuf() {
        val a = BodyMap.areas(listOf(pain("2026-12-10", "Achillessehne", 2)), day)[0]; val old = Gear.Item("a", Gear.Kind.SHOE, "Alltagsschuh", 640.0, 700, LocalDate.parse("2026-01-01")); val trips = listOf(Gear.Trip(LocalDate.parse("2026-12-01"), "run", 10.0), Gear.Trip(LocalDate.parse("2026-12-15"), "run", 50.0))
        assertEquals("„Alltagsschuh“ hatte zu Beginn schon 650 km.", BodyMap.shoes(a, listOf(old), trips)!!.replace('\u00a0', ' ')); assertNull(BodyMap.shoes(a, listOf(old.copy(start = 100.0)), trips)); assertNull(BodyMap.shoes(BodyMap.areas(listOf(pain("2026-12-10", "Schulter", 2)), day)[0], listOf(old), trips))
    }
    @Test fun eintragZumZuruecknehmen() {
        val d = Nutrition.build(log(meal("2026-12-20", 7, "Brot", 300, "a"), meal("2026-12-20", 12, "Brot", 300, "b")), null, null, emptyList(), null, day, weightKg = 75.0, zone = ZoneOffset.UTC); assertNotNull(d); assertEquals("b", Frequent.entry(d, "brot")); assertNull(Frequent.entry(d, "Käse")); assertNull(Frequent.entry(null, "Brot"))
    }
}
