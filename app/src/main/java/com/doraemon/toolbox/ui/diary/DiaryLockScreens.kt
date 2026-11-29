package com.doraemon.toolbox.ui.diary

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.doraemon.toolbox.data.diary.DiaryCrypto
import com.doraemon.toolbox.ui.theme.AppBackground
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor

@Composable
fun DiaryLockScreen(
    activity: FragmentActivity?,
    onUnlock: (FragmentActivity, (String) -> Unit) -> Unit,
    onImport: (FragmentActivity, String, (String) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    var error by remember { mutableStateOf<String?>(null) }
    var showImport by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    DiarySimpleScaffold(title = "日记", onBack = onBack) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .background(
                            BrandPrimary.copy(alpha = 0.12f),
                            RoundedCornerShape(24.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = BrandPrimary,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "日记已加密",
                    style = MaterialTheme.typography.titleLarge,
                    color = HeadingColor,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "验证指纹或锁屏密码后查看",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedColor,
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = {
                        if (activity == null) {
                            error = "无法获取当前界面，请重试"
                        } else {
                            error = null
                            busy = true
                            onUnlock(activity) {
                                error = it
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    enabled = !busy,
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text("使用指纹 / 锁屏密码解锁")
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { showImport = true }) {
                    Text("无法解锁？导入备份密钥")
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (showImport) {
        DiaryKeyImportDialog(
            onDismiss = { showImport = false },
            onConfirm = { key ->
                showImport = false
                if (activity == null) {
                    error = "无法获取当前界面，请重试"
                } else {
                    error = null
                    busy = true
                    onImport(activity, key) {
                        error = it
                        busy = false
                    }
                }
            },
        )
    }
}

@Composable
fun DiarySetupScreen(
    activity: FragmentActivity?,
    onActivate: (FragmentActivity, ByteArray, (String) -> Unit) -> Unit,
    onImport: (FragmentActivity, String, (String) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val candidate = remember { DiaryCrypto.generateKey() }
    val keyText = remember(candidate) { DiaryCrypto.encodeKey(candidate) }
    var saved by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    DiarySimpleScaffold(title = "启用加密日记", onBack = onBack, scrollable = true) {
        Text(
            text = "首次使用会生成一把随机 256-bit 加密密钥。日记在本机加密，上传到服务器时仍是密文；服务器无法看到内容。",
            style = MaterialTheme.typography.bodyMedium,
            color = HeadingColor,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "这把密钥是恢复云端日记的唯一凭证。请立即复制并保存到安全的地方；丢失后加密日记无法恢复。",
            style = MaterialTheme.typography.bodyMedium,
            color = ErrorColor,
        )
        Spacer(Modifier.height(16.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = CardBackground),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = "加密密钥（Base64）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedColor,
                )
                Spacer(Modifier.height(8.dp))
                SelectionContainer {
                    Text(
                        text = keyText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = HeadingColor,
                    )
                }
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = {
                        copyToClipboard(context, keyText)
                        copied = true
                    },
                ) {
                    Text(if (copied) "已复制" else "复制密钥")
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saved, onCheckedChange = { saved = it })
            Text(
                text = "我已安全保存这把密钥",
                style = MaterialTheme.typography.bodyMedium,
                color = HeadingColor,
            )
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (activity == null) {
                    error = "无法获取当前界面，请重试"
                    return@Button
                }
                error = null
                busy = true
                onActivate(activity, candidate) {
                    error = it
                    busy = false
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            enabled = saved && !busy,
            shape = RoundedCornerShape(14.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text("指纹确认并启用")
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { showImport = true }, enabled = !busy) {
            Text("已有备份密钥？导入")
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorColor,
            )
        }
    }

    if (showImport) {
        DiaryKeyImportDialog(
            onDismiss = { showImport = false },
            onConfirm = { key ->
                showImport = false
                if (activity == null) {
                    error = "无法获取当前界面，请重试"
                } else {
                    error = null
                    busy = true
                    onImport(activity, key) {
                        error = it
                        busy = false
                    }
                }
            },
        )
    }
}

@Composable
fun DiaryImportKeyScreen(
    activity: FragmentActivity?,
    onImport: (FragmentActivity, String, (String) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    var keyText by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val context = LocalContext.current

    DiarySimpleScaffold(title = "导入加密密钥", onBack = onBack, scrollable = true) {
        Text(
            text = "检测到已有加密日记（本机或服务器），但本机没有保存密钥。请输入之前备份的加密密钥来恢复。",
            style = MaterialTheme.typography.bodyMedium,
            color = HeadingColor,
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = keyText,
            onValueChange = { keyText = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("加密密钥") },
            placeholder = { Text("Base64，32 字节") },
            minLines = 2,
        )
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(
                onClick = {
                    val pasted = readClipboard(context)
                    if (pasted != null) keyText = pasted
                },
            ) {
                Text("从剪贴板粘贴")
            }
        }
        Button(
            onClick = {
                if (activity == null) {
                    error = "无法获取当前界面，请重试"
                    return@Button
                }
                error = null
                busy = true
                onImport(activity, keyText) {
                    error = it
                    busy = false
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            enabled = keyText.isNotBlank() && !busy,
            shape = RoundedCornerShape(14.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text("导入并解锁")
            }
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorColor,
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "密钥丢失后，服务器上的加密日记无法恢复。",
            style = MaterialTheme.typography.bodySmall,
            color = MutedColor,
        )
    }
}

@Composable
fun DiaryLoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = BrandPrimary)
    }
}

@Composable
fun DiaryErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    DiarySimpleScaffold(title = "日记", onBack = onBack) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ErrorColor,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onRetry) {
                    Text("重试")
                }
            }
        }
    }
}

@Composable
internal fun DiarySimpleScaffold(
    title: String,
    onBack: () -> Unit,
    scrollable: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(containerColor = AppBackground) { scaffoldPadding ->
        val base = Modifier
            .fillMaxSize()
            .padding(scaffoldPadding)
        val modifier = if (scrollable) {
            base.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
        } else {
            base.padding(horizontal = 24.dp)
        }
        Column(modifier = modifier) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                Text(
                    text = "‹",
                    fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                    color = HeadingColor,
                    modifier = Modifier
                        .clickable(onClick = onBack)
                        .padding(end = 14.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = HeadingColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun DiaryKeyImportDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var keyText by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入加密密钥") },
        text = {
            Column {
                Text(
                    text = "输入之前保存的 Base64 加密密钥。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedColor,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = keyText,
                    onValueChange = { keyText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Base64，32 字节") },
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(keyText) },
                enabled = keyText.isNotBlank(),
            ) {
                Text("导入")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
        as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("日记加密密钥", text))
}

private fun readClipboard(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
        as ClipboardManager
    return clipboard.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        ?.takeIf { it.isNotBlank() }
}