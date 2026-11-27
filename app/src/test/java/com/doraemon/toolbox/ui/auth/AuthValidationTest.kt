package com.doraemon.toolbox.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthValidationTest {

    @Test
    fun `accepts a valid login form`() {
        assertNull(validateLogin("13800138000", "secret123"))
    }

    @Test
    fun `rejects a malformed phone`() {
        assertEquals(
            "请输入正确的 11 位手机号",
            validateLogin("12345", "secret123"),
        )
        assertEquals(
            "请输入正确的 11 位手机号",
            validateLogin("12800138000", "secret123"),
        )
    }

    @Test
    fun `requires a login password`() {
        assertEquals("请输入密码", validateLogin("13800138000", ""))
    }

    @Test
    fun `accepts a valid registration form`() {
        assertNull(
            validateRegistration(
                inviteCode = "ABCD2345",
                phone = "13800138000",
                password = "secret123",
                confirmPassword = "secret123",
                nickname = "亲戚",
            ),
        )
    }

    @Test
    fun `requires an invite code`() {
        assertEquals(
            "请输入邀请码",
            validateRegistration("", "13800138000", "secret123", "secret123", ""),
        )
    }

    @Test
    fun `requires an eight character password`() {
        assertEquals(
            "密码至少 8 位",
            validateRegistration("ABCD2345", "13800138000", "short", "short", ""),
        )
    }

    @Test
    fun `requires matching passwords`() {
        assertEquals(
            "两次输入的密码不一致",
            validateRegistration(
                "ABCD2345",
                "13800138000",
                "secret123",
                "secret124",
                "",
            ),
        )
    }

    @Test
    fun `limits the nickname length`() {
        assertEquals(
            "昵称最多 64 个字符",
            validateRegistration(
                "ABCD2345",
                "13800138000",
                "secret123",
                "secret123",
                "x".repeat(65),
            ),
        )
    }
}