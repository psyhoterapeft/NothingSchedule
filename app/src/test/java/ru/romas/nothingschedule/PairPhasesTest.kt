package ru.romas.nothingschedule

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PairPhasesTest {
    private val date = LocalDate.of(2026, 11, 30)
    private fun lesson(start: String, end: String) = Schedule.Lesson(1, 1, start, end, "Физика", "", "", "")

    @Test fun standardPairHasThreeDetailIntervals() {
        val lesson = lesson("08:30", "10:05")
        assertEquals(listOf("08:30–09:15", "09:15–09:20", "09:20–10:05"), lesson.phases.map { it.timeRange() })
        assertEquals(listOf(Schedule.PhaseKind.FIRST, Schedule.PhaseKind.BREAK, Schedule.PhaseKind.SECOND),
            lesson.phases.map { it.kind })
    }

    @Test fun mainTimerStillCountsToTheEndOfThePair() {
        val lesson = lesson("08:30", "10:05")
        val week = Schedule.Week(date, listOf(lesson), 0)
        val day = Schedule.Day(week, date, date.atTime(9, 15).atZone(Schedule.ZONE))

        assertSame(lesson, day.primary())
        assertEquals(1, day.remaining)
        assertEquals("Идёт пара", day.status())
        assertEquals("До конца 50 мин", day.countdown())
    }

    @Test fun shortenedAndUnknownTimesHaveNoPhases() {
        assertTrue(lesson("08:30", "09:50").phases.isEmpty())
        assertTrue(lesson("08:30", "").phases.isEmpty())
        assertTrue(lesson("", "10:05").phases.isEmpty())
    }
}
