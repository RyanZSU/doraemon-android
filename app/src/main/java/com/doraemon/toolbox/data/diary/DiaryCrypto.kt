package com.doraemon.toolbox.data.diary

import com.doraemon.toolbox.data.model.EncryptedBlob
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Client-side AES-256-GCM for diary payloads and the encrypted local files.
 * The server only ever sees [EncryptedBlob]s; the key never leaves the device
 * in plaintext.
 */
object DiaryCrypto {
    const val KEY_BYTES = 32
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val CHECK_MARKER = "doraemon-diary-key-v1"

    data class EncryptedBytes(val iv: ByteArray, val cipherText: ByteArray)

    fun generateKey(): ByteArray =
        ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }

    fun encode(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(bytes)

    fun decode(text: String): ByteArray? =
        runCatching { Base64.getDecoder().decode(text) }.getOrNull()

    fun encodeKey(key: ByteArray): String = encode(key)

    /** Accepts standard or URL-safe Base64, ignoring whitespace. */
    fun decodeKey(text: String): ByteArray? {
        val cleaned = text.filterNot { it.isWhitespace() }
        if (cleaned.isEmpty()) return null
        val bytes = runCatching { Base64.getDecoder().decode(cleaned) }.getOrNull()
            ?: runCatching { Base64.getUrlDecoder().decode(cleaned) }.getOrNull()
            ?: return null
        return bytes.takeIf { it.size == KEY_BYTES }
    }

    fun encrypt(key: ByteArray, plaintext: ByteArray): EncryptedBytes {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        return EncryptedBytes(cipher.iv, cipher.doFinal(plaintext))
    }

    fun decrypt(
        key: ByteArray,
        iv: ByteArray,
        cipherText: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv),
        )
        return cipher.doFinal(cipherText)
    }

    fun encryptToBlob(key: ByteArray, plaintext: ByteArray): EncryptedBlob {
        val encrypted = encrypt(key, plaintext)
        return EncryptedBlob(
            iv = encode(encrypted.iv),
            payload = encode(encrypted.cipherText),
        )
    }

    fun decryptBlob(key: ByteArray, blob: EncryptedBlob): ByteArray {
        val iv = decode(blob.iv) ?: throw DiaryStoreException("IV 格式不正确")
        val payload = decode(blob.payload)
            ?: throw DiaryStoreException("密文格式不正确")
        return decrypt(key, iv, payload)
    }

    /** Encrypts a fixed marker so an imported key can be verified. */
    fun createKeyCheck(key: ByteArray): EncryptedBlob =
        encryptToBlob(key, CHECK_MARKER.toByteArray(Charsets.UTF_8))

    fun verifyKeyCheck(key: ByteArray, check: EncryptedBlob): Boolean =
        runCatching {
            decryptBlob(key, check).decodeToString() == CHECK_MARKER
        }.getOrDefault(false)

    fun wipe(key: ByteArray) {
        key.fill(0)
    }
}

class DiaryStoreException(message: String) : Exception(message)