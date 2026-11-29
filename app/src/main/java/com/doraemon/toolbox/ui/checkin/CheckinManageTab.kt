package com.doraemon.toolbox.ui.checkin

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doraemon.toolbox.data.checkin.CheckinCatalog
import com.doraemon.toolbox.data.checkin.CheckinDashboard
import com.doraemon.toolbox.data.checkin.CheckinSyncStatus
import com.doraemon.toolbox.data.checkin.CheckinTask
import com.doraemon.toolbox.data.checkin.KidSummary
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import com.doraemon.toolbox.ui.theme.SuccessColor

private data class KidFormState(
    val id: String?,
    val name: String,
    val avatar: String,
)

private data class TaskFormState(
    val id: String?,
    val title: String,
    val points: String,
    val emoji: String,
)

private sealed interface DeleteTarget {
    data class Kid(val id: String, val name: String) : DeleteTarget
    data class Task(val id: String, val title: String) : DeleteTarget
}

@Composable
fun CheckinManageTab(
    dashboard: CheckinDashboard,
    busy: Boolean,
    syncStatus: CheckinSyncStatus,
    onSwitchKid: (String) -> Unit,
    onCreateKid: (String, String) -> Unit,
    onUpdateKid: (String, String, String) -> Unit,
    onDeleteKid: (String) -> Unit,
    onSaveTask: (String?, String, Int, String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onSaveSettings: (Int, Int) -> Unit,
    onBackupNow: () -> Unit,
    onExport: () -> Unit,
    onImport: (String) -> Unit,
) {
    var kidForm by remember { mutableStateOf<KidFormState?>(null) }
    var taskForm by remember { mutableStateOf<TaskFormState?>(null) }
    var deleteTarget by remember { mutableStateOf<DeleteTarget?>(null) }
    var importing by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            CheckinSectionHeader("小朋友", "打卡和积分各自独立")
        }
        items(dashboard.kids, key = { it.id }) { kid ->
            KidManageCard(
                kid = kid,
                busy = busy,
                onSwitch = { onSwitchKid(kid.id) },
                onEdit = {
                    kidForm = KidFormState(kid.id, kid.name, kid.avatar)
                },
                onDelete = {
                    deleteTarget = DeleteTarget.Kid(kid.id, kid.name)
                },
            )
        }
        item {
            SecondaryButton("＋ 添加小朋友", onClick = {
                kidForm = KidFormState(
                    id = null,
                    name = "",
                    avatar = CheckinCatalog.avatars.first(),
                )
            })
        }

        item {
            Spacer(Modifier.height(6.dp))
            CheckinSectionHeader("${dashboard.kid.name} 的任务", "积分可自己定")
        }
        if (dashboard.tasks.isEmpty()) {
            item {
                CheckinEmptyCard(
                    emoji = "📝",
                    title = "还没有任务",
                    description = "添加一个任务，今天的打卡就能开始啦",
                )
            }
        } else {
            items(dashboard.tasks, key = { it.id }) { task ->
                TaskManageCard(
                    task = task,
                    onEdit = {
                        taskForm = TaskFormState(
                            id = task.id,
                            title = task.title,
                            points = task.points.toString(),
                            emoji = task.emoji,
                        )
                    },
                    onDelete = {
                        deleteTarget = DeleteTarget.Task(task.id, task.title)
                    },
                )
            }
        }
        item {
            SecondaryButton("＋ 添加任务", onClick = {
                taskForm = TaskFormState(
                    id = null,
                    title = "",
                    points = "5",
                    emoji = CheckinCatalog.taskEmojis.first(),
                )
            })
        }

        item {
            Spacer(Modifier.height(6.dp))
            CheckinSectionHeader("积分兑换规则", "所有小朋友共用")
        }
        item {
            SettingsCard(
                dashboard = dashboard,
                busy = busy,
                onSave = onSaveSettings,
            )
        }

        item {
            Spacer(Modifier.height(6.dp))
            CheckinSectionHeader("数据备份", "本地优先 · 云端备份")
        }
        item {
            BackupCard(
                syncStatus = syncStatus,
                busy = busy,
                onBackupNow = onBackupNow,
                onExport = onExport,
                onImport = { importing = true },
            )
        }
    }

    kidForm?.let { form ->
        KidFormSheet(
            form = form,
            busy = busy,
            onDismiss = { kidForm = null },
            onSave = { name, avatar ->
                if (form.id == null) {
                    onCreateKid(name, avatar)
                } else {
                    onUpdateKid(form.id, name, avatar)
                }
                kidForm = null
            },
        )
    }

    taskForm?.let { form ->
        TaskFormSheet(
            form = form,
            busy = busy,
            onDismiss = { taskForm = null },
            onSave = { title, points, emoji ->
                onSaveTask(form.id, title, points, emoji)
                taskForm = null
            },
        )
    }

    deleteTarget?.let { target ->
        val title = when (target) {
            is DeleteTarget.Kid -> "删除小朋友"
            is DeleteTarget.Task -> "删除任务"
        }
        val content = when (target) {
            is DeleteTarget.Kid ->
                "「${target.name}」的打卡、积分和兑换记录会一起清空，且无法恢复。确定删除吗？"
            is DeleteTarget.Task ->
                "删除后不再出现在今日打卡里，已经获得的积分和历史打卡记录会保留。"
        }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(title) },
            text = { Text(content) },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorColor),
                    onClick = {
                        when (target) {
                            is DeleteTarget.Kid -> onDeleteKid(target.id)
                            is DeleteTarget.Task -> onDeleteTask(target.id)
                        }
                        deleteTarget = null
                    },
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("取消")
                }
            },
        )
    }

    if (importing) {
        ImportDialog(
            onDismiss = { importing = false },
            onImport = { raw ->
                onImport(raw)
                importing = false
            },
        )
    }
}

@Composable
private fun KidManageCard(
    kid: KidSummary,
    busy: Boolean,
    onSwitch: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(checkinTint(kid.color, 0.16f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = kid.avatar, fontSize = 21.sp)
                }
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = kid.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = HeadingColor,
                            fontWeight = FontWeight.Bold,
                        )
                        if (kid.isActive) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "当前",
                                color = SuccessColor,
                                fontSize = 10.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(SuccessColor.copy(alpha = 0.12f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${kid.balance} 积分 · 今日完成 ${kid.todayDone} / ${kid.todayTotal}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedColor,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!kid.isActive) {
                    SmallAction(
                        text = "设为当前",
                        color = BrandPrimary,
                        background = BrandPrimary.copy(alpha = 0.08f),
                        enabled = !busy,
                        onClick = onSwitch,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                SmallAction(
                    text = "改名 / 头像",
                    color = HeadingColor,
                    background = DividerColor,
                    enabled = !busy,
                    onClick = onEdit,
                )
                Spacer(Modifier.width(8.dp))
                SmallAction(
                    text = "删除",
                    color = ErrorColor,
                    background = ErrorColor.copy(alpha = 0.08f),
                    enabled = !busy,
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun TaskManageCard(
    task: CheckinTask,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = task.emoji,
                    fontSize = 20.sp,
                    modifier = Modifier.width(32.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeadingColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "完成得 +${task.points} 分",
                        style = MaterialTheme.typography.bodySmall,
                        color = CheckinSpendColor,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                SmallAction(
                    text = "编辑",
                    color = HeadingColor,
                    background = DividerColor,
                    enabled = true,
                    onClick = onEdit,
                )
                Spacer(Modifier.width(8.dp))
                SmallAction(
                    text = "删除",
                    color = ErrorColor,
                    background = ErrorColor.copy(alpha = 0.08f),
                    enabled = true,
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun SmallAction(
    text: String,
    color: Color,
    background: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        color = color,
        fontSize = 11.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun SecondaryButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandPrimary),
    ) {
        Text(text)
    }
}

@Composable
private fun SettingsCard(
    dashboard: CheckinDashboard,
    busy: Boolean,
    onSave: (Int, Int) -> Unit,
) {
    var pointsText by rememberSaveable(dashboard.settings.pointsPerBlock) {
        mutableStateOf(dashboard.settings.pointsPerBlock.toString())
    }
    var minutesText by rememberSaveable(dashboard.settings.minutesPerBlock) {
        mutableStateOf(dashboard.settings.minutesPerBlock.toString())
    }
    val points = pointsText.toIntOrNull()
    val minutes = minutesText.toIntOrNull()
    val valid = points != null && points in 1..100 && minutes != null && minutes in 1..120

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "每多少积分",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = pointsText,
                onValueChange = { value -> pointsText = value.filter { it.isDigit() }.take(3) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "可以换多少分钟游戏时间",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = minutesText,
                onValueChange = { value -> minutesText = value.filter { it.isDigit() }.take(3) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (valid) {
                    "当前：${formatCheckinRule(points, minutes)}"
                } else {
                    "积分请填 1-100，分钟请填 1-120"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (valid) MutedColor else ErrorColor,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { if (points != null && minutes != null) onSave(points, minutes) },
                enabled = valid && !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("保存规则")
            }
        }
    }
}

@Composable
private fun BackupCard(
    syncStatus: CheckinSyncStatus,
    busy: Boolean,
    onBackupNow: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "打卡记录先保存在这台手机上，每次修改后自动上传到云端备份。换手机或重装后，登录同一账号会自动恢复。",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(10.dp))
            CheckinSyncStatusLine(syncStatus)
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onBackupNow,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("立即备份到云端")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onExport,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("复制备份到剪贴板")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onImport,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("从剪贴板恢复 / 粘贴备份")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KidFormSheet(
    form: KidFormState,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember(form) { mutableStateOf(form.name) }
    var avatar by remember(form) {
        mutableStateOf(form.avatar.ifBlank { CheckinCatalog.avatars.first() })
    }
    var error by remember(form) { mutableStateOf<String?>(null) }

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
                text = if (form.id == null) "添加小朋友" else "编辑小朋友",
                style = MaterialTheme.typography.titleLarge,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "每个小朋友会有自己独立的任务和积分",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    if (it.length <= 12) {
                        name = it
                        error = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("名字（最多 12 个字）") },
                placeholder = { Text("例如 姐姐 / 弟弟") },
                isError = error != null,
            )
            if (error != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorColor,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "选一个头像",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(8.dp))
            CheckinCatalog.avatars.chunked(5).forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { emoji ->
                        EmojiOption(
                            emoji = emoji,
                            selected = emoji == avatar,
                            modifier = Modifier.weight(1f),
                            onClick = { avatar = emoji },
                        )
                    }
                    repeat(5 - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FormActions(
                busy = busy,
                onCancel = onDismiss,
                onSave = {
                    val clean = name.trim()
                    if (clean.isEmpty()) {
                        error = "请填写小朋友的名字"
                    } else if (clean.length > 12) {
                        error = "名字最多 12 个字"
                    } else {
                        onSave(clean, avatar)
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskFormSheet(
    form: TaskFormState,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Int, String) -> Unit,
) {
    var title by remember(form) { mutableStateOf(form.title) }
    var pointsText by remember(form) { mutableStateOf(form.points) }
    var emoji by remember(form) {
        mutableStateOf(form.emoji.ifBlank { CheckinCatalog.taskEmojis.first() })
    }
    var error by remember(form) { mutableStateOf<String?>(null) }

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
                text = if (form.id == null) "添加任务" else "编辑任务",
                style = MaterialTheme.typography.titleLarge,
                color = HeadingColor,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "完成后打卡一次，就能拿到对应积分",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = title,
                onValueChange = {
                    if (it.length <= 20) {
                        title = it
                        error = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("任务名称（最多 20 个字）") },
                placeholder = { Text("例如 背古诗、口算 20 题") },
                isError = error != null,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = pointsText,
                onValueChange = { value ->
                    pointsText = value.filter { it.isDigit() }.take(2)
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("完成可得积分（1-99）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (error != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorColor,
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = emoji,
                onValueChange = { emoji = it.take(8) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("图标（也可以自己输入）") },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "选一个常用图标",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(8.dp))
            CheckinCatalog.taskEmojis.chunked(6).forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { option ->
                        EmojiOption(
                            emoji = option,
                            selected = option == emoji,
                            modifier = Modifier.weight(1f),
                            onClick = { emoji = option },
                        )
                    }
                    repeat(6 - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FormActions(
                busy = busy,
                onCancel = onDismiss,
                onSave = {
                    val clean = title.trim()
                    val points = pointsText.toIntOrNull()
                    when {
                        clean.isEmpty() -> error = "请填写任务名称"
                        clean.length > 20 -> error = "任务名称最多 20 个字"
                        points == null || points !in 1..99 ->
                            error = "积分请填写 1-99 的整数"
                        else -> onSave(clean, points, emoji.ifBlank { "✨" })
                    }
                },
            )
        }
    }
}

@Composable
private fun FormActions(
    busy: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = onCancel,
            enabled = !busy,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("取消")
        }
        Spacer(Modifier.width(10.dp))
        Button(
            onClick = onSave,
            enabled = !busy,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text("保存")
        }
    }
}

@Composable
private fun EmojiOption(
    emoji: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) BrandPrimary.copy(alpha = 0.10f) else Color(0xFFFAFBFD))
            .border(
                1.dp,
                if (selected) BrandPrimary else DividerColor,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = emoji, fontSize = 20.sp)
    }
}

@Composable
private fun ImportDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    val context = LocalContext.current
    var raw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("恢复备份") },
        text = {
            Column {
                Text(
                    text = "会用备份内容覆盖当前所有小朋友的数据。可读取剪贴板，也可直接粘贴备份内容。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedColor,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = raw,
                    onValueChange = {
                        raw = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("把备份内容粘贴到这里") },
                    minLines = 3,
                    maxLines = 6,
                    isError = error != null,
                )
                if (error != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorColor,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "从剪贴板读取",
                    style = MaterialTheme.typography.bodySmall,
                    color = BrandPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val text = readClipboardText(context)
                            if (text.isBlank()) {
                                error = "剪贴板是空的，请手动粘贴"
                            } else {
                                raw = text
                                error = null
                            }
                        }
                        .padding(vertical = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                colors = ButtonDefaults.textButtonColors(contentColor = ErrorColor),
                onClick = {
                    val value = raw.trim()
                    if (value.isEmpty()) {
                        error = "请先粘贴备份内容"
                    } else {
                        onImport(value)
                    }
                },
            ) {
                Text("覆盖恢复")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

private fun readClipboardText(context: Context): String {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return ""
    val clip = clipboard.primaryClip ?: return ""
    if (clip.itemCount == 0) {
        return ""
    }
    return clip.getItemAt(0).coerceToText(context).toString()
}