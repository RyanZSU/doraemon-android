package com.doraemon.toolbox.data.api

import com.doraemon.toolbox.data.model.ApiEnvelope
import com.doraemon.toolbox.data.model.LoginResult
import com.doraemon.toolbox.data.model.PasswordLoginRequest
import com.doraemon.toolbox.data.model.RegisterRequest
import com.doraemon.toolbox.data.model.UserProfile
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

interface DoraemonApi {
    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): Response<ApiEnvelope<LoginResult>>

    @POST("auth/password-login")
    suspend fun passwordLogin(
        @Body body: PasswordLoginRequest,
    ): Response<ApiEnvelope<LoginResult>>

    @GET("users/me")
    suspend fun me(
        @Header("Authorization") authorization: String,
    ): Response<ApiEnvelope<UserProfile>>
}