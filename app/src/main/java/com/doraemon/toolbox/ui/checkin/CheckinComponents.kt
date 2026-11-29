package com.doraemon.toolbox.ui.checkin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doraemon.toolbox.data.checkin.CheckinSyncStatus
import com.doraemon.toolbox.data.checkin.KidSummary
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import com.doraemon.toolbox.ui.theme.SuccessColor

val CheckinDoneBackground = Color(0xFFF2FBF6)
val CheckinRewardTint = Color(0xFF8954E8)
val CheckinWarmBackground = Color(0xFFFFF8EF)
val CheckinWarmText = Color(0xFFA9763C)
val CheckinSpendColor = Color(0xFFF2682F)

/** Turns a `#RRGGBB` chosen for a kid into a soft background tint. */
fun checkinTint(hex: String, alpha: Float = 0.14f): Color {
    val cleaned = hex.removePrefix("#")
    if (cleaned.length != 6) {
        return BrandPrimary.copy(alpha = alpha)
    }
    val rgb = cleaned.toLongOrNull(16) ?: return BrandPrimary.copy(alpha = alpha)
    return Color(0xFF000000L or rgb).copy(alpha = alpha)
}

@Composable
fun CheckinHeader(onBack: () -> Unit) {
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
                text = "每日打卡",
                style = MaterialTheme.typography.titleLarge,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "每天进步一点点",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
        }
        Text(
            text = "小谭打卡",
            style = MaterialTheme.typography.bodySmall,
            color = MutedColor,
        )
    }
}

@Composable
fun KidStrip(
    kids: List<KidSummary>,
    onSwitch: (String) -> Unit,
    onAdd: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(kids, key = { it.id }) { kid ->
            KidChip(kid = kid, onSwitch = onSwitch)
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(CardBackground)
                    .border(1.dp, DividerColor, RoundedCornerShape(50))
                    .clickable(onClick = onAdd)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(text = "＋", color = MutedColor, fontSize = 15.sp)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "添加小朋友",
                    color = MutedColor,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun KidChip(kid: KidSummary, onSwitch: (String) -> Unit) {
    val active = kid.isActive
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) BrandPrimary.copy(alpha = 0.10f) else CardBackground)
            .border(
                1.dp,
                if (active) BrandPrimary else DividerColor,
                RoundedCornerShape(50),
            )
            .clickable(enabled = !active) { onSwitch(kid.id) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text = kid.avatar, fontSize = 16.sp)
        Spacer(Modifier.width(5.dp))
        Text(
            text = kid.name,
            color = if (active) BrandPrimary else HeadingColor,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
fun CheckinSectionHeader(title: String, subtitle: String? = null) {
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
            )
        }
    }
}

@Composable
fun CheckinInfoCard(
    title: String,
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BrandPrimary.copy(alpha = 0.06f))
            .padding(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = HeadingColor,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MutedColor,
            lineHeight = 19.sp,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = BrandPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
fun CheckinEmptyCard(
    emoji: String,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = emoji, fontSize = 36.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = HeadingColor,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = BrandPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(BrandPrimary.copy(alpha = 0.08f))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
fun CheckinBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val tabs = listOf(
        Triple("✓", "今日打卡", 0),
        Triple("🎮", "换游戏", 1),
        Triple("📋", "记录", 2),
        Triple("⚙", "管理", 3),
    )
    NavigationBar(
        containerColor = CardBackground,
        tonalElevation = 2.dp,
    ) {
        tabs.forEach { (glyph, label, index) ->
            NavigationBarItem(
                selected = selected == index,
                onClick = { onSelect(index) },
                icon = {
                    Text(
                        text = glyph,
                        fontSize = 18.sp,
                        color = if (selected == index) BrandPrimary else MutedColor,
                    )
                },
                label = {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        color = if (selected == index) BrandPrimary else MutedColor,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = BrandPrimary.copy(alpha = 0.10f),
                ),
            )
        }
    }
}

@Composable
fun CheckinLoadingState() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.CircularProgressIndicator(color = BrandPrimary)
    }
}

@Composable
fun CheckinErrorState(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "!", fontSize = 36.sp, color = ErrorColor, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = ErrorColor,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "重新加载",
            style = MaterialTheme.typography.bodyMedium,
            color = BrandPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(BrandPrimary.copy(alpha = 0.08f))
                .clickable(onClick = onRetry)
                .padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}

@Composable
fun CheckinSyncStatusLine(status: CheckinSyncStatus) {
    val (text, color) = when (status) {
        CheckinSyncStatus.Idle -> "云端备份：等待同步" to MutedColor
        CheckinSyncStatus.Syncing -> "云端备份：上传中…" to BrandPrimary
        is CheckinSyncStatus.Synced ->
            "云端备份：已同步 ${formatCheckinTime(status.at)}" to SuccessColor
        is CheckinSyncStatus.Failed -> "云端备份失败：${status.message}" to ErrorColor
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
    )
}