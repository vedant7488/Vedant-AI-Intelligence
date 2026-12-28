package com.vedant.aiintelligence

import java.util.Base64
import java.util.Arrays
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable, passphrase-based encrypted backup for the Project Memory journal.
 * The recovery passphrase is never stored by this helper.
 */
object EncryptedJournalBackup {
    private const val PREFIX = "VAIJ1."
    private const val ITERATIONS = 250_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val MAX_PLAINTEXT_BYTES = 1_000_000

    fun encrypt(plainText: String, passphrase: CharArray): String {
        require(passphrase.size >= 12) { "Recovery passphrase must be at least 12 characters." }
        val plain = plainText.toByteArray(StandardCharsets.UTF_8)
        require(plain.isNotEmpty() && plain.size <= MAX_PLAINTEXT_BYTES) { "Journal is empty or too large." }
        try {
            val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(PREFIX.toByteArray(StandardCharsets.UTF_8))
            val encrypted = cipher.doFinal(plain)
            val payload = ByteBuffer.allocate(SALT_BYTES + IV_BYTES + encrypted.size)
                .put(salt).put(iv).put(encrypted).array()
            return PREFIX + Base64.getEncoder().encodeToString(payload)
        } finally {
            Arrays.fill(plain, 0.toByte())
        }
    }

    fun decrypt(backup: String, passphrase: CharArray): String {
        require(passphrase.size >= 12) { "Recovery passphrase must be at least 12 characters." }
        require(backup.startsWith(PREFIX) && backup.length <= 2_000_000) { "Unsupported or oversized backup." }
        val payload = Base64.getDecoder().decode(backup.removePrefix(PREFIX).trim())
        require(payload.size > SALT_BYTES + IV_BYTES + 16) { "Backup data is incomplete." }
        val buffer = ByteBuffer.wrap(payload)
        val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
        val iv = ByteArray(IV_BYTES).also { buffer.get(it) }
        val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(PREFIX.toByteArray(StandardCharsets.UTF_8))
        val plain = cipher.doFinal(encrypted)
        try {
            require(plain.size in 1..MAX_PLAINTEXT_BYTES) { "Decrypted journal is empty or too large." }
            return String(plain, StandardCharsets.UTF_8)
        } finally {
            Arrays.fill(plain, 0.toByte())
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, ITERATIONS, 256)
        return try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            try {
                SecretKeySpec(bytes, "AES")
            } finally {
                Arrays.fill(bytes, 0.toByte())
            }
        } finally {
            spec.clearPassword()
        }
    }
}
