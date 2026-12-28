package com.localllm.desktop.hardware

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import com.localllm.android.engine.HfSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class RemoteGgufEntry(
    val repoId: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String?,
    val quantization: String,
    val isMmproj: Boolean
)

/**
 * Explicit, user-triggered Hugging Face GGUF resolver.
 * Never invoked automatically on startup (preserves offline-first invariant).
 */
class HuggingFaceModelResolver(
    client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val client = HfSource.guardedClient(client)

    suspend fun resolve(input: String, hfToken: String? = null): Result<List<RemoteGgufEntry>> = withContext(Dispatchers.IO) {
        val raw = input.trim()
        if (raw.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a Hugging Face repo (owner/model) or .gguf URL"))

        // Direct .gguf URL
        if ((raw.startsWith("https://") || raw.startsWith("http://")) && raw.substringBefore('?').endsWith(".gguf", ignoreCase = true)) {
            val target = raw.toHttpUrlOrNull()
            if (target == null || HfSource.hasUserInfo(target)) {
                return@withContext Result.failure(IllegalArgumentException(SharedI18n.get(SharedTextKey.MODEL_URL_INVALID)))
            }
            val fileName = raw.substringBefore('?').substringAfterLast('/').ifBlank { "custom-model.gguf" }
            return@withContext Result.success(
                listOf(
                    RemoteGgufEntry(
                        repoId = "Direct URL",
                        fileName = fileName,
                        downloadUrl = raw,
                        sizeBytes = 0L,
                        sha256 = null,
                        quantization = detectQuantization(fileName),
                        isMmproj = fileName.lowercase().contains("mmproj")
                    )
                )
            )
        }

        val repoId = normalizeRepoId(raw)
            ?: return@withContext Result.failure(IllegalArgumentException("Format: owner/repo (e.g. unsloth/Qwen3.5-4B-GGUF)"))

        val apiUrl = HfSource.rewrite("${HfSource.OFFICIAL}/api/models/$repoId/tree/main")
        val reqBuilder = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/json")
            .header("User-Agent", "OffconAI-Desktop")
        HfSource.withAuth(reqBuilder, hfToken)

        runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) error("Hugging Face API returned HTTP ${resp.code}")
                val body = resp.body?.string() ?: "[]"
                val arr = JSONArray(body)
                val out = mutableListOf<RemoteGgufEntry>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("path").trim()
                    if (!path.endsWith(".gguf", ignoreCase = true)) continue
                    val lfs = obj.optJSONObject("lfs")
                    val size = lfs?.optLong("size", 0L)?.takeIf { it > 0L } ?: obj.optLong("size", 0L)
                    val sha = lfs?.optString("oid")?.takeIf { it.length == 64 }
                    val url = HfSource.rewrite("${HfSource.OFFICIAL}/$repoId/resolve/main/$path")
                    out += RemoteGgufEntry(
                        repoId = repoId,
                        fileName = path.substringAfterLast('/'),
                        downloadUrl = url,
                        sizeBytes = size,
                        sha256 = sha,
                        quantization = detectQuantization(path),
                        isMmproj = path.lowercase().contains("mmproj")
                    )
                }
                if (out.isEmpty()) error("No .gguf files found in $repoId")
                out.sortedWith(compareBy<RemoteGgufEntry> { it.isMmproj }.thenBy { it.sizeBytes })
            }
        }
    }

    companion object {
        private val QUANT_REGEX = Regex(
            "(IQ[1-4]_[A-Z0-9]+|Q[2-8]_[01K](?:_[SML]|_XL)?|BF16|F16|F32)",
            RegexOption.IGNORE_CASE
        )

        fun normalizeRepoId(raw: String): String? {
            val cleaned = raw.trim()
                .removePrefix("https://huggingface.co/")
                .removePrefix("http://huggingface.co/")
                .removePrefix("https://hf-mirror.com/")
                .removePrefix("http://hf-mirror.com/")
                .substringBefore("/tree/")
                .substringBefore("/blob/")
                .substringBefore("/resolve/")
                .trim('/')
            val parts = cleaned.split('/').filter { it.isNotBlank() }
            return if (parts.size == 2) "${parts[0]}/${parts[1]}" else null
        }

        fun detectQuantization(fileName: String): String =
            QUANT_REGEX.find(fileName)?.value?.uppercase() ?: "GGUF"
    }
}
