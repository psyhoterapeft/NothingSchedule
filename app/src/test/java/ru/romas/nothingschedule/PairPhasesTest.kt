package ru.romas.nothingschedule

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PairPhasesTest {
    private val date = LocalDate.of(2026, 11, 30)
    private fun lesson(start: String, end: String) = Schedule.Lesson(1, 1, start, end, "Физика", "", "", "")

    @Test fun exactBoundariesChangePhaseWithoutSplittingThePair() {
        val lesson = lesson("08:30", "10:05")
        val week = Schedule.Week(date, listOf(lesson), 0)
        fun day(hour: Int, minute: Int) = Schedule.Day(week, date, date.atTime(hour, minute).atZone(Schedule.ZONE))

        val first = day(8, 30)
        val pause = day(9, 15)
        val second = day(9, 20)
        assertEquals(listOf("08:30–09:15", "09:15–09:20", "09:20–10:05"), lesson.phases.map { it.timeRange() })
        assertEquals(Schedule.PhaseKind.FIRST, first.currentPhase()?.kind)
        assertEquals("До перемены 45 мин", first.countdown())
        assertEquals(Schedule.PhaseKind.BREAK, pause.currentPhase()?.kind)
        assertEquals("До 2-го урока 5 мин", pause.countdown())
        assertEquals(1, pause.remaining)
        assertSame(lesson, pause.primary())
        assertEquals(Schedule.PhaseKind.SECOND, second.currentPhase()?.kind)
        assertEquals("До конца 45 мин", second.countdown())
        assertNull(day(10, 5).currentPhase())
        assertTrue(day(10, 5).finished())
    }

    @Test fun shortenedAndUnknownTimesHaveNoPhases() {
        assertTrue(lesson("08:30", "09:50").phases.isEmpty())
        assertTrue(lesson("08:30", "").phases.isEmpty())
        assertTrue(lesson("", "10:05").phases.isEmpty())
    }
}
