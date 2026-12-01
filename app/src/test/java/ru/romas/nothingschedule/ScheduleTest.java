package ru.romas.nothingschedule;

import static org.junit.Assert.*;

import org.junit.Test;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

public class ScheduleTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);

    private Schedule.Lesson lesson(int day, int number, String start, String end, String subject) {
        return new Schedule.Lesson(day, number, start, end, subject, "", "", "");
    }

    private Schedule.Day day(List<Schedule.Lesson> lessons, int offset, int hour, int minute) {
        LocalDate date = MONDAY.plusDays(offset);
        ZonedDateTime now = date.atTime(hour, minute).atZone(Schedule.ZONE);
        return new Schedule.Day(new Schedule.Week(MONDAY, lessons, now.toInstant().toEpochMilli()), date, now);
    }

    @Test public void parallelLessonsAreCurrentAndCountAsOneSlot() {
        var a = lesson(1, 0, "10:15", "10:55", "Классный час");
        var b = lesson(1, 2, "10:25", "12:00", "Подгруппа 1");
        var c = lesson(1, 2, "10:25", "12:00", "Подгруппа 2");
        var d = lesson(1, 3, "12:40", "14:15", "Биология");
        var day = day(List.of(a, b, c, d), 0, 10, 30);
        assertEquals(List.of(a, b, c), day.current);
        assertEquals(List.of(d), day.next);
        assertEquals(3, day.remaining);
        assertEquals(40, day.breakBefore(d));
        assertEquals("14:15", day.endTime());
        assertEquals(37, day.progress());
    }

    @Test public void exactEndAndStartBoundaries() {
        var a = lesson(1, 1, "08:30", "10:05", "Первое");
        var b = lesson(1, 2, "10:05", "12:00", "Второе");
        var day = day(List.of(a, b), 0, 10, 5);
        assertTrue(day.past(a));
        assertEquals(List.of(b), day.current);
        assertEquals(1, day.remaining);
    }

    @Test public void invalidTimesNeverBecomeCurrentOrNext() {
        var a = lesson(1, 1, "24:00", "25:00", "Ошибочное время");
        var b = lesson(1, 2, "8:30", "10:05", "Нормальное время");
        var c = lesson(1, 3, "08:45", "08:40", "Обратный интервал");
        var day = day(List.of(a, b, c), 0, 8, 29);
        assertEquals(1, day.remaining);
        assertEquals(List.of(b), day.next);
        assertEquals(3, day.lessons.size());
        assertEquals("08:30–10:05", b.timeRange());
    }

    @Test public void missingTimesStayUnknown() {
        assertEquals("Время не указано", lesson(1, 0, "", "", "Классный час").timeRange());
        assertEquals("09:00–09:40", lesson(1, 0, "09:00", "09:40", "Классный час").timeRange());
        assertEquals("Время не указано", lesson(2, 0, "", "", "Классный час").timeRange());
    }

    @Test public void sundayUsesTheDatedFollowingWeek() {
        var sunday = MONDAY.plusDays(6);
        var monday = MONDAY.plusWeeks(1);
        var first = lesson(1, 1, "09:00", "10:00", "Следующая неделя");
        var day = new Schedule.Day(new Schedule.Week(MONDAY, List.of(), 0), sunday,
                sunday.atTime(12, 0).atZone(Schedule.ZONE), new Schedule.Week(monday, List.of(first), 0));
        assertEquals(first, day.upcoming());
        assertEquals(monday, day.dateOf(first));
        assertTrue(day.lessons.isEmpty());
    }

    @Test public void futureStudyDayUsesItsOwnFirstLesson() {
        var mondayLesson = lesson(1, 1, "08:30", "10:05", "Информатика");
        var tuesdayFirst = lesson(2, 1, "08:30", "10:05", "Физика");
        var tuesdaySecond = lesson(2, 2, "10:25", "12:00", "География");
        var week = new Schedule.Week(MONDAY, List.of(mondayLesson, tuesdayFirst, tuesdaySecond), 0);
        var now = MONDAY.atTime(16, 30).atZone(Schedule.ZONE);

        var today = new Schedule.Day(week, MONDAY, now);
        assertTrue(today.finished());
        assertEquals(tuesdayFirst, today.upcoming());

        var nextDay = new Schedule.Day(week, MONDAY.plusDays(1), now);
        assertEquals(tuesdayFirst, nextDay.primary());
        assertEquals(List.of(tuesdayFirst), nextDay.next);
        assertEquals(tuesdaySecond, nextDay.following());
        assertEquals("Следующая пара", nextDay.status());
    }

    @Test public void emptyWeekAndEndOfDayAreKnownWithoutInventingNextWeek() {
        var a = lesson(6, 1, "08:30", "10:05", "Урок");
        var saturday = day(List.of(a), 5, 12, 0);
        assertTrue(saturday.finished());
        assertNull(saturday.upcoming());
        var sunday = day(List.of(a), 6, 12, 0);
        assertTrue(sunday.available());
        assertTrue(sunday.lessons.isEmpty());
        assertFalse(day(List.of(a), 7, 12, 0).available());
    }
}
