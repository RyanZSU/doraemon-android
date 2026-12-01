package com.doraemon.toolbox.ui.home

import android.widget.Toast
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.ui.maskPhone
import com.doraemon.toolbox.ui.theme.AppBackground
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.BrandPrimaryLight
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor

private enum class ToolAction { None, Attendance, Diary, Checkin, Pomodoro }

private data class ToolItem(
    val name: String,
    val glyph: String,
    val description: String,
    val color: Color,
    val action: ToolAction = ToolAction.None,
)

private val TOOL_ITEMS = listOf(
    ToolItem(
        "WIO Tracker",
        "🏢",
        "月度WIO比例",
        Color(0xFF1E6FFF),
        action = ToolAction.Attendance,
    ),
    ToolItem(
        "日记",
        "✎",
        "记录每天好心情",
        Color(0xFF8954E8),
        action = ToolAction.Diary,
    ),
    ToolItem(
        "每日打卡",
        "✓",
        "记录每天的小坚持",
        Color(0xFF1E6FFF),
        action = ToolAction.Checkin,
    ),
    ToolItem(
        "番茄钟",
        "🍅",
        "专注 25 分钟",
        Color(0xFFE85A4F),
        action = ToolAction.Pomodoro,
    ),
    ToolItem("待办清单", "☑", "把要做的事列出来", Color(0xFF21A675)),
    ToolItem("家庭记账", "¥", "记下每一笔开销", Color(0xFFE8862C)),
    ToolItem("纪念日", "♥", "重要的日子不忘记", Color(0xFFE8556B)),
    ToolItem("随手备忘", "✐", "灵感来了马上记", Color(0xFF1B9BAB)),
)

@Composable
fun HomeScreen(
    user: UserProfile,
    onOpenProfile: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenCheckin: () -> Unit,
    onOpenPomodoro: () -> Unit,
    onOpenDiary: () -> Unit,
) {
    val context = LocalContext.current
    val displayName = user.nickname?.takeIf { it.isNotBlank() } ?: "百宝箱主人"

    Scaffold(containerColor = AppBackground) { scaffoldPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        ) {
            item {
                HeroCard(
                    user = user,
                    displayName = displayName,
                    onOpenProfile = onOpenProfile,
                )
            }

            item {
                Text(
                    text = "小工具",
                    style = MaterialTheme.typography.titleLarge,
                    color = HeadingColor,
                    fontWeight = FontWeight.Bold,
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TOOL_ITEMS.chunked(2).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rowItems.forEach { tool ->
                                ToolCard(
                                    tool = tool,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    when (tool.action) {
                                        ToolAction.Attendance -> onOpenAttendance()
                                        ToolAction.Checkin -> onOpenCheckin()
                                        ToolAction.Pomodoro -> onOpenPomodoro()
                                        ToolAction.Diary -> onOpenDiary()
                                        ToolAction.None -> Toast.makeText(
                                            context,
                                            "「${tool.name}」正在开发中",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    user: UserProfile,
    displayName: String,
    onOpenProfile: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(listOf(BrandPrimary, BrandPrimaryLight)),
            )
            .clickable(onClick = onOpenProfile)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(Color.White.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = displayName.firstOrNull()?.toString() ?: "百",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "你好，$displayName",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = maskPhone(user.phone),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f),
                )
            }
            Text(
                text = "我的 ›",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun ToolCard(
    tool: ToolItem,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
) {
    Card(
        modifier = modifier.clickable(onClick = onTap),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(tool.color.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tool.glyph,
                    color = tool.color,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = tool.name,
                style = MaterialTheme.typography.titleSmall,
                color = HeadingColor,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = tool.description,
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .background(tool.color.copy(alpha = 0.1f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (tool.action != ToolAction.None) "可用" else "开发中",
                    color = tool.color,
                    fontSize = 11.sp,
                )
            }
        }
    }
}