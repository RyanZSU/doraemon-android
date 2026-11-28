package com.doraemon.toolbox.data.model

import kotlinx.serialization.Serializable

/** Daily states shared with the backend. See `attendance.types.ts`. */
object AttendanceStatus {
    const val OFFICE = "office"
    const val HOME = "home"
    const val HOLIDAY = "holiday"
    const val LEAVE_FULL = "leave_full"
    const val LEAVE_HALF_OFFICE = "leave_half_office"
    const val LEAVE_HALF_HOME = "leave_half_home"
}

@Serializable
data class AttendanceDay(
    val date: String,
    val status: String,
    val isDefault: Boolean = true,
)

@Serializable
data class AttendanceSummary(
    val totalDays: Int,
    /** Effective working days; half-day leave contributes 0.5. */
    val workDays: Double,
    val officeDays: Int,
    /** Full office days plus 0.5 for each half-day leave spent in the office. */
    val officeEquivalentDays: Double,
    val homeDays: Int,
    val holidayDays: Int,
    val leaveFullDays: Int,
    val leaveHalfDays: Int,
    val leaveHalfOfficeDays: Int = 0,
    val leaveHalfHomeDays: Int = 0,
    val ratio: Double? = null,
)

@Serializable
data class AttendanceMonth(
    val month: String,
    val days: List<AttendanceDay>,
    val summary: AttendanceSummary,
)

@Serializable
data class UpdateAttendanceRequest(val status: String)