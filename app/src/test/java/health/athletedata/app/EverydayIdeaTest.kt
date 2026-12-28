package health.athletedata.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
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
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Wochen-Check, Kalendereinträge, Briefing und Export: Rechnungen mit erfundenen Daten. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EverydayIdeaTest {
    private val prefs get() = appPrefs(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>())
    @Before fun de() { I18n.lang = "de"; prefs.edit().clear().commit(); CalendarPlan.load(prefs) }
    @After fun clean() { prefs.edit().clear().commit(); CalendarPlan.load(prefs) }

    companion object {
        /** Sonntag vor der geprüften Woche. */
        val sunday: LocalDate = LocalDate.parse("2026-12-06"); val mon: LocalDate = sunday.plusDays(1); val zone: ZoneId = ZoneId.systemDefault()
        fun s(day: Int, sport: String, title: String, min: Int, hard: Boolean = false) = JSONObject().put("session_id", "$day$title").put("date", mon.plusDays(day.toLong()).toString()).put("sport", sport).put("title", title).put("targetDurationMin", min).put("status", "planned")
            .apply { if (hard) put("workoutBlocks", JSONObject().put("blocks", JSONArray().put(JSONObject().put("targetHrZone", 5)))) }
        fun e(day: Int, from: String, to: String, name: String, id: String = "x$day$from", mirror: Boolean = false): JSONObject { fun at(t: String) = JSONObject().put("dateTime", mon.plusDays(day.toLong()).atTime(LocalTime.parse(t)).atZone(zone).toOffsetDateTime().toString())
            return JSONObject().put("id", id).put("summary", name).put("start", at(from)).put("end", at(to)).put("planMirror", mirror) }
        fun cal(vararg e: JSONObject) = JSONObject().put("items", JSONArray(e.toList()))
        val work get() = (0..4).map { e(it, "08:00", "16:30", "Arbeit") }.toTypedArray()
        val week get() = listOf(s(0, "Run", "Lockerer Lauf", 45), s(1, "Ride", "Schwelle 3 × 10 min", 75, hard = true), s(2, "Swim", "Technik 2.000 m", 50), s(4, "Run", "Tempolauf", 50, hard = true), s(5, "Ride", "Lange Ausfahrt", 210), s(6, "Rest", "Ruhetag", 0))
    }
    private fun check(plan: List<JSONObject>, c: JSONObject?, pool: Map<Int, Pool.Day> = emptyMap()) = WeekCheck.range(sunday).let { (a, b) -> WeekCheck.check(plan, c, pool, a, b, sunday, 18 * 60) }

    // ---------- Wochen-Check ----------
    @Test fun abFreitagGehtEsUmDieNaechsteWoche() {
        assertEquals(mon to mon.plusDays(6), WeekCheck.range(sunday)); assertEquals(mon to mon.plusDays(6), WeekCheck.range(LocalDate.parse("2026-12-04"))); assertEquals(LocalDate.parse("2026-12-03") to sunday, WeekCheck.range(LocalDate.parse("2026-12-03")))
    }
    @Test fun allesPasst() {
        val r = check(week, cal(*work)); assertTrue(r.stuck.isEmpty() && r.moves.isEmpty()); assertEquals("Alles passt", WeekCheck.headline(r)); assertEquals(5, r.slots.size); assertEquals(430, r.minutes); assertEquals("nach der Arbeit", "17:00–17:45", r.slots[0].time); assertEquals(1, r.days[0].events)
        assertEquals("ohne Kalender zählt alles als frei", 0, check(week, null).stuck.size); assertFalse(check(week, null).calendar); assertEquals("Nichts geplant", WeekCheck.headline(check(emptyList(), null)))
    }
    @Test fun dienstreiseSchlaegtAnderenTagVor() {
        val r = check(week, cal(*work.filterIndexed { i, _ -> i != 1 }.toTypedArray(), e(1, "06:00", "21:00", "Dienstreise"))); assertEquals(listOf("Schwelle 3 × 10 min"), r.stuck.map { it.title }); assertEquals("Zwischen deinen Terminen ist keine Lücke von 75 min", r.stuck[0].why)
        val m = r.moves.single(); val hard = setOf(mon.plusDays(4), mon.plusDays(5)); assertTrue("nicht neben die nächste harte Einheit: ${m.to}", m.to !in hard && m.to != mon.plusDays(1) && m.to != mon.plusDays(3)); assertTrue(WeekCheck.line(m), WeekCheck.line(m).contains("Schwelle"))
        val a = WeekCheck.coachArgs(m); assertEquals("concern", a.getString("category")); assertTrue(a.getString("content").contains("2026-12-08") && a.getString("content").contains(m.to.toString()))
    }
    @Test fun badZeitenFuehrenZumTausch() {
        val pool = mapOf(1 to Pool.Day(true, "17:00-20:00"), 2 to Pool.Day(false, ""), 3 to Pool.Day(false, "")); val r = check(listOf(s(0, "Run", "Lockerer Lauf", 45), s(2, "Swim", "Technik 2.000 m", 50)), cal(*work), pool)
        assertEquals("An dem Tag kannst du laut deinen Bad-Zeiten nicht schwimmen", r.stuck.single().why); val m = r.moves.single(); assertEquals("nur montags ist das Bad offen", mon, m.to)
    }
    @Test fun ohneAuswegKeinVorschlag() {
        val r = check(listOf(s(0, "Run", "Lauf", 60)), cal(*(0..6).map { e(it, "05:00", "22:00", "Umzug") }.toTypedArray())); assertEquals(1, r.stuck.size); assertTrue(r.moves.isEmpty()); assertEquals("Eine Einheit findet keinen Platz", WeekCheck.headline(r))
        val m = health.athletedata.app.notify.NotificationPlanner.weekCheck(r)!!; assertEquals("Neue Woche: eine Einheit findet keinen Platz", m.title); assertEquals("weekcheck", m.open); assertTrue(m.text, m.text.contains("Mo: Lauf.")); assertNull(health.athletedata.app.notify.NotificationPlanner.weekCheck(check(emptyList(), null)))
    }

    // ---------- Kalender ----------
    @Test fun terminAnlegenUndWiederfinden() {
        val x = s(0, "Run", "Lockerer Lauf", 45); val a = CalendarPlan.args(x, 17 * 60 + 30, zone = ZoneId.of("Europe/Berlin")); assertEquals("2026-12-07T17:30:00+01:00", a.getString("start_time")); assertEquals("2026-12-07T18:15:00+01:00", a.getString("end_time")); assertEquals("opaque", a.getString("transparency")); assertFalse(a.has("account_email"))
        assertEquals("abc123", CalendarPlan.id(JSONObject().put("id", "abc123"))); assertEquals("abc123", CalendarPlan.id(JSONObject().put("event", JSONObject().put("id", "abc123")))); assertEquals("abc123", CalendarPlan.id(JSONObject().put("text", "Created event (id: abc123)"))); assertNull(CalendarPlan.id(JSONObject().put("status", "ok")))
        val at = mon.atTime(17, 30); assertEquals("neu", CalendarPlan.find(cal(e(0, "17:30", "18:15", "Lockerer Lauf", "neu")), "Lockerer Lauf", at)); assertNull(CalendarPlan.find(cal(), "Lockerer Lauf", at))
        val line = JSONObject().put("items", JSONArray().put("2026-12-07 17:30+01:00-18:15+01:00 Lockerer Lauf (45 min) calendar[0] id:kurz99 flags[0]")).put("flags", JSONArray().put("")); assertEquals("kompakte Textform", "kurz99", CalendarPlan.find(line, "Lockerer Lauf", at, ZoneId.of("Europe/Berlin")))
        val two = JSONObject().put("accounts", JSONArray().put(JSONObject().put("account_email", "a@example.org").put("result", cal(e(0, "09:00", "10:00", "Arzt")))).put(JSONObject().put("account_email", "b@example.org").put("planAccount", true).put("result", cal(e(0, "08:00", "09:00", "Bus")))))
        assertEquals("b@example.org", CalendarPlan.account(two)); assertEquals(listOf("Bus", "Arzt"), DayCheck.events(two, mon).map { it.title })
    }
    @Test fun eigenerEintragIstKeinFremderTermin() {
        val x = s(0, "Run", "Lockerer Lauf", 45); CalendarPlan.put(prefs, CalendarPlan.Entry(CalendarPlan.key(x), "neu", "Lockerer Lauf", mon.atTime(18, 0), 45), sunday); CalendarPlan.load(prefs); assertNotNull(CalendarPlan.of(x))
        val c = cal(*work, e(0, "18:00", "18:45", "Lockerer Lauf", "neu")); assertTrue(DayCheck.events(c, mon).last().plan); val r = check(listOf(x), c); assertEquals("18:00–18:45", r.slots[0].time); assertTrue(r.slots[0].entered); assertEquals("nur die Arbeit zählt", 1, r.days[0].events)
        assertTrue(Backup.summary(Backup.export(prefs))!!.contains("Eingetragene Kalendertermine")); CalendarPlan.put(prefs, CalendarPlan.Entry("alt", "a", "Alt", LocalDateTime.parse("2026-09-01T10:00"), 30), sunday); assertEquals("Altes fällt weg", 1, CalendarPlan.entries.value.size)
        CalendarPlan.remove(prefs, CalendarPlan.key(x)); assertTrue(CalendarPlan.entries.value.isEmpty()); assertTrue(CalendarPlan.parse("kaputt").isEmpty() && CalendarPlan.parse("[{\"key\":\"a\"}]").isEmpty())
    }

    @Test fun vonAthletedataEingetragenZaehltAlsEingetragen() {
        val x = s(0, "Run", "Lockerer Lauf", 45); val c = cal(e(0, "18:00", "18:45", "Lockerer Lauf (45 min)", mirror = true), e(1, "18:00", "19:00", "Lockerer Lauf", mirror = true)); assertEquals(LocalTime.of(18, 0), CalendarPlan.mirrored(c, x)); assertTrue(check(listOf(x), c).slots.single().entered)
        assertNull("anderer Tag", CalendarPlan.mirrored(cal(e(1, "18:00", "19:00", "Lockerer Lauf", mirror = true)), x)); assertNull("fremder Termin", CalendarPlan.mirrored(cal(e(0, "18:00", "19:00", "Lockerer Lauf")), x)); assertFalse(check(listOf(x), cal()).slots.single().entered)
    }
    @Test fun verwaisteTermine() {
        val a = CalendarPlan.Entry(CalendarPlan.key(week[0]), "1", "Lockerer Lauf", mon.atTime(17, 0), 45); val b = CalendarPlan.Entry("${mon.plusDays(3)}|Tempolauf", "2", "Tempolauf", mon.plusDays(3).atTime(17, 0), 50); val past = CalendarPlan.Entry("x", "3", "Alt", sunday.minusDays(1).atTime(9, 0), 30); val far = CalendarPlan.Entry("y", "4", "Fern", sunday.plusDays(20).atTime(9, 0), 30)
        assertEquals("Freitag statt Donnerstag", listOf("2"), CalendarPlan.orphans(listOf(a, b, past, far), week, sunday, sunday.plusDays(13)).map { it.id }); assertTrue("ohne geladenen Plan nichts vorschlagen", CalendarPlan.orphans(listOf(a, b), emptyList(), sunday, sunday.plusDays(13)).isEmpty())
    }

    // ---------- Briefing ----------
    private fun ready(score: Int, call: String) = JSONObject().put("as_of", mon.toString()).put("readiness_score", score).put("readiness_call", JSONObject().put("call", call)).put("context", JSONObject().put("sleep_debt_min", 80))
    @Test fun briefingInGesprochenenSaetzen() {
        val w = JSONObject().put("current", JSONObject().put("temperature_2m", -2.4).put("weather_code", 3)); val plan = JSONObject().put("sessions", JSONArray(week)); val c = cal(e(0, "09:30", "10:30", "Zahnarzt"))
        val l = Briefing.lines("Alex", ready(84, "train"), plan, c, w, emptyMap(), mon, LocalTime.of(7, 5)); println("BRIEFING " + l.joinToString(" "))
        assertEquals("Guten Morgen, Alex.", l[0]); assertEquals("Deine Bereitschaft liegt bei 84 Prozent. Du kannst wie geplant trainieren.", l[1]); assertEquals("Dir fehlen aus den letzten Tagen 1 Stunde 20 Minuten Schlaf.", l[2]); assertEquals("Heute steht an: Lockerer Lauf, 45 Minuten.", l[3]); assertEquals("Am besten passt es um 17 Uhr.", l[4])
        assertEquals("Dein nächster Termin: Zahnarzt um 9 Uhr 30.", l[5]); assertEquals("Draußen sind es minus 2 Grad, bewölkt, trocken.", l[6]); assertTrue("rund 30 Sekunden", l.joinToString(" ").split(" ").size in 35..85)
        val none = Briefing.lines(null, null, null, null, null, emptyMap(), mon, LocalTime.of(19, 0)); assertEquals(listOf("Guten Abend.", "Für heute gibt es noch keine Bereitschaft.", "Heute ist kein Training geplant."), none)
        I18n.lang = "en"; assertTrue(Briefing.lines("Alex", ready(40, "rest"), plan, c, w, emptyMap(), mon, LocalTime.of(7, 5)).joinToString(" ").contains("Your next appointment: Zahnarzt at 9:30 am."))
    }
    @Test fun abkuerzungenAusgeschrieben() {
        assertEquals("Schwelle 3 mal 10 Minuten", Briefing.spoken("Schwelle 3 × 10 min")); assertEquals("Technik, 2000 Meter", Briefing.spoken("Technik – 2.000 m")); assertEquals("Lauf 10 bis 12 Kilometer", Briefing.spoken("🏃 Lauf 10–12 km")); assertEquals("Rad 90 Minuten, Zone 2", Briefing.spoken("Rad 90 min (Z2)")); assertEquals("30 Kilometer pro Stunde", Briefing.spoken("30 km/h"))
        assertEquals("2 Stunden", Briefing.long(120)); assertEquals("1 Stunde 5 Minuten", Briefing.long(65)); I18n.lang = "en"; assertEquals("12 pm", Briefing.clock(720)); assertEquals("12:05 am", Briefing.clock(5))
    }

    // ---------- Export ----------
    @Test fun tabelleFuerExcel() {
        val l = listOf(Progress.Session("2026-12-01", "Lauf; schnell", 10.0, 50.5, "run"), Progress.Session("2026-12-03", "=1+1", 40.25, 90.0, "ride"), Progress.Session("2026-12-02", "Kraft \"A\"", null, 42.0, "strength"), Progress.Session("2026-11-30", "Yoga", null, null, "yoga")); val de = Export.csv(l, en = false)
        assertEquals("\uFEFFDatum;Sportart;Name;Dauer;Minuten;Kilometer;km/h\r\n2026-12-03;Rad;'=1+1;1:30:00;90,0;40,25;26,8\r\n2026-12-02;Kraft;\"Kraft \"\"A\"\"\";0:42:00;42,0;;\r\n2026-12-01;Laufen;\"Lauf; schnell\";0:50:30;50,5;10,00;11,9\r\n2026-11-30;Sonstiges;Yoga;;;;\r\n", de)
        assertTrue(Export.csv(l, en = true).contains("2026-12-03,Cycling,'=1+1,1:30:00,90.0,40.25,26.8")); assertEquals("atmeo-2026-12-01-lange-ausfahrt-muehle.gpx", Export.file("2026-12-01T00", "Lange Ausfahrt (Mühle)!", "gpx")); assertEquals("atmeo-2026-12-01-einheit.gpx", Export.file("2026-12-01", "🏃", "gpx"))
    }
    @Test fun gpxLaesstSichWiederEinlesen() {
        val lines = JSONArray((0 until 60).map { "t=${it * 5} ${200 + it}W hr${120 + it} cad88 alt${100 + it}.5m pos${"%.5f".format(java.util.Locale.ROOT, 50.0 + it * 0.0004)},8.20000" }).put("t=300 210W hr150"); val x = Export.gpx("Runde <A> & B", "Ride", 1795848600L, JSONObject().put("stream", JSONObject().put("samples", lines)))!!
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(x.byteInputStream()); assertEquals("ohne GPS kein Punkt", 60, doc.getElementsByTagName("trkpt").length); assertEquals("Runde <A> & B", doc.getElementsByTagName("name").item(0).textContent); assertEquals("cycling", doc.getElementsByTagName("type").item(0).textContent)
        assertEquals("2026-11-28T06:50:05Z", (doc.getElementsByTagName("trkpt").item(1) as org.w3c.dom.Element).getElementsByTagName("time").item(0).textContent); assertEquals("201", doc.getElementsByTagName("power").item(1).textContent); assertEquals("121", doc.getElementsByTagName("gpxtpx:hr").item(1).textContent)
        assertNull(Export.gpx("Rolle", "Ride", 0, JSONObject().put("stream", JSONObject().put("samples", JSONArray().put("t=0 200W"))))); assertNull(Export.gpx("x", null, null, null))
    }
}
