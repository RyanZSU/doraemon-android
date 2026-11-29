package com.doraemon.toolbox.data.checkin

import java.time.LocalDate

data class KidSummary(
    val id: String,
    val name: String,
    val avatar: String,
    val color: String,
    val isActive: Boolean,
    val balance: Int,
    val todayDone: Int,
    val todayTotal: Int,
)

data class CheckinSummary(
    val balance: Int,
    val totalEarned: Int,
    val totalSpent: Int,
    val todayEarned: Int,
    val todayDone: Int,
    val todayTotal: Int,
    val progressPercent: Int,
    val streakDays: Int,
    val totalCheckins: Int,
    val redeemedMinutes: Int,
    val todayRedeemedMinutes: Int,
)

data class TodayTask(
    val id: String,
    val title: String,
    val emoji: String,
    val points: Int,
    val done: Boolean,
    val checkinId: String? = null,
    val createdAt: Long? = null,
)

data class CheckinHistory(
    val checkins: List<CheckinRecord> = emptyList(),
    val ledger: List<LedgerEntry> = emptyList(),
    val redemptions: List<Redemption> = emptyList(),
)

data class CheckinDashboard(
    val kid: CheckinKid,
    val kids: List<KidSummary>,
    val summary: CheckinSummary,
    val todayTasks: List<TodayTask>,
    /** Every task of the active kid, enabled or not, for the management tab. */
    val tasks: List<CheckinTask>,
    val settings: CheckinSettings,
    val history: CheckinHistory,
    val today: LocalDate,
)

/** A mutation returns the refreshed dashboard plus an optional toast message. */
data class CheckinActionResult(
    val dashboard: CheckinDashboard,
    val message: String? = null,
)

/** Local writes always succeed first; this only describes the cloud backup. */
sealed interface CheckinSyncStatus {
    data object Idle : CheckinSyncStatus
    data object Syncing : CheckinSyncStatus
    data class Synced(val at: Long) : CheckinSyncStatus
    data class Failed(val message: String) : CheckinSyncStatus
}