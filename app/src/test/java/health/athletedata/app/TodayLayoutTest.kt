package health.athletedata.app

import health.athletedata.app.TodayLayout.Card
import health.athletedata.app.ui.assign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Eigene Reihenfolge auf „Heute“ und die Verteilung auf zwei Spalten. */
class TodayLayoutTest {
    @Test fun roundTrip() {
        val l = TodayLayout.toggle(TodayLayout.move(TodayLayout.DEFAULT, 4, 0), Card.NOTES)
        assertEquals(l, TodayLayout.parse(TodayLayout.format(l)))
        assertEquals(Card.SESSIONS, l[0].card)
        assertFalse(l.first { it.card == Card.NOTES }.visible)
    }

    @Test fun defaultsAndJunk() {
        assertEquals(TodayLayout.DEFAULT, TodayLayout.parse(null))
        assertEquals(TodayLayout.DEFAULT, TodayLayout.parse(""))
        assertEquals(TodayLayout.DEFAULT, TodayLayout.parse("quatsch,,-,race,race"))
    }

    /** Neue Karten einer späteren Version erscheinen an ihrer üblichen Stelle, nicht am Ende. */
    @Test fun newCardsFollowTheirPredecessor() {
        val l = TodayLayout.parse("status,-nutrition,orbs,sessions,day,notes,milestones,zones")
        assertEquals(Card.entries.size, l.size)
        assertEquals(listOf(Card.WEEK, Card.RACE), l.take(2).map { it.card })
        assertEquals(l.indexOfFirst { it.card == Card.SESSIONS } + 1, l.indexOfFirst { it.card == Card.TOMORROW })
        assertEquals(l.indexOfFirst { it.card == Card.ORBS } + 1, l.indexOfFirst { it.card == Card.RECOVERY })
        assertFalse(l.first { it.card == Card.NUTRITION }.visible)
        assertTrue(l.first { it.card == Card.RACE }.visible)
    }

    @Test fun moveStaysInBounds() {
        assertEquals(TodayLayout.DEFAULT, TodayLayout.move(TodayLayout.DEFAULT, 0, -1))
        assertEquals(TodayLayout.DEFAULT, TodayLayout.move(TodayLayout.DEFAULT, 0, 99))
    }

    @Test fun columnsFillTheShorterSide() {
        assertEquals(listOf(0, 1, 1, 1, 0), assign(listOf(300, 100, 100, 100, 50), List(5) { false }, 10).toList())
        // Volle Breite gleicht beide Spalten an, danach geht es wieder links los
        assertEquals(listOf(0, 0, 0, 1), assign(listOf(300, 100, 100, 50), listOf(false, true, false, false), 10).toList())
        assertEquals(0, assign(listOf(0, 40), List(2) { false }, 10)[1])
    }
}
