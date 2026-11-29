package com.doraemon.toolbox.data.diary

import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryCryptoTest {

    @Test
    fun `encrypts and decrypts with AES GCM`() {
        val key = DiaryCrypto.generateKey()
        val plaintext = "今天和王小明去公园散步。".toByteArray()

        val blob = DiaryCrypto.encryptToBlob(key, plaintext)

        assertArrayEquals(plaintext, DiaryCrypto.decryptBlob(key, blob))
    }

    @Test
    fun `a different key cannot decrypt`() {
        val key = DiaryCrypto.generateKey()
        val other = DiaryCrypto.generateKey()
        val blob = DiaryCrypto.encryptToBlob(key, "secret".toByteArray())

        try {
            DiaryCrypto.decryptBlob(other, blob)
            throw AssertionError("expected decryption to fail")
        } catch (_: AEADBadTagException) {
            // expected
        }
    }

    @Test
    fun `keys round trip through text and reject bad input`() {
        val key = DiaryCrypto.generateKey()

        assertEqualsBytes(key, DiaryCrypto.decodeKey(DiaryCrypto.encodeKey(key)))
        assertEqualsBytes(
            key,
            DiaryCrypto.decodeKey(DiaryCrypto.encodeKey(key).chunked(8).joinToString("\n")),
        )
        assertNull(DiaryCrypto.decodeKey("not-base64"))
        assertNull(DiaryCrypto.decodeKey(DiaryCrypto.encode(ByteArray(16))))
    }

    @Test
    fun `key check verifies the right key only`() {
        val key = DiaryCrypto.generateKey()
        val other = DiaryCrypto.generateKey()
        val check = DiaryCrypto.createKeyCheck(key)

        assertTrue(DiaryCrypto.verifyKeyCheck(key, check))
        assertFalse(DiaryCrypto.verifyKeyCheck(other, check))
        assertNotNull(check.iv)
        assertNotNull(check.payload)
    }

    private fun assertEqualsBytes(expected: ByteArray?, actual: ByteArray?) {
        assertNotNull(expected)
        assertNotNull(actual)
        assertArrayEquals(expected, actual)
    }
}