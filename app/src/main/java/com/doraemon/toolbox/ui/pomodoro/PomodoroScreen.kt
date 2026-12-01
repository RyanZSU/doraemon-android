package com.doraemon.toolbox.ui.pomodoro

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doraemon.toolbox.data.pomodoro.PomodoroEvent
import com.doraemon.toolbox.ui.theme.AppBackground
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor

@Composable
fun PomodoroScreen(
    viewModel: PomodoroViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showGoal by rememberSaveable { mutableStateOf(false) }
    var notificationsGranted by remember {
        mutableStateOf(notificationsEnabled(context))
    }
    var exactAlarmsAvailable by remember {
        mutableStateOf(canScheduleExact(context))
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsGranted = granted
        if (granted) {
            viewModel.onVisible()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PomodoroEvent.Message ->
                    Toast.makeText(context, event.text, Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(state.notice) {
        state.notice?.let { notice ->
            Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
            viewModel.clearNotice()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsGranted = notificationsEnabled(context)
        exactAlarmsAvailable = canScheduleExact(context)
        viewModel.onVisible()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onHidden()
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.onHidden() }
    }

    Scaffold(containerColor = AppBackground) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding),
        ) {
            PomodoroHeader(
                onBack = onBack,
                onSettings = { showSettings = true },
                settingsEnabled = state.dashboard != null,
            )

            val dashboard = state.dashboard
            if (dashboard == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(color = BrandPrimary)
                    } else {
                        PomodoroErrorState(
                            message = state.error ?: "加载失败，请稍后重试",
                            onRetry = viewModel::refresh,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 10.dp,
                        bottom = 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        PomodoroTimerCard(
                            dashboard = dashboard,
                            remainingMillis = state.remainingMillis,
                            busy = state.busy,
                            onStart = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !notificationsGranted
                                ) {
                                    notificationLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                }
                                viewModel.start()
                            },
                            onPause = viewModel::pause,
                            onReset = viewModel::reset,
                            onSkipBreak = viewModel::skipBreak,
                            onEditGoal = { showGoal = true },
                        )
                    }
                    if (!notificationsGranted) {
                        item {
                            PomodoroWarningCard(
                                text = "通知权限未开启，阶段结束时可能无法提醒",
                                actionLabel = "去开启",
                                onAction = { openNotificationSettings(context) },
                            )
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        !exactAlarmsAvailable
                    ) {
                        item {
                            PomodoroWarningCard(
                                text = "精确闹钟不可用，系统可能延迟提醒",
                                actionLabel = "去设置",
                                onAction = { openExactAlarmSettings(context) },
                            )
                        }
                    }
                    if (state.error != null) {
                        item {
                            PomodoroErrorBanner(
                                message = state.error.orEmpty(),
                                onRetry = viewModel::refresh,
                            )
                        }
                    }
                    item {
                        PomodoroStatsCard(dashboard.today)
                    }
                    item {
                        PomodoroSectionHeader(
                            title = "最近记录",
                            subtitle = formatPomodoroSyncStatus(state.syncStatus),
                        )
                    }
                    item {
                        PomodoroRecentCard(dashboard.sessions)
                    }
                }
            }
        }
    }

    val dashboard = state.dashboard
    if (showSettings && dashboard != null) {
        PomodoroSettingsSheet(
            settings = dashboard.settings,
            busy = state.busy,
            syncStatus = state.syncStatus,
            onDismiss = { showSettings = false },
            onSave = { settings ->
                viewModel.updateSettings(settings)
                showSettings = false
            },
            onBackupNow = viewModel::backupNow,
        )
    }
    if (showGoal && dashboard != null) {
        PomodoroGoalDialog(
            initial = dashboard.active.label,
            onDismiss = { showGoal = false },
            onSave = { label ->
                viewModel.setLabel(label)
                showGoal = false
            },
        )
    }
}

@Composable
private fun PomodoroErrorState(message: String, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = ErrorColor,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onRetry) {
            Text("重新加载")
        }
    }
}

@Composable
private fun PomodoroErrorBanner(message: String, onRetry: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ErrorColor.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = message,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = ErrorColor,
        )
        TextButton(onClick = onRetry) {
            Text("重试", fontSize = 12.sp)
        }
    }
}

private fun notificationsEnabled(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
}

private fun canScheduleExact(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return true
    }
    return context.getSystemService(AlarmManager::class.java)
        ?.canScheduleExactAlarms() == true
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetails(context) }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openAppDetails(context) }
    } else {
        openAppDetails(context)
    }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}