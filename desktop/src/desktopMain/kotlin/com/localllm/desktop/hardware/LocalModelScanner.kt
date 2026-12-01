package com.localllm.desktop.hardware

import com.localllm.android.model.LlmModel
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.model.PromptTemplateType
import com.localllm.android.model.ToolCallTemplates
import com.localllm.shared.core.engine.SharedModelFileValidator
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

data class DiscoveredLocalModel(
    val source: String,
    val file: File,
    val model: LlmModel,
    val managedByOffcon: Boolean = false
)

/**
 * Scans OffconAI, LM Studio, Ollama (resolving real model tags from manifests), and custom folders
 * for valid GGUF files so users never need to duplicate downloads or type raw paths.
 */
object LocalModelScanner {

    fun offconModelsDir(userHome: File = File(System.getProperty("user.home", "."))): File =
        File(userHome, ".local/share/OffconAI/models")

    fun defaultScanRoots(userHome: File = File(System.getProperty("user.home", "."))): List<Pair<String, File>> = listOf(
        "OffconAI" to offconModelsDir(userHome),
        "LM Studio" to File(userHome, ".lmstudio/models"),
        "LM Studio" to File(userHome, ".cache/lm-studio/models"),
        "Ollama" to File(userHome, ".ollama/models/blobs")
    )

    fun scan(
        extraDirectories: List<File> = emptyList(),
        userHome: File = File(System.getProperty("user.home", "."))
    ): List<DiscoveredLocalModel> {
        val ollamaLabels = readOllamaManifestNames(File(userHome, ".ollama/models/manifests"))
        val roots = defaultScanRoots(userHome) + extraDirectories.map { "Folder" to it }
        val seenPaths = LinkedHashSet<String>()
        val results = mutableListOf<DiscoveredLocalModel>()
        val offconRoot = runCatching { offconModelsDir(userHome).canonicalPath }.getOrDefault("")

        for ((source, dir) in roots) {
            if (!dir.isDirectory) continue
            val isOllamaBlobs = source == "Ollama"
            dir.walkTopDown()
                .maxDepth(if (isOllamaBlobs) 1 else 5)
                .filter { it.isFile && it.length() >= 1_048_576L }
                .filter { file ->
                    val name = file.name.lowercase()
                    when {
                        name.endsWith(".gguf") && !name.contains("mmproj") -> true
                        isOllamaBlobs && name.startsWith("sha256-") -> SharedModelFileValidator.isValidGgufFile(file)
                        else -> false
                    }
                }
                .forEach { file ->
                    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (!seenPaths.add(canonical)) return@forEach
                    if (!SharedModelFileValidator.isValidGgufFile(file)) return@forEach
                    val ollamaName = if (isOllamaBlobs) ollamaLabels[file.name] else null
                    val managed = offconRoot.isNotEmpty() && canonical.startsWith(offconRoot)
                    results += DiscoveredLocalModel(
                        source = source,
                        file = file,
                        model = toLlmModel(source, file, ollamaName),
                        managedByOffcon = managed
                    )
                }
        }
        return results.sortedWith(compareByDescending<DiscoveredLocalModel> { it.managedByOffcon }.thenByDescending { it.file.length() })
    }

    /**
     * Maps Ollama blob filenames (`sha256-<hex>`) to their human-readable `name:tag`
     * by inspecting `~/.ollama/models/manifests/`.
     */
    internal fun readOllamaManifestNames(manifestsRoot: File): Map<String, String> {
        if (!manifestsRoot.isDirectory) return emptyMap()
        val map = mutableMapOf<String, String>()
        manifestsRoot.walkTopDown()
            .maxDepth(5)
            .filter { it.isFile && it.length() in 1L..256_000L }
            .forEach { manifest ->
                runCatching {
                    val json = JSONObject(manifest.readText(StandardCharsets.UTF_8))
                    val layers = json.optJSONArray("layers") ?: return@forEach
                    val modelName = manifest.parentFile?.name ?: return@forEach
                    val tag = manifest.name
                    for (i in 0 until layers.length()) {
                        val layer = layers.optJSONObject(i) ?: continue
                        val media = layer.optString("mediaType")
                        if (media.contains("model", ignoreCase = true)) {
                            val digest = layer.optString("digest").replace(':', '-')
                            if (digest.startsWith("sha256-")) {
                                map[digest] = "$modelName:$tag"
                            }
                        }
                    }
                }
            }
        return map
    }

    private fun toLlmModel(source: String, file: File, ollamaName: String?): LlmModel {
        val baseName = file.name.removeSuffix(".gguf")
        val display = ollamaName ?: if (source == "Ollama") "Ollama ${baseName.take(16)}" else baseName
        val siblingMmproj = file.parentFile?.listFiles()?.firstOrNull {
            it.isFile && it.name.lowercase().contains("mmproj") && it.name.lowercase().endsWith(".gguf")
        }
        val lower = display.lowercase()
        val template = when {
            "gemma" in lower -> PromptTemplateType.GEMMA4
            "qwen" in lower -> PromptTemplateType.QWEN35
            "lfm" in lower -> PromptTemplateType.LFM3
            "llama" in lower -> PromptTemplateType.LLAMA3
            "phi" in lower -> PromptTemplateType.PHI
            else -> PromptTemplateType.CHATML
        }
        val quant = HuggingFaceModelResolver.detectQuantization(file.name)
        return LlmModel(
            id = "local-${file.absolutePath.hashCode().toUInt().toString(16)}",
            name = display,
            repoId = source,
            fileName = file.name,
            runtimeType = ModelRuntimeType.LLAMA_CPP,
            promptTemplateType = template,
            toolCallTemplate = ToolCallTemplates.detect(display, source),
            sizeBytes = file.length(),
            supportsReasoning = "qwen" in lower || "deepseek" in lower || "r1" in lower || "gemma" in lower,
            hasMmproj = siblingMmproj != null,
            mmprojFileName = siblingMmproj?.name,
            isDownloaded = true,
            isVisionDownloaded = siblingMmproj != null,
            localFilePath = file.absolutePath,
            localMmprojPath = siblingMmproj?.absolutePath,
            quantization = quant,
            description = "$source · ${file.parentFile?.name.orEmpty()}"
        )
    }
}
