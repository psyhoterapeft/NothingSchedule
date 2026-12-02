package ru.romas.nothingschedule

import org.junit.Assert.assertEquals
import org.junit.Test

class SubjectNamesTest {
    @Test fun shortAndCompact() {
        val subject = "Защита информации в информационно-телекоммуникационных системах и сетях с использованием технических средств защиты. (2)"
        assertEquals("Защита информации: технические средства (2)", SubjectNames.display(subject))
        assertEquals("Тех. защита информации (2)", SubjectNames.display(subject, true))
        assertEquals("ОБЗР", SubjectNames.display("Основы безопасности и защиты Родины"))
        assertEquals("Телеком. системы и сети (1,2)", SubjectNames.display("Телекоммуникационные системы и сети (1,2)", true))
    }
    @Test fun untouchedNamesAndSuffixes() {
        assertEquals("Математика", SubjectNames.display("Математика", true))
        assertEquals("Неизвестный предмет (2)", SubjectNames.display("Неизвестный предмет (2)", true))
        assertEquals("Физкультура (1 / 2)", SubjectNames.display("ФИЗИЧЕСКАЯ  КУЛЬТУРА. (1 / 2)", true))
        assertEquals("Ин. язык (1) (2)", SubjectNames.display("Иностранный язык (1) (2)", true))
    }
    @Test fun originalRemainsInModel() {
        val name = "Основы безопасности и защиты Родины"
        val lesson = Schedule.Lesson(1,1,"08:30","10:05",name,"","","")
        assertEquals("ОБЗР", SubjectNames.display(lesson.subject))
        assertEquals(name, lesson.subject)
    }
}
