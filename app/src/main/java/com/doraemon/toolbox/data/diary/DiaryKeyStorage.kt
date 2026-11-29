package com.doraemon.toolbox.data.diary

import android.content.Context
import com.doraemon.toolbox.data.model.EncryptedBlob

data class WrappedDiaryKey(
    val iv: ByteArray,
    val cipherText: ByteArray,
)

/**
 * Device-local storage for the Keystore-wrapped diary key. Keys are scoped by
 * user id so switching accounts can never reuse another user's key.
 *
 * Named DiaryKeyStorage (not DiaryKeyStore) because on Windows the JVM class
 * files for DiaryKeyStore and DiaryKeystore differ only by case and overwrite
 * each other in the build directory.
 */
class DiaryKeyStorage(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun hasKey(userId: String): Boolean =
        prefs.contains(ivPref(userId)) && prefs.contains(cipherPref(userId))

    fun wrappedKey(userId: String): WrappedDiaryKey? {
        val iv = prefs.getString(ivPref(userId), null) ?: return null
        val cipher = prefs.getString(cipherPref(userId), null) ?: return null
        val ivBytes = DiaryCrypto.decode(iv) ?: return null
        val cipherBytes = DiaryCrypto.decode(cipher) ?: return null
        return WrappedDiaryKey(ivBytes, cipherBytes)
    }

    /** Uses commit() because this must be durable before the app can lock. */
    fun saveWrappedKey(
        userId: String,
        iv: ByteArray,
        cipherText: ByteArray,
    ): Boolean = prefs.edit()
        .putString(ivPref(userId), DiaryCrypto.encode(iv))
        .putString(cipherPref(userId), DiaryCrypto.encode(cipherText))
        .commit()

    fun localKeyCheck(userId: String): EncryptedBlob? {
        val iv = prefs.getString(checkIvPref(userId), null) ?: return null
        val payload = prefs.getString(checkPayloadPref(userId), null) ?: return null
        return EncryptedBlob(iv = iv, payload = payload)
    }

    fun saveLocalKeyCheck(userId: String, check: EncryptedBlob): Boolean =
        prefs.edit()
            .putString(checkIvPref(userId), check.iv)
            .putString(checkPayloadPref(userId), check.payload)
            .commit()

    private fun ivPref(userId: String) = "wrapped_iv_$userId"
    private fun cipherPref(userId: String) = "wrapped_cipher_$userId"
    private fun checkIvPref(userId: String) = "check_iv_$userId"
    private fun checkPayloadPref(userId: String) = "check_payload_$userId"

    private companion object {
        const val PREFS_NAME = "diary_secure_store"
    }
}