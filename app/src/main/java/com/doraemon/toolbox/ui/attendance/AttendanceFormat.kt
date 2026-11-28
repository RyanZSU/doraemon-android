package com.doraemon.toolbox.ui.attendance

import java.util.Locale
import kotlin.math.floor

fun formatPercent(ratio: Double?): String =
    ratio?.let { String.format(Locale.US, "%.1f%%", it * 100) } ?: "—"

/** Drops the decimal part for whole numbers (21 instead of 21.0). */
fun formatDays(value: Double): String =
    if (value == floor(value)) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }