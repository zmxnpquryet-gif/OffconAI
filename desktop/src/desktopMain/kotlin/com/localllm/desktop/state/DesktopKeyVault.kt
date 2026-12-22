package com.localllm.desktop.state

import com.github.javakeyring.Keyring
import com.localllm.shared.core.crypto.AesGcmCipher
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKey

/** No portable plaintext fallback. A missing or locked vault must not overwrite existing user data. */
internal object DesktopKeyVault {
    private const val SERVICE = "OffconAI Desktop"

    internal interface Credentials {
        fun read(account: String): String
        fun write(account: String, value: String)
    }

    fun open(directory: File): SecretKey = try {
        Keyring.create().use { ring ->
            load(directory, object : Credentials {
                override fun read(account: String) = ring.getPassword(SERVICE, account)
                override fun write(account: String, value: String) = ring.setPassword(SERVICE, account, value)
            })
        }
    } catch (_: Exception) {
        throw Unavailable()
    } catch (_: LinkageError) {
        throw Unavailable()
    }

    class Unavailable : IllegalStateException("Desktop credential storage unavailable")

    @Synchronized
    internal fun load(directory: File, vault: Credentials): SecretKey {
        val root = directory.toPath()
        val privateDir = PosixFilePermissions.fromString("rwx------")
        val posix = Files.getFileAttributeView(root, PosixFileAttributeView::class.java, NOFOLLOW_LINKS) != null
        if (posix) Files.createDirectories(root, PosixFilePermissions.asFileAttribute(privateDir))
        else Files.createDirectories(root)
        check(Files.isDirectory(root, NOFOLLOW_LINKS))
        if (posix) Files.setPosixFilePermissions(root, privateDir)

        FileChannel.open(root.resolve("vault.lock"), CREATE, WRITE, NOFOLLOW_LINKS).use { lockFile ->
            lockFile.lock().use {
                val reference = root.resolve("desktop.keyref")
                val legacy = root.resolve("desktop.key")
                val previous = if (Files.notExists(legacy, NOFOLLOW_LINKS)) null else {
                    check(Files.isRegularFile(legacy, NOFOLLOW_LINKS))
                    if (posix) Files.setPosixFilePermissions(legacy, PosixFilePermissions.fromString("rw-------"))
                    decode(readSmall(legacy))
                }
                val result = if (!Files.notExists(reference, NOFOLLOW_LINKS)) {
                    // Never provision a new key on read failure, even if the legacy file still exists.
                    val account = UUID.fromString(readSmall(reference)).toString()
                    decode(vault.read(account))
                } else {
                    if (previous == null) {
                        check(Files.notExists(root.resolve("conversations.db"), NOFOLLOW_LINKS) &&
                            Files.notExists(root.resolve("settings.json"), NOFOLLOW_LINKS))
                    }
                    val key = previous ?: AesGcmCipher.generateKey()
                    val account = UUID.randomUUID().toString()
                    vault.write(account, Base64.getEncoder().encodeToString(key.encoded))
                    val restored = decode(vault.read(account))
                    check(MessageDigest.isEqual(restored.encoded, key.encoded))
                    val temp = Files.createTempFile(root, "keyref-", ".tmp")
                    try {
                        FileChannel.open(temp, WRITE, NOFOLLOW_LINKS).use { channel ->
                            val data = ByteBuffer.wrap(account.toByteArray(Charsets.US_ASCII))
                            while (data.hasRemaining()) channel.write(data)
                            channel.force(true)
                        }
                        Files.move(temp, reference, ATOMIC_MOVE)
                    } finally {
                        Files.deleteIfExists(temp)
                    }
                    restored
                }
                if (previous != null) {
                    check(MessageDigest.isEqual(result.encoded, previous.encoded))
                    Files.delete(legacy)
                }
                return result
            }
        }
    }

    private fun readSmall(path: Path): String {
        check(Files.isRegularFile(path, NOFOLLOW_LINKS))
        val bytes = Files.newInputStream(path, NOFOLLOW_LINKS).use { it.readNBytes(65) }
        check(bytes.size in 1..64)
        return bytes.toString(Charsets.US_ASCII).trim()
    }

    private fun decode(encoded: String) = AesGcmCipher.keyFromBytes(Base64.getDecoder().decode(encoded))
}
