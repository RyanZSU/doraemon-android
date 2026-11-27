package com.doraemon.toolbox.ui.auth

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.ui.theme.MutedColor

@Composable
fun RegisterScreen(
    viewModel: AuthViewModel,
    onBack: () -> Unit,
    onLoggedIn: (UserProfile) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var inviteCode by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }

    AuthScreenContainer {
        AuthHeader(
            title = "注册账号",
            subtitle = "输入邀请码，创建你的账号",
        )
        Spacer(Modifier.height(32.dp))

        FormCard {
            OutlinedTextField(
                value = inviteCode,
                onValueChange = { inviteCode = it.uppercase() },
                label = { Text("邀请码") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("手机号") },
                singleLine = true,
                keyboardOptions = phoneKeyboardOptions(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码（至少 8 位）") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = passwordKeyboardOptions(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = { Text("确认密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = passwordKeyboardOptions(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                label = { Text("昵称（选填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            FormError(state.error)
            Spacer(Modifier.height(20.dp))

            PrimaryButton(text = "注册并登录", loading = state.loading) {
                viewModel.register(
                    inviteCode = inviteCode,
                    phone = phone,
                    password = password,
                    confirmPassword = confirmPassword,
                    nickname = nickname,
                    onSuccess = onLoggedIn,
                )
            }
            TextButton(
                onClick = {
                    viewModel.clearError()
                    onBack()
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("已有账号，去登录")
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = "手机号用于登录，请填写自己常用的号码",
            style = MaterialTheme.typography.bodySmall,
            color = MutedColor,
        )
    }
}