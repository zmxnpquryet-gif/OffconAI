package com.localllm.shared.core.engine

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Pure-JVM GGUF and model file integrity validator (magic header + SHA-256 verification).
 */
object SharedModelFileValidator {
    private val GGUF_MAGIC = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte())

    fun isValidGgufFile(file: File): Boolean {
        if (!file.isFile || file.length() < 24L) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(4)
                raf.readFully(header)
                header.contentEquals(GGUF_MAGIC)
            }
        }.getOrDefault(false)
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(64 * 1024).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    fun verifySha256(file: File, expectedHex: String?): Boolean {
        val expected = expectedHex?.trim()?.lowercase()?.takeIf { it.length == 64 } ?: return true
        return sha256Hex(file).equals(expected, ignoreCase = true)
    }
}
