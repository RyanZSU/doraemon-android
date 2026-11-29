package com.doraemon.toolbox.ui.checkin

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.Redemption
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import kotlin.math.ceil

private val REWARD_LIGHT = Color(0xFFA98BF3)

private data class PendingRedeem(val minutes: Int, val cost: Int)

@Composable
fun CheckinRewardsTab(
    dashboard: CheckinDashboard,
    busy: Boolean,
    onRedeem: (Int) -> Unit,
    onRevokeRedemption: (String) -> Unit,
    onGoToday: () -> Unit,
    onGoManage: () -> Unit,
) {
    var pendingRedeem by remember { mutableStateOf<PendingRedeem?>(null) }
    var pendingRevoke by remember { mutableStateOf<Redemption?>(null) }
    var minutesText by remember { mutableStateOf("") }
    val balance = dashboard.summary.balance
    val settings = dashboard.settings
    val minutes = minutesText.toIntOrNull()
    val validMinutes = minutes != null && minutes in 1..600
    val customBlocks = if (validMinutes) {
        ceil(minutes.toDouble() / settings.minutesPerBlock).toInt()
    } else {
        0
    }
    val customActualMinutes = customBlocks * settings.minutesPerBlock
    val customCost = customBlocks * settings.pointsPerBlock
    val redemptions = dashboard.history.redemptions.take(12)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            BalanceCard(dashboard)
        }
        item {
            CheckinSectionHeader("快捷兑换", "点一下就能换")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(1, 2, 4).forEach { blocks ->
                    QuickRedeemCard(
                        minutes = blocks * settings.minutesPerBlock,
                        cost = blocks * settings.pointsPerBlock,
                        affordable = balance >= blocks * settings.pointsPerBlock,
                        busy = busy,
                        modifier = Modifier.weight(1f),
                        onClick = { minutes, cost -> pendingRedeem = PendingRedeem(minutes, cost) },
                    )
                }
            }
        }
        item {
            CustomRedeemCard(
                minutesText = minutesText,
                preview = customPreview(validMinutes, customActualMinutes, customCost, balance),
                enabled = validMinutes && !busy,
                onMinutesChange = { value ->
                    minutesText = value.filter { it.isDigit() }.take(4)
                },
                onRedeem = {
                    val value = minutes
                    if (value != null && validMinutes) {
                        if (balance >= customCost) {
                            pendingRedeem = PendingRedeem(customActualMinutes, customCost)
                        } else {
                            onRedeem(value)
                        }
                    }
                },
            )
        }
        item {
            RedeemedStatsCard(dashboard)
        }
        item {
            CheckinSectionHeader("兑换记录", "今天的可撤销")
        }
        if (redemptions.isEmpty()) {
            item {
                CheckinEmptyCard(
                    emoji = "🎮",
                    title = "还没有换过游戏时间",
                    description = "先去「今日打卡」完成任务攒积分吧",
                    actionLabel = "去打卡",
                    onAction = onGoToday,
                )
            }
        } else {
            items(redemptions, key = { it.id }) { redemption ->
                RedemptionCard(
                    redemption = redemption,
                    canRevoke = redemption.date == dashboard.today.toString(),
                    busy = busy,
                    onRevoke = { pendingRevoke = redemption },
                )
            }
        }
        item {
            CheckinInfoCard(
                title = "兑换规则可以改",
                text = "在「管理」页可以调整多少积分换多少分钟。每个小朋友的积分和兑换记录都是单独计算的。",
                actionLabel = "去修改规则",
                onAction = onGoManage,
            )
        }
    }

    pendingRedeem?.let { redeem ->
        AlertDialog(
            onDismissRequest = { pendingRedeem = null },
            title = { Text("确认兑换") },
            text = { Text("用 ${redeem.cost} 积分换 ${redeem.minutes} 分钟游戏时间？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRedeem = null
                        minutesText = ""
                        onRedeem(redeem.minutes)
                    },
                ) {
                    Text("确认兑换")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRedeem = null }) {
                    Text("再想想")
                }
            },
        )
    }

    pendingRevoke?.let { redemption ->
        AlertDialog(
            onDismissRequest = { pendingRevoke = null },
            title = { Text("撤销兑换") },
            text = { Text("撤销后积分会退回，今天兑换的游戏时间也会取消。确定吗？") },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorColor),
                    onClick = {
                        pendingRevoke = null
                        onRevokeRedemption(redemption.id)
                    },
                ) {
                    Text("确认撤销")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevoke = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun BalanceCard(dashboard: CheckinDashboard) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(CheckinRewardTint, REWARD_LIGHT)))
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${dashboard.kid.avatar} ${dashboard.kid.name} 的积分",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "当前规则：${formatCheckinRule(
                            dashboard.settings.pointsPerBlock,
                            dashboard.settings.minutesPerBlock,
                        )}",
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 11.sp,
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${dashboard.summary.balance}",
                        color = Color.White,
                        fontSize = 36.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "分",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.24f))
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "累计获得 ${dashboard.summary.totalEarned} 分",
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 11.sp,
                )
                Text(
                    text = "累计兑换 ${dashboard.summary.totalSpent} 分",
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun QuickRedeemCard(
    minutes: Int,
    cost: Int,
    affordable: Boolean,
    busy: Boolean,
    modifier: Modifier = Modifier,
    onClick: (Int, Int) -> Unit,
) {
    Card(
        modifier = modifier
            .alpha(if (affordable) 1f else 0.45f)
            .clickable(enabled = affordable && !busy) { onClick(minutes, cost) },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 6.dp),
        ) {
            Text(text = "🎮", fontSize = 24.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "$minutes 分钟",
                color = HeadingColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "$cost 积分",
                color = CheckinRewardTint,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (affordable) "点击兑换" else "积分不够",
                color = MutedColor,
                fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun CustomRedeemCard(
    minutesText: String,
    preview: String,
    enabled: Boolean,
    onMinutesChange: (String) -> Unit,
    onRedeem: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "自定义游戏时间",
                style = MaterialTheme.typography.titleSmall,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "想玩多久就填多少分钟，按整块向上计算",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = minutesText,
                onValueChange = onMinutesChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("例如 45") },
                label = { Text("游戏分钟数（1-600）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRedeem,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("用积分兑换")
            }
        }
    }
}

private fun customPreview(
    valid: Boolean,
    actualMinutes: Int,
    cost: Int,
    balance: Int,
): String {
    if (!valid) {
        return "输入 1-600 之间的分钟数，自动算出需要多少积分"
    }
    val suffix = if (balance >= cost) {
        "，积分够啦"
    } else {
        "，还差 ${cost - balance} 分"
    }
    return "按整块计算：$actualMinutes 分钟游戏时间，需要 $cost 积分$suffix"
}

@Composable
private fun RedeemedStatsCard(dashboard: CheckinDashboard) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "今天已兑换", style = MaterialTheme.typography.bodyMedium, color = MutedColor)
                Text(
                    text = "${dashboard.summary.todayRedeemedMinutes} 分钟",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CheckinRewardTint,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "累计已兑换游戏时间",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedColor,
                )
                Text(
                    text = "${dashboard.summary.redeemedMinutes} 分钟",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CheckinRewardTint,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun RedemptionCard(
    redemption: Redemption,
    canRevoke: Boolean,
    busy: Boolean,
    onRevoke: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(CheckinRewardTint.copy(alpha = 0.10f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "🎮", fontSize = 20.sp)
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${redemption.minutes} 分钟游戏时间",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HeadingColor,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = formatCheckinDateTime(redemption.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedColor,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "-${redemption.cost} 积分",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CheckinSpendColor,
                    fontWeight = FontWeight.Bold,
                )
                if (canRevoke) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "撤销",
                        color = ErrorColor,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ErrorColor.copy(alpha = 0.10f))
                            .clickable(enabled = !busy, onClick = onRevoke)
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}