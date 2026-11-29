package com.doraemon.toolbox.data.diary

import android.content.Context
import androidx.fragment.app.FragmentActivity
import com.doraemon.toolbox.data.api.ApiException
import com.doraemon.toolbox.data.auth.SessionStore
import com.doraemon.toolbox.data.model.DiaryOverview
import com.doraemon.toolbox.data.model.EncryptedBlob
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DiarySessionState {
    data object Idle : DiarySessionState
    data object Checking : DiarySessionState
    data object Locked : DiarySessionState
    data object NeedsSetup : DiarySessionState
    data object NeedsKeyImport : DiarySessionState
    data class Unlocked(val repository: DiaryRepository) : DiarySessionState
    data class Error(val message: String) : DiarySessionState
}

/**
 * Owns the diary key lifecycle: biometric unlock, first-time key creation,
 * key import, locking, and the in-memory repository. One instance lives in the
 * app container so the lock survives navigation.
 */
class DiarySessionManager(
    private val appContext: Context,
    private val remote: DiaryRemoteGateway,
    private val sessionStore: SessionStore,
    private val keyStore: DiaryKeyStorage,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<DiarySessionState>(DiarySessionState.Idle)
    val state: StateFlow<DiarySessionState> = _state.asStateFlow()

    private var userId: String? = null

    @Volatile
    private var authInFlight = false

    @Volatile
    private var lockPending = false

    /**
     * Called when the diary tool is opened. If this device already has a
     * wrapped key it goes straight to the lock screen; otherwise it asks the
     * server whether an encrypted vault already exists.
     */
    suspend fun prepare() = withContext(Dispatchers.Main) {
        val uid = sessionStore.user()?.id
        if (uid == null) {
            _state.value = DiarySessionState.Error("登录状态异常，请重新登录")
            return@withContext
        }

        if (userId != null && userId != uid) {
            userId = null
            doLock()
        }
        userId = uid

        val current = _state.value
        if (current is DiarySessionState.Unlocked ||
            current is DiarySessionState.Locked
        ) {
            return@withContext
        }

        _state.value = DiarySessionState.Checking
        if (keyStore.hasKey(uid)) {
            _state.value = DiarySessionState.Locked
            return@withContext
        }

        // Encrypted files but no wrapped key: creating a fresh key would make
        // them unreadable, so require importing the original key instead.
        val hasLocalFiles = File(
            appContext.filesDir,
            "diary/$uid/entries.enc",
        ).exists()
        if (hasLocalFiles) {
            _state.value = DiarySessionState.NeedsKeyImport
            return@withContext
        }

        try {
            val overview = withContext(Dispatchers.IO) { remote.overview() }
            _state.value = if (overview.keyCheck == null) {
                DiarySessionState.NeedsSetup
            } else {
                DiarySessionState.NeedsKeyImport
            }
        } catch (error: ApiException) {
            _state.value = DiarySessionState.Error(
                error.message ?: "无法检查服务器上的日记",
            )
        } catch (error: Exception) {
            _state.value = DiarySessionState.Error("无法检查服务器上的日记")
        }
    }

    fun unlock(activity: FragmentActivity, onError: (String) -> Unit) {
        if (authInFlight) return
        val uid = userId ?: return
        val wrapped = keyStore.wrappedKey(uid)
        if (wrapped == null) {
            onError("本机没有保存的日记密钥，请导入备份密钥")
            return
        }
        val cipher = try {
            DiaryKeystore.decryptionCipher(wrapped.iv)
        } catch (error: Exception) {
            onError("无法初始化安全环境：${error.message ?: "Keystore 不可用"}")
            return
        }

        authInFlight = true
        lockPending = false
        DiaryBiometricPrompt.authenticate(
            activity = activity,
            cipher = cipher,
            title = "解锁日记",
            subtitle = "验证指纹或锁屏密码以打开加密日记",
            onSuccess = { authedCipher ->
                authInFlight = false
                if (lockPending) {
                    lockPending = false
                    scope.launch { doLock() }
                } else {
                    scope.launch {
                        completeUnlock(uid, wrapped, authedCipher, onError)
                    }
                }
            },
            onFailure = { failure ->
                authInFlight = false
                if (lockPending) {
                    lockPending = false
                    scope.launch { doLock() }
                }
                onError(failure.message)
            },
        )
    }

    /** Called after the user has confirmed they saved the newly generated key. */
    fun activateNewKey(
        activity: FragmentActivity,
        candidate: ByteArray,
        onError: (String) -> Unit,
    ) {
        if (authInFlight) return
        val uid = userId ?: return
        val cipher = try {
            DiaryKeystore.encryptionCipher()
        } catch (error: Exception) {
            onError("无法初始化安全环境：${error.message ?: "Keystore 不可用"}")
            return
        }

        authInFlight = true
        DiaryBiometricPrompt.authenticate(
            activity = activity,
            cipher = cipher,
            title = "启用日记加密",
            subtitle = "验证指纹以保存新生成的加密密钥",
            onSuccess = { authedCipher ->
                authInFlight = false
                scope.launch {
                    completeNewKey(uid, candidate, authedCipher, onError)
                }
            },
            onFailure = { failure ->
                authInFlight = false
                onError(failure.message)
            },
        )
    }

    /** Import flow for a device that has no local key yet. */
    fun importKeyFromLock(
        activity: FragmentActivity,
        keyText: String,
        onError: (String) -> Unit,
    ) {
        if (authInFlight) return
        val uid = userId ?: return
        val newKey = DiaryCrypto.decodeKey(keyText)
        if (newKey == null) {
            onError("密钥格式不正确（应为 32 字节 Base64）")
            return
        }

        scope.launch {
            val overview = try {
                withContext(Dispatchers.IO) { remote.overview() }
            } catch (error: Exception) {
                DiaryCrypto.wipe(newKey)
                onError("需要联网验证加密密钥")
                return@launch
            }
            if (overview.keyCheck != null &&
                !DiaryCrypto.verifyKeyCheck(newKey, overview.keyCheck)
            ) {
                DiaryCrypto.wipe(newKey)
                onError("密钥不正确，无法解密服务器上已有的日记")
                return@launch
            }

            val cipher = try {
                DiaryKeystore.encryptionCipher()
            } catch (error: Exception) {
                DiaryCrypto.wipe(newKey)
                onError("无法初始化安全环境")
                return@launch
            }
            authInFlight = true
            DiaryBiometricPrompt.authenticate(
                activity = activity,
                cipher = cipher,
                title = "导入加密密钥",
                subtitle = "验证指纹以保存导入的密钥",
                onSuccess = { authedCipher ->
                    authInFlight = false
                    scope.launch {
                        completeImportedKey(
                            uid = uid,
                            newKey = newKey,
                            overview = overview,
                            authedCipher = authedCipher,
                            onError = onError,
                        )
                    }
                },
                onFailure = { failure ->
                    authInFlight = false
                    DiaryCrypto.wipe(newKey)
                    onError(failure.message)
                },
            )
        }
    }

    /** Import flow from the settings screen while the diary is unlocked. */
    fun importKeyWhileUnlocked(
        activity: FragmentActivity,
        keyText: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit = {},
    ) {
        if (authInFlight) return
        val repo = (_state.value as? DiarySessionState.Unlocked)?.repository
            ?: return
        val uid = userId ?: return
        val newKey = DiaryCrypto.decodeKey(keyText)
        if (newKey == null) {
            onError("密钥格式不正确（应为 32 字节 Base64）")
            return
        }
        if (DiaryCrypto.encodeKey(newKey) == repo.currentKeyText()) {
            DiaryCrypto.wipe(newKey)
            onError("这已经是当前使用的密钥")
            return
        }

        scope.launch {
            val overview = try {
                withContext(Dispatchers.IO) { remote.overview() }
            } catch (error: Exception) {
                DiaryCrypto.wipe(newKey)
                onError("需要联网验证加密密钥")
                return@launch
            }
            if (overview.keyCheck != null &&
                !DiaryCrypto.verifyKeyCheck(newKey, overview.keyCheck)
            ) {
                DiaryCrypto.wipe(newKey)
                onError("密钥不正确，无法解密服务器上已有的日记")
                return@launch
            }

            val cipher = try {
                DiaryKeystore.encryptionCipher()
            } catch (error: Exception) {
                DiaryCrypto.wipe(newKey)
                onError("无法初始化安全环境")
                return@launch
            }
            authInFlight = true
            DiaryBiometricPrompt.authenticate(
                activity = activity,
                cipher = cipher,
                title = "导入加密密钥",
                subtitle = "验证指纹以切换日记密钥",
                onSuccess = { authedCipher ->
                    authInFlight = false
                    scope.launch {
                        completeKeySwitch(
                            uid = uid,
                            repo = repo,
                            newKey = newKey,
                            overview = overview,
                            authedCipher = authedCipher,
                            onError = onError,
                            onSuccess = onSuccess,
                        )
                    }
                },
                onFailure = { failure ->
                    authInFlight = false
                    DiaryCrypto.wipe(newKey)
                    onError(failure.message)
                },
            )
        }
    }

    fun lock() {
        if (authInFlight) {
            lockPending = true
            return
        }
        val repo = (_state.value as? DiarySessionState.Unlocked)?.repository
        _state.value = lockedState()
        scope.launch { repo?.close() }
    }

    fun syncNow() {
        val repo = (_state.value as? DiarySessionState.Unlocked)?.repository
            ?: return
        scope.launch { repo.sync() }
    }

    fun currentKeyText(): String? =
        (_state.value as? DiarySessionState.Unlocked)?.repository?.currentKeyText()

    private suspend fun completeUnlock(
        uid: String,
        wrapped: WrappedDiaryKey,
        authedCipher: javax.crypto.Cipher,
        onError: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val key = try {
            authedCipher.doFinal(wrapped.cipherText)
        } catch (error: Exception) {
            notifyError(onError, "无法解密本机保存的日记密钥")
            return@withContext
        }

        val localCheck = keyStore.localKeyCheck(uid)
            ?: DiaryCrypto.createKeyCheck(key).also {
                keyStore.saveLocalKeyCheck(uid, it)
            }
        if (!DiaryCrypto.verifyKeyCheck(key, localCheck)) {
            DiaryCrypto.wipe(key)
            notifyError(onError, "本地密钥校验失败，请导入备份密钥")
            return@withContext
        }

        openRepository(uid, key, localCheck, onError)
    }

    private suspend fun completeNewKey(
        uid: String,
        candidate: ByteArray,
        authedCipher: javax.crypto.Cipher,
        onError: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val wrapped = try {
            authedCipher.doFinal(candidate)
        } catch (error: Exception) {
            DiaryCrypto.wipe(candidate)
            notifyError(onError, "无法保存密钥")
            return@withContext
        }
        val keyCheck = DiaryCrypto.createKeyCheck(candidate)

        try {
            remote.putVault(keyCheck)
        } catch (error: ApiException) {
            if (error.code == 409) {
                DiaryCrypto.wipe(candidate)
                notifyError(onError, "服务器已存在日记密钥，请改为导入原有密钥")
                return@withContext
            }
            // Offline or transient: keep the local key and create the vault later.
        } catch (error: Exception) {
            // Same as above: local-first setup is still useful offline.
        }

        if (!keyStore.saveWrappedKey(uid, authedCipher.iv, wrapped) ||
            !keyStore.saveLocalKeyCheck(uid, keyCheck)
        ) {
            DiaryCrypto.wipe(candidate)
            notifyError(onError, "无法保存密钥")
            return@withContext
        }
        openRepository(uid, candidate, keyCheck, onError)
    }

    private suspend fun completeImportedKey(
        uid: String,
        newKey: ByteArray,
        overview: DiaryOverview,
        authedCipher: javax.crypto.Cipher,
        onError: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val wrapped = try {
            authedCipher.doFinal(newKey)
        } catch (error: Exception) {
            DiaryCrypto.wipe(newKey)
            notifyError(onError, "无法保存密钥")
            return@withContext
        }
        val keyCheck = DiaryCrypto.createKeyCheck(newKey)

        val store = FileDiaryStore(appContext.filesDir, uid, newKey)
        val repository = DiaryRepository(store, remote, newKey, keyCheck)
        try {
            repository.open()
        } catch (error: Exception) {
            DiaryCrypto.wipe(newKey)
            notifyError(onError, "本地已有日记无法用该密钥解密")
            return@withContext
        }

        if (overview.keyCheck == null) {
            try {
                remote.putVault(keyCheck)
            } catch (error: ApiException) {
                if (error.code == 409) {
                    DiaryCrypto.wipe(newKey)
                    notifyError(onError, "服务器已存在其他日记密钥")
                    return@withContext
                }
            }
        }

        if (!keyStore.saveWrappedKey(uid, authedCipher.iv, wrapped) ||
            !keyStore.saveLocalKeyCheck(uid, keyCheck)
        ) {
            notifyError(onError, "无法保存密钥")
            return@withContext
        }

        _state.value = DiarySessionState.Unlocked(repository)
        repository.sync()
    }

    private suspend fun completeKeySwitch(
        uid: String,
        repo: DiaryRepository,
        newKey: ByteArray,
        overview: DiaryOverview,
        authedCipher: javax.crypto.Cipher,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) = withContext(Dispatchers.IO) {
        val wrapped = try {
            authedCipher.doFinal(newKey)
        } catch (error: Exception) {
            DiaryCrypto.wipe(newKey)
            notifyError(onError, "无法保存密钥")
            return@withContext
        }
        val keyCheck = DiaryCrypto.createKeyCheck(newKey)

        val applied = repo.changeKey(newKey, keyCheck, overview)
        if (!applied) {
            DiaryCrypto.wipe(newKey)
            notifyError(onError, "导入失败：密钥与服务器上的日记不匹配")
            return@withContext
        }
        DiaryCrypto.wipe(newKey)

        withContext(Dispatchers.Main) { onSuccess() }

        if (!keyStore.saveWrappedKey(uid, authedCipher.iv, wrapped) ||
            !keyStore.saveLocalKeyCheck(uid, keyCheck)
        ) {
            notifyError(onError, "密钥已切换，但本地保存失败，请立即备份新密钥")
        }
    }

    private suspend fun openRepository(
        uid: String,
        key: ByteArray,
        keyCheck: EncryptedBlob,
        onError: (String) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val store = FileDiaryStore(appContext.filesDir, uid, key)
        val repository = DiaryRepository(store, remote, key, keyCheck)
        try {
            repository.open()
        } catch (error: Exception) {
            DiaryCrypto.wipe(key)
            notifyError(onError, "本地日记无法解密，请确认使用的是正确密钥")
            return@withContext
        }

        _state.value = DiarySessionState.Unlocked(repository)
        repository.sync()
    }

    private suspend fun doLock() {
        val repo = (_state.value as? DiarySessionState.Unlocked)?.repository
        _state.value = lockedState()
        repo?.close()
    }

    private fun lockedState(): DiarySessionState {
        val uid = userId
        return if (uid != null && keyStore.hasKey(uid)) {
            DiarySessionState.Locked
        } else {
            DiarySessionState.Idle
        }
    }

    private suspend fun notifyError(
        onError: (String) -> Unit,
        message: String,
    ) = withContext(Dispatchers.Main) { onError(message) }
}