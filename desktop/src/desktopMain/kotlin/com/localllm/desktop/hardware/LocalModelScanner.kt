package com.localllm.desktop.hardware

import com.localllm.android.model.LlmModel
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.model.PromptTemplateType
import com.localllm.android.model.ToolCallTemplate
import com.localllm.android.model.ToolCallTemplates
import com.localllm.shared.core.engine.SharedModelFileValidator
import java.io.File

data class DiscoveredLocalModel(
    val source: String,
    val file: File,
    val model: LlmModel
)

/**
 * Scans existing Ollama, LM Studio, OffconAI, and user-configured directories for valid GGUF files
 * so users never have to re-download models already on disk.
 */
object LocalModelScanner {

    fun defaultScanRoots(userHome: File = File(System.getProperty("user.home", "."))): List<Pair<String, File>> = listOf(
        "OffconAI" to File(userHome, ".local/share/OffconAI/models"),
        "LM Studio" to File(userHome, ".lmstudio/models"),
        "LM Studio Cache" to File(userHome, ".cache/lm-studio/models"),
        "Ollama" to File(userHome, ".ollama/models/blobs")
    )

    fun scan(
        extraDirectories: List<File> = emptyList(),
        userHome: File = File(System.getProperty("user.home", "."))
    ): List<DiscoveredLocalModel> {
        val roots = defaultScanRoots(userHome) + extraDirectories.map { "Local" to it }
        val seenPaths = LinkedHashSet<String>()
        val results = mutableListOf<DiscoveredLocalModel>()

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
                    results += DiscoveredLocalModel(
                        source = source,
                        file = file,
                        model = toLlmModel(source, file)
                    )
                }
        }
        return results.sortedByDescending { it.file.length() }
    }

    private fun toLlmModel(source: String, file: File): LlmModel {
        val baseName = file.name.removeSuffix(".gguf")
        val display = if (source == "Ollama") "Ollama ${baseName.take(18)}" else baseName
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
            description = "$source · ${file.parentFile?.name.orEmpty()}"
        )
    }
}
