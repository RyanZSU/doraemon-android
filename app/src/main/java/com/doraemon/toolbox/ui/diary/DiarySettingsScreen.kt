package com.doraemon.toolbox.ui.diary

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doraemon.toolbox.data.diary.DiaryRepository
import com.doraemon.toolbox.data.diary.DiarySessionManager
import com.doraemon.toolbox.data.diary.DiarySyncState
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor
import com.doraemon.toolbox.ui.theme.SuccessColor
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DiarySettingsScreen(
    session: DiarySessionManager,
    repository: DiaryRepository,
    onBack: () -> Unit,
    onLock: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val syncState by repository.syncState.collectAsStateWithLifecycle()

    var showKeyDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var keyBusy by remember { mutableStateOf(false) }

    val backupPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                importing = true
                message = null
                error = null
                try {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes().decodeToString() }
                            ?: throw IOException("无法读取所选文件")
                    }
                    val result = repository.importOldBackup(text)
                    message = "已导入 ${result.imported} 篇，跳过 ${result.skipped} 篇。" +
                        "请删除旧 App 导出的明文备份文件。"
                } catch (exception: Exception) {
                    error = "迁移失败：${exception.message ?: "文件格式不正确"}"
                } finally {
                    importing = false
                }
            }
        }
    }

    DiarySimpleScaffold(title = "设置与密钥", onBack = onBack, scrollable = true) {
        SettingsCard("云端加密备份") {
            Text(
                text = syncStatus(syncState),
                style = MaterialTheme.typography.bodyMedium,
                color = when (syncState) {
                    is DiarySyncState.Failed -> ErrorColor
                    is DiarySyncState.Synced -> SuccessColor
                    else -> MutedColor
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "保存时先写入本机加密文件，再同步到服务器。服务器只保存密文，无法读取内容。",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { session.syncNow() },
                enabled = syncState !is DiarySyncState.Syncing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("立即同步")
            }
        }

        SettingsCard("加密密钥") {
            Text(
                text = "这是解密云端备份的唯一密钥。服务器没有它的副本，丢失后无法恢复已加密的日记。",
                style = MaterialTheme.typography.bodySmall,
                color = ErrorColor,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showKeyDialog = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = !keyBusy,
            ) {
                Text("查看并复制密钥")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showImportDialog = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = !keyBusy,
            ) {
                if (keyBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("导入其他加密密钥")
                }
            }
        }

        SettingsCard("迁移旧日记") {
            Text(
                text = "旧日记 App 的数据无法直接读取。请先在旧 App 右上角菜单选择「导出备份」，" +
                    "再在这里选择导出的 JSON 文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "旧备份是明文文件，导入完成后请立即删除。",
                style = MaterialTheme.typography.bodySmall,
                color = ErrorColor,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    backupPicker.launch(
                        arrayOf(
                            "application/json",
                            "text/plain",
                            "application/octet-stream",
                        ),
                    )
                },
                enabled = !importing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (importing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("选择旧日记备份 JSON")
                }
            }
        }

        SettingsCard("安全") {
            Text(
                text = "退到后台或离开日记页后会自动锁定，需要重新验证指纹。",
                style = MaterialTheme.typography.bodySmall,
                color = MutedColor,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onLock,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("立即锁定日记")
            }
        }

        message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = SuccessColor,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorColor,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }

    if (showKeyDialog) {
        val keyText = session.currentKeyText() ?: "—"
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            title = { Text("加密密钥") },
            text = {
                Column {
                    Text(
                        text = "请把密钥保存到密码管理器或其他安全的地方，不要发送给他人。",
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorColor,
                    )
                    Spacer(Modifier.height(10.dp))
                    SelectionContainer {
                        Text(
                            text = keyText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = HeadingColor,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        copyKey(context, keyText)
                        showKeyDialog = false
                        message = "密钥已复制"
                    },
                ) {
                    Text("复制")
                }
            },
            dismissButton = {
                TextButton(onClick = { showKeyDialog = false }) {
                    Text("关闭")
                }
            },
        )
    }

    if (showImportDialog) {
        DiaryKeyImportDialog(
            onDismiss = { showImportDialog = false },
            onConfirm = { key ->
                showImportDialog = false
                if (activity == null) {
                    error = "无法获取当前界面，请重试"
                } else {
                    error = null
                    message = null
                    keyBusy = true
                    session.importKeyWhileUnlocked(
                        activity = activity,
                        keyText = key,
                        onError = {
                            error = it
                            keyBusy = false
                        },
                        onSuccess = {
                            message = "密钥已切换，本地日记已用新密钥重新加密"
                            keyBusy = false
                        },
                    )
                }
            },
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = HeadingColor,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

private fun syncStatus(state: DiarySyncState): String = when (state) {
    DiarySyncState.Idle -> "尚未同步"
    DiarySyncState.Syncing -> "正在同步…"
    is DiarySyncState.Synced -> "云端已备份 · ${formatTime(state.at)}"
    is DiarySyncState.Failed -> state.message
}

private fun copyKey(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
        as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("日记加密密钥", text))
}