package com.doraemon.toolbox.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.ui.formatDate
import com.doraemon.toolbox.ui.maskPhone
import com.doraemon.toolbox.ui.theme.AppBackground
import com.doraemon.toolbox.ui.theme.BrandPrimary
import com.doraemon.toolbox.ui.theme.CardBackground
import com.doraemon.toolbox.ui.theme.DividerColor
import com.doraemon.toolbox.ui.theme.ErrorColor
import com.doraemon.toolbox.ui.theme.HeadingColor
import com.doraemon.toolbox.ui.theme.MutedColor

@Composable
fun ProfileScreen(
    gateway: AuthGateway,
    fallbackUser: UserProfile,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
) {
    val profileViewModel: ProfileViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ProfileViewModel(gateway) }
        },
    )
    val state by profileViewModel.state.collectAsStateWithLifecycle()
    val user = state.user ?: fallbackUser
    val displayName = user.nickname?.takeIf { it.isNotBlank() } ?: "百宝箱主人"
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.expired) {
        if (state.expired) {
            onSignOut()
        }
    }

    Scaffold(containerColor = AppBackground) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .padding(horizontal = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                Text(
                    text = "‹",
                    fontSize = 32.sp,
                    color = HeadingColor,
                    modifier = Modifier
                        .clickable(onClick = onBack)
                        .padding(end = 14.dp),
                )
                Text(
                    text = "我的",
                    style = MaterialTheme.typography.titleLarge,
                    color = HeadingColor,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = CardBackground),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .background(
                                    BrandPrimary.copy(alpha = 0.12f),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = displayName.firstOrNull()?.toString() ?: "百",
                                color = BrandPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.size(14.dp))
                        Column {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = HeadingColor,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (user.status == "active") "已登录" else "账号已停用",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (user.status == "active") {
                                    Color(0xFF21A675)
                                } else {
                                    ErrorColor
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = DividerColor)

                    InfoRow("手机号", maskPhone(user.phone))
                    InfoRow("昵称", user.nickname ?: "—")
                    InfoRow("账号状态", if (user.status == "active") "正常" else "已停用")
                    InfoRow("注册时间", formatDate(user.createdAt))
                    InfoRow("最近登录", formatDate(user.lastLoginAt))
                    InfoRow("账号 ID", user.id.take(8) + "…")
                }
            }

            if (state.error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.error ?: "",
                    color = ErrorColor,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.weight(1f))

            OutlinedButton(
                onClick = { showSignOutDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = ErrorColor,
                ),
            ) {
                Text("退出登录")
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("退出登录") },
            text = { Text("退出后需要重新输入手机号和密码。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                ) {
                    Text("退出")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedColor,
        )
        Text(
            text = value,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = HeadingColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}