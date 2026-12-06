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
}
