package com.localllm.shared.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.File

/** Shared validation for the picker, file drops and previously saved previews. */
object DesktopImagePreview {
    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val MAX_SIDE = 8192
    private const val MAX_PIXELS = 16_000_000L
    private const val PREVIEW_SIDE = 512
    private val formats = setOf(EncodedImageFormat.JPEG, EncodedImageFormat.PNG, EncodedImageFormat.WEBP)
    private val decodeLock = Mutex()

    suspend fun accepts(file: File): Boolean = checked(file) { true } == true

    suspend fun load(file: File): ImageBitmap? = checked(file) { bytes ->
        Image.makeFromEncoded(bytes).use { image ->
            val scale = minOf(1f, PREVIEW_SIDE.toFloat() / maxOf(image.width, image.height))
            val width = (image.width * scale).toInt().coerceAtLeast(1)
            val height = (image.height * scale).toInt().coerceAtLeast(1)
            Surface.makeRasterN32Premul(width, height).use { surface ->
                val source = Rect.makeWH(image.width.toFloat(), image.height.toFloat())
                val target = Rect.makeWH(width.toFloat(), height.toFloat())
                surface.canvas.drawImageRect(image, source, target, SamplingMode.LINEAR, null, true)
                surface.makeImageSnapshot().use { it.toComposeImageBitmap() }
            }
        }
    }

    private suspend fun <T> checked(file: File, use: (ByteArray) -> T): T? = withContext(Dispatchers.IO) {
        // Limit peak native decode memory even when a conversation has many images.
        decodeLock.withLock {
            try {
                if (!file.isFile || file.length() !in 1L..MAX_BYTES.toLong()) return@withLock null
                val bytes = file.inputStream().use { it.readNBytes(MAX_BYTES + 1) }
                if (bytes.isEmpty() || bytes.size > MAX_BYTES) return@withLock null
                val valid = Data.makeFromBytes(bytes).use { data ->
                    Codec.makeFromData(data).use { codec ->
                        codec.encodedImageFormat in formats &&
                            codec.width in 1..MAX_SIDE && codec.height in 1..MAX_SIDE &&
                            codec.width.toLong() * codec.height <= MAX_PIXELS
                    }
                }
                if (valid) use(bytes) else null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
}
