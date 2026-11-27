package com.doraemon.toolbox.ui

fun maskPhone(phone: String?): String {
    if (phone.isNullOrBlank() || phone.length < 7) {
        return "未绑定手机号"
    }
    return phone.substring(0, 3) + "****" + phone.substring(phone.length - 4)
}

fun formatDate(iso: String?): String = iso?.take(10) ?: "—"