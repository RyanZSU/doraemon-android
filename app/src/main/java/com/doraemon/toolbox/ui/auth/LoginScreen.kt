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
fun LoginScreen(
    viewModel: AuthViewModel,
    onRegister: () -> Unit,
    onLoggedIn: (UserProfile) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    AuthScreenContainer {
        AuthHeader(
            title = "登录百宝箱",
            subtitle = "用手机号和密码登录",
        )
        Spacer(Modifier.height(32.dp))

        FormCard {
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
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = passwordKeyboardOptions(),
                modifier = Modifier.fillMaxWidth(),
            )

            FormError(state.error)
            Spacer(Modifier.height(20.dp))

            PrimaryButton(text = "登录", loading = state.loading) {
                viewModel.login(phone, password, onLoggedIn)
            }
            TextButton(
                onClick = {
                    viewModel.clearError()
                    onRegister()
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("我有邀请码，去注册")
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = "邀请码由家人朋友提供，仅用于第一次注册",
            style = MaterialTheme.typography.bodySmall,
            color = MutedColor,
        )
    }
}