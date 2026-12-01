package com.doraemon.toolbox.ui.checkin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.LedgerEntry
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import com.doraemon.toolbox.ui.theme.SuccessColor

@Composable
fun CheckinHistoryTab(
    dashboard: CheckinDashboard,
    onGoToday: () -> Unit,
) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val groups = groupCheckins(dashboard.history.checkins)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            GrowthSummaryCard(dashboard)
        }
        item {
            HistoryModeTabs(selected = mode, onSelect = { mode = it })
        }
        if (mode == 0) {
            if (groups.isEmpty()) {
                item {
                    CheckinEmptyCard(
                        emoji = "🌱",
                        title = "还没有打卡记录",
                        description = "完成第一个任务，这里就会记下来了",
                        actionLabel = "去今日打卡",
                        onAction = onGoToday,
                    )
                }
            } else {
                items(groups, key = { it.date }) { group ->
                    CheckinDayCard(group)
                }
            }
        } else {
            if (dashboard.history.ledger.isEmpty()) {
                item {
                    CheckinEmptyCard(
                        emoji = "🪙",
                        title = "还没有积分流水",
                        description = "打卡得分和兑换扣分都会记在这里",
                    )
                }
            } else {
                items(dashboard.history.ledger, key = { it.id }) { entry ->
                    LedgerRow(entry)
                }
            }
        }
        item {
            CheckinInfoCard(
                title = "每个小朋友独立记录",
                text = "任务、打卡和积分都是分开保存的。切换上面的名字，就能看另一个小朋友的独立记录。",
            )
        }
    }
}

@Composable
private fun GrowthSummaryCard(dashboard: CheckinDashboard) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "${dashboard.kid.avatar} ${dashboard.kid.name} 的成长记录",
                style = MaterialTheme.typography.titleMedium,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryCell("累计打卡", "${dashboard.summary.totalCheckins}")
                SummaryCell("累计积分", "${dashboard.summary.totalEarned}")
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SummaryCell("连续打卡", "${dashboard.summary.streakDays} 天")
                SummaryCell("游戏时间", "${dashboard.summary.redeemedMinutes} 分")
            }
        }
    }
}

@Composable
private fun RowScope.SummaryCell(label: String, value: String) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = value,
            color = BrandPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MutedColor)
    }
}

@Composable
private fun HistoryModeTabs(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFEBEDF3))
            .padding(4.dp),
    ) {
        HistoryModeTab("打卡记录", selected == 0, Modifier.weight(1f)) { onSelect(0) }
        HistoryModeTab("积分流水", selected == 1, Modifier.weight(1f)) { onSelect(1) }
    }
}

@Composable
private fun RowScope.HistoryModeTab(
    label: String,
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        textAlign = TextAlign.Center,
        color = if (active) BrandPrimary else MutedColor,
        fontSize = 13.sp,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) CardBackground else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    )
}

@Composable
private fun CheckinDayCard(group: CheckinGroup) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatCheckinGroupDate(group.date),
                    style = MaterialTheme.typography.titleSmall,
                    color = HeadingColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "当天 +${group.totalPoints} 分",
                    style = MaterialTheme.typography.bodySmall,
                    color = SuccessColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            group.items.forEach { record ->
                HorizontalDivider(
                    color = DividerColor,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Text(
                        text = record.emoji,
                        fontSize = 18.sp,
                        modifier = Modifier.width(30.dp),
                        textAlign = TextAlign.Center,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = HeadingColor,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (isBackfilled(record)) {
                                "补录"
                            } else {
                                formatCheckinTime(record.createdAt)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedColor,
                        )
                    }
                    Text(
                        text = "+${record.points} 分",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SuccessColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerRow(entry: LedgerEntry) {
    val positive = entry.amount > 0
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.note.ifBlank { "积分变动" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = HeadingColor,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${ledgerTypeLabel(entry.type)} · ${formatCheckinDateTime(entry.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedColor,
                )
            }
            Text(
                text = formatAmount(entry.amount),
                style = MaterialTheme.typography.bodyMedium,
                color = if (positive) SuccessColor else CheckinSpendColor,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}