package ru.romas.nothingschedule

import org.junit.Assert.*
import org.junit.Test

class TeacherProfileTest {
    @Test fun profileKeysDoNotCollide() {
        val student = StudyGroup("12","ИСС-62","","","")
        val staff = StudyGroup("teacher:12","Иванов И.И.","teacher","","")
        assertTrue(staff.isTeacher)
        assertFalse(student.isTeacher)
        assertNotEquals(student.key(), staff.key())
    }
    @Test fun distinguishSimultaneousGroups() {
        fun lesson(groups: String) = Schedule.Lesson(1,1,"08:30","10:05","Физика","Иванов И.И.","208","",groups)
        assertEquals("Каб. 208 · ИСС-62",lesson("ИСС-62").meta())
        assertEquals("Каб. 208 · Иванов И.И.",lesson("").meta())
        assertNotEquals(lesson("ИСС-62").signature(),lesson("ИСС-61").signature())
    }
}
