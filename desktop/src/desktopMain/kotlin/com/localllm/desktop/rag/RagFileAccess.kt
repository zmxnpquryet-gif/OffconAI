package com.localllm.desktop.rag

import java.io.File
import java.nio.channels.Channels
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ

/** Paths from a directory walk and watch events must pass the same checks. */
internal object RagFileAccess {
    const val MAX_DEPTH = 4

    fun allowed(root: Path, path: Path): Boolean = try {
        if (!path.startsWith(root) || path.normalize() != path || path.nameCount - root.nameCount !in 1..MAX_DEPTH ||
            root.toRealPath() != root
        ) {
            false
        } else {
            // Check components in order, before a lookup can follow an intermediate link.
            var current = root
            root.relativize(path).none { component ->
                current = current.resolve(component)
                Files.isSymbolicLink(current)
            } && path.toRealPath() == path && Files.isRegularFile(path, NOFOLLOW_LINKS)
        }
    } catch (_: Exception) {
        false
    }

    // An empty file clears its index. A failed or interrupted read leaves it intact.
    fun extract(root: Path, file: File): String? {
        val path = file.toPath()
        if (!allowed(root, path)) return null
        return try {
            Files.newDirectoryStream(root).use { directory ->
                // Relative, no-follow opens protect against renames during indexing on Unix.
                val channel = if (directory is SecureDirectoryStream<Path>) {
                    openRelative(directory, root.relativize(path))
                } else {
                    Files.newByteChannel(path, READ, NOFOLLOW_LINKS)
                }
                channel.use {
                    if (it.size() !in 0..DesktopDocumentParsers.MAX_FILE_BYTES.toLong() || !allowed(root, path)) return null
                    if (it.size() == 0L) return ""
                    DesktopDocumentParsers.extractText(file, Channels.newInputStream(it))
                }
            }
        } catch (_: Exception) {
            null // The file may have disappeared or failed the document limits.
        }
    }

    private fun openRelative(directory: SecureDirectoryStream<Path>, path: Path): SeekableByteChannel {
        if (path.nameCount == 1) return directory.newByteChannel(path, setOf(READ, NOFOLLOW_LINKS))
        return directory.newDirectoryStream(path.getName(0), NOFOLLOW_LINKS).use {
            openRelative(it, path.subpath(1, path.nameCount))
        }
    }
}
