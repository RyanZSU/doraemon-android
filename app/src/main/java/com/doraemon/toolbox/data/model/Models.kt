package com.doraemon.toolbox.data.model

import kotlinx.serialization.Serializable

/** Matches the backend response envelope: {code, message, data, requestId, timestamp}. */
@Serializable
data class ApiEnvelope<T>(
    val code: Int,
    val message: String,
    val data: T? = null,
    val requestId: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class UserProfile(
    val id: String,
    val phone: String? = null,
    val openid: String? = null,
    val nickname: String? = null,
    val avatarUrl: String? = null,
    val wechatId: String? = null,
    val status: String,
    val lastLoginAt: String? = null,
    val createdAt: String,
)

@Serializable
data class LoginResult(
    val accessToken: String,
    val tokenType: String,
    val expiresIn: Long,
    val isNewUser: Boolean,
    val user: UserProfile,
)

@Serializable
data class RegisterRequest(
    val inviteCode: String,
    val phone: String,
    val password: String,
    val nickname: String? = null,
)

@Serializable
data class PasswordLoginRequest(
    val phone: String,
    val password: String,
)

@Serializable
data class UpdateProfileRequest(val nickname: String)