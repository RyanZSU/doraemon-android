package com.doraemon.toolbox.ui.checkin

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doraemon.toolbox.ui.theme.AppBackground

private const val TAB_TODAY = 0
private const val TAB_REWARDS = 1
private const val TAB_HISTORY = 2
private const val TAB_MANAGE = 3

@Composable
fun CheckinScreen(
    viewModel: CheckinViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(TAB_TODAY) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CheckinEvent.Message ->
                    Toast.makeText(context, event.text, Toast.LENGTH_SHORT).show()

                is CheckinEvent.BackupReady -> {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText("每日打卡备份", event.json),
                        )
                        Toast.makeText(context, "备份已复制到剪贴板", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "复制失败，请重试", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = AppBackground,
        bottomBar = { CheckinBottomBar(selected = tab, onSelect = { tab = it }) },
    ) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding),
        ) {
            CheckinHeader(onBack = onBack)

            val dashboard = state.dashboard
            if (dashboard == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    if (state.loading) {
                        CheckinLoadingState()
                    } else {
                        CheckinErrorState(
                            message = state.error ?: "加载失败，请稍后重试",
                            onRetry = viewModel::refresh,
                        )
                    }
                }
                return@Column
            }

            if (tab != TAB_MANAGE) {
                KidStrip(
                    kids = dashboard.kids,
                    onSwitch = viewModel::switchKid,
                    onAdd = { tab = TAB_MANAGE },
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when (tab) {
                    TAB_TODAY -> CheckinTodayTab(
                        dashboard = dashboard,
                        selectedDate = state.selectedDate ?: dashboard.today,
                        busy = state.busy,
                        onSelectDate = viewModel::selectDate,
                        onPreviousDay = viewModel::previousDay,
                        onNextDay = viewModel::nextDay,
                        onGoToday = viewModel::goToday,
                        onCheckIn = viewModel::checkIn,
                        onRevoke = viewModel::revokeCheckIn,
                        onGoRewards = { tab = TAB_REWARDS },
                        onGoManage = { tab = TAB_MANAGE },
                    )

                    TAB_REWARDS -> CheckinRewardsTab(
                        dashboard = dashboard,
                        busy = state.busy,
                        onRedeem = viewModel::redeem,
                        onRevokeRedemption = viewModel::revokeRedemption,
                        onGoToday = { tab = TAB_TODAY },
                        onGoManage = { tab = TAB_MANAGE },
                    )

                    TAB_HISTORY -> CheckinHistoryTab(
                        dashboard = dashboard,
                        onGoToday = { tab = TAB_TODAY },
                    )

                    else -> CheckinManageTab(
                        dashboard = dashboard,
                        busy = state.busy,
                        syncStatus = state.syncStatus,
                        onSwitchKid = viewModel::switchKid,
                        onCreateKid = viewModel::createKid,
                        onUpdateKid = viewModel::updateKid,
                        onDeleteKid = viewModel::deleteKid,
                        onSaveTask = viewModel::saveTask,
                        onDeleteTask = viewModel::deleteTask,
                        onSaveSettings = viewModel::updateSettings,
                        onBackupNow = viewModel::backupNow,
                        onExport = viewModel::exportBackup,
                        onImport = viewModel::importBackup,
                    )
                }
            }
        }
    }
}