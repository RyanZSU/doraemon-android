package com.doraemon.toolbox.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.doraemon.toolbox.data.model.LoginResult
import com.doraemon.toolbox.data.model.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.sessionDataStore by preferencesDataStore(name = "session")

/**
 * Persists the JWT and the last known profile in app-private storage. The
 * backend remains the source of truth: [AuthRepository.restoreSession] always
 * re-validates with GET /users/me before trusting the cached profile.
 */
class SessionStore(context: Context) {
    private val store = context.applicationContext.sessionDataStore
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    suspend fun token(): String? = store.data.first()[Keys.TOKEN]

    suspend fun user(): UserProfile? = store.data.first()[Keys.USER]?.let { raw ->
        runCatching { json.decodeFromString<UserProfile>(raw) }.getOrNull()
    }

    suspend fun save(login: LoginResult) {
        store.edit { prefs ->
            prefs[Keys.TOKEN] = login.accessToken
            prefs[Keys.USER] = json.encodeToString(login.user)
        }
    }

    suspend fun saveUser(user: UserProfile) {
        store.edit { prefs ->
            prefs[Keys.USER] = json.encodeToString(user)
        }
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }

    private object Keys {
        val TOKEN = stringPreferencesKey("access_token")
        val USER = stringPreferencesKey("user_profile")
    }
}