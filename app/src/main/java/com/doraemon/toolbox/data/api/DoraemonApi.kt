package com.doraemon.toolbox.data.api

import com.doraemon.toolbox.data.model.ApiEnvelope
import com.doraemon.toolbox.data.model.AttendanceMonth
import com.doraemon.toolbox.data.model.LoginResult
import com.doraemon.toolbox.data.model.PasswordLoginRequest
import com.doraemon.toolbox.data.model.RegisterRequest
import com.doraemon.toolbox.data.model.UpdateAttendanceRequest
import com.doraemon.toolbox.data.model.UserProfile
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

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

    @GET("attendance/{month}")
    suspend fun attendanceMonth(
        @Header("Authorization") authorization: String,
        @Path("month") month: String,
    ): Response<ApiEnvelope<AttendanceMonth>>

    @PUT("attendance/{date}")
    suspend fun setAttendance(
        @Header("Authorization") authorization: String,
        @Path("date") date: String,
        @Body body: UpdateAttendanceRequest,
    ): Response<ApiEnvelope<AttendanceMonth>>

    @DELETE("attendance/{date}")
    suspend fun resetAttendance(
        @Header("Authorization") authorization: String,
        @Path("date") date: String,
    ): Response<ApiEnvelope<AttendanceMonth>>
}