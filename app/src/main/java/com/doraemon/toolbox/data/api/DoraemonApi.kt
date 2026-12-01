package com.doraemon.toolbox.data.api

import com.doraemon.toolbox.data.checkin.CheckinRemoteSnapshot
import com.doraemon.toolbox.data.checkin.SaveCheckinBackupRequest
import com.doraemon.toolbox.data.checkin.SaveCheckinBackupResult
import com.doraemon.toolbox.data.model.ApiEnvelope
import com.doraemon.toolbox.data.model.AttendanceMonth
import com.doraemon.toolbox.data.model.BulkDiaryEntriesBody
import com.doraemon.toolbox.data.model.DiaryBulkResult
import com.doraemon.toolbox.data.model.DiaryDeleteResult
import com.doraemon.toolbox.data.model.DiaryOverview
import com.doraemon.toolbox.data.model.DiaryUpsertResult
import com.doraemon.toolbox.data.model.DiaryVaultResult
import com.doraemon.toolbox.data.model.EncryptedBlob
import com.doraemon.toolbox.data.model.LoginResult
import com.doraemon.toolbox.data.model.PasswordLoginRequest
import com.doraemon.toolbox.data.model.RegisterRequest
import com.doraemon.toolbox.data.model.UpdateAttendanceRequest
import com.doraemon.toolbox.data.model.UpdateProfileRequest
import com.doraemon.toolbox.data.model.UserProfile
import com.doraemon.toolbox.data.pomodoro.PomodoroRemoteSnapshot
import com.doraemon.toolbox.data.pomodoro.SavePomodoroBackupRequest
import com.doraemon.toolbox.data.pomodoro.SavePomodoroBackupResult
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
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

    @PATCH("users/me")
    suspend fun updateProfile(
        @Header("Authorization") authorization: String,
        @Body body: UpdateProfileRequest,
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

    @GET("diary")
    suspend fun diaryOverview(
        @Header("Authorization") authorization: String,
    ): Response<ApiEnvelope<DiaryOverview>>

    @PUT("diary/vault")
    suspend fun putDiaryVault(
        @Header("Authorization") authorization: String,
        @Body body: EncryptedBlob,
    ): Response<ApiEnvelope<DiaryVaultResult>>

    @PUT("diary/entries")
    suspend fun putDiaryEntries(
        @Header("Authorization") authorization: String,
        @Body body: BulkDiaryEntriesBody,
    ): Response<ApiEnvelope<DiaryBulkResult>>

    @PUT("diary/entries/{clientId}")
    suspend fun putDiaryEntry(
        @Header("Authorization") authorization: String,
        @Path("clientId") clientId: String,
        @Body body: EncryptedBlob,
    ): Response<ApiEnvelope<DiaryUpsertResult>>

    @DELETE("diary/entries/{clientId}")
    suspend fun deleteDiaryEntry(
        @Header("Authorization") authorization: String,
        @Path("clientId") clientId: String,
    ): Response<ApiEnvelope<DiaryDeleteResult>>

    @GET("checkin")
    suspend fun checkinBackup(
        @Header("Authorization") authorization: String,
    ): Response<ApiEnvelope<CheckinRemoteSnapshot>>

    @PUT("checkin")
    suspend fun saveCheckinBackup(
        @Header("Authorization") authorization: String,
        @Body body: SaveCheckinBackupRequest,
    ): Response<ApiEnvelope<SaveCheckinBackupResult>>

    @GET("pomodoro")
    suspend fun pomodoroBackup(
        @Header("Authorization") authorization: String,
    ): Response<ApiEnvelope<PomodoroRemoteSnapshot>>

    @PUT("pomodoro")
    suspend fun savePomodoroBackup(
        @Header("Authorization") authorization: String,
        @Body body: SavePomodoroBackupRequest,
    ): Response<ApiEnvelope<SavePomodoroBackupResult>>
}
