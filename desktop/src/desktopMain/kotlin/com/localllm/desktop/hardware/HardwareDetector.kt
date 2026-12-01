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
    CPU_COMPAT("cpu_compat", "CPU (Universal / No AVX2)");

    companion object {
        fun fromId(id: String?): ComputeBackend = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ModelFitLevel { VRAM_FIT, SHARED_RAM_FIT, TIGHT_FIT }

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
            append("${cpuCores}C · ${totalRamGb}GB RAM")
            if (vramGb > 0) append(" · $gpuName (${vramGb}GB)")
            else append(" · CPU")
        }

    fun fitFor(sizeBytes: Long): ModelFitLevel {
        val neededGb = (sizeBytes / (1024.0 * 1024.0 * 1024.0)) * 1.25
        return when {
            vramGb > 0 && neededGb <= vramGb * 0.90 -> ModelFitLevel.VRAM_FIT
            neededGb <= totalRamGb * 0.65 -> ModelFitLevel.SHARED_RAM_FIT
            else -> ModelFitLevel.TIGHT_FIT
        }
    }
}

data class RecommendedModel(
    val model: LlmModel,
    val fitBadge: String,
    val estimatedTps: String,
    val category: String = "general",
    val fitLevel: ModelFitLevel = ModelFitLevel.VRAM_FIT
)

/**
 * Local-only hardware detector and verified GGUF desktop catalog.
 * Zero network calls; selects safe GPU (CUDA/Vulkan) or universal CPU fallback.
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

    /** Top 3 picks for the quick-start wizard. */
    fun recommendModels(profile: HardwareProfile): List<RecommendedModel> =
        curatedDesktopCatalog(profile).take(3)

    /** Full curated desktop GGUF catalog for the Model Manager. */
    fun curatedDesktopCatalog(profile: HardwareProfile): List<RecommendedModel> {
        fun entry(
            id: String,
            name: String,
            repoId: String,
            fileName: String,
            template: PromptTemplateType,
            toolTemplate: ToolCallTemplate,
            sizeBytes: Long,
            reasoning: Boolean,
            vision: Boolean,
            desc: String,
            category: String,
            gpuTps: String,
            cpuTps: String
        ): RecommendedModel {
            val fit = profile.fitFor(sizeBytes)
            val gb = String.format(java.util.Locale.US, "%.1f GB", sizeBytes / (1024.0 * 1024.0 * 1024.0))
            val model = LlmModel(
                id = id,
                name = name,
                repoId = repoId,
                fileName = fileName,
                runtimeType = ModelRuntimeType.LLAMA_CPP,
                promptTemplateType = template,
                toolCallTemplate = toolTemplate,
                sizeBytes = sizeBytes,
                supportsReasoning = reasoning,
                hasMmproj = vision,
                description = desc,
                quantization = HuggingFaceModelResolver.detectQuantization(fileName),
                mainModelUrl = "https://huggingface.co/$repoId/resolve/main/$fileName"
            )
            return RecommendedModel(
                model = model,
                fitBadge = gb,
                estimatedTps = if (fit == ModelFitLevel.VRAM_FIT) gpuTps else cpuTps,
                category = category,
                fitLevel = fit
            )
        }

        return listOf(
            entry(
                id = "qwen3.5-4b-q4km",
                name = "Qwen 3.5 4B",
                repoId = "unsloth/Qwen3.5-4B-GGUF",
                fileName = "Qwen3.5-4B-Q4_K_M.gguf",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 2_680_000_000L,
                reasoning = true,
                vision = false,
                desc = "KO/EN/ZH 다국어 · 추론 · 도구 호출 균형형",
                category = "reasoning",
                gpuTps = "~75 tok/s",
                cpuTps = "~22 tok/s"
            ),
            entry(
                id = "gemma4-e4b-q4km",
                name = "Gemma 4 E4B",
                repoId = "ggml-org/gemma-4-E4B-it-GGUF",
                fileName = "gemma-4-E4B-it-Q4_K_M.gguf",
                template = PromptTemplateType.GEMMA4,
                toolTemplate = ToolCallTemplate.GEMMA4,
                sizeBytes = 4_900_000_000L,
                reasoning = true,
                vision = true,
                desc = "텍스트·이미지 멀티모달 · 코딩/문서 요약",
                category = "vision",
                gpuTps = "~52 tok/s",
                cpuTps = "~14 tok/s"
            ),
            entry(
                id = "qwen3.5-14b-q4km",
                name = "Qwen 3.5 14B",
                repoId = "unsloth/Qwen3.5-14B-GGUF",
                fileName = "Qwen3.5-14B-Q4_K_M.gguf",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 9_100_000_000L,
                reasoning = true,
                vision = false,
                desc = "고성능 코딩 · 긴 컨텍스트 분석 · 심층 추론",
                category = "coding",
                gpuTps = "~38 tok/s",
                cpuTps = "~7 tok/s"
            ),
            entry(
                id = "lfm3-1.7b-q4km",
                name = "LFM3 1.7B",
                repoId = "LiquidAI/LFM3-1.7B-GGUF",
                fileName = "LFM3-1.7B-Q4_K_M.gguf",
                template = PromptTemplateType.LFM3,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 1_100_000_000L,
                reasoning = true,
                vision = false,
                desc = "초경량 고속 응답 · 저사양 CPU 환경 적합",
                category = "reasoning",
                gpuTps = "~130 tok/s",
                cpuTps = "~45 tok/s"
            ),
            entry(
                id = "lfm3-vl-2b-q4km",
                name = "LFM3-VL 2B",
                repoId = "LiquidAI/LFM3-VL-2B-GGUF",
                fileName = "LFM3-VL-2B-Q4_K_M.gguf",
                template = PromptTemplateType.LFM3,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 1_100_000_000L,
                reasoning = true,
                vision = true,
                desc = "경량 비전 언어 모델 · 스크린샷/문서 이미지 분석",
                category = "vision",
                gpuTps = "~110 tok/s",
                cpuTps = "~35 tok/s"
            ),
            entry(
                id = "qwen3.5-9b-q4km",
                name = "Qwen 3.5 9B",
                repoId = "unsloth/Qwen3.5-9B-GGUF",
                fileName = "Qwen3.5-9B-Q4_K_M.gguf",
                template = PromptTemplateType.QWEN35,
                toolTemplate = ToolCallTemplate.QWEN_XML,
                sizeBytes = 5_850_000_000L,
                reasoning = true,
                vision = false,
                desc = "8~12GB VRAM 최적화 · 코딩 및 한국어 실무",
                category = "coding",
                gpuTps = "~46 tok/s",
                cpuTps = "~10 tok/s"
            )
        )
    }

    private fun detectSystemRamGb(): Int {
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
        runCommand(listOf("nvidia-smi", "--query-gpu=name,memory.total", "--format=csv,noheader,nounits"))?.let { out ->
            val first = out.lineSequence().firstOrNull { it.isNotBlank() }
            if (first != null) {
                val parts = first.split(',').map { it.trim() }
                val name = parts.getOrNull(0).orEmpty().ifBlank { "NVIDIA GPU" }
                val mb = parts.getOrNull(1)?.toIntOrNull() ?: 0
                if (mb > 0) return Triple(name, (mb + 512) / 1024, ComputeBackend.CUDA)
            }
        }
        runCommand(listOf("vulkaninfo", "--summary"))?.let { out ->
            val deviceName = out.lineSequence()
                .firstOrNull { it.contains("deviceName", ignoreCase = true) }
                ?.substringAfter('=')?.trim()
            if (!deviceName.isNullOrBlank() && !deviceName.contains("llvmpipe", ignoreCase = true)) {
                return Triple(deviceName, 8, ComputeBackend.VULKAN)
            }
        }
        return Triple("CPU", 0, ComputeBackend.CPU_COMPAT)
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
