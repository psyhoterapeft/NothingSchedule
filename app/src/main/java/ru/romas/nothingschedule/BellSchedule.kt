package ru.romas.nothingschedule

import java.time.LocalDate

/**
 * Official 2026/2027 bell schedule, approved 2026-08-27.
 * https://arcotel.ru/new_site/images/upload/studentam/raspisanie-i-grafiki/RaspisZv26-27.pdf
 * The website's shared time column uses ordinary weekday bells even on Monday.
 * Only convert exact ordinary slot ranges in this academic year; preserve
 * explicit alternative/shortened times and already-correct Monday ranges.
 */
internal object BellSchedule {
    private val first = LocalDate.of(2026,9,1)
    private val last = LocalDate.of(2027,8,31)
    private val monday = mapOf(
        2 to ("10:25" to "12:00") to ("11:15" to "12:50"),
        3 to ("12:40" to "14:15") to ("13:30" to "15:05"),
        4 to ("14:25" to "16:00") to ("15:15" to "16:50"),
        5 to ("16:10" to "17:45") to ("17:00" to "18:35"),
        6 to ("17:55" to "19:30") to ("18:45" to "20:20")
    )
    fun resolve(date: LocalDate, number: Int, start: String, end: String): Pair<String,String> {
        val original = start to end
        if (date.dayOfWeek.value != 1 || date < first || date > last) return original
        return monday[number to original] ?: original
    }
}