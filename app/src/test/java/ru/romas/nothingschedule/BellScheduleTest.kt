package ru.romas.nothingschedule

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class BellScheduleTest {
    private val monday = LocalDate.of(2026,11,30)

    @Test fun mondaySlotsUseOfficialBells() {
        val cases = listOf(
            Triple(1,"08:30" to "10:05","08:30" to "10:05"),
            Triple(0,"10:15" to "10:55","10:15" to "10:55"),
            Triple(2,"10:25" to "12:00","11:15" to "12:50"),
            Triple(3,"12:40" to "14:15","13:30" to "15:05"),
            Triple(4,"14:25" to "16:00","15:15" to "16:50"),
            Triple(5,"16:10" to "17:45","17:00" to "18:35"),
            Triple(6,"17:55" to "19:30","18:45" to "20:20")
        )
        for ((number,input,expected) in cases) {
            assertEquals(expected,BellSchedule.resolve(monday,number,input.first,input.second))
            assertEquals(input,BellSchedule.resolve(monday.plusDays(1),number,input.first,input.second))
            assertEquals(expected,BellSchedule.resolve(monday,number,expected.first,expected.second))
        }
    }

    @Test fun homeroomDoesNotOverlapLiterature() {
        val (start,end) = BellSchedule.resolve(monday,2,"10:25","12:00")
        val home = Schedule.Lesson(1,0,"10:15","10:55","Классный час","","","")
        val literature = Schedule.Lesson(1,2,start,end,"Литература","","","")
        val week = Schedule.Week(monday,listOf(home,literature),0)
        val day = Schedule.Day(week,monday,monday.atTime(10,30).atZone(Schedule.ZONE))
        assertEquals(listOf(home),day.current)
        assertEquals(listOf(literature),day.next)
        assertEquals(20,day.breakBefore(literature))
    }

    @Test fun explicitSpecialTimesAndOtherAcademicYearsStayUnchanged() {
        assertEquals("10:00" to "10:50",BellSchedule.resolve(monday,2,"10:00","10:50"))
        assertEquals("" to "",BellSchedule.resolve(monday,2,"",""))
        assertEquals("10:25" to "12:00",BellSchedule.resolve(LocalDate.of(2027,9,6),2,"10:25","12:00"))
    }
}