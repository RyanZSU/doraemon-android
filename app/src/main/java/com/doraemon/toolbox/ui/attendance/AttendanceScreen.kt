package com.doraemon.toolbox.ui.attendance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doraemon.toolbox.data.model.AttendanceDay
import com.doraemon.toolbox.data.model.AttendanceMonth
import com.doraemon.toolbox.data.model.AttendanceStatus
import com.doraemon.toolbox.data.model.AttendanceSummary
import com.doraemon.toolbox.ui.theme.AppBackground
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import java.time.LocalDate
import java.time.YearMonth

private val WEEK_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

/** Slightly shorter than the column width, to keep all six rows on screen. */
private val CELL_HEIGHT = 42.dp

// Tight line boxes so the day number and status label fit inside a small cell
// even when the system font scale is enlarged.
private val DAY_NUMBER_STYLE = TextStyle(
    fontSize = 14.sp,
    lineHeight = 15.sp,
    fontWeight = FontWeight.SemiBold,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

private val DAY_STATUS_STYLE = TextStyle(
    fontSize = 9.sp,
    lineHeight = 10.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

@Composable
fun AttendanceScreen(
    viewModel: AttendanceViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editingDate by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(containerColor = AppBackground) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding),
        ) {
            ScreenHeader(onBack = onBack)
            MonthSwitcher(
                month = state.month,
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
            )

            val data = state.data
            when {
                data == null && state.loading -> LoadingState()
                data == null -> ErrorState(
                    message = state.error ?: "加载失败，请稍后重试",
                    onRetry = viewModel::reload,
                )
                else -> AttendanceContent(
                    data = data,
                    refreshing = state.refreshing,
                    saving = state.saving,
                    error = state.error,
                    onRetry = viewModel::reload,
                    onDayClick = { editingDate = it },
                )
            }
        }
    }

    val editing = state.data?.days?.firstOrNull { it.date == editingDate }
    if (editingDate != null && editing != null) {
        DayStatusDialog(
            date = LocalDate.parse(editing.date),
            current = editing,
            saving = state.saving,
            onSelect = { status ->
                viewModel.setStatus(editing.date, status)
                editingDate = null
            },
            onReset = {
                viewModel.resetDay(editing.date)
                editingDate = null
            },
            onDismiss = { editingDate = null },
        )
    }
}

@Composable
private fun ScreenHeader(onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
    ) {
        Text(
            text = "‹",
            fontSize = 32.sp,
            color = HeadingColor,
            modifier = Modifier
                .clickable(onClick = onBack)
                .padding(end = 14.dp),
        )
        Column {
            Text(
                text = "WIO Tracker",
                style = MaterialTheme.typography.titleLarge,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Work In Office Tracker",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
        }
    }
}

@Composable
private fun MonthSwitcher(
    month: YearMonth,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Text(
            text = "‹",
            fontSize = 30.sp,
            color = HeadingColor,
            modifier = Modifier
                .clickable(onClick = onPrevious)
                .padding(horizontal = 10.dp),
        )
        Text(
            text = "${month.year} 年 ${month.monthValue} 月",
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            color = HeadingColor,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "›",
            fontSize = 30.sp,
            color = HeadingColor,
            modifier = Modifier
                .clickable(onClick = onNext)
                .padding(horizontal = 10.dp),
        )
    }
}

@Composable
private fun AttendanceContent(
    data: AttendanceMonth,
    refreshing: Boolean,
    saving: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onDayClick: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
    ) {
        item {
            StatsCard(
                summary = data.summary,
                busy = saving || refreshing,
            )
        }
        item {
            CalendarCard(
                data = data,
                onDayClick = onDayClick,
            )
        }
        if (error != null) {
            item {
                ErrorBanner(message = error, onRetry = onRetry)
            }
        }
    }
}

@Composable
private fun StatsCard(summary: AttendanceSummary, busy: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "WIO比例",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedColor,
                )
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = BrandPrimary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatPercent(summary.ratio),
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold,
                color = BrandPrimary,
            )
            Text(
                text = "WIO ${formatDays(summary.officeEquivalentDays)} / 工作日 ${formatDays(summary.workDays)} 天",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(6.dp))

            StatRow(AttendanceStatus.OFFICE, summary.officeDays)
            StatRow(AttendanceStatus.HOME, summary.homeDays)
            StatRow(AttendanceStatus.HOLIDAY, summary.holidayDays)
            StatRow(AttendanceStatus.LEAVE_HALF_HOME, summary.leaveHalfDays, label = "请假半天")
            StatRow(AttendanceStatus.LEAVE_FULL, summary.leaveFullDays, label = "请假全天")
        }
    }
}

@Composable
private fun StatRow(status: String, days: Int, label: String = statusLabel(status)) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(statusColor(status), CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = HeadingColor,
        )
        Text(
            text = "$days 天",
            style = MaterialTheme.typography.bodyMedium,
            color = HeadingColor,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CalendarCard(
    data: AttendanceMonth,
    onDayClick: (String) -> Unit,
) {
    val month = YearMonth.parse(data.month)
    val byDate = data.days.associateBy { it.date }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                WEEK_LABELS.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedColor,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            buildMonthCells(month).chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(
                                Modifier
                                    .weight(1f)
                                    .height(CELL_HEIGHT),
                            )
                        } else {
                            DayCell(
                                date = date,
                                day = byDate[date.toString()],
                                modifier = Modifier.weight(1f),
                                onClick = { onDayClick(date.toString()) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    day: AttendanceDay?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val status = day?.status ?: defaultStatus(date)
    val shape = RoundedCornerShape(10.dp)
    val today = date == LocalDate.now()

    Box(
        modifier = modifier
            .height(CELL_HEIGHT)
            .clip(shape)
            .background(statusColor(status))
            .then(
                if (today) {
                    Modifier.border(2.dp, HeadingColor, shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val foreground = statusTextColor(status)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = date.dayOfMonth.toString(),
                style = DAY_NUMBER_STYLE.copy(color = foreground),
                maxLines = 1,
            )
            Text(
                text = statusShortLabel(status),
                style = DAY_STATUS_STYLE.copy(color = foreground.copy(alpha = 0.9f)),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun DayStatusDialog(
    date: LocalDate,
    current: AttendanceDay,
    saving: Boolean,
    onSelect: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("${date.monthValue} 月 ${date.dayOfMonth} 日 · ${weekdayLabel(date)}")
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                StatusOption(
                    status = AttendanceStatus.OFFICE,
                    currentStatus = current.status,
                    saving = saving,
                    onSelect = onSelect,
                )
                StatusOption(
                    status = AttendanceStatus.HOME,
                    currentStatus = current.status,
                    saving = saving,
                    onSelect = onSelect,
                )
                StatusOption(
                    status = AttendanceStatus.HOLIDAY,
                    currentStatus = current.status,
                    saving = saving,
                    onSelect = onSelect,
                )
                StatusOption(
                    status = AttendanceStatus.LEAVE_HALF_OFFICE,
                    currentStatus = current.status,
                    saving = saving,
                    onSelect = onSelect,
                )
                StatusOption(
                    status = AttendanceStatus.LEAVE_HALF_HOME,
                    currentStatus = current.status,
                    saving = saving,
                    onSelect = onSelect,
                )
                StatusOption(
                    status = AttendanceStatus.LEAVE_FULL,
                    currentStatus = current.status,
                    saving = saving,
                    onSelect = onSelect,
                )

                if (!current.isDefault) {
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = DividerColor)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "恢复默认（${statusLabel(defaultStatus(date))}）",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !saving, onClick = onReset)
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedColor,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
private fun StatusOption(
    status: String,
    currentStatus: String,
    saving: Boolean,
    onSelect: (String) -> Unit,
) {
    val selected = status == currentStatus
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = !saving) { onSelect(status) }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(statusColor(status), CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = statusLabel(status),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = HeadingColor,
        )
        if (selected) {
            Text(
                text = "✓",
                color = BrandPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun LoadingState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = BrandPrimary)
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = ErrorColor,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) {
                Text("重试")
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ErrorColor.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = ErrorColor,
        )
        TextButton(onClick = onRetry) {
            Text("重试")
        }
    }
}