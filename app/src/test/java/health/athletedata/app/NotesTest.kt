package health.athletedata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotesTest {
    @Before fun de() { I18n.lang = "de" }
    private val today = LocalDate.parse("2026-11-29")
    private fun n(id: String, date: String, kind: Notes.Kind, area: String?, sev: Int, text: String = "") = Notes.Note(id, date, kind, area, sev, text)

    @Test fun issuesAndTrend() {
        val list = listOf(
            n("1", "2026-11-20", Notes.Kind.PAIN, "Achillessehne", 3, "zwickt beim Antritt"),
            n("2", "2026-11-25", Notes.Kind.PAIN, "Achillessehne", 2),
            n("3", "2026-11-10", Notes.Kind.ILL, null, 3),
            n("4", "2026-11-12", Notes.Kind.ILL, null, 0),
            n("5", "2026-10-01", Notes.Kind.PAIN, "Knie", 2),
        )
        val issues = Notes.issues(list, today)
        assertEquals(listOf("PAIN:Achillessehne"), issues.map { it.topic })     // krank ist vorbei, Knie zu alt
        assertEquals(-1, issues[0].trend)
        assertEquals("2026-11-20", issues[0].since)
    }

    @Test fun coachingNote() {
        val a = Notes.coachingArgs(n("2", "2026-11-25", Notes.Kind.PAIN, "Achillessehne", 2, "besser, nur morgens steif"),
            n("1", "2026-11-20", Notes.Kind.PAIN, "Achillessehne", 3))
        assertEquals("concern", a.getString("category"))
        assertEquals("athlete_report", a.getString("evidence_type"))
        assertEquals("besser, nur morgens steif", a.getString("evidence_reference"))
        assertTrue(a.getString("content").contains("Achillessehne – Stärke 2/5 (vorher 3/5 am 2026-11-20)"))
    }

    @Test fun roundTrip() {
        val x = n("9", "2026-11-29", Notes.Kind.TIRED, null, 3, "schwere Beine")
        assertEquals(x, Notes.Note.fromJson(x.toJson()))
    }

    @Test fun dedupeKeepsLastPerTopicAndDay() {
        val list = listOf(
            n("1764990000001", "2026-12-06", Notes.Kind.ILL, null, 0),
            n("1764990000009", "2026-12-06", Notes.Kind.ILL, null, 2, "letzter"),
            n("1764990000005", "2026-12-06", Notes.Kind.ILL, null, 0),
            n("1764900000000", "2026-12-05", Notes.Kind.ILL, null, 3),
            n("1764990000002", "2026-12-06", Notes.Kind.PAIN, "Wade", 2),
        )
        val d = Notes.dedupe(list)
        assertEquals(3, d.size)
        assertEquals("letzter", d.first { it.kind == Notes.Kind.ILL && it.date == "2026-12-06" }.text)
        val p = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("notes_test", 0)
        Notes.save(p, list)
        assertEquals(3, Notes.load(p).size)
    }

    @Test fun upsertReplacesSameDayAndDetectsChange() {
        val old = n("100", "2026-11-29", Notes.Kind.ILL, null, 2, "Halskratzen")
        val before = n("50", "2026-11-28", Notes.Kind.ILL, null, 3)
        val same = n("200", "2026-11-29", Notes.Kind.ILL, null, 2, " Halskratzen ")
        val (list, replaced) = Notes.upsert(listOf(old, before), same)
        assertEquals(old, replaced)
        assertEquals(listOf("200", "50"), list.map { it.id })
        assertTrue(!Notes.changed(replaced, same))
        assertTrue(Notes.changed(replaced, same.copy(severity = 1)))
        assertTrue(Notes.changed(replaced, same.copy(text = "Fieber")))
        assertTrue(Notes.changed(null, same))
        assertEquals(before, Notes.previous(list, same))
    }

    @Test fun resolvedRangeBarsAndWords() {
        val list = listOf(
            n("1", "2026-11-27", Notes.Kind.ILL, null, 3),
            n("2", "2026-11-28", Notes.Kind.ILL, null, 2),
            n("3", "2026-11-29", Notes.Kind.ILL, null, 0),
        )
        val i = Notes.issues(list, today).single()
        assertTrue(i.resolved)
        assertEquals(3, i.days)
        assertEquals(listOf(3, 2, 0), i.recent().map { it.severity })
        assertTrue(Notes.issues(list, today.plusDays(1)).isEmpty())
        assertEquals(listOf("leicht", "leicht", "mittel", "stark", "stark"), (1..5).map { Notes.sevWord(it) })
    }
}
