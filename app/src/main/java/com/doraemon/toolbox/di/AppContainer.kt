package com.doraemon.toolbox.di

import android.content.Context
import com.doraemon.toolbox.BuildConfig
import com.doraemon.toolbox.data.api.ApiClient
import com.doraemon.toolbox.data.auth.AuthGateway
import com.doraemon.toolbox.data.auth.AuthRepository
import com.doraemon.toolbox.data.auth.SessionStore

/** Manual dependency container; small enough that Hilt would be overkill. */
class AppContainer(context: Context) {
    private val sessionStore = SessionStore(context)
    private val api = ApiClient.create(BuildConfig.API_BASE_URL)

    val authRepository: AuthGateway = AuthRepository(api, sessionStore)
}