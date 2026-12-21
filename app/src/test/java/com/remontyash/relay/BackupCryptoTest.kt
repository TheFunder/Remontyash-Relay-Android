package com.remontyash.relay

import com.remontyash.relay.data.BackupCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class BackupCryptoTest {
    @Test
    fun encryptsAndDecryptsAstatbak1AndDetectsTamper() {
        val secretJson = """{"nodes":[{"credential":"super-secret-token"}]}""".toByteArray(StandardCharsets.UTF_8)
        val encrypted = BackupCrypto.encrypt(secretJson, "strong-pass-123", iterations = 100_000)

        assertTrue(encrypted.copyOfRange(0, 9).contentEquals(BackupCrypto.MAGIC))
        assertFalse(encrypted.toString(StandardCharsets.UTF_8).contains("super-secret-token"))

        val decrypted = BackupCrypto.decrypt(encrypted, "strong-pass-123")
        assertArrayEquals(secretJson, decrypted)

        // Wrong password rejected
        val wrong = runCatching { BackupCrypto.decrypt(encrypted, "wrong-pass") }
        assertTrue(wrong.isFailure)

        // Tampered header AAD rejected
        val badHeader = encrypted.copyOf().also { it[10] = (it[10].toInt() xor 0x01).toByte() }
        assertTrue(runCatching { BackupCrypto.decrypt(badHeader, "strong-pass-123") }.isFailure)

        // Tampered ciphertext rejected
        val badCt = encrypted.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0xFF).toByte() }
        assertTrue(runCatching { BackupCrypto.decrypt(badCt, "strong-pass-123") }.isFailure)

        // Short passphrase rejected
        assertTrue(runCatching { BackupCrypto.encrypt(secretJson, "123") }.isFailure)
    }
}
