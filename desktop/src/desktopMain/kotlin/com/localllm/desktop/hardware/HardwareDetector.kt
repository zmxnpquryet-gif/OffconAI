package com.localllm.desktop.hardware

import com.localllm.android.model.LlmModel
import com.localllm.android.model.ModelRuntimeType
import com.localllm.android.model.PromptTemplateType
import com.localllm.android.model.ToolCallTemplate
import java.io.File
import java.lang.management.ManagementFactory
import java.util.concurrent.TimeUnit

enum class ComputeBackend(val id: String, val label: String) {
    AUTO("auto", "Auto (GPU → CPU)"),
    VULKAN("vulkan", "Vulkan GPU"),
    CUDA("cuda", "NVIDIA CUDA"),
    CPU_COMPAT("cpu_compat", "CPU Compatible (No AVX2 required)");

    companion object {
        fun fromId(id: String?): ComputeBackend = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class HardwareProfile(
    val osName: String,
    val cpuCores: Int,
    val totalRamGb: Int,
    val gpuName: String,
    val vramGb: Int,
    val recommendedBackend: ComputeBackend
) {
    val summaryLine: String
        get() = buildString {
            append("${cpuCores}C CPU · ${totalRamGb}GB RAM")
            if (vramGb > 0) append(" · $gpuName (${vramGb}GB VRAM)")
            else append(" · CPU mode")
        }
}

data class RecommendedModel(
    val model: LlmModel,
    val fitBadge: String,
    val estimatedTps: String
)

/**
 * Local-only hardware detector & model recommender.
 * Never makes network calls; selects safe GPU (CUDA/Vulkan) or universal CPU fallback
 * without assuming AVX2 support.
 */
object HardwareDetector {

    fun detect(): HardwareProfile {
        val os = System.getProperty("os.name").orEmpty().ifBlank { "Desktop" }
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val ramGb = detectSystemRamGb()
        val (gpuName, vramGb, backend) = detectGpu()
        return HardwareProfile(
            osName = os,
            cpuCores = cores,
            totalRamGb = ramGb,
            gpuName = gpuName,
            vramGb = vramGb,
            recommendedBackend = backend
        )
    }

    fun recommendModels(profile: HardwareProfile): List<RecommendedModel> {
        val effectiveBudgetGb = maxOf(profile.vramGb, profile.totalRamGb / 2)
        val fastSmall = RecommendedModel(
            model = LlmModel(
                id = "qwen3.5-4b-q4km",
                name = "Qwen 3.5 4B (Q4_K_M)",
                repoId = "unsloth/Qwen3.5-4B-GGUF",
                fileName = "Qwen3.5-4B-Q4_K_M.gguf",
                runtimeType = ModelRuntimeType.LLAMA_CPP,
                promptTemplateType = PromptTemplateType.QWEN35,
                toolCallTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 2_680_000_000L,
                supportsReasoning = true,
                description = "Fast multilingual reasoning, Korean/English/Chinese, and tool calling.",
                quantization = "Q4_K_M",
                mainModelUrl = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf"
            ),
            fitBadge = "Fast · 2.7 GB",
            estimatedTps = if (profile.vramGb >= 4) "~75 tok/s (GPU)" else "~22 tok/s (CPU)"
        )
        val balancedMid = RecommendedModel(
            model = LlmModel(
                id = "gemma4-e4b-q4km",
                name = "Gemma 4 E4B (Q4_K_M)",
                repoId = "ggml-org/gemma-4-E4B-it-GGUF",
                fileName = "gemma-4-E4B-it-Q4_K_M.gguf",
                runtimeType = ModelRuntimeType.LLAMA_CPP,
                promptTemplateType = PromptTemplateType.GEMMA4,
                toolCallTemplate = ToolCallTemplate.GEMMA4,
                sizeBytes = 4_900_000_000L,
                supportsReasoning = true,
                hasMmproj = true,
                description = "Balanced multimodal & reasoning model with high coding quality.",
                quantization = "Q4_K_M",
                mainModelUrl = "https://huggingface.co/ggml-org/gemma-4-E4B-it-GGUF/resolve/main/gemma-4-E4B-it-Q4_K_M.gguf"
            ),
            fitBadge = if (effectiveBudgetGb >= 8) "Sweet Spot · 4.9 GB" else "Heavy · 4.9 GB",
            estimatedTps = if (profile.vramGb >= 6) "~52 tok/s (GPU)" else "~14 tok/s (CPU)"
        )
        val workstationLarge = RecommendedModel(
            model = LlmModel(
                id = "qwen3.5-14b-q4km",
                name = "Qwen 3.5 14B (Q4_K_M)",
                repoId = "unsloth/Qwen3.5-14B-GGUF",
                fileName = "Qwen3.5-14B-Q4_K_M.gguf",
                runtimeType = ModelRuntimeType.LLAMA_CPP,
                promptTemplateType = PromptTemplateType.QWEN35,
                toolCallTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 9_100_000_000L,
                supportsReasoning = true,
                description = "Workstation-grade coding, document synthesis, and long-context reasoning.",
                quantization = "Q4_K_M",
                mainModelUrl = "https://huggingface.co/unsloth/Qwen3.5-14B-GGUF/resolve/main/Qwen3.5-14B-Q4_K_M.gguf"
            ),
            fitBadge = if (effectiveBudgetGb >= 12) "Workstation · 9.1 GB" else "Requires 12GB+ VRAM/RAM",
            estimatedTps = if (profile.vramGb >= 12) "~38 tok/s (GPU)" else "~7 tok/s (CPU)"
        )
        return listOf(fastSmall, balancedMid, workstationLarge)
    }

    private fun detectSystemRamGb(): Int {
        // Linux /proc/meminfo first for accuracy, then OperatingSystemMXBean fallback.
        val memInfo = File("/proc/meminfo")
        if (memInfo.isFile) {
            runCatching {
                val line = memInfo.useLines { lines -> lines.firstOrNull { it.startsWith("MemTotal:") } }
                val kb = line?.split(Regex("\\s+"))?.getOrNull(1)?.toLongOrNull()
                if (kb != null && kb > 0) return ((kb / (1024L * 1024L)).toInt()).coerceAtLeast(4)
            }
        }
        return runCatching {
            val bean = ManagementFactory.getOperatingSystemMXBean()
            val method = bean.javaClass.getMethod("getTotalMemorySize")
            val bytes = (method.invoke(bean) as? Long) ?: 0L
            (bytes / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(4)
        }.getOrDefault(16)
    }

    private fun detectGpu(): Triple<String, Int, ComputeBackend> {
        // 1) NVIDIA CUDA via nvidia-smi
        runCommand(listOf("nvidia-smi", "--query-gpu=name,memory.total", "--format=csv,noheader,nounits"))?.let { out ->
            val first = out.lineSequence().firstOrNull { it.isNotBlank() }
            if (first != null) {
                val parts = first.split(',').map { it.trim() }
                val name = parts.getOrNull(0).orEmpty().ifBlank { "NVIDIA GPU" }
                val mb = parts.getOrNull(1)?.toIntOrNull() ?: 0
                if (mb > 0) return Triple(name, (mb + 512) / 1024, ComputeBackend.CUDA)
            }
        }
        // 2) Vulkan GPU via vulkaninfo --summary
        runCommand(listOf("vulkaninfo", "--summary"))?.let { out ->
            val deviceName = out.lineSequence()
                .firstOrNull { it.contains("deviceName", ignoreCase = true) }
                ?.substringAfter('=')?.trim()
            if (!deviceName.isNullOrBlank() && !deviceName.contains("llvmpipe", ignoreCase = true)) {
                return Triple(deviceName, 8, ComputeBackend.VULKAN)
            }
        }
        return Triple("Integrated / CPU", 0, ComputeBackend.CPU_COMPAT)
    }

    private fun runCommand(cmd: List<String>): String? = runCatching {
        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        if (!proc.waitFor(1500, TimeUnit.MILLISECONDS)) {
            proc.destroyForcibly()
            return null
        }
        if (proc.exitValue() != 0) return null
        proc.inputStream.bufferedReader().readText()
    }.getOrNull()
}
