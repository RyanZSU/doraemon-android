package com.doraemon.toolbox.ui.pomodoro

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doraemon.toolbox.data.pomodoro.FocusSession
import com.doraemon.toolbox.data.pomodoro.PomodoroDashboard
import com.doraemon.toolbox.data.pomodoro.PomodoroEngine
import com.doraemon.toolbox.data.pomodoro.PomodoroPhase
import com.doraemon.toolbox.data.pomodoro.PomodoroSettings
import com.doraemon.toolbox.data.pomodoro.PomodoroStatus
import com.doraemon.toolbox.data.pomodoro.PomodoroSyncStatus
import com.doraemon.toolbox.data.pomodoro.PomodoroTodayStats
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor

private val FOCUS_GRADIENT = listOf(Color(0xFFE85A4F), Color(0xFFFF8A6B))
private val SHORT_GRADIENT = listOf(Color(0xFF21A675), Color(0xFF66C6A5))
private val LONG_GRADIENT = listOf(Color(0xFF1B9BAB), Color(0xFF5CC9D6))
private val FOCUS_BUTTON_TEXT = Color(0xFF9A2E22)
private val SHORT_BUTTON_TEXT = Color(0xFF146B4C)
private val LONG_BUTTON_TEXT = Color(0xFF0D5C66)
private val WARNING_BACKGROUND = Color(0xFFFFF8EF)
private val WARNING_TEXT = Color(0xFFA9763C)

@Composable
fun PomodoroHeader(
    onBack: () -> Unit,
    onSettings: () -> Unit,
    settingsEnabled: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp),
    ) {
        Text(
            text = "‹",
            fontSize = 32.sp,
            color = HeadingColor,
            modifier = Modifier
                .clickable(onClick = onBack)
                .padding(end = 14.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "番茄钟",
                style = MaterialTheme.typography.titleLarge,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "专注一点点",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
        }
        Text(
            text = "⚙",
            fontSize = 22.sp,
            color = if (settingsEnabled) HeadingColor else MutedColor.copy(alpha = 0.35f),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = settingsEnabled, onClick = onSettings)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun PomodoroTimerCard(
    dashboard: PomodoroDashboard,
    remainingMillis: Long,
    busy: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onSkipBreak: () -> Unit,
    onEditGoal: () -> Unit,
) {
    val active = dashboard.active
    val phase = active.phase
    val status = active.status
    val gradient = when (phase) {
        PomodoroPhase.SHORT_BREAK -> SHORT_GRADIENT
        PomodoroPhase.LONG_BREAK -> LONG_GRADIENT
        else -> FOCUS_GRADIENT
    }
    val buttonTextColor = when (phase) {
        PomodoroPhase.SHORT_BREAK -> SHORT_BUTTON_TEXT
        PomodoroPhase.LONG_BREAK -> LONG_BUTTON_TEXT
        else -> FOCUS_BUTTON_TEXT
    }
    val progress = PomodoroEngine.progress(
        remainingMillis,
        active.durationMinutes,
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(gradient))
            .padding(horizontal = 18.dp, vertical = 20.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            PomodoroRing(
                progress = progress,
                phase = phase,
                status = status,
                remainingMillis = remainingMillis,
            )
            Spacer(Modifier.height(12.dp))
            PomodoroCycleDots(
                completed = active.completedInCycle,
                interval = dashboard.settings.longBreakInterval,
            )
            Spacer(Modifier.height(10.dp))
            if (phase == PomodoroPhase.FOCUS) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !busy, onClick = onEditGoal)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (active.label.isBlank()) {
                            "添加本次专注目标"
                        } else {
                            "本次专注：${active.label}"
                        },
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "✎",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                    )
                }
            } else {
                Text(
                    text = "放下手头的事，休息一下",
                    color = Color.White.copy(alpha = 0.80f),
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = if (status == PomodoroStatus.RUNNING) onPause else onStart,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = buttonTextColor,
                    disabledContainerColor = Color.White.copy(alpha = 0.55f),
                    disabledContentColor = buttonTextColor.copy(alpha = 0.55f),
                ),
            ) {
                Text(
                    text = when (status) {
                        PomodoroStatus.RUNNING -> "暂停"
                        PomodoroStatus.PAUSED -> "继续"
                        else -> if (phase == PomodoroPhase.FOCUS) {
                            "开始专注"
                        } else {
                            "开始休息"
                        }
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onReset, enabled = !busy) {
                    Text("重置", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                }
                if (phase != PomodoroPhase.FOCUS) {
                    TextButton(onClick = onSkipBreak, enabled = !busy) {
                        Text(
                            "跳过休息",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PomodoroRing(
    progress: Float,
    phase: String,
    status: String,
    remainingMillis: Long,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300, easing = LinearEasing),
        label = "pomodoroRing",
    )

    Box(
        modifier = Modifier.size(232.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = PomodoroEngine.phaseLabel(phase),
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = formatPomodoroClock(remainingMillis),
                color = Color.White,
                fontSize = 46.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            if (status == PomodoroStatus.PAUSED) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "已暂停",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun PomodoroCycleDots(completed: Int, interval: Int) {
    val total = interval.coerceIn(1, 12)
    val filled = completed.coerceIn(0, total)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        repeat(total) { index ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(
                        if (index < filled) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.32f)
                        },
                        CircleShape,
                    ),
            )
            if (index != total - 1) {
                Spacer(Modifier.width(5.dp))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "$filled / $total",
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 9.sp,
        )
    }
}

@Composable
fun PomodoroStatsCard(today: PomodoroTodayStats) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "今日专注",
                style = MaterialTheme.typography.titleSmall,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                TodayCell(
                    value = "${today.count}",
                    label = "个番茄",
                    modifier = Modifier.weight(1f),
                )
                TodayCell(
                    value = "${today.minutes}",
                    label = "专注分钟",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TodayCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = value,
            color = BrandPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MutedColor,
        )
    }
}

@Composable
fun PomodoroRecentCard(sessions: List<FocusSession>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            val recent = sessions.take(20)
            if (recent.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = "🍅", fontSize = 32.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "还没有完成的番茄",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeadingColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "专注 25 分钟，完成后会出现在这里",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedColor,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                recent.forEachIndexed { index, session ->
                    PomodoroSessionRow(session)
                    if (index != recent.lastIndex) {
                        HorizontalDivider(color = DividerColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun PomodoroSessionRow(session: FocusSession) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(FOCUS_GRADIENT.first().copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "🍅", fontSize = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            val label = session.label
            Text(
                text = if (label.isBlank()) {
                    "专注 ${formatPomodoroDuration(session.durationMinutes)}"
                } else {
                    "专注 ${formatPomodoroDuration(session.durationMinutes)} · $label"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = HeadingColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatPomodoroTime(session.completedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
        }
    }
}

@Composable
fun PomodoroSectionHeader(title: String, subtitle: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = HeadingColor,
            fontWeight = FontWeight.Bold,
        )
        if (subtitle != null) {
            Spacer(Modifier.weight(1f))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PomodoroWarningCard(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(WARNING_BACKGROUND)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = WARNING_TEXT,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = actionLabel,
            color = WARNING_TEXT,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun PomodoroSyncStatusLine(status: PomodoroSyncStatus) {
    Text(
        text = formatPomodoroSyncStatus(status),
        style = MaterialTheme.typography.bodySmall,
        color = when (status) {
            PomodoroSyncStatus.Syncing -> BrandPrimary
            is PomodoroSyncStatus.Synced -> MutedColor
            is PomodoroSyncStatus.Failed -> ErrorColor
            PomodoroSyncStatus.Idle -> MutedColor
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PomodoroSettingsSheet(
    settings: PomodoroSettings,
    busy: Boolean,
    syncStatus: PomodoroSyncStatus,
    onDismiss: () -> Unit,
    onSave: (PomodoroSettings) -> Unit,
    onBackupNow: () -> Unit,
) {
    var focusText by rememberSaveable(settings.focusMinutes) {
        mutableStateOf(settings.focusMinutes.toString())
    }
    var shortText by rememberSaveable(settings.shortBreakMinutes) {
        mutableStateOf(settings.shortBreakMinutes.toString())
    }
    var longText by rememberSaveable(settings.longBreakMinutes) {
        mutableStateOf(settings.longBreakMinutes.toString())
    }
    var intervalText by rememberSaveable(settings.longBreakInterval) {
        mutableStateOf(settings.longBreakInterval.toString())
    }
    var autoBreaks by rememberSaveable(settings.autoStartBreaks) {
        mutableStateOf(settings.autoStartBreaks)
    }
    var autoFocus by rememberSaveable(settings.autoStartFocus) {
        mutableStateOf(settings.autoStartFocus)
    }
    var sound by rememberSaveable(settings.soundEnabled) {
        mutableStateOf(settings.soundEnabled)
    }
    var vibration by rememberSaveable(settings.vibrationEnabled) {
        mutableStateOf(settings.vibrationEnabled)
    }

    val candidate = PomodoroSettings(
        focusMinutes = focusText.toIntOrNull() ?: 0,
        shortBreakMinutes = shortText.toIntOrNull() ?: 0,
        longBreakMinutes = longText.toIntOrNull() ?: 0,
        longBreakInterval = intervalText.toIntOrNull() ?: 0,
        autoStartBreaks = autoBreaks,
        autoStartFocus = autoFocus,
        soundEnabled = sound,
        vibrationEnabled = vibration,
    )
    val error = PomodoroEngine.validateSettings(candidate)

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = CardBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "番茄钟设置",
                style = MaterialTheme.typography.titleLarge,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "修改时长从下一轮开始生效",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(16.dp))

            NumberSettingRow(
                label = "专注时长（分钟）",
                hint = "1-180",
                value = focusText,
                onValueChange = { focusText = it.filter(Char::isDigit).take(3) },
            )
            Spacer(Modifier.height(10.dp))
            NumberSettingRow(
                label = "短休息（分钟）",
                hint = "1-60",
                value = shortText,
                onValueChange = { shortText = it.filter(Char::isDigit).take(2) },
            )
            Spacer(Modifier.height(10.dp))
            NumberSettingRow(
                label = "长休息（分钟）",
                hint = "1-60",
                value = longText,
                onValueChange = { longText = it.filter(Char::isDigit).take(2) },
            )
            Spacer(Modifier.height(10.dp))
            NumberSettingRow(
                label = "长休息间隔",
                hint = "每几个专注后长休息，1-12",
                value = intervalText,
                onValueChange = { intervalText = it.filter(Char::isDigit).take(2) },
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(4.dp))
            SwitchSettingRow(
                title = "自动开始休息",
                description = "专注结束后立即开始休息",
                checked = autoBreaks,
                onCheckedChange = { autoBreaks = it },
            )
            SwitchSettingRow(
                title = "自动开始下一个专注",
                description = "休息结束后立即开始下一个专注",
                checked = autoFocus,
                onCheckedChange = { autoFocus = it },
            )
            SwitchSettingRow(
                title = "声音提醒",
                description = "阶段结束时响铃",
                checked = sound,
                onCheckedChange = { sound = it },
            )
            SwitchSettingRow(
                title = "振动提醒",
                description = "阶段结束时振动",
                checked = vibration,
                onCheckedChange = { vibration = it },
            )

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "云端备份",
                style = MaterialTheme.typography.titleSmall,
                color = HeadingColor,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            PomodoroSyncStatusLine(syncStatus)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onBackupNow,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("立即备份")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "提醒依赖系统通知与精确闹钟；如收不到提醒，请在系统设置中允许通知、精确闹钟和后台运行。",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
                lineHeight = 17.sp,
            )

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorColor,
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("取消")
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = { onSave(candidate) },
                    enabled = error == null && !busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("保存")
                }
            }
        }
    }
}

@Composable
private fun NumberSettingRow(
    label: String,
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MutedColor,
        )
        Spacer(Modifier.height(5.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            supportingText = { Text(hint, style = MaterialTheme.typography.bodySmall) },
        )
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = HeadingColor,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun PomodoroGoalDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("本次专注目标") },
        text = {
            Column {
                Text(
                    text = "可以不填；完成后会写入专注记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedColor,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("例如：写周报、看一章书") },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${text.length} / 40",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedColor,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(PomodoroEngine.clampLabel(text))
                    onDismiss()
                },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}