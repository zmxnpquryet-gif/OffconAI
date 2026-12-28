package com.localllm.shared.core.crypto

import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM AES-256-GCM encryption utility shared by Desktop local storage and LAN P2P sync.
 * Uses a 12-byte random IV per encryption and a 128-bit authentication tag.
 */
object AesGcmCipher {
    private const val PREFIX = "enc:v1:"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private val secureRandom = SecureRandom()

    fun generateKey(): SecretKey {
        val gen = KeyGenerator.getInstance("AES")
        gen.init(KEY_BITS, secureRandom)
        return gen.generateKey()
    }

    fun keyFromBytes(raw: ByteArray): SecretKey {
        require(raw.size == 32) { "AES-256 key must be 32 bytes, got ${raw.size}" }
        return SecretKeySpec(raw, "AES")
    }

    fun encrypt(plaintext: String, key: SecretKey): String {
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ct, 0, combined, iv.size, ct.size)
        return PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    fun decrypt(ciphertext: String, key: SecretKey): String {
        if (!ciphertext.startsWith(PREFIX)) return ciphertext
        return decryptEnvelope(ciphertext, key)
    }

    /** Network envelopes never accept the legacy plaintext format used by local migrations. */
    fun decryptEnvelope(ciphertext: String, key: SecretKey): String {
        require(ciphertext.startsWith(PREFIX)) { "Encrypted envelope required" }
        val combined = Base64.getDecoder().decode(ciphertext.removePrefix(PREFIX))
        require(combined.size > IV_BYTES) { "Corrupt AES-GCM payload" }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ct = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(ct), StandardCharsets.UTF_8)
    }
}
