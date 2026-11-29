package com.doraemon.toolbox.ui.checkin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.TodayTask
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.BrandPrimaryLight
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import com.doraemon.toolbox.ui.theme.SuccessColor

@Composable
fun CheckinTodayTab(
    dashboard: CheckinDashboard,
    busy: Boolean,
    onCheckIn: (String) -> Unit,
    onRevoke: (String) -> Unit,
    onGoRewards: () -> Unit,
    onGoManage: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TodayHeroCard(dashboard)
        }
        item {
            CheckinSectionHeader("今日任务", "完成后点一下打卡")
        }
        if (dashboard.todayTasks.isEmpty()) {
            item {
                CheckinEmptyCard(
                    emoji = "📝",
                    title = "还没有任务",
                    description = "去「管理」页给${dashboard.kid.name}添加读书、背古诗、口算题等任务吧",
                    actionLabel = "去添加任务",
                    onAction = onGoManage,
                )
            }
        } else {
            items(dashboard.todayTasks, key = { it.id }) { task ->
                TodayTaskCard(
                    task = task,
                    busy = busy,
                    onCheckIn = onCheckIn,
                    onRevoke = onRevoke,
                )
            }
        }
        item {
            CheckinInfoCard(
                title = "积分怎么换游戏时间？",
                text = "${formatCheckinRule(
                    dashboard.settings.pointsPerBlock,
                    dashboard.settings.minutesPerBlock,
                )}。今天的打卡如果点错了，可以点「已打卡」撤销，对应积分会扣回。",
                actionLabel = "去换游戏时间",
                onAction = onGoRewards,
            )
        }
    }
}

@Composable
private fun TodayHeroCard(dashboard: CheckinDashboard) {
    val summary = dashboard.summary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(BrandPrimary, BrandPrimaryLight)))
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .background(checkinTint(dashboard.kid.color, 0.30f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = dashboard.kid.avatar, fontSize = 24.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${dashboard.kid.name} 的今天",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = formatCheckinDate(dashboard.today),
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 11.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${summary.balance}",
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "可用积分",
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 11.sp,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { summary.progressPercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.30f),
            )
            Spacer(Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                HeroStat(value = "${summary.todayDone} / ${summary.todayTotal}", label = "今日任务")
                HeroStat(value = "+${summary.todayEarned}", label = "今日积分")
                HeroStat(value = "${summary.streakDays} 天", label = "连续打卡")
                HeroStat(value = "${summary.redeemedMinutes} 分", label = "累计游戏")
            }
        }
    }
}

@Composable
private fun RowScope.HeroStat(value: String, label: String) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TodayTaskCard(
    task: TodayTask,
    busy: Boolean,
    onCheckIn: (String) -> Unit,
    onRevoke: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (task.done) CheckinDoneBackground else CardBackground,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(
                        if (task.done) {
                            SuccessColor.copy(alpha = 0.12f)
                        } else {
                            BrandPrimary.copy(alpha = 0.08f)
                        },
                        RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = task.emoji, fontSize = 22.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = HeadingColor,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (task.done) {
                        "${formatCheckinTime(task.createdAt)} 已完成"
                    } else {
                        "今天还没完成"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedColor,
                )
            }

            if (task.done && task.checkinId != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(SuccessColor.copy(alpha = 0.10f))
                        .border(
                            1.dp,
                            SuccessColor.copy(alpha = 0.34f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable(enabled = !busy) { onRevoke(task.checkinId) }
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "✓ 已打卡",
                        color = SuccessColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "点我撤销",
                        color = SuccessColor.copy(alpha = 0.72f),
                        fontSize = 9.sp,
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(BrandPrimary)
                        .clickable(enabled = !busy) { onCheckIn(task.id) }
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "打卡",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "+${task.points} 分",
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 10.sp,
                    )
                }
            }
        }
    }
}