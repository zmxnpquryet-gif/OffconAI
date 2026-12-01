package com.localllm.shared.core.engine

import com.localllm.android.engine.HfSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

data class SharedDownloadProgress(
    val id: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val bytesPerSec: Long,
    val status: State,
    val error: String? = null
) {
    enum class State { DOWNLOADING, VERIFYING, COMPLETED, CANCELLED, FAILED }

    val fraction: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/**
 * Pure-JVM resumable HTTPS downloader with HTTP Range resume, explicit cancellation,
 * cleanup/delete, and optional SHA-256 integrity verification.
 */
class SharedModelDownloader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val cancelFlags = ConcurrentHashMap<String, AtomicBoolean>()

    fun cancel(downloadId: String) {
        cancelFlags[downloadId]?.set(true)
    }

    fun deleteFileAndPartial(targetFile: File): Boolean {
        val part = File(targetFile.parentFile, "${targetFile.name}.part")
        var ok = true
        if (part.exists()) ok = part.delete() && ok
        if (targetFile.exists()) ok = targetFile.delete() && ok
        return ok
    }

    suspend fun download(
        downloadId: String,
        url: String,
        targetFile: File,
        expectedSha256: String? = null,
        hfToken: String? = null,
        onProgress: (SharedDownloadProgress) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val cancelled = AtomicBoolean(false)
        cancelFlags[downloadId] = cancelled
        val resolvedUrl = HfSource.rewrite(url.trim())
        targetFile.parentFile?.mkdirs()
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")

        try {
            var existing = if (partFile.isFile) partFile.length() else 0L
            val reqBuilder = Request.Builder()
                .url(resolvedUrl)
                .header("User-Agent", "OffconAI-Desktop")
            if (existing > 0L) reqBuilder.header("Range", "bytes=$existing-")
            val token = hfToken?.trim()?.takeIf { it.isNotEmpty() }
            if (token != null && resolvedUrl.startsWith(HfSource.OFFICIAL)) {
                reqBuilder.header("Authorization", "Bearer $token")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    val msg = "HTTP ${resp.code}"
                    onProgress(SharedDownloadProgress(downloadId, existing, -1L, 0L, SharedDownloadProgress.State.FAILED, msg))
                    return@withContext Result.failure(IOException(msg))
                }
                val isResumed = resp.code == 206
                if (!isResumed) {
                    existing = 0L
                    if (partFile.exists()) partFile.delete()
                }
                val body = resp.body ?: return@withContext Result.failure(IOException("Empty body"))
                val contentLength = body.contentLength()
                val totalBytes = if (contentLength > 0L) existing + contentLength else -1L

                RandomAccessFile(partFile, "rw").use { raf ->
                    raf.seek(existing)
                    val buf = ByteArray(64 * 1024)
                    var downloaded = existing
                    var windowBytes = 0L
                    var windowStart = System.currentTimeMillis()
                    body.byteStream().use { input ->
                        while (true) {
                            coroutineContext.ensureActive()
                            if (cancelled.get()) {
                                onProgress(SharedDownloadProgress(downloadId, downloaded, totalBytes, 0L, SharedDownloadProgress.State.CANCELLED))
                                return@withContext Result.failure(CancellationException("Cancelled"))
                            }
                            val read = input.read(buf)
                            if (read <= 0) break
                            raf.write(buf, 0, read)
                            downloaded += read
                            windowBytes += read
                            val now = System.currentTimeMillis()
                            val elapsed = now - windowStart
                            if (elapsed >= 250L) {
                                val bps = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                onProgress(SharedDownloadProgress(downloadId, downloaded, totalBytes, bps, SharedDownloadProgress.State.DOWNLOADING))
                                windowBytes = 0L
                                windowStart = now
                            }
                        }
                    }
                }

                onProgress(SharedDownloadProgress(downloadId, partFile.length(), partFile.length(), 0L, SharedDownloadProgress.State.VERIFYING))
                if (!SharedModelFileValidator.verifySha256(partFile, expectedSha256)) {
                    partFile.delete()
                    val msg = "SHA-256 verification failed"
                    onProgress(SharedDownloadProgress(downloadId, 0L, totalBytes, 0L, SharedDownloadProgress.State.FAILED, msg))
                    return@withContext Result.failure(IOException(msg))
                }
                if (targetFile.exists()) targetFile.delete()
                check(partFile.renameTo(targetFile)) { "Failed to finalize ${targetFile.name}" }
                onProgress(SharedDownloadProgress(downloadId, targetFile.length(), targetFile.length(), 0L, SharedDownloadProgress.State.COMPLETED))
                Result.success(targetFile)
            }
        } catch (e: CancellationException) {
            onProgress(SharedDownloadProgress(downloadId, partFile.length(), -1L, 0L, SharedDownloadProgress.State.CANCELLED))
            Result.failure(e)
        } catch (t: Throwable) {
            onProgress(SharedDownloadProgress(downloadId, partFile.length(), -1L, 0L, SharedDownloadProgress.State.FAILED, t.message))
            Result.failure(t)
        } finally {
            cancelFlags.remove(downloadId)
        }
    }
}
