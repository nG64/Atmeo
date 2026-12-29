package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class EverydayLogicTest {
    private val today = LocalDate.of(2026, 12, 16) // Mittwoch
    @Before fun german() { I18n.lang = "de" }

    private fun ex(title: String, sets: Int, warmup: Int = 0) = JSONObject().put("title", title).put("sets", JSONArray().apply {
        repeat(warmup) { put(JSONObject().put("type", "warmup")) }; repeat(sets) { put(JSONObject().put("type", "normal").put("reps", 8)) }
    })
    private fun workout(daysAgo: Long, vararg e: JSONObject) = JSONObject().put("start_time", "${today.minusDays(daysAgo)}T17:00:00+00:00").put("exercises", JSONArray(e.toList()))

    @Test fun uebungsnamen() {
        fun main(n: String) = Muscles.of(n)?.main
        assertEquals(setOf(Muscles.Group.LEGS), main("Kniebeuge"))
        assertEquals(setOf(Muscles.Group.LEGS), main("Squat (Barbell)"))
        assertEquals(setOf(Muscles.Group.GLUTES, Muscles.Group.LEGS), main("Rumänisches Kreuzheben"))
        assertEquals(setOf(Muscles.Group.CHEST), main("Bench Press (Dumbbell)"))
        assertEquals(setOf(Muscles.Group.CORE), main("Beinheben"))
        assertEquals(setOf(Muscles.Group.CALVES), main("Wadenheben (Maschine)"))
        assertEquals(setOf(Muscles.Group.BACK), main("Kurzhantelrudern"))
        assertEquals(setOf(Muscles.Group.ARMS), main("Triceps Pushdown"))
        assertEquals(setOf(Muscles.Group.SHOULDERS), main("Seitheben"))
        assertNull(main("Zaubertrick"))
    }

    @Test fun saetzeUndHinweis() {
        val w = JSONArray(listOf(workout(1, ex("Bankdrücken", 3, warmup = 2), ex("Zaubertrick", 1)), workout(12, ex("Plank", 2)), workout(20, ex("Kniebeuge", 4))))
        val week = Muscles.map(w, today, 7)
        assertEquals(3.0, week.sets[Muscles.Group.CHEST]!!, 0.0)
        assertEquals(1.5, week.sets[Muscles.Group.ARMS]!!, 0.0)
        assertEquals(listOf("Zaubertrick"), week.unknown)
        assertEquals(Muscles.Group.LEGS to 20, week.missing)
        assertEquals(4.0, Muscles.map(w, today, 28).sets[Muscles.Group.LEGS]!!, 0.0)
        assertNull(Muscles.map(null, today, 7).sinceLast)
        val tagged = JSONObject().put("title", "Irgendwas").put("muscle_group", "lats").put("secondary_muscle_groups", JSONArray(listOf("biceps")))
        assertEquals(Muscles.Target(setOf(Muscles.Group.BACK), setOf(Muscles.Group.ARMS)), Muscles.of(tagged))
    }

    private fun session(day: Long, sport: String, min: Int, status: String = "planned") =
        JSONObject().put("date", today.plusDays(day).toString()).put("sport", sport).put("title", sport).put("targetDurationMin", min).put("status", status)

    @Test fun einkaufsliste() {
        val plan = listOf(session(0, "Ride", 180), session(1, "Run", 75), session(2, "Ride", 89), session(7, "Ride", 200), session(1, "Ride", 200, "completed"), session(1, "Strength", 120))
        val none = Shopping.build(plan, today, emptyList(), listOf("Banane", "banane"), listOf("Kaffee"))
        assertEquals(2, none.sessions.size)
        assertEquals("fuel:carb", none.fuel.first().id)
        assertEquals("${225 + 60} g".let { none.carbs }, none.carbs)
        assertEquals(listOf("Banane", "Kaffee"), none.kitchen.map { it.title })
        val gel = Shopping.build(plan, today, listOf(Fueling.Product("Testgel", 25.0, null)), emptyList(), emptyList())
        assertEquals("Testgel", gel.fuel.first().title)
        assertTrue(Shopping.build(emptyList(), today, emptyList(), emptyList(), emptyList()).items.isEmpty())
        val done = Shopping.doneJson(setOf("fuel:carb"), today)
        assertEquals(setOf("fuel:carb"), Shopping.done(done, today.plusDays(4)))
        assertTrue(Shopping.done(done, today.plusDays(5)).isEmpty())
        assertEquals(listOf("Kaffee"), Shopping.add(listOf("Kaffee"), " kaffee "))
        assertTrue("Kaffee" !in Shopping.text(none, setOf("own:kaffee")))
    }

    private val roll = Nutrition.Favorite("Brötchen mit Käse", 260.0, 11.0, 30.0, 10.0)
    private val apple = Nutrition.Favorite("Apfel", 80.0, 0.0, 19.0, 0.0)
    private val oats = Nutrition.Favorite("Haferflocken mit Banane und Honig", 500.0, 15.0, 80.0, 10.0)
    private fun parse(s: String, at: Int = 8) = Spoken.parse(s, listOf(roll, apple, oats), today, LocalTime.of(at, 0), 1)

    @Test fun gesprochenes() {
        val r = parse("Zwei Brötchen mit Käse, ein Apfel, und das rechte Knie zwickt ein bisschen.")
        assertEquals("breakfast", r.meal)
        assertEquals(listOf(2.0, 1.0), r.foods.map { it.count })
        assertEquals(520.0, r.foods[0].total!!.kcal, 0.0)
        val n = r.notes.single()
        assertEquals("Knie" to "R", n.area to n.side); assertEquals(2, n.severity)
        val d = parse("Zum Mittag Nudeln und ein Glas Wasser, 500 ml Wasser")
        assertEquals("lunch", d.meal)
        assertEquals(listOf(200, 500), d.drinks.map { it.ml })
        assertNull(d.foods.single().known); assertEquals("Nudeln", d.foods.single().name)
        assertEquals(oats, parse("Haferflocken mit Banane und Honig").foods.single().known)
        assertEquals(setOf("Knie", "Wade"), parse("Knie und Wade tun weh").notes.map { it.area }.toSet())
        assertEquals(Notes.Kind.ILL, parse("ich bin erkältet").notes.single().kind)
        assertEquals(Notes.Kind.TIRED, parse("sehr müde").notes.single().kind)
        assertTrue(parse("keine Schmerzen").empty)
        assertTrue(parse("").empty)
        assertNull(parse("200 g Reis").foods.single().known)
    }

    @Test fun merken() {
        var m = Starred.Mark("2026-12-14", "Runde", sport = "ride", km = 40.0)
        assertTrue(m.blank)
        repeat(30) { m = Starred.addTag(m, "Tag $it") }
        assertEquals(Starred.MAX_TAGS, m.tags.size)
        assertEquals(24, Starred.addTag(Starred.Mark("d", "n"), "x".repeat(50)).tags.single().length)
        assertEquals(500, Starred.note(m, "y".repeat(900)).note.length)
        val saved = Starred.load(Starred.save(Starred.put(emptyMap(), m)))
        assertEquals(m, saved.values.single())
        assertTrue(Starred.put(saved, m.copy(tags = emptyList())).isEmpty())
        assertTrue(Starred.load("kaputt").isEmpty())
        assertTrue(Starred.filter(saved.values, "★").isEmpty())
    }

    @Test fun mitteilungen() {
        val h = 3600_000L; val zone = ZoneId.of("UTC")
        val now = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        fun e(t: String, at: Long) = Inbox.Entry(t, "x", "hints", at)
        var l = Inbox.add(emptyList(), e("a", now - 31 * 24 * h), now - 31 * 24 * h)
        l = Inbox.add(l, e("b", now)); assertEquals(listOf("b"), l.map { it.title })
        assertEquals(1, Inbox.add(l, e("b", now + h / 2)).size)
        assertEquals(2, Inbox.add(l, e("b", now + 2 * h)).size)
        repeat(80) { l = Inbox.add(l, e("n$it", now + it)) }
        assertEquals(60, l.size)
        assertEquals(l, Inbox.load(Inbox.json(l)))
        assertEquals(listOf(0, 1, 2, 3), listOf(0L, 1L, 2L, 3L).map { Inbox.group(now - it * 24 * h, today, zone) })
    }
}
