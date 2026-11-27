package com.doraemon.toolbox.ui.auth

private val PHONE_REGEX = Regex("^1[3-9]\\d{9}$")

fun validateLogin(phone: String, password: String): String? {
    if (!PHONE_REGEX.matches(phone.trim())) {
        return "请输入正确的 11 位手机号"
    }
    if (password.isEmpty()) {
        return "请输入密码"
    }
    return null
}

fun validateRegistration(
    inviteCode: String,
    phone: String,
    password: String,
    confirmPassword: String,
    nickname: String,
): String? {
    if (inviteCode.trim().length < 4) {
        return "请输入邀请码"
    }
    if (!PHONE_REGEX.matches(phone.trim())) {
        return "请输入正确的 11 位手机号"
    }
    if (password.length < 8) {
        return "密码至少 8 位"
    }
    if (password != confirmPassword) {
        return "两次输入的密码不一致"
    }
    if (nickname.trim().length > 64) {
        return "昵称最多 64 个字符"
    }
    return null
}