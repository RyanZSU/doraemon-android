package com.doraemon.toolbox.ui.attendance

import androidx.compose.ui.graphics.Color
import com.doraemon.toolbox.data.model.AttendanceStatus
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.SuccessColor

val HolidayGray = Color(0xFF9AA3B2)
val LeaveFullGray = Color(0xFF6B7280)
val LeaveHalfYellow = Color(0xFFE8A317)

fun statusColor(status: String): Color = when (status) {
    AttendanceStatus.OFFICE -> SuccessColor
    AttendanceStatus.HOME -> BrandPrimary
    AttendanceStatus.HOLIDAY -> HolidayGray
    AttendanceStatus.LEAVE_FULL -> LeaveFullGray
    AttendanceStatus.LEAVE_HALF_OFFICE,
    AttendanceStatus.LEAVE_HALF_HOME,
    -> LeaveHalfYellow
    else -> HolidayGray
}

fun statusTextColor(status: String): Color =
    if (status == AttendanceStatus.LEAVE_HALF_OFFICE ||
        status == AttendanceStatus.LEAVE_HALF_HOME
    ) {
        HeadingColor
    } else {
        Color.White
    }

fun statusShortLabel(status: String): String = when (status) {
    AttendanceStatus.OFFICE -> "司"
    AttendanceStatus.HOME -> "家"
    AttendanceStatus.HOLIDAY -> "休"
    AttendanceStatus.LEAVE_FULL -> "假"
    AttendanceStatus.LEAVE_HALF_OFFICE -> "司"
    AttendanceStatus.LEAVE_HALF_HOME -> "家"
    else -> "休"
}

fun statusLabel(status: String): String = when (status) {
    AttendanceStatus.OFFICE -> "办公室（整天）"
    AttendanceStatus.HOME -> "居家办公（整天）"
    AttendanceStatus.HOLIDAY -> "周末 / 节假日"
    AttendanceStatus.LEAVE_FULL -> "请假全天"
    AttendanceStatus.LEAVE_HALF_OFFICE -> "请假半天 · 另半天办公室"
    AttendanceStatus.LEAVE_HALF_HOME -> "请假半天 · 另半天居家"
    else -> status
}