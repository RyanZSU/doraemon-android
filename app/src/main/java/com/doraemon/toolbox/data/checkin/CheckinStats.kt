package com.doraemon.toolbox.data.checkin

import java.time.LocalDate

internal fun ledgerBalance(ledger: List<LedgerEntry>): Int =
    ledger.sumOf { it.amount }

/**
 * Counts consecutive days with at least one check-in, ending today. A streak
 * that ended yesterday still counts until the end of today, matching the mini
 * program (so the number does not drop to zero first thing in the morning).
 */
internal fun calculateStreak(checkins: List<CheckinRecord>, today: LocalDate): Int {
    if (checkins.isEmpty()) {
        return 0
    }
    val days = checkins
        .mapNotNull { record -> runCatching { LocalDate.parse(record.date) }.getOrNull() }
        .toSet()
    if (days.isEmpty()) {
        return 0
    }
    var cursor = if (today in days) today else today.minusDays(1)
    var streak = 0
    while (cursor in days && streak < MAX_STREAK_DAYS) {
        streak += 1
        cursor = cursor.minusDays(1)
    }
    return streak
}

private const val MAX_STREAK_DAYS = 366