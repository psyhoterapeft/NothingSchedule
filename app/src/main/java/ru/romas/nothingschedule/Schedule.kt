package ru.romas.nothingschedule

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Collections
import java.util.Locale

object Schedule {
    @JvmField val ZONE = ZoneId.of("Europe/Moscow")
    @JvmField val RU = Locale("ru", "RU")
    @JvmField val DATE = DateTimeFormatter.ofPattern("d MMMM", RU)
    @JvmField val WEEKDAY = DateTimeFormatter.ofPattern("EEEE", RU)
    @JvmField val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    @JvmField val SHORT_DAYS = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    @JvmStatic fun now(): ZonedDateTime = ZonedDateTime.now(ZONE)
    @JvmStatic fun monday(date: LocalDate): LocalDate = date.minusDays(date.dayOfWeek.value - 1L)
    @JvmStatic fun at(date: LocalDate, minutes: Int): ZonedDateTime = date.atStartOfDay(ZONE).plusMinutes(minutes.toLong())
    @JvmStatic fun capital(text: String): String = if (text.isEmpty()) text else text.substring(0, 1).uppercase(RU) + text.substring(1)
    @JvmStatic fun duration(minutes: Long): String = when {
        minutes < 60 -> "$minutes мин"
        minutes < 1440 -> "${minutes / 60} ч" + if (minutes % 60 == 0L) "" else " ${minutes % 60} мин"
        else -> "${minutes / 1440} д ${minutes % 1440 / 60} ч"
    }
    @JvmStatic fun formatTime(minutes: Int): String = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    enum class PhaseKind(val minutes: Int, val label: String, val countdownPrefix: String) {
        FIRST(45, "1-й урок", "До перемены "),
        BREAK(5, "Перемена", "До 2-го урока "),
        SECOND(45, "2-й урок", "До конца "),
    }

    data class Phase(val kind: PhaseKind, val start: Int, val end: Int) {
        fun timeRange() = formatTime(start) + "–" + formatTime(end)
    }

    // Identity equality is intentional: a lesson belongs to a particular dated week.
    class Lesson(
        @JvmField val day: Int, @JvmField val number: Int, start: String, end: String,
        @JvmField val subject: String, @JvmField val teacher: String,
        @JvmField val room: String, @JvmField val type: String
    ) {
        @JvmField val start = parseTime(start)
        @JvmField val end = parseTime(end)
        private fun parseTime(value: String): Int {
            if (!value.matches(Regex("[0-9]{1,2}:[0-9]{2}"))) return -1
            val h = value.substringBefore(':').toInt()
            val m = value.substringAfter(':').toInt()
            return if (h < 24 && m < 60) h * 60 + m else -1
        }
        val phases: List<Phase> = if (timed() && this.end - this.start == PhaseKind.entries.sumOf { it.minutes }) {
            var boundary = this.start
            PhaseKind.entries.map { kind ->
                Phase(kind, boundary, boundary + kind.minutes).also { boundary = it.end }
            }
        } else emptyList()

        fun timed(): Boolean = start >= 0 && end > start
        fun startTime(): String = if (start < 0) "—" else formatTime(start)
        fun timeRange(): String = if (start < 0 && end < 0) "Время не указано" else startTime() + "–" + if (end < 0) "—" else formatTime(end)
        fun meta(): String = if (room.isEmpty()) teacher else "Каб. $room" + if (teacher.isEmpty()) "" else " · $teacher"
        fun signature(): String = "$day|$number|$start|$end|$subject|$teacher|$room|$type"
    }

    class Week(@JvmField val monday: LocalDate, lessons: List<Lesson>, @JvmField val updatedAt: Long) {
        @JvmField val lessons: List<Lesson> = Collections.unmodifiableList(lessons.sortedWith(
            compareBy<Lesson>({ it.day }, { if (it.start < 0) Int.MAX_VALUE else it.start }, { it.number }, { it.subject }, { it.teacher }, { it.room })
        ))
        fun on(date: LocalDate): List<Lesson> =
            if (date.isBefore(monday) || date.isAfter(monday.plusDays(6))) emptyList()
            else lessons.filter { it.day == date.dayOfWeek.value }
        fun sameAs(other: Week?): Boolean =
            other != null && lessons.size == other.lessons.size && lessons.indices.all { lessons[it].signature() == other.lessons[it].signature() }
    }

    class Day @JvmOverloads constructor(
        @JvmField val week: Week?, @JvmField val date: LocalDate, @JvmField val now: ZonedDateTime,
        private val followingWeek: Week? = null
    ) {
        @JvmField val lessons: List<Lesson> = week?.on(date) ?: emptyList()
        @JvmField val current: MutableList<Lesson> = ArrayList()
        @JvmField val next: MutableList<Lesson> = ArrayList()
        @JvmField val remaining: Int
        private val minute = now.hour * 60 + now.minute
        private val end: Int
        init {
            var latest = -1
            val slots = HashSet<Int>()
            for (lesson in lessons) {
                if (!lesson.timed()) continue
                latest = maxOf(latest, lesson.end)
                if (!past(lesson)) slots.add(lesson.start)
                when {
                    date == now.toLocalDate() -> {
                        if (lesson.start <= minute && minute < lesson.end) current.add(lesson)
                        if (lesson.start > minute && (next.isEmpty() || lesson.start == next[0].start)) next.add(lesson)
                    }
                    date.isAfter(now.toLocalDate()) -> {
                        // A widget can display the next study day after today's classes end.
                        // Treat its earliest time slot as the next lesson for that dated day.
                        if (next.isEmpty() || lesson.start == next[0].start) next.add(lesson)
                    }
                }
            }
            remaining = slots.size
            end = latest
        }
        fun available(): Boolean = week != null && monday(date) == week.monday
        fun past(lesson: Lesson): Boolean = date.isBefore(now.toLocalDate()) ||
            (date == now.toLocalDate() && lesson.timed() && lesson.end <= minute)
        fun finished(): Boolean = date == now.toLocalDate() && lessons.isNotEmpty() && end >= 0 &&
            lessons.all { it.timed() } && end <= minute
        fun primary(): Lesson? = current.firstOrNull() ?: next.firstOrNull()
        fun upcoming(): Lesson? {
            val source = week ?: return null
            return next.firstOrNull() ?: source.lessons.firstOrNull { it.day > date.dayOfWeek.value && it.timed() } ?: firstFollowingWeek()
        }
        private fun firstFollowingWeek(): Lesson? = followingWeek?.lessons?.firstOrNull { it.timed() }
        fun dateOf(lesson: Lesson): LocalDate {
            val source = if (followingWeek != null && followingWeek.lessons.contains(lesson)) followingWeek else requireNotNull(week)
            return source.monday.plusDays(lesson.day - 1L)
        }
        fun following(): Lesson? {
            val primary = primary()
            if (primary == null || current.isNotEmpty()) return upcoming()
            return lessons.firstOrNull { it.timed() && it.start > primary.start }
                ?: week?.lessons?.firstOrNull { it.day > date.dayOfWeek.value && it.timed() }
                ?: firstFollowingWeek()
        }
        fun endTime(): String = if (end < 0) "—" else formatTime(end)
        fun breakBefore(lesson: Lesson): Int {
            if (!lesson.timed()) return 0
            var previousEnd = -1
            for (earlier in lessons) {
                if (earlier.start >= lesson.start) break
                if (earlier.timed()) previousEnd = maxOf(previousEnd, earlier.end)
            }
            return if (previousEnd < 0) 0 else maxOf(0, lesson.start - previousEnd)
        }
        fun currentPhase(lesson: Lesson? = current.firstOrNull()): Phase? =
            if (lesson != null && lesson in current) lesson.phases.firstOrNull { minute in it.start until it.end } else null

        fun countdownPrefix(): String =
            currentPhase()?.kind?.countdownPrefix ?: if (current.isEmpty()) "До начала " else "До конца "

        fun targetMillis(): Long {
            val lesson = primary() ?: return 0
            return at(date, if (current.isEmpty()) lesson.start else currentPhase(lesson)?.end ?: lesson.end).toInstant().toEpochMilli()
        }
        fun countdown(): String {
            val target = targetMillis()
            if (target == 0L) return ""
            val millis = target - now.toInstant().toEpochMilli()
            return countdownPrefix() + duration(maxOf(1L, (millis + 59999) / 60000))
        }
        fun progress(): Int {
            val lesson = current.firstOrNull() ?: return 0
            val phase = currentPhase(lesson)
            val start = phase?.start ?: lesson.start
            val end = phase?.end ?: lesson.end
            return (minute - start) * 100 / (end - start)
        }
        fun status(): String = when {
            current.isNotEmpty() -> currentPhase()?.kind?.label ?: "Идёт пара"
            next.isNotEmpty() -> "Следующая пара"
            finished() -> "Учебный день окончен"
            available() && lessons.isEmpty() -> "День без занятий"
            available() -> "Время пары не указано"
            else -> "Нет данных"
        }
    }
}
