package com.doraemon.toolbox.ui.attendance

import com.doraemon.toolbox.data.model.AttendanceStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * Monday-first calendar cells for a month, padded with nulls so the result is
 * always a whole number of weeks. Mirrors the backend defaults: Monday–Friday
 * are home-office days, Saturday/Sunday are holidays.
 */
fun buildMonthCells(month: YearMonth): List<LocalDate?> {
    val cells = ArrayList<LocalDate?>(42)
    val leading = month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
    repeat(leading) { cells.add(null) }
    for (day in 1..month.lengthOfMonth()) {
        cells.add(month.atDay(day))
    }
    while (cells.size % 7 != 0) {
        cells.add(null)
    }
    return cells
}

fun defaultStatus(date: LocalDate): String =
    if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) {
        AttendanceStatus.HOLIDAY
    } else {
        AttendanceStatus.HOME
    }

fun weekdayLabel(date: LocalDate): String = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}