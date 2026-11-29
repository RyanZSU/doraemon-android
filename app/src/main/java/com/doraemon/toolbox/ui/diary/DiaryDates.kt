package com.doraemon.toolbox.ui.diary

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Diary dates are stored as UTC midnight millis, matching the old app and the
 * Material3 DatePicker contract, so a timezone change cannot shift the day.
 */
fun todayStartMillis(): Long =
    LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private val DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy年M月d日")
private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

fun formatDiaryDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
        .format(DATE_FORMATTER)

fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
        .format(TIME_FORMATTER)

fun parseTags(text: String): List<String> =
    text.split(Regex("[,\\s]+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()